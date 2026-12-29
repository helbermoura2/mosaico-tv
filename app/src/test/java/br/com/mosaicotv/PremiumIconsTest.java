package br.com.mosaicotv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class PremiumIconsTest {
    @Test public void easeIsClampedAndMonotonic() {
        assertEquals(0f, PremiumIcons.ease(-1f), 0.0001f);
        assertEquals(0f, PremiumIcons.ease(0f), 0.0001f);
        assertEquals(1f, PremiumIcons.ease(1f), 0.0001f);
        assertEquals(1f, PremiumIcons.ease(2f), 0.0001f);
        assertTrue(PremiumIcons.ease(0.25f) < PremiumIcons.ease(0.5f));
        assertTrue(PremiumIcons.ease(0.5f) < PremiumIcons.ease(0.75f));
    }

    @Test public void gestureIsShortAndSingle() {
        assertTrue(PremiumIcons.GESTURE_MS >= 180);
        assertTrue(PremiumIcons.GESTURE_MS <= 450);
    }

    @Test public void qualityAndCodecsAreDifferentIcons() {
        assertNotEquals(PremiumIcons.Kind.QUALITY, PremiumIcons.Kind.CODECS);
        assertNotEquals(PremiumIcons.Kind.FORMAT, PremiumIcons.Kind.EXPAND);
    }

    @Test public void approvedSetCoversEverySurface() {
        // Demo v2 inventory: home, channels, player menu, mosaic,
        // settings and states. The set must not shrink below it.
        assertTrue(PremiumIcons.Kind.values().length >= 40);
    }

    @Test public void selectedLoopIsContinuousAndSeamless() {
        // Owner's rule: premium loop while selected. One LOOP_MS
        // carries two gesture ping-pongs and one gold-arc turn, and
        // every wave matches itself at the wrap so it never jumps.
        assertTrue(PremiumIcons.LOOP_MS >= 2400);
        assertTrue(PremiumIcons.LOOP_MS <= 4800);
        assertEquals(0f, PremiumIcons.loopPulse(0f), 0.0001f);
        assertEquals(1f, PremiumIcons.loopPulse(0.25f), 0.0001f);
        assertEquals(0f, PremiumIcons.loopPulse(0.5f), 0.0001f);
        assertEquals(1f, PremiumIcons.loopPulse(0.75f), 0.0001f);
        assertEquals(PremiumIcons.loopPulse(0f),
                PremiumIcons.loopPulse(1f), 0.0001f);
        assertEquals(0f, PremiumIcons.loopBreath(0f), 0.0001f);
        assertEquals(1f, PremiumIcons.loopBreath(0.125f), 0.0001f);
        assertEquals(-1f, PremiumIcons.loopBreath(0.375f), 0.0001f);
        assertEquals(PremiumIcons.loopBreath(0f),
                PremiumIcons.loopBreath(1f), 0.0001f);
        assertEquals(0f, PremiumIcons.loopAngle(0f), 0.0001f);
        assertEquals(180f, PremiumIcons.loopAngle(0.5f), 0.0001f);
        assertEquals(0f, PremiumIcons.loopTurn(0.5f), 0.0001f);
        assertEquals(0.5f, PremiumIcons.loopTurn(0.25f), 0.0001f);
    }

    @Test public void loopGestureKindsBehave() {
        // Directional kinds keep turning the same way.
        assertTrue(PremiumIcons.loopsDirectionally(PremiumIcons.Kind.RECONNECT));
        assertTrue(PremiumIcons.loopsDirectionally(PremiumIcons.Kind.UPDATE));
        assertTrue(PremiumIcons.loopsDirectionally(PremiumIcons.Kind.RADAR));
        // State kinds never un-fill/un-draw in the loop.
        for (float phase = 0f; phase < 1f; phase += 0.05f) {
            assertEquals(1f, PremiumIcons.loopGesture(
                    PremiumIcons.Kind.HEART, phase), 0.0001f);
            assertEquals(1f, PremiumIcons.loopGesture(
                    PremiumIcons.Kind.FAVORITES, phase), 0.0001f);
            assertEquals(1f, PremiumIcons.loopGesture(
                    PremiumIcons.Kind.CHECK, phase), 0.0001f);
            assertEquals(1f, PremiumIcons.loopGesture(
                    PremiumIcons.Kind.SWITCH, phase), 0.0001f);
        }
        // Every kind stays in range at every phase, and ping-pong
        // kinds actually move (the beta101 complaint was stillness).
        for (PremiumIcons.Kind kind : PremiumIcons.Kind.values()) {
            for (float phase = 0f; phase < 1f; phase += 0.02f) {
                float gesture = PremiumIcons.loopGesture(kind, phase);
                assertTrue(gesture >= 0f && gesture <= 1f);
            }
        }
        assertTrue(PremiumIcons.loopGesture(PremiumIcons.Kind.SETTINGS, 0.25f)
                > PremiumIcons.loopGesture(PremiumIcons.Kind.SETTINGS, 0f));
        assertTrue(PremiumIcons.loopGesture(PremiumIcons.Kind.GLOBE, 0.25f)
                > PremiumIcons.loopGesture(PremiumIcons.Kind.GLOBE, 0f));
        assertTrue(PremiumIcons.loopGesture(PremiumIcons.Kind.MOSAIC, 0.25f)
                > PremiumIcons.loopGesture(PremiumIcons.Kind.MOSAIC, 0f));
    }

    @Test public void focusUsesLiquidPlatinumWithGoldVariantReady() {
        assertEquals(0xFFF2F5FA, DesignSystem.FOCUS);
        assertEquals(DesignSystem.GOLD, DesignSystem.FOCUS_GOLD_VARIANT);
        assertEquals(PremiumIcons.IVORY, DesignSystem.IVORY);
    }
}
