package br.com.mosaicotv;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.SurfaceView;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.VideoSize;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.datasource.HttpDataSource;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Live oficial do YouTube na quadra/tela cheia do Mosaico sem
 * página e sem propaganda (beta220, troca YouTube -> Cobalt):
 * a live é resolvida em Java como visitante
 * ({@link YouTubeVisitorResolver}, disciplina beta138/150/198:
 * cache compartilhado, freio anti-robô fixo de 10 min,
 * espaçamento global, cabeça da live) e o manifesto HLS da
 * mesma live toca no Media3 do próprio host, com teto da
 * superfície (quadra do mosaico 720p30, tela cheia sem teto
 * do Mosaico). Sem NativeVideo, sem ponte SABR: anti-robô/
 * login falha rápido para o host, que cai no HLS/DASH
 * aprovado, espera o freio com o motivo na tela ou, só em
 * tela cheia sem reserva, abre o Cobalt embutido direto na
 * live como emergência. Nunca player oficial, nunca tela
 * morta: erro transitório renova com resolução fresca
 * nascendo na cabeça da live, sem teto de tentativas.
 */
final class YouTubeHlsPlayer implements InternalYouTubePlayer {
    interface Listener {
        void onFailed(String reason);
        default void onRetrying(String reason, long delayMs) {}
        default void onVideoSize(int width, int height) {}
        default void onPlaying() {}
    }

    private static final ExecutorService RESOLVER =
            Executors.newSingleThreadExecutor();

    private final Activity activity;
    private final String videoId;
    private final Listener listener;
    private final FrameLayout view;
    private final SurfaceView surface;
    private final TextView status;
    private final Handler main = new Handler(Looper.getMainLooper());
    private ExoPlayer player;
    private AudioFocusRequest audioFocusRequest;
    private int maxHeight;
    private boolean previewMuted;
    private boolean audible = true;
    private boolean started;
    private boolean closed;
    private boolean failed;
    private boolean wasPlaying;
    private boolean frameTold;
    private boolean awaitingFrame;
    private boolean retryScheduled;
    private boolean resolving;
    private int attempts;
    private int generation;
    private int videoWidth;
    private int videoHeight;

    YouTubeHlsPlayer(Activity activity, String videoId,
                     int maxHeight, boolean previewMuted,
                     Listener listener) {
        this.activity = activity;
        this.videoId = videoId;
        this.maxHeight = maxHeight;
        this.previewMuted = previewMuted;
        this.listener = listener;
        loadResolverState(activity);
        view = new FrameLayout(activity);
        view.setBackgroundColor(Color.BLACK);
        view.setFocusable(false);
        view.setKeepScreenOn(true);
        surface = new SurfaceView(activity);
        view.addView(surface, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
                Gravity.CENTER));
        view.addOnLayoutChangeListener(
                (v, l, t, r, b, ol, ot, or, ob) -> fitSurface());
        status = new TextView(activity);
        status.setText("Carregando…");
        status.setTextColor(Color.WHITE);
        status.setTextSize(18);
        status.setGravity(Gravity.CENTER);
        status.setPadding(48, 24, 48, 24);
        view.addView(status, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
    }

    private static void loadResolverState(Activity activity) {
        SharedPreferences prefs = activity.getSharedPreferences(
                "mosaico", Context.MODE_PRIVATE);
        YouTubeVisitorResolver.initState(
                prefs.getString(
                        YouTubeVisitorResolver.PREF_VISITOR, ""),
                prefs.getLong(
                        YouTubeVisitorResolver.PREF_VISITOR_AT, 0),
                prefs.getLong(
                        YouTubeVisitorResolver.PREF_BOT_AT, 0),
                prefs.getLong(
                        YouTubeVisitorResolver.PREF_BOT_WAIT, 0),
                prefs.getInt(
                        YouTubeVisitorResolver.PREF_BOT_PASSED, 0));
        YouTubeVisitorResolver.initCache(prefs.getString(
                YouTubeVisitorResolver.PREF_CACHE, ""));
    }

    private void saveResolverState() {
        activity.getSharedPreferences("mosaico",
                        Context.MODE_PRIVATE)
                .edit()
                .putString(YouTubeVisitorResolver.PREF_VISITOR,
                        YouTubeVisitorResolver.visitorId())
                .putLong(YouTubeVisitorResolver.PREF_VISITOR_AT,
                        YouTubeVisitorResolver.visitorAt())
                .putLong(YouTubeVisitorResolver.PREF_BOT_AT,
                        YouTubeVisitorResolver.botAt())
                .putLong(YouTubeVisitorResolver.PREF_BOT_WAIT,
                        YouTubeVisitorResolver.botWait())
                .putInt(YouTubeVisitorResolver.PREF_BOT_PASSED,
                        YouTubeVisitorResolver.botPassed())
                .putString(YouTubeVisitorResolver.PREF_CACHE,
                        YouTubeVisitorResolver.cacheToJson())
                .apply();
    }

