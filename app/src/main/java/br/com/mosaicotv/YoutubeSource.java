package br.com.mosaicotv;

import android.net.Uri;

import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;

import org.schabi.newpipe.extractor.InfoItem;
import org.schabi.newpipe.extractor.NewPipe;
import org.schabi.newpipe.extractor.search.SearchInfo;
import org.schabi.newpipe.extractor.stream.StreamInfoItem;
import org.schabi.newpipe.extractor.ServiceList;
import org.schabi.newpipe.extractor.downloader.Downloader;
import org.schabi.newpipe.extractor.downloader.Request;
import org.schabi.newpipe.extractor.downloader.Response;
import org.schabi.newpipe.extractor.stream.StreamInfo;
import org.schabi.newpipe.extractor.stream.StreamType;
import org.schabi.newpipe.extractor.stream.VideoStream;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;

import javax.net.ssl.HttpsURLConnection;

@androidx.annotation.OptIn(markerClass = androidx.media3.common.util.UnstableApi.class)
final class YoutubeSource {
    static {
        NewPipe.init(new Downloader() {
            @Override public Response execute(Request request) throws IOException {
                URL url = new URL(request.url());
                if (!"https".equals(url.getProtocol())) throw new IOException("HTTPS obrigatório");
                HttpsURLConnection connection = (HttpsURLConnection) url.openConnection();
                try {
                    connection.setConnectTimeout(12_000);
                    connection.setReadTimeout(15_000);
                    connection.setRequestMethod(request.httpMethod());
                    for (Map.Entry<String, List<String>> header : request.headers().entrySet()) {
                        for (String value : header.getValue()) {
                            connection.addRequestProperty(header.getKey(), value);
                        }
                    }
                    byte[] data = request.dataToSend();
                    if (data != null) {
                        connection.setDoOutput(true);
                        try (OutputStream output = connection.getOutputStream()) {
                            output.write(data);
                        }
                    }
                    int code = connection.getResponseCode();
                    try (InputStream input = code >= 400 ? connection.getErrorStream() : connection.getInputStream()) {
                        return new Response(code, connection.getResponseMessage(), connection.getHeaderFields(),
                                readBody(input), connection.getURL().toExternalForm());
                    }
                } finally {
                    connection.disconnect();
                }
            }
        });
    }

    private static String readBody(InputStream input) throws IOException {
        if (input == null) return "";
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int length;
        while ((length = input.read(buffer)) != -1) {
            if (Thread.currentThread().isInterrupted()) throw new java.io.InterruptedIOException();
            if (output.size() + length > 16 * 1024 * 1024) throw new IOException("Resposta muito grande");
            output.write(buffer, 0, length);
        }
        return new String(output.toByteArray(), StandardCharsets.UTF_8);
    }

    static List<StreamInfoItem> search(String query, boolean liveOnly) throws Exception {
        SearchInfo info = SearchInfo.getInfo(ServiceList.YouTube, ServiceList.YouTube.getSearchQHFactory().fromQuery(query));
        List<StreamInfoItem> videos = new ArrayList<>();
        for (InfoItem item : info.getRelatedItems()) {
            if (!(item instanceof StreamInfoItem)) continue;
            StreamInfoItem video = (StreamInfoItem) item;
            if (!liveOnly || video.getStreamType() == StreamType.LIVE_STREAM) {
                videos.add(video);
            }
        }
        return videos;
    }

    static MediaItem resolve(String link) throws Exception {
        Uri input = Uri.parse(link.trim());
        String host = input.getHost();
        String id = null;
        if ("https".equals(input.getScheme()) && host != null && input.isHierarchical()) {
            if ("youtu.be".equalsIgnoreCase(host)) {
                id = input.getLastPathSegment();
            } else if ("www.youtube.com".equalsIgnoreCase(host) || "youtube.com".equalsIgnoreCase(host)
                    || "m.youtube.com".equalsIgnoreCase(host)) {
                String path = input.getPath();
                if ("/watch".equals(path)) id = input.getQueryParameter("v");
                else if (path != null && (path.startsWith("/live/") || path.startsWith("/shorts/"))) {
                    id = input.getLastPathSegment();
                }
            }
        }
        if (id == null || !id.matches("[A-Za-z0-9_-]{11}")) {
            throw new IllegalArgumentException("Cole o link HTTPS de um vídeo ou live do YouTube.");
        }

        StreamInfo info = StreamInfo.getInfo(ServiceList.YouTube, "https://www.youtube.com/watch?v=" + id);
        MediaItem.Builder media = new MediaItem.Builder();
        if (info.getStreamType() == StreamType.LIVE_STREAM) {
            if (isHttps(info.getHlsUrl())) return media.setUri(info.getHlsUrl()).setMimeType(MimeTypes.APPLICATION_M3U8).build();
            if (isHttps(info.getDashMpdUrl())) return media.setUri(info.getDashMpdUrl()).setMimeType(MimeTypes.APPLICATION_MPD).build();
        }
        VideoStream stream = info.getVideoStreams().stream()
                .filter(item -> item.isUrl() && isHttps(item.getContent()))
                .max(Comparator.comparingInt(VideoStream::getHeight))
                .orElseThrow(() -> new IOException("Nenhuma faixa compatível"));
        return media.setUri(stream.getContent()).build();
    }

    private static boolean isHttps(String url) {
        return url != null && url.startsWith("https://");
    }
}
