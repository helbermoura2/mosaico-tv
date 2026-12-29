package br.com.mosaicotv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import org.junit.Test;

/**
 * Regression tests for the Obsidian Liquid Glass visual language (beta203):
 * pure OLED black foundation, honest technical micro-chip parsing, smooth
 * seamless equalizer waves, and high-contrast Pearl CTA / Platinum focus tokens.
 */
public class ObsidianLiquidGlassTest {

    @Test public void streamChipsSplitHonestInfoWithoutInventingData() {
        assertEquals(Collections.emptyList(), DesignSystem.parseStreamChips(null));
        assertEquals(Collections.emptyList(), DesignSystem.parseStreamChips("   "));
        assertEquals(
                Arrays.asList("FULL HD", "1920×1080", "H.264", "AAC 2.0"),
                DesignSystem.parseStreamChips("Full HD 1920×1080  ·  H.264  ·  AAC 2.0"));
        assertEquals(
                Arrays.asList("MeeTube", "HD", "1280×720"),
                DesignSystem.parseStreamChips("MeeTube · HD 1280×720"));
        assertEquals(
                Arrays.asList("4K", "3840×2160", "AV1"),
                DesignSystem.parseStreamChips("4K 3840×2160 · AV1"));
        List<String> minimal = DesignSystem.parseStreamChips("MeeTube");
        assertEquals(Collections.singletonList("MeeTube"), minimal);
    }

    @Test public void equalizerWaveIsBoundedSeamlessAndOutOfPhase() {
        for (int bar = 0; bar < 4; bar++) {
            for (float phase = 0f; phase <= 1f; phase += 0.05f) {
                float height = LiquidGlass.equalizerBarHeight(phase, bar);
                assertTrue("bar height in [0.22, 1.0]", height >= 0.22f && height <= 1.0f);
            }
            assertEquals(
                    LiquidGlass.equalizerBarHeight(0f, bar),
                    LiquidGlass.equalizerBarHeight(1f, bar),
                    0.0001f);
        }
        float b0 = LiquidGlass.equalizerBarHeight(0.2f, 0);
        float b1 = LiquidGlass.equalizerBarHeight(0.2f, 1);
        float b2 = LiquidGlass.equalizerBarHeight(0.2f, 2);
        assertTrue(Math.abs(b0 - b1) > 0.05f || Math.abs(b1 - b2) > 0.05f);
    }

    @Test public void obsidianTokensKeepPureOledBlackAndHighContrastPearlCta() {
        assertEquals(0xFF000000, DesignSystem.BACKGROUND);
        assertEquals(0xFFF2F5FA, DesignSystem.FOCUS);
        assertEquals(0xFFFF3B5C, DesignSystem.LIVE);
        assertNotEquals(DesignSystem.SURFACE_PEARL, DesignSystem.ON_PEARL);
        assertEquals(DesignSystem.SURFACE_PEARL, DesignSystem.PRIMARY);
        assertEquals(DesignSystem.ON_PEARL, DesignSystem.ON_PRIMARY);
        assertTrue((DesignSystem.AMBIENT_SAPPHIRE >>> 24) < 0x40);
        assertTrue((DesignSystem.AMBIENT_VIOLET >>> 24) < 0x40);
        assertTrue((DesignSystem.AMBIENT_CRIMSON >>> 24) < 0x40);
    }

    @Test public void jewelTintCoversEveryIconKindWithOpaqueRgb() {
        for (PremiumIcons.Kind kind : PremiumIcons.Kind.values()) {
            int tint = LiquidGlass.tintFor(kind);
            assertEquals(0xFF, tint >>> 24);
        }
        assertNotEquals(LiquidGlass.tintFor(PremiumIcons.Kind.CHANNELS),
                LiquidGlass.tintFor(PremiumIcons.Kind.MOSAIC));
        assertNotEquals(LiquidGlass.tintFor(PremiumIcons.Kind.STAR),
                LiquidGlass.tintFor(PremiumIcons.Kind.HEART));
    }

    @Test public void playerDockCompactLabelsAvoidOverflow() {
        assertEquals("", PlayerControls.compactLabel(null));
        assertEquals("Formato", PlayerControls.compactLabel("Formato da imagem"));
        assertEquals("Ajustes", PlayerControls.compactLabel("Configurações"));
        assertEquals("Remover", PlayerControls.compactLabel("Remover quadro"));
        assertEquals("Favorito", PlayerControls.compactLabel("Desfavoritar"));
        assertEquals("Controlar", PlayerControls.compactLabel("Controlar player oficial"));
        assertEquals("Recarregar", PlayerControls.compactLabel("Recarregar player oficial"));
        assertEquals("Canais", PlayerControls.compactLabel("Canais"));
        assertEquals("Mosaico", PlayerControls.compactLabel("Mosaico"));
    }
}
