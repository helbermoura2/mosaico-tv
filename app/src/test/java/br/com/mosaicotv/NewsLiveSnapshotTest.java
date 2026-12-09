package br.com.mosaicotv;

import org.json.JSONException;
import org.junit.Test;

import java.time.Instant;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/** Unit tests for the strict reviewed live-video snapshot parser. */
public class NewsLiveSnapshotTest {

    private static final long NOW = Instant.now().getEpochSecond();
    private static final String CHANNEL = "UC1234567890123456789012";
    private static final String VIDEO = "dQw4w9WgXcQ";

    private static String live(String id, String channel, String video, long verifiedAgoSeconds) {
        String verified = Instant.ofEpochSecond(NOW - verifiedAgoSeconds).toString();
        return "{\"id\":\"" + id + "\",\"youtube_channel_id\":\"" + channel
                + "\",\"video_id\":\"" + video + "\",\"verified_at\":\"" + verified + "\"}";
    }

    private static String snapshot(String lives, long generatedAgoSeconds) {
        String generated = Instant.ofEpochSecond(NOW - generatedAgoSeconds).toString();
        return "{\"schema_version\":1,\"generated_at\":\"" + generated
                + "\",\"lives\":[" + lives + "]}";
    }

    /** Formats an epoch second exactly like the pipeline emits it: ISO-8601
     * with a "+00:00" offset and six fractional digits. */
    private static String offsetTimestamp(long epochSeconds) {
        return java.time.OffsetDateTime.ofInstant(Instant.ofEpochSecond(epochSeconds),
                java.time.ZoneOffset.UTC)
                .format(java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss.SSSSSSxxx"));
    }

    private static String offsetLive(String id, String channel, String video, long verifiedAgoSeconds) {
        return "{\"id\":\"" + id + "\",\"youtube_channel_id\":\"" + channel
                + "\",\"video_id\":\"" + video + "\",\"verified_at\":\"" + offsetTimestamp(NOW - verifiedAgoSeconds) + "\"}";
    }

    @Test
    public void parsesProductionOffsetTimestampFormat() throws JSONException {
        // The pipeline always emits timestamps with a "+00:00" offset and
        // six fractional digits; the parser must accept that exact shape
        // for both generated_at and verified_at.
        String snapshot = "{\"schema_version\":1,\"generated_at\":\"" + offsetTimestamp(NOW - 60)
                + "\",\"lives\":[" + offsetLive("AR:TN", CHANNEL, VIDEO, 60) + "]}";
        Map<String, NewsLiveSnapshot.Live> lives = NewsLiveSnapshot.parse(snapshot, NOW);
        assertEquals(1, lives.size());
        assertTrue(lives.containsKey("AR:TN"));
    }

    @Test
    public void fallsBackToDownloadTimeWhenGeneratedAtIsUnparseable() throws JSONException {
        // A header timestamp the device cannot parse must not blank the
        // whole list: the download time is used as the generated time.
        Map<String, NewsLiveSnapshot.Live> lives = NewsLiveSnapshot.parse(
                "{\"schema_version\":1,\"generated_at\":\"not-a-time\",\"lives\":["
                        + live("AR:TN", CHANNEL, VIDEO, 60) + "]}", NOW);
        assertEquals(1, lives.size());
        assertTrue(lives.containsKey("AR:TN"));
    }

    @Test
    public void parsesFreshVerifiedLive() throws JSONException {
        Map<String, NewsLiveSnapshot.Live> lives =
                NewsLiveSnapshot.parse(snapshot(live("AR:TN", CHANNEL, VIDEO, 60), 60), NOW);
        assertEquals(1, lives.size());
        NewsLiveSnapshot.Live live = lives.get("AR:TN");
        assertEquals(CHANNEL, live.channelId);
        assertEquals(VIDEO, live.videoId);
    }

    @Test
    public void skipsStaleVerificationInsteadOfFailing() throws JSONException {
        Map<String, NewsLiveSnapshot.Live> lives =
                NewsLiveSnapshot.parse(snapshot(live("AR:TN", CHANNEL, VIDEO, 7200), 60), NOW);
        assertTrue(lives.isEmpty());
    }

    @Test
    public void skipsEntryWithInvalidTimestampInsteadOfFailing() throws JSONException {
        String bad = "{\"id\":\"AR:C5N\",\"youtube_channel_id\":\"" + CHANNEL
                + "\",\"video_id\":\"" + VIDEO + "\",\"verified_at\":\"not-a-time\"}";
        Map<String, NewsLiveSnapshot.Live> lives =
                NewsLiveSnapshot.parse(snapshot(live("AR:TN", CHANNEL, VIDEO, 60) + "," + bad, 60), NOW);
        assertEquals(1, lives.size());
        assertTrue(lives.containsKey("AR:TN"));
    }

    @Test(expected = JSONException.class)
    public void rejectsExpiredSnapshot() throws JSONException {
        NewsLiveSnapshot.parse(snapshot(live("AR:TN", CHANNEL, VIDEO, 60), 7200), NOW);
    }

    @Test(expected = JSONException.class)
    public void rejectsSnapshotFromTheFuture() throws JSONException {
        String generated = Instant.ofEpochSecond(NOW + 3600).toString();
        NewsLiveSnapshot.parse("{\"schema_version\":1,\"generated_at\":\"" + generated
                + "\",\"lives\":[" + live("AR:TN", CHANNEL, VIDEO, 60) + "]}", NOW);
    }

    @Test(expected = JSONException.class)
    public void rejectsUnsupportedSchema() throws JSONException {
        NewsLiveSnapshot.parse(snapshot(live("AR:TN", CHANNEL, VIDEO, 60), 60)
                .replace("\"schema_version\":1", "\"schema_version\":2"), NOW);
    }

    @Test(expected = JSONException.class)
    public void rejectsInvalidVideoId() throws JSONException {
        NewsLiveSnapshot.parse(snapshot(live("AR:TN", CHANNEL, "short", 60), 60), NOW);
    }

    @Test(expected = JSONException.class)
    public void rejectsInvalidChannelId() throws JSONException {
        NewsLiveSnapshot.parse(snapshot(live("AR:TN", "not-a-channel", VIDEO, 60), 60), NOW);
    }

    @Test(expected = JSONException.class)
    public void rejectsDuplicateId() throws JSONException {
        String row = live("AR:TN", CHANNEL, VIDEO, 60);
        NewsLiveSnapshot.parse(snapshot(row + "," + row, 60), NOW);
    }
}
