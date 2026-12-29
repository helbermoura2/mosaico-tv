package br.com.mosaicotv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class PremiumLiveTest {
    @Test public void livePulseIsCalmAndSeamless() {
        // Approved demo: 1.6 s pulse, ring expanding and fading, dot
        // swelling gently -- alive, never a strobe.
        assertEquals(1600, PremiumLive.LIVE_LOOP_MS);
        assertEquals(0f, PremiumLive.liveRing(0f), 0.0001f);
        assertTrue(PremiumLive.liveRing(0.999f) > 0.99f);
        assertEquals(PremiumLive.liveRing(0f),
                PremiumLive.liveRing(1f), 0.0001f);
        assertTrue(PremiumLive.liveRing(0.25f)
                < PremiumLive.liveRing(0.5f));
        assertTrue(PremiumLive.liveRing(0.5f)
                < PremiumLive.liveRing(0.75f));
        assertEquals(0.75f, PremiumLive.liveRingAlpha(0f), 0.0001f);
        assertTrue(PremiumLive.liveRingAlpha(0.999f) < 0.01f);
        assertTrue(PremiumLive.liveRingAlpha(0.25f)
                > PremiumLive.liveRingAlpha(0.75f));
        // Dot scale stays gentle and matches itself at the wrap.
        for (float phase = 0f; phase <= 1f; phase += 0.02f) {
            float scale = PremiumLive.liveDotScale(phase);
            assertTrue(scale >= 1f && scale <= 1.2f);
        }
        assertEquals(PremiumLive.liveDotScale(0f),
                PremiumLive.liveDotScale(1f), 0.0001f);
        assertTrue(PremiumLive.liveDotScale(0.5f)
                > PremiumLive.liveDotScale(0f));
    }

    @Test public void badgesNeverPulseInUnison() {
        // Neighbouring badges carry different phase offsets, all in
        // range, so the home cards breathe out of sync.
        java.util.Set<Integer> seen = new java.util.HashSet<>();
        for (int index = 0; index < 12; index++) {
            float offset = PremiumLive.livePhaseOffset(index);
            assertTrue(offset >= 0f && offset < 1f);
            assertTrue(seen.add(Math.round(offset * 1000)));
        }
    }

    @Test public void resumeLoopMatchesPremiumIcons() {
        // One calm cycle in step with the selected-icon loop; shine
        // crosses once, halo breathes, everything seamless.
        assertEquals(PremiumIcons.LOOP_MS, PremiumLive.RESUME_LOOP_MS);
        assertEquals(-1f, PremiumLive.resumeShine(0f), 0.0001f);
        assertEquals(0.5f, PremiumLive.resumeShine(0.5f), 0.0001f);
        assertTrue(PremiumLive.resumeShine(0.25f)
                < PremiumLive.resumeShine(0.75f));
        assertEquals(0f, PremiumLive.resumeShineAlpha(0f), 0.0001f);
        assertEquals(0f, PremiumLive.resumeShineAlpha(1f), 0.0001f);
        assertTrue(PremiumLive.resumeShineAlpha(0.5f) > 0.9f);
        assertEquals(PremiumLive.resumeHalo(0f),
                PremiumLive.resumeHalo(1f), 0.0001f);
        assertEquals(1f, PremiumLive.resumeHalo(0.125f), 0.0001f);
    }

    @Test public void cascadeStaggersAndLands() {
        // Pieces start one after another, the delay is capped, and
        // every piece lands complete (progress 1) in bounded time.
        assertEquals(0, PremiumLive.cascadeDelay(0));
        assertTrue(PremiumLive.cascadeDelay(1)
                < PremiumLive.cascadeDelay(2));
        assertEquals(PremiumLive.CASCADE_MAX_DELAY_MS,
                PremiumLive.cascadeDelay(100));
        assertEquals(0f, PremiumLive.cascadeProgress(0, 3), 0.0001f);
        assertEquals(0f, PremiumLive.cascadeProgress(
                PremiumLive.cascadeDelay(3), 3), 0.0001f);
        assertEquals(1f, PremiumLive.cascadeProgress(
                PremiumLive.cascadeDelay(3)
                        + PremiumLive.CASCADE_DURATION_MS, 3), 0.0001f);
        float mid = PremiumLive.cascadeProgress(
                PremiumLive.cascadeDelay(3)
                        + PremiumLive.CASCADE_DURATION_MS / 2, 3);
        assertTrue(mid > 0f && mid < 1f);
        // Whole home (header, tile, 4 cards, 7 destinations, shelves)
        // finishes its entrance in about a second.
        long total = PremiumLive.cascadeDelay(16)
                + PremiumLive.CASCADE_DURATION_MS;
        assertTrue(total <= 1200);
    }

    @Test public void paletteStaysOnBrand() {
        assertEquals(DesignSystem.LIVE, PremiumLive.DOT);
        assertEquals(0xFFFF3B5C, DesignSystem.LIVE);
        assertEquals(0xFFF4CD8B, PremiumIcons.GOLD);
        assertEquals(0xFFF2F5FA, DesignSystem.FOCUS);
    }
}
