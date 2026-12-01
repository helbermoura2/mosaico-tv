package br.com.mosaicotv;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.ComposeShader;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.view.View;
import android.view.animation.LinearInterpolator;

final class MosaicLogo extends View {
    static final int LOOP_MS = 4000;
    private static final int SIZE = 627;
    private static final float BRIGHTNESS = 1f;
    private static final int PARTICLE_COUNT = 16;

    private final boolean introduction;
    private final Bitmap artwork;
    private final RectF bounds = new RectF(0, 0, SIZE, SIZE);
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private final Shader seed = glow(166, 153, 55, 0xC5FFD793);
    private final Shader aura = glow(314, 306, 240, 0x8AFFB85D);
    private final LinearGradient beam = streak(40, .58f);
    private final LinearGradient shimmer = streak(26, .22f);
    private final Shader symbolSweep;
    private final Shader textSweep;
    private final Matrix position = new Matrix();
    private final ValueAnimator animator = ValueAnimator.ofFloat(0, 1);
    private float phase;
    private boolean inspecting;

    MosaicLogo(Context context, boolean introduction) {
        super(context);
        this.introduction = introduction;
        setContentDescription("Mosaico TV");
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = 2;
        artwork = BitmapFactory.decodeResource(getResources(), R.drawable.logo_dourado, options);
        symbolSweep = masked(beam, R.drawable.logo_mascara_simbolo);
        textSweep = masked(shimmer, R.drawable.logo_mascara_texto);
        animator.setDuration(LOOP_MS);
        animator.setInterpolator(new LinearInterpolator());
        animator.setRepeatCount(introduction ? 0 : ValueAnimator.INFINITE);
        animator.addUpdateListener(value -> {
            phase = (float) value.getAnimatedValue();
            invalidate();
        });
    }

    private Shader masked(Shader light, int resource) {
        Bitmap mask = BitmapFactory.decodeResource(getResources(), resource);
        Shader silhouette = new BitmapShader(mask, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
        return new ComposeShader(light, silhouette, PorterDuff.Mode.DST_IN);
    }

    @Override public void onVisibilityAggregated(boolean visible) {
        super.onVisibilityAggregated(visible);
        if (animator == null || inspecting) return;
        if (visible && (android.os.Build.VERSION.SDK_INT < 26 || ValueAnimator.areAnimatorsEnabled())) {
            if (animator.isPaused()) animator.resume();
            else if (!animator.isStarted()) animator.start();
        } else if (animator.isStarted()) {
            animator.pause();
        }
    }

    @Override protected void onDetachedFromWindow() {
        animator.cancel();
        super.onDetachedFromWindow();
    }

    // Passing 0, 1000, 2000, 3000 or 4000 lets a host inspect any beat.
    void inspectFrame(int milliseconds) {
        inspecting = true;
        animator.cancel();
        phase = Math.floorMod(milliseconds, LOOP_MS) / (float) LOOP_MS;
        invalidate();
    }

    @Override protected void onDraw(Canvas canvas) {
        float size = Math.min(getWidth(), getHeight());
        canvas.save();
        canvas.translate((getWidth() - size) / 2f, (getHeight() - size) / 2f);
        canvas.scale(size / SIZE, size / SIZE);
        float time = phase == 1f ? 0f : phase * 4f;
        paint.setShader(null);
        paint.setAlpha(255);
        canvas.drawBitmap(artwork, null, bounds, paint);
        overlay(canvas, seed, pulse(time, 0, 1.15f), 180);
        overlay(canvas, aura, pulse(time, 1.75f, 4), 96);
        sweep(canvas, beam, symbolSweep, time, .8f, 2.14f, 235);
        sweep(canvas, shimmer, textSweep, time, 2f, 3.1f, 225);
        particles(canvas, time);
        canvas.restore();
    }

    private void sweep(Canvas canvas, Shader light, Shader masked, float t, float start, float end, int alpha) {
        float progress = Math.max(0, Math.min(1, (t - start) / (end - start)));
        if (progress == 0 || progress == 1) return;
        float eased = progress * progress * (3 - 2 * progress);
        position.setTranslate(-240 + 1040 * eased, 0);
        light.setLocalMatrix(position);
        overlay(canvas, masked, pulse(t, start, end), alpha);
    }

    private void particles(Canvas canvas, float time) {
        paint.setShader(null);
        for (int i = 0; i < PARTICLE_COUNT; i++) {
            double angle = i * 2.399963 + time * Math.PI / 2;
            double orbit = i * 2.399963;
            float x = 314 + (float) Math.cos(orbit) * (221 + i % 4 * 11)
                    + (float) Math.cos(angle) * 9;
            float y = 314 + (float) Math.sin(orbit) * (212 + i % 5 * 9)
                    + (float) Math.sin(angle) * 11;
            int alpha = Math.round((float) ((.55 + .45 * Math.sin(angle)) *
                    (31 + 68 * pulse(time, .55f, 4)) * BRIGHTNESS));
            paint.setColor(0xFFFFCD83);
            paint.setAlpha(Math.min(255, alpha));
            canvas.drawCircle(x, y, 1.1f + (i % 4) * .36f, paint);
        }
    }

    private void overlay(Canvas canvas, Shader shader, float amount, int alpha) {
        if (amount <= 0) return;
        paint.setShader(shader);
        paint.setAlpha(Math.min(255, Math.round(amount * alpha * BRIGHTNESS)));
        canvas.drawRect(bounds, paint);
    }

    private static float pulse(float time, float start, float end) {
        if (time <= start || time >= end) return 0;
        double sine = Math.sin(Math.PI * (time - start) / (end - start));
        return (float) (sine * sine);
    }

    private static Shader glow(float x, float y, float radius, int color) {
        return new RadialGradient(x, y, radius, color, 0x00FFCB80, Shader.TileMode.CLAMP);
    }

    private static LinearGradient streak(float width, float diagonal) {
        return new LinearGradient(-width, 314 - width * diagonal, width, 314 + width * diagonal,
                new int[]{0x00FFCB80, 0xFFFFF3CB, 0x00FFCB80}, null, Shader.TileMode.CLAMP);
    }
}
