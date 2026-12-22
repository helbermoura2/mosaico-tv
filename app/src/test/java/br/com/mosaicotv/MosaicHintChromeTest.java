package br.com.mosaicotv;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Legenda de botões do mosaico discreta (beta152): pequena,
 * translúcida, na borda inferior, some em poucos segundos
 * e só volta com entrada do controle.
 */
public class MosaicHintChromeTest {

    @Test public void hintIsSmallTranslucentAndAtBottomEdge() {
        assertTrue(MosaicHintChrome.TEXT_SIZE_SP <= 11);
        assertTrue(MosaicHintChrome.BOTTOM_MARGIN_DP <= 8);
        int backgroundAlpha = MosaicHintChrome.BACKGROUND_COLOR >>> 24;
        assertTrue("fundo translúcido", backgroundAlpha > 0
                && backgroundAlpha < 0x80);
        assertTrue(MosaicHintChrome.VISIBLE_MS <= 4000L);
        assertTrue(MosaicHintChrome.FADE_MS > 0L);
    }

    @Test public void hintShowsOnlyInMosaicBeforeAutoHide() {
        assertTrue(MosaicHintChrome.shouldShow(
                true, false, true, false, false, false));
        // Depois do auto-sumir, relayout sem tecla não volta.
        assertFalse(MosaicHintChrome.shouldShow(
                true, false, true, false, false, true));
        assertFalse(MosaicHintChrome.shouldShow(
                false, false, true, false, false, false));
        assertFalse(MosaicHintChrome.shouldShow(
                true, true, true, false, false, false));
        assertFalse(MosaicHintChrome.shouldShow(
                true, false, false, false, false, false));
        assertFalse(MosaicHintChrome.shouldShow(
                true, false, true, true, false, false));
        assertFalse(MosaicHintChrome.shouldShow(
                true, false, true, false, true, false));
    }
}
