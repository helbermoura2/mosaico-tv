package br.com.mosaicotv;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Obsidian Liquid Glass visual language for the whole app (beta203):
 * pure OLED black (#000000), smoked obsidian translucent glass panels
 * with razor-thin prismatic specular top edges, subtle ambient aurora
 * glow, crisp Pearl-White / Liquid-Platinum focus, coral-red AO VIVO
 * badges and sculptural multi-layer icons. The brand itself remains
 * the official golden Mosaico TV logo — kept exclusive and luminous.
 * Every screen (home, 3-column channel browser, mosaic, lists,
 * settings, player banner, OK dock, dialogs) reads its palette, radii
 * and type scale from here.
 */
final class DesignSystem {
    private DesignSystem() {}

    // Surfaces (pure OLED black + smoked obsidian liquid glass)
    static final int BACKGROUND = 0xFF000000;
    static final int SURFACE = 0xE60D1017;
    static final int SURFACE_RAISED = 0xF2161B26;
    static final int SURFACE_SOFT = 0xD9080A0F;
    static final int SURFACE_FOCUSED = 0xF2242B3A;
    static final int SURFACE_PEARL = 0xFFF7F9FC;
    static final int SURFACE_PEARL_PRESSED = 0xFFE2E7F0;
    static final int ON_PEARL = 0xFF0A0D14;

    // Text
    static final int TEXT = 0xFFFFFFFF;
    static final int SECONDARY = 0xFFC7CDD9;
    static final int MUTED = 0xFF8E96A6;

    // Focus (Liquid Platinum / Pearl) and live cinema coral
    static final int FOCUS = 0xFFF2F5FA;
    static final int FOCUS_GLOW = 0x66FFFFFF;
    static final int FOCUS_SUBTLE = 0x42FFFFFF;
    static final int LIVE = 0xFFFF3B5C;
    static final int LIVE_DEEP = 0xFFB81D3A;
    static final int PRIMARY = SURFACE_PEARL;
    static final int ON_PRIMARY = ON_PEARL;
    static final int FAVORITE = 0xFFF4CD8B;

    // Official brand gold + ivory kept for brand harmony and states
    static final int IVORY = PremiumIcons.IVORY;
    static final int GOLD = PremiumIcons.GOLD;
    static final int GOLD_DEEP = PremiumIcons.GOLD_DEEP;
    static final int FOCUS_GOLD_VARIANT = GOLD;

    // Hairline borders and prismatic specular highlights
    static final int BORDER = 0x24FFFFFF;
    static final int BORDER_STRONG = 0x42FFFFFF;
    static final int SPECULAR_TOP = 0x55FFFFFF;

    // Subtle ambient aurora glow pools over pure OLED black
    static final int AMBIENT_SAPPHIRE = 0x2E2563EB;
    static final int AMBIENT_VIOLET = 0x246D28D9;
    static final int AMBIENT_CRIMSON = 0x20BE123C;

    // Tile accent colours, in reading order (not the brand mark).
    private static final int[] TILE_COLORS = {
            0xFF2D9CDB, 0xFFEB5757, 0xFFBB6BD9, 0xFF27AE60
    };

    // Corner radii (dp)
    static final int RADIUS_CARD = 20;
    static final int RADIUS_CONTROL = 16;
    static final int RADIUS_SMALL = 12;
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

    /**
     * Splits an honest {@link StreamInfo} description (such as
     * "Full HD 1920×1080  ·  H.264  ·  AAC 2.0" or
     * "YouTube · Full HD 1920×1080") into clean technical micro-chips
     * without ever inventing resolution or codec details.
     */
    static List<String> parseStreamChips(String info) {
        List<String> chips = new ArrayList<>();
        if (info == null) return chips;
        String trimmed = info.trim();
        if (trimmed.isEmpty()) return chips;
        for (String raw : trimmed.split("·")) {
            String piece = raw.trim();
            if (piece.isEmpty()) continue;
            if (splitResolutionBadge(piece, chips)) continue;
            chips.add(piece);
        }
        return chips;
    }

    private static boolean splitResolutionBadge(String piece, List<String> out) {
        String[] badges = { "Full HD", "4K", "HD", "SD" };
        for (String badge : badges) {
            if (piece.equalsIgnoreCase(badge)) {
                out.add(badge.toUpperCase(Locale.ROOT));
                return true;
            }
            if (piece.length() > badge.length() + 1
                    && piece.regionMatches(true, 0, badge, 0, badge.length())
                    && piece.charAt(badge.length()) == ' ') {
                String rest = piece.substring(badge.length() + 1).trim();
                out.add(badge.toUpperCase(Locale.ROOT));
                if (!rest.isEmpty()) out.add(rest);
                return true;
            }
        }
        return false;
    }
}
