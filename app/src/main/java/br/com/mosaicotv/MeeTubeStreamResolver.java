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
 * VISIONOS e IOS_PRODUCER só para o que o VISIONOS recusa como
 * indisponível — lido em Java. Devolve os formatos live
 * (targetDurationSec) com URL direta; quem toca é o motor
 * nativo vendorizado (NativeVideo em modo host), sem abrir o
 * aplicativo/página do MeeTube. Sem conta, sem SABR, sem token:
 * visitante, como a página faz sem login. O manifesto HLS da
 * mesma live viaja junto (beta136): se os formatos numerados
 * não entregarem quadro no aparelho, o motor tenta pelo HLS,
 * na borda da live — nunca player oficial, nunca tela morta.
 *
 * Beta138 (foto do Helber na beta137: "playability
 * LOGIN_REQUIRED · tentativa 5" em tela preta): a rotação de
 * quatro clientes martelava a rota de visitante, trocava o
 * visitorData a cada tentativa fresca, descartava o motivo da
 * recusa no parse e mostrava só o erro do último cliente — o
 * IOS, que recusa visitante mesmo em rede limpa. Agora a
 * disciplina é a do streams.ts do próprio MeeTube: motivo
 * preservado e classificado, anti-robô com uma única nova
 * tentativa de visitorData novo e depois freio compartilhado
 * entre todas as superfícies e persistido entre aberturas do
 * app (10 min dobrando até 60 min, uma sondagem ao fim da
 * espera, três passagens seguidas esquecem), visitorData
 * guardado por uma semana, falha recente da mesma live
 * compartilhada entre superfícies em vez de cada uma perguntar
 * de novo, e diagnóstico agregado de cada cliente perguntado.
 *
 * Beta150 (foto do Helber na beta149: Gaules preso em
 * "Carregando...", C5N no freio já em 19 min): pedido fresco
 * de uma quadra apagava o cache e a falha compartilhada e
 * perguntava na hora, sem espaçamento — quadras irmãs e
 * prévias viravam rajada contra o visitante, e o freio
 * dobrava a cada sondagem. Agora o cache é compartilhado
 * de verdade (endereço jovem não é reperguntado), a falha
 * recente vale contra pedido fresco, pergunta ao visitante
 * tem espaçamento global entre superfícies, pedido fresco
 * com o freio ligado não apaga o cache que ainda pode
 * tocar, e o freio é fixo de 10 min sem escalar.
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
        /** Segmento numerado recusado e HLS provado: a carga vai
         * pelo manifesto, sem repetir a rota morta. */
        boolean hlsOnly;
        String client = "";
    }

    static final class LiveEnded extends Exception {
        LiveEnded(String message) { super(message); }
    }

    /** Recusa do player com status e motivo preservados: é o
     * motivo que separa anti-robô de idade/membros dentro do
     * mesmo LOGIN_REQUIRED. */
    static class Playability extends Exception {
        final String status;
        final String reasonText;

        Playability(String status, String reasonText) {
            super(messageOf(status, reasonText));
            this.status = status == null ? "" : status;
            this.reasonText = reasonText == null ? "" : reasonText;
        }

        boolean botCheck() {
            return MeeTubeChannelRoute.isBotCheck(status, reasonText);
        }

        boolean loginRequired() {
            return MeeTubeChannelRoute.isLoginRequired(status);
        }

        private static String messageOf(String status, String reason) {
            if (MeeTubeChannelRoute.isBotCheck(status, reason))
                return "YouTube pediu login (verificação anti-robô)";
            if ("LOGIN_REQUIRED".equals(status))
                return "YouTube pediu login para esta live";
            if ("LIVE_STREAM_OFFLINE".equals(status))
                return "live ainda não começou";
            if ("UNPLAYABLE".equals(status))
                return "live indisponível para visitante";
            return "playability " + status;
        }
    }

    /** Anti-robô com o freio ligado: nenhuma superfície pergunta
     * de novo até a espera acabar. */
    static final class BotCheck extends Playability {
        final long remainingMs;

        BotCheck(long remainingMs) {
            super("LOGIN_REQUIRED",
                    "Sign in to confirm you're not a bot");
            this.remainingMs = remainingMs;
        }
    }

    // Chaves do estado persistido (SharedPreferences "mosaico",
    // gravadas pelo MeeTubeEnginePlayer/MainActivity): visitorData
    // de uma semana e o freio anti-robô sobrevivem ao fechamento
    // do app, como no streams.ts da página.
    static final String PREF_VISITOR = "meetubeVisitor";
    static final String PREF_VISITOR_AT = "meetubeVisitorAt";
    static final String PREF_BOT_AT = "meetubeBotAt";
    static final String PREF_BOT_WAIT = "meetubeBotWait";
    static final String PREF_BOT_PASSED = "meetubeBotPassed";
    /* Beta198: cache de enderecos resolvidos persistido.
     * Antes era so memoria: fechar/abrir o app (ou atualizar)
     * reperguntava todas as quadras ao visitante de uma vez,
     * acordava o anti-robo e uma quadra ficava na espera --
     * na beta150, com o cache quente, carregou tudo. Agora a
     * reabertura toca do cache de 90 min sem perguntar nada. */
    static final String PREF_CACHE = "meetubeResolvedCache";

    private static final Pattern VISITOR =
            Pattern.compile("\"(Cg[A-Za-z0-9_%-]{20,})\"");
    /* Beta182: cache maior (30 -> 90 min) para pedir menos ao
     * visitante e nao acordar o anti-robo; endereco recusado
     * continua nunca voltando pelo cache (beta151). */
    static final long CACHE_MS = 90 * 60 * 1000L;
    /** Última pergunta ao visitante, de qualquer superfície:
     * o espaçamento é global, não por quadra. */
    private static volatile long lastGuestAskAt;
    private static final Map<String, Resolved> CACHE =
            new ConcurrentHashMap<>();
    private static final Map<String, Failure> FAILURES =
            new ConcurrentHashMap<>();
    private static final Object STATE_LOCK = new Object();
    private static volatile String visitorId = "";
    private static volatile long visitorAt;
    private static volatile long botAt;
    private static volatile long botWait;
    private static volatile int botPassed;

    private static final class Failure {
        final Exception error;
        final long at;

        Failure(Exception error, long at) {
            this.error = error;
            this.at = at;
        }
    }

    private MeeTubeStreamResolver() {}

    /** Estado persistido lido na abertura: só preenche o que a
     * memória ainda não tem mais novo. */
    static void initState(String visitor, long visitorAtMs,
                          long botAtMs, long botWaitMs, int passed) {
        synchronized (STATE_LOCK) {
            if (visitor != null && !visitor.isEmpty()
                    && visitorAtMs > visitorAt) {
                visitorId = visitor;
                visitorAt = visitorAtMs;
            }
            if (botAtMs > botAt) {
                botAt = botAtMs;
                // Freio antigo escalado (20/40/60 min) não
                // segura além do teto atual (beta150).
                botWait = MeeTubeChannelRoute
                        .clampBotWaitMs(botWaitMs);
                botPassed = Math.max(0, passed);
            }
        }
    }

    static String visitorId() { return visitorId; }
    static long visitorAt() { return visitorAt; }
    static long botAt() { return botAt; }
    static long botWait() { return botWait; }
    static int botPassed() { return botPassed; }

    /** Beta200: cache bom toca mesmo com freio ligado.
     * O host bloqueava o motor antes de criar o player,
     * entao o cache persistido da beta198 nunca era usado
     * na quadra em espera anti-robo. */
    static boolean hasUsableCache(String videoId) {
        Resolved cached = CACHE.get(videoId);
        return cached != null && System.currentTimeMillis()
                - cached.at < CACHE_MS;
    }

    static long botRemainingMs(long nowMs) {
        return MeeTubeChannelRoute.botWaitRemainingMs(
                botAt, botWait, nowMs);
    }

    private static boolean botKnown() {
        return botAt > 0 && (botWait > 0 || botPassed > 0);
    }

    private static BotCheck recordBotRefusal() {
        long now = System.currentTimeMillis();
        synchronized (STATE_LOCK) {
            botWait = MeeTubeChannelRoute.nextBotWaitMs(
                    botWait, botPassed);
            botAt = now;
            botPassed = 0;
            return new BotCheck(botWait);
        }
    }

    private static void recordGuestPassed() {
        synchronized (STATE_LOCK) {
            if (!botKnown()) return;
            botPassed++;
            botWait = 0;
            if (botPassed
                    >= MeeTubeChannelRoute.BOT_PASSES_TO_FORGET) {
                botAt = 0;
                botPassed = 0;
            }
        }
    }

    /**
     * Resolve provando o endereço, na disciplina do MeeTube:
     * VISIONOS primeiro; anti-robô ganha uma única nova
     * tentativa com visitorData novo e depois liga o freio
     * compartilhado; indisponível para o VISIONOS (infantil)
     * pergunta o IOS_PRODUCER; segmento numerado recusado prova
     * o HLS da mesma live e só então o IOS_PRODUCER. Nenhuma
     * superfície pergunta com o freio ligado, e a falha recente
     * da mesma live é compartilhada entre superfícies.
     */
    static Resolved resolve(String videoId, boolean forceFresh)
            throws Exception {
        return resolve(videoId, forceFresh, false, false);
    }

    /** Beta151: addressesRefused = o segmento recusou o
     * endereço em cache (403 tocando) — cache jovem não o
     * devolve de novo. urgent = quadra tocando renovando no
     * buffer que resta — sem dormir no espaçamento nem
     * atrás da falha compartilhada por 30 s. Sintonia fria
     * segue com cache, falha e espaçamento da beta150. */
    static Resolved resolve(String videoId, boolean forceFresh,
                            boolean addressesRefused,
                            boolean urgent) throws Exception {
        long now = System.currentTimeMillis();
        Resolved cached = CACHE.get(videoId);
        boolean cacheUsable = cached != null
                && now - cached.at < CACHE_MS;
        // Beta202: endereço recusado (403) nunca volta pelo
        // cache, em qualquer idade e com ou sem pedido fresco
        // — a condição antiga, um OU de três termos, devolvia
        // o cache morto pelo termo "sem pedido fresco" mesmo
        // com addressesRefused. E sai do cache compartilhado:
        // irmã da mesma live não recebe o endereço morto.
        if (addressesRefused && cached != null)
            CACHE.remove(videoId, cached);
        if (cacheUsable && MeeTubeChannelRoute
                .cachedResolutionReturned(true, now - cached.at,
                        forceFresh, addressesRefused))
            return cached;
        // Falha recente da mesma live é compartilhada também
        // contra pedido fresco de outra superfície: reperguntar
        // o que acabou de falhar é a martelada que liga o
        // freio (beta150).
        Failure failure = FAILURES.get(videoId);
        if (failure != null
                && MeeTubeChannelRoute.sharedFailureBlocks(
                        now - failure.at, urgent))
            throw failure.error;
        long remaining = botRemainingMs(now);
        if (remaining > 0) {
            // Com o freio ligado nenhuma superfície pergunta —
            // e o pedido fresco não apaga o cache que outra
            // superfície ainda pode tocar. Cache recusado não
            // volta nem aqui (beta202): BotCheck leva a quadra
            // à ponte SABR/página, não ao endereço morto.
            if (cacheUsable && !forceFresh
                    && !addressesRefused) return cached;
            throw new BotCheck(remaining);
        }
        if (forceFresh) {
            CACHE.remove(videoId);
            FAILURES.remove(videoId);
        }
        paceGuestAsk(urgent);
        // Sondagem ao fim da espera: uma pergunta só, já com
        // visitorData novo (streams.ts), não a recusa primeiro.
        // Depois que uma passou, o visitorData que passou é o
        // que pergunta, como sempre — não um novo por pergunta.
        boolean probe = botKnown() && botPassed == 0;
        try {
            Resolved resolved = askGuest(videoId, probe);
            resolved.at = System.currentTimeMillis();
            CACHE.put(videoId, resolved);
            FAILURES.remove(videoId);
            recordGuestPassed();
            return resolved;
        } catch (BotCheck bot) {
            throw bot;
        } catch (LiveEnded ended) {
            // Live morta não fica no cache compartilhado:
            // quadra irmã reusaria os endereços dela por até
            // 90 min em vez de trocar para o próximo jornal
            // (beta218/beta20).
            CACHE.remove(videoId);
            throw ended;
        } catch (Exception e) {
            FAILURES.put(videoId, new Failure(e,
                    System.currentTimeMillis()));
            throw e;
        }
    }

    /** Espaçamento global entre perguntas ao visitante
     * (beta150): a fila de resolução é única, então esperar
     * aqui espaça quadras, prévias e tela cheia no mesmo
     * ritmo — nunca rajada paralela contra o YouTube. */
    private static void paceGuestAsk(boolean urgent)
            throws Exception {
        // Beta198: renovacao urgente nao fura mais o
        // espacamento (furo da beta151, depois da beta150 que
        // carregou tudo): quadra tocando tem buffer, esperar
        // o ritmo de 5 s nao apaga a imagem e nao martela.
        long delay = MeeTubeChannelRoute.guestAskDelayMs(
                lastGuestAskAt, System.currentTimeMillis(),
                false);
        if (delay > 0) Thread.sleep(delay);
        lastGuestAskAt = System.currentTimeMillis();
    }

    private static Resolved askGuest(String videoId, boolean probe)
            throws Exception {
        String visitor = visitor(probe);
        List<String> failures = new ArrayList<>();
        Resolved vision;
        try {
            vision = ask(videoId, visitor, 0);
        } catch (Playability refused) {
            if (refused.botCheck()) {
                if (probe) throw recordBotRefusal();
                // Uma única nova tentativa com visitorData novo.
                try {
                    vision = ask(videoId, visitor(true), 0);
                } catch (Playability again) {
                    if (again.botCheck()) throw recordBotRefusal();
                    throw again;
                }
            } else if ("UNPLAYABLE".equals(refused.status)) {
                failures.add("VISIONOS: " + refused.getMessage());
                return askProducer(videoId, visitor, failures,
                        refused);
            } else {
                throw refused;
            }
        }
        vision.client = "VISIONOS";
        try {
            probe(vision, 0);
            return vision;
        } catch (Exception segment) {
            failures.add("VISIONOS: " + segment.getMessage());
            return askProducer(videoId, visitor, failures, segment);
        }
    }

    private static Resolved askProducer(String videoId,
                                        String visitor,
                                        List<String> failures,
                                        Exception first)
            throws Exception {
        try {
            Resolved producer = ask(videoId, visitor, 1);
            producer.client = "IOS_PRODUCER";
            probe(producer, 1);
            return producer;
        } catch (Playability refused) {
            if (refused.botCheck()) throw recordBotRefusal();
            failures.add("IOS_PRODUCER: " + refused.getMessage());
            // A recusa que manda é a primeira (streams.ts): o
            // diagnóstico agregado viaja na mensagem.
            if (first instanceof Playability)
                throw new Playability(
                        ((Playability) first).status,
                        ((Playability) first).reasonText
                                + " [" + String.join("; ", failures)
                                + "]");
            throw new IllegalStateException(
                    String.join("; ", failures));
        } catch (LiveEnded ended) {
            throw ended;
        } catch (Exception e) {
            failures.add("IOS_PRODUCER: " + e.getMessage());
            throw new IllegalStateException(
                    String.join("; ", failures));
        }
    }

    /** Prova de segmento: áudio e vídeo numerados com cabeça da
     * live; recusados, o manifesto HLS da mesma live com
     * variante e segmento vivos vira a rota (hlsOnly). */
    private static void probe(Resolved resolved, int client)
            throws Exception {
        String agent = agentOf(client);
        Format audio = chooseAudio(resolved.audios);
        if (audio != null && !resolved.videos.isEmpty()) {
            try {
                probeSegment(audio.url, agent, true);
                Format video = chooseVideo(resolved.videos, 720);
                if (video != null)
                    probeSegment(video.url, agent, false);
                return;
            } catch (Exception numbered) {
                if (resolved.hls.isEmpty()) throw numbered;
                probeHls(resolved, agent);
                resolved.hlsOnly = true;
                return;
            }
        }
        if (!resolved.hls.isEmpty()) {
            probeHls(resolved, agent);
            resolved.hlsOnly = resolved.videos.isEmpty()
                    || resolved.audios.isEmpty();
            return;
        }
        throw new IllegalStateException("sem rota provada");
    }

    private static void probeSegment(String url, String agent,
                                     boolean needHead)
            throws Exception {
        HttpURLConnection connection = open(url, agent);
        try {
            int code = connection.getResponseCode();
            String head = connection.getHeaderField("X-Head-Seqnum");
            int read = readSome(connection);
            if (code < 200 || code >= 300 || read <= 0
                    || (needHead && head == null))
                throw new IllegalStateException(
                        "segmento recusado " + code);
        } finally {
            connection.disconnect();
        }
    }

    private static void probeHls(Resolved resolved, String agent)
            throws Exception {
        String manifest = get(resolved.hls, agent);
        String variant = lastUrlLine(manifest);
        if (variant.isEmpty())
            throw new IllegalStateException("HLS sem variante");
        String segment = lastUrlLine(get(variant, agent));
        if (segment.isEmpty())
            throw new IllegalStateException("HLS sem segmento");
        probeSegment(segment, agent, false);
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
        if (client == 1)
            return "com.google.ios.youtubeproducer/0.147.945 "
                    + "(iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)";
        return "Mozilla/5.0 (Macintosh; Intel Mac OS X 15_7_3) "
                + "AppleWebKit/605.1.15 (KHTML, like Gecko) "
                + "Version/26.0 Safari/605.1.15";
    }

    /** Cache persistido (beta198): JSON videoId -> resolucao
     * com carimbo; entrada vencida (>90 min) nao volta. */
    static String cacheToJson() {
        try {
            JSONObject root = new JSONObject();
            long now = System.currentTimeMillis();
            for (Map.Entry<String, Resolved> e : CACHE.entrySet()) {
                Resolved r = e.getValue();
                if (now - r.at >= CACHE_MS) continue;
                JSONObject item = new JSONObject();
                item.put("at", r.at);
                item.put("segment", r.segment);
                item.put("dvr", r.dvr);
                item.put("hls", r.hls);
                item.put("hlsOnly", r.hlsOnly);
                item.put("client", r.client);
                item.put("videos", formatsToJson(r.videos));
                item.put("audios", formatsToJson(r.audios));
                root.put(e.getKey(), item);
            }
            return root.toString();
        } catch (Exception e) {
            return "{}";
        }
    }

    private static JSONArray formatsToJson(List<Format> formats)
            throws Exception {
        JSONArray array = new JSONArray();
        for (Format f : formats) {
            JSONObject item = new JSONObject();
            item.put("itag", f.itag);
            item.put("url", f.url);
            item.put("mime", f.mime);
            item.put("width", f.width);
            item.put("height", f.height);
            item.put("fps", f.fps);
            item.put("bitrate", f.bitrate);
            item.put("length", f.length);
            item.put("duration", f.duration);
            if (f.init != null) item.put("init",
                    new JSONArray().put(f.init[0]).put(f.init[1]));
            if (f.index != null) item.put("index",
                    new JSONArray().put(f.index[0]).put(f.index[1]));
            item.put("lmt", f.lmt);
            item.put("xtags", f.xtags);
            item.put("track", f.track);
            item.put("drc", f.drc);
            item.put("channels", f.channels);
            array.put(item);
        }
        return array;
    }

    static void initCache(String json) {
        if (json == null || json.isEmpty()) return;
        try {
            JSONObject root = new JSONObject(json);
            long now = System.currentTimeMillis();
            java.util.Iterator<String> keys = root.keys();
            while (keys.hasNext()) {
                String videoId = keys.next();
                if (CACHE.containsKey(videoId)) continue;
                JSONObject item = root.optJSONObject(videoId);
                if (item == null) continue;
                long at = item.optLong("at", 0);
                if (at <= 0 || now - at >= CACHE_MS) continue;
                Resolved r = new Resolved();
                r.at = at;
                r.segment = item.optDouble("segment", 0);
                r.dvr = item.optDouble("dvr", 0);
                r.hls = item.optString("hls", "");
                r.hlsOnly = item.optBoolean("hlsOnly", false);
                r.client = item.optString("client", "");
                formatsFromJson(item.optJSONArray("videos"),
                        r.videos);
                formatsFromJson(item.optJSONArray("audios"),
                        r.audios);
                if (!r.videos.isEmpty() && !r.audios.isEmpty()
                        || !r.hls.isEmpty())
                    CACHE.put(videoId, r);
            }
        } catch (Exception ignored) {
            // Cache ilegivel = sintonia fria, nunca erro.
        }
    }

    private static void formatsFromJson(JSONArray array,
                                        List<Format> out) {
        if (array == null) return;
        for (int i = 0; i < array.length(); i++) {
            JSONObject item = array.optJSONObject(i);
            if (item == null) continue;
            Format f = new Format();
            f.itag = item.optInt("itag", 0);
            f.url = item.optString("url", "");
            if (f.url.isEmpty()) continue;
            f.mime = item.optString("mime", "");
            f.width = item.optInt("width", 0);
            f.height = item.optInt("height", 0);
            f.fps = item.optInt("fps", 0);
            f.bitrate = item.optInt("bitrate", 0);
            f.length = item.optLong("length", 0);
            f.duration = item.optDouble("duration", 0);
            JSONArray init = item.optJSONArray("init");
            if (init != null && init.length() == 2)
                f.init = new long[] { init.optLong(0),
                        init.optLong(1) };
            JSONArray index = item.optJSONArray("index");
            if (index != null && index.length() == 2)
                f.index = new long[] { index.optLong(0),
                        index.optLong(1) };
            f.lmt = item.optString("lmt", "");
            f.xtags = item.optString("xtags", "");
            f.track = item.optString("track", "");
            f.drc = item.optBoolean("drc", false);
            f.channels = item.optInt("channels", 0);
            out.add(f);
        }
    }

    /** visitorData guardado por uma semana; novo só quando
     * vence ou quando o anti-robô pede a única nova tentativa. */
    private static String visitor(boolean fresh) throws Exception {
        if (!fresh && !visitorId.isEmpty()
                && System.currentTimeMillis() - visitorAt
                        < 7L * 24 * 3600 * 1000)
            return visitorId;
        String body = get("https://www.youtube.com/sw.js_data",
                agentOf(0));
        Matcher matcher = VISITOR.matcher(body);
        if (!matcher.find())
            throw new IllegalStateException("sem visitorData");
        synchronized (STATE_LOCK) {
            visitorId = matcher.group(1);
            visitorAt = System.currentTimeMillis();
            return visitorId;
        }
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

    /** Parse da resposta do player (testável sem rede): status e
     * motivo da recusa preservados, nunca só o código. */
    static Resolved parse(JSONObject root) throws Exception {
        JSONObject status = root.optJSONObject("playabilityStatus");
        String state = status == null ? "" : status.optString("status");
        String reason = status == null ? "" : status.optString("reason");
        JSONObject details = root.optJSONObject("videoDetails");
        boolean live = details != null && details.optBoolean("isLive");
        if (!"OK".equals(state))
            throw new Playability(state, reason);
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
        // Live sem approxDurationMs: optDouble sem
        // fallback devolve NaN, e o JSONObject recusa
        // NaN ("Forbidden numeric value: NaN") — a
        // primeira sintonia morria sempre e só a
        // segunda, por HLS, entrava (vídeo do Helber
        // na beta140, TN↔C5N em Canais). Duração
        // ausente é 0, como o resto do parse.
        format.duration = item.optDouble(
                "approxDurationMs", 0) / 1000.0;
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
        // Quadra (teto <= 720p, beta156): fps limitado a 30
        // e codec manda antes do fps — 720p30 AVC é o
        // caminho seguro do Stick; 720p60 VP9/AV1 ganhava
        // de 720p30 AVC e a quadra nascia pesada ao lado
        // das irmãs. Tela cheia mantém altura/fps primeiro.
        boolean tile = maxHeight > 0 && maxHeight <= 720;
        List<Format> sorted = new ArrayList<>(videos);
        if (tile) {
            List<Format> calm = new ArrayList<>();
            for (Format f : sorted)
                if (f.fps <= 31) calm.add(f);
            if (!calm.isEmpty()) sorted = calm;
            sorted.sort(Comparator
                    .comparingInt((Format f) -> f.height)
                    .thenComparingInt(
                            MeeTubeStreamResolver::codecRank)
                    .thenComparingInt(f -> f.fps)
                    .thenComparingInt(f -> f.bitrate)
                    .reversed());
        } else {
            sorted.sort(Comparator
                    .comparingInt((Format f) -> f.height)
                    .thenComparingInt(f -> f.fps)
                    .thenComparingInt(
                            MeeTubeStreamResolver::codecRank)
                    .thenComparingInt(f -> f.bitrate)
                    .reversed());
        }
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
        load.put("volume", finite(volume));
        if (!resolved.hls.isEmpty()
                && (preferHls || resolved.hlsOnly
                        || resolved.videos.isEmpty()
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
                .put("segment", finite(resolved.segment))
                .put("dvr", finite(resolved.dvr)));
        return load;
    }

    /** Número que vai para o JSON da carga nunca é NaN nem
     * infinito: o JSONObject do Android recusa os dois
     * ("Forbidden numeric value") e a sintonia morre antes
     * de começar (beta141). Ausente/inválido vira 0. */
    static double finite(double value) {
        return Double.isFinite(value) && value > 0 ? value : 0;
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
        sent.put("duration", finite(format.duration));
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
