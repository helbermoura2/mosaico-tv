package br.com.mosaicotv;

import android.content.Context;
import android.graphics.Canvas;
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
    /** Official brand gold, exactly as the symbol was tinted before the
     * redesign replaced the logo with a four-colour mark. */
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

    /** The official Mosaico TV symbol (golden mosaic), restored after
     * the redesign briefly replaced the brand with a four-colour mark.
     * Uses the existing official mask asset tinted with the official
     * gold, exactly as before beta69; the mask carries wide transparent
     * padding, so the image is scaled up inside its box to fill it. */
    View logoMark(Context context) {
        FrameLayout mark = new FrameLayout(context);
        mark.setClipChildren(false);
        mark.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        ImageView symbol = new ImageView(context);
        symbol.setImageResource(R.drawable.logo_mascara_simbolo);
        symbol.setColorFilter(GOLD);
        symbol.setScaleType(ImageView.ScaleType.FIT_CENTER);
        symbol.setScaleX(1.85f);
        symbol.setScaleY(1.85f);
        symbol.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        mark.addView(symbol, new FrameLayout.LayoutParams(-1, -1));
        return mark;
    }

    /** Picture-frame television overlay for the home cards and mosaic
     * tiles, in the spirit of a frame-style TV hanging like artwork:
     * a proper frame with thickness and a hint of depth, a thin inner
     * mat (paspatur) between frame and picture, and, on the home
     * cards, two discreet little feet. No glass reflection and no
     * power LED -- the owner asked for a clean frame drawing, nothing
     * drawn over the video itself beyond the frame's own border.
     *
     * Several frame models rotate deterministically by position
     * (matte black, off-white, light wood, discreet gold matching the
     * official logo), so neighbouring squares read as different sets
     * and the arrangement is identical every session. Pure static
     * drawing, never clickable or focusable, inset from the edges so
     * the luminous focus border stays clearly visible around it, and
     * layered under captions/badges by the callers so text is never
     * covered. */
    View tvFrame(Context context, boolean stand, int model) {
        // Frame, outer edge, mat and groove colours per model.
        final int[][] models = {
                // Matte black frame, charcoal mat.
                {0xFF17191D, 0xFF3D434D, 0xFF262A31, 0xFF05070B},
                // Off-white frame, warm white mat (kept muted so it
                // does not glare against the OLED black).
                {0xFFCFCBC0, 0xFFE7E3D8, 0xFFE9E5DA, 0xFF8F8A7D},
                // Light wood frame, cream mat.
                {0xFFAC8352, 0xFFC9A26B, 0xFFE6D9BE, 0xFF6E5230},
                // Discreet gold frame echoing the official logo, dark
                // warm mat.
                {0xFFB9974F, 0xFFD9BE7E, 0xFF2E281B, 0xFF5E4C22},
        };
        final int[] colours = models[((model % models.length) + models.length)
                % models.length];
        return new View(context) {
            private final Paint pen = new Paint(Paint.ANTI_ALIAS_FLAG);

            {
                setClickable(false);
                setFocusable(false);
                setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            }

            @Override protected void onDraw(Canvas canvas) {
                super.onDraw(canvas);
                float width = getWidth();
                float height = getHeight();
                if (width <= 0 || height <= 0) return;
                float inset = panels.dp(3);
                float radius = panels.dp(3);
                float frameWidth = panels.dp(6);
                float matWidth = panels.dp(3);
                RectF outer = new RectF(inset, inset, width - inset,
                        height - inset - (stand ? panels.dp(8) : 0));

                // Soft shadow under the frame, for a hint of depth
                // against the wall-black background.
                pen.setStyle(Paint.Style.STROKE);
                pen.setStrokeWidth(panels.dp(2));
                pen.setColor(0x59000000);
                canvas.drawRoundRect(new RectF(outer.left, outer.top + panels.dp(2),
                        outer.right, outer.bottom + panels.dp(2)), radius, radius, pen);

                // The frame itself: a band with real thickness.
                float half = frameWidth / 2f;
                pen.setStrokeWidth(frameWidth);
                pen.setColor(colours[0]);
                canvas.drawRoundRect(new RectF(outer.left + half, outer.top + half,
                        outer.right - half, outer.bottom - half), radius, radius, pen);
                // Lit outer edge and dark inner groove give the frame
                // its profile instead of a flat stripe.
                pen.setStrokeWidth(Math.max(1, panels.dp(1)));
                pen.setColor(colours[1]);
                canvas.drawRoundRect(outer, radius, radius, pen);
                float groove = frameWidth;
                pen.setColor(colours[3]);
                canvas.drawRoundRect(new RectF(outer.left + groove, outer.top + groove,
                        outer.right - groove, outer.bottom - groove),
                        Math.max(0, radius - 1), Math.max(0, radius - 1), pen);

                // Paspatur: the thin mat between frame and picture.
                float matHalf = matWidth / 2f;
                float matInset = frameWidth + matHalf;
                pen.setStrokeWidth(matWidth);
                pen.setColor(colours[2]);
                canvas.drawRect(outer.left + matInset, outer.top + matInset,
                        outer.right - matInset, outer.bottom - matInset, pen);
                // Hairline where the mat meets the picture.
                float picture = frameWidth + matWidth;
                pen.setStrokeWidth(Math.max(1, panels.dp(1)));
                pen.setColor(colours[3]);
                canvas.drawRect(outer.left + picture, outer.top + picture,
                        outer.right - picture, outer.bottom - picture, pen);

                if (stand) {
                    // Two discreet feet, like the reference set.
                    pen.setStyle(Paint.Style.FILL);
                    pen.setColor(0xFF101216);
                    for (float centre : new float[]{width * .2f, width * .8f}) {
                        Path foot = new Path();
                        foot.moveTo(centre - panels.dp(3), outer.bottom);
                        foot.lineTo(centre + panels.dp(3), outer.bottom);
                        foot.lineTo(centre + panels.dp(2), height - panels.dp(1));
                        foot.lineTo(centre - panels.dp(2), height - panels.dp(1));
                        foot.close();
                        canvas.drawPath(foot, pen);
                    }
                }
            }
        };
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
