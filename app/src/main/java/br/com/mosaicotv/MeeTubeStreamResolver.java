package br.com.mosaicotv;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Resolução da live fora da página do MeeTube (beta128, Fase 1 da
 * análise do motor): o mesmo caminho de visitante que a página
 * usa — visitorData de sw.js_data, InnerTube player com cliente
 * VISIONOS e, se ele recusar, IOS_PRODUCER — lido em Java.
 * Devolve os formatos live (targetDurationSec) com URL direta;
 * quem toca é o motor nativo vendorizado (NativeVideo em modo
 * host), sem abrir o aplicativo/página do MeeTube. Sem conta,
 * sem SABR, sem token: visitante, como a página faz sem login.
 * O manifesto HLS da mesma live viaja junto (beta136): se os
 * formatos numerados não entregarem quadro no aparelho, o
 * motor tenta pelo HLS, na borda da live — nunca player
 * oficial, nunca tela morta.
 */
final class MeeTubeStreamResolver {
    static final class Format {
        int itag;
        String url = "";
        String mime = "";
        int width;
        int height;
        int fps;
        int bitrate;
        long length;
        double duration;
        long[] init;
        long[] index;
        String lmt = "";
        String xtags = "";
        String track = "";
        boolean drc;
        int channels;

        boolean video() { return mime.startsWith("video/"); }
        boolean avc() { return mime.contains("avc1"); }
        boolean vp9() { return mime.contains("vp09") || mime.contains("vp9"); }
        boolean av1() { return mime.contains("av01"); }
        boolean aac() { return mime.contains("mp4a"); }
        boolean opus() { return mime.contains("opus"); }
    }

    static final class Resolved {
        final List<Format> videos = new ArrayList<>();
        final List<Format> audios = new ArrayList<>();
        double segment;
        double dvr;
        String hls = "";
        long at;
    }

    static final class LiveEnded extends Exception {
        LiveEnded(String message) { super(message); }
    }

    private static final Pattern VISITOR =
            Pattern.compile("\"(Cg[A-Za-z0-9_%-]{20,})\"");
    private static final long CACHE_MS = 30 * 60 * 1000L;
    private static final Map<String, Resolved> CACHE =
            new ConcurrentHashMap<>();
    private static volatile String visitorId = "";
    private static volatile long visitorAt;

    private MeeTubeStreamResolver() {}

    static Resolved resolve(String videoId, boolean forceFresh)
            throws Exception {
        return resolve(videoId, forceFresh, 0);
    }

    /**
     * Resolve provando o endereço (beta137): cada tentativa
     * começa por outro cliente de visitante e só entrega
     * formato/HLS cujo segmento respondeu de verdade neste
     * aparelho/rede. Endereço recusado (403, sem cabeça da
     * live, manifesto morto) cai para o próximo cliente na
     * mesma sintonia — nunca entrega ao motor uma rota já
     * morta para o vigia descobrir 8 s depois, em loop.
     */
    static Resolved resolve(String videoId, boolean forceFresh,
                            int attempt) throws Exception {
        if (!forceFresh) {
            Resolved cached = CACHE.get(videoId);
            if (cached != null
                    && System.currentTimeMillis() - cached.at < CACHE_MS)
                return cached;
        } else {
            CACHE.remove(videoId);
            visitorId = "";
            visitorAt = 0;
        }
        String visitor = visitor();
        Exception failure = null;
        int first = MeeTubeChannelRoute
                .resolverClientOnAttempt(attempt);
        for (int step = 0; step < 4; step++) {
            int client = (first + step) % 4;
            try {
                Resolved resolved = ask(videoId, visitor, client);
                probe(resolved, client);
                resolved.at = System.currentTimeMillis();
                CACHE.put(videoId, resolved);
                return resolved;
            } catch (LiveEnded ended) {
                throw ended;
            } catch (Exception e) {
                failure = e;
            }
        }
        throw failure != null ? failure
                : new IllegalStateException("sem formatos");
    }

    /** Prova de segmento: áudio numerado com cabeça da live,
     * ou manifesto HLS com variante e segmento vivos. */
    private static void probe(Resolved resolved, int client)
            throws Exception {
        String agent = agentOf(client);
        Format audio = chooseAudio(resolved.audios);
        if (audio != null && !resolved.videos.isEmpty()) {
            HttpURLConnection connection = open(audio.url, agent);
            int code = connection.getResponseCode();
            String head = connection.getHeaderField("X-Head-Seqnum");
            int read = readSome(connection);
            connection.disconnect();
            if (code < 200 || code >= 300 || read <= 0
                    || head == null)
                throw new IllegalStateException(
                        "segmento recusado " + code);
            return;
        }
        if (!resolved.hls.isEmpty()) {
            String manifest = get(resolved.hls, agent);
            String variant = lastUrlLine(manifest);
            if (variant.isEmpty())
                throw new IllegalStateException("HLS sem variante");
            String segment = lastUrlLine(get(variant, agent));
            if (segment.isEmpty())
                throw new IllegalStateException("HLS sem segmento");
            HttpURLConnection connection = open(segment, agent);
            int code = connection.getResponseCode();
            int read = readSome(connection);
            connection.disconnect();
            if (code < 200 || code >= 300 || read <= 0)
                throw new IllegalStateException(
                        "segmento HLS recusado " + code);
            return;
        }
        throw new IllegalStateException("sem rota provada");
    }

