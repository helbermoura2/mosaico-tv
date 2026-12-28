package br.com.mosaicotv;

import org.junit.Test;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/** Unit tests for the playback decision: verified YouTube live first, then an
 * approved HLS/DASH fallback, never a YouTube page in the native player. */
public class NewsPlaybackPolicyTest {

    private static final String CHANNEL_ID = "UC1234567890123456789012";
    private static final String VIDEO_ID = "dQw4w9WgXcQ";

    // Fixture generico de proposito: AR:TN e CL:T13 tem HLS
    // oficial de reserva na politica (beta201), entao usar um
    // deles aqui atropelava fallback/pending/unavailable e
    // derrubava 6 testes no Validate #168.
    private static NewsCatalog.Entry entry(String youtubeChannelId, String... fallbacks) {
        return entryWithId("XX:TEST", youtubeChannelId, fallbacks);
    }

    private static NewsCatalog.Entry entryWithId(String id, String youtubeChannelId,
                                                 String... fallbacks) {
        return new NewsCatalog.Entry(id, "Test", "XX", "https://example.com/logo.png",
                youtubeChannelId, java.util.Arrays.asList(fallbacks));
    }

    private static Map<String, NewsLiveSnapshot.Live> snapshot(String channelId, String videoId) {
        return snapshotFor("XX:TEST", channelId, videoId);
    }

    private static Map<String, NewsLiveSnapshot.Live> snapshotFor(
            String catalogId, String channelId, String videoId) {
        Map<String, NewsLiveSnapshot.Live> map = new HashMap<>();
        map.put(catalogId, new NewsLiveSnapshot.Live(channelId, videoId));
        return map;
    }

    @Test
    public void verifiedLiveWinsOverFallback() {
        NewsPlaybackPolicy.Decision decision = NewsPlaybackPolicy.select(
                entry(CHANNEL_ID, "https://example.com/test.m3u8"), snapshot(CHANNEL_ID, VIDEO_ID));
        assertEquals(NewsPlaybackPolicy.Kind.YOUTUBE, decision.kind);
        assertEquals(VIDEO_ID, decision.videoId);
        assertEquals("news:XX:TEST", decision.stableId);
        assertTrue(decision.playable());
    }

    @Test
    public void changedVideoIdForSameChannelStillResolvesByStableId() {
        // The live changed: same catalog id, new video id. The favorite and
        // the tile are keyed by the catalog id, so the new live is picked up
        // without re-favoriting anything.
        String newVideoId = "NEWVIDEO123";
        NewsPlaybackPolicy.Decision decision = NewsPlaybackPolicy.select(
                entry(CHANNEL_ID, "https://example.com/test.m3u8"),
                snapshot(CHANNEL_ID, newVideoId));
        assertEquals(NewsPlaybackPolicy.Kind.YOUTUBE, decision.kind);
        assertEquals(newVideoId, decision.videoId);
        assertEquals("news:XX:TEST", decision.stableId);
        assertTrue(decision.playable());
    }

    @Test
    public void snapshotForAnotherChannelDoesNotVerify() {
        NewsPlaybackPolicy.Decision decision = NewsPlaybackPolicy.select(
                entry(CHANNEL_ID, "https://example.com/test.m3u8"),
                snapshot("UC9999999999999999999999", VIDEO_ID));
        assertEquals(NewsPlaybackPolicy.Kind.HLS, decision.kind);
        assertEquals("https://example.com/test.m3u8", decision.url);
    }

    @Test
    public void hlsFallbackWhenNoVerifiedLive() {
        NewsPlaybackPolicy.Decision decision = NewsPlaybackPolicy.select(
                entry(CHANNEL_ID, "https://example.com/test.m3u8"),
                Collections.emptyMap());
        assertEquals(NewsPlaybackPolicy.Kind.HLS, decision.kind);
        assertTrue(decision.playable());
    }

