package br.com.mosaicotv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Beta185: channel display buttons never ellipsise Formato/Codecs. */
public class PlayerControlsLayoutTest {
    @Test public void tenActionsFitTvWithoutScroll() {
        // 1920px at density 2 = 960dp, the Fire Stick TV surface.
        assertTrue(PlayerControls.fitsWithoutScroll(960, 10));
        assertTrue(PlayerControls.cellWidthDp(960, 10) >= 80);
    }

    @Test public void cellNeverBelowLegibleFloor() {
        assertEquals(80, PlayerControls.cellWidthDp(960, 14));
        assertFalse(PlayerControls.fitsWithoutScroll(960, 14));
    }

    @Test public void fewActionsCapAtPremiumWidth() {
        assertEquals(108, PlayerControls.cellWidthDp(960, 4));
    }
}
