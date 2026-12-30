package br.com.mosaicotv.mobile;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class MobileYoutubeLiveTest {

    private static final String SNAPSHOT = "{"
            + "\"schema_version\":1,"
            + "\"generated_at\":\"2026-12-30T21:38:23Z\","
            + "\"lives\":["
            + "{\"id\":\"AR:TN\",\"youtube_channel_id\":\"UCj6PcyLvpnIRT_2W_mwa9Aw\","
            + "\"video_id\":\"cb12KmMMDJA\"},"
            + "{\"id\":\"BR:CNN Brasil\","
            + "\"youtube_channel_id\":\"UCvdwhh_fDyWccR42-rReZLw\","
            + "\"video_id\":\"vKQt9vBwdz0\"}"
            + "]}";

    @Test public void cnnCatalogEntryIsOfficialYoutubeLive() {
        boolean found = false;
        for (MobileCatalog.Channel ch : MobileCatalog.builtInChannels()) {
            if ("BR:CNN Brasil".equals(ch.id)) {
                found = true;
                assertTrue(MobileYoutubeLive.isYoutubeLive(ch.url));
                assertEquals("UCvdwhh_fDyWccR42-rReZLw",
                        MobileYoutubeLive.channelId(ch.url));
                assertFalse(ch.url.contains("nxtv"));
            }
        }
        assertTrue(found);
    }

    @Test public void snapshotResolvesCurrentVideoId() {
        assertEquals("vKQt9vBwdz0", MobileYoutubeLive.videoIdFromSnapshot(
                SNAPSHOT, "UCvdwhh_fDyWccR42-rReZLw"));
        assertEquals("", MobileYoutubeLive.videoIdFromSnapshot(
                SNAPSHOT, "UCinexistente"));
        assertEquals("", MobileYoutubeLive.videoIdFromSnapshot(
                "não é json", "UCvdwhh_fDyWccR42-rReZLw"));
        assertEquals("", MobileYoutubeLive.videoIdFromSnapshot(
                "{\"schema_version\":2,\"lives\":[]}",
                "UCvdwhh_fDyWccR42-rReZLw"));
    }

    @Test public void embedUrlIsOfficialPlayer() {
        assertEquals("https://www.youtube.com/embed/vKQt9vBwdz0"
                        + "?autoplay=1&playsinline=1&rel=0&controls=0&disablekb=1&fs=0"
                        + "&iv_load_policy=3"
                        + "&origin=https%3A%2F%2Fbr.com.mosaicotv.mobile"
                        + "&widget_referrer=https%3A%2F%2F"
                        + "br.com.mosaicotv.mobile",
                MobileYoutubeLive.embedUrl("vKQt9vBwdz0", false));
        assertTrue(MobileYoutubeLive.embedUrl("vKQt9vBwdz0", true)
                .endsWith("&mute=1"));
    }

    @Test public void embedCarriesAppRefererAgainstError153() {
        // Sem Referer o embed direto no WebView dá Erro 153 (beta7).
        // O formato oficial é HTTPS + applicationId do app.
        assertEquals("https://br.com.mosaicotv.mobile",
                MobileYoutubeLive.REFERER);
        assertEquals(MobileYoutubeLive.REFERER,
                MobileYoutubeLive.embedHeaders().get("Referer"));
        assertEquals(1, MobileYoutubeLive.embedHeaders().size());
    }

    @Test public void embedHidesYoutubeControlsSoMosaicOwnsTouch() {
        // Beta8: controles do YouTube tomavam a quadra e o toque.
        String url = MobileYoutubeLive.embedUrl("vKQt9vBwdz0", false);
        assertTrue(url.contains("controls=0"));
        assertTrue(url.contains("disablekb=1"));
        assertTrue(url.contains("fs=0"));
        assertTrue(url.contains("playsinline=1"));
    }

    @Test public void videoIdValidation() {
        assertTrue(MobileYoutubeLive.isVideoId("vKQt9vBwdz0"));
        assertFalse(MobileYoutubeLive.isVideoId("curto"));
        assertFalse(MobileYoutubeLive.isVideoId("vKQt9vBwdz0x"));
        assertFalse(MobileYoutubeLive.isVideoId("vKQt9vBwdz!"));
        assertFalse(MobileYoutubeLive.isVideoId(null));
    }
}
