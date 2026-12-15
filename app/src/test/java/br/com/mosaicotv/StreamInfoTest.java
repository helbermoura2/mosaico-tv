package br.com.mosaicotv;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class StreamInfoTest {
    @Test public void fullHdH264Aac() {
        assertEquals("Full HD 1920×1080  ·  H.264  ·  AAC 2.0",
                StreamInfo.describe(1920, 1080, "video/avc",
                        "audio/mp4a-latm", 2, "por", true, true));
    }

    @Test public void badgesFollowRealSize() {
        assertEquals("SD", StreamInfo.resolutionBadge(720, 576));
        assertEquals("SD", StreamInfo.resolutionBadge(854, 480));
        assertEquals("HD", StreamInfo.resolutionBadge(1280, 720));
        assertEquals("Full HD", StreamInfo.resolutionBadge(1920, 1080));
        assertEquals("Full HD", StreamInfo.resolutionBadge(2560, 1440));
        assertEquals("4K", StreamInfo.resolutionBadge(3840, 2160));
        assertEquals("", StreamInfo.resolutionBadge(0, 0));
    }

    @Test public void dolbySurroundAndLanguage() {
        assertEquals("4K 3840×2160  ·  H.265  ·  E-AC-3 5.1 (Inglês)",
                StreamInfo.describe(3840, 2160, "video/hevc",
                        "audio/eac3", 6, "eng", true, true));
    }

    @Test public void unsupportedAudioWarnsInsteadOfSilence() {
        assertEquals("HD 1280×720  ·  H.264  ·  Áudio AC-4 sem suporte nesta TV",
                StreamInfo.describe(1280, 720, "video/avc",
                        "audio/ac4", 2, "por", true, false));
    }

    @Test public void missingPiecesAreLeftOut() {
        assertEquals("", StreamInfo.describe(0, 0, null, null, 0, null, false, false));
        assertEquals("MP2 2.0", StreamInfo.describe(0, 0, null,
                "audio/mpeg-L2", 2, null, true, true));
    }

    @Test public void languageNamesFromAlpha3TrackCodes() {
        // Track metadata uses ISO 639-2 alpha-3; the label must be the
        // Portuguese display name, never the raw code in parentheses.
        assertEquals("Português", StreamInfo.languageLabel("por"));
        assertEquals("Inglês", StreamInfo.languageLabel("eng"));
        assertEquals("Espanhol", StreamInfo.languageLabel("spa"));
        assertEquals("Alemão", StreamInfo.languageLabel("ger"));
        assertEquals("Português", StreamInfo.languageLabel("pt-BR"));
        assertEquals("", StreamInfo.languageLabel("und"));
        assertEquals("", StreamInfo.languageLabel(null));
    }

    @Test public void codecNames() {
        assertEquals("DTS", StreamInfo.codecName("audio/vnd.dts"));
        assertEquals("TrueHD", StreamInfo.codecName("audio/true-hd"));
        assertEquals("VP9", StreamInfo.codecName("video/x-vnd.on2.vp9"));
        assertEquals("", StreamInfo.codecName(null));
    }
}