    String videoId() { return videoId; }
    boolean failed() { return failed; }
    boolean previewMode() { return previewMuted; }

    void setPreviewMode(boolean preview) {
        previewMuted = preview;
        applyVolumeAndFocus();
    }

    void setAudible(boolean audible) {
        this.audible = audible;
        applyVolumeAndFocus();
    }

    /** Sobe/desce o teto no mesmo player, sem recarregar. */
    void upgrade(int maxHeight) {
        if (closed || this.maxHeight == maxHeight) return;
        this.maxHeight = maxHeight;
        applyCaps();
    }

    @Override public View view() { return view; }

    @Override public void start() {
        if (closed || started) return;
        started = true;
        resolve(false, false);
    }

    static int capWidthForHeight(int maxHeight) {
        return Math.max(320, maxHeight * 16 / 9);
    }

    private void applyCaps() {
        if (player == null) return;
        int cap = YouTubeChannelRoute
                .heightCapOnAttempt(maxHeight, attempts);
        player.setTrackSelectionParameters(
                player.getTrackSelectionParameters().buildUpon()
                        .setMaxVideoSize(capWidthForHeight(cap), cap)
                        .setMaxVideoFrameRate(
                                YouTubeChannelRoute
                                        .fpsCapForHeight(cap))
                        .build());
    }

    private void applyVolumeAndFocus() {
        boolean sound = audible && !previewMuted;
        if (player != null) player.setVolume(sound ? 1f : 0f);
        AudioManager audio = (AudioManager) activity
                .getSystemService(Context.AUDIO_SERVICE);
        if (audio == null) return;
        if (YouTubeChannelRoute.audioFocusFor(audible,
                previewMuted)) {
            if (audioFocusRequest == null) {
                audioFocusRequest = new AudioFocusRequest
                        .Builder(AudioManager.AUDIOFOCUS_GAIN)
                        .setAudioAttributes(
                                new AudioAttributes.Builder()
                                        .setUsage(AudioAttributes
                                                .USAGE_MEDIA)
                                        .setContentType(
                                                AudioAttributes
                                                        .CONTENT_TYPE_MOVIE)
                                        .build())
                        .setOnAudioFocusChangeListener(
                                change -> {
                                    if (change == AudioManager
                                            .AUDIOFOCUS_GAIN
                                            && player != null
                                            && !closed) {
                                        player.play();
                                    }
                                })
                        .build();
            }
            audio.requestAudioFocus(audioFocusRequest);
        } else if (audioFocusRequest != null) {
            audio.abandonAudioFocusRequest(audioFocusRequest);
        }
    }

    private void fitSurface() {
        int width = view.getWidth();
        int height = view.getHeight();
        if (width <= 0 || height <= 0
                || videoWidth <= 0 || videoHeight <= 0) return;
        float scale = Math.min((float) width / videoWidth,
                (float) height / videoHeight);
        int fittedWidth = Math.max(1,
                Math.round(videoWidth * scale));
        int fittedHeight = Math.max(1,
                Math.round(videoHeight * scale));
        FrameLayout.LayoutParams params =
                (FrameLayout.LayoutParams)
                        surface.getLayoutParams();
        if (params.width != fittedWidth
                || params.height != fittedHeight) {
            params.width = fittedWidth;
            params.height = fittedHeight;
            params.gravity = Gravity.CENTER;
            surface.setLayoutParams(params);
        }
    }

    private void resolve(boolean fresh,
                         boolean addressesRefused) {
        if (closed || failed || resolving) return;
        resolving = true;
        int gen = generation;
        if (!wasPlaying) {
            status.setText(attempts > 0
                    ? "Reconectando…"
                    : "Carregando…");
            status.bringToFront();
        }
        RESOLVER.execute(() -> {
            if (closed || gen != generation) {
                main.post(() -> resolving = false);
                return;
            }
            try {
                YouTubeVisitorResolver.Resolved resolved =
                        YouTubeVisitorResolver.resolve(videoId,
                                fresh, addressesRefused,
                                wasPlaying);
                saveResolverState();
                String hls = resolved.hls == null
                        ? "" : resolved.hls;
                main.post(() -> {
                    resolving = false;
                    if (closed || gen != generation) return;
                    if (hls.isEmpty()) {
                        retryOrFail("sem manifesto HLS");
                        return;
                    }
                    playHls(hls, gen);
                });
            } catch (YouTubeVisitorResolver.BotCheck bot) {
                saveResolverState();
                main.post(() -> {
                    resolving = false;
                    if (!closed && gen == generation)
                        fail("bot-check");
                });
            } catch (YouTubeVisitorResolver.Playability refused) {
                saveResolverState();
                main.post(() -> {
                    resolving = false;
                    if (closed || gen != generation) return;
                    if (refused.botCheck()) {
                        fail("bot-check");
                    } else if (refused.loginRequired()) {
                        fail("login-required");
                    } else {
                        status.setText(refused.getMessage());
                        status.bringToFront();
                        fail(refused.status);
                    }
                });
            } catch (YouTubeVisitorResolver.LiveEnded ended) {
                saveResolverState();
                main.post(() -> {
                    resolving = false;
                    if (!closed && gen == generation)
                        fail(ended.getMessage());
                });
            } catch (Exception e) {
                saveResolverState();
                main.post(() -> {
                    resolving = false;
                    if (!closed && gen == generation)
                        retryOrFail(String.valueOf(
                                e.getMessage()));
                });
            }
        });
    }

