package br.com.mosaicotv;

import android.app.Activity;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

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
 * arrancado — "nada de atraso"). Proteção, live encerrada e
 * recusa anti-robô/login avisam o host na hora, para cair no
 * sinal HLS/DASH aprovado, na página de emergência em tela
 * cheia ou esperar o freio — nunca oficial, nunca tela morta.
 * Beta136 (C5N/TN/A24 pretos nas fotos do Helber): vigia do
 * primeiro quadro — sem tocar nem informar tamanho em 8 s,
 * refaz por outra rota (formatos numerados ↔ manifesto HLS da
 * mesma live), com o estado visível na própria superfície em
 * vez de preto mudo. Beta138 (foto na beta137: LOGIN_REQUIRED
 * na tentativa 5): anti-robô/login não entra no loop de
 * reconexão — falha rápida para o host, com o freio do
 * resolvedor persistido entre aberturas do app.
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
    private final TextView status;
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
    private boolean resolving;

    MeeTubeEnginePlayer(Activity activity, String videoId,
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
        // Estado na própria superfície: a view do motor é opaca
        // e cobria o texto da quadra, então falha virava preto
        // mudo (beta135). Aqui o estado fica por cima do vídeo
        // até o primeiro quadro tocar.
        status = new TextView(activity);
        status.setText("Carregando no motor…");
        status.setTextColor(Color.WHITE);
        status.setTextSize(18);
        status.setGravity(Gravity.CENTER);
        // Motivo longo não encosta/corta nas bordas da
        // prévia (vídeo da beta140: texto cortado).
        status.setPadding(48, 24, 48, 24);
        view.addView(status, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        nativeVideo.attachHost(activity, view,
                new NativeVideo.HostListener() {
                    @Override public void onHostState(
                            boolean playing, boolean loading) {
                        if (playing && !playingTold && !closed) {
                            playingTold = true;
                            attempts = 0;
                            status.setText("");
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
        nativeVideo.setVideoSizeListener((width, height) -> {
            if (width > 0 && height > 0) status.setText("");
            listener.onVideoSize(width, height);
        });
        nativeVideo.setPreviewMuted(previewMuted);
        nativeVideo.setAudioFocus(
                MeeTubeChannelRoute.audioFocusFor(
                        audible, previewMuted));
    }

    /** visitorData e freio anti-robô persistidos: fechar e
     * abrir o app não zera a espera nem troca o visitante. */
    private static void loadResolverState(Activity activity) {
        SharedPreferences prefs = activity.getSharedPreferences(
                "mosaico", Context.MODE_PRIVATE);
        MeeTubeStreamResolver.initState(
                prefs.getString(
                        MeeTubeStreamResolver.PREF_VISITOR, ""),
                prefs.getLong(
                        MeeTubeStreamResolver.PREF_VISITOR_AT, 0),
                prefs.getLong(
                        MeeTubeStreamResolver.PREF_BOT_AT, 0),
                prefs.getLong(
                        MeeTubeStreamResolver.PREF_BOT_WAIT, 0),
                prefs.getInt(
                        MeeTubeStreamResolver.PREF_BOT_PASSED, 0));
    }

    private void saveResolverState() {
        activity.getSharedPreferences("mosaico",
                        Context.MODE_PRIVATE)
                .edit()
                .putString(MeeTubeStreamResolver.PREF_VISITOR,
                        MeeTubeStreamResolver.visitorId())
                .putLong(MeeTubeStreamResolver.PREF_VISITOR_AT,
                        MeeTubeStreamResolver.visitorAt())
                .putLong(MeeTubeStreamResolver.PREF_BOT_AT,
                        MeeTubeStreamResolver.botAt())
                .putLong(MeeTubeStreamResolver.PREF_BOT_WAIT,
                        MeeTubeStreamResolver.botWait())
                .putInt(MeeTubeStreamResolver.PREF_BOT_PASSED,
                        MeeTubeStreamResolver.botPassed())
                .apply();
    }

    String videoId() { return videoId; }
    boolean failed() { return failed; }
    boolean previewMode() { return previewMuted; }

    /** Prévia muda da home ↔ tela cheia com som, mesmo player. */
    void setPreviewMode(boolean preview) {
        previewMuted = preview;
        nativeVideo.setPreviewMuted(preview);
        nativeVideo.setAudioFocus(
                MeeTubeChannelRoute.audioFocusFor(
                        audible, previewMuted));
        nativeVideo.volumeHost(preview || !audible ? 0 : 1);
    }

    /** Áudio só na quadra focada/expandida, como os demais. */
    void setAudible(boolean audible) {
        this.audible = audible;
        // Só a quadra audível pede foco de áudio (beta148):
        // quadra muda sem foco nunca é pausada pelo Android
        // quando a irmã do YouTube entra — duas ou mais
        // lives simultâneas no mosaico 2/3/4.
        nativeVideo.setAudioFocus(
                MeeTubeChannelRoute.audioFocusFor(
                        audible, previewMuted));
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
        resolving = false;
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
        if (closed || failed || resolving) return;
        resolving = true;
        int gen = generation;
        status.setText(attempts > 0
                ? "Reconectando no motor…" : "Carregando no motor…");
        RESOLVER.execute(() -> {
            // Player fechado/trocado não ocupa a fila única de
            // resolução dos irmãos (mosaico/prévias).
            if (closed || gen != generation) {
                main.post(() -> resolving = false);
                return;
            }
            try {
                MeeTubeStreamResolver.Resolved resolved =
                        MeeTubeStreamResolver.resolve(videoId, fresh);
                saveResolverState();
                org.json.JSONObject load =
                        MeeTubeStreamResolver.loadJson(resolved,
                                MeeTubeChannelRoute.heightCapOnAttempt(
                                        maxHeight, attempts),
                                previewMuted || !audible ? 0 : 1,
                                MeeTubeChannelRoute
                                        .preferHlsOnAttempt(attempts));
                main.post(() -> {
                    resolving = false;
                    if (closed || gen != generation) return;
                    beginAt = System.currentTimeMillis();
                    nativeVideo.beginHost(load);
                    nativeVideo.playHost();
                    status.bringToFront();
                    armFirstFrameWatchdog(gen);
                });
            } catch (MeeTubeStreamResolver.BotCheck bot) {
                saveResolverState();
                main.post(() -> {
                    resolving = false;
                    if (closed || gen != generation) return;
                    status.setText("YouTube pediu login "
                            + "(verificação anti-robô) · nova "
                            + "tentativa do motor em "
                            + MeeTubeChannelRoute.botWaitLabel(
                                    bot.remainingMs));
                    status.bringToFront();
                    fail("bot-check");
                });
            } catch (MeeTubeStreamResolver.Playability refused) {
                saveResolverState();
                main.post(() -> {
                    resolving = false;
                    if (closed || gen != generation) return;
                    status.setText(refused.getMessage());
                    status.bringToFront();
                    fail(refused.loginRequired()
                            ? "login-required" : refused.status);
                });
            } catch (MeeTubeStreamResolver.LiveEnded ended) {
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
                        retryOrFail(String.valueOf(e.getMessage()));
                });
            }
        });
    }

    /** Sem primeiro quadro no prazo, refaz por outra rota:
     * erro que o motor nativo não reporta (buffer eterno,
     * decoder mudo) não pode virar tela preta para sempre. */
    private void armFirstFrameWatchdog(int gen) {
        main.postDelayed(() -> {
            if (closed || failed || gen != generation
                    || playingTold) return;
            retryOrFail("sem quadro");
        }, MeeTubeChannelRoute.FIRST_FRAME_WATCHDOG_MS);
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
        // Motivo e espera visíveis na própria tela (beta137/138):
        // foto do Helber mostra a causa e quando tenta de novo,
        // não só "reconectando".
        status.setText("Reconectando no motor… (" + reason
                + " · tentativa " + attempts + " · em "
                + Math.max(1, delay / 1000) + " s)");
        status.bringToFront();
        listener.onRetrying(reason, delay);
        renewed = true;
        playingTold = false;
        retryScheduled = true;
        int gen = generation;
        main.postDelayed(() -> {
            retryScheduled = false;
            if (!closed && !failed && gen == generation)
                resolve(MeeTubeChannelRoute
                        .freshResolutionOnRetry(reason));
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
        nativeVideo.destroy();
    }
}
