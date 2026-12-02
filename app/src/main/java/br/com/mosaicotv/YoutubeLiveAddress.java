package br.com.mosaicotv;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URI;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class YoutubeLiveAddress {
    private static final String BASE = "https://www.youtube.com";
    private static final String VIDEO = "[A-Za-z0-9_-]{11}";
    private static final Pattern CHANNEL = Pattern.compile(
            "^(/@[\\p{L}\\p{N}_.-]+|/channel/UC[A-Za-z0-9_-]{22})(?:/live)?/?$");
    private static final Pattern LIVE_CANONICAL = Pattern.compile(
            "<link[^>]*rel=\"canonical\"[^>]*href=\"https://www\\.youtube\\.com/watch\\?v=("
                    + VIDEO + ")\"");

    private YoutubeLiveAddress() {}

    static String normalize(String input) {
        String value = input.trim();
        if (value.startsWith("@")) value = BASE + "/" + value;
        try {
            URI uri = URI.create(value);
            if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getRawUserInfo() != null
                    || uri.getPort() != -1 || uri.getPath() == null) return null;
            if ("youtu.be".equalsIgnoreCase(uri.getHost())) {
                if (uri.getPath().length() < 2) return null;
                String id = uri.getPath().substring(1);
                return id.matches(VIDEO) ? BASE + "/watch?v=" + id : null;
            }
            if (!isYoutube(uri)) return null;
            Matcher channel = CHANNEL.matcher(uri.getPath());
            if (channel.matches()) return BASE + channel.group(1) + "/live";
            String id = videoId(uri);
            return id == null ? null : BASE + "/watch?v=" + id;
        } catch (IllegalArgumentException invalid) {
            return null;
        }
    }

    static boolean isSavedLive(String url) {
        return url.startsWith(BASE + "/") && url.equals(normalize(url));
    }

    static String resolve(String address) throws IOException {
        if (address.matches(VIDEO)) return address;
        URI uri = URI.create(address);
        String id = videoId(uri);
        if (id != null) return id;

        // A channel's /live address can redirect or serve the watch page directly.
        for (int redirect = 0; redirect < 5; redirect++) {
            if (!isYoutube(uri)) return null;
            HttpURLConnection connection = (HttpURLConnection) uri.toURL().openConnection();
            connection.setConnectTimeout(7000);
            connection.setReadTimeout(7000);
            connection.setInstanceFollowRedirects(false);
            try {
                int status = connection.getResponseCode();
                if (status >= 300 && status < 400) {
                    String location = connection.getHeaderField("Location");
                    if (location == null) return null;
                    uri = uri.resolve(location);
                    if (!isYoutube(uri)) return null;
                    id = videoId(uri);
                    if (id != null) return id;
                    continue;
                }
                if (status != 200) throw new IOException("YouTube HTTP " + status);
                try (java.io.Reader reader = new java.io.InputStreamReader(
                        connection.getInputStream(), java.nio.charset.StandardCharsets.UTF_8)) {
                    StringBuilder head = new StringBuilder();
                    char[] block = new char[8192];
                    int count;
                    while (head.length() < (1 << 20) && (count = reader.read(block)) != -1) {
                        head.append(block, 0, count);
                        Matcher canonical = LIVE_CANONICAL.matcher(head);
                        if (canonical.find()) return canonical.group(1);
                        if (head.indexOf("</head>") >= 0) break;
                    }
                }
                return null;
            } finally {
                connection.disconnect();
            }
        }
        return null;
    }

    private static boolean isYoutube(URI uri) {
        String host = uri.getHost();
        return "https".equalsIgnoreCase(uri.getScheme()) && uri.getRawUserInfo() == null
                && uri.getPort() == -1 && ("www.youtube.com".equalsIgnoreCase(host)
                || "youtube.com".equalsIgnoreCase(host) || "m.youtube.com".equalsIgnoreCase(host));
    }

    private static String videoId(URI uri) {
        String path = uri.getPath();
        if (path.startsWith("/live/")) {
            String id = path.substring(6);
            return id.matches(VIDEO) ? id : null;
        }
        if (!"/watch".equals(path) || uri.getRawQuery() == null) return null;
        for (String parameter : uri.getRawQuery().split("&")) {
            if (parameter.matches("v=" + VIDEO)) return parameter.substring(2);
        }
        return null;
    }
}
