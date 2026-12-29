package br.com.mosaicotv;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.accessibility.AccessibilityManager;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

/**
 * Obsidian Liquid Glass Player HUD (beta203):
 * - Compact channel-change display (top-left): smoked translucent glass
 *   card with prismatic top specular edge, squircle channel logo, crisp
 *   editorial title, honest cinema technical micro-chips and coral AO VIVO.
 * - Floating OK Action Dock (bottom): VisionOS-style smoked glass capsule
 *   with circular frosted action discs that invert into luminous Pure
 *   Pearl-White elevated squircles with dark obsidian glyphs on focus.
 */
final class PlayerControls extends FrameLayout {
    enum Icon { PLAY, PREVIOUS, NEXT, CHANNELS, STAR, GRID, HOME, FAVORITE, EXPAND, REMOVE, RECONNECT, SETTINGS, AUDIO, QUALITY, CODECS, FORMAT }

    static final class Action {
        final String title;
        final Icon icon;
        final Runnable run;

        Action(String title, Icon icon, Runnable run) {
            this.title = title;
            this.icon = icon;
            this.run = run;
        }
    }

    private static final int TIMEOUT_MS = 5000;
    private static final PathInterpolator ENTER = new PathInterpolator(.22f, 1f, .36f, 1f);
    private static final PathInterpolator EXIT = new PathInterpolator(.4f, 0f, 1f, 1f);
    private static final int IVORY = DesignSystem.TEXT;

    private final TvPanels ui;
    private final Runnable onClose;
    private final Runnable idle = () -> close(true);
    private final AccessibilityManager accessibility;
    private final LinearLayout streamChipsRow;
    private final TextView streamFallback;
    private View first;
    private boolean closing;

