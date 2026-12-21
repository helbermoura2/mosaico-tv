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
public class MeeTubeStreamResolverTest {
    private static MeeTubeStreamResolver.Format format(
            String mime, int height, int fps, int bitrate) {
        MeeTubeStreamResolver.Format format =
                new MeeTubeStreamResolver.Format();
        format.mime = mime;
        format.height = height;
        format.width = height * 16 / 9;
        format.fps = fps;
        format.bitrate = bitrate;
        format.channels = 2;
        return format;
    }

    @Test public void tileCapPicksBest720() {
        MeeTubeStreamResolver.Format hd = format(
                "video/mp4; codecs=\"avc1.64002A\"", 720, 30, 2500000);
        List<MeeTubeStreamResolver.Format> videos = Arrays.asList(
                format("video/mp4; codecs=\"avc1.640028\"", 1080, 30,
                        4500000),
                hd,
                format("video/webm; codecs=\"vp09.00.31.08\"", 720, 30,
                        1800000));
        assertSame(hd, MeeTubeStreamResolver.chooseVideo(videos, 720));
    }

    @Test public void fullscreenPrefersAvcAt1080AndVp9Above() {
        MeeTubeStreamResolver.Format avc1080 = format(
                "video/mp4; codecs=\"avc1.64002A\"", 1080, 30, 4500000);
        assertSame(avc1080, MeeTubeStreamResolver.chooseVideo(
                Arrays.asList(
                        format("video/webm; codecs=\"vp09.00.40.08\"",
                                1080, 30, 3000000),
                        avc1080), 2160));
        MeeTubeStreamResolver.Format vp92160 = format(
                "video/webm; codecs=\"vp09.00.51.08\"", 2160, 30,
                16000000);
        assertSame(vp92160, MeeTubeStreamResolver.chooseVideo(
                Arrays.asList(avc1080, vp92160), 2160));
    }

    @Test public void audioPrefersOriginalAac() {
        MeeTubeStreamResolver.Format aac = format(
                "audio/mp4; codecs=\"mp4a.40.2\"", 0, 0, 128000);
        MeeTubeStreamResolver.Format drc = format(
                "audio/mp4; codecs=\"mp4a.40.2\"", 0, 0, 256000);
        drc.drc = true;
        assertSame(aac, MeeTubeStreamResolver.chooseAudio(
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
            MeeTubeStreamResolver.parse(reply("LOGIN_REQUIRED",
                    "Sign in to confirm you're not a bot"));
            fail("anti-robô tinha que recusar");
        } catch (MeeTubeStreamResolver.Playability refused) {
            assertEquals("LOGIN_REQUIRED", refused.status);
            assertTrue(refused.botCheck());
            assertTrue(refused.loginRequired());
            assertTrue(refused.getMessage().contains("anti-robô"));
        }
    }

    @Test public void loginRequiredWithoutBotIsNotBotCheck()
            throws Exception {
        try {
            MeeTubeStreamResolver.parse(reply("LOGIN_REQUIRED",
                    "This video may be inappropriate for some users"));
            fail("login tinha que recusar");
        } catch (MeeTubeStreamResolver.Playability refused) {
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
            MeeTubeStreamResolver.parse(reply("UNPLAYABLE",
                    "This video is not available"));
            fail("indisponível tinha que recusar");
        } catch (MeeTubeStreamResolver.Playability refused) {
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
        MeeTubeStreamResolver.Resolved resolved =
                MeeTubeStreamResolver.parse(root);
        assertEquals("https://example.invalid/live.m3u8",
                resolved.hls);
        assertTrue(resolved.videos.isEmpty());
    }

    @Test public void endedLiveIsLiveEndedNotPlayability()
            throws Exception {
        JSONObject root = reply("OK", null);
        root.put("videoDetails",
                new JSONObject().put("isLive", false));
        try {
            MeeTubeStreamResolver.parse(root);
            fail("live encerrada tinha que recusar");
        } catch (MeeTubeStreamResolver.LiveEnded ended) {
            assertEquals("live encerrada", ended.getMessage());
        }
    }
}
