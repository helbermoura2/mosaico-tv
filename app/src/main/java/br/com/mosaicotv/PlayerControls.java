package br.com.mosaicotv;

import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.accessibility.AccessibilityManager;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.util.List;

/**
 * True Liquid Glass Player HUD (beta205):
 * - Compact channel-change display (top-left): real translucent smoked
 *   crystal glass (~60% opacity so broadcast light glows through),
 *   curved top glass reflection, 135° prismatic rim, squircle logo,
 *   honest technical micro-chips and cinema-coral AO VIVO badge.
 * - Floating Centered OK Action Dock (bottom): compact, centered floating
 *   Liquid Glass island (~76% max width, live broadcast visible on both
 *   sides) with 3D curved Liquid Glass jewel lens buttons, sculpted 3D
 *   gradient icons and animated specular light sweep on focus.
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
        setPadding(ui.dp(compact ? 28 : 24), ui.dp(compact ? 22 : 6),
                ui.dp(compact ? 0 : 24), ui.dp(compact ? 6 : 20));
        if (!compact) {
            // Whisper-light bottom vignette so broadcast light shines through the Liquid Glass dock
            setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[] { 0x00000000, 0x18000000, 0x46000000 }));
        }

        int screenPx = context.getResources().getDisplayMetrics().widthPixels;
        int dockWidth = Math.min(ui.dp(770), Math.round(screenPx * 0.78f));
        int panelWidth = compact ? LayoutParams.WRAP_CONTENT : dockWidth;

        LinearLayout panel = ui.column();
        panel.setClipChildren(false);
        panel.setClipToPadding(false);
        panel.setPadding(ui.dp(compact ? 14 : 16), ui.dp(compact ? 10 : 12),
                ui.dp(compact ? 16 : 16), ui.dp(compact ? 10 : 11));
        panel.setBackground(LiquidGlass.videoGlass(context, compact ? 22 : 28));
        panel.setElevation(ui.dp(14));
        addView(panel, new FrameLayout.LayoutParams(panelWidth, -2,
                compact ? (Gravity.TOP | Gravity.START)
                        : (Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL)));

        LinearLayout bar = new LinearLayout(context);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBaselineAligned(false);
        bar.setPadding(ui.dp(2), 0, ui.dp(2), compact ? 0 : ui.dp(9));
        panel.addView(bar, new LinearLayout.LayoutParams(
                compact ? LayoutParams.WRAP_CONTENT : LayoutParams.MATCH_PARENT, -2));

        // Bright frosted glass squircle so both light and dark channel logos read crisply
        int logoSize = ui.dp(compact ? 40 : 36);
        FrameLayout logoHolder = new FrameLayout(context);
        logoHolder.setBackground(LiquidGlass.panel(context, 0x42FFFFFF, 0x20FFFFFF,
                11, 0x55FFFFFF, 1, 0x55FFFFFF));
        logoHolder.setClipToOutline(true);
        logoHolder.addView(logo, new FrameLayout.LayoutParams(-1, -1));
        bar.addView(logoHolder, new LinearLayout.LayoutParams(logoSize, logoSize));

        LinearLayout identity = ui.column();
        identity.setPadding(ui.dp(11), 0, ui.dp(8), 0);
        TextView title = ui.text(channel, compact ? 18 : 19, IVORY, true);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        title.setLetterSpacing(-.015f);
        title.setSingleLine();
        title.setEllipsize(TextUtils.TruncateAt.END);
        identity.addView(title);

        TextView subtitle = ui.text(detail, 11, DesignSystem.SECONDARY, false);
        subtitle.setSingleLine();
        subtitle.setEllipsize(TextUtils.TruncateAt.END);
        if (compact) {
            int textWidth = Math.min(ui.dp(420), screenPx * 3 / 5);
            title.setMaxWidth(textWidth);
            subtitle.setMaxWidth(textWidth);
        }
        identity.addView(subtitle);

        streamChipsRow = new LinearLayout(context);
        streamChipsRow.setOrientation(LinearLayout.HORIZONTAL);
        streamChipsRow.setGravity(Gravity.CENTER_VERTICAL);
        streamChipsRow.setVisibility(GONE);
        LinearLayout.LayoutParams chipRowPos = new LinearLayout.LayoutParams(-2, -2);
        chipRowPos.topMargin = ui.dp(compact ? 4 : 0);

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
            dockChipsPos.setMarginEnd(ui.dp(8));
            bar.addView(streamChipsRow, dockChipsPos);
            identity.addView(streamFallback);
        }

        View live = new HomeDesign(ui).liveBadge();
        LinearLayout.LayoutParams livePosition = new LinearLayout.LayoutParams(-2, -2);
        livePosition.setMarginStart(ui.dp(compact ? 8 : 2));
        bar.addView(live, livePosition);
        if (compact) return;

        // Hairline specular glass separator
        View divider = new View(context);
        divider.setBackgroundColor(0x28FFFFFF);
        LinearLayout.LayoutParams divPos = new LinearLayout.LayoutParams(-1, Math.max(1, ui.dp(1)));
        divPos.bottomMargin = ui.dp(10);
        panel.addView(divider, divPos);

        HorizontalScrollView rail = new HorizontalScrollView(context);
        rail.setFillViewport(true);
        rail.setHorizontalScrollBarEnabled(false);
        rail.setHorizontalFadingEdgeEnabled(true);
        rail.setFadingEdgeLength(ui.dp(24));
        rail.setClipChildren(false);
        rail.setClipToPadding(false);
        rail.setPadding(ui.dp(4), ui.dp(5), ui.dp(4), ui.dp(2));
        panel.addView(rail, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout actionRow = new LinearLayout(context);
        actionRow.setClipChildren(false);
        actionRow.setClipToPadding(false);
        actionRow.setGravity(Gravity.CENTER_HORIZONTAL | Gravity.CENTER_VERTICAL);
        rail.addView(actionRow, new HorizontalScrollView.LayoutParams(-2, -2));

        View[] buttons = new View[actions.size()];
        for (int index = 0; index < actions.size(); index++) {
            Action action = actions.get(index);
            PremiumIcons.Kind iconKind = kindFor(action.icon);
            LinearLayout button = ui.column();
            button.setId(View.generateViewId());
            button.setGravity(Gravity.CENTER_HORIZONTAL);
            button.setClipChildren(false);
            button.setClipToPadding(false);
            button.setPadding(ui.dp(3), ui.dp(2), ui.dp(3), ui.dp(2));
            button.setFocusable(true);
            button.setContentDescription(action.title);

            // Real 3D Liquid Glass Jewel Lens with per-action colored refraction + animated shimmer
            LiquidGlass.GlassLensContainer lens = new LiquidGlass.GlassLensContainer(
                    context, 18, LiquidGlass.tintFor(iconKind));
            PremiumIcons.Animated glyph = new PremiumIcons.Animated(context, iconKind);
            glyph.setActive(action.icon == Icon.FAVORITE);
            lens.addView(glyph, new FrameLayout.LayoutParams(ui.dp(28), ui.dp(28), Gravity.CENTER));
            button.addView(lens, new LinearLayout.LayoutParams(ui.dp(52), ui.dp(52)));

            TextView caption = ui.text(action.title, 11, DesignSystem.SECONDARY, true);
            caption.setGravity(Gravity.CENTER);
            caption.setMaxLines(2);
            caption.setEllipsize(TextUtils.TruncateAt.END);
            caption.setPadding(ui.dp(1), ui.dp(5), ui.dp(1), 0);
            button.addView(caption, new LinearLayout.LayoutParams(-1, -2));

            button.setOnFocusChangeListener((view, focused) -> {
                lens.setLensFocused(focused);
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
            LinearLayout.LayoutParams cell = new LinearLayout.LayoutParams(ui.dp(78), -2);
            if (index > 0) cell.setMarginStart(ui.dp(4));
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