    PlayerControls(Context context, TvPanels ui, View logo, String channel, String detail,
                   List<Action> actions, Runnable onClose) {
        super(context);
        this.ui = ui;
        this.onClose = onClose;
        accessibility = context.getSystemService(AccessibilityManager.class);
        setClipChildren(false);
        setClipToPadding(false);
        boolean compact = actions.isEmpty();
        setPadding(ui.dp(32), ui.dp(compact ? 24 : 6), ui.dp(compact ? 0 : 32),
                ui.dp(compact ? 6 : 24));
        if (!compact) {
            setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[] { 0x00000000, 0x7A000000, 0xEB000000 }));
        }

        int width = compact ? LayoutParams.WRAP_CONTENT : LayoutParams.MATCH_PARENT;
        LinearLayout panel = ui.column();
        panel.setClipChildren(false);
        panel.setClipToPadding(false);
        panel.setPadding(ui.dp(compact ? 14 : 18), ui.dp(compact ? 11 : 14),
                ui.dp(compact ? 16 : 18), ui.dp(compact ? 11 : 14));
        panel.setBackground(LiquidGlass.panel(context,
                compact ? 0xEB131823 : 0xED121620,
                compact ? 0xEB0B0D14 : 0xED0A0C12,
                compact ? 20 : 26,
                DesignSystem.BORDER_STRONG, 1, DesignSystem.SPECULAR_TOP));
        panel.setElevation(ui.dp(12));
        addView(panel, new FrameLayout.LayoutParams(width, -2,
                (compact ? Gravity.TOP : Gravity.BOTTOM) | Gravity.START));

        LinearLayout bar = new LinearLayout(context);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBaselineAligned(false);
        bar.setPadding(ui.dp(2), 0, ui.dp(2), compact ? 0 : ui.dp(12));
        panel.addView(bar, new LinearLayout.LayoutParams(width, -2));

        // Channel logo in crisp rounded container
        int logoSize = ui.dp(compact ? 42 : 40);
        FrameLayout logoHolder = new FrameLayout(context);
        logoHolder.setBackground(ui.glass(0x22FFFFFF, 0x10FFFFFF, 12, 0x2EFFFFFF));
        logoHolder.setClipToOutline(true);
        logoHolder.addView(logo, new FrameLayout.LayoutParams(-1, -1));
        bar.addView(logoHolder, new LinearLayout.LayoutParams(logoSize, logoSize));

        LinearLayout identity = ui.column();
        identity.setPadding(ui.dp(12), 0, ui.dp(10), 0);
        TextView title = ui.text(channel, compact ? 19 : 21, IVORY, true);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        title.setLetterSpacing(-.015f);
        title.setSingleLine();
        title.setEllipsize(TextUtils.TruncateAt.END);
        identity.addView(title);

        TextView subtitle = ui.text(detail, 12, DesignSystem.SECONDARY, false);
        subtitle.setSingleLine();
        subtitle.setEllipsize(TextUtils.TruncateAt.END);
        if (compact) {
            int textWidth = Math.min(ui.dp(460),
                    context.getResources().getDisplayMetrics().widthPixels * 3 / 5);
            title.setMaxWidth(textWidth);
            subtitle.setMaxWidth(textWidth);
        }
        identity.addView(subtitle);

        // Technical micro-chips row (populated honestly via setStreamInfo)
        streamChipsRow = new LinearLayout(context);
        streamChipsRow.setOrientation(LinearLayout.HORIZONTAL);
        streamChipsRow.setGravity(Gravity.CENTER_VERTICAL);
        streamChipsRow.setVisibility(GONE);
        LinearLayout.LayoutParams chipRowPos = new LinearLayout.LayoutParams(-2, -2);
        chipRowPos.topMargin = ui.dp(compact ? 5 : 0);

        streamFallback = ui.text("", 11, DesignSystem.SECONDARY, false);
        streamFallback.setMaxLines(2);
        streamFallback.setVisibility(GONE);

        if (compact) {
            identity.addView(streamChipsRow, chipRowPos);
            identity.addView(streamFallback);
            bar.addView(identity, new LinearLayout.LayoutParams(-2, -2));
        } else {
            bar.addView(identity, new LinearLayout.LayoutParams(0, -2, 1f));
            LinearLayout.LayoutParams dockChipsPos = new LinearLayout.LayoutParams(-2, -2);
            dockChipsPos.setMarginEnd(ui.dp(10));
            bar.addView(streamChipsRow, dockChipsPos);
            identity.addView(streamFallback);
        }

        View live = new HomeDesign(ui).liveBadge();
        LinearLayout.LayoutParams livePosition = new LinearLayout.LayoutParams(-2, -2);
        livePosition.setMarginStart(ui.dp(compact ? 8 : 2));
        bar.addView(live, livePosition);
        if (compact) return;

        // Subtle hairline divider between header and VisionOS action dock row
        View divider = new View(context);
        divider.setBackgroundColor(0x1EFFFFFF);
        LinearLayout.LayoutParams divPos = new LinearLayout.LayoutParams(-1, Math.max(1, ui.dp(1)));
        divPos.bottomMargin = ui.dp(12);
        panel.addView(divider, divPos);

        HorizontalScrollView rail = new HorizontalScrollView(context);
        rail.setFillViewport(true);
        rail.setHorizontalScrollBarEnabled(false);
        rail.setClipChildren(false);
        rail.setClipToPadding(false);
        rail.setPadding(ui.dp(4), ui.dp(4), ui.dp(4), ui.dp(4));
        panel.addView(rail, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout actionRow = new LinearLayout(context);
        actionRow.setClipChildren(false);
        actionRow.setClipToPadding(false);
        actionRow.setGravity(Gravity.CENTER_VERTICAL);
        rail.addView(actionRow, new HorizontalScrollView.LayoutParams(-2, -2));

        View[] buttons = new View[actions.size()];
        for (int index = 0; index < actions.size(); index++) {
            Action action = actions.get(index);
            LinearLayout button = ui.column();
            button.setId(View.generateViewId());
            button.setGravity(Gravity.CENTER_HORIZONTAL);
            button.setClipChildren(false);
            button.setClipToPadding(false);
            button.setPadding(ui.dp(4), ui.dp(4), ui.dp(4), ui.dp(4));
            button.setFocusable(true);
            button.setContentDescription(action.title);

            // Tactile circular/squircle frosted glass disc
            FrameLayout disc = new FrameLayout(context);
            Drawable discIdle = LiquidGlass.panel(context, 0x26FFFFFF, 0x12FFFFFF,
                    18, 0x33FFFFFF, 1, 0x44FFFFFF);
            Drawable discFocused = LiquidGlass.panel(context, 0xFFFFFFFF, DesignSystem.SURFACE_PEARL,
                    18, 0xFFFFFFFF, 2, 0x99FFFFFF);
            disc.setBackground(discIdle);

            PremiumIcons.Animated glyph = new PremiumIcons.Animated(context, kindFor(action.icon));
            glyph.setActive(action.icon == Icon.FAVORITE);
            disc.addView(glyph, new FrameLayout.LayoutParams(ui.dp(24), ui.dp(24), Gravity.CENTER));
            button.addView(disc, new LinearLayout.LayoutParams(ui.dp(50), ui.dp(50)));

            TextView caption = ui.text(action.title, 12, DesignSystem.SECONDARY, true);
            caption.setGravity(Gravity.CENTER);
            caption.setMaxLines(2);
            caption.setEllipsize(TextUtils.TruncateAt.END);
            caption.setPadding(ui.dp(2), ui.dp(6), ui.dp(2), 0);
            button.addView(caption, new LinearLayout.LayoutParams(-1, -2));

            button.setOnFocusChangeListener((view, focused) -> {
                disc.setBackground(focused ? discFocused : discIdle);
                disc.animate().cancel();
                disc.animate().scaleX(focused ? 1.10f : 1f).scaleY(focused ? 1.10f : 1f)
                        .translationY(focused ? -ui.dp(2) : 0f)
                        .setDuration(140).setInterpolator(new DecelerateInterpolator()).start();
                disc.setElevation(focused ? ui.dp(10) : 0);
                if (focused && Build.VERSION.SDK_INT >= 28) {
                    disc.setOutlineSpotShadowColor(0xCCFFFFFF);
                    disc.setOutlineAmbientShadowColor(0x99FFFFFF);
                }
                caption.setTextColor(focused ? IVORY : DesignSystem.SECONDARY);
                glyph.setInverted(focused);
                glyph.setHighlighted(focused);
                glyph.setLooping(focused);
            });
            button.setOnClickListener(view -> {
                if (closing) return;
                close(false);
                action.run.run();
            });
            LinearLayout.LayoutParams cell = new LinearLayout.LayoutParams(ui.dp(92), -2, 1);
            if (index > 0) cell.setMarginStart(ui.dp(6));
            actionRow.addView(button, cell);
            buttons[index] = button;
        }
        first = buttons.length == 0 ? null : buttons[0];
        for (int index = 0; index < buttons.length; index++) {
            View button = buttons[index];
            button.setNextFocusLeftId(buttons[Math.max(0, index - 1)].getId());
            button.setNextFocusRightId(buttons[Math.min(buttons.length - 1, index + 1)].getId());
            button.setNextFocusUpId(button.getId());
            button.setNextFocusDownId(button.getId());
        }
    }

    void setStreamInfo(String info) {
        if (LiquidGlass.bindStreamChips(ui, streamChipsRow, info)) {
            streamFallback.setVisibility(GONE);
        } else {
            streamFallback.setText(info == null ? "" : info);
            streamFallback.setVisibility(info == null || info.isEmpty() ? GONE : VISIBLE);
        }
    }

    void open() {
        boolean compact = first == null;
        if (compact) {
            setAlpha(1f);
            setTranslationY(-ui.dp(18));
            animate().translationY(0).setDuration(240).setInterpolator(ENTER).start();
        } else {
            setAlpha(0f);
            setTranslationY(ui.dp(14));
            animate().alpha(1f).translationY(0).setDuration(220).setInterpolator(ENTER).start();
        }
        if (first != null) first.requestFocus();
        registerInteraction();
    }

    void registerInteraction() {
        removeCallbacks(idle);
        if (closing || (accessibility != null && accessibility.isTouchExplorationEnabled())) return;
        int delay = TIMEOUT_MS;
        if (Build.VERSION.SDK_INT >= 29 && accessibility != null) {
            delay = accessibility.getRecommendedTimeoutMillis(delay,
                    AccessibilityManager.FLAG_CONTENT_CONTROLS | AccessibilityManager.FLAG_CONTENT_TEXT);
        }
        postDelayed(idle, delay);
    }

    void close(boolean animate) {
        if (closing && animate) return;
        closing = true;
        removeCallbacks(idle);
        animate().cancel();
        if (animate) {
            animate().alpha(0f).translationY(ui.dp(8)).setDuration(130)
                    .setInterpolator(EXIT).withEndAction(onClose).start();
        } else {
            onClose.run();
        }
    }

    @Override protected void onDetachedFromWindow() {
        removeCallbacks(idle);
        animate().cancel();
        super.onDetachedFromWindow();
    }

    private static PremiumIcons.Kind kindFor(Icon icon) {
        switch (icon) {
            case PLAY: return PremiumIcons.Kind.PLAY;
            case PREVIOUS: return PremiumIcons.Kind.PREVIOUS;
            case NEXT: return PremiumIcons.Kind.NEXT;
            case CHANNELS: return PremiumIcons.Kind.CHANNELS;
            case STAR: return PremiumIcons.Kind.STAR;
            case GRID: return PremiumIcons.Kind.MOSAIC;
            case HOME: return PremiumIcons.Kind.HOME;
            case FAVORITE: return PremiumIcons.Kind.HEART;
            case EXPAND: return PremiumIcons.Kind.EXPAND;
            case FORMAT: return PremiumIcons.Kind.FORMAT;
            case REMOVE: return PremiumIcons.Kind.REMOVE;
            case RECONNECT: return PremiumIcons.Kind.RECONNECT;
            case SETTINGS: return PremiumIcons.Kind.SETTINGS;
            case AUDIO: return PremiumIcons.Kind.AUDIO;
            case QUALITY: return PremiumIcons.Kind.QUALITY;
            case CODECS: return PremiumIcons.Kind.CODECS;
            default: return PremiumIcons.Kind.CHANNELS;
        }
    }
}
