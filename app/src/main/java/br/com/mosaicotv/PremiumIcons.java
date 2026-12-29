package br.com.mosaicotv;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.provider.Settings;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LinearInterpolator;

/**
 * 3D Sculpted Liquid Glass Icon Set (beta205):
 * multi-layer gradient glyphs with glossy top highlights, crisp geometric
 * silhouettes and real typography badges (such as "HD"), designed to look
 * razor-sharp from the sofa on 4K TVs while running smoothly on the
 * Fire TV Stick 4K Max. Supports both luminous full-color glass mode
 * (over dark smoked lenses) and crisp obsidian-ink / vibrant-accent mode
 * (over illuminated Pearl-White focused crystal lenses).
 */
final class PremiumIcons {
    private PremiumIcons() {}

    enum Kind {
        CHANNELS, FAVORITES, MOSAIC, YOUTUBE, GLOBE, LISTS, SETTINGS,
        RECENT, EDIT_ORDER, PLAY, PAUSE, SEARCH, CLEAR, COLLAPSE,
        CHEVRON, CHECK, EXPAND, FORMAT, EDIT, PREVIOUS, NEXT, GRID,
        HOME, QUALITY, CODECS, REMOVE, RECONNECT, AUDIO, MUTE, STAR,
        HEART, ADD, ADDRESS, QR, UPDATE, VERIFIED, TESTING, NO_SIGNAL,
        COUNTRY, ORGANIZE, ERROR, OFFLINE, RADAR, ABOUT, SWITCH,
        L_DIAGRAM, KEY_LEFT, KEY_RIGHT
    }

    static final int IVORY = 0xFFF7F0E1;
    static final int GOLD = 0xFFF4CD8B;
    static final int GOLD_DEEP = 0xFFC4A16A;
    static final long GESTURE_MS = 340;
    static final long LOOP_MS = 3600;

    /** Ease-out cubic; progress is clamped so tests can pin the curve. */
    static float ease(float value) {
        float p = Math.max(0f, Math.min(1f, value));
        float inverse = 1f - p;
        return 1f - inverse * inverse * inverse;
    }

    /** Gesture ping-pong for the loop: 0 -> 1 -> 0 -> 1 -> 0 over one LOOP_MS. */
    static float loopPulse(float phase) {
        float p = phase - (float) Math.floor(phase);
        return 0.5f - 0.5f * (float) Math.cos(p * 4f * Math.PI);
    }

    /** Breathing wave for the loop scale/halo: -1..1, two breaths per LOOP_MS. */
    static float loopBreath(float phase) {
        float p = phase - (float) Math.floor(phase);
        return (float) Math.sin(p * 4f * Math.PI);
    }

    /** Directional turn for reconnect/update/radar: 0..1 twice per LOOP_MS. */
    static float loopTurn(float phase) {
        float p = phase - (float) Math.floor(phase);
        float turn = p * 2f;
        return turn - (float) Math.floor(turn);
    }

    /** Orbital arc angle: one full turn per LOOP_MS. */
    static float loopAngle(float phase) {
        float p = phase - (float) Math.floor(phase);
        return p * 360f;
    }

    /** Kinds whose gesture is a rotation/sweep. */
    static boolean loopsDirectionally(Kind kind) {
        return kind == Kind.RECONNECT || kind == Kind.UPDATE
                || kind == Kind.RADAR;
    }

    /** Kinds that carry state in their final drawing. */
    static boolean loopsSteady(Kind kind) {
        return kind == Kind.FAVORITES || kind == Kind.HEART
                || kind == Kind.CHECK || kind == Kind.VERIFIED
                || kind == Kind.SWITCH || kind == Kind.STAR
                || kind == Kind.PLAY || kind == Kind.PAUSE;
    }

    /** Gesture progress of a kind at a loop phase, always in 0..1. */
    static float loopGesture(Kind kind, float phase) {
        if (loopsDirectionally(kind)) return loopTurn(phase);
        if (loopsSteady(kind)) return 1f;
        return loopPulse(phase);
    }

    static final class Animated extends View {
        private Kind kind;
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint glass = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint shine = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint accent = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint textPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Path path = new Path();
        private final RectF rect = new RectF();
        private ValueAnimator animator;
        private ValueAnimator loopAnimator;
        private float progress = 1f;
        private float phase;
        private boolean active;
        private boolean highlighted;
        private boolean inverted;
        private boolean looping;

