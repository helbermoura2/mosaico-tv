package br.com.mosaicotv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Teto Fire TV Stick 4K Max (2 GB) e irmãos mais fracos:
 * mesmo premium contínuo, menos custo por frame; TV forte
 * no teto cheio.
 */
public class PerfTierTest {

    @Test public void fireStickClassIsModestStrongTvIsFull() {
        assertTrue(PerfTier.modest(false, 2_048L, 256));
        assertTrue(PerfTier.modest(false, 1_024L, 128));
        assertTrue(PerfTier.modest(true, 8_192L, 512));
        assertFalse(PerfTier.modest(false, 8_192L, 512));
        assertFalse(PerfTier.modest(false, 0L, 0));
    }

    @Test public void modestRateProtectsDecoders() {
        assertEquals(66, PerfTier.frameMs(4, true));
        assertEquals(50, PerfTier.frameMs(3, true));
        assertEquals(42, PerfTier.frameMs(1, true));
        assertEquals(50, PerfTier.frameMs(4, false));
        assertEquals(33, PerfTier.frameMs(1, false));
        assertEquals(2, PerfTier.rainStride(true));
        assertEquals(1, PerfTier.rainStride(false));
        assertTrue(PerfTier.glassBands(16, true) < 16);
        assertEquals(16, PerfTier.glassBands(16, false));
        assertEquals(2, PerfTier.shineLayers(true));
        assertEquals(3, PerfTier.shineLayers(false));
    }
}
