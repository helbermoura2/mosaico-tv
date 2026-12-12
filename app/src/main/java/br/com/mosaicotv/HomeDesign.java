package br.com.mosaicotv;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Shader;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

final class HomeDesign {
    static final int MUTED = DesignSystem.MUTED;
    static final int GOLD = 0xFFF4CD8B;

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

    private static final int FRAME_INSET_DP = 3;
    private static final int BEZEL_DP = 4;
    private static final int INNER_EDGE_DP = 2;
    private static final int FEET_DP = 9;
    private static final int CONTROL_PANEL_DP = 29;
    static final int PICTURE_INSET_DP = FRAME_INSET_DP + BEZEL_DP + INNER_EDGE_DP;
    static final int RIGHT_INSET_DP = PICTURE_INSET_DP + CONTROL_PANEL_DP;
    static final int BOTTOM_INSET_DP = PICTURE_INSET_DP + FEET_DP;

    private static final int[][] FINISHES = {
            {0xFFA77146, 0xFF513321, 0xFF221610},
            {0xFF8F9DA7, 0xFF4C5157, 0xFF1A1D20},
            {0xFF9A5852, 0xFF552C2B, 0xFF241719},
            {0xFFB49A77, 0xFF695641, 0xFF292119},
    };

    View tvFrame(Context context, boolean stand, int model) {
        int[] finish = FINISHES[Math.floorMod(model, FINISHES.length)];
        return new View(context) {
            private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
            private final RectF outer = new RectF();
            private final RectF opening = new RectF();
            private final RectF console = new RectF();
            private final Path bezel = new Path();
            private final Path feet = new Path();
            private Shader metallic;

            {
                setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            }

            @Override protected void onSizeChanged(int width, int height, int oldWidth, int oldHeight) {
                float inset = panels.dp(FRAME_INSET_DP);
                float widthOfRim = panels.dp(BEZEL_DP);
                float pictureInset = panels.dp(PICTURE_INSET_DP);
                int standHeight = stand ? panels.dp(FEET_DP) : 0;
                outer.set(inset, inset, width - inset, height - inset - standHeight);
                opening.set(pictureInset, pictureInset, width - panels.dp(RIGHT_INSET_DP),
                        height - pictureInset - standHeight);
                console.set(opening.right + widthOfRim, outer.top + widthOfRim,
                        outer.right - widthOfRim, outer.bottom - widthOfRim);
                bezel.reset();
                feet.reset();
                metallic = null;
                if (opening.isEmpty()) return;
                bezel.setFillType(Path.FillType.EVEN_ODD);
                bezel.addRoundRect(outer, panels.dp(6), panels.dp(6), Path.Direction.CW);
                bezel.addRoundRect(opening, panels.dp(8), panels.dp(8), Path.Direction.CW);
                metallic = new LinearGradient(0, outer.top, width * .55f, outer.bottom,
                        finish, new float[]{0f, .4f, 1f}, Shader.TileMode.CLAMP);
                if (stand) {
                    addFoot(width * .26f, height, false);
                    addFoot(width * .74f, height, true);
                }
            }

            private void addFoot(float center, int height, boolean right) {
                float shift = panels.dp(right ? 4 : -4);
                float half = panels.dp(6);
                float base = height - panels.dp(2);
                feet.moveTo(center - half, outer.bottom - 1);
                feet.lineTo(center + half, outer.bottom - 1);
                feet.lineTo(center + shift + half, base);
                feet.lineTo(center + shift - half, base);
                feet.close();
            }

            @Override protected void onDraw(Canvas canvas) {
                if (metallic == null) return;
                paint.setStyle(Paint.Style.FILL);
                paint.setShader(metallic);
                canvas.drawPath(feet, paint);
                canvas.drawPath(bezel, paint);
                paint.setShader(null);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(Math.max(1, panels.dp(1)));
                paint.setColor(0x66000000);
                canvas.drawRoundRect(outer, panels.dp(6), panels.dp(6), paint);
                paint.setColor(0x58FFFFFF);
                canvas.drawLine(outer.left + panels.dp(6), outer.top + 1,
                        outer.right - panels.dp(6), outer.top + 1, paint);
                paint.setColor(0xFF100C0A);
                paint.setStrokeWidth(panels.dp(2));
                canvas.drawRoundRect(opening, panels.dp(8), panels.dp(8), paint);
                drawConsole(canvas);
            }

            private void drawConsole(Canvas canvas) {
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(0x980D0B09);
                canvas.drawRoundRect(console, panels.dp(3), panels.dp(3), paint);
                float radius = Math.min(panels.dp(8), console.width() * .34f);
                float x = console.centerX();
                float upper = console.top + radius + panels.dp(7);
                float lower = upper + radius * 2 + panels.dp(7);
                if (lower + radius >= console.bottom) return;
                drawDial(canvas, x, upper, radius, false);
                drawDial(canvas, x, lower, radius, true);
                float inset = panels.dp(4);
                float grilleTop = lower + radius + panels.dp(10);
                paint.setStrokeWidth(Math.max(1, panels.dp(1)));
                for (float y = grilleTop; y < console.bottom - inset; y += panels.dp(4)) {
                    paint.setColor(0xFF14110E);
                    canvas.drawLine(console.left + inset, y, console.right - inset, y, paint);
                    paint.setColor(0x40D8BA98);
                    canvas.drawLine(console.left + inset, y + 1, console.right - inset, y + 1, paint);
                }
            }

            private void drawDial(Canvas canvas, float x, float y, float radius, boolean second) {
                paint.setColor(0xFF100E0C);
                canvas.drawCircle(x, y + 1, radius + 1, paint);
                paint.setColor(0xFFB89D7B);
                canvas.drawCircle(x, y, radius, paint);
                paint.setColor(0xFF302B26);
                canvas.drawCircle(x, y, radius - panels.dp(2), paint);
                paint.setColor(0xFFE0CCB3);
                paint.setStrokeWidth(Math.max(1, panels.dp(1)));
                canvas.drawLine(x, y, x + radius * (second ? -.45f : .45f), y - radius * .50f, paint);
            }
        };
    }

