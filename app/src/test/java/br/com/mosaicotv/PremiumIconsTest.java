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

    @Test public void focusStaysBlueWithGoldVariantReady() {
        assertEquals(0xFF38BDF8, DesignSystem.FOCUS);
        assertEquals(DesignSystem.GOLD, DesignSystem.FOCUS_GOLD_VARIANT);
        assertEquals(PremiumIcons.IVORY, DesignSystem.IVORY);
    }
}
