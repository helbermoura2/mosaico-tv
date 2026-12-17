package br.com.mosaicotv;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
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
        TextView button = panels.button(title, activate);
        button.setTextSize(15);
        button.setSingleLine(true);
        button.setPadding(panels.dp(16), 0, panels.dp(16), 0);
        if (primary) {
            button.setTextColor(DesignSystem.ON_PRIMARY);
        }
        focus(button, primary);
        return button;
    }

    void focus(View view, boolean primary) {
        StateListDrawable fills = new StateListDrawable();
        GradientDrawable selected = primary
                ? panels.glass(DesignSystem.LIVE, DesignSystem.LIVE,
                        DesignSystem.RADIUS_CONTROL, DesignSystem.FOCUS, 2)
                : panels.glass(DesignSystem.SURFACE_FOCUSED, DesignSystem.SURFACE_RAISED,
                        DesignSystem.RADIUS_CONTROL, DesignSystem.FOCUS, 2);
        fills.addState(new int[]{android.R.attr.state_pressed}, selected);
        fills.addState(new int[]{android.R.attr.state_focused}, selected);
        fills.addState(new int[0], primary
                ? panels.glass(DesignSystem.PRIMARY, DesignSystem.PRIMARY,
                        DesignSystem.RADIUS_CONTROL, 0)
                : panels.glass(DesignSystem.SURFACE, DesignSystem.SURFACE_SOFT,
                        DesignSystem.RADIUS_CONTROL, DesignSystem.BORDER));
        view.setBackground(fills);
        view.setFocusable(true);
        view.setOnFocusChangeListener((target, focused) -> {
            target.animate().cancel();
            float scale = focused ? 1.03f : 1f;
            target.animate().scaleX(scale).scaleY(scale).setDuration(135)
                    .setInterpolator(new DecelerateInterpolator()).start();
            target.setTranslationZ(focused ? panels.dp(3) : 0);
            // Gold halo around the focused item (approved home demo):
            // the blue focus border stays, the item's shadow turns
            // official gold and breathes with the selected loop.
            if (focused) {
                target.setElevation(panels.dp(6));
                if (android.os.Build.VERSION.SDK_INT >= 28) {
                    target.setOutlineSpotShadowColor(GOLD);
                    target.setOutlineAmbientShadowColor(GOLD);
                }
            } else {
                target.setElevation(0);
            }
            // Premium selected loop (owner's rule): every premium icon
            // inside the focused item loops continuously while it
            // stays selected -- home destinations, cards, shelves --
            // and stops the moment focus leaves. The item itself
            // breathes gently around its focused scale.
            setIconsLooping(target, focused);
            if (focused) startFocusBreath(target);
            else stopFocusBreath(target);
        });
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

    /** Gentle breathing of the focused home item around 1.03, in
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
            float value = 1.03f + 0.008f * breath;
            target.setScaleX(value);
            target.setScaleY(value);
            target.setElevation(panels.dp(6) + panels.dp(2) * breath);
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

    /** Dark neutral picture-area backdrop for a home card, so the
     * channel image (or the large logo fallback) sits in a picture,
     * not in a void. No television frame around it (owner's
     * decision, 2026-12-14: frames ate too much of the picture). */
    GradientDrawable cardBackdrop() {
        GradientDrawable backdrop = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF171A21, 0xFF0A0B0F});
        backdrop.setCornerRadius(panels.dp(10));
        return backdrop;
    }

    /** Standard living AO VIVO badge, as used on the player
     *  display (channel-change display included). */
    View liveBadge() {
        return new PremiumLive.LiveBadge(panels.activity(),
                DesignSystem.TEXT_CAPTION, 10, 4);
    }

    /** Smaller living AO VIVO badge for the home tile and cards,
     *  where the standard badge read oversized next to the channel
     *  name. Same component, same pulse, desynchronised rings. */
    View homeLiveBadge() {
        return new PremiumLive.LiveBadge(panels.activity(), 9, 7, 2);
    }

    /** The living Retomar call to action (approved home demo):
     *  deep-red gradient, gold thread, breathing ivory/gold play
     *  disc, halo and sweeping shine, looping while visible. It
     *  draws its own body and blue focus border, so the shared
     *  focus background is cleared; scale, gold halo and the
     *  selected breathing still come from {@link #focus}. */
    View resumeAction(String title, Runnable activate) {
        PremiumLive.ResumeButton button =
                new PremiumLive.ResumeButton(panels.activity(), title);
        button.setOnClickListener(view -> activate.run());
        focus(button, true);
        button.setBackground(null);
        return button;
    }
}
