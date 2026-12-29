package br.com.mosaicotv;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Typeface;
import android.provider.Settings;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LinearInterpolator;

/**
 * Apple tvOS / SF Symbols inspired VIP icon system (beta213):
 * razor-sharp 24x24 optical geometry with uniform 1.75u stroke weight,
 * calm luminous platinum-white at rest and deep obsidian ink when
 * inverted over an illuminated Pearl-White focused pill. Only semantic
 * states (active favorite heart/star, error/offline) carry subtle color.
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
    static final long GESTURE_MS = 320;
    static final long LOOP_MS = 3600;

    private static final int PLATINUM = 0xFFF2F5FA;
    private static final int PLATINUM_SOFT = 0xD4E2E8F2;
    private static final int OBSIDIAN = DesignSystem.ON_PEARL;
    private static final int APPLE_CORAL = 0xFFFF375F;
    private static final int APPLE_GOLD = 0xFFF5D08A;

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
        private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final Paint softFill = new Paint(Paint.ANTI_ALIAS_FLAG);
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

        Animated(Context context, Kind kind) {
            super(context);
            this.kind = kind;
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            stroke.setStyle(Paint.Style.STROKE);
            stroke.setStrokeWidth(1.75f);
            stroke.setStrokeCap(Paint.Cap.ROUND);
            stroke.setStrokeJoin(Paint.Join.ROUND);
            fill.setStyle(Paint.Style.FILL);
            softFill.setStyle(Paint.Style.FILL);
            textPaint.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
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

            // Restrained Apple micro-scale (never jittery or cartoonish)
            float scale = (0.97f + 0.03f * p) * (1f + 0.022f * breath);
            canvas.translate(12f, 12f);
            canvas.scale(scale, scale);
            canvas.translate(-12f, -12f);

            int ink = inverted ? OBSIDIAN : (highlighted ? PLATINUM : PLATINUM_SOFT);
            stroke.setColor(ink);
            stroke.setStrokeWidth(1.75f);
            fill.setColor(ink);
            softFill.setColor(inverted ? 0x1A0A0D14 : 0x1CFFFFFF);

            drawSymbol(canvas, kind, ink, p, pulse, live);
            canvas.restoreToCount(save);
        }

        private void drawSymbol(Canvas canvas, Kind k, int ink, float p,
                                float pulse, boolean live) {
            switch (k) {
                case CHANNELS:
                    // Apple SF "tv": crisp 16:10 display bezel + minimal horizontal stand
                    rect.set(2.8f, 4.4f, 21.2f, 16.6f);
                    canvas.drawRoundRect(rect, 2.4f, 2.4f, softFill);
                    canvas.drawRoundRect(rect, 2.4f, 2.4f, stroke);
                    canvas.drawLine(8.2f, 19.8f, 15.8f, 19.8f, stroke);
                    break;

                case FAVORITES:
                case HEART:
                    // Apple SF "heart" / "heart.fill"
                    buildHeartPath();
                    if (active) {
                        fill.setColor(APPLE_CORAL);
                        canvas.drawPath(path, fill);
                        stroke.setColor(APPLE_CORAL);
                        canvas.drawPath(path, stroke);
                    } else {
                        canvas.drawPath(path, softFill);
                        canvas.drawPath(path, stroke);
                    }
                    break;

                case STAR:
                    // Apple SF "star" / "star.fill"
                    buildStarPath(12f, 12.1f, 8.6f, 4.0f);
                    if (active) {
                        fill.setColor(APPLE_GOLD);
                        canvas.drawPath(path, fill);
                    } else {
                        canvas.drawPath(path, softFill);
                        canvas.drawPath(path, stroke);
                    }
                    break;

                case MOSAIC:
                case GRID:
                    // Apple SF "square.grid.2x2": four symmetrical monochrome glass tiles
                    drawGridTile(canvas, 3.6f, 3.6f, 10.6f, 10.6f);
                    drawGridTile(canvas, 13.4f, 3.6f, 20.4f, 10.6f);
                    drawGridTile(canvas, 3.6f, 13.4f, 10.6f, 20.4f);
                    drawGridTile(canvas, 13.4f, 13.4f, 20.4f, 20.4f);
                    break;

                case YOUTUBE:
                    // Apple SF "play.rectangle": clean rounded media capsule + centered play glyph
                    rect.set(2.6f, 5.4f, 21.4f, 18.6f);
                    canvas.drawRoundRect(rect, 3.6f, 3.6f, softFill);
                    canvas.drawRoundRect(rect, 3.6f, 3.6f, stroke);
                    path.reset();
                    path.moveTo(10.0f, 9.1f);
                    path.lineTo(15.6f, 12.0f);
                    path.lineTo(10.0f, 14.9f);
                    path.close();
                    canvas.drawPath(path, fill);
                    break;

                case GLOBE:
                case COUNTRY:
                    // Mathematically symmetric Apple SF "globe" (perfect circle + centered meridian)
                    canvas.drawCircle(12f, 12f, 8.5f, softFill);
                    canvas.drawCircle(12f, 12f, 8.5f, stroke);
                    stroke.setStrokeWidth(1.45f);
                    rect.set(8.2f, 3.5f, 15.8f, 20.5f);
                    canvas.drawOval(rect, stroke);
                    canvas.drawLine(3.6f, 12f, 20.4f, 12f, stroke);
                    canvas.drawLine(4.9f, 7.8f, 19.1f, 7.8f, stroke);
                    canvas.drawLine(4.9f, 16.2f, 19.1f, 16.2f, stroke);
                    break;

                case LISTS:
                    // Apple SF "list.bullet"
                    float[] ys = { 7.0f, 12.0f, 17.0f };
                    for (float y : ys) {
                        canvas.drawCircle(4.8f, y, 1.15f, fill);
                        canvas.drawLine(8.6f, y, 19.8f, y, stroke);
                    }
                    break;

                case SETTINGS:
                    // Precision-machined 8-tooth Apple SF "gearshape"
                    canvas.save();
                    if (live) canvas.rotate(18f * pulse, 12f, 12f);
                    drawGear(canvas, 12f, 12f);
                    canvas.restore();
                    break;

                case PREVIOUS:
                    // Apple SF "backward.end.fill"
                    canvas.drawLine(6.2f, 6.6f, 6.2f, 17.4f, stroke);
                    path.reset();
                    path.moveTo(17.8f, 6.8f);
                    path.lineTo(9.2f, 12.0f);
                    path.lineTo(17.8f, 17.2f);
                    path.close();
                    canvas.drawPath(path, fill);
                    break;

                case NEXT:
                    // Apple SF "forward.end.fill"
                    path.reset();
                    path.moveTo(6.2f, 6.8f);
                    path.lineTo(14.8f, 12.0f);
                    path.lineTo(6.2f, 17.2f);
                    path.close();
                    canvas.drawPath(path, fill);
                    canvas.drawLine(17.8f, 6.6f, 17.8f, 17.4f, stroke);
                    break;

                case PLAY:
                    path.reset();
                    path.moveTo(7.4f, 5.4f);
                    path.lineTo(18.8f, 12.0f);
                    path.lineTo(7.4f, 18.6f);
                    path.close();
                    canvas.drawPath(path, fill);
                    break;

                case PAUSE:
                    rect.set(6.4f, 5.4f, 10.0f, 18.6f);
                    canvas.drawRoundRect(rect, 1.3f, 1.3f, fill);
                    rect.set(14.0f, 5.4f, 17.6f, 18.6f);
                    canvas.drawRoundRect(rect, 1.3f, 1.3f, fill);
                    break;

                case HOME:
                    // Apple SF "house"
                    path.reset();
                    path.moveTo(3.6f, 11.2f);
                    path.lineTo(12.0f, 4.0f);
                    path.lineTo(20.4f, 11.2f);
                    canvas.drawPath(path, stroke);
                    path.reset();
                    path.moveTo(5.8f, 9.8f);
                    path.lineTo(5.8f, 19.0f);
                    path.quadTo(5.8f, 20.0f, 6.8f, 20.0f);
                    path.lineTo(17.2f, 20.0f);
                    path.quadTo(18.2f, 20.0f, 18.2f, 19.0f);
                    path.lineTo(18.2f, 9.8f);
                    canvas.drawPath(path, stroke);
                    rect.set(10.0f, 14.0f, 14.0f, 20.0f);
                    canvas.drawRoundRect(rect, 0.9f, 0.9f, softFill);
                    break;

                case FORMAT:
                    // Apple SF "aspectratio": clean monochrome frame + inner corner brackets
                    rect.set(2.8f, 5.2f, 21.2f, 18.8f);
                    canvas.drawRoundRect(rect, 2.4f, 2.4f, softFill);
                    canvas.drawRoundRect(rect, 2.4f, 2.4f, stroke);
                    stroke.setStrokeWidth(1.55f);
                    // Top-left bracket
                    canvas.drawLine(6.2f, 8.4f, 9.4f, 8.4f, stroke);
                    canvas.drawLine(6.2f, 8.4f, 6.2f, 11.4f, stroke);
                    // Bottom-right bracket
                    canvas.drawLine(14.6f, 15.6f, 17.8f, 15.6f, stroke);
                    canvas.drawLine(17.8f, 12.6f, 17.8f, 15.6f, stroke);
                    break;

                case QUALITY:
                    // Precision monochrome cinema HD badge (zero neon green box)
                    rect.set(2.8f, 5.8f, 21.2f, 18.2f);
                    canvas.drawRoundRect(rect, 2.8f, 2.8f, softFill);
                    canvas.drawRoundRect(rect, 2.8f, 2.8f, stroke);
                    textPaint.setColor(ink);
                    textPaint.setTextSize(8.2f);
                    textPaint.setLetterSpacing(0.05f);
                    canvas.drawText("HD", 12.0f, 14.9f, textPaint);
                    break;

                case CODECS:
                    // Apple SF "chevron.left.forwardslash.chevron.right"
                    path.reset();
                    path.moveTo(8.2f, 7.6f);
                    path.lineTo(3.8f, 12.0f);
                    path.lineTo(8.2f, 16.4f);
                    canvas.drawPath(path, stroke);
                    path.reset();
                    path.moveTo(15.8f, 7.6f);
                    path.lineTo(20.2f, 12.0f);
                    path.lineTo(15.8f, 16.4f);
                    canvas.drawPath(path, stroke);
                    canvas.drawLine(13.4f, 6.4f, 10.6f, 17.6f, stroke);
                    break;

                case RECONNECT:
                case UPDATE:
                    // Apple SF "arrow.clockwise"
                    canvas.save();
                    if (live) canvas.rotate(360f * p, 12f, 12f);
                    rect.set(4.8f, 4.8f, 19.2f, 19.2f);
                    canvas.drawArc(rect, -62f, 292f, false, stroke);
                    path.reset();
                    path.moveTo(15.0f, 4.2f);
                    path.lineTo(18.6f, 5.2f);
                    path.lineTo(17.5f, 8.8f);
                    canvas.drawPath(path, stroke);
                    canvas.restore();
                    break;

                case AUDIO:
                    // Apple SF "speaker.wave.2"
                    path.reset();
                    path.moveTo(3.8f, 9.6f);
                    path.lineTo(7.4f, 9.6f);
                    path.lineTo(11.8f, 6.0f);
                    path.lineTo(11.8f, 18.0f);
                    path.lineTo(7.4f, 14.4f);
                    path.lineTo(3.8f, 14.4f);
                    path.close();
                    canvas.drawPath(path, softFill);
                    canvas.drawPath(path, stroke);
                    rect.set(12.2f, 8.4f, 16.6f, 15.6f);
                    canvas.drawArc(rect, -52f, 104f, false, stroke);
                    rect.set(13.8f, 6.0f, 20.2f, 18.0f);
                    canvas.drawArc(rect, -55f, 110f, false, stroke);
                    break;

                case MUTE:
                    // Apple SF "speaker.slash"
                    path.reset();
                    path.moveTo(3.8f, 9.6f);
                    path.lineTo(7.4f, 9.6f);
                    path.lineTo(11.8f, 6.0f);
                    path.lineTo(11.8f, 18.0f);
                    path.lineTo(7.4f, 14.4f);
                    path.lineTo(3.8f, 14.4f);
                    path.close();
                    canvas.drawPath(path, stroke);
                    canvas.drawLine(15.2f, 9.2f, 20.2f, 14.8f, stroke);
                    canvas.drawLine(20.2f, 9.2f, 15.2f, 14.8f, stroke);
                    break;

                case EXPAND:
                    // Apple SF "arrow.up.left.and.arrow.down.right"
                    canvas.drawLine(14.6f, 4.6f, 19.4f, 4.6f, stroke);
                    canvas.drawLine(19.4f, 4.6f, 19.4f, 9.4f, stroke);
                    canvas.drawLine(19.4f, 4.6f, 13.8f, 10.2f, stroke);
                    canvas.drawLine(9.4f, 19.4f, 4.6f, 19.4f, stroke);
                    canvas.drawLine(4.6f, 19.4f, 4.6f, 14.6f, stroke);
                    canvas.drawLine(4.6f, 19.4f, 10.2f, 13.8f, stroke);
                    break;

                case COLLAPSE:
                    canvas.drawLine(14.2f, 9.8f, 19.4f, 4.6f, stroke);
                    canvas.drawLine(14.2f, 5.4f, 14.2f, 9.8f, stroke);
                    canvas.drawLine(14.2f, 9.8f, 18.6f, 9.8f, stroke);
                    canvas.drawLine(9.8f, 14.2f, 4.6f, 19.4f, stroke);
                    canvas.drawLine(9.8f, 18.6f, 9.8f, 14.2f, stroke);
                    canvas.drawLine(9.8f, 14.2f, 5.4f, 14.2f, stroke);
                    break;

                case REMOVE:
                case CLEAR:
                    canvas.drawCircle(12f, 12f, 8.4f, softFill);
                    canvas.drawCircle(12f, 12f, 8.4f, stroke);
                    canvas.drawLine(9.0f, 9.0f, 15.0f, 15.0f, stroke);
                    canvas.drawLine(15.0f, 9.0f, 9.0f, 15.0f, stroke);
                    break;

                case RECENT:
                    // Apple SF "clock"
                    canvas.drawCircle(12f, 12f, 8.4f, softFill);
                    canvas.drawCircle(12f, 12f, 8.4f, stroke);
                    canvas.drawLine(12f, 7.4f, 12f, 12.2f, stroke);
                    canvas.drawLine(12f, 12.2f, 15.6f, 14.2f, stroke);
                    break;

                case SEARCH:
                    canvas.drawCircle(10.6f, 10.6f, 6.2f, softFill);
                    canvas.drawCircle(10.6f, 10.6f, 6.2f, stroke);
                    canvas.drawLine(15.2f, 15.2f, 19.8f, 19.8f, stroke);
                    break;

                case CHECK:
                case VERIFIED:
                    canvas.drawCircle(12f, 12f, 8.4f, softFill);
                    canvas.drawCircle(12f, 12f, 8.4f, stroke);
                    path.reset();
                    path.moveTo(8.2f, 12.2f);
                    path.lineTo(10.9f, 14.9f);
                    path.lineTo(16.0f, 9.4f);
                    canvas.drawPath(path, stroke);
                    break;

                case CHEVRON:
                    path.reset();
                    path.moveTo(9.4f, 6.6f);
                    path.lineTo(14.8f, 12.0f);
                    path.lineTo(9.4f, 17.4f);
                    canvas.drawPath(path, stroke);
                    break;

                case KEY_LEFT:
                    path.reset();
                    path.moveTo(14.8f, 6.6f);
                    path.lineTo(9.2f, 12.0f);
                    path.lineTo(14.8f, 17.4f);
                    canvas.drawPath(path, stroke);
                    break;

                case KEY_RIGHT:
                    path.reset();
                    path.moveTo(9.2f, 6.6f);
                    path.lineTo(14.8f, 12.0f);
                    path.lineTo(9.2f, 17.4f);
                    canvas.drawPath(path, stroke);
                    break;

                case ADD:
                    canvas.drawCircle(12f, 12f, 8.4f, softFill);
                    canvas.drawCircle(12f, 12f, 8.4f, stroke);
                    canvas.drawLine(12f, 8.2f, 12f, 15.8f, stroke);
                    canvas.drawLine(8.2f, 12f, 15.8f, 12f, stroke);
                    break;

                case EDIT:
                    path.reset();
                    path.moveTo(5.2f, 18.8f);
                    path.lineTo(7.4f, 13.6f);
                    path.lineTo(16.2f, 4.8f);
                    path.lineTo(19.2f, 7.8f);
                    path.lineTo(10.4f, 16.6f);
                    path.close();
                    canvas.drawPath(path, softFill);
                    canvas.drawPath(path, stroke);
                    break;

                case EDIT_ORDER:
                case ORGANIZE:
                    canvas.drawLine(5.0f, 7.2f, 19.0f, 7.2f, stroke);
                    canvas.drawLine(5.0f, 12.0f, 19.0f, 12.0f, stroke);
                    canvas.drawLine(5.0f, 16.8f, 19.0f, 16.8f, stroke);
                    break;

                case ADDRESS:
                    rect.set(3.4f, 8.2f, 13.2f, 15.8f);
                    canvas.drawRoundRect(rect, 3.8f, 3.8f, stroke);
                    rect.set(10.8f, 8.2f, 20.6f, 15.8f);
                    canvas.drawRoundRect(rect, 3.8f, 3.8f, stroke);
                    break;

                case QR:
                    drawGridTile(canvas, 4.0f, 4.0f, 10.0f, 10.0f);
                    drawGridTile(canvas, 14.0f, 4.0f, 20.0f, 10.0f);
                    drawGridTile(canvas, 4.0f, 14.0f, 10.0f, 20.0f);
                    canvas.drawRect(14.6f, 14.6f, 17.0f, 17.0f, fill);
                    canvas.drawRect(17.6f, 17.6f, 20.0f, 20.0f, fill);
                    break;

                case RADAR:
                    canvas.drawCircle(12f, 12f, 8.4f, softFill);
                    canvas.drawCircle(12f, 12f, 8.4f, stroke);
                    stroke.setStrokeWidth(1.35f);
                    canvas.drawCircle(12f, 12f, 4.6f, stroke);
                    canvas.save();
                    if (live) canvas.rotate(loopAngle(phase), 12f, 12f);
                    canvas.drawLine(12f, 12f, 17.6f, 6.8f, stroke);
                    canvas.restore();
                    canvas.drawCircle(12f, 12f, 1.3f, fill);
                    break;

                case ABOUT:
                    canvas.drawCircle(12f, 12f, 8.4f, softFill);
                    canvas.drawCircle(12f, 12f, 8.4f, stroke);
                    canvas.drawCircle(12f, 8.2f, 1.0f, fill);
                    canvas.drawLine(12f, 11.2f, 12f, 16.2f, stroke);
                    break;

                case SWITCH:
                    rect.set(3.4f, 7.6f, 20.6f, 16.4f);
                    canvas.drawRoundRect(rect, 4.4f, 4.4f, active ? softFill : softFill);
                    canvas.drawRoundRect(rect, 4.4f, 4.4f, stroke);
                    canvas.drawCircle(active ? 16.0f : 8.0f, 12f, 2.6f, fill);
                    break;

                case L_DIAGRAM:
                    rect.set(3.4f, 4.6f, 20.6f, 19.4f);
                    canvas.drawRoundRect(rect, 2.2f, 2.2f, stroke);
                    rect.set(5.4f, 6.6f, 15.2f, 14.4f);
                    canvas.drawRoundRect(rect, 1.2f, 1.2f, softFill);
                    canvas.drawRoundRect(rect, 1.2f, 1.2f, stroke);
                    break;

                case TESTING:
                    canvas.drawCircle(12f, 12f, 8.4f, softFill);
                    canvas.drawCircle(12f, 12f, 8.4f, stroke);
                    canvas.drawCircle(12f, 12f, 2.4f, fill);
                    break;

                case ERROR:
                case NO_SIGNAL:
                case OFFLINE:
                    stroke.setColor(inverted ? OBSIDIAN : APPLE_CORAL);
                    fill.setColor(inverted ? OBSIDIAN : APPLE_CORAL);
                    canvas.drawCircle(12f, 12f, 8.4f, stroke);
                    canvas.drawLine(12f, 7.8f, 12f, 13.0f, stroke);
                    canvas.drawCircle(12f, 16.0f, 1.0f, fill);
                    break;
            }
        }

        private void drawGridTile(Canvas canvas, float l, float t, float r, float b) {
            rect.set(l, t, r, b);
            canvas.drawRoundRect(rect, 1.8f, 1.8f, softFill);
            canvas.drawRoundRect(rect, 1.8f, 1.8f, stroke);
        }

        private void buildHeartPath() {
            path.reset();
            path.moveTo(12.0f, 19.6f);
            path.cubicTo(5.6f, 15.2f, 3.4f, 11.6f, 3.4f, 8.4f);
            path.cubicTo(3.4f, 5.8f, 5.4f, 4.0f, 7.9f, 4.0f);
            path.cubicTo(9.6f, 4.0f, 11.1f, 4.9f, 12.0f, 6.3f);
            path.cubicTo(12.9f, 4.9f, 14.4f, 4.0f, 16.1f, 4.0f);
            path.cubicTo(18.6f, 4.0f, 20.6f, 5.8f, 20.6f, 8.4f);
            path.cubicTo(20.6f, 11.6f, 18.4f, 15.2f, 12.0f, 19.6f);
            path.close();
        }

        private void buildStarPath(float cx, float cy, float outerR, float innerR) {
            path.reset();
            for (int i = 0; i < 10; i++) {
                double angle = Math.toRadians(-90.0 + i * 36.0);
                float r = (i % 2 == 0) ? outerR : innerR;
                float x = cx + (float) (Math.cos(angle) * r);
                float y = cy + (float) (Math.sin(angle) * r);
                if (i == 0) path.moveTo(x, y);
                else path.lineTo(x, y);
            }
            path.close();
        }

        private void drawGear(Canvas canvas, float cx, float cy) {
            // 8 clean symmetric radial teeth + smooth body ring + center aperture
            stroke.setStrokeWidth(1.75f);
            canvas.drawCircle(cx, cy, 5.8f, softFill);
            canvas.drawCircle(cx, cy, 5.8f, stroke);
            canvas.drawCircle(cx, cy, 2.4f, stroke);
            stroke.setStrokeWidth(2.15f);
            for (int i = 0; i < 8; i++) {
                double rad = Math.toRadians(i * 45.0);
                float x1 = cx + (float) (Math.cos(rad) * 6.5f);
                float y1 = cy + (float) (Math.sin(rad) * 6.5f);
                float x2 = cx + (float) (Math.cos(rad) * 8.7f);
                float y2 = cy + (float) (Math.sin(rad) * 8.7f);
                canvas.drawLine(x1, y1, x2, y2, stroke);
            }
            stroke.setStrokeWidth(1.75f);
        }
    }
}
