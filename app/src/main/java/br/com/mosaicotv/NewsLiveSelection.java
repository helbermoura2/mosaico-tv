package br.com.mosaicotv;

import java.util.Map;

/** Joins a reviewed live-video snapshot to the exact approved catalog identity. */
final class NewsLiveSelection {
    static String verifiedVideoId(NewsCatalog.Entry entry,
                                  Map<String, NewsLiveSnapshot.Live> snapshot) {
        if (entry == null || snapshot == null || entry.youtubeChannelId.isEmpty())
            return "";
        NewsLiveSnapshot.Live live = snapshot.get(entry.id);
        if (live == null || !entry.youtubeChannelId.equals(live.channelId))
            return "";
        return live.videoId;
    }

    private NewsLiveSelection() {}
}
