package br.com.mosaicotv;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Payload da ponte SABR única (beta202): o JSON serializável
 * que a página oculta do MeeTube devolve de
 * window.meetubeSabrResolve (app.js) — formatos de vídeo,
 * formatos de áudio da faixa escolhida, live {segment,dvr} e
 * o objeto sabr {url,config,client} da sessão autenticada.
 * Aqui ele vira a carga do NativeVideo.beginHost/renewHost,
 * o mesmo contrato que a página entrega ao motor dela
 * (native.js: video/audio/v/a/live + sabr, formato SABR sem
 * url, com itag/lmt/xtags/track/drc). Seleção com o teto da
 * superfície: quadra/prévia em até 720p30 (fps até 31, codec
 * seguro do Stick antes de fps, como a rota do visitante da
 * beta156), tela cheia no teto dela. Classe pura, sem
 * Android: parse, seleção e carga provados em teste unitário.
 */
final class MeeTubeSabrPayload {
    /** Ponte recusou ou payload inutilizável: status e motivo
     * preservados para o host cair na página/HLS de sempre
     * com diagnóstico honesto, nunca tela morta. */
    static final class SabrError extends Exception {
        final String status;

        SabrError(String status, String reason) {
            super(reason == null || reason.isEmpty()
                    ? status : status + " · " + reason);
            this.status = status == null || status.isEmpty()
                    ? "ERROR" : status;
        }
    }

    private MeeTubeSabrPayload() {}

    /**
     * Carga SABR do motor a partir do payload da ponte.
     * Erro da ponte ({ok:false,status,reason}), sessão sem
     * url/config, live sem segmento ou nenhum par
     * vídeo/áudio utilizável viram SabrError — o chamador
     * decide o fallback, aqui nada é inventado.
     */
    /** A ponte confirmou que a live acabou (live.over) */
    static boolean liveOver(JSONObject payload) {
        if (payload == null
                || !payload.optBoolean("ok", false))
            return false;
        JSONObject live = payload.optJSONObject("live");
        return live != null && live.optBoolean("over", false);
    }

    static JSONObject loadJson(JSONObject payload, int maxHeight,
                               double volume) throws Exception {
        if (payload == null)
            throw new SabrError("NO_REPLY", "ponte sem resposta");
        if (!payload.optBoolean("ok", false))
            throw new SabrError(payload.optString("status"),
                    payload.optString("reason"));
        JSONObject sabr = payload.optJSONObject("sabr");
        if (sabr == null || sabr.optString("url").isEmpty()
                || sabr.optString("config").isEmpty())
            throw new SabrError("NO_SABR", "sessão SABR incompleta");
        JSONObject live = payload.optJSONObject("live");
        double segment = live == null ? 0
                : MeeTubeStreamResolver.finite(
                        live.optDouble("segment", 0));
        if (segment <= 0)
            throw new SabrError("NO_SABR", "live sem segmento");
        List<MeeTubeStreamResolver.Format> videos =
                formats(payload.optJSONArray("videos"), true);
        List<MeeTubeStreamResolver.Format> audios =
                formats(payload.optJSONArray("audios"), false);
        MeeTubeStreamResolver.Format video =
                chooseSabrVideo(videos, maxHeight);
        MeeTubeStreamResolver.Format audio =
                MeeTubeStreamResolver.chooseAudio(audios);
        if (video == null || audio == null)
            throw new SabrError("NO_SABR",
                    "sem par vídeo/áudio SABR");
        JSONObject load = new JSONObject();
        load.put("g", 1);
        load.put("rate", 1);
        load.put("volume", MeeTubeStreamResolver.finite(volume));
        load.put("video", new JSONArray().put(sent(video)));
        load.put("audio", new JSONArray().put(sent(audio)));
        load.put("v", 0);
        load.put("a", 0);
        load.put("live", new JSONObject()
                .put("segment", segment)
                .put("dvr", MeeTubeStreamResolver.finite(
                        live.optDouble("dvr", 0)))
                .put("over", live.optBoolean("over", false)));
        // Só url/config/client atravessam para o motor, como
        // no native.js da página; nada além disso é lido.
        JSONObject session = new JSONObject()
                .put("url", sabr.optString("url"))
                .put("config", sabr.optString("config"));
        JSONObject client = sabr.optJSONObject("client");
        if (client != null) session.put("client", client);
        load.put("sabr", session);
        return load;
    }

    /**
     * Melhor vídeo SABR até o teto da superfície: altura até
     * o cap e, em teto de quadra (≤720p), fps até 31 — 720p60
     * VP9/AV1 ao lado das irmãs era o peso que a beta156 tirou
     * da rota do visitante e da página; na ponte vale igual.
     * Sem candidato no teto, o menor acima dele (live que só
     * nasce alta não fica preta por causa do teto), e sem
     * candidato calmo, o de menor fps dentro do teto.
     */
    static MeeTubeStreamResolver.Format chooseSabrVideo(
            List<MeeTubeStreamResolver.Format> videos,
            int maxHeight) {
        if (videos == null || videos.isEmpty()) return null;
        int cap = maxHeight > 0 ? maxHeight : 720;
        List<MeeTubeStreamResolver.Format> inCap = new ArrayList<>();
        for (MeeTubeStreamResolver.Format f : videos)
            if (f.height > 0 && f.height <= cap) inCap.add(f);
        List<MeeTubeStreamResolver.Format> pool =
                inCap.isEmpty() ? videos : inCap;
        if (cap <= 720) {
            List<MeeTubeStreamResolver.Format> calm =
                    new ArrayList<>();
            for (MeeTubeStreamResolver.Format f : pool)
                if (f.fps <= 31) calm.add(f);
            if (!calm.isEmpty()) pool = calm;
        }
        // Mesma ordem da rota do visitante (altura, codec
        // seguro, fps, bitrate na quadra): uma política só.
        return MeeTubeStreamResolver.chooseVideo(pool, cap);
    }

