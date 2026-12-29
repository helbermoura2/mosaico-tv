package br.com.mosaicotv;

import java.net.URI;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Playback decision for the international news catalog.
 * Priority: a verified live video from the reviewed snapshot plays through the
 * MeeTube engine without its page (the official YouTube player was removed in
 * beta135); otherwise an approved HTTPS HLS/DASH manifest may use the native
 * player. Never feed YouTube watch/live pages to Media3: they are not media
 * manifests.
 */
final class NewsPlaybackPolicy {
    // Exceção beta171 para a Globo SP indicada via FreeTV.
    private static final String GLOBO_SP =
            "https://cdn-6.nxplay.com.br/GLOBO_SP_TK/index.m3u8";

    private static final String RECORD =
            "https://cdn-6.nxplay.com.br/RECORD_SP/index.m3u8";

    // HLS oficiais da EBC verificados ao vivo (2026-12-29): tocam
    // direto no player nativo sem cair no anti-robô do YouTube.
    static final String TV_BRASIL_HLS =
            "https://tvbrasil-stream.ebc.com.br/index.m3u8";
    static final String CANAL_GOV_HLS =
            "https://canalgov-stream.ebc.com.br/index.m3u8";

    // Beta201: HLS oficial da emissora provado manifest+segmento
    // (2026-12-28): TN da API do player Clarin (geoblock vazio) e
    // T13 do CDN dps.live/rudo. So reserva em selectNative(): a
    // live verificada do YouTube continua primeiro em select().
    static final String TN_HLS =
            "https://live-01-01-tn.vodgc.net/TN_DAI_Beta/index.m3u8";
    static final String T13_HLS =
            "https://redirector.dps.live/hls/t13/playlist.m3u8";

    private static String preferredSource(NewsCatalog.Entry channel) {
        if (channel == null || !channel.tvAberta) return "";
        if ("BR:Globo".equals(channel.id)) return GLOBO_SP;
        if ("BR:Record".equals(channel.id)) return RECORD;
        if ("BR:TV Brasil".equals(channel.id)) return TV_BRASIL_HLS;
        if ("BR:Canal Gov".equals(channel.id)) return CANAL_GOV_HLS;
        return "";
    }

    static String pageAfterFailure(NewsCatalog.Entry channel, String url) {
        String source = preferredSource(channel);
        if (source.isEmpty() || !source.equals(url)) return "";
        return TvAbertaChannels.livePageUrl(channel.id, channel.officialPageUrl);
    }

    enum Kind { UNAVAILABLE, YOUTUBE_PENDING, YOUTUBE, DAILYMOTION, HLS, DASH, OFFICIAL_PAGE }
    static final class Decision {
        final Kind kind;
        final String url;
        final String videoId;
        final String stableId;
        Decision(Kind kind, String url, String videoId, String stableId) {
            this.kind = kind;
            this.url = url;
            this.videoId = videoId;
            this.stableId = stableId;
        }
        String pageStatus() {
            return TvAbertaChannels.BAND_EMBED.equals(url) ? "Band · VidKS"
                    : TvAbertaChannels.PAGE_STATUS;
        }
        boolean embedded() { return kind == Kind.YOUTUBE || kind == Kind.DAILYMOTION; }
        boolean playable() {
            return embedded() || kind == Kind.HLS || kind == Kind.DASH
                    || kind == Kind.OFFICIAL_PAGE;
        }
        boolean officialPage() { return kind == Kind.OFFICIAL_PAGE; }
    }

    /** Decision without a reviewed snapshot: YouTube lives stay pending. */
    static Decision select(NewsCatalog.Entry channel) {
        return select(channel, Collections.emptyMap());
    }

    /** Snapshot-aware decision. The snapshot joins by stable catalog id, so a
     * changed video_id for the same channel is picked up on the next start. */
    static Decision select(NewsCatalog.Entry channel,
                           Map<String, NewsLiveSnapshot.Live> snapshot) {
        String stable = channel.stableKey();
        if (!preferredSource(channel).isEmpty()) return selectNative(channel);
        String verifiedVideo = NewsLiveSelection.verifiedVideoId(channel, snapshot);
        if (!verifiedVideo.isEmpty())
            return new Decision(Kind.YOUTUBE, "", verifiedVideo, stable);
        if (channel.panamericanaEmbed)
            return new Decision(Kind.DAILYMOTION, "", YouTubeTilePlayer.PANAMERICANA_VIDEO, stable);
        if ("BR:TV Gazeta".equals(channel.id))
            return new Decision(Kind.DAILYMOTION, "", YouTubeTilePlayer.TV_GAZETA_VIDEO, stable);
        return selectNative(channel);
    }

    static Decision selectNative(NewsCatalog.Entry channel) {
        String stable = channel.stableKey();
        String source = preferredSource(channel);
        if (!source.isEmpty())
            return new Decision(TvAbertaChannels.BAND_EMBED.equals(source)
                    ? Kind.OFFICIAL_PAGE : Kind.HLS, source, "", stable);
        // Sem isso TN/T13 caiam no YouTube anti-robo e uma
        // quadra sempre esperava.
        if ("AR:TN".equals(channel.id))
            return new Decision(Kind.HLS, TN_HLS, "", stable);
        if ("CL:T13".equals(channel.id))
            return new Decision(Kind.HLS, T13_HLS, "", stable);
        List<String> fallbacks = channel.fallbacks;
        for (String candidate : fallbacks) {
            try {
                URI uri = URI.create(candidate);
                if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null
                        || uri.getUserInfo() != null || uri.getFragment() != null) continue;
                String path = uri.getPath().toLowerCase(Locale.ROOT);
                if (path.endsWith(".m3u8")) return new Decision(Kind.HLS, candidate, "", stable);
                if (path.endsWith(".mpd")) return new Decision(Kind.DASH, candidate, "", stable);
            } catch (IllegalArgumentException ignored) {
                // Reject malformed catalog URL.
            }
        }
        // Sem live verificada nem HLS aprovado: página oficial
        // da emissora (TV Aberta trial) é a rota honesta — login
        // gratuito quando exigido pela emissora.
        String livePage = TvAbertaChannels.livePageUrl(
                channel.id, channel.officialPageUrl);
        if (!livePage.isEmpty())
            return new Decision(Kind.OFFICIAL_PAGE, livePage, "", stable);
        return new Decision(channel.youtubeChannelId.isEmpty()
                ? Kind.UNAVAILABLE : Kind.YOUTUBE_PENDING, "", "", stable);
    }

    private NewsPlaybackPolicy() {}
}
