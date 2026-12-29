package br.com.mosaicotv;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.os.SystemClock;
import android.view.Gravity;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LinearInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * True Liquid Glass surfaces, 3D curved jewel lenses, prismatic bevels,
 * ambient OLED backdrops, technical micro-chips and live equalizer bars
 * tuned for the Fire TV Stick 4K Max (2 GB RAM): zero real-time blur
 * passes, every shader cached by bounds, animations throttled to ~30 fps
 * and strictly paused when unfocused, hidden or detached.
 */
final class LiquidGlass {
    private LiquidGlass() {}

    /**
     * Real Liquid Glass panel: translucent smoked crystal body, curved
     * upper dome reflection, subtle bottom caustics bounce and a 135°
     * directional prismatic glass bevel rim.
     */
    static Drawable panel(Context context, int topColor, int bottomColor,
                          int radiusDp, int borderColor, int borderWidthDp,
                          int specularTopColor) {
        float density = context.getResources().getDisplayMetrics().density;
        float radius = radiusDp * density;
        float stroke = Math.max(1f, (borderWidthDp > 0 ? borderWidthDp : 1) * density);
        return new LiquidGlassDrawable(topColor, bottomColor, radius,
                borderColor, stroke, specularTopColor, true);
    }

    /** True translucent Liquid Glass HUD card over live video (~62% smoky crystal). */
    static Drawable videoGlass(Context context, int radiusDp) {
        float density = context.getResources().getDisplayMetrics().density;
        return new LiquidGlassDrawable(0x9C161E2E, 0xAD0B0F1A,
                radiusDp * density, 0xC4FFFFFF, Math.max(1.5f, 1.4f * density),
                0x36FFFFFF, true);
    }

    /** Floating VisionOS-style smoked crystal capsule dock for the Home screen. */
    static Drawable dock(Context context, int radiusDp) {
        float density = context.getResources().getDisplayMetrics().density;
        return new LiquidGlassDrawable(0xB8171F30, 0xC80B0F19,
                radiusDp * density, 0xB8FFFFFF, Math.max(1.5f, 1.35f * density),
                0x32FFFFFF, true);
    }

    /** 3D curved Liquid Glass jewel lens for icon buttons (unfocused or focused). */
    static Drawable iconLens(Context context, int radiusDp, int tintColor, boolean focused) {
        float density = context.getResources().getDisplayMetrics().density;
        return new LiquidGlassLensDrawable(radiusDp * density, tintColor, focused, density);
    }

    /** Pure Pearl-White Liquid Crystal primary CTA pill. */
    static StateListDrawable pearlPill(Context context, int radiusDp) {
        StateListDrawable states = new StateListDrawable();
        Drawable focused = panel(context, 0xFFFFFFFF, 0xFFEAF1FC,
                radiusDp, 0xFFFFFFFF, 2, 0x80FFFFFF);
        Drawable pressed = panel(context, DesignSystem.SURFACE_PEARL_PRESSED,
                0xFFD4DBE8, radiusDp, 0xFFFFFFFF, 2, 0x40FFFFFF);
        Drawable resting = panel(context, DesignSystem.SURFACE_PEARL,
                0xFFE3EAF6, radiusDp, 0x99FFFFFF, 1, 0x66FFFFFF);
        states.addState(new int[] { android.R.attr.state_pressed }, pressed);
        states.addState(new int[] { android.R.attr.state_focused }, focused);
        states.addState(new int[0], resting);
        return states;
    }

    /** VisionOS dock item highlight: clean at rest, radiant liquid glass pill on focus. */
    static StateListDrawable dockItemFill(Context context, int radiusDp) {
        StateListDrawable states = new StateListDrawable();
        float density = context.getResources().getDisplayMetrics().density;
        Drawable focused = new LiquidGlassDrawable(0x4CFFFFFF, 0x22C8DCFF,
                radiusDp * density, 0xD9FFFFFF, Math.max(1.5f, 1.35f * density),
                0x48FFFFFF, true);
        Drawable pressed = new LiquidGlassDrawable(0x60FFFFFF, 0x30C8DCFF,
                radiusDp * density, 0xFFFFFFFF, Math.max(1.5f, 1.35f * density),
                0x52FFFFFF, true);
        GradientDrawable idle = new GradientDrawable();
        idle.setColor(0x00000000);
        idle.setCornerRadius(radiusDp * density);
        states.addState(new int[] { android.R.attr.state_pressed }, pressed);
        states.addState(new int[] { android.R.attr.state_focused }, focused);
        states.addState(new int[0], idle);
        return states;
    }

