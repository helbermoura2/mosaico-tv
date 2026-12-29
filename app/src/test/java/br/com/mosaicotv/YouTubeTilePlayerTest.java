package br.com.mosaicotv;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

/**
 * O player oficial do YouTube foi arrancado na beta135
 * (Helber em 2026-12-21: "tem que arrancar aquilo e colocar
 * outro", "nada de atraso"): este player embutido só aceita
 * o embed que não é do YouTube (Dailymotion da Panamericana).
 * Canal do YouTube toca no motor do MeeTube sem página, com
 * nova tentativa de resolução fresca na cabeça da live —
 * nunca aqui, com controles/propaganda/atraso de 12h do
 * oficial. O HTML é puro, testável sem WebView.
 */
public class YouTubeTilePlayerTest {

    @Test
    public void youtubeVideoIdIsRefused() {
        assertFalse(YouTubeTilePlayer.validVideoId("h5efji0_wtQ"));
        assertFalse(YouTubeTilePlayer.validVideoId("uYkIREpKUUs"));
        assertFalse(YouTubeTilePlayer.validVideoId(null));
        assertFalse(YouTubeTilePlayer.validVideoId(""));
        assertTrue(YouTubeTilePlayer.validVideoId(
                YouTubeTilePlayer.PANAMERICANA_VIDEO));
        assertTrue(YouTubeTilePlayer.validVideoId(
                YouTubeTilePlayer.TV_GAZETA_VIDEO));
    }

    @Test
    public void panamericanaHtmlIsDailymotionOnly() {
        String html = YouTubeTilePlayer.panamericanaHtml();
        assertTrue(html.contains("geo.dailymotion.com"));
        assertTrue(html.contains("dailymotion.createPlayer"));
        assertTrue(html.contains("resumeLive"));
        assertFalse(html.contains("youtube"));
        assertFalse(html.contains("iframe_api"));

        String gazetaHtml = YouTubeTilePlayer.dailymotionHtml(
                YouTubeTilePlayer.TV_GAZETA_VIDEO);
        assertTrue(gazetaHtml.contains("xb2fp.js"));
        assertTrue(gazetaHtml.contains("x9xwtpy"));
        assertFalse(gazetaHtml.contains("youtube"));
    }

    @Test
    public void frozenPositionWatchdogStillHonest() {
        assertTrue(YouTubeTilePlayer.frozenPosition(120.0, 120.2));
        assertFalse(YouTubeTilePlayer.frozenPosition(120.0, 125.0));
        assertFalse(YouTubeTilePlayer.frozenPosition(-1, 120.0));
    }
}
