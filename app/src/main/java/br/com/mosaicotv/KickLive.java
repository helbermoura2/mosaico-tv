package br.com.mosaicotv;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;

final class KickLive {
    static final String GAULES = "kick:gaules";
    static final String LOGO = "https://files.kick.com/images/user/68422390/profile_image/conversion/"
            + "eb90d90b-cb14-45ee-a2f6-46da3f9a0b2f-fullsize.webp";

    static String gaulesStream() throws IOException {
        HttpURLConnection connection = (HttpURLConnection) URI
                .create("https://kick.com/api/v2/channels/gaules").toURL().openConnection();
        connection.setConnectTimeout(8000);
        connection.setReadTimeout(8000);
        connection.setRequestProperty("Accept", "application/json");
        connection.setRequestProperty("User-Agent", LivePlayback.TV_USER_AGENT);
        try (InputStream input = connection.getInputStream();
             ByteArrayOutputStream body = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            for (int count; (count = input.read(buffer)) != -1; ) {
                if (body.size() + count > 256 * 1024) throw new IOException("Resposta Kick muito grande");
                body.write(buffer, 0, count);
            }
            return parseStream(new JSONObject(new String(body.toByteArray(), StandardCharsets.UTF_8)));
        } catch (JSONException | IllegalArgumentException error) {
            throw new IOException("Resposta Kick inválida", error);
        } finally {
            connection.disconnect();
        }
    }

    static String parseStream(JSONObject channel) throws IOException {
        if (!"gaules".equalsIgnoreCase(channel.optString("slug")) || !channel.has("livestream")) {
            throw new IOException("Canal Kick não identificado");
        }
        if (channel.isNull("livestream")) return null;
        JSONObject live = channel.optJSONObject("livestream");
        if (live == null || !live.has("is_live")) throw new IOException("Estado da live indisponível");
        if (!live.optBoolean("is_live")) return null;

        URI stream = URI.create(channel.optString("playback_url"));
        if (!"https".equalsIgnoreCase(stream.getScheme()) || stream.getHost() == null
                || stream.getUserInfo() != null || !stream.getHost().endsWith(".playback.live-video.net")
                || !stream.getPath().endsWith(".m3u8")) {
            throw new IOException("Endereço de reprodução Kick inválido");
        }
        return stream.toString();
    }

    private KickLive() {}
}
