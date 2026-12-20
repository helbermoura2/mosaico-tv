package br.com.mosaicotv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;

import org.junit.Test;

import java.util.Arrays;
import java.util.List;

/**
 * Seleção de formatos do motor sem página (beta128): teto da
 * quadra respeitado, H.264 preferido até 1080p, VP9 acima dele
 * e áudio AAC original — sem rede, só a política.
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
}
