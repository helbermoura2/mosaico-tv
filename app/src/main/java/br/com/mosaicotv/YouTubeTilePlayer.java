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
 * Official YouTube playback for one mosaic tile, through the IFrame Player API
 * in a dedicated WebView. Never feed YouTube watch/live pages to Media3.
 *
 * The player loads from the privacy-enhanced embed host
 * (youtube-nocookie.com) instead of the standard host: some official lives
 * refuse the standard embed (T13's 24/7 signal errors 153 there) but play
 * through the nocookie host inside a page, as verified on Skywall on
 * 2026-12-07. The nocookie player is the same IFrame player, so the other
 * channels play exactly as before.
 *
 * Autoplay starts muted, as the API requires for autoplay; only the tile that
 * owns audio (audioSlot) is unmuted, through the same audio routing as the
 * native player. Retries mirror LivePlayback: short backoff, then a terminal
 * message the user can retry with OK. Embedding restrictions (errors
 * 101/150/152/153) and an ended live are reported to the activity instead
 * of retried blindly:
 * the activity may fall back to an approved HLS/DASH manifest or load a newer
 * verified video id for the same catalog channel.
 *
 * Lifecycle: the WebView is created for one video and destroyed by close(),
 * which the activity calls when the tile changes channel and in onStop, so no
 * player survives a stopped activity.
 *
 * Watchdog de quadra travada (beta128, mosaico de 2 do Helber: TN
 * congelada e C9N normal): estado PAUSED/CUED era ignorado e um
 * PLAYING com a posição parada nunca era detectado — o quadro
 * ficava congelado para sempre, sem status nem reconexão. A
 * página agora manda um heartbeat com estado/posição; pausado sem
 * o usuário estar nos controles volta a tocar e posição parada
 * em PLAYING tenta retomar e, persistindo, reconecta.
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

    private static final int[] RETRY_MS = {1_000, 2_000, 5_000, 10_000};
    private static final int STABLE_MS = 30_000;
    private static final int MAX_BUFFER_MS = 25_000;
    private static final int READY_TIMEOUT_MS = 20_000;
    /** Privacy-enhanced embed host; see the class comment for why the
     * standard host is not used. */
    private static final String NOCOOKIE_HOST = "https://www.youtube-nocookie.com";
    /** Origin the tile page presents to YouTube. It must be the app id,
     * never youtube.com: since YouTube's 2025 enforcement, a page that
     * presents itself as youtube.com is refused as a self-embed
     * (player error 152). */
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
    /** Usuário dentro dos controles do YouTube (qualidade): pausar
     * aí é escolha dele, o watchdog não briga. */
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
            throw new IllegalArgumentException("Invalid YouTube video id");
        this.videoId = videoId;
        this.showStatus = showStatus;
        this.listener = listener;
        webView = new WebView(parent.getContext());
        webView.setKeepScreenOn(true);
        webView.setFocusable(false);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        // Reuse the cached IFrame API/player assets between channels.
        settings.setCacheMode(WebSettings.LOAD_CACHE_ELSE_NETWORK);
        settings.setMediaPlaybackRequiresUserGesture(false);
        webView.setWebChromeClient(new WebChromeClient());
        webView.setWebViewClient(new WebViewClient() {
            @Override public void onReceivedError(WebView view, WebResourceRequest request,
                                                  WebResourceError error) {
                if (request.isForMainFrame() && !ready) reconnect("page_error");
            }
        });
        webView.addJavascriptInterface(new Bridge(), "MosaicoYouTube");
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
     * channel does not restart the YouTube player from zero. */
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

    /** Switch this player to another live, reusing the WebView and the
     * loaded IFrame API. When the JS player already exists this is a
     * loadVideoById, not a page reload. */
    void reuse(String nextVideoId, Consumer<String> status, Listener nextListener) {
        if (!validVideoId(nextVideoId))
            throw new IllegalArgumentException("Invalid YouTube video id");
        showStatus = status;
        listener = nextListener;
        if (nextVideoId.equals(videoId) && !failed) {
            showStatus.accept(currentStatus);
            listener.onQuality(quality);
            return;
        }
        boolean reload = PANAMERICANA_VIDEO.equals(videoId) || PANAMERICANA_VIDEO.equals(nextVideoId);
        videoId = nextVideoId;
        quality = "";
        listener.onQuality(quality);
        attempts = 0;
        failed = false;
        retryScheduled = false;
        resetWatchdog();
        handler.removeCallbacksAndMessages(null);
        publishStatus("Carregando…");
        if (ready && !reload) {
            handler.postDelayed(bufferTimeout, MAX_BUFFER_MS);
            webView.evaluateJavascript(
                    "if(typeof tuneLive==='function')tuneLive('" + videoId + "');", null);
        } else {
            connect();
        }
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
        try {
            webView.stopLoading();
            webView.loadUrl("about:blank");
        } catch (Exception ignored) {
            // WebView already detached.
        }
        webView.removeJavascriptInterface("MosaicoYouTube");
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
        return PANAMERICANA_VIDEO.equals(videoId) ? panamericanaHtml() : playerHtml(videoId);
    }

    private static boolean validVideoId(String id) {
        return id != null && (PANAMERICANA_VIDEO.equals(id) || id.matches("[A-Za-z0-9_-]{11}"));
    }

    static String panamericanaHtml() {
        return "<!DOCTYPE html><meta name='viewport' content='width=device-width,initial-scale=1'>"
                + "<style>html,body,#player{margin:0;width:100%;height:100%;background:#000;overflow:hidden}</style>"
                + "<div id='player'></div><script src='https://geo.dailymotion.com/libs/player/x1ks1a.js'></script>"
                + "<script>var player;"
                + "function emit(value){MosaicoYouTube.onEvent(value);}"
                + "dailymotion.createPlayer('player',{video:'xa50i1c',params:{autoplay:true,mute:true}})"
                + ".then(function(p){player=p;"
                + "p.on(dailymotion.events.VIDEO_PLAYING,function(){emit('state:1');});"
                + "p.on(dailymotion.events.VIDEO_END,function(){emit('state:0');});"
                + "p.on(dailymotion.events.PLAYER_ERROR,function(){emit('error:150');});"
                + "emit('ready');}).catch(function(){emit('error:150');});</script>";
    }

    /** HTML for the tile player, pure so unit tests can check the embed host
     * without a WebView. videoId is validated to 11 [A-Za-z0-9_-]
     * characters, so it is safe to interpolate. The page origin is the app
     * id (br.com.mosaicotv), passed as origin and widget_referrer so
     * YouTube can identify the embedder; a page that presents itself as
     * youtube.com is refused as a self-embed (player error 152). Only the
     * player itself loads from the nocookie host. */
    static String playerHtml(String videoId) {
        if (videoId == null || !videoId.matches("[A-Za-z0-9_-]{11}"))
            throw new IllegalArgumentException("Invalid YouTube video id");
        return "<!DOCTYPE html><html><head><meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">"
                + "<style>html,body{margin:0;padding:0;background:#000;height:100%;overflow:hidden}"
                + "#player{width:100%;height:100%}</style></head><body>"
                + "<div id=\"player\"></div>"
                + "<script src=\"https://www.youtube.com/iframe_api\"></script>"
                + "<script>var player,lastLiveSeek=0;"
                + "function tuneLive(id){"
                + "lastLiveSeek=0;player.loadVideoById(id);"
                + "}"
                // Live edge (beta127; guarda permanente na beta134,
                // Helber em 2026-12-21: "as vezes volta 12 horas de
                // video sozinho"): a borda vem de getProgressState
                // (seekableEnd, a janela DVR real) quando existe. A
                // guarda da beta127 morria em 3 minutos ou ao
                // "confirmar" uma vez perto da borda — se a sintonia
                // passava disso em buffer/propaganda, se o seek era
                // ignorado, se o player resetava para o começo da
                // janela depois de congelar/pausar, ou se a quadra
                // era reaproveitada/adotada da prévia já atrás, ela
                // ficava 12h atrás para sempre, sem ninguém puxar de
                // volta. Agora a guarda vale a vida toda da quadra:
                // a cada 10 s, tocando e mais de 60 s atrás da
                // borda (latência normal da live fica abaixo disso),
                // busca a borda de novo, com respiro de 20 s entre
                // seeks. Pausado pelo usuário nos controles não é
                // brigado: sem PLAYING não busca, e retomar
                // (resumeLive) força a checagem. Vídeo que não é
                // live nunca é puxado para o fim.
                + "function liveEdge(){"
                + "try{var p=player.getProgressState&&player.getProgressState();"
                + "if(p&&Number.isFinite(p.seekableEnd)&&p.seekableEnd>0)"
                + "return p.seekableEnd;}catch(e){}"
                + "var d=player.getDuration();"
                + "return Number.isFinite(d)&&d>0?d:0;}"
                + "function startAtLiveEdge(force){"
                + "if(!player)return;"
                + "try{var vd=player.getVideoData&&player.getVideoData();"
                + "if(vd&&vd.isLive===false)return;}catch(e){}"
                + "if(!force&&player.getPlayerState()!==1)return;"
                + "var edge=liveEdge(),position=player.getCurrentTime();"
                + "if(!edge||!Number.isFinite(position))return;"
                + "if(edge-position>60){"
                + "var now=Date.now();"
                + "if(now-lastLiveSeek<20000)return;"
                + "lastLiveSeek=now;player.seekTo(Math.max(0,edge-2),true);"
                + "}"
                + "}"
                + "function resumeLive(){try{player.playVideo();"
                + "startAtLiveEdge(true);}catch(e){}}"
                + "setInterval(function(){try{"
                + "MosaicoYouTube.onEvent('tick:'+player.getPlayerState()"
                + "+':'+player.getCurrentTime());}catch(e){}},5000);"
                + "function onYouTubeIframeAPIReady(){"
                + "player=new YT.Player('player',{host:'" + NOCOOKIE_HOST + "',videoId:'" + videoId + "',"
                + "origin:'" + EMBED_ORIGIN + "',"
                + "playerVars:{autoplay:1,mute:1,playsinline:1,rel:0,controls:1,disablekb:0,fs:0,modestbranding:1,origin:'" + EMBED_ORIGIN + "',widget_referrer:'" + EMBED_ORIGIN + "'},"
                + "events:{onReady:function(){player.mute();"
                + "setInterval(startAtLiveEdge,10000);"
                + "MosaicoYouTube.onEvent('ready');},"
                + "onPlaybackQualityChange:function(e){MosaicoYouTube.onEvent('quality:'+e.data);},"
                + "onStateChange:function(e){"
                + "if(e.data===YT.PlayerState.PLAYING)startAtLiveEdge();"
                + "MosaicoYouTube.onEvent('state:'+e.data);},"
                + "onError:function(e){MosaicoYouTube.onEvent('error:'+e.data);}}});}"
                + "</script></body></html>";
    }

    private void applyAudible() {
        if (!ready) return;
        if (PANAMERICANA_VIDEO.equals(videoId)) {
            webView.evaluateJavascript("if(window.player)player.setMute(" + !audible + ");", null);
            return;
        }
        webView.evaluateJavascript(audible
                ? "if(window.player){player.unMute();player.setVolume(100);}"
                : "if(window.player){player.mute();}", null);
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
            // The owner does not allow this video to be embedded (101/150),
            // or YouTube refused the embedder identity (152: the page
            // presents itself as youtube.com; 153: no Referer/origin at
            // all). Retrying the same video cannot help; the activity may
            // fall back to an approved HLS/DASH manifest for the same channel.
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
        Log.d("MosaicoPlayback", "YouTube: nova tentativa " + attempts + " (" + reason + ")");
        retryScheduled = true;
        handler.postDelayed(retry, delay);
    }

    private void stopAfterFailure(String message) {
        failed = true;
        handler.removeCallbacksAndMessages(null);
        Log.w("MosaicoPlayback", "YouTube interrompido (" + message + ")");
        publishStatus(message);
    }
}
