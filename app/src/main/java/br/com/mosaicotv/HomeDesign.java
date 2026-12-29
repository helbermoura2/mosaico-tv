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
        button.setTextSize(14);
        button.setSingleLine(true);
        button.setPadding(panels.dp(16), 0, panels.dp(16), 0);
        if (!primary) {
            button.setBackground(pillFocusFill());
        }
        focus(button, primary);
        return button;
    }

    private StateListDrawable pillFocusFill() {
        StateListDrawable fills = new StateListDrawable();
        Drawable focused = LiquidGlass.panel(panels.activity(),
                DesignSystem.SURFACE_FOCUSED, DesignSystem.SURFACE_RAISED,
                DesignSystem.RADIUS_PILL, DesignSystem.FOCUS, 2, 0x80FFFFFF);
        Drawable resting = LiquidGlass.panel(panels.activity(),
                0xE6151924, 0xE60D1017,
                DesignSystem.RADIUS_PILL, DesignSystem.BORDER_STRONG, 1, 0x38FFFFFF);
        fills.addState(new int[] { android.R.attr.state_pressed }, focused);
        fills.addState(new int[] { android.R.attr.state_focused }, focused);
        fills.addState(new int[0], resting);
        return fills;
    }

    void focus(View view, boolean primary) {
        if (view.getBackground() == null) {
            StateListDrawable fills = new StateListDrawable();
            Drawable selected = primary
                    ? LiquidGlass.panel(panels.activity(),
                            0xFFFFFFFF, DesignSystem.SURFACE_PEARL,
                            DesignSystem.RADIUS_CONTROL, DesignSystem.FOCUS, 2, 0x99FFFFFF)
                    : LiquidGlass.panel(panels.activity(),
                            DesignSystem.SURFACE_FOCUSED, DesignSystem.SURFACE_RAISED,
                            DesignSystem.RADIUS_CONTROL, DesignSystem.FOCUS, 2, 0x7AFFFFFF);
            Drawable idle = primary
                    ? LiquidGlass.panel(panels.activity(),
                            DesignSystem.SURFACE_PEARL, 0xFFE6EBF4,
                            DesignSystem.RADIUS_CONTROL, 0, 0, 0x66FFFFFF)
                    : LiquidGlass.panel(panels.activity(),
                            DesignSystem.SURFACE, DesignSystem.SURFACE_SOFT,
                            DesignSystem.RADIUS_CONTROL, DesignSystem.BORDER, 1, 0x26FFFFFF);
            fills.addState(new int[] { android.R.attr.state_pressed }, selected);
            fills.addState(new int[] { android.R.attr.state_focused }, selected);
            fills.addState(new int[0], idle);
            view.setBackground(fills);
        }
        view.setFocusable(true);
        view.setOnFocusChangeListener((target, focused) -> {
            target.animate().cancel();
            float scale = focused ? 1.038f : 1f;
            target.animate().scaleX(scale).scaleY(scale).setDuration(140)
                    .setInterpolator(new DecelerateInterpolator()).start();
            target.setTranslationZ(focused ? panels.dp(5) : 0);
            if (focused) {
                target.setElevation(panels.dp(9));
                if (Build.VERSION.SDK_INT >= 28) {
                    int halo = primary ? 0xB8FFFFFF : DesignSystem.FOCUS_GLOW;
                    target.setOutlineSpotShadowColor(halo);
                    target.setOutlineAmbientShadowColor(halo);
                }
            } else {
                target.setElevation(0);
            }
            setIconsLooping(target, focused);
            if (focused) startFocusBreath(target);
            else stopFocusBreath(target);
        });
    }

    /** VisionOS dock destination item: frameless inside the floating glass capsule at rest,
     *  elevating into a luminous frosted pearl pill with animated icon when focused. */
    void dockItem(View view, TextView label) {
        view.setBackground(LiquidGlass.dockItemFill(panels.activity(), DesignSystem.RADIUS_PILL));
        view.setFocusable(true);
        label.setTextColor(DesignSystem.SECONDARY);
        view.setOnFocusChangeListener((target, focused) -> {
            target.animate().cancel();
            float scale = focused ? 1.05f : 1f;
            target.animate().scaleX(scale).scaleY(scale).setDuration(135)
                    .setInterpolator(new DecelerateInterpolator()).start();
            target.setTranslationZ(focused ? panels.dp(4) : 0);
            target.setElevation(focused ? dp(8) : 0);
            if (focused && Build.VERSION.SDK_INT >= 28) {
                target.setOutlineSpotShadowColor(DesignSystem.FOCUS_GLOW);
                target.setOutlineAmbientShadowColor(DesignSystem.FOCUS_GLOW);
            }
            label.setTextColor(focused ? DesignSystem.TEXT : DesignSystem.SECONDARY);
            setIconsLooping(target, focused);
            if (focused) startFocusBreath(target);
            else stopFocusBreath(target);
        });
    }

    private int dp(int value) {
        return panels.dp(value);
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
        logo.setScaleX(1.32f);
        logo.setScaleY(1.32f);
        logo.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        mark.addView(logo, new FrameLayout.LayoutParams(-1, -1));
        return mark;
    }

    /** Deep smoked obsidian backdrop for home cards with crisp rounded corners. */
    GradientDrawable cardBackdrop() {
        GradientDrawable backdrop = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[] { 0xFF171C26, 0xFF090B10 });
        backdrop.setCornerRadius(panels.dp(16));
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
