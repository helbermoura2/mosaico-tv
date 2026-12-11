package br.com.mosaicotv;

import android.content.Context;
import android.os.Handler;
import android.util.Log;

import androidx.annotation.OptIn;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.VideoSize;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;

import java.util.function.Consumer;

final class LivePlayback implements Player.Listener {
    // Some official HLS endpoints (e.g. SIC Notícias / Impresa) only serve
    // TV devices outside their home country: the default ExoPlayer
    // User-Agent gets HTTP 403, an Android TV User-Agent gets the stream.
    // This app only runs on Android TV, so identifying as one is accurate.
    static final String TV_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 11; Android TV) AppleWebKit/537.36"
                    + " (KHTML, like Gecko) Chrome/120.0.6099.43 Safari/537.36";
    private static final int MAX_BUFFER_MS = 25_000;
    private static final int STABLE_MS = 30_000;
    private static final int[] RETRY_MS = {1_000, 2_000, 5_000, 10_000};

    private final ExoPlayer player;
    private final MediaItem media;
    private final Handler handler;
    private final Consumer<String> showStatus;
    private final Consumer<VideoSize> showVideoSize;
    private final Runnable retry = this::connect;
    private final Runnable bufferTimeout = () -> reconnect("buffer_timeout");
    private final Runnable resetAttempts = () -> attempts = 0;
    private int attempts;
    private boolean failed;
    private boolean retryScheduled;

    /** Every native (HLS/DASH/IPTV) player goes through here so all of
     * them send the TV User-Agent. YouTube playback is separate and
     * untouched. */
    @OptIn(markerClass = UnstableApi.class)
    static ExoPlayer buildPlayer(Context context) {
        DefaultHttpDataSource.Factory http = new DefaultHttpDataSource.Factory()
                .setUserAgent(TV_USER_AGENT)
                .setAllowCrossProtocolRedirects(true);
        return new ExoPlayer.Builder(context)
                .setMediaSourceFactory(new DefaultMediaSourceFactory(http))
                .build();
    }

    LivePlayback(ExoPlayer player, String url, Consumer<String> showStatus,
                 Consumer<VideoSize> showVideoSize) {
        this.player = player;
        media = MediaItem.fromUri(url);
        handler = new Handler(player.getApplicationLooper());
        this.showStatus = showStatus;
        this.showVideoSize = showVideoSize;
        player.addListener(this);
    }

    void start() {
        showStatus.accept("Carregando…");
        connect();
    }

    private void connect() {
        retryScheduled = false;
        handler.removeCallbacks(bufferTimeout);
        if (player.getPlaybackState() != Player.STATE_IDLE) player.stop();
        player.setMediaItem(media);
        player.prepare();
        player.play();
    }

    @Override public void onVideoSizeChanged(VideoSize size) {
        showVideoSize.accept(size);
    }

    @Override public void onPlaybackStateChanged(int state) {
        handler.removeCallbacks(bufferTimeout);
        if (failed) return;
        if (state == Player.STATE_BUFFERING) {
            showStatus.accept(attempts == 0 ? "Carregando…" : "Reconectando…");
            handler.postDelayed(bufferTimeout, MAX_BUFFER_MS);
        } else if (state == Player.STATE_READY) {
            showStatus.accept("");
        } else if (state == Player.STATE_ENDED) {
            reconnect("stream_ended");
        }
    }

    @Override public void onIsPlayingChanged(boolean playing) {
        handler.removeCallbacks(resetAttempts);
        if (playing && attempts > 0) handler.postDelayed(resetAttempts, STABLE_MS);
    }

    @Override public void onPlayerError(PlaybackException error) {
        String code = error.getErrorCodeName();
        switch (error.errorCode) {
            case PlaybackException.ERROR_CODE_IO_UNSPECIFIED:
            case PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_FAILED:
            case PlaybackException.ERROR_CODE_IO_NETWORK_CONNECTION_TIMEOUT:
            case PlaybackException.ERROR_CODE_IO_BAD_HTTP_STATUS:
            case PlaybackException.ERROR_CODE_BEHIND_LIVE_WINDOW:
            case PlaybackException.ERROR_CODE_TIMEOUT:
                reconnect(code);
                break;
            default:
                stopAfterFailure(code);
        }
    }

    private void reconnect(String reason) {
        if (failed || retryScheduled) return;
        handler.removeCallbacks(bufferTimeout);
        handler.removeCallbacks(resetAttempts);
        if (attempts == RETRY_MS.length) {
            stopAfterFailure(reason);
            return;
        }
        int delay = RETRY_MS[attempts++];
        showStatus.accept("Reconectando…");
        Log.d("MosaicoPlayback", "Nova tentativa " + attempts + " (" + reason + ")");
        retryScheduled = true;
        handler.postDelayed(retry, delay);
    }

    private void stopAfterFailure(String reason) {
        failed = true;
        handler.removeCallbacksAndMessages(null);
        if (player.getPlaybackState() != Player.STATE_IDLE) player.stop();
        Log.w("MosaicoPlayback", "Reprodução interrompida (" + reason + ")");
        showStatus.accept("Canal indisponível. Pressione OK para tentar de novo.");
    }

    boolean failed() {
        return failed;
    }

    void close() {
        handler.removeCallbacksAndMessages(null);
        player.removeListener(this);
        player.release();
    }
}