        // Cached 24x24 unit-space gradients (zero allocations in onDraw)
        private final LinearGradient silverGrad = new LinearGradient(
                4, 3, 20, 21, 0xFFFFFFFF, 0xFFB8C6DE, Shader.TileMode.CLAMP);
        private final LinearGradient darkInkGrad = new LinearGradient(
                4, 3, 20, 21, 0xFF1F2738, 0xFF090C14, Shader.TileMode.CLAMP);
        private final LinearGradient sapphireGrad = new LinearGradient(
                3, 4, 21, 20, 0xFF7DD3FC, 0xFF2563EB, Shader.TileMode.CLAMP);
        private final LinearGradient violetGrad = new LinearGradient(
                3, 4, 21, 20, 0xFFC4B5FD, 0xFF7C3AED, Shader.TileMode.CLAMP);
        private final LinearGradient goldGrad = new LinearGradient(
                4, 3, 20, 21, 0xFFFFF3B0, 0xFFF59E0B, Shader.TileMode.CLAMP);
        private final LinearGradient coralGrad = new LinearGradient(
                4, 3, 20, 21, 0xFFFF758F, 0xFFE11D48, Shader.TileMode.CLAMP);
        private final LinearGradient emeraldGrad = new LinearGradient(
                3, 4, 21, 20, 0xFF6EE7B7, 0xFF059669, Shader.TileMode.CLAMP);
        private final LinearGradient iceGrad = new LinearGradient(
                3, 4, 21, 20, 0xFFBAE6FD, 0xFF38BDF8, Shader.TileMode.CLAMP);

        Animated(Context context, Kind kind) {
            super(context);
            this.kind = kind;
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            fill.setStyle(Paint.Style.FILL);
            glass.setStyle(Paint.Style.FILL);
            shine.setStyle(Paint.Style.FILL);
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeWidth(1.85f);
            stroke.setStrokeCap(Paint.Cap.ROUND);
            stroke.setStrokeJoin(Paint.Join.ROUND);
            accent.setStyle(Paint.Style.FILL);
            textPaint.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
            textPaint.setTextAlign(Paint.Align.CENTER);
        }

        void setActive(boolean value) {
            if (active != value) {
                active = value;
                invalidate();
            }
        }

        void setHighlighted(boolean value) {
            if (highlighted != value) {
                highlighted = value;
                invalidate();
            }
        }

        void setInverted(boolean value) {
            if (inverted != value) {
                inverted = value;
                invalidate();
            }
        }

        void setKind(Kind value) {
            if (kind != value) {
                kind = value;
                invalidate();
            }
        }

        boolean isLooping() {
            return looping;
        }

        void setLooping(boolean value) {
            if (looping == value) {
                if (value) startLoop();
                return;
            }
            looping = value;
            if (value) {
                startLoop();
            } else {
                stopLoop();
                phase = 0f;
                progress = 1f;
                invalidate();
            }
        }

        private boolean reducedMotion() {
            return Settings.Global.getFloat(getContext().getContentResolver(),
                    Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f;
        }

        private void startLoop() {
            if (!looping || loopAnimator != null) return;
            if (!isAttachedToWindow() || !isShown() || reducedMotion()) {
                phase = 0f;
                invalidate();
                return;
            }
            if (animator != null) animator.cancel();
            loopAnimator = ValueAnimator.ofFloat(0f, 1f);
            loopAnimator.setDuration(LOOP_MS);
            loopAnimator.setRepeatCount(ValueAnimator.INFINITE);
            loopAnimator.setInterpolator(new LinearInterpolator());
            loopAnimator.addUpdateListener(animation -> {
                if (!looping || !isShown()) {
                    stopLoop();
                    return;
                }
                phase = (float) animation.getAnimatedValue();
                invalidate();
            });
            loopAnimator.start();
        }

        private void stopLoop() {
            if (loopAnimator != null) {
                loopAnimator.cancel();
                loopAnimator = null;
            }
        }

        void trigger() {
            if (!isAttachedToWindow() || getVisibility() != VISIBLE) {
                progress = 1f;
                invalidate();
                return;
            }
            if (looping) return;
            if (reducedMotion()) {
                progress = 1f;
                invalidate();
                return;
            }
            if (animator != null) animator.cancel();
            animator = ValueAnimator.ofFloat(0f, 1f);
            animator.setDuration(GESTURE_MS);
            animator.setInterpolator(new DecelerateInterpolator());
            animator.addUpdateListener(animation -> {
                progress = (float) animation.getAnimatedValue();
                invalidate();
            });
            animator.start();
        }

        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            if (looping) startLoop();
        }

        @Override protected void onDetachedFromWindow() {
            if (animator != null) animator.cancel();
            stopLoop();
            looping = false;
            phase = 0f;
            progress = 1f;
            super.onDetachedFromWindow();
        }

        @Override protected void onVisibilityChanged(View changedView, int visibility) {
            super.onVisibilityChanged(changedView, visibility);
            if (visibility != VISIBLE) stopLoop();
            else if (looping) startLoop();
        }

        @Override protected void onWindowVisibilityChanged(int visibility) {
            super.onWindowVisibilityChanged(visibility);
            if (visibility != VISIBLE) stopLoop();
            else if (looping) startLoop();
        }

        @Override protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            boolean live = looping && loopAnimator != null;
            float p = live ? loopGesture(kind, phase) : ease(progress);
            float pulse = live ? loopPulse(phase) : 0f;
            float breath = live ? loopBreath(phase) : 0f;
            int save = canvas.save();
            canvas.scale(getWidth() / 24f, getHeight() / 24f);

