package br.com.mosaicotv;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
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
    enum Icon { PREVIOUS, NEXT, CHANNELS, STAR, GRID, HOME, FAVORITE, EXPAND, REMOVE, RECONNECT, SETTINGS }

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
    private static final int IVORY = TvPanels.TEXT;
    private static final int GOLD = TvPanels.ACCENT;

    private final TvPanels ui;
    private final Runnable onClose;
    private final Runnable idle = () -> close(true);
    private final AccessibilityManager accessibility;
    private final boolean banner;
    private View first;
    private boolean closing;

    PlayerControls(Context context, TvPanels ui, View logo, String channel, String detail,
                   List<Action> actions, Runnable onClose) {
        super(context);
        this.ui = ui;
        this.onClose = onClose;
        banner = actions.isEmpty();
        accessibility = context.getSystemService(AccessibilityManager.class);
        setClipChildren(false);
        setClipToPadding(false);
        setPadding(ui.dp(28), ui.dp(4), ui.dp(28), ui.dp(17));

        HomeDesign design = new HomeDesign(ui);
        LinearLayout chrome = ui.column();
        chrome.setClipChildren(false);
        addView(chrome, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));

        LinearLayout bar = new LinearLayout(context);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBaselineAligned(false);
        bar.setPadding(ui.dp(10), ui.dp(6), ui.dp(10), ui.dp(6));
        bar.setBackground(ui.glass(0xFF272018, 0xFF181518, 15, 0x727A5B3E));
        int screenWidth = context.getResources().getConfiguration().screenWidthDp;
        int channelWidth = Math.min(320, Math.max(175, screenWidth - 56));
        if (banner) channelWidth = Math.min(270, channelWidth);
        chrome.addView(bar, new LinearLayout.LayoutParams(ui.dp(channelWidth), -2));

        View accent = new View(context);
        accent.setBackground(ui.glass(HomeDesign.GOLD, 0xFFB18150, 2, 0));
        LinearLayout.LayoutParams accentPosition = new LinearLayout.LayoutParams(ui.dp(3), ui.dp(30));
        accentPosition.setMarginEnd(ui.dp(9));
        bar.addView(accent, accentPosition);
        bar.addView(logo, new LinearLayout.LayoutParams(ui.dp(43), ui.dp(37)));
        LinearLayout identity = ui.column();
        identity.setPadding(ui.dp(9), 0, ui.dp(8), 0);
        TextView title = ui.text(channel, 21, IVORY, true);
        title.setLetterSpacing(-.027f);
        title.setSingleLine();
        title.setEllipsize(TextUtils.TruncateAt.END);
        identity.addView(title);
        if (!channel.equalsIgnoreCase(detail)) {
            TextView subtitle = ui.text(detail, 12, HomeDesign.MUTED, false);
            subtitle.setSingleLine();
            subtitle.setEllipsize(TextUtils.TruncateAt.END);
            identity.addView(subtitle);
        }
        bar.addView(identity, new LinearLayout.LayoutParams(0, -2, 1.6f));

        if (banner) return;

        HorizontalScrollView rail = new HorizontalScrollView(context);
        rail.setFillViewport(true);
        rail.setHorizontalScrollBarEnabled(false);
        rail.setBackground(ui.glass(0xFF191719, 0xFF111116, 17, 0x55534537));
        rail.setPadding(ui.dp(5), ui.dp(3), ui.dp(5), ui.dp(3));
        LinearLayout.LayoutParams railPosition = new LinearLayout.LayoutParams(-1, -2);
        railPosition.topMargin = ui.dp(6);
        chrome.addView(rail, railPosition);
        LinearLayout actionRow = new LinearLayout(context);
        actionRow.setClipChildren(false);
        actionRow.setPadding(ui.dp(2), ui.dp(2), ui.dp(2), ui.dp(2));
        rail.addView(actionRow, new HorizontalScrollView.LayoutParams(-2, -2));
        View[] buttons = new View[actions.size()];
        for (int index = 0; index < actions.size(); index++) {
            Action action = actions.get(index);
            LinearLayout button = ui.column();
            button.setId(View.generateViewId());
            button.setGravity(Gravity.CENTER);
            button.setMinimumHeight(ui.dp(46));
            button.setPadding(ui.dp(3), ui.dp(4), ui.dp(3), ui.dp(4));
            design.focus(button, false);
            button.setContentDescription(action.title);
            Glyph glyph = new Glyph(context, action.icon);
            button.addView(glyph, new LinearLayout.LayoutParams(ui.dp(20), ui.dp(20)));
            TextView caption = ui.text(action.title, 12, IVORY, true);
            caption.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            caption.setGravity(Gravity.CENTER);
            caption.setSingleLine();
            caption.setEllipsize(TextUtils.TruncateAt.END);
            caption.setPadding(0, ui.dp(4), 0, 0);
            button.addView(caption, new LinearLayout.LayoutParams(-1, -2));
            button.setOnClickListener(view -> {
                if (closing) return;
                close(false);
                action.run.run();
            });
            LinearLayout.LayoutParams cell = new LinearLayout.LayoutParams(ui.dp(82), -2, 1);
            if (index > 0) cell.setMarginStart(ui.dp(index == 2 ? 8 : 4));
            actionRow.addView(button, cell);
            buttons[index] = button;
        }
        first = buttons[0];
        for (int index = 0; index < buttons.length; index++) {
            View button = buttons[index];
            button.setNextFocusLeftId(buttons[Math.max(0, index - 1)].getId());
            button.setNextFocusRightId(buttons[Math.min(buttons.length - 1, index + 1)].getId());
            button.setNextFocusUpId(button.getId());
            button.setNextFocusDownId(button.getId());
        }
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
        if (banner) {
            if (!closing) postDelayed(idle, TIMEOUT_MS);
            return;
        }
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
            paint.setColor(GOLD);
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
