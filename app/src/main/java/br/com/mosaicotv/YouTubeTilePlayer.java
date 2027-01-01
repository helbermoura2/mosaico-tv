package br.com.mosaicotv;

import android.annotation.SuppressLint;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import java.util.function.Consumer;

/**
 * Player embutido de uma quadra — hoje SÓ o embed que não é
 * do YouTube (Dailymotion da Panamericana).
 *
 * O player oficial do YouTube (IFrame/nocookie) foi arrancado
 * na beta135 (Helber em 2026-12-21: "tem que arrancar aquilo
 * e colocar outro", "nada de atraso"): canal do YouTube toca
 * no motor do YouTube sem página, com nova tentativa de
 * resolução fresca nascendo na cabeça da live e reserva no
 * sinal HLS/DASH aprovado — nunca neste player, com os
 * controles/propaganda/atraso de 12h do oficial. Id de vídeo
 * do YouTube aqui é recusado na construção.
 *
 * Autoplay começa mudo; só a quadra com áudio desmuta, pela
 * mesma rota de áudio dos demais players. Reconexões com
 * espera curta e depois mensagem terminal com OK para tentar
 * de novo. Embed bloqueado e live encerrada são avisados à
 * Activity, que pode cair para o HLS/DASH aprovado.
 *
 * Lifecycle: a WebView nasce para um vídeo e morre no
 * close(), chamado na troca de canal e no onStop.
 */
final class YouTubeTilePlayer {
    interface Listener {
        /** Live ended. Return true when the activity restarted the tile (for
         * example with a newer verified video id); otherwise the player shows
         * the ended message and waits for the user to retry. */
        boolean onLiveEnded();
        default void onQuality(String quality) {}
        /** Embedding is not allowed for this video. Return true when the
         * activity started an approved fallback; otherwise the player shows
         * the restriction message and waits for the user to retry. */
        boolean onEmbedBlocked();
    }

    static final String PANAMERICANA_VIDEO = "dailymotion:xa50i1c";
    static final String TV_GAZETA_VIDEO = "dailymotion:x9xwtpy";

    private static final int[] RETRY_MS = {1_000, 2_000, 5_000, 10_000};
    private static final int STABLE_MS = 30_000;
    private static final int MAX_BUFFER_MS = 25_000;
    private static final int READY_TIMEOUT_MS = 20_000;
    /** Origin the tile page presents to the embed provider: the
     * app id, never a provider domain. */
    private static final String EMBED_ORIGIN = "https://br.com.mosaicotv";

    private final WebView webView;
    private String videoId;
    private Consumer<String> showStatus;
    private Listener listener;

    // State fields are declared before the Runnable initializers below: the
    // readyTimeout lambda reads `ready`, and Java (JLS 8.3.3) forbids reading
    // a field by simple name in an initializer declared before that field.
    private int attempts;
    private boolean failed;
    private boolean retryScheduled;
    private boolean ready;
    private boolean audible;
    private boolean closed;
    /** Usuário dentro dos controles do embed: pausar aí é
     * escolha dele, o watchdog não briga. */
    private boolean userControls;
    private double lastTickPosition = -1;
    private int frozenTicks;
    private int pausedTicks;
    private boolean freezeRecoveryTried;
    private String currentStatus = "Carregando…";
    private String quality = "";

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable retry = this::connect;
    private final Runnable bufferTimeout = () -> reconnect("buffer_timeout");
    private final Runnable readyTimeout = () -> {
        if (!ready) reconnect("ready_timeout");
    };
    private final Runnable resetAttempts = () -> attempts = 0;

