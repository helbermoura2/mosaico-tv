package br.com.mosaicotv;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

final class HomeDesign {
    static final int MUTED = DesignSystem.MUTED;

    enum Symbol { CHANNELS, FAVORITES, MOSAIC, PLAY, LISTS, SETTINGS, NEWS }

    private final TvPanels panels;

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
        });
    }

    View icon(Context context, Symbol symbol) {
        return new View(context) {
            private final Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final Path path = new Path();

            {
                setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
                pen.setColor(DesignSystem.TEXT);
                pen.setStrokeWidth(1.8f);
                pen.setStrokeJoin(Paint.Join.ROUND);
                pen.setStrokeCap(Paint.Cap.ROUND);
                pen.setStyle(Paint.Style.STROKE);
            }

            @Override protected void onDraw(Canvas canvas) {
                super.onDraw(canvas);
                int save = canvas.save();
                canvas.scale(getWidth() / 24f, getHeight() / 24f);
                switch (symbol) {
                    case CHANNELS:
                        canvas.drawRoundRect(3, 4, 21, 17, 3, 3, pen);
                        canvas.drawLine(8, 21, 16, 21, pen);
                        canvas.drawLine(12, 17, 12, 21, pen);
                        break;
                    case FAVORITES:
                        path.reset();
                        path.moveTo(12, 20);
                        path.cubicTo(9, 17, 3, 13, 3, 8);
                        path.cubicTo(3, 3, 9, 2, 12, 7);
                        path.cubicTo(15, 2, 21, 3, 21, 8);
                        path.cubicTo(21, 13, 15, 17, 12, 20);
                        path.close();
                        canvas.drawPath(path, pen);
                        break;
                    case MOSAIC:
                        canvas.drawRoundRect(3, 3, 12, 21, 2, 2, pen);
                        canvas.drawRoundRect(15, 3, 21, 10, 2, 2, pen);
                        canvas.drawRoundRect(15, 13, 21, 21, 2, 2, pen);
                        break;
                    case NEWS:
                        canvas.drawCircle(12, 12, 9, pen);
                        canvas.drawLine(3, 12, 21, 12, pen);
                        canvas.drawOval(new android.graphics.RectF(8, 3, 16, 21), pen);
                        break;
                    case PLAY:
                        canvas.drawRoundRect(2, 5, 22, 19, 4, 4, pen);
                        path.reset();
                        path.moveTo(10, 9);
                        path.lineTo(15, 12);
                        path.lineTo(10, 15);
                        path.close();
                        canvas.drawPath(path, pen);
                        break;
                    case LISTS:
                    case SETTINGS:
                        for (int index = 0; index < 3; index++) {
                            int y = 6 + 6 * index;
                            if (symbol == Symbol.LISTS) {
                                canvas.drawCircle(4, y, 1, pen);
                                canvas.drawLine(9, y, 20, y, pen);
                            } else {
                                int x = index == 1 ? 15 : 8;
                                canvas.drawLine(3, y, x - 2, y, pen);
                                canvas.drawLine(x + 2, y, 21, y, pen);
                                canvas.drawCircle(x, y, 2, pen);
                            }
                        }
                        break;
                }
                canvas.restoreToCount(save);
            }
        };
    }

    /** The four-colour mosaic mark from the concept, drawn with the
     * design-system tile colours so the brand matches every screen. */
    View logoMark(Context context) {
        LinearLayout mark = new LinearLayout(context);
        mark.setOrientation(LinearLayout.VERTICAL);
        mark.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        for (int row = 0; row < 2; row++) {
            LinearLayout line = new LinearLayout(context);
            for (int column = 0; column < 2; column++) {
                View tile = new View(context);
                int color = DesignSystem.tileColor(row * 2 + column);
                tile.setBackground(panels.glass(color, color, 4, 0));
                LinearLayout.LayoutParams cell = new LinearLayout.LayoutParams(0, -1, 1);
                if (column > 0) cell.setMarginStart(panels.dp(3));
                line.addView(tile, cell);
            }
            LinearLayout.LayoutParams lineSize = new LinearLayout.LayoutParams(-1, 0, 1);
            if (row > 0) lineSize.topMargin = panels.dp(3);
            mark.addView(line, lineSize);
        }
        return mark;
    }

    /** Standard AO VIVO badge used on the home tiles and player display. */
    TextView liveBadge() {
        TextView badge = panels.text("\u25CF AO VIVO", DesignSystem.TEXT_CAPTION,
                DesignSystem.ON_PRIMARY, true);
        badge.setGravity(Gravity.CENTER);
        badge.setLetterSpacing(.06f);
        badge.setPadding(panels.dp(10), panels.dp(4), panels.dp(10), panels.dp(4));
        badge.setBackground(panels.glass(DesignSystem.LIVE, DesignSystem.LIVE,
                DesignSystem.RADIUS_PILL, 0));
        badge.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return badge;
    }
}