            float settle = 0.95f + 0.05f * p;
            float scale = settle * (1f + 0.045f * breath);
            if (live && (kind == Kind.HEART || kind == Kind.FAVORITES || kind == Kind.STAR)) {
                scale *= 1f + 0.055f * pulse;
            }
            canvas.translate(12, 12);
            canvas.scale(scale, scale);
            canvas.translate(-12, -12);

            fill.setShader(inverted ? darkInkGrad : silverGrad);
            fill.setAlpha(255);
            glass.setShader(null);
            glass.setColor(inverted ? 0x260A0D14 : 0x38FFFFFF);
            shine.setShader(null);
            shine.setColor(inverted ? 0x55FFFFFF : 0x80FFFFFF);
            stroke.setShader(null);
            stroke.setColor(inverted ? DesignSystem.ON_PEARL : 0xFFEAF0FA);
            stroke.setStrokeWidth(1.85f);
            accent.setStyle(Paint.Style.FILL);
            accent.setShader(accentGradientFor(kind));
            accent.setAlpha(255);

            draw(canvas, p, live ? phase : -1f);

            fill.setShader(null);
            accent.setShader(null);
            canvas.restoreToCount(save);
        }

        private LinearGradient accentGradientFor(Kind k) {
            switch (k) {
                case CHANNELS:
                case GLOBE:
                case COUNTRY:
                    return sapphireGrad;
                case MOSAIC:
                case GRID:
                case EXPAND:
                    return violetGrad;
                case STAR:
                    return goldGrad;
                case HEART:
                case FAVORITES:
                case YOUTUBE:
                case REMOVE:
                    return coralGrad;
                case AUDIO:
                case QUALITY:
                case FORMAT:
                    return emeraldGrad;
                case RECONNECT:
                case UPDATE:
                case CODECS:
                    return iceGrad;
                default:
                    return inverted ? darkInkGrad : silverGrad;
            }
        }

        private void rr(Canvas c, float l, float t, float r, float b, float rad, Paint paint) {
            rect.set(l, t, r, b);
            c.drawRoundRect(rect, rad, rad, paint);
        }

        private void line(Canvas c, float x1, float y1, float x2, float y2, Paint paint) {
            c.drawLine(x1, y1, x2, y2, paint);
        }

        private void heartPath() {
            path.reset();
            path.moveTo(12f, 20.6f);
            path.cubicTo(8.5f, 17.6f, 2.8f, 13.5f, 2.8f, 8.4f);
            path.cubicTo(2.8f, 4.4f, 6.2f, 2.8f, 9.2f, 4.0f);
            path.cubicTo(10.7f, 4.6f, 11.6f, 5.7f, 12f, 6.8f);
            path.cubicTo(12.4f, 5.7f, 13.3f, 4.6f, 14.8f, 4.0f);
            path.cubicTo(17.8f, 2.8f, 21.2f, 4.4f, 21.2f, 8.4f);
            path.cubicTo(21.2f, 13.5f, 15.5f, 17.6f, 12f, 20.6f);
            path.close();
        }

        private void starPath(float cx, float cy, float outer) {
            path.reset();
            for (int i = 0; i < 10; i++) {
                double angle = -Math.PI / 2 + i * Math.PI / 5;
                float radius = i % 2 == 0 ? outer : outer * 0.45f;
                float x = cx + radius * (float) Math.cos(angle);
                float y = cy + radius * (float) Math.sin(angle);
                if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
            }
            path.close();
        }

