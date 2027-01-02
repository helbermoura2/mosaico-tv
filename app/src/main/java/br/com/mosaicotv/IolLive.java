package br.com.mosaicotv;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * CNN Portugal / TVI (IOL): o wrapper .m3u8 do catálogo traz um
 * wmsAuthSign velho (expirado) — por isso o canal caía em
 * "Canal indisponível" mesmo com vídeo atrás. O token fresco vem de
 * services.iol.pt/matrix e vale para a playlist do Wowza.
 *
 * Cuidados da beta228:
 * - o token é Base64 e pode conter '+', '/' e '='; sem URL-encode o
 *   '+' vira espaço na query e o Wowza responde 403 de forma
 *   intermitente (depende do token sorteado a cada retry);
 * - resposta não-200 ou token fora do formato não vira URL: lança
 *   IOException para o LivePlayback tentar de novo com token novo,
 *   em vez de tocar o wrapper com token expirado;
 * - cada retry roda o host (video-auth7/1/6/2), para um host fora
 *   do ar não matar a quadra de vez.
 */
final class IolLive {
    private static final String[] HOSTS = {
            "video-auth7.iol.pt", "video-auth1.iol.pt",
            "video-auth6.iol.pt", "video-auth2.iol.pt"};

    private IolLive() {}

    static boolean isIol(String url) {
        return url != null && (url.contains("cnnpt.m3u8") || url.contains("/tvi.m3u8"));
    }

    static String streamUrl(String url) throws IOException {
        return streamUrl(url, 0);
    }

    static String streamUrl(String url, int attempt) throws IOException {
        String stream = url.contains("tvi") ? "live_tvi" : "live_cnn";
        IOException last = null;
        for (int i = 0; i < 3; i++) {
            try {
                String token = fetchToken();
                String host = HOSTS[Math.floorMod(attempt + i, HOSTS.length)];
                return "https://" + host + "/" + stream + "/" + stream
                        + "/playlist.m3u8?wmsAuthSign="
                        + URLEncoder.encode(token, "UTF-8");
            } catch (IOException e) {
                last = e;
            }
        }
        throw last != null ? last : new IOException("token IOL indisponível");
    }

    private static String fetchToken() throws IOException {
        HttpURLConnection c = (HttpURLConnection)
                new URL("https://services.iol.pt/matrix?userId=").openConnection();
        c.setConnectTimeout(6000);
        c.setReadTimeout(6000);
        c.setRequestProperty("User-Agent", "Mozilla/5.0");
        c.setRequestProperty("Accept", "text/plain, */*");
        try {
            int code = c.getResponseCode();
            if (code < 200 || code >= 300) {
                throw new IOException("token IOL HTTP " + code);
            }
            StringBuilder sb = new StringBuilder();
            try (BufferedReader r = new BufferedReader(new InputStreamReader(
                    c.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = r.readLine()) != null) sb.append(line.trim());
            }
            String token = sb.toString().trim();
            if (token.length() < 40 || !token.matches("[A-Za-z0-9+/=]+")) {
                throw new IOException("token IOL inválido");
            }
            return token;
        } finally {
            c.disconnect();
        }
    }
}
