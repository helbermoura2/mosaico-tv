package br.com.mosaicotv;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.provider.Settings;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LinearInterpolator;

/**
 * Premium animated icon set approved 2026-12-17 (demo v2): warm ivory
 * duotone fill with an official-gold detail. Owner's rule after the
 * beta101 TV test ("os icones ficaram sem movimentos. Quero uma coisa
 * PREMIUM, em loop quando selecionado, algo bonito"): the focused /
 * selected icon animates in a continuous, seamless premium loop for
 * as long as it stays selected, and stops the moment focus leaves.
 * The loop is a breathing scale, a soft official-gold halo, a thin
 * gold arc travelling around the glyph with a spark, and the icon's
 * own gesture replayed as a smooth ping-pong (directional kinds --
 * reconnect, update, radar -- keep turning the same way; state kinds
 * -- heart, check, switch -- never un-fill or un-draw, they beat /
 * glow instead). The loop only ever runs in selection UI (home
 * destinations, OK menu, display-mode diagrams, channel lists and
 * menus), never over playing video, and only while the view is
 * attached and shown. Reduced motion (animator duration scale 0)
 * keeps the selected icon perfectly still in its final state.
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
    /** One full loop: two breaths / gesture ping-pongs and one full
     *  turn of the gold arc. Slow enough to read as premium, fast
     *  enough that the movement is unmistakable from the sofa. */
    static final long LOOP_MS = 3600;

    /** Ease-out cubic; progress is clamped so tests can pin the curve. */
    static float ease(float value) {
        float p = Math.max(0f, Math.min(1f, value));
        float inverse = 1f - p;
        return 1f - inverse * inverse * inverse;
    }

    /** Gesture ping-pong for the loop: 0 -> 1 -> 0 -> 1 -> 0 over one
     *  LOOP_MS, seamless at the wrap (value and slope match). */
    static float loopPulse(float phase) {
        float p = phase - (float) Math.floor(phase);
        return 0.5f - 0.5f * (float) Math.cos(p * 4f * Math.PI);
    }

    /** Breathing wave for the loop scale/halo: -1..1, two breaths
     *  per LOOP_MS, seamless at the wrap. */
    static float loopBreath(float phase) {
        float p = phase - (float) Math.floor(phase);
        return (float) Math.sin(p * 4f * Math.PI);
    }

    /** Directional turn for reconnect/update/radar: 0..1 twice per
     *  LOOP_MS, always the same way round. */
    static float loopTurn(float phase) {
        float p = phase - (float) Math.floor(phase);
        float turn = p * 2f;
        return turn - (float) Math.floor(turn);
    }

    /** Gold arc angle: one full turn per LOOP_MS. */
    static float loopAngle(float phase) {
        float p = phase - (float) Math.floor(phase);
        return p * 360f;
    }

    /** Kinds whose gesture is a rotation/sweep: looping them as a
     *  ping-pong would look like rewinding, so they keep turning. */
    static boolean loopsDirectionally(Kind kind) {
        return kind == Kind.RECONNECT || kind == Kind.UPDATE
                || kind == Kind.RADAR;
    }

    /** Kinds that carry state in their final drawing: the loop must
     *  never un-fill the heart, un-draw the check or slide the
     *  switch back, so their gesture stays landed and the breathing
     *  / halo / arc carry the movement. */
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
        private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint accent = new Paint(Paint.ANTI_ALIAS_FLAG);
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

        Animated(Context context, Kind kind) {
            super(context);
            this.kind = kind;
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            fill.setStyle(Paint.Style.FILL);
            glass.setStyle(Paint.Style.FILL);
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeWidth(1.9f);
            stroke.setStrokeCap(Paint.Cap.ROUND);
            stroke.setStrokeJoin(Paint.Join.ROUND);
            accent.setStyle(Paint.Style.FILL);
        }

        /** State that the gesture lands on (favorite filled, audio on). */
        void setActive(boolean value) {
            if (active != value) {
                active = value;
                invalidate();
            }
        }

        /** Focus tint: platinum-pearl brightness lift on dark glass. */
        void setHighlighted(boolean value) {
            if (highlighted != value) {
                highlighted = value;
                invalidate();
            }
        }

        /** Inverted obsidian ink for luminous Pearl-White focused squircles. */
        void setInverted(boolean value) {
            if (inverted != value) {
                inverted = value;
                invalidate();
            }
        }

        /** Recycled list rows reuse one icon view for many entries. */
        void setKind(Kind value) {
            if (kind != value) {
                kind = value;
                invalidate();
            }
        }

        boolean isLooping() {
            return looping;
        }

        /**
         * The premium selected loop: call with true when this icon's
         * item gains focus/selection and false when it loses it. The
         * loop runs continuously while selected and stops at once on
         * deselect, detach or hide; it never runs over playing video
         * because callers only select icons in selection UI.
         */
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
                // Stay in the landed state; onAttachedToWindow /
                // visibility callbacks retry when the icon can show.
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

        /** Runs the single gesture once (confirmation/state change);
         *  while the selected loop is running it already owns the
         *  motion, so a trigger then is a no-op. */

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
            // A recycled/dismissed row must never come back looping
            // for an item that is no longer selected.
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
            if (live) drawLoopAura(canvas, pulse);
            // Gentle settle shared by every gesture, plus the loop's
            // breathing scale while selected. The heart beats a
            // little stronger, like a heartbeat, never un-filling.
            float settle = 0.94f + 0.06f * p;
            float scale = settle * (1f + 0.045f * breath);
            if (live && (kind == Kind.HEART || kind == Kind.FAVORITES)) {
                scale *= 1f + 0.05f * pulse;
            }
            canvas.translate(12, 12);
            canvas.scale(scale, scale);
            canvas.translate(-12, -12);
            if (inverted) {
                fill.setColor(DesignSystem.ON_PEARL);
                fill.setAlpha(230);
                glass.setColor(DesignSystem.ON_PEARL);
                glass.setAlpha(34);
                stroke.setColor(DesignSystem.ON_PEARL);
                stroke.setAlpha(255);
                accent.setColor(kind == Kind.HEART || kind == Kind.FAVORITES
                        ? DesignSystem.LIVE : DesignSystem.ON_PEARL);
                accent.setAlpha(255);
            } else {
                fill.setColor(highlighted || live ? DesignSystem.TEXT : DesignSystem.SECONDARY);
                fill.setAlpha(highlighted || live ? 245 : 215);
                glass.setColor(DesignSystem.TEXT);
                glass.setAlpha(highlighted || live ? 52 : 28);
                stroke.setColor(highlighted || live ? DesignSystem.TEXT : 0xFFE3E8F2);
                stroke.setAlpha(255);
                int accentColor = (kind == Kind.HEART || kind == Kind.FAVORITES
                        || (kind == Kind.STAR && active))
                        ? DesignSystem.FAVORITE
                        : (kind == Kind.YOUTUBE ? DesignSystem.LIVE
                        : (highlighted || live ? DesignSystem.FOCUS : 0xFFB8C2D4));
                accent.setColor(accentColor);
                accent.setAlpha(live ? 215 + Math.round(40f * pulse) : 255);
            }
            draw(canvas, p, live ? phase : -1f);
            canvas.restoreToCount(save);
        }

        /** Liquid Platinum selected aura: soft pearl spotlight breathing
         *  behind the glyph, a luminous platinum arc travelling around it
         *  with a crisp specular spark. Drawn inside the icon's own
         *  24-unit box so it never paints over neighbouring items. */
        private void drawLoopAura(Canvas c, float pulse) {
            int auraColor = inverted ? DesignSystem.ON_PEARL : DesignSystem.FOCUS;
            accent.setStyle(Paint.Style.FILL);
            accent.setColor(auraColor);
            accent.setAlpha((inverted ? 16 : 24) + Math.round((inverted ? 18f : 32f) * pulse));
            c.drawCircle(12, 12, 9.4f + 1.0f * pulse, accent);
            accent.setStyle(Paint.Style.STROKE);
            accent.setStrokeWidth(1.1f);
            accent.setStrokeCap(Paint.Cap.ROUND);
            float angle = loopAngle(phase) - 90f;
            rect.set(0.9f, 0.9f, 23.1f, 23.1f);
            accent.setAlpha((inverted ? 70 : 145) + Math.round((inverted ? 50f : 90f) * pulse));
            c.drawArc(rect, angle, 72f, false, accent);
            accent.setAlpha((inverted ? 30 : 58) + Math.round(36f * (1f - pulse)));
            c.drawArc(rect, angle + 180f, 34f, false, accent);
            accent.setStyle(Paint.Style.FILL);
            double spark = Math.toRadians(angle + 72f);
            accent.setAlpha(inverted ? 140 : 195 + Math.round(60f * pulse));
            c.drawCircle(12f + 11.1f * (float) Math.cos(spark),
                    12f + 11.1f * (float) Math.sin(spark), 0.95f, accent);
            accent.setAlpha(255);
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
            path.moveTo(12, 20.2f);
            path.cubicTo(9, 17.4f, 3.2f, 13.4f, 3.2f, 8.6f);
            path.cubicTo(3.2f, 3.8f, 9, 2.4f, 12, 7);
            path.cubicTo(15, 2.4f, 20.8f, 3.8f, 20.8f, 8.6f);
            path.cubicTo(20.8f, 13.4f, 15, 17.4f, 12, 20.2f);
            path.close();
        }

        private void starPath(float cx, float cy, float outer) {
            path.reset();
            for (int i = 0; i < 10; i++) {
                double angle = -Math.PI / 2 + i * Math.PI / 5;
                float radius = i % 2 == 0 ? outer : outer * 0.48f;
                float x = cx + radius * (float) Math.cos(angle);
                float y = cy + radius * (float) Math.sin(angle);
                if (i == 0) path.moveTo(x, y); else path.lineTo(x, y);
            }
            path.close();
        }

        private void draw(Canvas c, float p, float loopPhase) {
            switch (kind) {
                case CHANNELS:
                    rr(c, 3, 4.5f, 21, 16.5f, 3.2f, glass);
                    rr(c, 3, 4.5f, 21, 16.5f, 3.2f, stroke);
                    rr(c, 6, 7.5f, 13.2f, 13.5f, 1.8f, accent);
                    if (loopPhase >= 0f) {
                        float scanY = 8.2f + 4.6f * loopTurn(loopPhase);
                        line(c, 6.8f, scanY, 12.4f, scanY, stroke);
                    }
                    line(c, 16, 8.6f, 18.5f, 8.6f, stroke);
                    line(c, 16, 12.2f, 18.5f, 12.2f, stroke);
                    line(c, 8.5f, 20.5f, 15.5f, 20.5f, stroke);
                    line(c, 12, 16.5f, 12, 20.5f, stroke);
                    break;
                case FAVORITES:
                case HEART: {
                    heartPath();
                    c.drawPath(path, glass);
                    c.drawPath(path, stroke);
                    if (active || kind == Kind.FAVORITES) {
                        int clip = c.save();
                        float top = 21f - 18f * p;
                        c.clipRect(0, top, 24, 24);
                        c.drawPath(path, accent);
                        c.restoreToCount(clip);
                    }
                    break;
                }
                case STAR:
                    starPath(12, 12, 8.6f);
                    c.drawPath(path, glass);
                    c.drawPath(path, active ? accent : stroke);
                    break;
                case MOSAIC:
                case GRID: {
                    float gap = 0.7f + 0.45f * (1f - p);
                    int lit = loopPhase >= 0f ? ((int) Math.floor(loopTurn(loopPhase) * 4f)) % 4 : 0;
                    rr(c, 3, 3, 11.4f - gap, 11.4f - gap, 2.2f, lit == 0 ? accent : fill);
                    rr(c, 12.6f + gap, 3, 21, 11.4f - gap, 2.2f, lit == 1 ? accent : fill);
                    rr(c, 3, 12.6f + gap, 11.4f - gap, 21, 2.2f, lit == 3 ? accent : fill);
                    rr(c, 12.6f + gap, 12.6f + gap, 21, 21, 2.2f, lit == 2 ? accent : fill);
                    break;
                }
                case YOUTUBE: {
                    rr(c, 2.5f, 5.2f, 21.5f, 18.8f, 4.8f, glass);
                    rr(c, 2.5f, 5.2f, 21.5f, 18.8f, 4.8f, stroke);
                    float nudge = loopPhase >= 0f
                            ? 0.7f * loopBreath(loopPhase) : 0f;
                    path.reset();
                    path.moveTo(10.0f + nudge, 8.8f);
                    path.lineTo(15.8f + nudge, 12);
                    path.lineTo(10.0f + nudge, 15.2f);
                    path.close();
                    c.drawPath(path, accent);
                    break;
                }
                case PLAY:
                    path.reset();
                    path.moveTo(8, 5.5f);
                    path.lineTo(19, 12);
                    path.lineTo(8, 18.5f);
                    path.close();
                    c.drawPath(path, accent);
                    break;
                case PAUSE:
                    rr(c, 6.5f, 5, 10.5f, 19, 1.6f, accent);
                    rr(c, 13.5f, 5, 17.5f, 19, 1.6f, fill);
                    break;
                case GLOBE:
                case COUNTRY: {
                    c.drawCircle(12, 12, 8.8f, glass);
                    c.drawCircle(12, 12, 8.8f, stroke);
                    float sweep = -6f + 12f * p;
                    rect.set(12 + sweep - 4.4f, 3.2f, 12 + sweep + 4.4f, 20.8f);
                    c.drawOval(rect, stroke);
                    line(c, 3.2f, 12, 20.8f, 12, stroke);
                    c.drawCircle(12, 12, 1.4f, accent);
                    break;
                }
                case LISTS:
                    for (int i = 0; i < 3; i++) {
                        float y = 6.5f + 5.5f * i;
                        float slide = (1f - p) * (i + 1) * 1.6f;
                        c.drawCircle(4.5f, y, 1.5f, accent);
                        line(c, 9 + slide, y, 20, y, stroke);
                    }
                    break;
                case SETTINGS: {
                    int save = c.save();
                    c.rotate(-30f * (1f - p), 12, 12);
                    for (int i = 0; i < 8; i++) {
                        double a = i * Math.PI / 4;
                        float x = 12 + 7.6f * (float) Math.cos(a);
                        float y = 12 + 7.6f * (float) Math.sin(a);
                        c.drawCircle(x, y, 1.9f, fill);
                    }
                    c.drawCircle(12, 12, 5.6f, fill);
                    c.drawCircle(12, 12, 2.4f, accent);
                    c.restoreToCount(save);
                    break;
                }
                case RECENT:
                    c.drawCircle(12, 12, 8.8f, stroke);
                    line(c, 12, 12, 12, 6.8f, stroke);
                    line(c, 12, 12, 15.8f, 13.8f, accent);
                    c.drawCircle(12, 12, 1.3f, accent);
                    break;
                case EDIT_ORDER:
                case ORGANIZE:
                    for (int i = 0; i < 3; i++) {
                        float y = 6.5f + 5.5f * i;
                        line(c, 4, y, 14, y, stroke);
                        float lift = i == 1 ? (1f - p) * -2f : 0;
                        line(c, 17.5f, y - 1.8f + lift, 20.5f, y + lift, accent);
                        line(c, 17.5f, y + 1.8f + lift, 20.5f, y + lift, accent);
                    }
                    break;
                case SEARCH: {
                    float orbit = loopPhase >= 0f
                            ? 0.8f * loopBreath(loopPhase) : 0f;
                    c.drawCircle(10.5f + orbit, 10.5f - orbit * 0.6f, 6.4f, stroke);
                    line(c, 15.2f + orbit, 15.2f - orbit * 0.6f, 20.5f, 20.5f, accent);
                    c.drawCircle(10.5f + orbit, 10.5f - orbit * 0.6f, 1.4f, accent);
                    break;
                }
                case CLEAR:
                case REMOVE:
                case ERROR:
                    if (kind == Kind.ERROR) c.drawCircle(12, 12, 9, stroke);
                    line(c, 7.5f, 7.5f, 16.5f, 16.5f, accent);
                    line(c, 16.5f, 7.5f, 7.5f, 16.5f, stroke);
                    break;
                case COLLAPSE:
                    line(c, 5, 6, 19, 6, stroke);
                    line(c, 5, 12, 15, 12, stroke);
                    line(c, 5, 18, 19, 18, stroke);
                    path.reset();
                    path.moveTo(17, 9.5f);
                    path.lineTo(20.5f, 12);
                    path.lineTo(17, 14.5f);
                    c.drawPath(path, accent);
                    break;
                case CHEVRON:
                case KEY_RIGHT:
                    path.reset();
                    path.moveTo(9, 5);
                    path.lineTo(16.5f, 12);
                    path.lineTo(9, 19);
                    c.drawPath(path, accent);
                    break;
                case KEY_LEFT:
                    path.reset();
                    path.moveTo(15, 5);
                    path.lineTo(7.5f, 12);
                    path.lineTo(15, 19);
                    c.drawPath(path, accent);
                    break;
                case CHECK:
                case VERIFIED: {
                    if (kind == Kind.VERIFIED) c.drawCircle(12, 12, 9, stroke);
                    // Check draws itself with the gesture.
                    float x1 = 7, y1 = 12.5f, x2 = 10.5f, y2 = 16, x3 = 17, y3 = 8.5f;
                    if (p < 0.45f) {
                        float t = p / 0.45f;
                        line(c, x1, y1, x1 + (x2 - x1) * t, y1 + (y2 - y1) * t, accent);
                    } else {
                        line(c, x1, y1, x2, y2, accent);
                        float t = (p - 0.45f) / 0.55f;
                        line(c, x2, y2, x2 + (x3 - x2) * t, y2 + (y3 - y2) * t, accent);
                    }
                    break;
                }
                case EXPAND:
                    rr(c, 4, 6, 20, 18, 2, stroke);
                    path.reset();
                    float e = 2.2f * p;
                    path.moveTo(14.5f - e, 9.5f + e);
                    path.lineTo(17.5f, 6.5f);
                    path.lineTo(17.5f, 10);
                    path.moveTo(17.5f, 6.5f);
                    path.lineTo(14, 6.5f);
                    c.drawPath(path, accent);
                    break;
                case FORMAT:
                    rr(c, 3, 6.5f, 21, 17.5f, 2, stroke);
                    rr(c, 6.5f, 9.5f, 17.5f, 14.5f, 1.2f, accent);
                    break;
                case EDIT:
                    path.reset();
                    path.moveTo(5, 19);
                    path.lineTo(6.2f, 14.8f);
                    path.lineTo(16.8f, 4.2f);
                    path.lineTo(19.8f, 7.2f);
                    path.lineTo(9.2f, 17.8f);
                    path.close();
                    c.drawPath(path, stroke);
                    line(c, 14.8f, 6.2f, 17.8f, 9.2f, accent);
                    break;
                case PREVIOUS:
                case NEXT: {
                    boolean next = kind == Kind.NEXT;
                    float slide = (1f - p) * (next ? -3f : 3f);
                    int save = c.save();
                    c.translate(slide, 0);
                    path.reset();
                    if (next) {
                        path.moveTo(7, 5); path.lineTo(14, 12); path.lineTo(7, 19);
                        path.moveTo(13, 5); path.lineTo(20, 12); path.lineTo(13, 19);
                    } else {
                        path.moveTo(17, 5); path.lineTo(10, 12); path.lineTo(17, 19);
                        path.moveTo(11, 5); path.lineTo(4, 12); path.lineTo(11, 19);
                    }
                    c.drawPath(path, accent);
                    c.restoreToCount(save);
                    break;
                }
                case HOME:
                    path.reset();
                    path.moveTo(3.5f, 11);
                    path.lineTo(12, 3.8f);
                    path.lineTo(20.5f, 11);
                    path.lineTo(18, 11);
                    path.lineTo(18, 20.2f);
                    path.lineTo(14, 20.2f);
                    path.lineTo(14, 15);
                    path.lineTo(10, 15);
                    path.lineTo(10, 20.2f);
                    path.lineTo(6, 20.2f);
                    path.lineTo(6, 11);
                    path.close();
                    c.drawPath(path, stroke);
                    c.drawCircle(12, 9.5f, 1.4f, accent);
                    break;
                case QUALITY:
                    // "HD" badge: distinct from Codecs by design.
                    rr(c, 3, 6.5f, 21, 17.5f, 3, stroke);
                    rr(c, 5.5f, 9, 10.5f, 15, 1.4f, accent);
                    rr(c, 12.5f, 9, 18.5f, 15, 1.4f, fill);
                    break;
                case CODECS:
                    // </> : distinct from Qualidade by design.
                    path.reset();
                    path.moveTo(8.5f, 7);
                    path.lineTo(4, 12);
                    path.lineTo(8.5f, 17);
                    path.moveTo(15.5f, 7);
                    path.lineTo(20, 12);
                    path.lineTo(15.5f, 17);
                    c.drawPath(path, stroke);
                    line(c, 13.8f, 5.5f, 10.2f, 18.5f, accent);
                    break;
                case RECONNECT:
                case UPDATE: {
                    int save = c.save();
                    c.rotate(360f * p, 12, 12);
                    rect.set(5, 5, 19, 19);
                    c.drawArc(rect, -55, 290, false, stroke);
                    path.reset();
                    path.moveTo(19.5f, 4.2f);
                    path.lineTo(19.5f, 10.5f);
                    path.lineTo(13.2f, 10.5f);
                    c.drawPath(path, accent);
                    c.restoreToCount(save);
                    break;
                }
                case AUDIO:
                case MUTE: {
                    path.reset();
                    path.moveTo(4, 9.5f);
                    path.lineTo(8, 9.5f);
                    path.lineTo(14, 5);
                    path.lineTo(14, 19);
                    path.lineTo(8, 14.5f);
                    path.lineTo(4, 14.5f);
                    path.close();
                    c.drawPath(path, fill);
                    if (kind == Kind.MUTE) {
                        line(c, 16.5f, 9.5f, 20.5f, 14.5f, accent);
                        line(c, 20.5f, 9.5f, 16.5f, 14.5f, accent);
                    } else {
                        // Waves appear by level with the gesture.
                        if (p > 0.25f) {
                            rect.set(13.5f, 8.5f, 19.5f, 15.5f);
                            c.drawArc(rect, -55, 110, false, accent);
                        }
                        if (p > 0.6f) {
                            rect.set(15.5f, 6, 22.5f, 18);
                            c.drawArc(rect, -55, 110, false, stroke);
                        }
                    }
                    break;
                }
                case ADD:
                    c.drawCircle(12, 12, 9, stroke);
                    line(c, 12, 7.5f, 12, 16.5f, accent);
                    line(c, 7.5f, 12, 16.5f, 12, accent);
                    break;
                case ADDRESS:
                    line(c, 5, 8, 19, 8, stroke);
                    line(c, 5, 12, 15, 12, stroke);
                    line(c, 5, 16, 17, 16, accent);
                    break;
                case QR:
                    rr(c, 4, 4, 10, 10, 1.4f, stroke);
                    rr(c, 14, 4, 20, 10, 1.4f, stroke);
                    rr(c, 4, 14, 10, 20, 1.4f, stroke);
                    c.drawCircle(7, 7, 1.5f, accent);
                    c.drawCircle(17, 7, 1.5f, accent);
                    c.drawCircle(7, 17, 1.5f, accent);
                    rr(c, 14, 14, 16.6f, 16.6f, 0.8f, fill);
                    rr(c, 17.4f, 17.4f, 20, 20, 0.8f, accent);
                    break;
                case TESTING:
                    c.drawCircle(12, 12, 9, stroke);
                    line(c, 12, 7, 12, 12.5f, accent);
                    c.drawCircle(12, 16.2f, 1.3f, accent);
                    break;
                case NO_SIGNAL:
                case OFFLINE:
                    c.drawCircle(12, 12, 9, stroke);
                    line(c, 5.5f, 18.5f, 18.5f, 5.5f, accent);
                    break;
                case RADAR:
                    c.drawCircle(12, 12, 9, stroke);
                    c.drawCircle(12, 12, 5.4f, stroke);
                    c.drawCircle(12, 12, 1.5f, accent);
                    double a = -Math.PI / 2 + p * Math.PI * 1.5;
                    line(c, 12, 12, 12 + 8.4f * (float) Math.cos(a),
                            12 + 8.4f * (float) Math.sin(a), accent);
                    break;
                case ABOUT:
                    c.drawCircle(12, 12, 9, stroke);
                    c.drawCircle(12, 7.8f, 1.4f, accent);
                    line(c, 12, 11, 12, 16.5f, stroke);
                    break;
                case SWITCH: {
                    rr(c, 3, 7.5f, 21, 16.5f, 4.5f, active ? accent : stroke);
                    float x = active ? 7.5f + 9f * p : 16.5f - 9f * p;
                    c.drawCircle(x, 12, 3.2f, fill);
                    break;
                }
                case L_DIAGRAM: {
                    // Squeeze-back L assembling: video shrinks top-left.
                    float shrink = p;
                    rr(c, 3, 3, 21 - 7f * shrink, 21 - 6f * shrink, 2, stroke);
                    rr(c, 3, 15, 21, 21, 2, accent);
                    rr(c, 14, 3, 21, 15, 2, fill);
                    break;
                }
                default:
                    c.drawCircle(12, 12, 8, stroke);
                    break;
            }
        }
    }
}
