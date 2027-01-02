package br.com.mosaicotv;

import android.content.Context;
import android.os.Handler;
import android.util.Log;

import androidx.annotation.OptIn;
import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.Tracks;
import androidx.media3.common.VideoSize;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.datasource.DefaultHttpDataSource;
import androidx.media3.exoplayer.DefaultRenderersFactory;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory;

import io.github.anilbeesetti.nextlib.media3ext.ffdecoder.NextRenderersFactory;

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
    private final String url;
    private boolean closed;
    private static final java.util.concurrent.ExecutorService LIVE_LOOKUP =
            java.util.concurrent.Executors.newFixedThreadPool(2);
    private final Handler handler;
    private final Consumer<String> showStatus;
    private final Consumer<VideoSize> showVideoSize;
    private final Consumer<String> showStreamInfo;
    private final Runnable retry = this::connect;
    private final Runnable bufferTimeout = () -> reconnect("buffer_timeout");
    private final Runnable resetAttempts = () -> attempts = 0;
    private int attempts;
    private boolean failed;
    private boolean retryScheduled;

    /** Every native (HLS/DASH/IPTV) player goes through here so all of
     * them send the TV User-Agent and share the same decoders.
     * YouTube playback is separate and untouched.
     *
     * Decoders: the TV's own (MediaCodec) stay primary, including
     * Dolby/DTS passthrough when the HDMI chain accepts it. The
     * bundled FFmpeg extension (NextLib) runs in
     * EXTENSION_RENDERER_MODE_ON, i.e. after the platform renderers,
     * and covers what the TV cannot decode: AC-3, E-AC-3, DTS, MP2,
     * TrueHD, FLAC, Opus and friends on audio; H.264, H.265/HEVC,
     * VP9 and MPEG-2 in software on video. Software video is a
     * fallback for channels the TV has no decoder for — HEVC 4K in
     * software is beyond a typical TV SoC, hardware remains the
     * normal path. Decoder fallback is on so a hardware decoder
     * that fails to initialise also lands on FFmpeg instead of an
     * error. Preferred audio language is Portuguese; a manual track
     * choice in the player menu overrides it. */
    @OptIn(markerClass = UnstableApi.class)
    static ExoPlayer buildPlayer(Context context) {
        DefaultHttpDataSource.Factory http = new DefaultHttpDataSource.Factory()
                .setUserAgent(TV_USER_AGENT)
                .setAllowCrossProtocolRedirects(true);
        NextRenderersFactory renderers = new NextRenderersFactory(context);
        renderers.setExtensionRendererMode(
                DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON);
        renderers.setEnableDecoderFallback(true);
        ExoPlayer player = new ExoPlayer.Builder(context)
                .setRenderersFactory(renderers)
                .setMediaSourceFactory(new DefaultMediaSourceFactory(http))
                .build();
        player.setTrackSelectionParameters(player.getTrackSelectionParameters()
                .buildUpon().setPreferredAudioLanguages("pt", "por").build());
        return player;
    }

    LivePlayback(ExoPlayer player, String url, Consumer<String> showStatus,
                 Consumer<VideoSize> showVideoSize) {
        this(player, url, showStatus, showVideoSize, null);
    }

    LivePlayback(ExoPlayer player, String url, Consumer<String> showStatus,
                 Consumer<VideoSize> showVideoSize, Consumer<String> showStreamInfo) {
        this.player = player;
        this.url = url;
        handler = new Handler(player.getApplicationLooper());
        this.showStatus = showStatus;
        this.showVideoSize = showVideoSize;
        this.showStreamInfo = showStreamInfo;
        player.addListener(this);
    }

    /** Identification of what is playing (resolution badge, codecs),
     * refreshed whenever the track selection changes — including HLS
     * adaptive variant switches. Audio support is judged over every
     * audio track, not the selected one, so a muted mosaic tile does
     * not raise a false "unsupported" warning. */
    @OptIn(markerClass = UnstableApi.class)
    @Override public void onTracksChanged(Tracks tracks) {
        if (showStreamInfo == null) return;
        Format video = player.getVideoFormat();
        // Selo = resolução real do SINAL (maior variante
        // suportada), não a do decode: no mosaico o decode é
        // limitado a 720p/tile e o selo não pode mentir HD
        // num sinal Full HD/4K.
        Format signalVideo = null;
        Format audio = null;
        Format firstAudio = null;
        boolean hasAudio = false;
        boolean audioSupported = false;
        for (Tracks.Group group : tracks.getGroups()) {
            if (group.getType() == C.TRACK_TYPE_VIDEO) {
                for (int i = 0; i < group.length; i++) {
                    Format format = group.getTrackFormat(i);
                    if (video == null && group.isTrackSelected(i)) {
                        video = format;
                    }
                    if (group.isTrackSupported(i)
                            && format.width > 0
                            && format.height > 0
                            && (signalVideo == null
                                    || (long) format.width
                                                    * format.height
                                            > (long) signalVideo.width
                                                    * signalVideo.height)) {
                        signalVideo = format;
                    }
                }
            } else if (group.getType() == C.TRACK_TYPE_AUDIO) {
                for (int i = 0; i < group.length; i++) {
                    hasAudio = true;
                    if (firstAudio == null) firstAudio = group.getTrackFormat(i);
                    if (group.isTrackSupported(i)) audioSupported = true;
                    if (group.isTrackSelected(i)) audio = group.getTrackFormat(i);
                }
            }
        }
        Format shownAudio = audio != null ? audio : firstAudio;
        Format shownVideo = signalVideo != null
                ? signalVideo : video;
        showStreamInfo.accept(StreamInfo.describe(
                shownVideo == null ? 0 : shownVideo.width,
                shownVideo == null ? 0 : shownVideo.height,
                shownVideo == null ? null
                        : shownVideo.sampleMimeType,
                shownAudio == null ? null : shownAudio.sampleMimeType,
                shownAudio == null ? 0 : shownAudio.channelCount,
                shownAudio == null ? null : shownAudio.language,
                hasAudio, audioSupported));
    }

    void start() {
        showStatus.accept("Carregando…");
        connect();
    }

    private void connect() {
        retryScheduled = false;
        handler.removeCallbacks(bufferTimeout);
        if (player.getPlaybackState() != Player.STATE_IDLE) player.stop();
        if (KickLive.GAULES.equals(url)) {
            LIVE_LOOKUP.execute(() -> {
                try {
                    String stream = KickLive.gaulesStream();
                    handler.post(() -> {
                        if (closed || failed) return;
                        if (stream == null) {
                            failed = true;
                            showStatus.accept("Gaules fora do ar. Pressione OK para conferir de novo.");
                            return;
                        }
                        prepare(new MediaItem.Builder().setUri(stream)
                                .setMimeType(MimeTypes.APPLICATION_M3U8).build());
                    });
                } catch (java.io.IOException error) {
                    handler.post(() -> {
                        if (!closed) reconnect("kick_lookup_failed");
                    });
                }
            });
            return;
        }
        if (!IolLive.isIol(url)) { /* beta229/30: canal nativo generico (SIC/RTP etc.) — sem este prepare() a quadra ficava em Carregando infinito; so Kick/IOL preparavam (CNN PT tocava, as outras nao). */ prepare(new MediaItem.Builder().setUri(url).build()); return; } if (IolLive.isIol(url)) { LIVE_LOOKUP.execute(() -> { String stream = null; try { stream = IolLive.streamUrl(url, attempts); } catch (Exception ignored) {} String target = stream; handler.post(() -> { if (closed || failed) return; if (target == null) { reconnect("iol_token_failed"); return; } prepare(new MediaItem.Builder().setUri(target).setMimeType(MimeTypes.APPLICATION_M3U8).build()); }); }); return; }
    }

    private void prepare(MediaItem media) {
        player.setMediaItem(media);
        player.prepare();
        player.play();
    }

    @Override public void onVideoSizeChanged(VideoSize size) {
        showVideoSize.accept(size);
        onTracksChanged(player.getCurrentTracks());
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

    @Override public void onRenderedFirstFrame() { if (!failed) showStatus.accept(""); } /* overlay limpo no primeiro quadro */      @Override public void onIsPlayingChanged(boolean playing) {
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
                if (IolLive.isIol(url)) reconnect(code); else stopAfterFailure(code);
        }
    }

    private void reconnect(String reason) {
        if (failed || retryScheduled) return;
        handler.removeCallbacks(bufferTimeout);
        handler.removeCallbacks(resetAttempts);
        if (attempts == RETRY_MS.length && !IolLive.isIol(url)) {
            stopAfterFailure(reason);
            return;
        }
        int delay = RETRY_MS[Math.min(attempts, RETRY_MS.length - 1)]; attempts++;
        showStatus.accept("Reconectando…");
        Log.d("MosaicoPlayback", "Nova tentativa " + attempts + " (" + reason + ")");
        retryScheduled = true;
        handler.postDelayed(retry, delay);
    }

    private Runnable terminalFailure;

    void onTerminalFailure(Runnable callback) {
        terminalFailure = callback;
    }

    private void stopAfterFailure(String reason) {
        if (closed || failed) return;
        failed = true;
        handler.removeCallbacksAndMessages(null);
        if (player.getPlaybackState() != Player.STATE_IDLE) player.stop();
        Log.w("MosaicoPlayback", "Reprodução interrompida (" + reason + ")");
        showStatus.accept("Canal indisponível. Pressione OK para tentar de novo.");
        // close() cancela a troca se o usuário já tiver mudado de canal.
        if (terminalFailure != null) handler.post(terminalFailure);
    }

    boolean failed() {
        return failed;
    }

    void close() {
        closed = true;
        handler.removeCallbacksAndMessages(null);
        player.removeListener(this);
        try {
            player.stop();
            player.clearMediaItems();
            player.clearVideoSurface();
        } catch (Exception ignored) {
            // Release abaixo é a garantia final.
        }
        player.release();
    }
}
