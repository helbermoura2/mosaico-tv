package br.com.mosaicotv;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

final class HomeDesign {
    static final int MUTED = DesignSystem.MUTED;
    static final int GOLD = 0xFFF4CD8B;

    enum Symbol { CHANNELS, FAVORITES, MOSAIC, PLAY, LISTS, SETTINGS, NEWS }

    private final TvPanels panels;
    private ValueAnimator focusBreath;
    private View breathing;

    HomeDesign(TvPanels panels) {
        this.panels = panels;
    }

    TextView action(String title, Runnable activate, boolean primary) {
        TextView button = primary
                ? panels.pearlButton(title, activate)
                : panels.button(title, activate);
        button.setTextSize(13);
        button.setSingleLine(true);
        button.setPadding(panels.dp(15), 0, panels.dp(15), 0);
        if (!primary) {
            button.setBackground(pillFocusFill());
        }
        focus(button, primary, !primary);
        return button;
    }

    private StateListDrawable pillFocusFill() {
        StateListDrawable fills = new StateListDrawable();
        Drawable focused = LiquidGlass.panel(panels.activity(),
                0xF8F9FBFE, 0xECE4EAF4,
                DesignSystem.RADIUS_PILL, 0xF0FFFFFF, 1, 0x38FFFFFF);
        Drawable resting = LiquidGlass.panel(panels.activity(),
                0xD611151F, 0xE4080B12,
                DesignSystem.RADIUS_PILL, 0x2CFFFFFF, 1, 0x1EFFFFFF);
        fills.addState(new int[] { android.R.attr.state_pressed }, focused);
        fills.addState(new int[] { android.R.attr.state_focused }, focused);
        fills.addState(new int[0], resting);
        return fills;
    }

    void focus(View view, boolean primary) {
        focus(view, primary, false);
    }

    private void focus(View view, boolean primary, boolean invertTextOnFocus) {
        if (view.getBackground() == null) {
            StateListDrawable fills = new StateListDrawable();
            Drawable selected = primary
                    ? LiquidGlass.panel(panels.activity(),
                            0xFFFFFFFF, DesignSystem.SURFACE_PEARL,
                            DesignSystem.RADIUS_CONTROL, DesignSystem.FOCUS, 1, 0x40FFFFFF)
                    : LiquidGlass.panel(panels.activity(),
                            0x38FFFFFF, 0x1CFFFFFF,
                            DesignSystem.RADIUS_CONTROL, 0x8AFFFFFF, 1, 0x26FFFFFF);
            Drawable idle = primary
                    ? LiquidGlass.panel(panels.activity(),
                            DesignSystem.SURFACE_PEARL, 0xFFE6EBF4,
                            DesignSystem.RADIUS_CONTROL, 0, 0, 0x30FFFFFF)
                    : LiquidGlass.panel(panels.activity(),
                            0xCC10141E, 0xD8080B11,
                            DesignSystem.RADIUS_CONTROL, 0x24FFFFFF, 1, 0x18FFFFFF);
            fills.addState(new int[] { android.R.attr.state_pressed }, selected);
            fills.addState(new int[] { android.R.attr.state_focused }, selected);
            fills.addState(new int[0], idle);
            view.setBackground(fills);
        }
        view.setFocusable(true);
        view.setOnFocusChangeListener((target, focused) -> {
            if (invertTextOnFocus && target instanceof TextView) {
                ((TextView) target).setTextColor(
                        focused ? DesignSystem.ON_PEARL : DesignSystem.TEXT);
            }
            target.animate().cancel();
            float scale = focused ? 1.036f : 1f;
            target.animate().scaleX(scale).scaleY(scale).setDuration(135)
                    .setInterpolator(new DecelerateInterpolator()).start();
            target.setTranslationZ(focused ? panels.dp(5) : 0);
            if (focused) {
                target.setElevation(panels.dp(9));
                if (Build.VERSION.SDK_INT >= 28) {
                    target.setOutlineSpotShadowColor(primary ? 0x66000000 : 0x55000000);
                    target.setOutlineAmbientShadowColor(primary ? 0x44FFFFFF : 0x30FFFFFF);
                }
            } else {
                target.setElevation(0);
            }
            setIconsLooping(target, focused);
            if (focused) startFocusBreath(target);
            else stopFocusBreath(target);
        });
    }

    /** VisionOS dock destination item: 3D Liquid Glass jewel lens inside a compact centered capsule. */
    void dockItem(View view, TextView label, LiquidGlass.GlassLensContainer lens,
                  PremiumIcons.Animated icon) {
        view.setBackground(null);
        view.setFocusable(true);
        label.setTextColor(DesignSystem.SECONDARY);
        view.setOnFocusChangeListener((target, focused) -> {
            lens.setLensFocused(focused);
            label.setTextColor(focused ? DesignSystem.TEXT : DesignSystem.SECONDARY);
            icon.setInverted(focused);
            icon.setHighlighted(focused);
            icon.setLooping(focused);
        });
    }

