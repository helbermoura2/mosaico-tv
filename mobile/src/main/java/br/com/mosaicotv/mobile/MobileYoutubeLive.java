package br.com.mosaicotv.mobile;

import java.util.Collections;
import java.util.Map;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Live oficial do YouTube no Mosaico Mobile (beta7/beta8/beta9, CNN Brasil).
 *
 * A CNN Brasil não tem HLS oficial aberto: o sinal oficial gratuito é a
 * live do canal dela no YouTube, a mesma que o Mosaico TV toca resolvendo
 * o video_id pelo snapshot do IPTV-Stream-Lab. O mobile não tem o motor
 * MeeTube da TV, então aqui o video_id vigente vem do mesmo snapshot e
 * quem toca é o player oficial incorporado (embed liberado pelo canal).
 * Nunca restream de terceiro: a URL antiga da CNN no catálogo apontava
 * para um CDN não oficial que passou a responder 403/404.
 */
final class MobileYoutubeLive {

    static final String PREFIX = "youtube-live:";

    /**
     * Identidade do cliente exigida pelo player incorporado do YouTube.
     * Sem HTTP Referer o embed direto no WebView responde Erro 153
     * ("Erro de configuração do player de vídeo"), como na foto da beta7:
     * o WebView não manda Referer sozinho. A documentação oficial pede,
     * para embed carregado direto sem HTML local, loadUrl com o header
     * Referer em HTTPS cujo domínio é o applicationId do app.
     */
    static final String APP_ID = "br.com.mosaicotv.mobile";
    static final String REFERER = "https://" + APP_ID;
    static final String SNAPSHOT_URL =
            "https://raw.githubusercontent.com/helbermoura2/IPTV-Stream-Lab"
                    + "/main/reports/youtube-live-status.json";

    private MobileYoutubeLive() {}

    static boolean isYoutubeLive(String url) {
        return url != null && url.startsWith(PREFIX)
                && !channelId(url).isEmpty();
    }

    static String channelId(String url) {
        if (url == null || !url.startsWith(PREFIX)) return "";
        return url.substring(PREFIX.length()).trim();
    }

    /** video_id vigente do canal no snapshot, ou "" se não estiver ao vivo. */
    static String videoIdFromSnapshot(String json, String youtubeChannelId) {
        if (json == null || youtubeChannelId == null
                || youtubeChannelId.isEmpty()) return "";
        try {
            JSONObject root = new JSONObject(json);
            if (root.optInt("schema_version", -1) != 1) return "";
            JSONArray lives = root.optJSONArray("lives");
            if (lives == null) return "";
            for (int i = 0; i < lives.length(); i++) {
                JSONObject live = lives.optJSONObject(i);
                if (live == null) continue;
                if (!youtubeChannelId.equals(
                        live.optString("youtube_channel_id"))) continue;
                String videoId = live.optString("video_id").trim();
                return isVideoId(videoId) ? videoId : "";
            }
        } catch (Exception ignored) {
            // Snapshot ilegível: sem live, nunca inventar video_id.
        }
        return "";
    }

    static boolean isVideoId(String videoId) {
        if (videoId == null || videoId.length() != 11) return false;
        for (int i = 0; i < videoId.length(); i++) {
            char c = videoId.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
                    || (c >= '0' && c <= '9') || c == '-' || c == '_';
            if (!ok) return false;
        }
        return true;
    }

    /** Player oficial incorporado, autoplay na live, sem vídeos relacionados. */
    static String embedUrl(String videoId, boolean muted) {
        return "https://www.youtube.com/embed/" + videoId
                + "?autoplay=1&playsinline=1&rel=0&controls=0&disablekb=1&fs=0&iv_load_policy=3"
                + "&origin=https%3A%2F%2F" + APP_ID
                + "&widget_referrer=https%3A%2F%2F" + APP_ID
                + (muted ? "&mute=1" : "");
    }

    /** Header obrigatório em todo carregamento do embed (Erro 153 sem ele). */
    static Map<String, String> embedHeaders() {
        return Collections.singletonMap("Referer", REFERER);
    }
}
