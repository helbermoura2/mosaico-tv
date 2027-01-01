package br.com.mosaicotv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.json.JSONObject;
import org.junit.Test;

import java.util.Arrays;
import java.util.List;

/**
 * Seleção de formatos do motor sem página (beta128): teto da
 * quadra respeitado, H.264 preferido até 1080p, VP9 acima dele
 * e áudio AAC original — sem rede, só a política. Beta138:
 * parse da resposta do player com status e motivo preservados
 * (foto do Helber na beta137: LOGIN_REQUIRED na tentativa 5) —
 * é o motivo que separa anti-robô de idade/membros.
 */
public class YouTubeVisitorResolverTest {
    private static YouTubeVisitorResolver.Format format(
            String mime, int height, int fps, int bitrate) {
        YouTubeVisitorResolver.Format format =
                new YouTubeVisitorResolver.Format();
        format.mime = mime;
        format.height = height;
        format.width = height * 16 / 9;
        format.fps = fps;
        format.bitrate = bitrate;
        format.channels = 2;
        return format;
    }

    @Test public void tileCapPicksBest720() {
        YouTubeVisitorResolver.Format hd = format(
                "video/mp4; codecs=\"avc1.64002A\"", 720, 30, 2500000);
        List<YouTubeVisitorResolver.Format> videos = Arrays.asList(
                format("video/mp4; codecs=\"avc1.640028\"", 1080, 30,
                        4500000),
                hd,
                format("video/webm; codecs=\"vp09.00.31.08\"", 720, 30,
                        1800000));
        assertSame(hd, YouTubeVisitorResolver.chooseVideo(videos, 720));
    }

    @Test public void fullscreenPrefersAvcAt1080AndVp9Above() {
        YouTubeVisitorResolver.Format avc1080 = format(
                "video/mp4; codecs=\"avc1.64002A\"", 1080, 30, 4500000);
        assertSame(avc1080, YouTubeVisitorResolver.chooseVideo(
                Arrays.asList(
                        format("video/webm; codecs=\"vp09.00.40.08\"",
                                1080, 30, 3000000),
                        avc1080), 2160));
        YouTubeVisitorResolver.Format vp92160 = format(
                "video/webm; codecs=\"vp09.00.51.08\"", 2160, 30,
                16000000);
        assertSame(vp92160, YouTubeVisitorResolver.chooseVideo(
                Arrays.asList(avc1080, vp92160), 2160));
    }

    @Test public void audioPrefersOriginalAac() {
        YouTubeVisitorResolver.Format aac = format(
                "audio/mp4; codecs=\"mp4a.40.2\"", 0, 0, 128000);
        YouTubeVisitorResolver.Format drc = format(
                "audio/mp4; codecs=\"mp4a.40.2\"", 0, 0, 256000);
        drc.drc = true;
        assertSame(aac, YouTubeVisitorResolver.chooseAudio(
                Arrays.asList(
                        format("audio/webm; codecs=\"opus\"", 0, 0,
                                160000),
                        drc, aac)));
        assertEquals(128000, aac.bitrate);
    }

    private static JSONObject reply(String status, String reason)
            throws Exception {
        JSONObject root = new JSONObject();
        JSONObject playability = new JSONObject()
                .put("status", status);
        if (reason != null) playability.put("reason", reason);
        root.put("playabilityStatus", playability);
        root.put("videoDetails",
                new JSONObject().put("isLive", true));
        return root;
    }

    @Test public void botCheckReasonIsPreservedAndClassified()
            throws Exception {
        try {
            YouTubeVisitorResolver.parse(reply("LOGIN_REQUIRED",
                    "Sign in to confirm you're not a bot"));
            fail("anti-robô tinha que recusar");
        } catch (YouTubeVisitorResolver.Playability refused) {
            assertEquals("LOGIN_REQUIRED", refused.status);
            assertTrue(refused.botCheck());
            assertTrue(refused.loginRequired());
            assertTrue(refused.getMessage().contains("anti-robô"));
        }
    }

    @Test public void loginRequiredWithoutBotIsNotBotCheck()
            throws Exception {
        try {
            YouTubeVisitorResolver.parse(reply("LOGIN_REQUIRED",
                    "This video may be inappropriate for some users"));
            fail("login tinha que recusar");
        } catch (YouTubeVisitorResolver.Playability refused) {
            assertFalse(refused.botCheck());
            assertTrue(refused.loginRequired());
        }
    }