    @Test
    public void dashFallbackWhenNoVerifiedLive() {
        NewsPlaybackPolicy.Decision decision = NewsPlaybackPolicy.select(
                entry(CHANNEL_ID, "https://example.com/test.mpd"), Collections.emptyMap());
        assertEquals(NewsPlaybackPolicy.Kind.DASH, decision.kind);
        assertTrue(decision.playable());
    }

    @Test
    public void withoutSnapshotYouTubeStaysPending() {
        NewsPlaybackPolicy.Decision decision = NewsPlaybackPolicy.select(entry(CHANNEL_ID));
        assertEquals(NewsPlaybackPolicy.Kind.YOUTUBE_PENDING, decision.kind);
        assertTrue(!decision.playable());
    }

    @Test
    public void withoutSnapshotFallbackStillPlays() {
        NewsPlaybackPolicy.Decision decision =
                NewsPlaybackPolicy.select(entry(CHANNEL_ID, "https://example.com/test.m3u8"));
        assertEquals(NewsPlaybackPolicy.Kind.HLS, decision.kind);
    }

    @Test
    public void noYouTubeIdentityAndNoFallbackIsUnavailable() {
        NewsPlaybackPolicy.Decision decision =
                NewsPlaybackPolicy.select(entry(""), Collections.emptyMap());
        assertEquals(NewsPlaybackPolicy.Kind.UNAVAILABLE, decision.kind);
        assertTrue(!decision.playable());
    }

    @Test
    public void httpFallbackIsIgnored() {
        NewsPlaybackPolicy.Decision decision = NewsPlaybackPolicy.select(
                entry(CHANNEL_ID, "http://example.com/test.m3u8"), Collections.emptyMap());
        assertEquals(NewsPlaybackPolicy.Kind.YOUTUBE_PENDING, decision.kind);
    }

    @Test
    public void fallbackWithFragmentIsIgnored() {
        NewsPlaybackPolicy.Decision decision = NewsPlaybackPolicy.select(
                entry(CHANNEL_ID, "https://example.com/test.m3u8#nope"), Collections.emptyMap());
        assertEquals(NewsPlaybackPolicy.Kind.YOUTUBE_PENDING, decision.kind);
    }

    @Test
    public void tnOfficialHlsReserveWhenNoVerifiedLive() {
        NewsPlaybackPolicy.Decision decision = NewsPlaybackPolicy.select(
                entryWithId("AR:TN", CHANNEL_ID), Collections.emptyMap());
        assertEquals(NewsPlaybackPolicy.Kind.HLS, decision.kind);
        assertEquals("https://live-01-01-tn.vodgc.net/TN_DAI_Beta/index.m3u8",
                decision.url);
        assertEquals("news:AR:TN", decision.stableId);
        assertTrue(decision.playable());
    }

    @Test
    public void t13OfficialHlsReserveWhenNoVerifiedLive() {
        NewsPlaybackPolicy.Decision decision = NewsPlaybackPolicy.select(
                entryWithId("CL:T13", CHANNEL_ID), Collections.emptyMap());
        assertEquals(NewsPlaybackPolicy.Kind.HLS, decision.kind);
        assertEquals("https://redirector.dps.live/hls/t13/playlist.m3u8",
                decision.url);
        assertEquals("news:CL:T13", decision.stableId);
        assertTrue(decision.playable());
    }

    @Test
    public void verifiedLiveWinsOverOfficialHlsReserve() {
        // A reserva oficial nao pode roubar a live verificada:
        // YouTube segue primeiro, HLS so sem live no snapshot.
        NewsPlaybackPolicy.Decision decision = NewsPlaybackPolicy.select(
                entryWithId("AR:TN", CHANNEL_ID),
                snapshotFor("AR:TN", CHANNEL_ID, VIDEO_ID));
        assertEquals(NewsPlaybackPolicy.Kind.YOUTUBE, decision.kind);
        assertEquals(VIDEO_ID, decision.videoId);
    }
}
