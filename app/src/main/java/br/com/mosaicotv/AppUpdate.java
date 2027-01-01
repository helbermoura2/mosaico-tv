package br.com.mosaicotv;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.Signature;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

import javax.net.ssl.HttpsURLConnection;

final class AppUpdate {
    // Beta222: com o Cobalt embutido o APK passou de 140 MB e o teto antigo
    // de 100 MB abortava o download no meio ("Atualizacao indisponivel").
    static final long MAX_APK_BYTES = 512L * 1024 * 1024;
    static final class Release {
        final int code;
        final String name;
        final String apk;
        final String sha256;

        Release(JSONObject json) throws Exception {
            code = json.getInt("versionCode");
            name = json.getString("versionName").trim();
            apk = json.getString("apkUrl");
            sha256 = json.getString("sha256").toLowerCase(Locale.ROOT);
            if (code < 1 || name.isEmpty() || name.length() > 60
                    || !validUrl(apk) || !sha256.matches("[0-9a-f]{64}")) {
                throw new IOException("Manifesto de atualização inválido");
            }
        }
    }

    static boolean validUrl(String value) {
        try {
            URI url = URI.create(value);
            return "https".equalsIgnoreCase(url.getScheme()) && url.getHost() != null
                    && url.getUserInfo() == null && url.getFragment() == null;
        } catch (IllegalArgumentException error) {
            return false;
        }
    }

    @SuppressWarnings("deprecation")
    static PackageInfo installed(Context context) throws PackageManager.NameNotFoundException {
        return context.getPackageManager().getPackageInfo(context.getPackageName(),
                PackageManager.GET_SIGNATURES);
    }

    static Release check(String manifest) throws Exception {
        HttpsURLConnection connection = connect(freshManifestUrl(manifest, System.currentTimeMillis()));
        try (InputStream input = connection.getInputStream();
             ByteArrayOutputStream result = new ByteArrayOutputStream()) {
            copy(input, result, 32 * 1024, null);
            return new Release(new JSONObject(new String(result.toByteArray(), StandardCharsets.UTF_8)));
        } finally {
            connection.disconnect();
        }
    }

    /**
     * Verificação automática (beta224, Helber em 2027-01-01:
     * a beta223 publicada com latest.json code265 conferido
     * não apareceu no aparelho). A causa provada no código: a
     * verificação só existia no botão Atualizar — nenhuma
     * checagem ao abrir, ao voltar para a home ou com o
     * aplicativo aberto, então versão nova publicada nunca
     * aparecia sozinha no aparelho, por mais certo que o
     * manifesto estivesse. Agora a home verifica sozinha
     * neste intervalo (manifesto pequeno, cache quebrado a
     * cada checagem como sempre) e só avisa quando há versão
     * maior que a instalada; baixar continua sendo escolha
     * dele no aviso ou no botão de sempre.
     */
    static final long AUTO_CHECK_INTERVAL_MS = 15 * 60_000L;

    /** A checagem automática venceu (ou nunca rodou)? */
    static boolean autoCheckDue(long lastCheckMs, long nowMs) {
        return lastCheckMs <= 0L
                || nowMs - lastCheckMs >= AUTO_CHECK_INTERVAL_MS;
    }

    /** Só é atualização o código maior que o instalado. */
    static boolean updateAvailable(int releaseCode,
                                   int installedCode) {
        return releaseCode > installedCode;
    }

    /** Quebra o cache do CDN do manifesto a cada verificacao. */
    static String freshManifestUrl(String manifest, long nowMs) {
        return manifest + (manifest.contains("?") ? "&" : "?") + "t=" + nowMs;
    }

    @SuppressWarnings("deprecation")
    static File download(Context context, Release release) throws Exception {
        File directory = new File(context.getCacheDir(), "updates");
        if (!directory.isDirectory() && !directory.mkdirs()) throw new IOException("Cache indisponível");
        File apk = File.createTempFile("mosaico-", ".apk", directory);
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            HttpsURLConnection connection = connect(release.apk);
            try (InputStream input = connection.getInputStream(); FileOutputStream output = new FileOutputStream(apk)) {
                copy(input, output, MAX_APK_BYTES, digest);
            } finally {
                connection.disconnect();
            }
            StringBuilder hash = new StringBuilder(64);
            for (byte value : digest.digest()) hash.append(String.format(Locale.ROOT, "%02x", value & 0xff));
            PackageInfo current = installed(context);
            PackageInfo archive = context.getPackageManager().getPackageArchiveInfo(
                    apk.getAbsolutePath(), PackageManager.GET_SIGNATURES);
            if (!release.sha256.contentEquals(hash) || archive == null
                    || !current.packageName.equals(archive.packageName)
                    || archive.versionCode != release.code || archive.versionCode <= current.versionCode
                    || !sameSigners(current.signatures, archive.signatures)) {
                throw new IOException("APK incompatível ou assinatura inválida");
            }
            // Keep the staged APK available while the system installer reads the granted URI.
            File[] oldFiles = directory.listFiles();
            if (oldFiles != null) for (File old : oldFiles) if (!old.equals(apk)) old.delete();
            return apk;
        } catch (Exception error) {
            apk.delete();
            throw error;
        }
    }

    private static boolean sameSigners(Signature[] current, Signature[] archive) {
        if (current == null || current.length == 0 || archive == null) return false;
        Set<Signature> first = new HashSet<>();
        Set<Signature> second = new HashSet<>();
        java.util.Collections.addAll(first, current);
        java.util.Collections.addAll(second, archive);
        return first.equals(second);
    }

    private static HttpsURLConnection connect(String address) throws IOException {
        for (int hop = 0; hop < 6; hop++) {
            if (!validUrl(address)) throw new IOException("Use HTTPS para atualizações");
            HttpsURLConnection connection = (HttpsURLConnection) URI.create(address).toURL().openConnection();
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(12000);
            connection.setReadTimeout(15000);
            connection.setUseCaches(false);
            // raw.githubusercontent.com serve o manifesto com
            // Cache-Control: max-age=300; sem isto o CDN devolve o
            // latest.json anterior por ate 5 min e o aparelho diz que
            // a versao instalada ja e a mais recente (beta159 x 160).
            connection.setRequestProperty("Cache-Control", "no-cache");
            connection.setRequestProperty("Pragma", "no-cache");
            try {
                int status = connection.getResponseCode();
                if (status == 200) return connection;
                String next = connection.getHeaderField("Location");
                if (status < 300 || status > 399 || next == null) throw new IOException("Servidor indisponível");
                address = URI.create(address).resolve(next).toString();
            } catch (IOException | RuntimeException error) {
                connection.disconnect();
                throw error;
            }
            connection.disconnect();
        }
        throw new IOException("Limite de redirecionamentos");
    }

    private static void copy(InputStream input, java.io.OutputStream output, long limit,
                             MessageDigest digest) throws IOException {
        byte[] buffer = new byte[16384];
        long received = 0;
        int count;
        while ((count = input.read(buffer)) != -1) {
            received += count;
            if (received > limit || Thread.currentThread().isInterrupted()) {
                throw new IOException("Transferência interrompida");
            }
            if (digest != null) digest.update(buffer, 0, count);
            output.write(buffer, 0, count);
        }
    }

    private AppUpdate() {}
}
