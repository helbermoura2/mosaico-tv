package br.com.mosaicotv;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Nome do canal no canto superior da quadra (beta153,
 * pedido do Helber: em cima no canto, não embaixo):
 * pílula pequena e translúcida, com reserva no canto
 * direito para nunca encostar no selo Áudio.
 */
public class MosaicTileLabelTest {

    @Test public void labelIsSmallTranslucentPillAtTopCorner() {
        assertTrue(MosaicTileLabel.TEXT_SIZE_SP <= 12);
        assertTrue(MosaicTileLabel.TOP_MARGIN_DP <= 12);
        assertTrue(MosaicTileLabel.START_MARGIN_DP <= 16);
        int backgroundAlpha = MosaicTileLabel.BACKGROUND_COLOR >>> 24;
        assertTrue("fundo translúcido", backgroundAlpha > 0x40
                && backgroundAlpha < 0xCC);
        // Reserva do selo Áudio: nome longo encolhe antes dele.
        assertTrue(MosaicTileLabel.END_RESERVE_DP >= 80);
    }

    @Test public void labelShowsOnlyOnMosaicTiles() {
        assertTrue(MosaicTileLabel.shouldShow(true, false));
        assertFalse(MosaicTileLabel.shouldShow(true, true));
        assertFalse(MosaicTileLabel.shouldShow(false, false));
        assertFalse(MosaicTileLabel.shouldShow(false, true));
    }
}
