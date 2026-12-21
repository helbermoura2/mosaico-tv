package br.com.mosaicotv;

import android.animation.Animator;
import android.animation.AnimatorListenerAdapter;
import android.animation.AnimatorSet;
import android.animation.ObjectAnimator;
import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Color;
import android.view.Gravity;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;

/**
 * Abertura do Mosaico: logo oficial dourado transparente animado
 * nativamente sobre preto OLED puro (#000000), numa cor só.
 *
 * Antes era um vídeo do logo com fundo cinza-azulado
 * gravado, exibido como retângulo claro sobre o preto da abertura —
 * dois pretos na tela (vídeo do Helber na beta144). Sem vídeo, sem
 * retângulo: só o logo oficial vivo (fade, escala e respiro) sobre
 * o preto puro.
 */
final class MosaicLogo extends FrameLayout {
    private AnimatorSet animation;

    MosaicLogo(Context context, boolean loop, Runnable onFinished) {
        super(context);
        setContentDescription("Mosaico TV");
        setBackgroundColor(Color.BLACK);

        ImageView logo = new ImageView(context);
        logo.setImageResource(R.drawable.logo_dourado_transparente);
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        logo.setBackgroundColor(Color.TRANSPARENT);
        addView(logo, new LayoutParams(-1, -1, Gravity.CENTER));

        logo.setAlpha(0f);
        logo.setScaleX(0.92f);
        logo.setScaleY(0.92f);

        ObjectAnimator fade = ObjectAnimator.ofFloat(logo, "alpha", 0f, 1f);
        fade.setDuration(700);
        ObjectAnimator growX = ObjectAnimator.ofFloat(logo, "scaleX", 0.92f, 1f);
        growX.setDuration(1600);
        ObjectAnimator growY = ObjectAnimator.ofFloat(logo, "scaleY", 0.92f, 1f);
        growY.setDuration(1600);
        // Respiro contínuo enquanto está na tela: nunca parado.
        ObjectAnimator breathe = ObjectAnimator.ofFloat(
                logo, "scaleX", 1f, 1.015f, 1f);
        breathe.setDuration(1800);
        breathe.setStartDelay(1600);
        ObjectAnimator breatheY = ObjectAnimator.ofFloat(
                logo, "scaleY", 1f, 1.015f, 1f);
        breatheY.setDuration(1800);
        breatheY.setStartDelay(1600);
        if (loop) {
            breathe.setRepeatCount(ValueAnimator.INFINITE);
            breatheY.setRepeatCount(ValueAnimator.INFINITE);
        }

        animation = new AnimatorSet();
        animation.setInterpolator(new DecelerateInterpolator());
        animation.playTogether(fade, growX, growY, breathe, breatheY);
        if (onFinished != null && !loop) {
            animation.addListener(new AnimatorListenerAdapter() {
                @Override public void onAnimationEnd(Animator animator) {
                    onFinished.run();
                }
            });
        }
        post(() -> {
            if (animation != null) animation.start();
        });
    }

    @Override protected void onDetachedFromWindow() {
        if (animation != null) {
            animation.removeAllListeners();
            animation.cancel();
            animation = null;
        }
        super.onDetachedFromWindow();
    }
}
