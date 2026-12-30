package br.com.mosaicotv.mobile;

import android.content.Context;
import android.graphics.drawable.GradientDrawable;

/** Apple iOS / visionOS VIP dark smoked-glass styling helpers for Mosaico Mobile. */
final class MobileDesign {
    static final int OLED_BLACK = 0xFF000000;
    static final int TEXT_PRIMARY = 0xFFF2F5FA;
    static final int TEXT_SECONDARY = 0xFFA6B0C2;
    static final int PEARL_TOP = 0xFFF8FAFE;
    static final int PEARL_BOTTOM = 0xFFE6ECF5;
    static final int ON_PEARL = 0xFF0A0D14;
    static final int LIVE_CORAL = 0xFFFF3B5C;

    private MobileDesign() {}

    static int dp(Context ctx, int value) {
        return Math.round(value * ctx.getResources().getDisplayMetrics().density);
    }

    static GradientDrawable glassCard(Context ctx, int radiusDp) {
        GradientDrawable d = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                new int[] { 0xE0111520, 0xEC080B12 });
        d.setCornerRadius(dp(ctx, radiusDp));
        d.setStroke(Math.max(1, dp(ctx, 1)), 0x26FFFFFF);
        return d;
    }

    static GradientDrawable pill(Context ctx, boolean active) {
        GradientDrawable d = new GradientDrawable(
                GradientDrawable.Orientation.TOP_BOTTOM,
                active ? new int[] { PEARL_TOP, PEARL_BOTTOM }
                       : new int[] { 0xCC151A26, 0xD90B0E16 });
        d.setCornerRadius(dp(ctx, 20));
        d.setStroke(Math.max(1, dp(ctx, 1)), active ? 0xF0FFFFFF : 0x2AFFFFFF);
        return d;
    }

    static GradientDrawable tileBorder(Context ctx, boolean audioActive) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(0x00000000);
        d.setCornerRadius(dp(ctx, 8));
        d.setStroke(dp(ctx, audioActive ? 2 : 1), audioActive ? 0xF2F2F5FA : 0x24FFFFFF);
        return d;
    }

    static GradientDrawable audioBadge(Context ctx, boolean active) {
        GradientDrawable d = new GradientDrawable();
        d.setCornerRadius(dp(ctx, 12));
        d.setColor(active ? 0xE6F2F5FA : 0x99080B12);
        return d;
    }
}
