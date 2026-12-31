package br.com.mosaicotv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.json.JSONArray;
import org.json.JSONObject;
import org.junit.Test;

/**
 * Ponte SABR autenticada única (beta202): parse do payload
 * que a página oculta devolve, seleção do formato no teto da
 * quadra (720p30, codec seguro) e carga do motor no contrato
 * do NativeVideo.beginHost (video/audio/v/a/live + sabr,
 * formato sem url). Sem rede e sem Android: só a política.
 */
public class MeeTubeSabrPayloadTest {
    private static JSONObject format(int itag, String mime,
                                     int height, int fps,
                                     int bitrate) throws Exception {
        JSONObject format = new JSONObject();
        format.put("itag", itag);
        format.put("url", "");
        format.put("mime", mime);
        format.put("width", height * 16 / 9);
        format.put("height", height);
        format.put("lines", height);
        format.put("fps", fps);
        format.put("bitrate", bitrate);
        format.put("length", 0);
        format.put("duration", 0);
        format.put("init", new JSONArray().put(0).put(740));
        format.put("index", new JSONObject()
                .put("start", 741).put("end", 1200));
        format.put("lmt", "1700000000000000");
        format.put("xtags", "");
        format.put("track", "");
        format.put("drc", false);
        format.put("channels", mime.startsWith("audio/") ? 2 : 0);
        return format;
    }

    private static JSONObject payload() throws Exception {
        JSONObject payload = new JSONObject();
        payload.put("ok", true);
        payload.put("videos", new JSONArray()
                .put(format(299,
                        "video/mp4; codecs=\"avc1.64002A\"",
                        1080, 60, 7_000_000))
                .put(format(298,
                        "video/mp4; codecs=\"avc1.64002A\"",
                        720, 60, 4_500_000))
                .put(format(136,
                        "video/mp4; codecs=\"avc1.4d401f\"",
                        720, 30, 2_500_000))
                .put(format(247,
                        "video/webm; codecs=\"vp09.00.31.08\"",
                        720, 30, 1_800_000))
                .put(format(278,
                        "video/webm; codecs=\"vp09.00.11.08\"",
                        144, 30, 100_000)));
        payload.put("audios", new JSONArray()
                .put(format(251,
                        "audio/webm; codecs=\"opus\"",
                        0, 0, 160_000))
                .put(format(140,
                        "audio/mp4; codecs=\"mp4a.40.2\"",
                        0, 0, 128_000)));
        payload.put("live", new JSONObject()
                .put("segment", 5).put("dvr", 14400)
                .put("over", false));
        payload.put("sabr", new JSONObject()
                .put("url", "https://rr.example/sabr")
                .put("config", "config-bytes")
                .put("client", new JSONObject()
                        .put("version", "7.0")
                        .put("osName", "Tizen")));
        return payload;
    }

    @Test public void tileCapPicks720p30Avc() throws Exception {
        // Quadra (teto 720): nem 1080p60, nem 720p60, nem
        // 720p30 VP9 ganham do 720p30 AVC — o peso que a
        // beta156 tirou das outras rotas não volta pela ponte.
        JSONObject load = MeeTubeSabrPayload.loadJson(
                payload(), 720, 0);
        JSONObject video = load.getJSONArray("video")
                .getJSONObject(0);
        assertEquals(136, video.getInt("itag"));
        assertEquals(720, video.getInt("height"));
        assertEquals(30, video.getInt("fps"));
        // Formato SABR sem url, nomeado pelo itag/lmt.
        assertEquals("", video.getString("url"));
        assertEquals("1700000000000000", video.getString("lmt"));
        assertEquals(0, load.getInt("v"));
        assertEquals(0, load.getInt("a"));
        assertEquals(0.0, load.getDouble("volume"), 0.0);
        assertEquals(5.0, load.getJSONObject("live")
                .getDouble("segment"), 0.0);
        assertEquals("https://rr.example/sabr",
                load.getJSONObject("sabr").getString("url"));
        assertEquals("config-bytes",
                load.getJSONObject("sabr").getString("config"));
    }

    @Test public void audioPrefersAacAndVolumePasses()
            throws Exception {
        JSONObject load = MeeTubeSabrPayload.loadJson(
                payload(), 720, 1);
        JSONObject audio = load.getJSONArray("audio")
                .getJSONObject(0);
        assertEquals(140, audio.getInt("itag"));
        assertEquals(1.0, load.getDouble("volume"), 0.0);
    }