    @Test public void unplayableKeepsStatusForProducerLadder()
            throws Exception {
        // UNPLAYABLE do VISIONOS é o sinal para perguntar o
        // IOS_PRODUCER (conteúdo infantil): o status precisa
        // chegar inteiro a quem decide a escada.
        try {
            YouTubeVisitorResolver.parse(reply("UNPLAYABLE",
                    "This video is not available"));
            fail("indisponível tinha que recusar");
        } catch (YouTubeVisitorResolver.Playability refused) {
            assertEquals("UNPLAYABLE", refused.status);
            assertFalse(refused.botCheck());
            assertFalse(refused.loginRequired());
        }
    }

    @Test public void liveHlsOnlyReplyParses() throws Exception {
        JSONObject root = reply("OK", null);
        root.put("streamingData", new JSONObject().put(
                "hlsManifestUrl",
                "https://example.invalid/live.m3u8"));
        YouTubeVisitorResolver.Resolved resolved =
                YouTubeVisitorResolver.parse(root);
        assertEquals("https://example.invalid/live.m3u8",
                resolved.hls);
        assertTrue(resolved.videos.isEmpty());
    }

    /** Beta141 (vídeo do Helber na beta140, Canais TN↔C5N):
     * live sem approxDurationMs virava duração NaN no parse e
     * o JSONObject da carga recusava ("Forbidden numeric
     * value: NaN") — a primeira sintonia morria sempre e só
     * a segunda, por HLS, entrava. Parse + carga têm que
     * fechar com número finito, sem approxDurationMs. */
    @Test public void liveWithoutApproxDurationLoadsFinite()
            throws Exception {
        JSONObject root = reply("OK", null);
        org.json.JSONArray formats = new org.json.JSONArray();
        formats.put(new org.json.JSONObject()
                .put("itag", 136)
                .put("url", "https://example.invalid/v")
                .put("mimeType",
                        "video/mp4; codecs=\"avc1.640028\"")
                .put("width", 1280).put("height", 720)
                .put("fps", 30).put("bitrate", 2500000)
                .put("targetDurationSec", 5));
        formats.put(new org.json.JSONObject()
                .put("itag", 140)
                .put("url", "https://example.invalid/a")
                .put("mimeType",
                        "audio/mp4; codecs=\"mp4a.40.2\"")
                .put("bitrate", 128000)
                .put("audioChannels", 2)
                .put("targetDurationSec", 5));
        root.put("streamingData", new org.json.JSONObject()
                .put("adaptiveFormats", formats));
        YouTubeVisitorResolver.Resolved resolved =
                YouTubeVisitorResolver.parse(root);
        assertEquals(0, resolved.videos.get(0).duration, 0);
        assertEquals(0, resolved.audios.get(0).duration, 0);
        assertEquals(5, resolved.segment, 0);
    }

    @Test public void finiteNeverNaN() {
        assertEquals(0, YouTubeVisitorResolver.finite(Double.NaN), 0);
        assertEquals(0, YouTubeVisitorResolver.finite(
                Double.POSITIVE_INFINITY), 0);
        assertEquals(0, YouTubeVisitorResolver.finite(-1), 0);
        assertEquals(2.5, YouTubeVisitorResolver.finite(2.5), 0);
    }

    @Test public void endedLiveIsLiveEndedNotPlayability()
            throws Exception {
        JSONObject root = reply("OK", null);
        root.put("videoDetails",
                new JSONObject().put("isLive", false));
        try {
            YouTubeVisitorResolver.parse(root);
            fail("live encerrada tinha que recusar");
        } catch (YouTubeVisitorResolver.LiveEnded ended) {
            assertEquals("live encerrada", ended.getMessage());
        }
    }

    /** Beta198: cache resolvido sobrevive ao fechamento do
     * app -- reabrir o mosaico nao repergunta todas as
     * quadras ao visitante (era o que acordava o anti-robo
     * e deixava uma quadra na espera). Vencido nao volta. */
    @Test public void persistedCacheRoundTrip() {
        long now = System.currentTimeMillis();
        String json = "{\"videoTeste198\":{\"at\":" + now
                + ",\"segment\":2.0,\"hls\":\"https://x/hls\","
                + "\"videos\":[{\"url\":\"https://x/v\","
                + "\"mime\":\"video/mp4\",\"height\":720}],"
                + "\"audios\":[{\"url\":\"https://x/a\","
                + "\"mime\":\"audio/mp4\"}]},"
                + "\"videoVencido198\":{\"at\":"
                + (now - YouTubeVisitorResolver.CACHE_MS - 1000)
                + ",\"hls\":\"https://x/old\",\"videos\":[],"
                + "\"audios\":[]}}";
        YouTubeVisitorResolver.initCache(json);
        String saved = YouTubeVisitorResolver.cacheToJson();
        assertTrue(saved.contains("videoTeste198"));
        assertFalse(saved.contains("videoVencido198"));
    }
}