    /** Liquid Platinum / Pearl focus frame with luminous prismatic specular gleam. */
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

    /** Pure OLED black backdrop with two soft ambient aurora glow pools. */
    static Drawable ambientBackdrop(int leftGlow, int rightGlow) {
        return new AmbientOledDrawable(leftGlow, rightGlow);
    }

    /** Per-icon ambient jewel tint (subtle colored light inside each Liquid Glass lens). */
    static int tintFor(PremiumIcons.Kind kind) {
        if (kind == null) return 0xFF7DD3FC;
        switch (kind) {
            case CHANNELS:
            case GLOBE:
            case COUNTRY:
                return 0xFF38BDF8; // sapphire sky
            case MOSAIC:
            case GRID:
            case EXPAND:
                return 0xFFA78BFA; // luminous violet
            case FAVORITES:
            case STAR:
                return 0xFFFBBF24; // warm amber gold
            case HEART:
            case YOUTUBE:
            case REMOVE:
                return 0xFFFF4D6D; // cinema coral ruby
            case AUDIO:
            case QUALITY:
            case FORMAT:
                return 0xFF34D399; // crystal emerald
            case RECONNECT:
            case UPDATE:
            case CODECS:
                return 0xFF60A5FA; // electric ice blue
            case LISTS:
            case SETTINGS:
            case HOME:
            case PREVIOUS:
            case NEXT:
            default:
                return 0xFFCBD5E1; // liquid titanium silver
        }
    }

