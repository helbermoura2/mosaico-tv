package br.com.mosaicotv;

import android.media.MediaCodecInfo;
import android.media.MediaCodecList;

import org.json.JSONException;
import org.json.JSONObject;

final class YoutubeVideoDiagnostics {
    static final String WEB_PROBE = """
            (async () => {
                const report = {};
                const codecs = {
                    AVC: 'video/mp4; codecs="avc1.64002a"',
                    VP9: 'video/webm; codecs="vp09.00.41.08"',
                    AV1: 'video/mp4; codecs="av01.0.09M.08"'
                };
                for (const [name, contentType] of Object.entries(codecs)) {
                    const mse = window.MediaSource?.isTypeSupported(contentType) ?? false;
                    const info = { mse };
                    if (mse && navigator.mediaCapabilities?.decodingInfo) {
                        try {
                            const result = await navigator.mediaCapabilities.decodingInfo({
                                type: 'media-source', video: {
                                    contentType, width: 1920, height: 1080, framerate: 60, bitrate: 8000000
                                }
                            });
                            Object.assign(info, { supported: result.supported, smooth: result.smooth });
                        } catch (_) {}
                    }
                    report[name] = info;
                }
                window.__mosaicoVideoDiagnostics = report;
            })()
            """;
    private static final String[][] CODECS = {
            {"AVC", "video/avc"}, {"VP9", "video/x-vnd.on2.vp9"}, {"AV1", "video/av01"}
    };

    static String formatReport(String webResult) {
        JSONObject web = null;
        if (webResult != null) {
            try {
                web = new JSONObject(webResult);
            } catch (JSONException ignored) {
                // A browser result is optional when the page fails or times out.
            }
        }
        StringBuilder text = new StringBuilder("1920 × 1080 · 60 FPS · suporte informado\n");
        MediaCodecInfo[] codecs = new MediaCodecList(MediaCodecList.REGULAR_CODECS).getCodecInfos();
        for (String[] codec : CODECS) {
            text.append('\n').append(codec[0]).append(" · Android: ")
                    .append(nativeSupports(codecs, codec[1]) ? "sim" : "não encontrado");
            JSONObject info = web == null ? null : web.optJSONObject(codec[0]);
            text.append(" · WebView: ").append(describe(info));
        }
        return text.toString();
    }

    private static String describe(JSONObject info) {
        if (info == null) return "sem resposta";
        if (!info.optBoolean("mse")) return "MSE indisponível";
        if (!info.has("supported")) return "60 FPS sem confirmação";
        if (!info.optBoolean("supported")) return "não";
        return info.optBoolean("smooth") ? "sim, estimado fluido" : "sim, fluidez incerta";
    }

    private static boolean nativeSupports(MediaCodecInfo[] codecs, String mime) {
        for (MediaCodecInfo codec : codecs) {
            if (codec.isEncoder()) continue;
            try {
                MediaCodecInfo.VideoCapabilities video = codec.getCapabilitiesForType(mime).getVideoCapabilities();
                if (video != null && video.areSizeAndRateSupported(1920, 1080, 60)) return true;
            } catch (IllegalArgumentException ignored) {
                // This decoder does not support this MIME type.
            }
        }
        return false;
    }
}