        private void draw(Canvas c, float p, float loopPhase) {
            switch (kind) {
                case CHANNELS: {
                    // Sleek cinema widescreen monitor with luminous sapphire screen & glass sheen
                    rr(c, 2.2f, 3.6f, 21.8f, 16.8f, 3.6f, fill);
                    rr(c, 3.8f, 5.2f, 20.2f, 15.2f, 2.2f, accent);
                    // Diagonal glossy screen reflection
                    path.reset();
                    path.moveTo(4.6f, 5.6f);
                    path.lineTo(13.5f, 5.6f);
                    path.lineTo(7.5f, 14.8f);
                    path.lineTo(4.6f, 14.8f);
                    path.close();
                    c.drawPath(path, shine);
                    if (loopPhase >= 0f) {
                        float scanX = 5.5f + 12f * loopTurn(loopPhase);
                        stroke.setColor(0xBBFFFFFF);
                        stroke.setStrokeWidth(1.1f);
                        line(c, scanX, 6.2f, scanX - 2.2f, 14.2f, stroke);
                    }
                    // Floating stand pill
                    rr(c, 8.2f, 18.6f, 15.8f, 20.6f, 1.0f, fill);
                    break;
                }
                case FAVORITES:
                case HEART: {
                    heartPath();
                    if (active || kind == Kind.FAVORITES) {
                        c.drawPath(path, coralGradPaint());
                        // Plump glossy specular drop on upper-left lobe
                        rect.set(5.4f, 5.8f, 9.2f, 8.2f);
                        c.save();
                        c.rotate(-28f, 7.3f, 7.0f);
                        c.drawOval(rect, shine);
                        c.restore();
                    } else {
                        c.drawPath(path, glass);
                        stroke.setStrokeWidth(2.0f);
                        c.drawPath(path, stroke);
                    }
                    break;
                }
                case STAR: {
                    starPath(12f, 12.2f, 9.4f);
                    c.drawPath(path, goldGradPaint());
                    // Top crystal gleam
                    c.drawCircle(10.2f, 8.8f, 1.4f, shine);
                    break;
                }
                case MOSAIC:
                case GRID: {
                    // 4 jewel glass tiles in a 2x2 mosaic, lighting up in sequence
                    float gap = 0.65f + 0.35f * (1f - p);
                    int lit = loopPhase >= 0f ? ((int) Math.floor(loopTurn(loopPhase) * 4f)) % 4 : -1;
                    drawMosaicJewel(c, 2.6f, 2.6f, 11.4f - gap, 11.4f - gap, sapphireGrad, lit == 0);
                    drawMosaicJewel(c, 12.6f + gap, 2.6f, 21.4f, 11.4f - gap, violetGrad, lit == 1);
                    drawMosaicJewel(c, 2.6f, 12.6f + gap, 11.4f - gap, 21.4f, emeraldGrad, lit == 3);
                    drawMosaicJewel(c, 12.6f + gap, 12.6f + gap, 21.4f, 21.4f, coralGrad, lit == 2);
                    break;
                }
                case YOUTUBE: {
                    rr(c, 2.0f, 4.8f, 22.0f, 19.2f, 5.2f, coralGradPaint());
                    // Top curved glass highlight
                    rect.set(4.5f, 5.6f, 19.5f, 9.6f);
                    c.drawOval(rect, shine);
                    float nudge = loopPhase >= 0f ? 0.7f * loopBreath(loopPhase) : 0f;
                    path.reset();
                    path.moveTo(9.8f + nudge, 8.6f);
                    path.lineTo(16.4f + nudge, 12.0f);
                    path.lineTo(9.8f + nudge, 15.4f);
                    path.close();
                    Paint whitePlay = textPaint;
                    whitePlay.setShader(null);
                    whitePlay.setStyle(Paint.Style.FILL);
                    whitePlay.setColor(0xFFFFFFFF);
                    c.drawPath(path, whitePlay);
                    break;
                }
                case PLAY: {
                    path.reset();
                    path.moveTo(6.8f, 4.5f);
                    path.lineTo(19.6f, 12f);
                    path.lineTo(6.8f, 19.5f);
                    path.close();
                    c.drawPath(path, fill);
                    break;
                }
                case PAUSE: {
                    rr(c, 5.8f, 4.5f, 10.4f, 19.5f, 2.0f, fill);
                    rr(c, 13.6f, 4.5f, 18.2f, 19.5f, 2.0f, fill);
                    break;
                }
                case GLOBE:
                case COUNTRY: {
                    c.drawCircle(12f, 12f, 9.2f, accent);
                    // Specular orb highlight
                    rect.set(5.4f, 4.2f, 13.4f, 9.4f);
                    c.drawOval(rect, shine);
                    stroke.setColor(0xCCFFFFFF);
                    stroke.setStrokeWidth(1.35f);
                    float sweep = -5.2f + 10.4f * p;
                    rect.set(12f + sweep - 4.2f, 3.0f, 12f + sweep + 4.2f, 21.0f);
                    c.drawOval(rect, stroke);
                    line(c, 3.0f, 12f, 21.0f, 12f, stroke);
                    break;
                }
                case LISTS: {
                    for (int i = 0; i < 3; i++) {
                        float y = 6.2f + 5.8f * i;
                        float slide = (1f - p) * (i + 1) * 1.4f;
                        c.drawCircle(4.4f, y, 1.85f, i == 0 ? sapphireGradPaint()
                                : i == 1 ? violetGradPaint() : emeraldGradPaint());
                        rr(c, 8.5f + slide, y - 1.35f, 20.8f, y + 1.35f, 1.35f, fill);
                    }
                    break;
                }
                case SETTINGS: {
                    int save = c.save();
                    c.rotate(-36f * (1f - p), 12f, 12f);
                    for (int i = 0; i < 8; i++) {
                        double a = i * Math.PI / 4;
                        float x = 12f + 7.6f * (float) Math.cos(a);
                        float y = 12f + 7.6f * (float) Math.sin(a);
                        c.drawCircle(x, y, 2.25f, fill);
                    }
                    c.drawCircle(12f, 12f, 6.2f, fill);
                    c.drawCircle(12f, 12f, 3.3f, sapphireGradPaint());
                    c.drawCircle(11.1f, 11.1f, 1.1f, shine);
                    c.restoreToCount(save);
                    break;
                }
                case RECENT: {
                    c.drawCircle(12f, 12f, 9.0f, glass);
                    stroke.setStrokeWidth(2.0f);
                    c.drawCircle(12f, 12f, 9.0f, stroke);
                    line(c, 12f, 12f, 12f, 6.5f, stroke);
                    stroke.setColor(0xFF38BDF8);
                    line(c, 12f, 12f, 16.2f, 14.2f, stroke);
                    c.drawCircle(12f, 12f, 1.6f, fill);
                    break;
                }
                case EDIT_ORDER:
                case ORGANIZE: {
                    for (int i = 0; i < 3; i++) {
                        float y = 6.5f + 5.5f * i;
                        rr(c, 3.5f, y - 1.2f, 14.2f, y + 1.2f, 1.2f, fill);
                        float lift = i == 1 ? (1f - p) * -2f : 0f;
                        stroke.setColor(0xFF38BDF8);
                        line(c, 17.2f, y - 1.8f + lift, 20.5f, y + lift, stroke);
                        line(c, 17.2f, y + 1.8f + lift, 20.5f, y + lift, stroke);
                    }
                    break;
                }
                case SEARCH: {
                    float orbit = loopPhase >= 0f ? 0.7f * loopBreath(loopPhase) : 0f;
                    c.drawCircle(10.4f + orbit, 10.4f - orbit * 0.5f, 6.4f, glass);
                    stroke.setStrokeWidth(2.1f);
                    c.drawCircle(10.4f + orbit, 10.4f - orbit * 0.5f, 6.4f, stroke);
                    stroke.setColor(0xFF7DD3FC);
                    line(c, 15.2f + orbit, 15.2f - orbit * 0.5f, 20.4f, 20.4f, stroke);
                    break;
                }
                case CLEAR:
                case REMOVE:
                case ERROR: {
                    c.drawCircle(12f, 12f, 9.2f, coralGradPaint());
                    stroke.setColor(0xFFFFFFFF);
                    stroke.setStrokeWidth(2.2f);
                    line(c, 8.2f, 8.2f, 15.8f, 15.8f, stroke);
                    line(c, 15.8f, 8.2f, 8.2f, 15.8f, stroke);
                    break;
                }
                case COLLAPSE: {
                    rr(c, 4.2f, 5.0f, 19.8f, 7.2f, 1.1f, fill);
                    rr(c, 4.2f, 10.9f, 14.5f, 13.1f, 1.1f, fill);
                    rr(c, 4.2f, 16.8f, 19.8f, 19.0f, 1.1f, fill);
                    path.reset();
                    path.moveTo(16.5f, 9.2f);
                    path.lineTo(20.6f, 12.0f);
                    path.lineTo(16.5f, 14.8f);
                    path.close();
                    c.drawPath(path, sapphireGradPaint());
                    break;
                }
                case CHEVRON:
                case KEY_RIGHT: {
                    stroke.setStrokeWidth(2.4f);
                    path.reset();
                    path.moveTo(9f, 5.2f);
                    path.lineTo(16.4f, 12f);
                    path.lineTo(9f, 18.8f);
                    c.drawPath(path, stroke);
                    break;
                }
                case KEY_LEFT: {
                    stroke.setStrokeWidth(2.4f);
                    path.reset();
                    path.moveTo(15f, 5.2f);
                    path.lineTo(7.6f, 12f);
                    path.lineTo(15f, 18.8f);
                    c.drawPath(path, stroke);
                    break;
                }
                case CHECK:
                case VERIFIED: {
                    if (kind == Kind.VERIFIED) c.drawCircle(12f, 12f, 9.2f, emeraldGradPaint());
                    stroke.setColor(kind == Kind.VERIFIED ? 0xFFFFFFFF : 0xFF34D399);
                    stroke.setStrokeWidth(2.4f);
                    float x1 = 7f, y1 = 12.4f, x2 = 10.5f, y2 = 16f, x3 = 17.2f, y3 = 8.4f;
                    if (p < 0.45f) {
                        float t = p / 0.45f;
                        line(c, x1, y1, x1 + (x2 - x1) * t, y1 + (y2 - y1) * t, stroke);
                    } else {
                        line(c, x1, y1, x2, y2, stroke);
                        float t = (p - 0.45f) / 0.55f;
                        line(c, x2, y2, x2 + (x3 - x2) * t, y2 + (y3 - y2) * t, stroke);
                    }
                    break;
                }
                case EXPAND: {
                    rr(c, 3.0f, 4.8f, 21.0f, 19.2f, 3.2f, glass);
                    stroke.setStrokeWidth(1.9f);
                    rr(c, 3.0f, 4.8f, 21.0f, 19.2f, 3.2f, stroke);
                    float e = 1.6f * p;
                    stroke.setColor(inverted ? 0xFF7C3AED : 0xFFC4B5FD);
                    stroke.setStrokeWidth(2.0f);
                    // Top-right outward arrow
                    line(c, 13.5f, 10.5f, 17.8f + e * 0.4f, 7.6f - e * 0.3f, stroke);
                    line(c, 15.0f, 7.4f, 18.0f, 7.4f, stroke);
                    line(c, 18.0f, 7.4f, 18.0f, 10.4f, stroke);
                    // Bottom-left outward arrow
                    line(c, 10.5f, 13.5f, 6.2f - e * 0.4f, 16.4f + e * 0.3f, stroke);
                    line(c, 9.0f, 16.6f, 6.0f, 16.6f, stroke);
                    line(c, 6.0f, 16.6f, 6.0f, 13.6f, stroke);
                    break;
                }
                case FORMAT: {
                    // Widescreen cinema aspect-ratio lens with luminous corner brackets
                    rr(c, 4.2f, 6.4f, 19.8f, 17.6f, 2.4f, emeraldGradPaint());
                    rr(c, 5.4f, 7.4f, 15.0f, 10.4f, 1.4f, shine);
                    stroke.setStrokeWidth(2.0f);
                    // Top-left bracket
                    line(c, 2.4f, 7.2f, 2.4f, 4.4f, stroke);
                    line(c, 2.4f, 4.4f, 5.8f, 4.4f, stroke);
                    // Top-right bracket
                    line(c, 18.2f, 4.4f, 21.6f, 4.4f, stroke);
                    line(c, 21.6f, 4.4f, 21.6f, 7.2f, stroke);
                    // Bottom-left bracket
                    line(c, 2.4f, 16.8f, 2.4f, 19.6f, stroke);
                    line(c, 2.4f, 19.6f, 5.8f, 19.6f, stroke);
                    // Bottom-right bracket
                    line(c, 18.2f, 19.6f, 21.6f, 19.6f, stroke);
                    line(c, 21.6f, 19.6f, 21.6f, 16.8f, stroke);
                    break;
                }
                case EDIT: {
                    path.reset();
                    path.moveTo(4.6f, 19.4f);
                    path.lineTo(6.0f, 14.6f);
                    path.lineTo(16.6f, 4.0f);
                    path.lineTo(20.0f, 7.4f);
                    path.lineTo(9.4f, 18.0f);
                    path.close();
                    c.drawPath(path, fill);
                    stroke.setColor(0xFF38BDF8);
                    line(c, 14.6f, 6.0f, 18.0f, 9.4f, stroke);
                    break;
                }
                case PREVIOUS:
                case NEXT: {
                    // Flagship Apple/Cinema sculpted filled media skip chevrons + bar
                    boolean next = kind == Kind.NEXT;
                    float slide = (1f - p) * (next ? -2.2f : 2.2f);
                    int save = c.save();
                    c.translate(slide, 0f);
                    if (next) {
                        path.reset();
                        path.moveTo(4.0f, 6.0f);
                        path.lineTo(12.2f, 12.0f);
                        path.lineTo(4.0f, 18.0f);
                        path.close();
                        c.drawPath(path, fill);
                        path.reset();
                        path.moveTo(11.6f, 6.0f);
                        path.lineTo(19.6f, 12.0f);
                        path.lineTo(11.6f, 18.0f);
                        path.close();
                        c.drawPath(path, fill);
                        rr(c, 19.2f, 6.2f, 21.4f, 17.8f, 1.1f, fill);
                    } else {
                        rr(c, 2.6f, 6.2f, 4.8f, 17.8f, 1.1f, fill);
                        path.reset();
                        path.moveTo(12.4f, 6.0f);
                        path.lineTo(4.4f, 12.0f);
                        path.lineTo(12.4f, 18.0f);
                        path.close();
                        c.drawPath(path, fill);
                        path.reset();
                        path.moveTo(20.0f, 6.0f);
                        path.lineTo(11.8f, 12.0f);
                        path.lineTo(20.0f, 18.0f);
                        path.close();
                        c.drawPath(path, fill);
                    }
                    c.restoreToCount(save);
                    break;
                }
                case HOME: {
                    // Modern sculpted architectural home silhouette with warm glowing door pill
                    path.reset();
                    path.moveTo(12.0f, 3.2f);
                    path.lineTo(21.0f, 10.6f);
                    path.lineTo(19.4f, 12.0f);
                    path.lineTo(19.4f, 19.4f);
                    path.cubicTo(19.4f, 20.4f, 18.6f, 21.0f, 17.6f, 21.0f);
                    path.lineTo(6.4f, 21.0f);
                    path.cubicTo(5.4f, 21.0f, 4.6f, 20.4f, 4.6f, 19.4f);
                    path.lineTo(4.6f, 12.0f);
                    path.lineTo(3.0f, 10.6f);
                    path.close();
                    c.drawPath(path, fill);
                    // Glowing doorway capsule
                    rr(c, 9.8f, 13.6f, 14.2f, 21.0f, 2.0f,
                            inverted ? sapphireGradPaint() : darkDoorPaint());
                    break;
                }
                case QUALITY: {
                    // Crisp cinema "HD" glass plaque with real bold typography
                    rr(c, 2.0f, 5.0f, 22.0f, 19.0f, 4.2f, emeraldGradPaint());
                    rect.set(4.2f, 5.8f, 19.8f, 9.4f);
                    c.drawOval(rect, shine);
                    textPaint.setShader(null);
                    textPaint.setStyle(Paint.Style.FILL);
                    textPaint.setColor(0xFFFFFFFF);
                    textPaint.setTextSize(9.2f);
                    c.drawText("HD", 12.0f, 15.4f, textPaint);
                    break;
                }
                case CODECS: {
                    // Precision cinema chip with crisp </> glyph
                    rr(c, 2.2f, 4.8f, 21.8f, 19.2f, 4.2f, glass);
                    stroke.setColor(inverted ? 0xFF2563EB : 0xFF7DD3FC);
                    stroke.setStrokeWidth(2.1f);
                    path.reset();
                    path.moveTo(8.4f, 8.0f);
                    path.lineTo(4.2f, 12.0f);
                    path.lineTo(8.4f, 16.0f);
                    path.moveTo(15.6f, 8.0f);
                    path.lineTo(19.8f, 12.0f);
                    path.lineTo(15.6f, 16.0f);
                    c.drawPath(path, stroke);
                    stroke.setColor(inverted ? DesignSystem.ON_PEARL : 0xFFFFFFFF);
                    line(c, 13.5f, 7.2f, 10.5f, 16.8f, stroke);
                    break;
                }
                case RECONNECT:
                case UPDATE: {
                    int save = c.save();
                    c.rotate(360f * p, 12f, 12f);
                    stroke.setColor(inverted ? 0xFF2563EB : 0xFF7DD3FC);
                    stroke.setStrokeWidth(2.3f);
                    rect.set(4.4f, 4.4f, 19.6f, 19.6f);
                    c.drawArc(rect, -50f, 285f, false, stroke);
                    path.reset();
                    path.moveTo(20.6f, 3.8f);
                    path.lineTo(20.2f, 10.2f);
                    path.lineTo(13.8f, 9.6f);
                    path.close();
                    c.drawPath(path, iceGradPaint());
                    c.restoreToCount(save);
                    break;
                }
                case AUDIO:
                case MUTE: {
                    // Sculpted speaker cone + glowing emerald sound waves
                    path.reset();
                    path.moveTo(3.4f, 9.2f);
                    path.lineTo(7.6f, 9.2f);
                    path.lineTo(13.6f, 4.4f);
                    path.lineTo(13.6f, 19.6f);
                    path.lineTo(7.6f, 14.8f);
                    path.lineTo(3.4f, 14.8f);
                    path.close();
                    c.drawPath(path, fill);
                    if (kind == Kind.MUTE) {
                        stroke.setColor(0xFFFF4D6D);
                        stroke.setStrokeWidth(2.2f);
                        line(c, 16.4f, 9.2f, 20.6f, 14.8f, stroke);
                        line(c, 20.6f, 9.2f, 16.4f, 14.8f, stroke);
                    } else {
                        stroke.setColor(inverted ? 0xFF059669 : 0xFF34D399);
                        stroke.setStrokeWidth(2.0f);
                        if (p > 0.2f) {
                            rect.set(13.4f, 8.2f, 19.2f, 15.8f);
                            c.drawArc(rect, -52f, 104f, false, stroke);
                        }
                        if (p > 0.55f) {
                            rect.set(15.6f, 5.4f, 22.4f, 18.6f);
                            c.drawArc(rect, -52f, 104f, false, stroke);
                        }
                    }
                    break;
                }
                case ADD: {
                    c.drawCircle(12f, 12f, 9.2f, sapphireGradPaint());
                    stroke.setColor(0xFFFFFFFF);
                    stroke.setStrokeWidth(2.3f);
                    line(c, 12f, 7.2f, 12f, 16.8f, stroke);
                    line(c, 7.2f, 12f, 16.8f, 12f, stroke);
                    break;
                }
                case ADDRESS: {
                    rr(c, 4.2f, 6.8f, 19.8f, 9.0f, 1.1f, fill);
                    rr(c, 4.2f, 11.0f, 15.8f, 13.2f, 1.1f, fill);
                    rr(c, 4.2f, 15.2f, 17.8f, 17.4f, 1.1f, sapphireGradPaint());
                    break;
                }
                case QR: {
                    rr(c, 3.6f, 3.6f, 10.2f, 10.2f, 1.8f, stroke);
                    rr(c, 13.8f, 3.6f, 20.4f, 10.2f, 1.8f, stroke);
                    rr(c, 3.6f, 13.8f, 10.2f, 20.4f, 1.8f, stroke);
                    c.drawCircle(6.9f, 6.9f, 1.6f, sapphireGradPaint());
                    c.drawCircle(17.1f, 6.9f, 1.6f, sapphireGradPaint());
                    c.drawCircle(6.9f, 17.1f, 1.6f, sapphireGradPaint());
                    rr(c, 14f, 14f, 16.8f, 16.8f, 0.9f, fill);
                    rr(c, 17.4f, 17.4f, 20.2f, 20.2f, 0.9f, sapphireGradPaint());
                    break;
                }
                case TESTING: {
                    c.drawCircle(12f, 12f, 9.2f, goldGradPaint());
                    stroke.setColor(0xFF0A0D14);
                    stroke.setStrokeWidth(2.2f);
                    line(c, 12f, 6.8f, 12f, 12.6f, stroke);
                    c.drawCircle(12f, 16.4f, 1.4f, darkDoorPaint());
                    break;
                }
                case NO_SIGNAL:
                case OFFLINE: {
                    c.drawCircle(12f, 12f, 9.0f, glass);
                    stroke.setColor(0xFFFF4D6D);
                    stroke.setStrokeWidth(2.1f);
                    c.drawCircle(12f, 12f, 9.0f, stroke);
                    line(c, 5.8f, 18.2f, 18.2f, 5.8f, stroke);
                    break;
                }
                case RADAR: {
                    c.drawCircle(12f, 12f, 9.0f, glass);
                    stroke.setStrokeWidth(1.6f);
                    c.drawCircle(12f, 12f, 9.0f, stroke);
                    c.drawCircle(12f, 12f, 5.2f, stroke);
                    c.drawCircle(12f, 12f, 1.7f, emeraldGradPaint());
                    double a = -Math.PI / 2 + p * Math.PI * 1.5;
                    stroke.setColor(0xFF34D399);
                    stroke.setStrokeWidth(2.0f);
                    line(c, 12f, 12f, 12f + 8.4f * (float) Math.cos(a),
                            12f + 8.4f * (float) Math.sin(a), stroke);
                    break;
                }
                case ABOUT: {
                    c.drawCircle(12f, 12f, 9.2f, sapphireGradPaint());
                    c.drawCircle(12f, 7.8f, 1.45f, shine);
                    stroke.setColor(0xFFFFFFFF);
                    stroke.setStrokeWidth(2.1f);
                    line(c, 12f, 11.0f, 12f, 16.6f, stroke);
                    break;
                }
                case SWITCH: {
                    rr(c, 2.8f, 7.2f, 21.2f, 16.8f, 4.8f, active ? emeraldGradPaint() : glass);
                    if (!active) rr(c, 2.8f, 7.2f, 21.2f, 16.8f, 4.8f, stroke);
                    float x = active ? 7.6f + 8.8f * p : 16.4f - 8.8f * p;
                    c.drawCircle(x, 12f, 3.4f, fill);
                    break;
                }
                case L_DIAGRAM: {
                    float shrink = p;
                    rr(c, 2.8f, 2.8f, 21.2f - 7f * shrink, 21.2f - 6f * shrink, 2.4f, glass);
                    rr(c, 2.8f, 2.8f, 21.2f - 7f * shrink, 21.2f - 6f * shrink, 2.4f, stroke);
                    rr(c, 2.8f, 15.2f, 21.2f, 21.2f, 2.2f, coralGradPaint());
                    rr(c, 14.2f, 2.8f, 21.2f, 15.0f, 2.2f, sapphireGradPaint());
                    break;
                }
                default:
                    c.drawCircle(12f, 12f, 8.2f, stroke);
                    break;
            }
        }

