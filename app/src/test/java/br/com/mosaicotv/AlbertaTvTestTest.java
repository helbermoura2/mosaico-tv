package br.com.mosaicotv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Teste removivel Alberta na TV: boca/piscada/zona sem mapa. */
public class AlbertaTvTestTest {
    @Test public void mouthMovesWhileCamilaSpeaks() {
        assertEquals(0f, AlbertaTvTest.mouthOpen(100L, 30000L), 0f);
        assertTrue(AlbertaTvTest.mouthOpen(2000L, 30000L) > 0f);
        assertEquals(0f, AlbertaTvTest.mouthOpen(25000L, 30000L), 0f);
    }

    @Test public void blinksBriefly() {
        assertFalse(AlbertaTvTest.blinking(1000L));
        assertTrue(AlbertaTvTest.blinking(3250L));
    }

    @Test public void zoneNeverCoversMapOrCutsHer() {
        // Sismico com mapa: ~150u acima do quadro.
        float zone = AlbertaTvTest.zoneHeightUnits(240f, true);
        assertTrue(zone >= 90f && zone <= 150f);
        assertTrue(240f - zone >= 42f);
        // Sem mapa: detalhes mantem 110u+.
        float full = AlbertaTvTest.zoneHeightUnits(414f, false);
        assertTrue(full <= 225f && 414f - full >= 110f);
        // Area curta: nao entra cortada.
        assertEquals(0f, AlbertaTvTest.zoneHeightUnits(100f, true), 0f);
    }
}