    private void playHls(String hls, int gen) {
        if (player == null) {
            player = LivePlayback.buildPlayer(activity);
            player.setVideoSurfaceView(surface);
            player.addListener(new Player.Listener() {
                @Override public void onRenderedFirstFrame() {
                    if (closed) return;
                    awaitingFrame = false;
                    if (!frameTold) {
                        frameTold = true;
                        wasPlaying = true;
                        attempts = 0;
                        status.setText("");
                        listener.onPlaying();
                    }
                }

                @Override public void onVideoSizeChanged(
                        VideoSize size) {
                    if (closed) return;
                    videoWidth = size.width;
                    videoHeight = size.height;
                    fitSurface();
                    if (size.width > 0 && size.height > 0)
                        listener.onVideoSize(size.width,
                                size.height);
                }

                @Override public void onPlayerError(
                        PlaybackException error) {
                    if (closed || failed) return;
                    // Beta24 (foto Helber, CNN Brasil tentativa 7):
                    // manifesto/segmento recusado 403/404 e endereco
                    // vencido ("expired"): pede resolucao fresca e
                    // expulsa o cache recusado, nunca repergunta o
                    // mesmo manifesto morto do cache de 90 min.
                    Throwable cause = error.getCause();
                    int http = cause instanceof
                            HttpDataSource.InvalidResponseCodeException
                            ? ((HttpDataSource.InvalidResponseCodeException)
                                    cause).responseCode : 0;
                    retryOrFail(http == 403 || http == 404
                            ? "expired" : "stream");
                }

                @Override public void onPlaybackStateChanged(
                        int state) {
                    if (closed || failed) return;
                    if (state == Player.STATE_ENDED) {
                        status.setText("Live encerrada · "
                                + "buscando a próxima live…");
                        status.bringToFront();
                        fail("live encerrada");
                    }
                }
            });
        }
        applyCaps();
        applyVolumeAndFocus();
        awaitingFrame = true;
        frameTold = false;
        player.setMediaItem(new MediaItem.Builder()
                .setUri(hls)
                .setMimeType(MimeTypes.APPLICATION_M3U8)
                .setLiveConfiguration(
                        new MediaItem.LiveConfiguration.Builder()
                                .setTargetOffsetMs(0)
                                .build())
                .build());
        player.prepare();
        player.seekToDefaultPosition();
        player.play();
        if (!wasPlaying) status.bringToFront();
        armFirstFrameWatchdog(gen);
    }

    private void armFirstFrameWatchdog(int gen) {
        main.postDelayed(() -> {
            if (closed || failed || gen != generation
                    || !awaitingFrame) return;
            retryOrFail("sem quadro");
        }, YouTubeChannelRoute.FIRST_FRAME_WATCHDOG_MS);
    }

    private void retryOrFail(String reason) {
        if (closed || failed || retryScheduled) return;
        // Escada esgotada sem quadro: escala ao host (snapshot
        // fresco/proximo jornal, reserva ou espera honesta),
        // nunca loop infinito na quadra.
        if (!wasPlaying && attempts >= 6) {
            fail(reason);
            return;
        }
        long delay = YouTubeChannelRoute
                .engineRetryDelayMs(reason, attempts,
                        wasPlaying);
        if (delay < 0) {
            fail(reason);
            return;
        }
        attempts++;
        if (!(wasPlaying && delay == 0)) {
            status.setText("Reconectando… (" + reason
                    + " · tentativa " + attempts + " · em "
                    + Math.max(1, delay / 1000) + " s)");
            status.bringToFront();
        }
        listener.onRetrying(reason, delay);
        retryScheduled = true;
        int gen = generation;
        main.postDelayed(() -> {
            retryScheduled = false;
            if (!closed && !failed && gen == generation) {
                boolean refused = YouTubeChannelRoute
                        .freshResolutionOnRetry(reason);
                resolve(refused, refused);
            }
        }, delay);
    }

    private void fail(String reason) {
        if (closed || failed) return;
        failed = true;
        listener.onFailed(reason == null ? "motor" : reason);
    }

    @Override public boolean canGoBack() { return false; }
    @Override public void goBack() {}
    @Override public boolean dispatchKey(KeyEvent event) {
        return false;
    }

    @Override public void close() {
        if (closed) return;
        closed = true;
        generation++;
        main.removeCallbacksAndMessages(null);
        audible = false;
        applyVolumeAndFocus();
        if (player != null) {
            player.setVideoSurfaceView(null);
            player.release();
            player = null;
        }
        view.setVisibility(View.GONE);
    }
}
