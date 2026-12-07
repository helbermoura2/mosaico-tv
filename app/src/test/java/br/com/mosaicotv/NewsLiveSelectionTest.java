package br.com.mosaicotv;

import org.junit.Test;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import static org.junit.Assert.assertEquals;

/** Unit tests for the snapshot-to-catalog join by stable channel id. */
public class NewsLiveSelectionTest {

    private static final String CHANNEL_ID = "UC1234567890123456789012";
    private static final String VIDEO_ID = "dQw4w9WgXcQ";

    private static NewsCatalog.Entry entry() {
        return new NewsCatalog.Entry("AR:TN", "TN", "AR", "", CHANNEL_ID,
                Collections.emptyList());
    }

    private static Map<String, NewsLiveSnapshot.Live> snapshot(String channelId) {
        Map<String, NewsLiveSnapshot.Live> map = new HashMap<>();
        map.put("AR:TN", new NewsLiveSnapshot.Live(channelId, VIDEO_ID));
        return map;
    }

    @Test
    public void returnsVerifiedVideoForMatchingChannel() {
        assertEquals(VIDEO_ID, NewsLiveSelection.verifiedVideoId(entry(), snapshot(CHANNEL_ID)));
    }

    @Test
    public void returnsNewVideoIdWhenLiveChangesForSameChannel() {
        // Same catalog id, new live: the favorite survives because the join
        // key is the catalog id, never the video id.
        Map<String, NewsLiveSnapshot.Live> changed = new HashMap<>();
        changed.put("AR:TN", new NewsLiveSnapshot.Live(CHANNEL_ID, "NEWVIDEO123"));
        assertEquals("NEWVIDEO123", NewsLiveSelection.verifiedVideoId(entry(), changed));
    }

    @Test
    public void rejectsSnapshotForAnotherChannel() {
        assertEquals("", NewsLiveSelection.verifiedVideoId(
                entry(), snapshot("UC9999999999999999999999")));
    }

    @Test
    public void returnsEmptyWhenChannelIsNotInSnapshot() {
        assertEquals("", NewsLiveSelection.verifiedVideoId(
                entry(), Collections.singletonMap("CL:CHV",
                        new NewsLiveSnapshot.Live(CHANNEL_ID, VIDEO_ID))));
    }

    @Test
    public void returnsEmptyForNullSnapshot() {
        assertEquals("", NewsLiveSelection.verifiedVideoId(entry(), null));
    }

    @Test
    public void returnsEmptyForNullEntry() {
        assertEquals("", NewsLiveSelection.verifiedVideoId(null, snapshot(CHANNEL_ID)));
    }
}
