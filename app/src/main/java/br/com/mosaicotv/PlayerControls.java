package br.com.mosaicotv;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.accessibility.AccessibilityManager;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.HorizontalScrollView;
import android.widget.TextView;

import java.util.List;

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
    private View first;
    private boolean closing;
    private TextView streamDetails;

    PlayerControls(Context context, TvPanels ui, View logo, String channel, String detail,
                   List<Action> actions, Runnable onClose) {
        super(context);
        this.ui = ui;
        this.onClose = onClose;
        accessibility = context.getSystemService(AccessibilityManager.class);
        setClipChildren(false);
        setClipToPadding(false);
        boolean compact = actions.isEmpty();
        // The compact banner sits at the top-left now, so its breathing
        // room flips: generous on top, slim underneath.
        setPadding(ui.dp(33), ui.dp(compact ? 24 : 5), ui.dp(compact ? 0 : 33),
                ui.dp(compact ? 5 : 24));
        if (!compact) {
            setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{0x00000000, 0x88000000, 0xE6000000}));
        }

        int width = compact ? LayoutParams.WRAP_CONTENT : LayoutParams.MATCH_PARENT;
        LinearLayout panel = ui.column();
        panel.setPadding(ui.dp(12), ui.dp(8), ui.dp(12), ui.dp(8));
        panel.setBackground(ui.glass(DesignSystem.SURFACE_RAISED, DesignSystem.SURFACE,
                compact ? DesignSystem.RADIUS_CONTROL : DesignSystem.RADIUS_CARD,
                DesignSystem.BORDER_STRONG));
        addView(panel, new FrameLayout.LayoutParams(width, -2,
                (compact ? Gravity.TOP : Gravity.BOTTOM) | Gravity.START));

        LinearLayout bar = new LinearLayout(context);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBaselineAligned(false);
        bar.setPadding(ui.dp(3), 0, ui.dp(3), compact ? 0 : ui.dp(8));
        panel.addView(bar, new LinearLayout.LayoutParams(width, -2));

        int logoSize = ui.dp(compact ? 34 : 40);
        bar.addView(logo, new LinearLayout.LayoutParams(logoSize, logoSize));
        LinearLayout identity = ui.column();
        identity.setPadding(ui.dp(10), 0, ui.dp(5), 0);
        TextView title = ui.text(channel, compact ? 18 : 22, IVORY, true);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setLetterSpacing(-.015f);
        title.setSingleLine();
        title.setEllipsize(TextUtils.TruncateAt.END);
        identity.addView(title);
        TextView subtitle = ui.text(detail, 12, DesignSystem.SECONDARY, false);
        subtitle.setSingleLine();
        subtitle.setEllipsize(TextUtils.TruncateAt.END);
        if (compact) {
            // Wide enough for "Lista · Full HD 1920×1080 · H.264 · AAC 2.0"
            // without ellipsising the identification away.
            int textWidth = Math.min(ui.dp(460),
                    context.getResources().getDisplayMetrics().widthPixels * 3 / 5);
            title.setMaxWidth(textWidth);
            subtitle.setMaxWidth(textWidth);
        }
        identity.addView(subtitle);
        streamDetails = ui.text("", 12, DesignSystem.SECONDARY, false);
        streamDetails.setMaxLines(2);
        if (compact) streamDetails.setMaxWidth(Math.min(ui.dp(460),
                context.getResources().getDisplayMetrics().widthPixels * 3 / 5));
        streamDetails.setVisibility(GONE);
        identity.addView(streamDetails);
        bar.addView(identity, compact ? new LinearLayout.LayoutParams(-2, -2)
                : new LinearLayout.LayoutParams(0, -2, 1f));
        View live = new HomeDesign(ui).liveBadge();
        LinearLayout.LayoutParams livePosition = new LinearLayout.LayoutParams(-2, -2);
        livePosition.setMarginStart(ui.dp(10));
        bar.addView(live, livePosition);
        if (compact) return;

        HorizontalScrollView rail = new HorizontalScrollView(context);
        rail.setFillViewport(true);
        rail.setHorizontalScrollBarEnabled(false);
        panel.addView(rail, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout actionRow = new LinearLayout(context);
        rail.addView(actionRow, new HorizontalScrollView.LayoutParams(-2, -2));
        View[] buttons = new View[actions.size()];
        for (int index = 0; index < actions.size(); index++) {
            Action action = actions.get(index);
            LinearLayout button = ui.column();
            button.setId(View.generateViewId());
            button.setGravity(Gravity.CENTER);
            button.setMinimumHeight(ui.dp(56));
            button.setBackground(ui.glass(DesignSystem.SURFACE, DesignSystem.SURFACE_SOFT,
                    DesignSystem.RADIUS_CONTROL, DesignSystem.BORDER));
            button.setPadding(ui.dp(3), ui.dp(4), ui.dp(3), ui.dp(4));
            button.setFocusable(true);
            button.setContentDescription(action.title);
            PremiumIcons.Animated glyph = new PremiumIcons.Animated(context, kindFor(action.icon));
            glyph.setActive(action.icon == Icon.FAVORITE);
            button.addView(glyph, new LinearLayout.LayoutParams(ui.dp(22), ui.dp(22)));
            TextView caption = ui.text(action.title, 12, IVORY, true);
            caption.setGravity(Gravity.CENTER);
            caption.setSingleLine();
            caption.setEllipsize(TextUtils.TruncateAt.END);
            caption.setPadding(0, ui.dp(4), 0, 0);
            button.addView(caption, new LinearLayout.LayoutParams(-1, -2));
            button.setOnFocusChangeListener((view, focused) -> {
                view.setBackground(focused
                        ? ui.glass(DesignSystem.SURFACE_FOCUSED, DesignSystem.SURFACE_RAISED,
                                DesignSystem.RADIUS_CONTROL, DesignSystem.FOCUS, 2)
                        : ui.glass(DesignSystem.SURFACE, DesignSystem.SURFACE_SOFT,
                                DesignSystem.RADIUS_CONTROL, DesignSystem.BORDER));
                caption.setTextColor(IVORY);
                glyph.setHighlighted(focused);
                // Premium selected loop while this menu item is
                // focused; stops on focus loss and when the menu
                // closes (selection UI only, never over plain video).
                glyph.setLooping(focused);
            });
            button.setOnClickListener(view -> {
                if (closing) return;
                close(false);
                action.run.run();
            });
            LinearLayout.LayoutParams cell = new LinearLayout.LayoutParams(ui.dp(85), -2, 1);
            if (index > 0) cell.setMarginStart(ui.dp(5));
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
        streamDetails.setText(info);
        streamDetails.setVisibility(info == null || info.isEmpty() ? GONE : VISIBLE);
    }

    void open() {
        boolean compact = first == null;
        if (compact) {
            // Channel-change display: slides in from the top with the
            // channel name legible on the first frame (no fade), and
            // never descends over the Argos tarja below.
            setAlpha(1f);
            setTranslationY(-ui.dp(18));
            animate().translationY(0).setDuration(240).setInterpolator(ENTER).start();
        } else {
            setAlpha(0f);
            setTranslationY(ui.dp(10));
            animate().alpha(1f).translationY(0).setDuration(210).setInterpolator(ENTER).start();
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
            case PLAY: return PremiumIcons.Kind.PLAY; case PREVIOUS: return PremiumIcons.Kind.PREVIOUS;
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