    /** Precision ARRI/cinema translucent micro-chip for resolution and codec badges. */
    static TextView makeChip(TvPanels ui, String label, boolean highlighted) {
        TextView chip = new TextView(ui.activity());
        chip.setText(label);
        chip.setTextSize(10.5f);
        chip.setSingleLine(true);
        chip.setGravity(Gravity.CENTER);
        chip.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        chip.setLetterSpacing(0.04f);
        chip.setTextColor(highlighted ? DesignSystem.TEXT : 0xFFE2E8F4);
        chip.setPadding(ui.dp(8), ui.dp(2), ui.dp(8), ui.dp(2));
        float d = ui.activity().getResources().getDisplayMetrics().density;
        chip.setBackground(new LiquidGlassDrawable(
                highlighted ? 0x3DFFFFFF : 0x22FFFFFF,
                highlighted ? 0x1AFFFFFF : 0x10FFFFFF,
                8f * d, highlighted ? 0x88FFFFFF : 0x45FFFFFF,
                Math.max(1f, 0.9f * d), highlighted ? 0x30FFFFFF : 0x18FFFFFF, false));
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

    /**
     * 3D Liquid Glass Lens button container: holds a sculpted icon inside
     * a real curved glass squircle that ignites into frosted liquid crystal
     * with a drifting diagonal specular shimmer when focused.
     */
    static final class GlassLensContainer extends FrameLayout {
        private final int radiusDp;
        private final int tintColor;
        private final Drawable idleDrawable;
        private final Drawable focusedDrawable;
        private final Paint sweepPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path clipPath = new Path();
        private final RectF boundsRect = new RectF();
        private ValueAnimator sweepAnimator;
        private long lastDrawMs;
        private float sweepPhase;
        private boolean lensFocused;

        GlassLensContainer(Context context, int radiusDp, int tintColor) {
            super(context);
            this.radiusDp = radiusDp;
            this.tintColor = tintColor;
            this.idleDrawable = iconLens(context, radiusDp, tintColor, false);
            this.focusedDrawable = iconLens(context, radiusDp, tintColor, true);
            setBackground(idleDrawable);
            setWillNotDraw(false);
        }

        void setLensFocused(boolean focused) {
            if (lensFocused == focused) return;
            lensFocused = focused;
            setBackground(focused ? focusedDrawable : idleDrawable);
            animate().cancel();
            float d = getResources().getDisplayMetrics().density;
            animate().scaleX(focused ? 1.12f : 1f).scaleY(focused ? 1.12f : 1f)
                    .translationY(focused ? -3f * d : 0f)
                    .setDuration(145).setInterpolator(new DecelerateInterpolator()).start();
            setElevation(focused ? 12f * d : 2f * d);
            if (Build.VERSION.SDK_INT >= 28) {
                int glow = focused ? ((0xD0 << 24) | (tintColor & 0x00FFFFFF)) : 0x33000000;
                setOutlineSpotShadowColor(glow);
                setOutlineAmbientShadowColor(focused ? 0x99FFFFFF : 0x22000000);
            }
            if (focused) startSweep();
            else stopSweep();
            invalidate();
        }

        private void startSweep() {
            if (sweepAnimator != null || !isAttachedToWindow() || !isShown()) return;
            if (PremiumLive.reducedMotion(getContext())) return;
            sweepAnimator = ValueAnimator.ofFloat(0f, 1f);
            sweepAnimator.setDuration(2600L);
            sweepAnimator.setRepeatCount(ValueAnimator.INFINITE);
            sweepAnimator.setInterpolator(new LinearInterpolator());
            sweepAnimator.addUpdateListener(anim -> {
                if (!lensFocused || !isShown()) {
                    stopSweep();
                    return;
                }
                sweepPhase = (float) anim.getAnimatedValue();
                long now = SystemClock.uptimeMillis();
                if (now - lastDrawMs >= 33L) {
                    lastDrawMs = now;
                    invalidate();
                }
            });
            sweepAnimator.start();
        }

        private void stopSweep() {
            if (sweepAnimator != null) {
                sweepAnimator.cancel();
                sweepAnimator = null;
            }
            sweepPhase = 0f;
        }

        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (lensFocused) startSweep();
        }

        @Override protected void onDetachedFromWindow() {
            stopSweep();
            super.onDetachedFromWindow();
        }

        @Override protected void onVisibilityChanged(View changedView, int visibility) {
            super.onVisibilityChanged(changedView, visibility);
            if (visibility != VISIBLE) stopSweep();
            else if (lensFocused) startSweep();
        }

        @Override protected void dispatchDraw(Canvas canvas) {
            super.dispatchDraw(canvas);
            if (!lensFocused || sweepAnimator == null) return;
            float w = getWidth();
            float h = getHeight();
            if (w <= 0 || h <= 0) return;
            float alpha = PremiumLive.resumeShineAlpha(sweepPhase);
            if (alpha <= 0.01f) return;
            float d = getResources().getDisplayMetrics().density;
            float r = radiusDp * d;
            boundsRect.set(0, 0, w, h);
            clipPath.reset();
            clipPath.addRoundRect(boundsRect, r, r, Path.Direction.CW);
            int save = canvas.save();
            canvas.clipPath(clipPath);
            float band = w * 0.55f;
            float x = (-band) + (w + band * 2f) * sweepPhase;
            sweepPaint.setShader(new LinearGradient(x, 0, x + band, h * 0.8f,
                    new int[] { 0x00FFFFFF,
                            (Math.round(115 * alpha) << 24) | 0x00FFFFFF,
                            0x00FFFFFF },
                    new float[] { 0f, 0.5f, 1f }, Shader.TileMode.CLAMP));
            canvas.drawRect(boundsRect, sweepPaint);
            sweepPaint.setShader(null);
            canvas.restoreToCount(save);
        }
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

    /**
     * Multi-layer Liquid Glass surface drawable: translucent smoked glass fill,
     * curved upper specular dome reflection, subtle bottom caustics reflection,
     * and directional 135° prismatic glass bevel rim.
     */
    private static final class LiquidGlassDrawable extends Drawable {
        private final int topColor;
        private final int bottomColor;
        private final float radius;
        private final int borderColor;
        private final float strokeWidth;
        private final int specularTopColor;
        private final boolean domeSheen;
        private final Paint bodyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint domePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint causticsPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint innerLipPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final RectF innerRect = new RectF();
        private final Path clip = new Path();
        private int cachedW = -1;
        private int cachedH = -1;

        LiquidGlassDrawable(int topColor, int bottomColor, float radius,
                            int borderColor, float strokeWidth,
                            int specularTopColor, boolean domeSheen) {
            this.topColor = topColor;
            this.bottomColor = bottomColor;
            this.radius = radius;
            this.borderColor = borderColor;
            this.strokeWidth = strokeWidth;
            this.specularTopColor = specularTopColor;
            this.domeSheen = domeSheen;
            rimPaint.setStyle(Paint.Style.STROKE);
            rimPaint.setStrokeWidth(strokeWidth);
            innerLipPaint.setStyle(Paint.Style.STROKE);
            innerLipPaint.setStrokeWidth(Math.max(1f, strokeWidth * 0.7f));
        }

        @Override public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.width() <= 0 || b.height() <= 0) return;
            float inset = strokeWidth * 0.5f;
            rect.set(b.left + inset, b.top + inset, b.right - inset, b.bottom - inset);
            float r = Math.min(radius, Math.min(rect.width(), rect.height()) * 0.5f);

            if (cachedW != b.width() || cachedH != b.height()) {
                cachedW = b.width();
                cachedH = b.height();
                bodyPaint.setShader(new LinearGradient(
                        b.left, b.top, b.right * 0.35f, b.bottom,
                        topColor, bottomColor, Shader.TileMode.CLAMP));
                if (domeSheen && specularTopColor != 0) {
                    domePaint.setShader(new LinearGradient(
                            b.left, b.top, b.left, b.top + b.height() * 0.52f,
                            new int[] { specularTopColor, 0x0EFFFFFF, 0x00FFFFFF },
                            new float[] { 0f, 0.42f, 1f }, Shader.TileMode.CLAMP));
                    causticsPaint.setShader(new LinearGradient(
                            b.left, b.bottom - b.height() * 0.22f, b.left, b.bottom,
                            new int[] { 0x00C8E4FF, 0x1CC8E4FF },
                            new float[] { 0f, 1f }, Shader.TileMode.CLAMP));
                }
                if (borderColor != 0) {
                    int bAlpha = borderColor >>> 24;
                    int midAlpha = Math.max(0x16, bAlpha / 5);
                    int tailAlpha = Math.max(0x36, (bAlpha * 6) / 10);
                    rimPaint.setShader(new LinearGradient(
                            b.left, b.top, b.right, b.bottom,
                            new int[] {
                                    borderColor,
                                    (midAlpha << 24) | 0x00FFFFFF,
                                    (Math.max(0x10, midAlpha / 2) << 24) | 0x00FFFFFF,
                                    (tailAlpha << 24) | 0x00CFE6FF
                            },
                            new float[] { 0f, 0.34f, 0.68f, 1f }, Shader.TileMode.CLAMP));
                }
                innerLipPaint.setShader(new LinearGradient(
                        b.left, b.top, b.left, b.top + b.height() * 0.38f,
                        new int[] { 0x30FFFFFF, 0x00FFFFFF },
                        new float[] { 0f, 1f }, Shader.TileMode.CLAMP));
            }

            if ((topColor >>> 24) > 0 || (bottomColor >>> 24) > 0) {
                canvas.drawRoundRect(rect, r, r, bodyPaint);
            }
            if (domeSheen && specularTopColor != 0) {
                clip.reset();
                clip.addRoundRect(rect, r, r, Path.Direction.CW);
                int save = canvas.save();
                canvas.clipPath(clip);
                canvas.drawRect(rect.left, rect.top, rect.right,
                        rect.top + rect.height() * 0.54f, domePaint);
                canvas.drawRect(rect.left, rect.bottom - rect.height() * 0.24f,
                        rect.right, rect.bottom, causticsPaint);
                canvas.restoreToCount(save);
            }
            if (domeSheen) {
                float lipInset = strokeWidth + 0.8f;
                innerRect.set(b.left + lipInset, b.top + lipInset,
                        b.right - lipInset, b.bottom - lipInset);
                float ir = Math.max(0f, r - strokeWidth);
                canvas.drawRoundRect(innerRect, ir, ir, innerLipPaint);
            }
            if (borderColor != 0) {
                canvas.drawRoundRect(rect, r, r, rimPaint);
            }
        }

