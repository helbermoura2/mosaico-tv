package br.com.mosaicotv.mobile;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class MobileYoutubeLiveTest {

    // Beta13: player oficial incorporado arrancado do celular
    // (motor do MeeTube igual à TV); os testes do embed/Referer
    // das betas 8/9 saíram com ele. Aqui fica a resolução do
    // video_id pelo snapshot, que é o que sobrou da classe.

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




    @Test public void videoIdValidation() {
        assertTrue(MobileYoutubeLive.isVideoId("vKQt9vBwdz0"));
        assertFalse(MobileYoutubeLive.isVideoId("curto"));
        assertFalse(MobileYoutubeLive.isVideoId("vKQt9vBwdz0x"));
        assertFalse(MobileYoutubeLive.isVideoId("vKQt9vBwdz!"));
        assertFalse(MobileYoutubeLive.isVideoId(null));
    }
}
