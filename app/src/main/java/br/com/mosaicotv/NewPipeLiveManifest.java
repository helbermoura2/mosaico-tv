package br.com.mosaicotv;

import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;

import org.schabi.newpipe.extractor.NewPipe;
import org.schabi.newpipe.extractor.ServiceList;
import org.schabi.newpipe.extractor.downloader.Downloader;
import org.schabi.newpipe.extractor.downloader.Request;
import org.schabi.newpipe.extractor.downloader.Response;
import org.schabi.newpipe.extractor.stream.StreamExtractor;
import org.schabi.newpipe.extractor.stream.StreamType;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Locale;

import javax.net.ssl.HttpsURLConnection;

final class NewPipeLiveManifest {
    static {
        NewPipe.init(new YoutubeDownloader());
    }

    private NewPipeLiveManifest() {}

    static List<MediaItem> resolve(String videoId) throws Exception {
        if (videoId == null || !videoId.matches("[A-Za-z0-9_-]{11}")) return java.util.Collections.emptyList();
        StreamExtractor source = ServiceList.YouTube.getStreamExtractor(
                "https://www.youtube.com/watch?v=" + videoId);
        source.fetchPage();
        if (source.getStreamType() != StreamType.LIVE_STREAM) return java.util.Collections.emptyList();

        List<MediaItem> manifests = new ArrayList<>(2);
        MediaItem dash = YoutubeLivePlayback.manifest(source.getDashMpdUrl(), MimeTypes.APPLICATION_MPD);
        if (dash != null) manifests.add(dash);
        MediaItem hls = YoutubeLivePlayback.manifest(source.getHlsUrl(), MimeTypes.APPLICATION_M3U8);
        if (hls != null) manifests.add(hls);
        return manifests;
    }

    private static final class YoutubeDownloader extends Downloader {
        @Override public Response execute(Request request) throws IOException {
            URI uri = URI.create(request.url());
            for (int hop = 0; hop < 5; hop++) {
                HttpsURLConnection connection = connect(uri, request);
                try {
                    int status = connection.getResponseCode();
                    String destination = connection.getHeaderField("Location");
                    if (status >= 300 && status < 400 && destination != null
                            && "GET".equals(request.httpMethod())) {
                        uri = uri.resolve(destination);
                        continue;
                    }
                    try (InputStream input = status >= 400 ? connection.getErrorStream()
                            : connection.getInputStream()) {
                        return new Response(status, connection.getResponseMessage(),
                                connection.getHeaderFields(), read(input), uri.toString());
                    }
                } finally {
                    connection.disconnect();
                }
            }
            throw new IOException("Redirecionamentos demais ao consultar YouTube");
        }

        private HttpsURLConnection connect(URI uri, Request request) throws IOException {
            String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
            if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getUserInfo() != null
                    || uri.getPort() != -1 || !(host.equals("youtube.com")
                    || host.endsWith(".youtube.com") || host.equals("youtubei.googleapis.com")
                    || host.equals("googlevideo.com") || host.endsWith(".googlevideo.com"))) {
                throw new IOException("Endereço fora do YouTube");
            }
            HttpsURLConnection connection = (HttpsURLConnection) uri.toURL().openConnection();
            try {
                connection.setInstanceFollowRedirects(false);
                connection.setConnectTimeout(6_000);
                connection.setReadTimeout(8_000);
                connection.setRequestMethod(request.httpMethod());
                for (Map.Entry<String, List<String>> header : request.headers().entrySet()) {
                    for (String value : header.getValue()) {
                        connection.addRequestProperty(header.getKey(), value);
                    }
                }
                byte[] body = request.dataToSend();
                if (body != null) {
                    connection.setDoOutput(true);
                    try (OutputStream output = connection.getOutputStream()) {
                        output.write(body);
                    }
                }
                return connection;
            } catch (IOException | RuntimeException error) {
                connection.disconnect();
                throw error;
            }
        }

        private String read(InputStream input) throws IOException {
            if (input == null) return "";
            ByteArrayOutputStream body = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) {
                if (body.size() + count > 8 * 1024 * 1024) throw new IOException("Resposta acima do limite");
                body.write(buffer, 0, count);
            }
            return new String(body.toByteArray(), StandardCharsets.UTF_8);
        }
    }
}
