package br.com.mosaicotv;

import java.util.Locale;

/**
 * Single visual language for the whole app, derived from the approved
 * "mosaico vivo" home concept: pure OLED black, dark translucent
 * surfaces, white type, a luminous blue focus border, the red AO VIVO
 * badge and four tile accent colours used with restraint. The brand
 * itself is the official golden logo, never these accents.
 * Every screen (home, channel browser, mosaic, lists, settings, player
 * banner and OK menu, dialogs) reads its colours, radii and type sizes
 * from here instead of scattering literals per screen.
 */
final class DesignSystem {
    private DesignSystem() {}

    // Surfaces
    static final int BACKGROUND = 0xFF000000;
    static final int SURFACE = 0xE6111318;
    static final int SURFACE_RAISED = 0xF01B1E26;
    static final int SURFACE_SOFT = 0xFF14161D;
    static final int SURFACE_FOCUSED = 0xFF1D2733;

    // Text
    static final int TEXT = 0xFFFFFFFF;
    static final int SECONDARY = 0xFFC3C8D2;
    static final int MUTED = 0xFF9AA1AE;

    // Focus and live accents
    static final int FOCUS = 0xFF38BDF8;
    static final int LIVE = 0xFFD92D20;
    static final int PRIMARY = LIVE;
    static final int ON_PRIMARY = 0xFFFFFFFF;
    static final int FAVORITE = 0xFFF2C94C;

    // Premium icon language (approved 2026-12-17): warm ivory duotone
    // with official-gold detail. Focus stays the current blue; the
    // gold focus variant is one constant away if the owner chooses it.
    static final int IVORY = PremiumIcons.IVORY;
    static final int GOLD = PremiumIcons.GOLD;
    static final int GOLD_DEEP = PremiumIcons.GOLD_DEEP;
    static final int FOCUS_GOLD_VARIANT = GOLD;

    // Borders
    static final int BORDER = 0x33FFFFFF;
    static final int BORDER_STRONG = 0x59FFFFFF;

    // Tile accent colours, in reading order (not the brand mark).
    private static final int[] TILE_COLORS = {
            0xFF2D9CDB, 0xFFEB5757, 0xFFBB6BD9, 0xFF27AE60
    };

    // Corner radii (dp)
    static final int RADIUS_CARD = 18;
    static final int RADIUS_CONTROL = 14;
    static final int RADIUS_SMALL = 10;
    static final int RADIUS_PILL = 999;

    // Type scale (sp)
    static final int TEXT_TITLE = 25;
    static final int TEXT_HEADING = 20;
    static final int TEXT_BODY = 16;
    static final int TEXT_LABEL = 13;
    static final int TEXT_CAPTION = 11;

    static int tileColor(int index) {
        return TILE_COLORS[Math.floorMod(index, TILE_COLORS.length)];
    }

    /** HH:mm clock for the home top bar. */
    static String clock(int hour, int minute) {
        return String.format(Locale.ROOT, "%02d:%02d",
                Math.floorMod(hour, 24), Math.floorMod(minute, 60));
    }
}