    private static String lastUrlLine(String text) {
        String found = "";
        for (String line : text.split("\n")) {
            String trimmed = line.trim();
            if (trimmed.startsWith("http")) found = trimmed;
        }
        return found;
    }

    private static HttpURLConnection open(String url, String agent)
            throws Exception {
        HttpURLConnection connection =
                (HttpURLConnection) new URL(url).openConnection();
        connection.setConnectTimeout(8000);
        connection.setReadTimeout(10000);
        connection.setRequestProperty("User-Agent", agent);
        return connection;
    }

    private static int readSome(HttpURLConnection connection)
            throws Exception {
        InputStream stream = connection.getResponseCode() >= 200
                && connection.getResponseCode() < 300
                ? connection.getInputStream()
                : connection.getErrorStream();
        if (stream == null) return 0;
        try {
            byte[] buffer = new byte[4096];
            int total = 0;
            int read;
            while (total < buffer.length
                    && (read = stream.read(buffer, total,
                            buffer.length - total)) > 0)
                total += read;
            return total;
        } finally {
            stream.close();
        }
    }

    private static String agentOf(int client) {
        switch (client) {
            case 1:
                return "com.google.ios.youtubeproducer/0.147.945 "
                        + "(iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)";
            case 2:
                return "com.google.android.youtube/20.10.38 "
                        + "(Linux; U; Android 14) gzip";
            case 3:
                return "com.google.ios.youtube/20.10.4 "
                        + "(iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)";
            default:
                return "Mozilla/5.0 (Macintosh; Intel Mac OS X 15_7_3) "
                        + "AppleWebKit/605.1.15 (KHTML, like Gecko) "
                        + "Version/26.0 Safari/605.1.15";
        }
    }

    private static String visitor() throws Exception {
        if (!visitorId.isEmpty()
                && System.currentTimeMillis() - visitorAt
                        < 7L * 24 * 3600 * 1000)
            return visitorId;
        String body = get("https://www.youtube.com/sw.js_data",
                "Mozilla/5.0 (Macintosh; Intel Mac OS X 15_7_3) "
                        + "AppleWebKit/605.1.15 (KHTML, like Gecko) "
                        + "Version/26.0 Safari/605.1.15");
        Matcher matcher = VISITOR.matcher(body);
        if (!matcher.find())
            throw new IllegalStateException("sem visitorData");
        visitorId = matcher.group(1);
        visitorAt = System.currentTimeMillis();
        return visitorId;
    }

    private static Resolved ask(String videoId, String visitor,
                                int which) throws Exception {
        JSONObject client = new JSONObject();
        String name;
        String version;
        String agent = agentOf(which);
        if (which == 1) {
            name = "92";
            version = "0.147.945";
            client.put("clientName", "IOS_PRODUCER");
            client.put("clientVersion", version);
            client.put("deviceMake", "Apple");
            client.put("deviceModel", "iPhone16,2");
            client.put("userAgent", agent);
            client.put("osName", "iPhone");
            client.put("osVersion", "18.3.2.22D82");
        } else if (which == 2) {
            name = "3";
            version = "20.10.38";
            client.put("clientName", "ANDROID");
            client.put("clientVersion", version);
            client.put("userAgent", agent);
            client.put("osName", "Android");
            client.put("osVersion", "14");
            client.put("androidSdkVersion", 34);
        } else if (which == 3) {
            name = "5";
            version = "20.10.4";
            client.put("clientName", "IOS");
            client.put("clientVersion", version);
            client.put("deviceMake", "Apple");
            client.put("deviceModel", "iPhone16,2");
            client.put("userAgent", agent);
            client.put("osName", "iPhone");
            client.put("osVersion", "18.3.2.22D82");
        } else {
            name = "101";
            version = "1.02";
            client.put("clientName", "VISIONOS");
            client.put("clientVersion", version);
            client.put("deviceMake", "Apple");
            client.put("deviceModel", "RealityDevice17,1");
            client.put("userAgent", agent);
            client.put("osName", "visionOS");
            client.put("osVersion", "26.5.23O471");
        }
        client.put("hl", "en");
        client.put("timeZone", "UTC");
        client.put("utcOffsetMinutes", 0);
        client.put("visitorData", visitor);
        JSONObject body = new JSONObject()
                .put("context", new JSONObject().put("client", client))
                .put("videoId", videoId)
                .put("playbackContext", new JSONObject().put(
                        "contentPlaybackContext", new JSONObject()
                                .put("html5Preference",
                                        "HTML5_PREF_WANTS")))
                .put("contentCheckOk", true)
                .put("racyCheckOk", true);
        String text = post(
                "https://www.youtube.com/youtubei/v1/player"
                        + "?prettyPrint=false",
                body.toString(), agent, name, version, visitor);
        return parse(new JSONObject(text));
    }

