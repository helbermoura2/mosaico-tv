package br.com.mosaicotv;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.animation.LinearInterpolator;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Lightweight Obsidian Liquid Glass surfaces, specular highlights,
 * ambient OLED backdrops, technical micro-chips and live equalizer
 * bars tuned for the Fire TV Stick 4K Max (2 GB RAM): zero real-time
 * blur passes, shaders cached by bounds, animations throttled to
 * ~30 fps and strictly paused when hidden or detached.
 */
final class LiquidGlass {
    private LiquidGlass() {}

    /** Smoked obsidian glass panel with razor-thin prismatic top sheen. */
    static Drawable panel(Context context, int topColor, int bottomColor,
                          int radiusDp, int borderColor, int borderWidthDp,
                          int specularTopColor) {
        float density = context.getResources().getDisplayMetrics().density;
        float radius = radiusDp * density;
        GradientDrawable body = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[] { topColor, bottomColor });
        body.setCornerRadius(radius);
        if (borderColor != 0 && borderWidthDp > 0) {
            body.setStroke(Math.max(1, Math.round(borderWidthDp * density)), borderColor);
        }
        if (specularTopColor == 0) return body;
        SpecularRimDrawable sheen = new SpecularRimDrawable(radius, specularTopColor,
                Math.max(1f, density));
        return new LayerDrawable(new Drawable[] { body, sheen });
    }

    /** Floating VisionOS-style smoked glass capsule dock. */
    static Drawable dock(Context context, int radiusDp) {
        return panel(context, 0xEC121620, 0xEC0A0C12, radiusDp,
                DesignSystem.BORDER_STRONG, 1, DesignSystem.SPECULAR_TOP);
    }

    /** Pure Pearl-White primary CTA pill (Apple TV+ / visionOS signature). */
    static StateListDrawable pearlPill(Context context, int radiusDp) {
        StateListDrawable states = new StateListDrawable();
        Drawable focused = panel(context, 0xFFFFFFFF, DesignSystem.SURFACE_PEARL,
                radiusDp, 0xFFFFFFFF, 2, 0xAAFFFFFF);
        Drawable pressed = panel(context, DesignSystem.SURFACE_PEARL_PRESSED,
                0xFFD4DBE8, radiusDp, 0xFFFFFFFF, 2, 0);
        Drawable resting = panel(context, DesignSystem.SURFACE_PEARL,
                0xFFE6EBF4, radiusDp, 0x33FFFFFF, 1, 0x80FFFFFF);
        states.addState(new int[] { android.R.attr.state_pressed }, pressed);
        states.addState(new int[] { android.R.attr.state_focused }, focused);
        states.addState(new int[0], resting);
        return states;
    }

    /** VisionOS dock item highlight: transparent at rest, frosted pearl pill on focus. */
    static StateListDrawable dockItemFill(Context context, int radiusDp) {
        StateListDrawable states = new StateListDrawable();
        Drawable focused = panel(context, 0x4AFFFFFF, 0x24FFFFFF,
                radiusDp, DesignSystem.FOCUS, 1, 0x88FFFFFF);
        Drawable pressed = panel(context, 0x5CFFFFFF, 0x30FFFFFF,
                radiusDp, DesignSystem.FOCUS, 1, 0x88FFFFFF);
        GradientDrawable idle = new GradientDrawable();
        idle.setColor(0x00000000);
        idle.setCornerRadius(radiusDp * context.getResources().getDisplayMetrics().density);
        states.addState(new int[] { android.R.attr.state_pressed }, pressed);
        states.addState(new int[] { android.R.attr.state_focused }, focused);
        states.addState(new int[0], idle);
        return states;
    }

    /** Liquid Platinum / Pearl focus frame with subtle top-left specular gleam. */
    static StateListDrawable focusRing(Context context, int radiusDp) {
        float density = context.getResources().getDisplayMetrics().density;
        float radius = radiusDp * density;
        StateListDrawable states = new StateListDrawable();
        Drawable active = new FocusRingDrawable(radius, DesignSystem.FOCUS,
                Math.max(2f, 2f * density));
        GradientDrawable idle = new GradientDrawable();
        idle.setColor(0x00000000);
        idle.setCornerRadius(radius);
        states.addState(new int[] { android.R.attr.state_focused }, active);
        states.addState(new int[] { android.R.attr.state_pressed }, active);
        states.addState(new int[0], idle);
        return states;
    }

    /** Pure OLED black backdrop with two soft ambient aurora glow pools (zero per-frame alloc). */
    static Drawable ambientBackdrop(int leftGlow, int rightGlow) {
        return new AmbientOledDrawable(leftGlow, rightGlow);
    }

    /** Precision ARRI/cinema translucent micro-chip for resolution and codec badges. */
    static TextView makeChip(TvPanels ui, String label, boolean highlighted) {
        TextView chip = new TextView(ui.activity());
        chip.setText(label);
        chip.setTextSize(10.5f);
        chip.setSingleLine(true);
        chip.setGravity(Gravity.CENTER);
        chip.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        chip.setLetterSpacing(0.04f);
        chip.setTextColor(highlighted ? DesignSystem.TEXT : DesignSystem.SECONDARY);
        chip.setPadding(ui.dp(7), ui.dp(2), ui.dp(7), ui.dp(2));
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(ui.dp(7));
        bg.setColor(highlighted ? 0x2EFFFFFF : 0x1AFFFFFF);
        bg.setStroke(Math.max(1, ui.dp(1)), highlighted ? 0x52FFFFFF : 0x2BFFFFFF);
        chip.setBackground(bg);
        return chip;
    }

    /** Populates a horizontal container with honest technical micro-chips from StreamInfo text. */
    static boolean bindStreamChips(TvPanels ui, LinearLayout container, String streamInfo) {
        container.removeAllViews();
        java.util.List<String> chips = DesignSystem.parseStreamChips(streamInfo);
        if (chips.isEmpty()) {
            container.setVisibility(View.GONE);
            return false;
        }
        int limit = Math.min(chips.size(), 5);
        for (int i = 0; i < limit; i++) {
            String text = chips.get(i);
            boolean highlight = "4K".equalsIgnoreCase(text)
                    || "FULL HD".equalsIgnoreCase(text)
                    || "HD".equalsIgnoreCase(text);
            TextView chip = makeChip(ui, text, highlight);
            LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(-2, -2);
            if (i > 0) params.setMarginStart(ui.dp(5));
            container.addView(chip, params);
        }
        container.setVisibility(View.VISIBLE);
        return true;
    }

    /** Pure math wave for the 4-bar equalizer (0.22..1.0), testable without Android. */
    static float equalizerBarHeight(float phase, int barIndex) {
        float p = phase - (float) Math.floor(phase);
        double angle = (p * 2.0 * Math.PI) + barIndex * 1.45;
        double second = (p * 4.0 * Math.PI) - barIndex * 0.9;
        float wave = (float) (0.5 + 0.32 * Math.sin(angle) + 0.18 * Math.cos(second));
        return Math.max(0.22f, Math.min(1f, wave));
    }

    /** Tiny living 4-bar equalizer for active audio badges and live indicators. */
    static final class AudioEqualizerView extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF bar = new RectF();
        private final int barColor;
        private ValueAnimator animator;
        private long lastDrawMs;
        private float phase = 0.25f;

        AudioEqualizerView(Context context, int barColor) {
            super(context);
            this.barColor = barColor;
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(barColor);
        }

        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            startLoop();
        }

        @Override protected void onDetachedFromWindow() {
            stopLoop();
            super.onDetachedFromWindow();
        }

        @Override protected void onVisibilityChanged(View changedView, int visibility) {
            super.onVisibilityChanged(changedView, visibility);
            if (visibility == VISIBLE) startLoop();
            else stopLoop();
        }

        @Override protected void onWindowVisibilityChanged(int visibility) {
            super.onWindowVisibilityChanged(visibility);
            if (visibility == VISIBLE) startLoop();
            else stopLoop();
        }

        private void startLoop() {
            if (animator != null || !isAttachedToWindow() || !isShown()) return;
            if (PremiumLive.reducedMotion(getContext())) {
                phase = 0.25f;
                invalidate();
                return;
            }
            animator = ValueAnimator.ofFloat(0f, 1f);
            animator.setDuration(1100L);
            animator.setRepeatCount(ValueAnimator.INFINITE);
            animator.setInterpolator(new LinearInterpolator());
            animator.addUpdateListener(anim -> {
                if (!isShown()) {
                    stopLoop();
                    return;
                }
                phase = (float) anim.getAnimatedValue();
                long now = SystemClock.uptimeMillis();
                if (now - lastDrawMs >= 33L) {
                    lastDrawMs = now;
                    invalidate();
                }
            });
            animator.start();
        }

        private void stopLoop() {
            if (animator != null) {
                animator.cancel();
                animator = null;
            }
        }

        @Override protected void onDraw(Canvas canvas) {
            float w = getWidth();
            float h = getHeight();
            if (w <= 0 || h <= 0) return;
            int bars = 4;
            float gap = w * 0.12f;
            float barW = (w - gap * (bars - 1)) / bars;
            float radius = barW / 2f;
            paint.setColor(barColor);
            for (int i = 0; i < bars; i++) {
                float frac = equalizerBarHeight(phase, i);
                float barH = Math.max(barW, h * frac);
                float left = i * (barW + gap);
                float top = (h - barH) * 0.5f;
                bar.set(left, top, left + barW, top + barH);
                canvas.drawRoundRect(bar, radius, radius, paint);
            }
        }
    }

    /** Razor-thin prismatic specular top-edge shimmer for liquid glass panels. */
    private static final class SpecularRimDrawable extends Drawable {
        private final float radius;
        private final int topColor;
        private final float strokeWidth;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private int cachedWidth = -1;
        private int cachedHeight = -1;

        SpecularRimDrawable(float radius, int topColor, float strokeWidth) {
            this.radius = radius;
            this.topColor = topColor;
            this.strokeWidth = strokeWidth;
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(strokeWidth);
        }

        @Override public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.width() <= 0 || b.height() <= 0) return;
            if (cachedWidth != b.width() || cachedHeight != b.height()) {
                cachedWidth = b.width();
                cachedHeight = b.height();
                paint.setShader(new LinearGradient(
                        b.left, b.top, b.left, b.top + b.height() * 0.55f,
                        new int[] { topColor, 0x10FFFFFF, 0x00FFFFFF },
                        new float[] { 0f, 0.38f, 1f },
                        Shader.TileMode.CLAMP));
            }
            float inset = strokeWidth * 0.75f;
            rect.set(b.left + inset, b.top + inset, b.right - inset, b.bottom - inset);
            float r = Math.min(radius, Math.min(rect.width(), rect.height()) * 0.5f);
            canvas.drawRoundRect(rect, r, r, paint);
        }

        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter cf) { paint.setColorFilter(cf); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /** Crisp platinum/pearl focus ring with luminous top-left specular gleam. */
    private static final class FocusRingDrawable extends Drawable {
        private final float radius;
        private final int ringColor;
        private final float strokeWidth;
        private final Paint ring = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private int cachedW = -1;
        private int cachedH = -1;

        FocusRingDrawable(float radius, int ringColor, float strokeWidth) {
            this.radius = radius;
            this.ringColor = ringColor;
            this.strokeWidth = strokeWidth;
            ring.setStyle(Paint.Style.STROKE);
            ring.setStrokeWidth(strokeWidth);
            glow.setStyle(Paint.Style.STROKE);
            glow.setStrokeWidth(strokeWidth * 2.1f);
            glow.setColor(0x28FFFFFF);
        }

        @Override public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.width() <= 0 || b.height() <= 0) return;
            if (cachedW != b.width() || cachedH != b.height()) {
                cachedW = b.width();
                cachedH = b.height();
                ring.setShader(new LinearGradient(
                        b.left, b.top, b.right, b.bottom,
                        new int[] { 0xFFFFFFFF, ringColor, 0xB8DCE3F0, 0xF2FFFFFF },
                        new float[] { 0f, 0.3f, 0.72f, 1f },
                        Shader.TileMode.CLAMP));
            }
            float inset = strokeWidth * 0.55f;
            rect.set(b.left + inset, b.top + inset, b.right - inset, b.bottom - inset);
            float r = Math.min(radius, Math.min(rect.width(), rect.height()) * 0.5f);
            canvas.drawRoundRect(rect, r, r, glow);
            canvas.drawRoundRect(rect, r, r, ring);
        }

        @Override public void setAlpha(int alpha) {
            ring.setAlpha(alpha);
            glow.setAlpha(Math.round(alpha * 0.16f));
        }
        @Override public void setColorFilter(ColorFilter cf) { ring.setColorFilter(cf); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /** Pure OLED #000000 canvas with two whisper-soft radial aurora glow pools. */
    private static final class AmbientOledDrawable extends Drawable {
        private final int leftGlow;
        private final int rightGlow;
        private final Paint leftPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rightPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private int cachedW = -1;
        private int cachedH = -1;

        AmbientOledDrawable(int leftGlow, int rightGlow) {
            this.leftGlow = leftGlow;
            this.rightGlow = rightGlow;
        }

        @Override public void draw(Canvas canvas) {
            Rect b = getBounds();
            canvas.drawColor(DesignSystem.BACKGROUND);
            if (b.width() <= 0 || b.height() <= 0) return;
            if (cachedW != b.width() || cachedH != b.height()) {
                cachedW = b.width();
                cachedH = b.height();
                float r1 = Math.max(b.width(), b.height()) * 0.55f;
                leftPaint.setShader(new RadialGradient(
                        b.left + b.width() * 0.28f, b.top + b.height() * 0.44f, r1,
                        new int[] { leftGlow, 0x00000000 },
                        new float[] { 0f, 1f }, Shader.TileMode.CLAMP));
                float r2 = Math.max(b.width(), b.height()) * 0.50f;
                rightPaint.setShader(new RadialGradient(
                        b.left + b.width() * 0.78f, b.top + b.height() * 0.52f, r2,
                        new int[] { rightGlow, 0x00000000 },
                        new float[] { 0f, 1f }, Shader.TileMode.CLAMP));
            }
            canvas.drawRect(b, leftPaint);
            canvas.drawRect(b, rightPaint);
        }

        @Override public void setAlpha(int alpha) {
            leftPaint.setAlpha(alpha);
            rightPaint.setAlpha(alpha);
        }
        @Override public void setColorFilter(ColorFilter cf) {
            leftPaint.setColorFilter(cf);
            rightPaint.setColorFilter(cf);
        }
        @Override public int getOpacity() { return PixelFormat.OPAQUE; }
    }
}
