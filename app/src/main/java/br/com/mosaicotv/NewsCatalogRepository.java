package br.com.mosaicotv;

import android.content.Context;
import org.json.JSONException;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.io.File;
import java.nio.file.Files;
import java.util.Collections;
import java.util.List;

/** Fetch on a background executor, never the Android main thread. */
final class NewsCatalogRepository {
    static final String DEFAULT_URL =
            "https://raw.githubusercontent.com/helbermoura2/IPTV-Stream-Lab/main/reports/remote-catalog.json";
    private static final String CACHE_FILE = "international-news-catalog-v1.json";
    private static final int MAX_BYTES = 512 * 1024;

    static List<NewsCatalog.Entry> cached(Context context) {
        try {
            File file = new File(context.getFilesDir(), CACHE_FILE);
            if (!file.isFile() || file.length() > MAX_BYTES) return Collections.emptyList();
            return NewsCatalog.parse(new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
        } catch (Exception ignored) {
            return Collections.emptyList();
        }
    }

    static List<NewsCatalog.Entry> refresh(Context context) throws Exception {
        URL endpoint = new URL(DEFAULT_URL);
        HttpURLConnection connection = (HttpURLConnection) endpoint.openConnection();
        connection.setConnectTimeout(8000);
        connection.setReadTimeout(12000);
        connection.setInstanceFollowRedirects(false);
        try {
            if (connection.getResponseCode() != 200) throw new java.io.IOException("Catalog HTTP " + connection.getResponseCode());
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            try (InputStream in = connection.getInputStream()) {
                byte[] buffer = new byte[8192];
                int n;
                while ((n = in.read(buffer)) != -1) {
                    if (out.size() + n > MAX_BYTES) throw new java.io.IOException("Catalog too large");
                    out.write(buffer, 0, n);
                }
            }
            byte[] bytes = out.toByteArray();
            List<NewsCatalog.Entry> parsed = NewsCatalog.parse(new String(bytes, StandardCharsets.UTF_8));
            File temp = new File(context.getFilesDir(), CACHE_FILE + ".tmp");
            Files.write(temp.toPath(), bytes);
            File target = new File(context.getFilesDir(), CACHE_FILE);
            if (!temp.renameTo(target)) {
                temp.delete();
                throw new java.io.IOException("Catalog cache replacement failed");
            }
            return parsed;
        } finally {
            connection.disconnect();
        }
    }
}