        @Override public void setAlpha(int alpha) {
            bodyPaint.setAlpha(alpha);
            rimPaint.setAlpha(alpha);
        }
        @Override public void setColorFilter(ColorFilter cf) { bodyPaint.setColorFilter(cf); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }

    /**
     * 3D curved Liquid Glass jewel lens for action buttons: tinted translucent
     * glass with an arched specular glass dome on top, subtle colored internal
     * glow at the base, and a 135° prismatic crystal rim.
     */
    private static final class LiquidGlassLensDrawable extends Drawable {
        private final float radius;
        private final int tintColor;
        private final boolean focused;
        private final float density;
        private final Paint basePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint tintPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint domePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF rect = new RectF();
        private final RectF domeRect = new RectF();
        private final Path clip = new Path();
        private int cachedW = -1;
        private int cachedH = -1;

        LiquidGlassLensDrawable(float radius, int tintColor, boolean focused, float density) {
            this.radius = radius;
            this.tintColor = tintColor & 0x00FFFFFF;
            this.focused = focused;
            this.density = density;
            rimPaint.setStyle(Paint.Style.STROKE);
            rimPaint.setStrokeWidth(Math.max(1.2f, (focused ? 1.8f : 1.25f) * density));
        }

        @Override public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.width() <= 0 || b.height() <= 0) return;
            float inset = rimPaint.getStrokeWidth() * 0.5f;
            rect.set(b.left + inset, b.top + inset, b.right - inset, b.bottom - inset);
            float r = Math.min(radius, Math.min(rect.width(), rect.height()) * 0.5f);

