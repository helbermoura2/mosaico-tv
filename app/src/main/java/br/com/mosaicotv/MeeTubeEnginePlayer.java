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
            Executors.newFixedThreadPool(4);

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
    /** Já tocou nesta sintonia (beta151): erro transitório
     * depois disso renova invisível, sem overlay sobre o
     * quadro que está tocando. */
    private boolean wasPlaying;
    /** Quadro de verdade na superfície (beta155): áudio
     * tocando/tamanho de vídeo com imagem preta não conta
     * como sucesso nem desarma o vigia. */
    private boolean frameTold;
    /** Carga nova esperando o primeiro quadro (beta156):
     * renovação no lugar do mesmo formato não redispara
     * onRenderedFirstFrame, então o vigia cobra isto, não
     * frameTold — zerar frameTold na renovação fazia o
     * vigia declarar "sem quadro" com imagem tocando e
     * forçar recarga em loop. */
    private boolean awaitingFrame;
    private String lastDiag = "";
    private boolean renewingSilently;
    private int silentRenewals;
    private int lastVideoItag;
    private int lastAudioItag;
    private boolean lastHls;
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
        // A view visível do motor segura a tela acordada
        // (beta164, Helber: quadra do MeeTube expandida do
        // mosaico de 4 apagava em ~5 min). O host marcava
        // keepScreenOn só na superfície nativa do tile, que
        // fica INVISIBLE na rota do motor — view invisível
        // não segura a tela, e ao expandir as irmãs são
        // liberadas: nenhuma view visível segurava, e o
        // Fire Stick entrava no Ambient Mode/preto.
        view.setKeepScreenOn(true);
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
                    public void onHostState(
                            boolean playing, boolean loading) {
                        if (playing && !closed) {
                            wasPlaying = true;
                            nativeVideo.revealHostPicture();
                        }
                    }
                    @Override public void onHostFirstFrame() {
                        if (!closed) {
                            awaitingFrame = false;
                        }
                        if (!frameTold && !closed) {
                            frameTold = true;
                            playingTold = true;
                            wasPlaying = true;
                            renewingSilently = false;
                            silentRenewals = 0;
                            attempts = 0;
                            nativeVideo.revealHostPicture();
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
            if (width > 0 && height > 0)
                    nativeVideo.revealHostPicture();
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
        // Expandir/voltar com quadro na tela (beta155,
        // vídeo do Helber: tela cheia apagava por segundos
        // e a volta prendia em "Carregando..."): renovação
        // invisível no lugar, sem recarregar a live nem
        // apagar a imagem que já toca. Sem quadro, sintonia
        // normal com estado visível.
        if (frameTold) {
            playingTold = false;
            renewingSilently = true;
            resolve(false, true);
            armFirstFrameWatchdog(generation);
        } else {
            playingTold = false;
            wasPlaying = false;
            renewingSilently = false;
            resolve(false);
        }
    }

    @Override public View view() { return view; }

    @Override public void start() {
        if (closed || started) return;
        started = true;
        resolve(false);
    }

    private void resolve(boolean fresh) {
        resolve(fresh, false);
    }

    /** silent = renovação de quadra que já tocava (beta151):
     * nenhum texto sobre o quadro, resolução urgente sem
     * dormir no espaçamento do visitante, endereços novos
     * no lugar (renewHost) em vez de recarregar a live. Só
     * se a renovação falhar é que vira reconexão visível. */
    private void resolve(boolean fresh, boolean silent) {
        if (closed || failed || resolving) return;
        resolving = true;
        int gen = generation;
        // Beta191: resolucao nao pode travar a quadra em
        // "Reconectando no motor..." preto (foto T13): 40 s
        // sem resposta vira nova tentativa com motivo, e a
        // resposta tardia e ignorada pela geracao.
        main.postDelayed(() -> {
            if (closed || failed || gen != generation
                    || !resolving) return;
            generation++;
            resolving = false;
            renewingSilently = false;
            retryOrFail("resolucao demorou");
        }, 40_000L);
        if (!silent)
            status.setText(attempts > 0
                    ? "Reconectando no motor… (tentativa " + (attempts + 1) + ")"
                    : "Carregando no motor…");
        RESOLVER.execute(() -> {
            // Player fechado/trocado não ocupa a fila única de
            // resolução dos irmãos (mosaico/prévias).
            if (closed || gen != generation) {
                main.post(() -> resolving = false);
                return;
            }
            try {
                MeeTubeStreamResolver.Resolved resolved =
                        MeeTubeStreamResolver.resolve(videoId,
                                fresh, silent, silent);
                saveResolverState();
                int cap = MeeTubeChannelRoute
                        .heightCapOnAttempt(maxHeight, attempts);
                org.json.JSONObject load =
                        MeeTubeStreamResolver.loadJson(resolved,
                                cap,
                                previewMuted || !audible ? 0 : 1,
                                MeeTubeChannelRoute
                                        .preferHlsOnAttempt(attempts));
                main.post(() -> {
                    resolving = false;
                    if (closed || gen != generation) return;
                    beginAt = System.currentTimeMillis();
                    int vItag = itagOf(load, "video");
                    int aItag = itagOf(load, "audio");
                    boolean hls = load.has("hls");
                    org.json.JSONArray vf =
                            load.optJSONArray("video");
                    org.json.JSONObject v0 = vf == null
                            || vf.length() == 0 ? null
                            : vf.optJSONObject(0);
                    lastDiag = MeeTubeChannelRoute.loadDiag(
                            hls, cap, vItag,
                            v0 == null ? 0 : v0.optInt("height"),
                            v0 == null ? 0 : v0.optInt("fps"),
                            v0 == null ? ""
                                    : v0.optString("mime"));
                    nativeVideo.setCaps(cap, MeeTubeChannelRoute
                            .fpsCapForHeight(cap));
                    if (!silent)
                        status.setText((attempts > 0
                                ? "Reconectando no motor… ("
                                : "Carregando no motor… (")
                                + lastDiag + ")");
                    // Mesmo formato: endereços novos no lugar,
                    // quadro segue tocando no buffer (beta151).
                    // Formato/rota trocados recarregam.
                    if (silent && hls == lastHls
                            && vItag == lastVideoItag
                            && aItag == lastAudioItag) {
                        // Mesmo formato no lugar: quadro que
                        // já tocava continua valendo, vigia
                        // não cobra quadro novo (beta156).
                        awaitingFrame = false;
                        nativeVideo.renewHost(load);
                    } else {
                        awaitingFrame = true;
                        frameTold = false;
                        nativeVideo.beginHost(load);
                    }
                    lastVideoItag = vItag;
                    lastAudioItag = aItag;
                    lastHls = hls;
                    nativeVideo.playHost();
                    if (!silent) status.bringToFront();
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
                    if (closed || gen != generation) return;
                    // Renovação silenciosa falhou: agora sim
                    // reconexão visível e espaçada (beta151).
                    renewingSilently = false;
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
                    || !awaitingFrame) return;
            renewingSilently = false;
            retryOrFail("sem quadro · " + lastDiag);
        }, MeeTubeChannelRoute.FIRST_FRAME_WATCHDOG_MS);
    }

    private static int itagOf(org.json.JSONObject load,
                              String kind) {
        org.json.JSONArray formats = load.optJSONArray(kind);
        if (formats == null || formats.length() == 0) return 0;
        org.json.JSONObject first = formats.optJSONObject(0);
        return first == null ? 0 : first.optInt("itag");
    }

    /** Renovação invisível de quadra tocando (beta151, fotos
     * do Helber: overlay "Reconectando no motor…" sobre C5N
     * e Gaules 1 com o jogo tocando atrás, alternando entre
     * quadras): sem overlay, sem espera, sem recarregar —
     * o buffer segue e os endereços novos entram no lugar,
     * como a página do MeeTube já fazia. */
    private void renewSilently(String reason) {
        // Endereço renovado também recusado renova de novo
        // (evidência nova), com teto: além dele, reconexão
        // visível espaçada em vez de loop invisível.
        if (closed || failed || resolving
                || silentRenewals >= 3) {
            if (silentRenewals >= 3 && !resolving) {
                renewingSilently = false;
                retryOrFail(reason);
            }
            return;
        }
        renewingSilently = true;
        silentRenewals++;
        playingTold = false;
        renewed = true;
        resolve(MeeTubeChannelRoute
                .freshResolutionOnRetry(reason), true);
        // Se nada voltar a tocar no prazo, o vigia do
        // primeiro quadro transforma em reconexão visível.
        armFirstFrameWatchdog(generation);
    }

    private void renewOrFail(String reason) {
        if (closed || failed) return;
        if (MeeTubeChannelRoute.silentRenewal(reason,
                wasPlaying)) {
            renewSilently(reason);
            return;
        }
        // Erro da carga anterior chegando logo após renovar/subir
        // qualidade não derruba a nova: só conta depois da graça.
        // Mas não é descartado para sempre (beta133): passado o
        // resto da graça, se nada tocou, vira nova tentativa.
        long elapsed = beginAt > 0
                ? System.currentTimeMillis() - beginAt : 4000;
        if (!frameTold && elapsed < 4000) {
            if (!retryScheduled) {
                retryScheduled = true;
                int gen = generation;
                main.postDelayed(() -> {
                    retryScheduled = false;
                    if (!closed && !failed && gen == generation
                            && !frameTold)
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
                .engineRetryDelayMs(reason, attempts,
                        wasPlaying);
        if (delay < 0) {
            fail(reason);
            return;
        }
        attempts++;
        // Motivo e espera visíveis na própria tela (beta137/138):
        // foto do Helber mostra a causa e quando tenta de novo,
        // não só "reconectando".
        // Overlay só quando realmente sem quadro tocando
        // (beta151): reconexão de quadra que tocava já foi
        // tentada invisível; aqui ela falhou e o estado
        // honesto aparece.
        status.setText("Reconectando no motor… (" + reason
                + " · tentativa " + attempts + " · em "
                + Math.max(1, delay / 1000) + " s)");
        status.bringToFront();
        listener.onRetrying(reason, delay);
        renewed = true;
        playingTold = false;
        frameTold = false;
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
