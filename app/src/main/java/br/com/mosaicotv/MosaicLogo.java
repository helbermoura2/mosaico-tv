package br.com.mosaicotv;

import android.content.Context;
import android.net.Uri;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.VideoView;

final class MosaicLogo extends FrameLayout {
    private final VideoView video;

    MosaicLogo(Context context, boolean loop, Runnable onFinished) {
        super(context);
        setContentDescription("Mosaico TV");
        ImageView poster = new ImageView(context);
        poster.setImageResource(R.drawable.logo_dourado_transparente);
        poster.setScaleType(ImageView.ScaleType.FIT_CENTER);
        addView(poster, new LayoutParams(-1, -1, Gravity.CENTER));

        video = new VideoView(context);
        video.setFocusable(false);
        video.setFocusableInTouchMode(false);
        addView(video, new LayoutParams(-2, -2, Gravity.CENTER));
        video.setOnPreparedListener(player -> {
            player.setLooping(loop);
            player.setVolume(0f, 0f);
            if (isShown() && getWindowVisibility() == VISIBLE) video.start();
        });
        video.setOnErrorListener((player, what, extra) -> {
            video.setVisibility(GONE);
            if (onFinished != null) onFinished.run();
            return true;
        });
        if (onFinished != null) video.setOnCompletionListener(player -> onFinished.run());
        video.setVideoURI(Uri.parse("android.resource://" + context.getPackageName() + "/" + R.raw.logo_animado));
    }

    @Override public void onVisibilityAggregated(boolean visible) {
        super.onVisibilityAggregated(visible);
        if (video == null || video.getVisibility() != VISIBLE) return;
        if (visible) video.start();
        else video.pause();
    }

    @Override protected void onDetachedFromWindow() {
        video.stopPlayback();
        super.onDetachedFromWindow();
    }
}