        private void drawMosaicJewel(Canvas c, float l, float t, float r, float b,
                                     LinearGradient grad, boolean lit) {
            accent.setStyle(Paint.Style.FILL);
            accent.setShader(grad);
            accent.setAlpha(lit ? 255 : 225);
            rr(c, l, t, r, b, 2.3f, accent);
            // Tiny glossy glass reflection on upper half of each jewel tile
            rect.set(l + 1.0f, t + 0.8f, r - 1.0f, t + (b - t) * 0.45f);
            c.drawRoundRect(rect, 1.2f, 1.2f, shine);
            accent.setAlpha(255);
        }

        private Paint sapphireGradPaint() { accent.setShader(sapphireGrad); return accent; }
        private Paint violetGradPaint() { accent.setShader(violetGrad); return accent; }
        private Paint goldGradPaint() { accent.setShader(goldGrad); return accent; }
        private Paint coralGradPaint() { accent.setShader(coralGrad); return accent; }
        private Paint emeraldGradPaint() { accent.setShader(emeraldGrad); return accent; }
        private Paint iceGradPaint() { accent.setShader(iceGrad); return accent; }
        private Paint darkDoorPaint() {
            accent.setShader(null);
            accent.setColor(0xFF0E1320);
            return accent;
        }
    }
}