    /** Parse da resposta do player (testável sem rede). */
    static Resolved parse(JSONObject root) throws Exception {
        JSONObject status = root.optJSONObject("playabilityStatus");
        String state = status == null ? "" : status.optString("status");
        JSONObject details = root.optJSONObject("videoDetails");
        boolean live = details != null && details.optBoolean("isLive");
        if (!"OK".equals(state))
            throw new IllegalStateException("playability " + state);
        if (!live)
            throw new LiveEnded("live encerrada");
        JSONObject streaming = root.optJSONObject("streamingData");
        if (streaming == null)
            throw new IllegalStateException("sem streamingData");
        Resolved resolved = new Resolved();
        JSONArray formats = streaming.optJSONArray("adaptiveFormats");
        if (formats != null) {
            for (int i = 0; i < formats.length(); i++) {
                JSONObject item = formats.getJSONObject(i);
                double target = item.optDouble("targetDurationSec", 0);
                if (target <= 0) continue;
                Format format = formatOf(item);
                if (format.url.isEmpty()) continue;
                if (format.video() && playableVideo(format)) {
                    resolved.videos.add(format);
                    if (resolved.segment <= 0) {
                        resolved.segment = target;
                        resolved.dvr = item.optDouble(
                                "maxDvrDurationSec", 0);
                    }
                } else if (!format.video() && playableAudio(format)) {
                    resolved.audios.add(format);
                }
            }
        }
        // HLS sempre guardado, mesmo com formatos: é a rota
        // alternada do motor quando a primeira não dá quadro.
        resolved.hls = streaming.optString("hlsManifestUrl");
        if (resolved.videos.isEmpty() || resolved.audios.isEmpty()) {
            if (!resolved.hls.isEmpty()) return resolved;
            throw new IllegalStateException("sem formatos live");
        }
        return resolved;
    }

    private static boolean playableVideo(Format format) {
        if (!(format.avc() || format.vp9() || format.av1()))
            return false;
        // HDR (vp09.02 / av01 10-bit) fora: o Stick e a página
        // tratam à parte; SDR sempre existe ao lado na live.
        return !format.mime.contains("vp09.02")
                && !format.mime.matches(".*av01\\.\\d+\\.\\d+[MH]\\.10.*");
    }

    private static boolean playableAudio(Format format) {
        return (format.aac() || format.opus())
                && format.channels <= 2;
    }

    private static Format formatOf(JSONObject item) {
        Format format = new Format();
        format.itag = item.optInt("itag");
        format.url = item.optString("url");
        format.mime = item.optString("mimeType");
        format.width = item.optInt("width");
        format.height = item.optInt("height");
        format.fps = item.optInt("fps");
        format.bitrate = item.optInt("averageBitrate",
                item.optInt("bitrate"));
        format.length = item.optLong("contentLength");
        format.duration = item.optDouble("approxDurationMs") / 1000.0;
        format.init = range(item.optJSONObject("initRange"));
        format.index = range(item.optJSONObject("indexRange"));
        format.lmt = item.optString("lastModified");
        format.xtags = item.optString("xtags");
        JSONObject track = item.optJSONObject("audioTrack");
        format.track = track == null ? "" : track.optString("id");
        format.drc = item.optBoolean("isDrc");
        format.channels = item.optInt("audioChannels");
        return format;
    }

    private static long[] range(JSONObject range) {
        if (range == null) return null;
        return new long[] { range.optLong("start"),
                range.optLong("end") };
    }

    /**
     * Melhor vídeo até o teto: altura, fps, codec (até 1080p o
     * H.264 é o caminho seguro do Stick; acima dele só VP9/AV1
     * existem) e bitrate. Sem candidato no teto, o menor acima.
     */
    static Format chooseVideo(List<Format> videos, int maxHeight) {
        List<Format> sorted = new ArrayList<>(videos);
        sorted.sort(Comparator
                .comparingInt((Format f) -> f.height)
                .thenComparingInt(f -> f.fps)
                .thenComparingInt(MeeTubeStreamResolver::codecRank)
                .thenComparingInt(f -> f.bitrate)
                .reversed());
        for (Format format : sorted)
            if (format.height <= maxHeight) return format;
        return sorted.isEmpty() ? null
                : sorted.get(sorted.size() - 1);
    }

