package br.com.mosaicotv;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.Path;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.widget.TextView;

final class HomeDesign {
    static final int GOLD = 0xFFF4CD8B;
    static final int MUTED = 0xFFBEB3A4;

    enum Symbol { CHANNELS, FAVORITES, MOSAIC, PLAY, NEWS, LISTS, SETTINGS }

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
            button.setTextColor(0xFF1F1409);
        }
        focus(button, primary);
        return button;
    }

    void focus(View view, boolean primary) {
        StateListDrawable fills = new StateListDrawable();
        GradientDrawable selected = primary
                ? panels.glass(0xFFFFE6B3, 0xFFEFBD78, 15, 0xFFFFF7E8)
                : panels.glass(0xFF443222, 0xFF251D18, 14, GOLD);
        fills.addState(new int[]{android.R.attr.state_pressed}, selected);
        fills.addState(new int[]{android.R.attr.state_focused}, selected);
        fills.addState(new int[0], primary
                ? panels.glass(0xFFF2CE94, 0xFFDFAC68, 15, 0)
                : panels.glass(0xFF1D1B1B, 0xFF181616, 14, 0));
        view.setBackground(fills);
        view.setFocusable(true);
        view.setOnFocusChangeListener((target, focused) -> {
            target.animate().cancel();
            float scale = focused ? 1.025f : 1f;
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
                pen.setColor(GOLD);
                pen.setStrokeWidth(1.7f);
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
                    case PLAY:
                        canvas.drawRoundRect(2, 5, 22, 19, 4, 4, pen);
                        path.reset();
                        path.moveTo(10, 9);
                        path.lineTo(15, 12);
                        path.lineTo(10, 15);
                        path.close();
                        canvas.drawPath(path, pen);
                        break;
                    case NEWS:
                        canvas.drawCircle(12, 12, 9, pen);
                        canvas.drawLine(3, 12, 21, 12, pen);
                        path.reset();
                        path.moveTo(12, 3);
                        path.cubicTo(16, 7, 16, 17, 12, 21);
                        path.cubicTo(8, 17, 8, 7, 12, 3);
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

    Drawable featureBackground() {
        Drawable motifs = new Drawable() {
            private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private int opacity = 255;

            @Override protected void onBoundsChange(Rect bounds) {
                if (bounds.width() > 0 && bounds.height() > 0) {
                    paint.setShader(new LinearGradient(bounds.centerX(), bounds.bottom,
                            bounds.right, bounds.top, 0x00563518, 0xFFD59A52, Shader.TileMode.CLAMP));
                }
            }

            @Override public void draw(Canvas canvas) {
                Rect bounds = getBounds();
                float unit = Math.min(bounds.height(), panels.dp(190)) * .16f;
                paint.setStrokeWidth(panels.dp(1));
                for (int band = 0; band < 4; band++) {
                    int alpha = (50 - 9 * band) * opacity / 255;
                    float left = bounds.right - unit * (7.4f - band * .72f);
                    float top = bounds.top + bounds.height() * .18f + band * unit * .34f;
                    paint.setAlpha(alpha);
                    paint.setStyle(Paint.Style.FILL);
                    canvas.drawRoundRect(left, top, left + unit * 4, top + unit * 4, unit * .5f, unit * .5f, paint);
                    paint.setAlpha(alpha * 2);
                    paint.setStyle(Paint.Style.STROKE);
                    canvas.drawRoundRect(left, top, left + unit * 4, top + unit * 4, unit * .5f, unit * .5f, paint);
                }
            }

            @Override public void setAlpha(int alpha) {
                opacity = alpha;
                invalidateSelf();
            }

            @Override public void setColorFilter(ColorFilter filter) {
                paint.setColorFilter(filter);
                invalidateSelf();
            }

            @Override public int getOpacity() {
                return PixelFormat.TRANSLUCENT;
            }
        };
        return new LayerDrawable(new Drawable[]{
                panels.glass(0xFF201813, 0xFF452B1C, 21, 0), motifs
        });
    }
}
