package br.com.mosaicotv;

import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;

final class GaulesLive {
    static final String CHANNEL = "https://kick.com/gaules";
    private static final String API = "https://kick.com/api/v2/channels/gaules";

    private GaulesLive() {}

    static String resolve() throws IOException, JSONException {
        HttpURLConnection connection = (HttpURLConnection) URI.create(API).toURL().openConnection();
        connection.setConnectTimeout(8_000);
        connection.setReadTimeout(8_000);
        connection.setInstanceFollowRedirects(false);
        connection.setRequestProperty("Accept", "application/json");
        try {
            if (connection.getResponseCode() != 200) throw new IOException("Canal indisponível");
            StringBuilder response = new StringBuilder();
            try (Reader reader = new InputStreamReader(connection.getInputStream(), StandardCharsets.UTF_8)) {
                char[] buffer = new char[4096];
                int count;
                while ((count = reader.read(buffer)) != -1) {
                    response.append(buffer, 0, count);
                    if (response.length() > 256 * 1024) throw new IOException("Resposta longa demais");
                }
            }
            JSONObject channel = new JSONObject(response.toString());
            if (channel.isNull("livestream")) return null;
            URI hls = URI.create(channel.getString("playback_url"));
            if (!"https".equalsIgnoreCase(hls.getScheme()) || hls.getRawUserInfo() != null
                    || hls.getPort() != -1 || hls.getHost() == null
                    || !hls.getHost().endsWith(".playback.live-video.net")
                    || !hls.getPath().endsWith(".m3u8")) {
                throw new IOException("Fonte inválida");
            }
            return hls.toString();
        } finally {
            connection.disconnect();
        }
    }
}
