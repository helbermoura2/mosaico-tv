package br.com.mosaicotv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Teste removivel Alberta na TV v2: quadros reais/boca/zona. */
public class AlbertaTvTestTest {
    @Test public void entranceThenRealLoopPingPong() {
        assertEquals(0, AlbertaTvTest.frameIndex(0L));
        assertEquals(AlbertaTvTest.ENTRANCE_FRAMES - 1,
                AlbertaTvTest.frameIndex(
                        (AlbertaTvTest.ENTRANCE_FRAMES - 1)
                                * AlbertaTvTest.FRAME_MS));
        // Loop vai-e-vem sem salto: quadros vizinhos diferem <=1.
        int prev = AlbertaTvTest.frameIndex(0L);
        for (long t = 0; t < 30000L; t += AlbertaTvTest.FRAME_MS) {
            int cur = AlbertaTvTest.frameIndex(t);
            assertTrue(Math.abs(cur - prev) <= 1);
            assertTrue(cur >= 0
                    && cur <= AlbertaTvTest.LOOP_LAST);
            prev = cur;
        }
    }

    @Test public void mouthMovesOnlyAfterEntranceWhileCamilaSpeaks() {
        assertEquals(0f, AlbertaTvTest.mouthOpen(500L, 30000L), 0f);
        assertTrue(AlbertaTvTest.mouthOpen(3000L, 30000L) > 0f);
        assertEquals(0f, AlbertaTvTest.mouthOpen(25000L, 30000L), 0f);
    }

    @Test public void zoneNeverCoversMapOrCutsHer() {
        float zone = AlbertaTvTest.zoneHeightUnits(240f, true);
        assertTrue(zone >= 90f && zone <= 150f);
        assertTrue(240f - zone >= 42f);
        float full = AlbertaTvTest.zoneHeightUnits(414f, false);
        assertTrue(full <= 225f && 414f - full >= 110f);
        assertEquals(0f, AlbertaTvTest.zoneHeightUnits(100f, true), 0f);
    }
}