    private static int codecRank(Format format) {
        if (format.height > 1080)
            return format.vp9() ? 2 : format.av1() ? 1 : 0;
        return format.avc() ? 2 : format.vp9() ? 1 : 0;
    }

    /** Áudio original estéreo de maior bitrate (AAC primeiro). */
    static Format chooseAudio(List<Format> audios) {
        Format best = null;
        for (Format format : audios) {
            if (format.drc) continue;
            if (best == null
                    || (format.aac() && !best.aac())
                    || (format.aac() == best.aac()
                            && format.bitrate > best.bitrate))
                best = format;
        }
        if (best == null && !audios.isEmpty()) best = audios.get(0);
        return best;
    }

    /** JSON de carga do motor nativo (o mesmo contrato da página). */
    static JSONObject loadJson(Resolved resolved, int maxHeight,
                               double volume) throws Exception {
        return loadJson(resolved, maxHeight, volume, false);
    }

    static JSONObject loadJson(Resolved resolved, int maxHeight,
                               double volume, boolean preferHls)
            throws Exception {
        JSONObject load = new JSONObject();
        load.put("g", 1);
        load.put("rate", 1);
        load.put("volume", volume);
        if (!resolved.hls.isEmpty()
                && (preferHls || resolved.videos.isEmpty()
                        || resolved.audios.isEmpty())) {
            load.put("hls", resolved.hls);
            return load;
        }
        Format video = chooseVideo(resolved.videos, maxHeight);
        Format audio = chooseAudio(resolved.audios);
        if (video == null || audio == null)
            throw new IllegalStateException("sem par vídeo/áudio");
        load.put("video", new JSONArray().put(sent(video)));
        load.put("audio", new JSONArray().put(sent(audio)));
        load.put("v", 0);
        load.put("a", 0);
        load.put("live", new JSONObject()
                .put("segment", resolved.segment)
                .put("dvr", resolved.dvr));
        return load;
    }

    private static JSONObject sent(Format format) throws Exception {
        JSONObject sent = new JSONObject();
        sent.put("itag", format.itag);
        sent.put("url", format.url);
        sent.put("mime", format.mime);
        sent.put("width", format.width);
        sent.put("height", format.height);
        sent.put("lines", format.height);
        sent.put("fps", format.fps);
        sent.put("bitrate", format.bitrate);
        sent.put("length", format.length);
        sent.put("duration", format.duration);
        if (format.init != null)
            sent.put("init", new JSONArray()
                    .put(format.init[0]).put(format.init[1]));
        if (format.index != null)
            sent.put("index", new JSONArray()
                    .put(format.index[0]).put(format.index[1]));
        sent.put("lmt", format.lmt);
        sent.put("xtags", format.xtags);
        sent.put("track", format.track);
        sent.put("drc", format.drc);
        sent.put("channels", format.channels);
        return sent;
    }

    private static String get(String url, String agent)
            throws Exception {
        HttpURLConnection connection =
                (HttpURLConnection) new URL(url).openConnection();
        connection.setConnectTimeout(10000);
        connection.setReadTimeout(15000);
        connection.setRequestProperty("User-Agent", agent);
        return read(connection);
    }

    private static String post(String url, String body, String agent,
                               String clientName, String clientVersion,
                               String visitor) throws Exception {
        HttpURLConnection connection =
                (HttpURLConnection) new URL(url).openConnection();
        connection.setConnectTimeout(10000);
        connection.setReadTimeout(15000);
        connection.setRequestMethod("POST");
        connection.setDoOutput(true);
        connection.setRequestProperty("Content-Type",
                "application/json");
        connection.setRequestProperty("User-Agent", agent);
        connection.setRequestProperty("X-YouTube-Client-Name",
                clientName);
        connection.setRequestProperty("X-YouTube-Client-Version",
                clientVersion);
        connection.setRequestProperty("X-Goog-Visitor-Id", visitor);
        try (OutputStream out = connection.getOutputStream()) {
            out.write(body.getBytes(StandardCharsets.UTF_8));
        }
        return read(connection);
    }

    private static String read(HttpURLConnection connection)
            throws Exception {
        int code = connection.getResponseCode();
        InputStream stream = code >= 200 && code < 300
                ? connection.getInputStream()
                : connection.getErrorStream();
        StringBuilder text = new StringBuilder();
        if (stream != null) {
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(stream,
                            StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null)
                    text.append(line);
            }
        }
        if (code < 200 || code >= 300)
            throw new IllegalStateException("HTTP " + code);
        return text.toString();
    }
}