    static PremiumIcons.Kind kindFor(Symbol symbol) {
        switch (symbol) {
            case FAVORITES: return PremiumIcons.Kind.FAVORITES;
            case MOSAIC: return PremiumIcons.Kind.MOSAIC;
            case NEWS: return PremiumIcons.Kind.GLOBE;
            case PLAY: return PremiumIcons.Kind.YOUTUBE;
            case LISTS: return PremiumIcons.Kind.LISTS;
            case SETTINGS: return PremiumIcons.Kind.SETTINGS;
            case CHANNELS:
            default: return PremiumIcons.Kind.CHANNELS;
        }
    }

    private static void setIconsLooping(View view, boolean looping) {
        if (view instanceof PremiumIcons.Animated) {
            PremiumIcons.Animated icon = (PremiumIcons.Animated) view;
            icon.setHighlighted(looping);
            icon.setLooping(looping);
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                setIconsLooping(group.getChildAt(i), looping);
            }
        }
    }

    /** Gentle breathing of the focused home item around 1.038, in
     *  sync with the icon loop; still under reduced motion, and
     *  cancelled on focus loss or detach. */
    private void startFocusBreath(View target) {
        stopFocusBreath(null);
        float scale = Settings.Global.getFloat(
                target.getContext().getContentResolver(),
                Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
        if (scale == 0f) return;
        breathing = target;
        target.animate().cancel();
        focusBreath = ValueAnimator.ofFloat(0f, 1f);
        focusBreath.setDuration(PremiumIcons.LOOP_MS);
        focusBreath.setRepeatCount(ValueAnimator.INFINITE);
        focusBreath.setInterpolator(new LinearInterpolator());
        focusBreath.addUpdateListener(animation -> {
            if (breathing != target || !target.isShown()) {
                stopFocusBreath(target);
                return;
            }
            float breath = PremiumIcons.loopBreath(
                    (float) animation.getAnimatedValue());
            float value = 1.038f + 0.008f * breath;
            target.setScaleX(value);
            target.setScaleY(value);
            target.setElevation(panels.dp(8) + panels.dp(2) * breath);
        });
        target.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View view) {}
            @Override public void onViewDetachedFromWindow(View view) {
                view.removeOnAttachStateChangeListener(this);
                if (breathing == view) stopFocusBreath(view);
            }
        });
        focusBreath.start();
    }

    private void stopFocusBreath(View target) {
        if (focusBreath != null && (target == null || breathing == target)) {
            focusBreath.cancel();
            focusBreath = null;
            breathing = null;
        }
    }

    View icon(Context context, Symbol symbol) {
        PremiumIcons.Kind kind;
        switch (symbol) {
            case FAVORITES: kind = PremiumIcons.Kind.FAVORITES; break;
            case MOSAIC: kind = PremiumIcons.Kind.MOSAIC; break;
            case NEWS: kind = PremiumIcons.Kind.GLOBE; break;
            case PLAY: kind = PremiumIcons.Kind.YOUTUBE; break;
            case LISTS: kind = PremiumIcons.Kind.LISTS; break;
            case SETTINGS: kind = PremiumIcons.Kind.SETTINGS; break;
            case CHANNELS:
            default: kind = PremiumIcons.Kind.CHANNELS; break;
        }
        PremiumIcons.Animated icon = new PremiumIcons.Animated(context, kind);
        icon.setActive(symbol == Symbol.FAVORITES);
        return icon;
    }

    View logoMark(Context context) {
        FrameLayout mark = new FrameLayout(context);
        mark.setClipChildren(false);
        mark.setContentDescription("Mosaico TV");
        ImageView logo = new ImageView(context);
        logo.setImageResource(R.drawable.logo_dourado_transparente);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        logo.setScaleX(1.22f);
        logo.setScaleY(1.22f);
        logo.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        mark.addView(logo, new FrameLayout.LayoutParams(-1, -1));
        return mark;
    }

    /** Deep smoked obsidian backdrop for home cards with crisp rounded corners. */
    GradientDrawable cardBackdrop() {
        GradientDrawable backdrop = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[] { 0xFF121621, 0xFF07090E });
        backdrop.setCornerRadius(panels.dp(18));
        backdrop.setStroke(Math.max(1, panels.dp(1)), 0x22FFFFFF);
        return backdrop;
    }

    /** Standard living AO VIVO badge, as used on the player
     *  display (channel-change display included). */
    View liveBadge() {
        return new PremiumLive.LiveBadge(panels.activity(),
                DesignSystem.TEXT_CAPTION, 10, 4);
    }

    /** Smaller living AO VIVO badge for the home tile and cards. */
    View homeLiveBadge() {
        return new PremiumLive.LiveBadge(panels.activity(), 9.5f, 8, 2.5f);
    }

    /** Flagship Pure Pearl-White Retomar CTA with obsidian ink and liquid sheen. */
    View resumeAction(String title, Runnable activate) {
        PremiumLive.ResumeButton button =
                new PremiumLive.ResumeButton(panels.activity(), title);
        button.setOnClickListener(view -> activate.run());
        focus(button, true);
        button.setBackground(null);
        return button;
    }
}