    @SuppressLint("SetJavaScriptEnabled")
    YouTubeTilePlayer(ViewGroup parent, String videoId, Consumer<String> showStatus,
                      Listener listener) {
        if (parent == null || !validVideoId(videoId))
            throw new IllegalArgumentException("Embed oficial do YouTube arrancado (beta135)");
        this.videoId = videoId;
        this.showStatus = showStatus;
        this.listener = listener;
        webView = new WebView(parent.getContext());
        webView.setKeepScreenOn(true);
        webView.setFocusable(false);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        // Reuse the cached embed player assets between channels.
        settings.setCacheMode(WebSettings.LOAD_CACHE_ELSE_NETWORK);
        settings.setMediaPlaybackRequiresUserGesture(false);
        webView.setWebChromeClient(new WebChromeClient());
        webView.setWebViewClient(new WebViewClient() {
            @Override public void onReceivedError(WebView view, WebResourceRequest request,
                                                  WebResourceError error) {
                if (request.isForMainFrame() && !ready) reconnect("page_error");
            }
        });
        webView.addJavascriptInterface(new Bridge(), "MosaicoEmbed");
        webView.setVisibility(View.INVISIBLE);
        parent.addView(webView, new ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    void start() {
        publishStatus("Carregando…");
        connect();
    }

    String videoId() {
        return videoId;
    }

    /** Adopt this already-loading/playing preview into a tile: the WebView
     * moves to the tile and only the callbacks change, so opening the
     * channel does not restart the embed player from zero. */
    void transferTo(ViewGroup parent, Consumer<String> status, Listener nextListener) {
        showStatus = status;
        listener = nextListener;
        ViewGroup oldParent = (ViewGroup) webView.getParent();
        if (oldParent != parent) {
            if (oldParent != null) oldParent.removeView(webView);
            parent.addView(webView, new ViewGroup.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        }
        if (ready) webView.setVisibility(View.VISIBLE);
        showStatus.accept(currentStatus);
        listener.onQuality(quality);
    }

    private void publishStatus(String status) {
        currentStatus = status;
        showStatus.accept(status);
    }

    boolean focusControls() {
        if (!ready || failed || closed) return false;
        userControls = true;
        webView.setFocusable(true);
        if (!webView.requestFocus()) {
            webView.setFocusable(false);
            return false;
        }
        webView.evaluateJavascript("var frame=document.querySelector('iframe');if(frame)frame.focus();", null);
        return true;
    }

    void leaveControls() {
        userControls = false;
        pausedTicks = 0;
        webView.clearFocus();
        webView.setFocusable(false);
    }

    /** Switch this player to another embed, reloading the page
     * (só existe um embed hoje: a Panamericana). */
    void reuse(String nextVideoId, Consumer<String> status, Listener nextListener) {
        if (!validVideoId(nextVideoId))
            throw new IllegalArgumentException("Embed oficial do YouTube arrancado (beta135)");
        showStatus = status;
        listener = nextListener;
        if (nextVideoId.equals(videoId) && !failed) {
            showStatus.accept(currentStatus);
            listener.onQuality(quality);
            return;
        }
        videoId = nextVideoId;
        quality = "";
        listener.onQuality(quality);
        attempts = 0;
        failed = false;
        retryScheduled = false;
        resetWatchdog();
        handler.removeCallbacksAndMessages(null);
        publishStatus("Carregando…");
        connect();
    }

    /** Mute or unmute this tile. Applied immediately when the player is ready,
     * otherwise remembered and applied on ready. */
    void setAudible(boolean audible) {
        this.audible = audible;
        if (ready) applyAudible();
    }

    boolean failed() {
        return failed;
    }

    void close() {
        closed = true;
        handler.removeCallbacksAndMessages(null);
        // Beta209: GONE antes de remover/destruir.
        webView.setVisibility(View.GONE);
        try {
            webView.stopLoading();
            webView.loadUrl("about:blank");
        } catch (Exception ignored) {
            // WebView already detached.
        }
        webView.removeJavascriptInterface("MosaicoEmbed");
        ViewGroup parent = (ViewGroup) webView.getParent();
        if (parent != null) parent.removeView(webView);
        webView.destroy();
    }

    private void connect() {
        retryScheduled = false;
        ready = false;
        resetWatchdog();
        handler.removeCallbacks(bufferTimeout);
        handler.removeCallbacks(readyTimeout);
        webView.loadDataWithBaseURL(EMBED_ORIGIN, pageHtml(),
                "text/html", "UTF-8", null);
        handler.postDelayed(readyTimeout, READY_TIMEOUT_MS);
    }

    private String pageHtml() {
        return dailymotionHtml(videoId);
    }

    /** Só o embed Dailymotion entra aqui. Id de vídeo do
     * YouTube é recusado: canal do YouTube é motor do YouTube,
     * nunca player oficial (beta135). */
    static boolean validVideoId(String id) {
        return PANAMERICANA_VIDEO.equals(id) || TV_GAZETA_VIDEO.equals(id);
    }

    static String panamericanaHtml() {
        return dailymotionHtml(PANAMERICANA_VIDEO);
    }

    static String dailymotionHtml(String id) {
        boolean gazeta = TV_GAZETA_VIDEO.equals(id);
        String playerLib = gazeta ? "xb2fp" : "x1ks1a";
        String dmId = gazeta ? "x9xwtpy" : "xa50i1c";
        return "<!DOCTYPE html><meta name='viewport' content='width=device-width,initial-scale=1'>"
                + "<style>html,body,#player{margin:0;width:100%;height:100%;background:#000;overflow:hidden}</style>"
                + "<div id='player'></div><script src='https://geo.dailymotion.com/libs/player/" + playerLib + ".js'></script>"
                + "<script>var player;"
                + "function emit(value){MosaicoEmbed.onEvent(value);}"
                + "dailymotion.createPlayer('player',{video:'" + dmId + "',params:{autoplay:true,mute:true}})"
                + ".then(function(p){player=p;"
                + "p.on(dailymotion.events.VIDEO_PLAYING,function(){emit('state:1');});"
                + "p.on(dailymotion.events.VIDEO_END,function(){emit('state:0');});"
                + "p.on(dailymotion.events.PLAYER_ERROR,function(){emit('error:150');});"
                + "window.resumeLive=function(){if(player)player.play();};"
                + "emit('ready');}).catch(function(){emit('error:150');});</script>";
    }

    private void applyAudible() {
        if (!ready) return;
        webView.evaluateJavascript("if(window.player)player.setMute(" + !audible + ");", null);
    }

    private final class Bridge {
        @JavascriptInterface
        public void onEvent(String event) {
            // JavascriptInterface methods run off the UI thread.
            handler.post(() -> handleEvent(event));
        }
    }

    private void handleEvent(String event) {
        if (closed || failed) return;
        if (event.startsWith("quality:")) {
            switch (event.substring("quality:".length())) {
                case "hd2160": quality = "2160p"; break;
                case "hd1440": quality = "1440p"; break;
                case "hd1080": quality = "1080p"; break;
                case "hd720": quality = "720p"; break;
                case "large": quality = "480p"; break;
                case "medium": quality = "360p"; break;
                case "small": quality = "240p"; break;
                default: quality = "";
            }
            listener.onQuality(quality);
            return;
        }
        if ("ready".equals(event)) {
            ready = true;
            handler.removeCallbacks(readyTimeout);
            webView.setVisibility(View.VISIBLE);
            applyAudible();
            handler.removeCallbacks(bufferTimeout);
            if (!currentStatus.isEmpty()) handler.postDelayed(bufferTimeout, MAX_BUFFER_MS);
            return;
        }
        if (event.startsWith("tick:")) {
            onHeartbeat(event.substring("tick:".length()));
            return;
        }
        if (event.startsWith("state:")) {
            int state;
            try {
                state = Integer.parseInt(event.substring("state:".length()));
            } catch (NumberFormatException ignored) {
                return;
            }
            onPlayerState(state);
            return;
        }
        if (event.startsWith("error:")) {
            int code;
            try {
                code = Integer.parseInt(event.substring("error:".length()));
            } catch (NumberFormatException ignored) {
                reconnect("player_error");
                return;
            }
            onPlayerError(code);
        }
    }

    private void onPlayerState(int state) {
        handler.removeCallbacks(bufferTimeout);
        if (failed) return;
        if (state == 3) { // BUFFERING
            publishStatus(attempts == 0 ? "Carregando…" : "Reconectando…");
            handler.postDelayed(bufferTimeout, MAX_BUFFER_MS);
        } else if (state == 1) { // PLAYING
            handler.removeCallbacks(resetAttempts);
            publishStatus("");
            if (attempts > 0) handler.postDelayed(resetAttempts, STABLE_MS);
        } else if (state == 2 || state == 5 || state == -1) {
            // PAUSED/CUED/UNSTARTED sem o usuário nos controles:
            // quadra de live não pausa sozinha — retoma já, e o
            // heartbeat reconecta se continuar pausada.
            if (!userControls && ready) {
                publishStatus("Reconectando…");
                webView.evaluateJavascript(
                        "if(typeof resumeLive==='function')resumeLive();",
                        null);
            }
        } else if (state == 0) { // ENDED
            handler.removeCallbacks(resetAttempts);
            if (!listener.onLiveEnded()) {
                failed = true;
                publishStatus("Transmissão encerrada. Pressione OK para tentar de novo.");
            }
        }
    }

    private void onPlayerError(int code) {
        if (code == 101 || code == 150 || code == 152 || code == 153) {
            // Embed recusado pelo provedor: repetir o mesmo vídeo
            // não ajuda; a Activity pode cair para o HLS/DASH
            // aprovado do mesmo canal.
            if (!listener.onEmbedBlocked()) {
                stopAfterFailure("Incorporação não permitida para esta live. Pressione OK para tentar de novo.");
            }
            return;
        }
        reconnect("player_error_" + code);
    }

    private void resetWatchdog() {
        lastTickPosition = -1;
        frozenTicks = 0;
        pausedTicks = 0;
        freezeRecoveryTried = false;
    }

    /** Posição parada em PLAYING por heartbeats seguidos. */
    static boolean frozenPosition(double previous, double current) {
        return previous >= 0 && Double.isFinite(current)
                && Math.abs(current - previous) < 0.5;
    }

    private void onHeartbeat(String payload) {
        if (!ready || failed) return;
        String[] parts = payload.split(":");
        if (parts.length != 2) return;
        int state;
        double position;
        try {
            state = Integer.parseInt(parts[0]);
            position = Double.parseDouble(parts[1]);
        } catch (NumberFormatException ignored) {
            return;
        }
        if (state == 1) { // PLAYING
            pausedTicks = 0;
            if (frozenPosition(lastTickPosition, position)) {
                frozenTicks++;
                if (frozenTicks == 3 && !freezeRecoveryTried) {
                    // ~15 s congelada: retoma na borda da live.
                    freezeRecoveryTried = true;
                    publishStatus("Reconectando…");
                    webView.evaluateJavascript(
                            "if(typeof resumeLive==='function')resumeLive();",
                            null);
                } else if (frozenTicks >= 6) {
                    // ~30 s sem andar nem retomando: reconecta.
                    resetWatchdog();
                    reconnect("frozen_tile");
                    return;
                }
            } else {
                frozenTicks = 0;
                freezeRecoveryTried = false;
                if (!currentStatus.isEmpty()) publishStatus("");
            }
            lastTickPosition = position;
        } else if (state == 2 || state == 5 || state == -1) {
            if (userControls) {
                pausedTicks = 0;
                return;
            }
            pausedTicks++;
            if (pausedTicks == 2) {
                publishStatus("Reconectando…");
                webView.evaluateJavascript(
                        "if(typeof resumeLive==='function')resumeLive();",
                        null);
            } else if (pausedTicks >= 5) {
                resetWatchdog();
                reconnect("paused_tile");
            }
        }
    }

    private void reconnect(String reason) {
        if (failed || retryScheduled) return;
        handler.removeCallbacks(bufferTimeout);
        handler.removeCallbacks(resetAttempts);
        if (attempts == RETRY_MS.length) {
            stopAfterFailure("Canal indisponível. Pressione OK para tentar de novo.");
            return;
        }
        int delay = RETRY_MS[attempts++];
        publishStatus("Reconectando…");
        Log.d("MosaicoPlayback", "Embed: nova tentativa " + attempts + " (" + reason + ")");
        retryScheduled = true;
        handler.postDelayed(retry, delay);
    }

    private void stopAfterFailure(String message) {
        failed = true;
        handler.removeCallbacksAndMessages(null);
        Log.w("MosaicoPlayback", "Embed interrompido (" + message + ")");
        publishStatus(message);
    }
}