    /** Formatos utilizáveis do payload: vídeo AVC/VP9/AV1 SDR
     * (HDR fora, como no visitante — o Stick e a quadra não
     * tratam HDR e sempre há SDR ao lado na live), áudio
     * AAC/Opus estéreo. Formato sem itag/mime não entra:
     * o SabrLive nomeia o formato pelo itag. */
    private static List<MeeTubeStreamResolver.Format> formats(
            JSONArray array, boolean video) {
        List<MeeTubeStreamResolver.Format> out = new ArrayList<>();
        if (array == null) return out;
        for (int i = 0; i < array.length(); i++) {
            JSONObject item = array.optJSONObject(i);
            if (item == null) continue;
            MeeTubeStreamResolver.Format f =
                    new MeeTubeStreamResolver.Format();
            f.itag = item.optInt("itag", 0);
            f.mime = item.optString("mime", "");
            if (f.itag <= 0 || f.mime.isEmpty()) continue;
            f.width = item.optInt("width", 0);
            f.height = item.optInt("height", 0);
            f.fps = item.optInt("fps", 0);
            f.bitrate = item.optInt("bitrate", 0);
            f.length = item.optLong("length", 0);
            f.duration = item.optDouble("duration", 0);
            f.init = range(item.opt("init"));
            f.index = range(item.opt("index"));
            f.lmt = item.optString("lmt", "");
            f.xtags = item.optString("xtags", "");
            f.track = item.optString("track", "");
            f.drc = item.optBoolean("drc", false);
            f.channels = item.optInt("channels", 0);
            if (video) {
                if (!f.video() || !(f.avc() || f.vp9() || f.av1()))
                    continue;
                if (f.mime.contains("vp09.02")
                        || f.mime.contains("eotf=")
                        || f.mime.matches(
                                ".*av01\\.\\d+\\.\\d+[MH]\\.10.*"))
                    continue;
            } else {
                if (f.video() || !(f.aac() || f.opus())
                        || f.channels > 2)
                    continue;
            }
            out.add(f);
        }
        return out;
    }

    /** init/index como [start,end] (ponte) ou {start,end}
     * (formato cru da página): os dois leem igual. */
    private static long[] range(Object value) {
        if (value instanceof JSONArray) {
            JSONArray array = (JSONArray) value;
            if (array.length() != 2) return null;
            return new long[] { array.optLong(0),
                    array.optLong(1) };
        }
        if (value instanceof JSONObject) {
            JSONObject object = (JSONObject) value;
            return new long[] { object.optLong("start"),
                    object.optLong("end") };
        }
        return null;
    }

    /** Formato como o native.js entrega ao motor em SABR
     * (sentBySabr): sem url — quem busca o segmento é a
     * sessão, nomeando itag/lmt/xtags/track/drc. Número
     * sempre finito (beta141: NaN mata a sintonia). */
    private static JSONObject sent(
            MeeTubeStreamResolver.Format f) throws Exception {
        JSONObject sent = new JSONObject();
        sent.put("itag", f.itag);
        sent.put("url", "");
        sent.put("mime", f.mime);
        sent.put("width", f.width);
        sent.put("height", f.height);
        sent.put("lines", f.height);
        sent.put("fps", f.fps);
        sent.put("bitrate", f.bitrate);
        sent.put("length", f.length);
        sent.put("duration",
                MeeTubeStreamResolver.finite(f.duration));
        if (f.init != null)
            sent.put("init", new JSONArray()
                    .put(f.init[0]).put(f.init[1]));
        if (f.index != null)
            sent.put("index", new JSONArray()
                    .put(f.index[0]).put(f.index[1]));
        sent.put("lmt", f.lmt);
        sent.put("xtags", f.xtags);
        sent.put("track", f.track);
        sent.put("drc", f.drc);
        sent.put("channels", f.channels);
        return sent;
    }

    /**
     * Valor bruto do evaluateJavascript desembrulhado: a
     * WebView devolve a string JSON-quotada ("\"{...}\"") ou
     * "null". Devolve o texto de dentro, ou null quando a
     * página ainda não respondeu — o poll da ponte decide
     * esperar ou desistir pelo prazo, não por este parse.
     */
    static String unquote(String evaluated) {
        if (evaluated == null) return null;
        String trimmed = evaluated.trim();
        if (trimmed.isEmpty() || "null".equals(trimmed))
            return null;
        try {
            Object value = new JSONArray("[" + trimmed + "]")
                    .opt(0);
            return value instanceof String ? (String) value : null;
        } catch (Exception e) {
            return null;
        }
    }
}