    @Test public void lowerCapAndFullscreenCap()
            throws Exception {
        // Retry com teto descido (480p): só o 144p cabe, e é
        // ele que toca em vez de a quadra ficar preta.
        JSONObject load = MeeTubeSabrPayload.loadJson(
                payload(), 480, 0);
        assertEquals(278, load.getJSONArray("video")
                .getJSONObject(0).getInt("itag"));
        // Tela cheia no teto dela pega o melhor até 1080p.
        load = MeeTubeSabrPayload.loadJson(payload(), 1080, 1);
        JSONObject video = load.getJSONArray("video")
                .getJSONObject(0);
        assertEquals(1080, video.getInt("height"));
        assertTrue(video.getInt("fps") <= 61);
    }

    @Test public void hdrAndSurroundAudioStayOut()
            throws Exception {
        JSONObject payload = payload();
        payload.put("videos", new JSONArray()
                .put(format(337,
                        "video/webm; codecs=\"vp09.02.51.10\"",
                        1080, 30, 9_000_000))
                .put(format(136,
                        "video/mp4; codecs=\"avc1.4d401f\"",
                        720, 30, 2_500_000)));
        JSONObject surround = format(141,
                "audio/mp4; codecs=\"mp4a.40.2\"", 0, 0, 256_000);
        surround.put("channels", 6);
        payload.put("audios", new JSONArray().put(surround)
                .put(format(140,
                        "audio/mp4; codecs=\"mp4a.40.2\"",
                        0, 0, 128_000)));
        JSONObject load = MeeTubeSabrPayload.loadJson(
                payload, 2160, 1);
        assertEquals(136, load.getJSONArray("video")
                .getJSONObject(0).getInt("itag"));
        assertEquals(140, load.getJSONArray("audio")
                .getJSONObject(0).getInt("itag"));
    }

    @Test public void bridgeErrorKeepsStatusAndReason()
            throws Exception {
        JSONObject error = new JSONObject()
                .put("ok", false)
                .put("status", "NO_SIGN_IN")
                .put("reason", "sign-in could not be renewed");
        try {
            MeeTubeSabrPayload.loadJson(error, 720, 0);
            fail("erro da ponte tinha que virar SabrError");
        } catch (MeeTubeSabrPayload.SabrError e) {
            assertEquals("NO_SIGN_IN", e.status);
            assertTrue(e.getMessage().contains("NO_SIGN_IN"));
        }
    }

    @Test public void incompleteSessionIsRefused()
            throws Exception {
        JSONObject payload = payload();
        payload.getJSONObject("sabr").put("config", "");
        try {
            MeeTubeSabrPayload.loadJson(payload, 720, 0);
            fail("sessão sem config não pode virar carga");
        } catch (MeeTubeSabrPayload.SabrError e) {
            assertEquals("NO_SABR", e.status);
        }
        payload = payload();
        payload.put("live", new JSONObject().put("segment", 0));
        try {
            MeeTubeSabrPayload.loadJson(payload, 720, 0);
            fail("live sem segmento não pode virar carga");
        } catch (MeeTubeSabrPayload.SabrError e) {
            assertEquals("NO_SABR", e.status);
        }
    }

    @Test public void liveOverReadsBridgeConfirmation()
            throws Exception {
        // Beta218/beta20: ponte confirmando over=true é o
        // fim do jornal, nunca renovação no lugar.
        JSONObject payload = payload();
        assertFalse(MeeTubeSabrPayload.liveOver(payload));
        payload.getJSONObject("live").put("over", true);
        assertTrue(MeeTubeSabrPayload.liveOver(payload));
        payload.put("ok", false);
        assertFalse(MeeTubeSabrPayload.liveOver(payload));
        assertFalse(MeeTubeSabrPayload.liveOver(null));
    }

    @Test public void unquoteReadsEvaluateJavascriptValue() {
        // A WebView devolve a string JSON-quotada ou "null".
        assertEquals("started",
                MeeTubeSabrPayload.unquote("\"started\""));
        assertEquals("{\"ok\":true}",
                MeeTubeSabrPayload.unquote(
                        "\"{\\\"ok\\\":true}\""));
        assertNull(MeeTubeSabrPayload.unquote("null"));
        assertNull(MeeTubeSabrPayload.unquote(null));
        assertNull(MeeTubeSabrPayload.unquote(""));
    }
}
