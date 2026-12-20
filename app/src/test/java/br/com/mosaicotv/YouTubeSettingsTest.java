package br.com.mosaicotv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Escolha do botão YouTube (beta123): três modos, migração do
 * toggle da beta122 e rótulos honestos (L só no oficial interno).
 */
public class YouTubeSettingsTest {

    @Test public void storedModeWins() {
        assertEquals(YouTubeSettings.MODE_MEETUBE,
                YouTubeSettings.resolveMode("meetube", true));
        assertEquals(YouTubeSettings.MODE_TV_APP,
                YouTubeSettings.resolveMode("tv", true));
        assertEquals(YouTubeSettings.MODE_INTERNAL,
                YouTubeSettings.resolveMode("interno", false));
    }

    @Test public void legacyToggleMigrates() {
        // Ligado na beta122 continua interno; desligado, app da TV.
        assertEquals(YouTubeSettings.MODE_INTERNAL,
                YouTubeSettings.resolveMode(null, true));
        assertEquals(YouTubeSettings.MODE_TV_APP,
                YouTubeSettings.resolveMode(null, false));
        assertEquals(YouTubeSettings.MODE_TV_APP,
                YouTubeSettings.resolveMode("", false));
    }

    @Test public void unknownModeFallsBackToMigration() {
        assertEquals(YouTubeSettings.MODE_INTERNAL,
                YouTubeSettings.resolveMode("cobalt", true));
        assertEquals(YouTubeSettings.MODE_TV_APP,
                YouTubeSettings.resolveMode("cobalt", false));
    }

    @Test public void labelsSayWhereTheLIs() {
        assertTrue(YouTubeSettings.modeLabel(
                YouTubeSettings.MODE_INTERNAL).contains("com L"));
        assertTrue(YouTubeSettings.modeLabel(
                YouTubeSettings.MODE_MEETUBE).contains("sem L"));
        assertTrue(YouTubeSettings.modeLabel(
                YouTubeSettings.MODE_MEETUBE).contains("sem anúncio"));
    }

    @Test public void menuMarksOnlyTheCurrentChoice() {
        String current = YouTubeSettings.MODE_MEETUBE;
        assertTrue(YouTubeSettings.menuLabel(
                YouTubeSettings.MODE_MEETUBE, current).startsWith("✓"));
        assertTrue(!YouTubeSettings.menuLabel(
                YouTubeSettings.MODE_INTERNAL, current).startsWith("✓"));
        assertEquals(3, YouTubeSettings.modes().length);
    }

    @Test public void meetubePackageIsTheTvApp() {
        assertEquals("io.yash.meetube.tv", YouTubeSettings.MEETUBE_PACKAGE);
    }
}
