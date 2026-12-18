package br.com.mosaicotv;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.provider.Settings;
import android.view.View;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LinearInterpolator;

/**
 * Living premium pieces approved 2026-12-17 from the home demo
 * (owner's photo of beta102: "esse icone de retomar e ao vivo, nao
 * podem ser mais bonitos e ganhar vida?" plus the AO VIVO of the
 * channel-change display and every other badge). One component per
 * piece, reused everywhere it appears:
 *
 * - {@link LiveBadge}: dark reddish glass pill, fine official-gold
 *   thread, red dot pulsing with a ring expanding and fading around
 *   it (1.6 s, no strobe). Every instance carries its own phase
 *   offset, so the badges on the home cards never pulse in unison.
 * - {@link ResumeButton}: deep-red gradient pill, gold thread, play
 *   in an ivory/gold disc breathing with a soft gold halo and a
 *   shine sweeping the pill, calm 3.6 s loop.
 *
 * Owner's standing rule: always animated, always premium, while
 * visible. The loops run only while the view is attached and shown
 * (the channel-change display badge lives and dies with the
 * display), and reduced motion (animator duration scale 0) freezes
 * each piece in its complete pose instead of a half-drawn frame.
 * The official golden logo and the defined home behaviour are
 * untouched; focus stays the current blue, with the gold halo
 * around it (see HomeDesign).
 */
final class PremiumLive {
    private PremiumLive() {}

    /** One AO VIVO pulse: dot swell plus one expanding ring. Slow
     *  enough to read as alive, never a strobe. */
    static final long LIVE_LOOP_MS = 1600;
    /** One Retomar breath/shine cycle, in step with the premium
     *  icon loop so the home moves as one piece. */
    static final long RESUME_LOOP_MS = PremiumIcons.LOOP_MS;
    /** Cascade entrance: each home piece starts this far after the
     *  previous one, capped so a long shelf never waits. */
    static final long CASCADE_STEP_MS = 45;
    static final long CASCADE_MAX_DELAY_MS = 540;
    static final long CASCADE_DURATION_MS = 380;

    // Deep-red premium palette, anchored on DesignSystem.LIVE and
    // the official gold/ivory of the premium icon language.
    static final int GLASS_TOP = 0xE64A1210;
    static final int GLASS_BOTTOM = 0xE61D0605;
    static final int RESUME_TOP = 0xFFB42318;
    static final int RESUME_BOTTOM = 0xFF7A120C;
    static final int DOT = DesignSystem.LIVE;

    private static float wrap(float phase) {
        return phase - (float) Math.floor(phase);
    }

    /** Ring expansion over one pulse: 0 at the dot, 1 fully grown. */
    static float liveRing(float phase) {
        return PremiumIcons.ease(wrap(phase));
    }

    /** Ring opacity: born visible around the dot, gone at full size. */
    static float liveRingAlpha(float phase) {
        return 0.75f * (1f - wrap(phase));
    }

    /** Dot swell over one pulse: gentle, seamless at the wrap. */
    static float liveDotScale(float phase) {
        return 1f + 0.18f * (0.5f - 0.5f
                * (float) Math.cos(wrap(phase) * 2f * Math.PI));
    }

    /** Phase offset of the n-th badge created: golden-ratio steps
     *  keep neighbouring badges desynchronised forever. */
    static float livePhaseOffset(int index) {
        return wrap(index * 0.618034f);
    }

    /** Shine band position over one Retomar cycle: -1 parked left of
     *  the pill, 2 parked right of it, sweeping through between. */
    static float resumeShine(float phase) {
        return -1f + 3f * wrap(phase);
    }

    /** Shine opacity envelope: only while the band crosses the pill. */
    static float resumeShineAlpha(float phase) {
        float p = wrap(phase);
        if (p < 0.15f || p > 0.85f) return 0f;
        return (float) Math.sin((p - 0.15f) / 0.7f * Math.PI);
    }

