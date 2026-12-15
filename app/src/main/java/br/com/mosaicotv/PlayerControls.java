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
    enum Icon { PREVIOUS, NEXT, CHANNELS, STAR, GRID, HOME, FAVORITE, EXPAND, REMOVE, RECONNECT, SETTINGS, AUDIO }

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
        TextView live = new HomeDesign(ui).liveBadge();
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
            Glyph glyph = new Glyph(context, action.icon);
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
                glyph.paint.setColor(focused ? DesignSystem.FOCUS : DesignSystem.SECONDARY);
                glyph.invalidate();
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
        setAlpha(0f);
        setTranslationY(ui.dp(10));
        animate().alpha(1f).translationY(0).setDuration(210).setInterpolator(ENTER).start();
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

    private static final class Glyph extends View {
        private final Icon icon;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();

        Glyph(Context context, Icon icon) {
            super(context);
            this.icon = icon;
            paint.setColor(DesignSystem.SECONDARY);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.65f);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setStrokeJoin(Paint.Join.ROUND);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        @Override protected void onDraw(Canvas canvas) {
            canvas.save();
            canvas.scale(getWidth() / 24f, getHeight() / 24f);
            switch (icon) {
                case PREVIOUS:
                case NEXT:
                    boolean next = icon == Icon.NEXT;
                    float tip = next ? 17 : 7;
                    float tail = next ? 7 : 17;
                    canvas.drawLine(tail, 5, tip, 12, paint);
                    canvas.drawLine(tip, 12, tail, 19, paint);
                    break;
                case CHANNELS:
                    for (int y = 6; y <= 18; y += 6) {
                        canvas.drawLine(4, y, 6, y, paint);
                        canvas.drawLine(10, y, 20, y, paint);
                    }
                    break;
                case GRID:
                    for (int x = 4; x <= 14; x += 10) {
                        for (int y = 4; y <= 14; y += 10) {
                            canvas.drawRoundRect(x, y, x + 6, y + 6, 1, 1, paint);
                        }
                    }
                    break;
                case STAR:
                    path.reset();
                    for (int i = 0; i < 10; i++) {
                        double angle = -Math.PI / 2 + i * Math.PI / 5;
                        float radius = i % 2 == 0 ? 9 : 4.4f;
                        float x = 12 + radius * (float) Math.cos(angle);
                        float y = 12 + radius * (float) Math.sin(angle);
                        if (i == 0) path.moveTo(x, y);
                        else path.lineTo(x, y);
                    }
                    path.close();
                    canvas.drawPath(path, paint);
                    break;
                case FAVORITE:
                    canvas.drawRoundRect(6, 4, 18, 20, 2, 2, paint);
                    canvas.drawLine(9, 12, 15, 12, paint);
                    canvas.drawLine(12, 9, 12, 15, paint);
                    break;
                case EXPAND:
                    canvas.drawRect(4, 6, 20, 18, paint);
                    break;
                case REMOVE:
                    canvas.drawLine(6, 6, 18, 18, paint);
                    canvas.drawLine(18, 6, 6, 18, paint);
                    break;
                case RECONNECT:
                    canvas.drawArc(5, 5, 19, 19, -60, 295, false, paint);
                    canvas.drawLine(19, 5, 19, 11, paint);
                    canvas.drawLine(13, 11, 19, 11, paint);
                    break;
                case SETTINGS:
                    for (int y = 6; y <= 18; y += 6) {
                        float knob = y == 12 ? 15 : 8;
                        canvas.drawLine(4, y, knob - 2, y, paint);
                        canvas.drawCircle(knob, y, 2, paint);
                        canvas.drawLine(knob + 2, y, 20, y, paint);
                    }
                    break;
                case AUDIO:
                    path.moveTo(4, 9);
                    path.lineTo(8, 9);
                    path.lineTo(14, 5);
                    path.lineTo(14, 19);
                    path.lineTo(8, 15);
                    path.lineTo(4, 15);
                    path.close();
                    canvas.drawPath(path, paint);
                    canvas.drawArc(14, 8, 20, 16, -55, 110, false, paint);
                    canvas.drawArc(16, 5.5f, 23, 18.5f, -55, 110, false, paint);
                    break;
                case HOME:
                    path.reset();
                    path.moveTo(3, 11);
                    path.lineTo(12, 4);
                    path.lineTo(21, 11);
                    path.moveTo(6, 10);
                    path.lineTo(6, 20);
                    path.lineTo(10, 20);
                    path.lineTo(10, 15);
                    path.lineTo(14, 15);
                    path.lineTo(14, 20);
                    path.lineTo(18, 20);
                    path.lineTo(18, 10);
                    canvas.drawPath(path, paint);
                    break;
            }
            canvas.restore();
        }
    }
}