            if (cachedW != b.width() || cachedH != b.height()) {
                cachedW = b.width();
                cachedH = b.height();
                if (focused) {
                    basePaint.setShader(new LinearGradient(
                            b.left, b.top, b.right, b.bottom,
                            0xFCFFFFFF, 0xE6DCE8F8, Shader.TileMode.CLAMP));
                    tintPaint.setShader(new RadialGradient(
                            b.centerX(), b.bottom, b.width() * 0.85f,
                            (0x38 << 24) | tintColor, 0x00000000, Shader.TileMode.CLAMP));
                    domePaint.setShader(new LinearGradient(
                            b.left, b.top, b.left, b.top + b.height() * 0.48f,
                            0x88FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
                    rimPaint.setShader(new LinearGradient(
                            b.left, b.top, b.right, b.bottom,
                            new int[] { 0xFFFFFFFF, (0xAA << 24) | tintColor, 0xFFFFFFFF },
                            new float[] { 0f, 0.52f, 1f }, Shader.TileMode.CLAMP));
                } else {
                    basePaint.setShader(new LinearGradient(
                            b.left, b.top, b.left, b.bottom,
                            0x75263046, 0x8F101522, Shader.TileMode.CLAMP));
                    tintPaint.setShader(new RadialGradient(
                            b.centerX(), b.bottom * 0.96f, b.width() * 0.78f,
                            (0x48 << 24) | tintColor, 0x00000000, Shader.TileMode.CLAMP));
                    domePaint.setShader(new LinearGradient(
                            b.left, b.top, b.left, b.top + b.height() * 0.48f,
                            0x52FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
                    rimPaint.setShader(new LinearGradient(
                            b.left, b.top, b.right, b.bottom,
                            new int[] {
                                    0xCCFFFFFF,
                                    0x28FFFFFF,
                                    0x18FFFFFF,
                                    (0x80 << 24) | tintColor
                            },
                            new float[] { 0f, 0.35f, 0.68f, 1f }, Shader.TileMode.CLAMP));
                }
            }

            canvas.drawRoundRect(rect, r, r, basePaint);
            clip.reset();
            clip.addRoundRect(rect, r, r, Path.Direction.CW);
            int save = canvas.save();
            canvas.clipPath(clip);
            // Colored internal jewel glow rising from the bottom of the lens
            canvas.drawRect(rect, tintPaint);
            // Curved upper glass dome highlight (signature Liquid Glass refraction)
            domeRect.set(rect.left - rect.width() * 0.12f,
                    rect.top - rect.height() * 0.28f,
                    rect.right + rect.width() * 0.12f,
                    rect.top + rect.height() * 0.50f);
            canvas.drawOval(domeRect, domePaint);
            canvas.restoreToCount(save);
            canvas.drawRoundRect(rect, r, r, rimPaint);
        }

        @Override public void setAlpha(int alpha) {
            basePaint.setAlpha(alpha);
            rimPaint.setAlpha(alpha);
        }
        @Override public void setColorFilter(ColorFilter cf) { basePaint.setColorFilter(cf); }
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
            glow.setStrokeWidth(strokeWidth * 2.2f);
            glow.setColor(0x30FFFFFF);
        }

        @Override public void draw(Canvas canvas) {
            Rect b = getBounds();
            if (b.width() <= 0 || b.height() <= 0) return;
            if (cachedW != b.width() || cachedH != b.height()) {
                cachedW = b.width();
                cachedH = b.height();
                ring.setShader(new LinearGradient(
                        b.left, b.top, b.right, b.bottom,
                        new int[] { 0xFFFFFFFF, ringColor, 0xB8DCE6F5, 0xF5FFFFFF },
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
            glow.setAlpha(Math.round(alpha * 0.18f));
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
