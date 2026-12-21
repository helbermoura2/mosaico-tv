package br.com.mosaicotv;

import android.app.Activity;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;

import io.yash.meetube.tv.NativeVideo;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Motor do MeeTube sem abrir o aplicativo/página dele (beta128):
 * a live é resolvida em Java como visitante
 * ({@link MeeTubeStreamResolver}) e toca no motor nativo
 * vendorizado ({@link NativeVideo} em modo host) numa superfície
 * do próprio Mosaico — quadra do mosaico, prévia da home ou tela
 * cheia do canal. Nasce na cabeça da live (segmentos
 * numerados, 3 atrás da borda), sem atraso e sem anúncio.
 * Endereço recusado (403) ou falha transitória renova com
 * resolução fresca, nascendo na cabeça da live, sem teto de
 * tentativas (beta135: o player oficial do YouTube foi
 * arrancado — "nada de atraso"). Só proteção/live encerrada
 * avisam o host, para cair no sinal HLS/DASH aprovado ou
 * buscar a live nova — nunca oficial, nunca página aberta,
 * nunca tela morta.
 */
final class MeeTubeEnginePlayer implements InternalYouTubePlayer {
    interface Listener {
        void onFailed(String reason);
        /** Nova tentativa a caminho: o host mostra o estado em
         * vez de tela preta muda. */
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
    private final NativeVideo nativeVideo = new NativeVideo();
    private final Handler main = new Handler(Looper.getMainLooper());
    private int maxHeight;
    private boolean previewMuted;
    private boolean audible = true;
    private boolean started;
    private boolean closed;
    private boolean renewed;
    private boolean failed;
    private boolean playingTold;
    private long beginAt;
    private int attempts;
    private int generation;
    private boolean retryScheduled;

    MeeTubeEnginePlayer(Activity activity, String videoId,
                        int maxHeight, boolean previewMuted,
                        Listener listener) {
        this.activity = activity;
        this.videoId = videoId;
        this.maxHeight = maxHeight;
        this.previewMuted = previewMuted;
        this.listener = listener;
        view = new FrameLayout(activity);
        view.setBackgroundColor(Color.BLACK);
        view.setFocusable(false);
        nativeVideo.attachHost(activity, view,
                new NativeVideo.HostListener() {
                    @Override public void onHostState(
                            boolean playing, boolean loading) {
                        if (playing && !playingTold && !closed) {
                            playingTold = true;
                            attempts = 0;
                            listener.onPlaying();
                        }
                    }
                    @Override public void onHostError(String reason) {
                        renewOrFail(reason);
                    }
                    @Override public void onHostStale() {
                        renewOrFail("expired");
                    }
                });
        nativeVideo.setVideoSizeListener(listener::onVideoSize);
        nativeVideo.setPreviewMuted(previewMuted);
    }

    String videoId() { return videoId; }
    boolean failed() { return failed; }
    boolean previewMode() { return previewMuted; }

    /** Prévia muda da home ↔ tela cheia com som, mesmo player. */
    void setPreviewMode(boolean preview) {
        previewMuted = preview;
        nativeVideo.setPreviewMuted(preview);
        nativeVideo.volumeHost(preview || !audible ? 0 : 1);
    }

    /** Áudio só na quadra focada/expandida, como os demais. */
    void setAudible(boolean audible) {
        this.audible = audible;
        nativeVideo.volumeHost(previewMuted || !audible ? 0 : 1);
    }

    /** Sobe/desce o teto reaproveitando a resolução em cache:
     * expandir a quadra vira qualidade cheia no mesmo motor. */
    void upgrade(int maxHeight) {
        if (closed || this.maxHeight == maxHeight) return;
        this.maxHeight = maxHeight;
        if (!started) return;
        renewed = false;
        attempts = 0;
        generation++;
        retryScheduled = false;
        playingTold = false;
        resolve(false);
    }

    @Override public View view() { return view; }

    @Override public void start() {
        if (closed || started) return;
        started = true;
        resolve(false);
    }

    private void resolve(boolean fresh) {
        RESOLVER.execute(() -> {
            try {
                MeeTubeStreamResolver.Resolved resolved =
                        MeeTubeStreamResolver.resolve(videoId, fresh);
                org.json.JSONObject load =
                        MeeTubeStreamResolver.loadJson(resolved,
                                maxHeight,
                                previewMuted || !audible ? 0 : 1);
                main.post(() -> {
                    if (closed) return;
                    beginAt = System.currentTimeMillis();
                    nativeVideo.beginHost(load);
                    nativeVideo.playHost();
                });
            } catch (MeeTubeStreamResolver.LiveEnded ended) {
                main.post(() -> {
                    if (!closed) fail(ended.getMessage());
                });
            } catch (Exception e) {
                main.post(() -> {
                    if (!closed)
                        retryOrFail(String.valueOf(e.getMessage()));
                });
            }
        });
    }

    private void renewOrFail(String reason) {
        if (closed || failed) return;
        // Erro da carga anterior chegando logo após renovar/subir
        // qualidade não derruba a nova: só conta depois da graça.
        // Mas não é descartado para sempre (beta133): passado o
        // resto da graça, se nada tocou, vira nova tentativa.
        long elapsed = beginAt > 0
                ? System.currentTimeMillis() - beginAt : 4000;
        if (!playingTold && elapsed < 4000) {
            if (!retryScheduled) {
                retryScheduled = true;
                int gen = generation;
                main.postDelayed(() -> {
                    retryScheduled = false;
                    if (!closed && !failed && gen == generation
                            && !playingTold)
                        retryOrFail(reason);
                }, 4000 - elapsed);
            }
            return;
        }
        retryOrFail(reason);
    }

    /**
     * Nova tentativa com resolução fresca e espera crescente
     * (decoder disputado no mosaico 4, rede, stream), sem
     * teto: cada tentativa nasce na cabeça da live, então
     * reconectar nunca entrega vídeo atrasado. Não existe
     * reserva oficial para cair (beta135).
     */
    private void retryOrFail(String reason) {
        if (closed || failed || retryScheduled) return;
        long delay = MeeTubeChannelRoute
                .engineRetryDelayMs(reason, attempts);
        if (delay < 0) {
            fail(reason);
            return;
        }
        attempts++;
        listener.onRetrying(reason, delay);
        renewed = true;
        playingTold = false;
        retryScheduled = true;
        int gen = generation;
        main.postDelayed(() -> {
            retryScheduled = false;
            if (!closed && !failed && gen == generation)
                resolve(true);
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
        nativeVideo.destroy();
    }
}
