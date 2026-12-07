package br.com.mosaicotv;

import java.net.URI;
import java.util.List;
import java.util.Locale;

/**
 * Playback decision for the international news catalog.
 * Never feed YouTube watch/live pages to Media3: they are not media manifests.
 * Only explicit approved HTTPS HLS/DASH manifests can use the native player.
 */
final class NewsPlaybackPolicy {
    enum Kind { UNAVAILABLE, YOUTUBE_PENDING, HLS, DASH }
    static final class Decision {
        final Kind kind;
        final String url;
        final String stableId;
        Decision(Kind kind, String url, String stableId) {
            this.kind = kind;
            this.url = url;
            this.stableId = stableId;
        }
        boolean playable() { return kind == Kind.HLS || kind == Kind.DASH; }
    }

    static Decision select(NewsCatalog.Entry channel) {
        String stable = channel.stableKey();
        // A YouTube channel identity alone does not prove an active live.
        // Use an approved native fallback while the official live is unresolved.
        // Once a verified live-video resolver is integrated, it must take priority.
        List<String> fallbacks = channel.fallbacks;
        for (String candidate : fallbacks) {
            try {
                URI uri = URI.create(candidate);
                if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null
                        || uri.getUserInfo() != null || uri.getFragment() != null) continue;
                String path = uri.getPath().toLowerCase(Locale.ROOT);
                if (path.endsWith(".m3u8")) return new Decision(Kind.HLS, candidate, stable);
                if (path.endsWith(".mpd")) return new Decision(Kind.DASH, candidate, stable);
            } catch (IllegalArgumentException ignored) {
                // Reject malformed catalog URL.
            }
        }
        return new Decision(channel.youtubeChannelId.isEmpty()
                ? Kind.UNAVAILABLE : Kind.YOUTUBE_PENDING, "", stable);
    }

    private NewsPlaybackPolicy() {}
}
