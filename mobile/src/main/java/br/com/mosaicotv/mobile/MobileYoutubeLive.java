package br.com.mosaicotv.mobile;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Live oficial do YouTube no Mosaico Mobile (CNN Brasil e afins).
 *
 * A CNN Brasil não tem HLS oficial aberto: o sinal oficial gratuito é a
 * live do canal dela no YouTube, a mesma que o Mosaico TV toca resolvendo
 * o video_id pelo snapshot do IPTV-Stream-Lab. Desde a beta13 quem toca
 * no celular é o motor do MeeTube embutido, igual à TV, sem propaganda:
 * o player oficial incorporado com Referer das betas 8/9 foi arrancado e
 * nunca é rota nem reserva. Aqui fica só a resolução do video_id vigente
 * pelo mesmo snapshot da TV. Nunca restream de terceiro.
 */
final class MobileYoutubeLive {

    static final String PREFIX = "youtube-live:";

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

}