    /** Dark picture-area backdrop for a home card, tinted a whisper
     * toward its frame model so the channel image (or the large logo
     * fallback) sits in a picture, not in a void, and the light
     * frames stop outshining the content. */
    GradientDrawable cardBackdrop(int model) {
        final int[][] tones = {
                {0xFF171A21, 0xFF0A0B0F},
                {0xFF1D1F26, 0xFF0C0D11},
                {0xFF211B14, 0xFF100D09},
                {0xFF201B11, 0xFF0F0D08},
        };
        int[] tone = tones[((model % tones.length) + tones.length) % tones.length];
        GradientDrawable backdrop = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR, tone);
        backdrop.setCornerRadius(panels.dp(4));
        return backdrop;
    }

    /** Standard AO VIVO badge, as used on the player display. */
    TextView liveBadge() {
        return badge(DesignSystem.TEXT_CAPTION, 10, 4);
    }

    /** Smaller AO VIVO badge for the home tile and cards, where the
     * standard badge read oversized next to the channel name. */
    TextView homeLiveBadge() {
        return badge(9, 7, 2);
    }

    private TextView badge(int textSize, int horizontalPadding, int verticalPadding) {
        TextView badge = panels.text("\u25CF AO VIVO", textSize,
                DesignSystem.ON_PRIMARY, true);
        badge.setGravity(Gravity.CENTER);
        badge.setLetterSpacing(.06f);
        badge.setPadding(panels.dp(horizontalPadding), panels.dp(verticalPadding),
                panels.dp(horizontalPadding), panels.dp(verticalPadding));
        badge.setBackground(panels.glass(DesignSystem.LIVE, DesignSystem.LIVE,
                DesignSystem.RADIUS_PILL, 0));
        badge.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        return badge;
    }
}