    /** Halo strength around the play disc: -1..1 breathing wave. */
    static float resumeHalo(float phase) {
        return PremiumIcons.loopBreath(phase);
    }

    /** Start delay of the index-th piece of the home cascade. */
    static long cascadeDelay(int index) {
        if (index <= 0) return 0;
        return Math.min(CASCADE_MAX_DELAY_MS, index * CASCADE_STEP_MS);
    }

    /** Cascade progress of one piece at an elapsed time, clamped. */
    static float cascadeProgress(long elapsedMs, int index) {
        long local = elapsedMs - cascadeDelay(index);
        if (local <= 0) return 0f;
        if (local >= CASCADE_DURATION_MS) return 1f;
        return PremiumIcons.ease(local / (float) CASCADE_DURATION_MS);
    }

    static boolean reducedMotion(Context context) {
        return Settings.Global.getFloat(context.getContentResolver(),
                Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f;
    }

    /**
     * Home entrance cascade (demo 20-28 s): header, live tile,
     * cards, destinations and shelves rise and fade in one after
     * another. Reduced motion leaves every piece exactly as laid
     * out; pieces always land at full opacity in place.
     */
    static void cascade(java.util.List<View> pieces) {
        if (pieces.isEmpty()) return;
        Context context = pieces.get(0).getContext();
        if (reducedMotion(context)) return;
        float rise = 14f * context.getResources()
                .getDisplayMetrics().density;
        for (int index = 0; index < pieces.size(); index++) {
            View piece = pieces.get(index);
            piece.animate().cancel();
            piece.setAlpha(0f);
            piece.setTranslationY(rise);
            piece.animate().alpha(1f).translationY(0f)
                    .setStartDelay(cascadeDelay(index))
                    .setDuration(CASCADE_DURATION_MS)
                    .setInterpolator(new DecelerateInterpolator())
                    .withEndAction(() -> {
                        piece.setAlpha(1f);
                        piece.setTranslationY(0f);
                    })
                    .start();
        }
    }

    /** Shared living loop: runs only attached and shown. */
    private abstract static class Living extends View {
        private final long loopMs;
        private final float restPhase;
        private ValueAnimator animator;
        private long lastInvalidateMs;
        float phase;

        Living(Context context, long loopMs, float restPhase) {
            super(context);
            this.loopMs = loopMs;
            this.restPhase = restPhase;
            this.phase = restPhase;
        }

        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            startLoop();
        }

        @Override protected void onDetachedFromWindow() {
            stopLoop();
            super.onDetachedFromWindow();
        }

        @Override protected void onVisibilityChanged(View changed,
                                                     int visibility) {
            super.onVisibilityChanged(changed, visibility);
            if (visibility == VISIBLE) startLoop();
            else stopLoop();
        }

        @Override protected void onWindowVisibilityChanged(int visibility) {
            super.onWindowVisibilityChanged(visibility);
            if (visibility == VISIBLE) startLoop();
            else stopLoop();
        }

        private void startLoop() {
            if (animator != null || !isAttachedToWindow() || !isShown()) {
                return;
            }
            if (reducedMotion(getContext())) {
                // Complete pose, perfectly still.
                phase = restPhase;
                invalidate();
                return;
            }
            animator = ValueAnimator.ofFloat(0f, 1f);
            animator.setDuration(loopMs);
            animator.setRepeatCount(ValueAnimator.INFINITE);
            animator.setInterpolator(new LinearInterpolator());
            animator.addUpdateListener(animation -> {
                if (!isShown()) {
                    stopLoop();
                    return;
                }
                phase = (float) animation.getAnimatedValue();
                // ~30 fps basta p/ pulso/brilho e metade dos
                // redraws dos badges (4 tiles = 4 loops a 60 fps
                // disputando com decodes e com o L). A fase é do
                // relógio do animador: sem salto, só menos frame.
                long now = android.os.SystemClock.uptimeMillis();
                if (now - lastInvalidateMs >= 33L) {
                    lastInvalidateMs = now;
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

        float density() {
            return getResources().getDisplayMetrics().density;
        }

        float dp(float value) {
            return value * density();
        }
    }

    /**
     * The one AO VIVO badge: home tile, home cards, channel-change
     * display and every other display share this exact piece.
     */
    static final class LiveBadge extends Living {
        private static int created;

        private final float textSizeSp;
        private final float horizontalPaddingDp;
        private final float verticalPaddingDp;
        private final float phaseOffset;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF pill = new RectF();
        private final Path clip = new Path();
        private LinearGradient glassShader;
        private float glassShaderHeight = -1f;

        LiveBadge(Context context, float textSizeSp,
                  float horizontalPaddingDp, float verticalPaddingDp) {
            // Rest phase mid-pulse: dot swollen, ring half grown --
            // the complete pose reduced motion freezes on.
            super(context, LIVE_LOOP_MS, 0.35f);
            this.textSizeSp = textSizeSp;
            this.horizontalPaddingDp = horizontalPaddingDp;
            this.verticalPaddingDp = verticalPaddingDp;
            this.phaseOffset = livePhaseOffset(created++);
            setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        private float textPx() {
            return textSizeSp * getResources()
                    .getDisplayMetrics().scaledDensity;
        }

        private float dotRadius() {
            return dp(2.8f) * textSizeSp / 11f;
        }

        private float ringMaxRadius() {
            return dotRadius() * 2.5f;
        }

        private Paint textPaint() {
            paint.reset();
            paint.setAntiAlias(true);
            paint.setTypeface(Typeface.create("sans-serif-medium",
                    Typeface.NORMAL));
            paint.setTextSize(textPx());
            paint.setLetterSpacing(0.06f);
            return paint;
        }

        @Override protected void onMeasure(int widthSpec, int heightSpec) {
            Paint text = textPaint();
            float textWidth = text.measureText("AO VIVO");
            Paint.FontMetrics metrics = text.getFontMetrics();
            float textHeight = metrics.descent - metrics.ascent;
            int width = Math.round(dp(horizontalPaddingDp) * 2
                    + ringMaxRadius() * 2 + dp(5) + textWidth);
            int height = Math.round(Math.max(
                    textHeight + dp(verticalPaddingDp) * 2,
                    ringMaxRadius() * 2 + dp(2)));
            setMeasuredDimension(resolveSize(width, widthSpec),
                    resolveSize(height, heightSpec));
        }

        @Override protected void onDraw(Canvas canvas) {
            float width = getWidth();
            float height = getHeight();
            float radius = height / 2f;
            float p = wrap(phase + phaseOffset);
            pill.set(0.5f, 0.5f, width - 0.5f, height - 0.5f);

            // Dark reddish glass with a fine official-gold thread.
            paint.reset();
            paint.setAntiAlias(true);
            // Shader em cache por altura: badge redesenha a
            // ~30 fps em cada tile, sem alocar gradiente/frame
            // (teto Fire Stick).
            if (glassShader == null
                    || glassShaderHeight != height) {
                glassShaderHeight = height;
                glassShader = new LinearGradient(0, 0, 0, height,
                        GLASS_TOP, GLASS_BOTTOM,
                        Shader.TileMode.CLAMP);
            }
            paint.setShader(glassShader);
            canvas.drawRoundRect(pill, radius, radius, paint);
            paint.setShader(null);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1f, dp(0.8f)));
            paint.setColor(PremiumIcons.GOLD);
            paint.setAlpha(140);
            canvas.drawRoundRect(pill, radius, radius, paint);
            paint.setAlpha(255);

            float dotX = dp(horizontalPaddingDp) + ringMaxRadius();
            float dotY = height / 2f;

            // Expanding ring, clipped to the pill so it never spills
            // over the picture the badge sits on.
            clip.reset();
            clip.addRoundRect(pill, radius, radius, Path.Direction.CW);
            canvas.save();
            canvas.clipPath(clip);
            float ring = liveRing(p);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1f, dp(1.1f)));
            paint.setColor(DOT);
            paint.setAlpha(Math.round(255 * liveRingAlpha(p)));
            canvas.drawCircle(dotX, dotY,
                    dotRadius() + (ringMaxRadius() - dotRadius()) * ring,
                    paint);
            canvas.restore();
            paint.setAlpha(255);

            // Pulsing dot with a soft halo of its own light.
            float dotR = dotRadius() * liveDotScale(p);
            paint.setStyle(Paint.Style.FILL);
            // Halo em dois círculos translúcidos: mesmo brilho,
            // sem RadialGradient novo por frame.
            paint.setShader(null);
            paint.setColor(DOT);
            paint.setAlpha(36);
            canvas.drawCircle(dotX, dotY, dotR * 2.2f, paint);
            paint.setAlpha(64);
            canvas.drawCircle(dotX, dotY, dotR * 1.55f, paint);
            paint.setAlpha(255);
            paint.setColor(DOT);
            canvas.drawCircle(dotX, dotY, dotR, paint);
            paint.setColor(0xFFFF8A7A);
            canvas.drawCircle(dotX - dotR * 0.3f, dotY - dotR * 0.3f,
                    dotR * 0.35f, paint);

            Paint text = textPaint();
            text.setColor(PremiumIcons.IVORY);
            Paint.FontMetrics metrics = text.getFontMetrics();
            float baseline = height / 2f
                    - (metrics.ascent + metrics.descent) / 2f;
            canvas.drawText("AO VIVO",
                    dotX + ringMaxRadius() + dp(5), baseline, text);
        }
    }

    /**
     * The Retomar call to action: deep-red gradient, gold thread,
     * breathing ivory/gold play disc with halo, shine sweeping the
     * pill. Blue focus border kept; the gold halo around the focused
     * item comes from HomeDesign.
     */
    static final class ResumeButton extends Living {
        private final String title;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private final RectF pill = new RectF();
        private final Path clip = new Path();
        private final Path triangle = new Path();

        ResumeButton(Context context, String title) {
            // Rest phase: disc at full breath, shine parked off the
            // pill -- the complete pose reduced motion freezes on.
            super(context, RESUME_LOOP_MS, 0.125f);
            this.title = title;
            setFocusable(true);
            setClickable(true);
            setContentDescription(title);
        }

        @Override protected void onFocusChanged(boolean focused,
                                                int direction,
                                                Rect previouslyFocused) {
            super.onFocusChanged(focused, direction, previouslyFocused);
            invalidate();
        }

        @Override public void setPressed(boolean pressed) {
            super.setPressed(pressed);
            invalidate();
        }

        private Paint textPaint() {
            paint.reset();
            paint.setAntiAlias(true);
            paint.setTypeface(Typeface.create("sans-serif-medium",
                    Typeface.NORMAL));
            paint.setTextSize(14f * getResources()
                    .getDisplayMetrics().scaledDensity);
            return paint;
        }

        @Override protected void onMeasure(int widthSpec, int heightSpec) {
            float textWidth = textPaint().measureText(title);
            int width = Math.round(dp(11) + dp(25) + dp(9)
                    + textWidth + dp(19));
            int height = Math.round(dp(40));
            setMeasuredDimension(resolveSize(width, widthSpec),
                    resolveSize(height, heightSpec));
        }

        @Override protected void onDraw(Canvas canvas) {
            float width = getWidth();
            float height = getHeight();
            float radius = height / 2f;
            boolean focused = isFocused();
            boolean pressed = isPressed();
            pill.set(0.5f, 0.5f, width - 0.5f, height - 0.5f);

            // Deep-red gradient body, brighter under focus/press.
            paint.reset();
            paint.setAntiAlias(true);
            paint.setShader(new LinearGradient(0, 0, width, height,
                    pressed || focused ? DesignSystem.LIVE : RESUME_TOP,
                    RESUME_BOTTOM, Shader.TileMode.CLAMP));
            canvas.drawRoundRect(pill, radius, radius, paint);
            paint.setShader(null);

            clip.reset();
            clip.addRoundRect(pill, radius, radius, Path.Direction.CW);
            canvas.save();
            canvas.clipPath(clip);

            // Shine sweeping the pill once per calm cycle.
            float shineAlpha = resumeShineAlpha(phase);
            if (shineAlpha > 0f) {
                float band = width * 0.45f;
                float x = resumeShine(phase) * (width + band) / 2f
                        + width / 2f - band / 2f;
                paint.setStyle(Paint.Style.FILL);
                paint.setShader(new LinearGradient(x, 0, x + band, 0,
                        new int[]{0x00FFFFFF,
                                (Math.round(70 * shineAlpha) << 24)
                                        | 0x00FFFFFF,
                                0x00FFFFFF},
                        new float[]{0f, 0.5f, 1f}, Shader.TileMode.CLAMP));
                canvas.drawRect(x, 0, x + band, height, paint);
                paint.setShader(null);
            }

            float discX = dp(11) + dp(12.5f);
            float discY = height / 2f;
            float breath = resumeHalo(phase);
            float discR = dp(12.5f) * (1f + 0.045f * breath);

            // Gold halo breathing around the disc.
            float haloR = discR * (1.75f + 0.25f * breath);
            int haloAlpha = Math.round(90 + 55 * breath);
            paint.setShader(new RadialGradient(discX, discY, haloR,
                    (haloAlpha << 24) | (PremiumIcons.GOLD & 0x00FFFFFF),
                    0x00000000, Shader.TileMode.CLAMP));
            canvas.drawCircle(discX, discY, haloR, paint);
            paint.setShader(null);
            canvas.restore();

            // Ivory disc, gold ring, deep-red play.
            paint.setStyle(Paint.Style.FILL);
            paint.setShader(new LinearGradient(discX - discR, discY - discR,
                    discX + discR, discY + discR,
                    0xFFFFFBF0, PremiumIcons.IVORY, Shader.TileMode.CLAMP));
            canvas.drawCircle(discX, discY, discR, paint);
            paint.setShader(null);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1f, dp(1.4f)));
            paint.setColor(PremiumIcons.GOLD_DEEP);
            canvas.drawCircle(discX, discY, discR - dp(0.7f), paint);

            float play = discR * 0.52f;
            triangle.reset();
            triangle.moveTo(discX - play * 0.55f, discY - play);
            triangle.lineTo(discX - play * 0.55f, discY + play);
            triangle.lineTo(discX + play * 0.95f, discY);
            triangle.close();
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(RESUME_BOTTOM);
            canvas.drawPath(triangle, paint);

            Paint text = textPaint();
            text.setColor(PremiumIcons.IVORY);
            Paint.FontMetrics metrics = text.getFontMetrics();
            float baseline = height / 2f
                    - (metrics.ascent + metrics.descent) / 2f;
            canvas.drawText(title, dp(11) + dp(25) + dp(9), baseline, text);

            // Gold thread inside; blue focus border outside it.
            paint.reset();
            paint.setAntiAlias(true);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(Math.max(1f, dp(1f)));
            paint.setColor(PremiumIcons.GOLD);
            paint.setAlpha(focused ? 220 : 150);
            RectF thread = new RectF(dp(2.5f), dp(2.5f),
                    width - dp(2.5f), height - dp(2.5f));
            canvas.drawRoundRect(thread, radius, radius, paint);
            paint.setAlpha(255);
            if (focused) {
                paint.setStrokeWidth(dp(2));
                paint.setColor(DesignSystem.FOCUS);
                RectF border = new RectF(dp(1), dp(1),
                        width - dp(1), height - dp(1));
                canvas.drawRoundRect(border, radius, radius, paint);
            }
        }
    }
}
