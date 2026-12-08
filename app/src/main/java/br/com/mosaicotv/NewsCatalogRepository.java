package br.com.mosaicotv;

import android.content.Context;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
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
            if (!file.isFile() || file.length() <= 0 || file.length() > MAX_BYTES) return Collections.emptyList();
            byte[] bytes = new byte[(int) file.length()];
            try (FileInputStream input = new FileInputStream(file)) {
                int offset = 0;
                while (offset < bytes.length) {
                    int n = input.read(bytes, offset, bytes.length - offset);
                    if (n < 0) return Collections.emptyList();
                    offset += n;
                }
            }
            return NewsCatalog.parse(new String(bytes, StandardCharsets.UTF_8));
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
            String contentType = connection.getContentType();
            int reportedSize = connection.getContentLength();
            if (reportedSize > MAX_BYTES) throw new java.io.IOException("Catalog too large");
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
            String body = new String(bytes, StandardCharsets.UTF_8);
            // raw.githubusercontent.com serves published JSON as text/plain.
            // Accept it only when the body itself is a JSON object; the strict
            // parser below still rejects anything that is not a valid catalog.
            if (!NewsHttpContent.isJsonPayload(contentType, body))
                throw new java.io.IOException("Unexpected catalog content type");
            List<NewsCatalog.Entry> parsed = NewsCatalog.parse(body);
            if (parsed.isEmpty()) throw new java.io.IOException("Refusing empty catalog replacement");
            File temp = new File(context.getFilesDir(), CACHE_FILE + ".tmp");
            try (FileOutputStream output = new FileOutputStream(temp)) {
                output.write(bytes);
                output.getFD().sync();
            }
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
