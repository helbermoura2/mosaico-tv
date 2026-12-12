package br.com.mosaicotv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;

import org.junit.Test;

public class DesignSystemTest {
    @Test public void clockIsZeroPaddedTwentyFourHour() {
        assertEquals("00:00", DesignSystem.clock(0, 0));
        assertEquals("09:05", DesignSystem.clock(9, 5));
        assertEquals("20:42", DesignSystem.clock(20, 42));
        assertEquals("23:59", DesignSystem.clock(23, 59));
    }

    @Test public void tileColoursCycleThroughTheFourLogoTiles() {
        assertEquals(DesignSystem.tileColor(0), DesignSystem.tileColor(4));
        assertEquals(DesignSystem.tileColor(1), DesignSystem.tileColor(5));
        assertNotEquals(DesignSystem.tileColor(0), DesignSystem.tileColor(1));
        assertNotEquals(DesignSystem.tileColor(1), DesignSystem.tileColor(2));
        assertNotEquals(DesignSystem.tileColor(2), DesignSystem.tileColor(3));
    }
}
