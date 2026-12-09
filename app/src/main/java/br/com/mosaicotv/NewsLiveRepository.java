package br.com.mosaicotv;

import android.content.Context;
import android.util.Log;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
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
 *
 * The last good snapshot body is persisted to disk so the app does not
 * start with an empty live map after an update or restart while the
 * snapshot is still inside its 1h validity window.
 */
final class NewsLiveRepository {
    static final String DEFAULT_URL =
            "https://raw.githubusercontent.com/helbermoura2/IPTV-Stream-Lab/main/reports/youtube-live-status.json";
    private static final String TAG = "MosaicoPlayback";
    private static final String CACHE_FILE = "international-news-lives-v1.json";
    private static final int MAX_BYTES = 256 * 1024;

    /** Last good snapshot from disk, or empty when absent, corrupt or expired. */
    static Map<String, NewsLiveSnapshot.Live> cached(Context context, long nowEpochSeconds) {
        try {
            File file = new File(context.getFilesDir(), CACHE_FILE);
            if (!file.isFile() || file.length() <= 0 || file.length() > MAX_BYTES)
                return Collections.emptyMap();
            byte[] bytes = new byte[(int) file.length()];
            try (FileInputStream input = new FileInputStream(file)) {
                int offset = 0;
                while (offset < bytes.length) {
                    int n = input.read(bytes, offset, bytes.length - offset);
                    if (n < 0) return Collections.emptyMap();
                    offset += n;
                }
            }
            return NewsLiveSnapshot.parse(new String(bytes, StandardCharsets.UTF_8), nowEpochSeconds);
        } catch (Exception ignored) {
            return Collections.emptyMap();
        }
    }

    static Map<String, NewsLiveSnapshot.Live> refresh(Context context, long nowEpochSeconds) throws Exception {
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
            String body = new String(output.toByteArray(), StandardCharsets.UTF_8);
            // raw.githubusercontent.com serves published JSON as text/plain.
            // Accept it only when the body itself is a JSON object; the strict
            // parser below still rejects anything that is not a valid snapshot.
            if (!NewsHttpContent.isJsonPayload(type, body))
                throw new java.io.IOException("Unexpected live snapshot type");
            Map<String, NewsLiveSnapshot.Live> parsed;
            try {
                parsed = NewsLiveSnapshot.parse(body, nowEpochSeconds);
            } catch (org.json.JSONException e) {
                // Log the received body so a future "Invalid live timestamp"
                // can be diagnosed from logcat instead of guessed at.
                Log.w(TAG, "Live snapshot parse failed, body (first 500 chars): "
                        + body.substring(0, Math.min(500, body.length())), e);
                throw e;
            }
            String unparseableGenerated = NewsLiveSnapshot.lastUnparseableGeneratedAt;
            if (!unparseableGenerated.isEmpty()) {
                // The header timestamp could not be parsed on this device
                // (see NewsLiveSnapshot); the download time was used
                // instead. Log the raw value for diagnosis.
                Log.w(TAG, "Live snapshot generated_at unparseable, used download time: "
                        + unparseableGenerated);
                NewsLiveSnapshot.lastUnparseableGeneratedAt = "";
            }
            save(context, output.toByteArray());
            return parsed;
        } finally {
            connection.disconnect();
        }
    }

    private static void save(Context context, byte[] bytes) {
        try {
            File temp = new File(context.getFilesDir(), CACHE_FILE + ".tmp");
            try (FileOutputStream output = new FileOutputStream(temp)) {
                output.write(bytes);
                output.getFD().sync();
            }
            File target = new File(context.getFilesDir(), CACHE_FILE);
            if (!temp.renameTo(target)) {
                temp.delete();
                Log.w(TAG, "Live snapshot cache replacement failed");
            }
        } catch (Exception e) {
            Log.w(TAG, "Could not persist live snapshot", e);
        }
    }

    private NewsLiveRepository() {}
}
