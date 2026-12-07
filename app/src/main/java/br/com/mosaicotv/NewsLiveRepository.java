package br.com.mosaicotv;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Map;

/**
 * Reads the public, reviewed live-video snapshot on a background executor.
 * Never use this on the UI thread or include a YouTube API key in the APK.
 * The endpoint is intentionally separate from the stable channel catalog.
 */
final class NewsLiveRepository {
    static final String DEFAULT_URL =
            "https://raw.githubusercontent.com/helbermoura2/IPTV-Stream-Lab/main/reports/youtube-live-status.json";
    private static final int MAX_BYTES = 256 * 1024;

    static Map<String, NewsLiveSnapshot.Live> refresh(long nowEpochSeconds) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(DEFAULT_URL).openConnection();
        connection.setConnectTimeout(8000);
        connection.setReadTimeout(12000);
        connection.setInstanceFollowRedirects(false);
        try {
            if (connection.getResponseCode() == 404)
                return Collections.emptyMap(); // Not yet published.
            if (connection.getResponseCode() != 200)
                throw new java.io.IOException("Live snapshot HTTP " + connection.getResponseCode());
            String type = connection.getContentType();
            if (type == null || !type.toLowerCase(java.util.Locale.ROOT).contains("json"))
                throw new java.io.IOException("Unexpected live snapshot type");
            if (connection.getContentLength() > MAX_BYTES)
                throw new java.io.IOException("Live snapshot too large");
            ByteArrayOutputStream output = new ByteArrayOutputStream();
            try (InputStream input = connection.getInputStream()) {
                byte[] buffer = new byte[8192];
                int count;
                while ((count = input.read(buffer)) != -1) {
                    if (output.size() + count > MAX_BYTES)
                        throw new java.io.IOException("Live snapshot too large");
                    output.write(buffer, 0, count);
                }
            }
            return NewsLiveSnapshot.parse(
                    new String(output.toByteArray(), StandardCharsets.UTF_8),
                    nowEpochSeconds);
        } finally {
            connection.disconnect();
        }
    }

    private NewsLiveRepository() {}
}
