// MeeTube TV 2.1.6 (GPL-3.0, yashoncode/meetube-tv) embutido no Mosaico:
// a MainActivity upstream virou este container hospedado no slot do L.
// The web app in a full-screen web view for Android TV and Google TV. The
// page is loaded from the APK's assets with access to every address, as webOS
// runs a packaged app. The page talks to the device through
// window.MeeTubeAndroid (src/core/platform.ts); the remote's keys, which the web
// view never sees, are handed to it as the LG remote's codes
// (src/core/keys.ts). An app with an entry on the home screen for each of its
// logos (a flavour's manifest) shows the one the page asks for, switched once
// the app is off the screen.

package io.yash.meetube.tv;

import android.annotation.TargetApi;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.ComponentName;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.Bitmap;
import android.graphics.Point;
import android.hardware.display.DisplayManager;
import android.media.MediaCodecInfo;
import android.media.MediaCodecList;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.Display;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.PermissionRequest;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;

public class MeeTubeView extends FrameLayout {
    /** O host (MainActivity do Mosaico): contexto da Activity, janela e ciclo de vida. */
    private Activity host;
    private final Runnable onExit;
    private final java.util.function.Consumer<String> onFailed;
    private boolean destroyed;
    /** Link do YouTube para a página abrir direto num vídeo (canal do
     * Mosaico, beta126): entregue uma vez por Shell.link(),
     * como o link com que o app upstream era aberto. "" = página
     * inicial, o comportamento do botão YouTube da home. */
    private volatile String pendingLink;
    /** Prévia grande da home do Mosaico (beta128): muda, sem
     * foco e sem a interface da página — só o vídeo. Retomar
     * desliga o modo no mesmo player, sem recarregar a live. */
    private boolean previewMode;
    /** Canal do Mosaico (beta140, vídeo do Helber na beta139):
     * link inicial não vazio é canal, nunca navegação. A página
     * nasce na home dela antes de entregar o link, então o host
     * cobre a superfície até o player da live estar cheio e com
     * quadro decodificado; recomendações/OSD/ajuda da página não
     * aparecem em prévia, tela cheia, home, Canais nem mosaico.
     * Botão YouTube da home (link vazio) segue com a página toda. */
    private final boolean channelMode;
    private boolean previewMuted;
    private TextView channelCover;
    private boolean channelPlayerFull;
    private boolean channelVideoReady;
    /** Vigia da cobertura (beta150, foto do Helber na
     * beta149: Gaules 1 preso em "Carregando..." no mosaico
     * de 4, só áudio atrás): a cobertura não tinha prazo —
     * se o player nunca era lido como "cheio" (chat da live
     * escondido contando como painel aberto) ou o quadro
     * nunca chegava, a quadra ficava em "Carregando..." para
     * sempre, sem cair para a espera honesta nem para a
     * reserva. Quadro pronto revela na hora (beta157:
     * a graça de 10 s da beta150 virou espera obrigatória
     * na quadra — o poll para de ler player cheio assim
     * que o quadro fica pronto, então a condição nunca
     * fechava e a cobertura só saía no fim da graça, com
     * "quadro pronto, revelando" na tela); sem quadro no
     * prazo a página falha honesta para o host decidir. */
    private long channelCoverSinceMs;
    private long channelVideoReadyAtMs;
    private boolean channelCoverFailed;
    public static final long CHANNEL_COVER_REVEAL_GRACE_MS = 10_000L;
    public static final long CHANNEL_COVER_TIMEOUT_MS = 35_000L;
    private java.util.function.BiConsumer<Integer, Integer>
            externalVideoSizeListener;
    /** Beta189: token do login lido do localStorage da
     * propria pagina 2.1.6, entregue ao host. Sem WebView
     * oculta e sem tocar foco: leitura no poll existente. */
    private java.util.function.BiConsumer<String, String>
            tokenListener;
    private long lastTokenReadMs;
    public void setTokenListener(
            java.util.function.BiConsumer<String, String> listener) {
        tokenListener = listener;
    }

    /** Cobertura do canal: sai na hora com quadro pronto
     * (beta157). A página do canal é transparente e a
     * imagem é cheia na superfície (beta155/156), então
     * player "cheio" não prova mais nada — e na quadra o
     * poll nem lê player cheio depois do quadro pronto,
     * o que prendia a cobertura pelos 10 s inteiros da
     * graça da beta150. Sem quadro, cobertura fica. */
    public static boolean channelCoverVisible(boolean channel,
                                              boolean playerFull,
                                              boolean videoReady) {
        return channelCoverVisible(channel, playerFull,
                videoReady, 0L);
    }

    public static boolean channelCoverVisible(boolean channel,
                                              boolean playerFull,
                                              boolean videoReady,
                                              long videoReadyForMs) {
        if (!channel) return false;
        return !videoReady;
    }

    /** Sem quadro no prazo, a página de canal falha honesta
     * em vez de "Carregando..." infinito (beta150). */
    public static boolean channelCoverTimedOut(boolean channel,
                                               boolean videoReady,
                                               long coverForMs) {
        return channel && !videoReady
                && coverForMs >= CHANNEL_COVER_TIMEOUT_MS;
    }
    /** Mini player da página aberto agora (beta128): o host usa
     * para o Voltar voltar ao vídeo em vez de navegar/sair. */
    private boolean miniPlayerActive;
    private java.util.function.Consumer<Boolean> miniPlayerListener;
    /** Filme/vídeo em tela cheia na página, sem menu aberto
     * (beta130): o host usa para o Voltar sair do MeeTube em
     * vez de só minimizar para o mini player. */
    private boolean watchingFullscreen;
    private java.util.function.Consumer<Boolean> watchingListener;
    private final Handler hostHandler = new Handler(Looper.getMainLooper());
    private final Runnable hostPoll = new Runnable() {
        @Override public void run() {
            if (destroyed) return;
            pollHostState();
            hostHandler.postDelayed(this, 600);
        }
    };

    public MeeTubeView(Activity host, Runnable onExit,
                       java.util.function.Consumer<String> onFailed) {
        this(host, onExit, onFailed, "");
    }

    public MeeTubeView(Activity host, Runnable onExit,
                       java.util.function.Consumer<String> onFailed,
                       String initialLink) {
        this(host, onExit, onFailed, initialLink, false);
    }

    public MeeTubeView(Activity host, Runnable onExit,
                       java.util.function.Consumer<String> onFailed,
                       String initialLink, boolean preview) {
        super(host);
        this.host = host;
        this.onExit = onExit;
        this.onFailed = onFailed;
        this.pendingLink = initialLink == null ? "" : initialLink;
        this.previewMode = preview;
        this.channelMode = !this.pendingLink.isEmpty();
        this.previewMuted = preview;
        setBackgroundColor(0xFF0F0F0F);
        setFocusable(!preview);
        setDescendantFocusability(preview
                ? FOCUS_BLOCK_DESCENDANTS : FOCUS_AFTER_DESCENDANTS);
        create();
        if (channelMode && web != null)
            // Beta156: canal é só motor+bridge, quem manda na
            // tela é o host. WebView opaca por cima da
            // SurfaceView era o preto com áudio: a beta155
            // ignorou a caixa no Java, mas o cut() do
            // native.js continuava dependendo dela para abrir
            // o buraco — caixa da seção escondida, buraco
            // nenhum, página preta cobrindo o quadro.
            web.setBackgroundColor(0x00000000);
        if (channelMode) {
            channelCover = new TextView(host);
            channelCover.setText("Carregando…");
            channelCover.setTextColor(0xFFFFFFFF);
            channelCover.setTextSize(18);
            channelCover.setGravity(Gravity.CENTER);
            channelCover.setBackgroundColor(0xFF000000);
            addView(channelCover, new LayoutParams(
                    LayoutParams.MATCH_PARENT,
                    LayoutParams.MATCH_PARENT));
        }
        if (extra instanceof NativeVideo) {
            // Canal (beta155): imagem cheia na superfície,
            // caixa/show da página escondida não apaga a
            // live; cobertura só sai com quadro renderizado,
            // não com tamanho de vídeo/áudio tocando.
            ((NativeVideo) extra).setChannelPicture(channelMode);
            ((NativeVideo) extra).setFirstFrameListener(() -> {
                if (!channelVideoReady)
                    channelVideoReadyAtMs =
                            System.currentTimeMillis();
                channelVideoReady = true;
                updateChannelCover();
            });
        }
        applyPreviewMode();
        updateChannelCover();
    }

    /** A pagina pede pra sair na raiz (Shell.exit): o host fecha o slot. */
    public void start() {
        if (channelMode && channelCoverSinceMs == 0)
            channelCoverSinceMs = System.currentTimeMillis();
        inFront = true;
        web.onResume();
        if (!previewMode) web.requestFocus();
        hostHandler.removeCallbacks(hostPoll);
        hostHandler.post(hostPoll);
    }

    /** Host do Mosaico: mini player aberto/fechado na página. */
    public void setMiniPlayerListener(
            java.util.function.Consumer<Boolean> listener) {
        miniPlayerListener = listener;
    }

    public boolean miniPlayerActive() {
        return miniPlayerActive;
    }

    /** Host do Mosaico: vídeo em tela cheia aberto/fechado. */
    public void setWatchingFullscreenListener(
            java.util.function.Consumer<Boolean> listener) {
        watchingListener = listener;
    }

    public boolean watchingFullscreen() {
        return watchingFullscreen;
    }

    public boolean previewMode() {
        return previewMode;
    }

    /** Beta195: emergência da quadra visível e com foco,
     * igual à tela cheia que toca — sem foco e com a
     * interface escondida a página não entregava quadro
     * (T13 só artwork). Host intercepta as teclas do
     * mosaico, a página nunca manda no controle. */
    public boolean focusEmergency() {
        if (destroyed || web == null) return false;
        setFocusable(true);
        setDescendantFocusability(FOCUS_AFTER_DESCENDANTS);
        web.setFocusable(true);
        web.setFocusableInTouchMode(true);
        return web.requestFocus();
    }

    /** Volta do mini player para a tela do vídeo: é o Play/Pause
     * que a página já escuta (pressKey -> comeBack), entregue pelo
     * host para o Voltar também servir, como no Cobalt. */
    public void returnFromMiniPlayer() {
        if (destroyed) return;
        // Play é o caminho da página (pressKey -> comeBack). Se
        // um menu aberto engolir a primeira tecla, tenta
        // Play/Pause logo depois, só se o mini continuar aberto.
        web.evaluateJavascript(
                "(function(){if(!window.meetubeKey)return;"
                + "var m=document.querySelector('.by-player--mini');"
                + "if(m)m.click();meetubeKey(415,false,true);"
                + "setTimeout(function(){"
                + "if(document.querySelector('.by-player--mini'))"
                + "meetubeKey(179,false,true);},350);})()", null);
    }

    /** Liga/desliga a prévia da home no mesmo player. */
    public void setPreviewMode(boolean preview) {
        if (previewMode == preview) {
            applyPreviewMode();
            return;
        }
        previewMode = preview;
        previewMuted = preview;
        applyPreviewMode();
        if (!preview && !destroyed) {
            web.requestFocus();
            // A página volta a mandar no volume: pede o volume
            // guardado dela de novo sem inventar valor.
            web.evaluateJavascript(
                    "document.querySelectorAll('video').forEach("
                            + "function(v){v.muted=false;});", null);
        }
        pollHostState();
    }

    /** Quadra do mosaico com a única página de emergência
     * (beta140): interface escondida como prévia, mas o áudio
     * segue a quadra focada, como nos demais players. */
    public void setAudible(boolean audible) {
        if (!previewMode) return;
        previewMuted = !audible;
        applyPreviewMode();
        // Quadra focada tem som, irmãs mudas (beta158, TN
        // muda no mosaico): desmutar não basta se a carga
        // nasceu com volume 0 — o volume do host é estado
        // e vale já, mesmo antes de o player nascer.
        if (extra instanceof NativeVideo)
            ((NativeVideo) extra).volumeHost(audible ? 1 : 0);
        pollHostState();
    }

    private void updateChannelCover() {
        if (channelCover == null) return;
        long readyFor = channelVideoReady
                && channelVideoReadyAtMs > 0
                ? System.currentTimeMillis()
                        - channelVideoReadyAtMs : 0L;
        boolean visible = channelCoverVisible(channelMode,
                channelPlayerFull, channelVideoReady, readyFor);
        channelCover.setVisibility(visible ? View.VISIBLE : View.GONE);
        if (visible) {
            // Diagnóstico honesto na quadra (beta156): rota
            // e tempo sem quadro, para a foto dizer onde a
            // imagem morreu em vez de só "Carregando…".
            long secs = channelCoverSinceMs > 0
                    ? (System.currentTimeMillis()
                            - channelCoverSinceMs) / 1000 : 0;
            channelCover.setText("Carregando… (página · "
                    + (channelVideoReady
                            ? "quadro pronto, revelando"
                            : "sem quadro há " + secs + " s")
                    + ")");
            channelCover.bringToFront();
        }
    }

    /** Vigia da cobertura, lido no poll do host: quadro
     * pronto já revelou; sem quadro no prazo,
     * falha uma vez só para o host cair na espera honesta/
     * reserva — quadra nunca presa em "Carregando...". */
    private void watchChannelCover() {
        if (!channelMode || destroyed || channelCoverFailed)
            return;
        updateChannelCover();
        long coverFor = channelCoverSinceMs > 0
                ? System.currentTimeMillis()
                        - channelCoverSinceMs : 0L;
        if (channelCoverTimedOut(channelMode,
                channelVideoReady, coverFor)) {
            channelCoverFailed = true;
            onFailed.accept("page-cover-timeout");
        }
    }

    private void applyPreviewMode() {
        setFocusable(!previewMode);
        setDescendantFocusability(previewMode
                ? FOCUS_BLOCK_DESCENDANTS : FOCUS_AFTER_DESCENDANTS);
        if (web != null) {
            web.setFocusable(!previewMode);
            if (previewMode) web.clearFocus();
        }
        if (extra instanceof NativeVideo) {
            ((NativeVideo) extra).setPreviewMuted(previewMuted);
            // Foco de áudio só quando esta página é a
            // superfície audível (beta148): página muda
            // (prévia da home, quadra de emergência não
            // focada) não pede foco e não pausa as lives
            // irmãs do mosaico 2/3/4; tela cheia pede.
            ((NativeVideo) extra).setAudioFocus(!previewMuted);
            // Teto também na página (beta156): quadra/prévia
            // 720p30, tela cheia sem teto de fps.
            ((NativeVideo) extra).setCaps(
                    previewMode ? 720 : 2160,
                    previewMode ? 30 : 0);
        }
    }

    /**
     * Estado que só a página sabe, lido pelo host (beta128):
     * mini player aberto (para o Voltar voltar ao vídeo e o selo
     * visível dizer isso) e, na prévia da home, a interface da
     * página escondida e o vídeo mudo — a página redesenha a tela
     * dela, então o selo/estilo são reaplicados a cada leitura.
     */
    private void pollHostState() {
        if (destroyed || web == null) return;
        watchChannelCover();
        long nowMs = System.currentTimeMillis();
        if (tokenListener != null
                && nowMs - lastTokenReadMs > 5000) {
            lastTokenReadMs = nowMs;
            // Beta190: o token NAO mora no localStorage desta
            // pagina (file://): o app.js guarda as chaves
            // leanback no iframe oculto do youtube.com
            // (robots.txt, youtubePage()/stored$2). Ler a
            // pagina local devolvia null sempre e o motor
            // nunca autenticava (quadrante 4 no anti-robo
            // mesmo com login feito). Le o iframe primeiro,
            // pagina local so como reserva.
            // Beta193: iframe vale se tiver last OU cached;
            // last de convidado sem credencial cai para
            // available-identities (owners), onde o refresh
            // mora quando a ultima identidade e guest.
            web.evaluateJavascript(
                "(function(){try{var w=null;"
                + "var fs=document.querySelectorAll('iframe');"
                + "for(var i=0;i<fs.length;i++){try{"
                + "var cw=fs[i].contentWindow;"
                + "if(cw&&cw.localStorage&&(cw.localStorage.getItem("
                + "'yt.leanback.default::last-identity-used')"
                + "||cw.localStorage.getItem("
                + "'yt.leanback.default::cached-access-tokens')))"
                + "{w=cw;break;}}catch(e){}}"
                + "if(!w)w=window;"
                + "var last=w.localStorage.getItem("
                + "'yt.leanback.default::last-identity-used');"
                + "try{var lo=JSON.parse(last||'null');"
                + "var ld=lo&&lo.data!==undefined?lo.data:lo;"
                + "if(!ld||!ld.identityCredentials){"
                + "var ow=JSON.parse(w.localStorage.getItem("
                + "'yt.leanback.default::available-identities')"
                + "||'null');var od=ow&&ow.data!==undefined"
                + "?ow.data:ow;"
                + "if(od)for(var k in od){if(od[k]&&"
                + "od[k].identityCredentials){"
                + "last=JSON.stringify({data:od[k]});break;}}}}"
                + "catch(e){}"
                + "return JSON.stringify({"
                + "cached:w.localStorage.getItem("
                + "'yt.leanback.default::cached-access-tokens'),"
                + "last:last});"
                + "}catch(e){return null;}})()",
                value -> {
                    if (destroyed || value == null
                            || "null".equals(value)) return;
                    try {
                        String json = new JSONObject(
                                "{\"v\":" + value + "}")
                                .optString("v");
                        JSONObject outer = new JSONObject(json);
                        tokenListener.accept(
                                outer.optString("cached"),
                                outer.optString("last"));
                    } catch (Exception ignored) {}
                });
        }
        boolean hidePageUi = previewMode || channelMode;
        // Beta151: prévia/quadra já revelada não varre
        // painéis a cada 600 ms — getComputedStyle+rect de
        // cada painel forçava layout na WebView ao lado de
        // quatro decoders no Stick de 2 GB, e a leitura de
        // player cheio só serve para tirar a cobertura, que
        // já saiu. Tela cheia mantém a leitura (Voltar).
        boolean coverSettled = previewMode && channelMode
                && channelVideoReady;
        String script = "(function(){"
                // Beta195: emergência/preview é visível para a
                // página (foco/visibilidade), senão o player
                // dela nunca nasce na quadra sem foco.
                + (hidePageUi
                    ? "try{Object.defineProperty(document,"
                    + "'hidden',{get:function(){return false}});"
                    + "Object.defineProperty(document,"
                    + "'visibilityState',{get:function(){"
                    + "return 'visible'}});"
                    + "document.hasFocus=function(){return true};"
                    + "window.dispatchEvent(new Event('focus'));"
                    + "document.dispatchEvent(new Event("
                    + "'visibilitychange'));}catch(e){}"
                    : "")
                + "var mini=!!document.querySelector('.by-player--mini');"
                + "var pl=document.querySelector("
                + "'.by-player:not(.by-player--mini)');"
                // Painel só conta se visível (beta150): o chat
                // da live escondido pelo CSS da prévia/canal
                // continuava no DOM e fazia o player nunca ser
                // lido como cheio — cobertura presa em
                // "Carregando..." com o áudio tocando atrás.
                + "var panel=false;"
                + (coverSettled ? ""
                    : "document.querySelectorAll("
                    + "'.by-rail--open,.bd-menu-drop--open,.by-settings,"
                    + ".by-panel,.by-list-panel,.by-comments-panel,"
                    + ".by-chatset').forEach(function(el){"
                    + "var cs=getComputedStyle(el);"
                    + "var q=el.getBoundingClientRect();"
                    + "if(cs.display!=='none'"
                    + "&&cs.visibility!=='hidden'"
                    + "&&q.width>0&&q.height>0)panel=true;});")
                + "var full=false;"
                + (coverSettled ? ""
                    : "if(pl&&!mini&&!panel){var q=pl.getBoundingClientRect();"
                    + "full=q.width>=innerWidth*0.8"
                    + "&&q.height>=innerHeight*0.8;}")
                + "var pill=document.getElementById('mosaico-mini-return');"
                + (hidePageUi
                    ? "var st=document.getElementById('mosaico-preview-style');"
                    + "if(!st){st=document.createElement('style');"
                    + "st.id='mosaico-preview-style';"
                    + "st.textContent='.by-section,.by-rail,.by-watch,"
                    + ".by-chat,.osd,.by-loader,.by-loader-spin,"
                    + ".by-player-live,.by-player-music,.by-panel,"
                    + ".by-list-panel,.by-comments-panel,.by-chatset,"
                    + ".bd-menu-drop,#mosaico-mini-return"
                    + "{display:none!important}"
                    + ".by-player{background:transparent!important}"
                    + "html,body,#app,.by-canvas,.by-native-sheet"
                    + "{background:transparent!important;"
                    + "clip-path:none!important}"
                    + "body *{visibility:hidden!important}';"
                    + "document.head.appendChild(st);}"
                    + "document.querySelectorAll('video').forEach("
                    + "function(v){v.muted=" + previewMuted + ";});"
                    : "var st=document.getElementById('mosaico-preview-style');"
                    + "if(st)st.remove();")
                + "if(mini&&!" + hidePageUi + "){"
                + "if(!pill){pill=document.createElement('div');"
                + "pill.id='mosaico-mini-return';"
                + "pill.textContent='\u25B6 Voltar ao v\u00EDdeo"
                + " \u00B7 OK, Voltar ou Play/Pause';"
                + "pill.style.cssText='position:absolute;left:448px;"
                + "top:16px;width:384px;box-sizing:border-box;"
                + "padding:10px 16px;border-radius:999px;"
                + "background:rgba(10,10,10,.88);color:#f3d27a;"
                + "border:1px solid rgba(243,210,122,.75);"
                + "font:600 19px sans-serif;text-align:center;"
                + "z-index:35;pointer-events:none';"
                + "document.body.appendChild(pill);}"
                + "if(pill){var r=pill.getBoundingClientRect();"
                + "var over=false;"
                + "document.querySelectorAll('.by-rail--open,"
                + ".bd-menu-drop--open,.by-settings,.by-panel,"
                + ".by-list-panel,.by-comments-panel,.by-chatset')"
                + ".forEach(function(el){var q="
                + "el.getBoundingClientRect();var cs="
                + "getComputedStyle(el);"
                + "if(cs.display!=='none'&&cs.visibility!=='hidden'"
                + "&&q.width>0&&q.height>0&&q.left<r.right"
                + "&&q.right>r.left&&q.top<r.bottom"
                + "&&q.bottom>r.top)over=true;});"
                + "pill.style.display=over?'none':'';}"
                + "}else if(pill){pill.remove();}"
                + "return (mini?'1':'0')+(full?'1':'0');})()";
        web.evaluateJavascript(script, value -> {
            if (destroyed) return;
            String state = value == null ? "" : value;
            boolean active = state.contains("10")
                    || state.contains("11");
            boolean rawFull = state.contains("01")
                    || state.contains("11");
            channelPlayerFull = rawFull;
            updateChannelCover();
            boolean full = !previewMode && rawFull;
            if (active != miniPlayerActive) {
                miniPlayerActive = active;
                if (miniPlayerListener != null)
                    miniPlayerListener.accept(active);
            }
            if (full != watchingFullscreen) {
                watchingFullscreen = full;
                if (watchingListener != null)
                    watchingListener.accept(full);
            }
        });
    }

    /** Host do Mosaico (beta127): tamanho real do vídeo do player
     * nativo, para o selo de resolução honesto do canal. */
    public void setVideoSizeListener(
            java.util.function.BiConsumer<Integer, Integer> listener) {
        externalVideoSizeListener = listener;
        if (extra instanceof NativeVideo)
            ((NativeVideo) extra).setVideoSizeListener(
                    (width, height) -> {
                        // Tamanho de vídeo é só o selo
                        // honesto (beta155): preto com áudio
                        // também informa tamanho; quem libera
                        // a cobertura é o quadro renderizado.
                        if (externalVideoSizeListener != null)
                            externalVideoSizeListener.accept(
                                    width, height);
                    });
    }

    /** Back sempre entregue a pagina (navegacao interna dela); na raiz ela chama exit. */
    public boolean canGoBack() { return !destroyed; }
    public void goBack() {
        web.evaluateJavascript("window.meetubeKey&&meetubeKey(461,false,true)", null);
    }

    public void close() {
        if (destroyed) return;
        destroyed = true;
        hostHandler.removeCallbacks(hostPoll);
        inFront = false;
        if (channelCover != null) removeView(channelCover);
        if (extra != null) extra.destroy();
        if (web != null) {
            web.onPause();
            removeView(web);
            web.destroy();
        }
    }

    /** startActivityForResult's code for Android's speech recognition */
    private WebView web;
    /** Between onResume and onPause: a question of Android's may be put to the viewer (HomeCards rows), and the
     * page asks for the home screen's rows itself as the app is left (HomeRefresh does not run) */
    static volatile boolean inFront;
    /** Android's keyboard asked for the web view's text field, and put away (the page's calls, run on the app's own
     * thread) */
    private final Runnable showKeyboard = () -> ((InputMethodManager) host.getSystemService(Context.INPUT_METHOD_SERVICE)).showSoftInput(web, 0);
    private final Runnable hideKeyboard = () -> ((InputMethodManager) host.getSystemService(Context.INPUT_METHOD_SERVICE))
            .hideSoftInputFromWindow(web.getWindowToken(), 0);
    /** The page's text field has Android's keyboard (asked for, not put away since: the page's calls) */
    private volatile boolean typing;
    /** The page's codes of the buttons the remote's codes do not name (lgCode): this plus Android's key code, or
     * SCAN_KEY plus the scan code of a button Android knows no key for (MeeTube TV's api/shortcuts.ts) */
    private static final int ANDROID_KEY = 100000;
    private static final int SCAN_KEY = 200000;
    /** The page asks for a shortcut's button (takeKeys): every button reaches it but the system's own (systemKey) */
    private volatile boolean asking;
    /** Of those buttons, the ones that reach the page the rest of the time (takeKeys: those with a shortcut), sorted */
    private volatile int[] passed = new int[0];
    /** The viewer's Background audio setting (the page says it): a playing video's sound goes on with the app off the
     * screen, the page and the player kept running (the page lets the player go itself where nothing plays) */
    private volatile boolean playOnHome;
    /** The part only this app's build has (null: none) */
    private Extra extra;
    /** The key of the page's second copy of what it keeps (copy, keep, kept), given to the page in its address (#):
     * the bridge is in every frame of the web view, YouTube's own and other sites' too, and those cannot read the
     * page's address */
    private final String copyKey = UUID.randomUUID().toString();
    /** The videos kept on the device, told to the page at each change (Downloads) */
    private final Downloads.Page downloads = list -> host.runOnUiThread(() -> {
        if (host != null && !host.isDestroyed()) {
            web.evaluateJavascript("window.meetubeDownloads&&meetubeDownloads(" + list + ")", null);
        }
    });

    /** A part only one app's build has (BuildConfig.EXTRA names its class): given the web view before the page loads,
     * told when the app is off the screen and when it goes */
    public interface Extra {
        void attach(WebView web);
        void stop();
        void destroy();
        /** A video plays on the whole screen (the small window may take it), and its shape (width, height) */
        boolean pipReady();
        /** A video is loaded and not paused */
        boolean playing();
        int[] pipShape();
        /** The small window is there or gone */
        void pip(boolean on);
    }

    private void create() {
        web = new WebView(host) {
            /** Back on Android's keyboard puts it away, which the page would not learn of until its next OK or
             * arrow (and MeeTube's own keyboard stays hidden meanwhile): told it at once, as other TVs' hosts do */
            @Override
            public boolean onKeyPreIme(int keyCode, KeyEvent e) {
                if (typing && keyCode == KeyEvent.KEYCODE_BACK && e.getAction() == KeyEvent.ACTION_UP) {
                    evaluateJavascript("document.dispatchEvent(new CustomEvent('keyboardStateChange',{detail:{visibility:false}}))", null);
                }
                return super.onKeyPreIme(keyCode, e);
            }
        };
        opaque(web);
        WebSettings s = web.getSettings();
        asksAsApp(web);
        s.setMediaPlaybackRequiresUserGesture(false);
        // The page is laid out at 1280 wide (its viewport) and drawn at the
        // screen's size
        s.setUseWideViewPort(true);
        s.setLoadWithOverviewMode(true);
        s.setSupportZoom(false);
        // The page's text at the page's own sizes: Android's text size
        // (Accessibility) would enlarge it inside boxes measured for it
        s.setTextZoom(100);
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public Bitmap getDefaultVideoPoster() {
                // Nothing until a stream's first picture (the web view's own
                // poster is a grey play icon; webOS draws none)
                return Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888);
            }

            @Override
            public void onPermissionRequest(PermissionRequest request) {
                // Protected media for YouTube's own pages alone (a film in
                // its player, framed in MeeTube TV's page: asked of the
                // web view, which says no where nobody answers); all else
                // is refused
                Uri origin = request.getOrigin();
                String host = origin == null ? null : origin.getHost();
                boolean youtube = host != null && "https".equals(origin.getScheme())
                        && (host.equals("youtube.com") || host.endsWith(".youtube.com"));
                String media = PermissionRequest.RESOURCE_PROTECTED_MEDIA_ID;
                if (youtube && Arrays.asList(request.getResources()).contains(media)) {
                    request.grant(new String[] { media });
                } else {
                    request.deny();
                }
            }
        });
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
                // Processo da pagina morto (memoria nos 2 GB): falha honesta
                // pro host oferecer o oficial com L, nunca tela morta.
                if (!destroyed) onFailed.accept("render-process-gone");
                return true;
            }
        });
        web.addJavascriptInterface(new Shell(), "MeeTubeAndroid");
        // A WebView entra no container ANTES do load: o NativeVideo insere a
        // SurfaceView como irma embaixo dela no mesmo pai (o L recolhe os dois).
        addView(web, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT));
        extra = new NativeVideo();
        extra.attach(web);
        web.loadUrl("file:///android_asset/meetube/index.html#" + copyKey);
    }

    public boolean dispatchKeyEvent(KeyEvent e) {
        int key = e.getKeyCode();
        // A keyboard's Enter while the page's text field has Android's
        // keyboard: the field's own, a key typed there (the page hands the
        // text over by it), where the remote's OK stays the app's (the
        // field left, it brings Android's keyboard back)
        if (typing && (key == KeyEvent.KEYCODE_ENTER || key == KeyEvent.KEYCODE_NUMPAD_ENTER)) {
            return false;
        }
        int code = lgCode(key);
        if (code == 0) {
            // Home, volume, the Assistant: the system's. Another button the page's while it asks for a shortcut's (but
            // the system's own), or where it has one: its press alone, its release kept from the system too; none
            // while the page's text field has Android's keyboard (its keys the field's)
            int other = typing ? 0 : otherCode(e);
            if (other == 0 || (asking ? systemKey(key) : Arrays.binarySearch(passed, other) < 0)) {
                return false;
            }
            if (e.getAction() == KeyEvent.ACTION_DOWN) {
                web.evaluateJavascript("window.meetubeKey&&meetubeKey(" + other + ",false," + (e.getRepeatCount() == 0) + ")", null);
            }
            return true;
        }
        // Down, with whether it is a press and not a held key's repeat
        // (Android counts those); up only for OK, as holding OK is a key
        // of its own (the page has no use for the others)
        boolean up = e.getAction() == KeyEvent.ACTION_UP;
        if (!up || code == 13) {
            web.evaluateJavascript("window.meetubeKey&&meetubeKey(" + code + "," + up + "," + (e.getRepeatCount() == 0) + ")", null);
        }
        return true;
    }

    /** The display's mode at its current resolution with this refresh rate, 0: none */
    @TargetApi(Build.VERSION_CODES.M)
    private static int modeAt(Display display, float hz) {
        Display.Mode now = display.getMode();
        for (Display.Mode m : display.getSupportedModes()) {
            if (m.getPhysicalWidth() == now.getPhysicalWidth() && m.getPhysicalHeight() == now.getPhysicalHeight()
                    && Math.abs(m.getRefreshRate() - hz) < 0.1f) {
                return m.getModeId();
            }
        }
        return 0;
    }

    /** The window's wish for a display mode (0: none): it holds while it shows, the TV goes back to its own rate after */
    @TargetApi(Build.VERSION_CODES.M)
    private void preferMode(int mode) {
        host.runOnUiThread(() -> {
            WindowManager.LayoutParams lp = host.getWindow().getAttributes();
            if (lp.preferredDisplayModeId != mode) {
                lp.preferredDisplayModeId = mode;
                host.getWindow().setAttributes(lp);
            }
        });
    }

    /** The LG remote's code for an Android key (src/core/keys.ts), 0: not the app's */
    private static int lgCode(int key) {
        if (key >= KeyEvent.KEYCODE_0 && key <= KeyEvent.KEYCODE_9) {
            return 48 + key - KeyEvent.KEYCODE_0;
        }
        switch (key) {
            case KeyEvent.KEYCODE_DPAD_LEFT: return 37;
            case KeyEvent.KEYCODE_DPAD_UP: return 38;
            case KeyEvent.KEYCODE_DPAD_RIGHT: return 39;
            case KeyEvent.KEYCODE_DPAD_DOWN: return 40;
            // (a gamepad's A and B, as a PlayStation pad's Cross and Circle: OK and Back here, Android's own fallback
            // to them never comes, the web view taking the button itself; issue #17)
            case KeyEvent.KEYCODE_BUTTON_A:
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER: return 13;
            // Esc: Back on the PC's keyboard in the emulator
            case KeyEvent.KEYCODE_BUTTON_B:
            case KeyEvent.KEYCODE_BACK:
            case KeyEvent.KEYCODE_ESCAPE: return 461;
            case KeyEvent.KEYCODE_CHANNEL_UP:
            case KeyEvent.KEYCODE_PAGE_UP: return 33;
            case KeyEvent.KEYCODE_CHANNEL_DOWN:
            case KeyEvent.KEYCODE_PAGE_DOWN: return 34;
            case KeyEvent.KEYCODE_PROG_RED: return 403;
            case KeyEvent.KEYCODE_PROG_GREEN: return 404;
            case KeyEvent.KEYCODE_PROG_YELLOW: return 405;
            case KeyEvent.KEYCODE_PROG_BLUE: return 406;
            case KeyEvent.KEYCODE_GUIDE: return 458;
            // The media keys as LG's remote sends them; play/pause in one key as the browsers' code (MeeTube Twitch
            // knew it from the web view before)
            case KeyEvent.KEYCODE_MEDIA_PLAY: return 415;
            case KeyEvent.KEYCODE_MEDIA_PAUSE: return 19;
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE: return 179;
            case KeyEvent.KEYCODE_MEDIA_REWIND: return 412;
            case KeyEvent.KEYCODE_MEDIA_FAST_FORWARD: return 417;
            case KeyEvent.KEYCODE_MEDIA_STOP: return 413;
            case KeyEvent.KEYCODE_INFO: return 457;
            // A search key (the Assistant key never comes: the system keeps it)
            case KeyEvent.KEYCODE_SEARCH:
            // (a remote's voice key, where the device's system leaves it to the app: a box without Google's Assistant,
            // issue #23)
            case KeyEvent.KEYCODE_VOICE_ASSIST: return 10084;
            default: return 0;
        }
    }

    /** The page's code of a button the remote's codes do not name (lgCode): ANDROID_KEY plus its key code, or SCAN_KEY
     * plus its scan code where Android knows no key for it; 0: none, for a button the web view gives a code of its own
     * (webKnows: it reaches the page by that, as it always did, a shortcut on it kept) or one Android makes another
     * key of where the app leaves it (fallsBack: a gamepad's A is OK, its B Back) */
    private static int otherCode(KeyEvent e) {
        int key = e.getKeyCode();
        if (key == KeyEvent.KEYCODE_UNKNOWN) {
            int scan = e.getScanCode();
            return scan > 0 ? SCAN_KEY + scan : 0;
        }
        return webKnows(key) || fallsBack(key) ? 0 : ANDROID_KEY + key;
    }

    /** A gamepad's buttons Android makes another key of where the app leaves them (its Generic.kcm: A, C, Z, Start,
     * the sticks, the numbered ones OK; B Back; X Del; Y Space; Select Menu; Mode Home; KeyCharacterMap's
     * getFallbackAction, which would tell, is hidden from apps): all but the shoulder buttons */
    private static boolean fallsBack(int key) {
        return KeyEvent.isGamepadButton(key) && !(key >= KeyEvent.KEYCODE_BUTTON_L1 && key <= KeyEvent.KEYCODE_BUTTON_R2);
    }

    /** The buttons the web view gives the page a key code of its own (Chromium's KeyboardCodeFromAndroidKeyCode, those
     * lgCode leaves): the letters, the punctuation, Space, Del, Tab, the modifiers, F1 to F12, the number pad, Home and
     * End, the media keys' Next and Previous, Bookmark, Forward, Refresh. Not Menu: the web view gives it no page
     * (Chromium's shouldPropagateKey, as Home, Back, the call keys, the camera's, the volume keys; seen on Android 16) */
    private static boolean webKnows(int key) {
        switch (key) {
            // (Chromium's table has none for these, amid those it has: some are the system's, systemKey)
            case KeyEvent.KEYCODE_SYM:
            case KeyEvent.KEYCODE_EXPLORER:
            case KeyEvent.KEYCODE_ENVELOPE:
            case KeyEvent.KEYCODE_AT:
            case KeyEvent.KEYCODE_NUM:
            case KeyEvent.KEYCODE_HEADSETHOOK:
            case KeyEvent.KEYCODE_FOCUS:
            case KeyEvent.KEYCODE_FUNCTION:
            case KeyEvent.KEYCODE_SYSRQ:
            case KeyEvent.KEYCODE_MEDIA_CLOSE:
            case KeyEvent.KEYCODE_MEDIA_EJECT:
            case KeyEvent.KEYCODE_MEDIA_RECORD:
                return false;
            case KeyEvent.KEYCODE_CLEAR:
            case KeyEvent.KEYCODE_MEDIA_NEXT:
            case KeyEvent.KEYCODE_MEDIA_PREVIOUS:
            case KeyEvent.KEYCODE_BOOKMARK:
            case KeyEvent.KEYCODE_REFRESH:
                return true;
            default:
                return key >= KeyEvent.KEYCODE_A && key <= KeyEvent.KEYCODE_PLUS
                        || key >= KeyEvent.KEYCODE_FORWARD_DEL && key <= KeyEvent.KEYCODE_NUMPAD_DOT;
        }
    }

    /** The system's own buttons, never a shortcut: Home and power, the volume and mute, the Assistant and voice, the
     * inputs, sources and tuners, Settings, notifications, the app switcher, the apps' own buttons, the profiles, the
     * brightness, a remote's pairing, the phone's call keys and camera, the screenshot, the language */
    private static boolean systemKey(int key) {
        if (key >= KeyEvent.KEYCODE_TV_TERRESTRIAL_ANALOG && key <= KeyEvent.KEYCODE_TV_INPUT_VGA_1
                || key >= KeyEvent.KEYCODE_SYSTEM_NAVIGATION_UP && key <= KeyEvent.KEYCODE_SYSTEM_NAVIGATION_RIGHT
                || key >= KeyEvent.KEYCODE_CONTACTS && key <= KeyEvent.KEYCODE_CALCULATOR
                || key >= KeyEvent.KEYCODE_VIDEO_APP_1 && key <= KeyEvent.KEYCODE_DEMO_APP_4) {
            return true;
        }
        switch (key) {
            case KeyEvent.KEYCODE_HOME:
            case KeyEvent.KEYCODE_POWER:
            case KeyEvent.KEYCODE_TV_POWER:
            case KeyEvent.KEYCODE_STB_POWER:
            case KeyEvent.KEYCODE_AVR_POWER:
            case KeyEvent.KEYCODE_SLEEP:
            case KeyEvent.KEYCODE_SOFT_SLEEP:
            case KeyEvent.KEYCODE_WAKEUP:
            case KeyEvent.KEYCODE_VOLUME_UP:
            case KeyEvent.KEYCODE_VOLUME_DOWN:
            case KeyEvent.KEYCODE_VOLUME_MUTE:
            case KeyEvent.KEYCODE_MUTE:
            case KeyEvent.KEYCODE_ASSIST:
            case KeyEvent.KEYCODE_VOICE_ASSIST:
            case KeyEvent.KEYCODE_TV_INPUT:
            case KeyEvent.KEYCODE_STB_INPUT:
            case KeyEvent.KEYCODE_AVR_INPUT:
            case KeyEvent.KEYCODE_SETTINGS:
            case KeyEvent.KEYCODE_NOTIFICATION:
            case KeyEvent.KEYCODE_APP_SWITCH:
            case KeyEvent.KEYCODE_ALL_APPS:
            case KeyEvent.KEYCODE_BRIGHTNESS_UP:
            case KeyEvent.KEYCODE_BRIGHTNESS_DOWN:
            case KeyEvent.KEYCODE_PAIRING:
            case KeyEvent.KEYCODE_PROFILE_SWITCH:
            case KeyEvent.KEYCODE_LANGUAGE_SWITCH:
            case KeyEvent.KEYCODE_CALL:
            case KeyEvent.KEYCODE_ENDCALL:
            case KeyEvent.KEYCODE_CAMERA:
            case KeyEvent.KEYCODE_FOCUS:
            case KeyEvent.KEYCODE_HEADSETHOOK:
            case KeyEvent.KEYCODE_SYSRQ:
            case KeyEvent.KEYCODE_EXPLORER:
            case KeyEvent.KEYCODE_ENVELOPE:
                return true;
            default:
                return false;
        }
    }

    /** A decoder in hardware: Android 10 says so; before, Android's own software decoders are known by name */
    private static boolean inHardware(MediaCodecInfo info) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return info.isHardwareAccelerated();
        }
        String name = info.getName().toLowerCase();
        return !name.startsWith("omx.google.") && !name.startsWith("c2.android.") && !name.contains(".sw.");
    }

    /** The TV's screen */
    private Display screen() {
        return ((DisplayManager) host.getSystemService(Context.DISPLAY_SERVICE)).getDisplay(Display.DEFAULT_DISPLAY);
    }

    /** The web view opaque again, in the page's own colour (read as a
     * value: the calls that name a colour are out of use, or newer than
     * Android 5.1) */
    public static void opaque(WebView web) {
        // Cor da pagina upstream (res/values/styles.xml: #0f0f0f), sem R do modulo.
        web.setBackgroundColor(0xFF0F0F0F);
    }

    /** What a page of the app's needs to ask other sites as the app does (the activity's page, and the page with no
     * screen that asks for the home screen's rows: HomeRefresh): its scripts and storage, the user agent the build
     * names, the page a file that asks other sites, and their cookies in its frames */
    static void asksAsApp(WebView web) {
        WebSettings s = web.getSettings();
        if (BuildConfig.USER_AGENT != null) {
            s.setUserAgentString(BuildConfig.USER_AGENT);
        }
        // Frames of other sites keep their cookies (a framed site stays signed in)
        // Beta182: conta Google persistente — aceita cookie de
        // primeira parte explicitamente e grava ja (flush), para
        // a sessao sobreviver a fechar o app/Stick.
        CookieManager cookies = CookieManager.getInstance();
        cookies.setAcceptCookie(true);
        cookies.setAcceptThirdPartyCookies(web, true);
        cookies.flush();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(true);
        otherSitesFromFile(s);
    }

    /** The page is a file of the app's own and asks other sites (the
     * broadcaster's, YouTube's): allowed by a switch Android marks as
     * out of use, with nothing in its place short of serving the page
     * from an address */
    @SuppressWarnings("deprecation")
    private static void otherSitesFromFile(WebSettings s) {
        s.setAllowUniversalAccessFromFileURLs(true);
    }

    /** The screen's lines on Android 5.1, which names no modes: by the
     * call Android marks as out of use (the size the app is drawn at
     * lacks a navigation bar's lines where a device has one) */
    @SuppressWarnings("deprecation")
    private static int realLines(Display display) {
        Point size = new Point();
        display.getRealSize(size);
        return Math.min(size.x, size.y);
    }

    /** A decoder's word on a picture's size at a frame rate (0: any), asked as Android's own player (Media3) asks it:
     * the size rounded up to the decoder's alignment (a 3840x1608 ultrawide picture is not refused for its odd lines),
     * the frame rate floored (YouTube's 60 may be 59.94, a hair over a limit), and from Android 10 the performance
     * points where it names any (what it plays: they decide, its size and rate limits otherwise). A no for a size the
     * decoder takes at some rate is not the last word: the page tries that rate as a video plays it (api/streams.ts
     * rateDoubt), so points or limits that undersell a decoder cost one trial, and ones that oversell it are caught.
     * lenient (HDR, which the page does not try): either the points or the limits saying yes is a yes, as HDR was
     * asked before the points were (a decoder whose points name 4K at 30 alone keeps its HDR at 60) */
    private static boolean sized(MediaCodecInfo.VideoCapabilities caps, int width, int height, double fps, boolean lenient) {
        int w = aligned(width, caps.getWidthAlignment());
        int h = aligned(height, caps.getHeightAlignment());
        if (fps < 1) {
            return caps.isSizeSupported(w, h);
        }
        double rate = Math.floor(fps);
        Boolean points = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ? covered(caps, w, h, (int) rate) : null;
        if (points != null && (points || !lenient)) {
            return points;
        }
        return caps.areSizeAndRateSupported(w, h, rate);
    }

    /** n rounded up to a multiple of by */
    private static int aligned(int n, int by) {
        return by > 1 ? (n + by - 1) / by * by : n;
    }

    /** Whether one of a decoder's performance points covers this size at this frame rate (null: it names none) */
    @TargetApi(Build.VERSION_CODES.Q)
    private static Boolean covered(MediaCodecInfo.VideoCapabilities caps, int width, int height, int fps) {
        List<MediaCodecInfo.VideoCapabilities.PerformancePoint> points = caps.getSupportedPerformancePoints();
        if (points == null || points.isEmpty()) {
            return null;
        }
        MediaCodecInfo.VideoCapabilities.PerformancePoint wanted = new MediaCodecInfo.VideoCapabilities.PerformancePoint(width, height, fps);
        for (MediaCodecInfo.VideoCapabilities.PerformancePoint point : points) {
            if (point.covers(wanted)) {
                return true;
            }
        }
        return false;
    }

    /** The video types the page asks about, as Android names them (videoType) */
    private static final String[] VIDEO_TYPES = { "video/avc", "video/x-vnd.on2.vp9", "video/av01" };

    /** A decoder of one of those types: whether it is in hardware, and what it takes */
    private static final class Decoder {
        final String type;
        final boolean hardware;
        final MediaCodecInfo.CodecCapabilities caps;

        Decoder(String type, boolean hardware, MediaCodecInfo.CodecCapabilities caps) {
            this.type = type;
            this.hardware = hardware;
            this.caps = caps;
        }
    }

    /** The device's video decoders, read once (the list does not change while the app runs; reading it makes an
     * object for every codec the device has, and asking one what it takes a copy of that: at every call of decodes
     * before) */
    private static volatile Decoder[] decoders;

    private static Decoder[] decoders() {
        Decoder[] list = decoders;
        if (list == null) {
            List<Decoder> found = new ArrayList<>();
            for (MediaCodecInfo info : new MediaCodecList(MediaCodecList.REGULAR_CODECS).getCodecInfos()) {
                if (info.isEncoder()) {
                    continue;
                }
                for (String type : info.getSupportedTypes()) {
                    for (String asked : VIDEO_TYPES) {
                        if (type.equalsIgnoreCase(asked)) {
                            found.add(new Decoder(asked, inHardware(info), info.getCapabilitiesForType(type)));
                        }
                    }
                }
            }
            list = decoders = found.toArray(new Decoder[0]);
        }
        return list;
    }

    /** The most lines (a picture's short side) a software decoder is trusted with: past it, hardware only (decodes) */
    private static final int SOFTWARE_LINES = 1080;

    /** Whether a decoder of this type (videoType), in hardware alone where hardware says so, takes a picture of this
     * size at this frame rate (0: any) and names each of profiles (none: whatever it names); lenient: as sized */
    private static boolean decoder(String type, boolean hardware, int[] profiles, int width, int height, double fps, boolean lenient) {
        for (Decoder d : decoders()) {
            if (!d.type.equals(type) || hardware && !d.hardware || !takes(d.caps.getVideoCapabilities(), width, height, fps, lenient)) {
                continue;
            }
            boolean all = true;
            for (int i = 0; all && i < profiles.length; i++) {
                all = names(d.caps, profiles[i]);
            }
            if (all) {
                return true;
            }
        }
        return false;
    }

    /** Android's type of a page's video codec (an MSE codec: avc1, vp9, vp09, av01) */
    private static String videoType(String codec) {
        return codec.startsWith("av01") ? "video/av01" : codec.startsWith("vp9") || codec.startsWith("vp09") ? "video/x-vnd.on2.vp9"
                : "video/avc";
    }

    /** Whether a decoder's video capabilities take a picture of this size at this frame rate (0: any); an upright
     * picture also as the same one lying: decoders name their sizes lying, 1920x1088 at most on many, and play
     * 1080x1920 all the same; Android's own player asks them so too. Not before Android 9: a TCL with Android 8.0
     * restarted whole a few seconds into Shorts (issue #30), and a decoder of that age that does not name the upright
     * size is taken at its word (a smaller copy plays) */
    private static boolean takes(MediaCodecInfo.VideoCapabilities caps, int width, int height, double fps, boolean lenient) {
        return caps != null && (sized(caps, width, height, fps, lenient) || height > width
                && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && sized(caps, height, width, fps, lenient));
    }

    /** The profiles a decoder must name to play YouTube's HDR in this codec and range (eotf: smpte2084, PQ, HDR10;
     * arib-std-b67, HLG), each of them: VP9's 10-bit profile 2, and for PQ its HDR one too (Android asks a decoder
     * that plays HDR10 in VP9 to name both); AV1's 10-bit HDR10 profile for either range (Media3 asks for it where
     * the format's colours are HDR's: io.yash.meetube.tv.Sent). None: no HDR in the codec, or before the API that
     * names the profile */
    private static int[] hdrProfiles(String type, String eotf) {
        boolean pq = "smpte2084".equals(eotf);
        if (!pq && !"arib-std-b67".equals(eotf) || Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
            return null;
        }
        if (type.equals("video/x-vnd.on2.vp9")) {
            return pq ? new int[] { MediaCodecInfo.CodecProfileLevel.VP9Profile2, MediaCodecInfo.CodecProfileLevel.VP9Profile2HDR }
                    : new int[] { MediaCodecInfo.CodecProfileLevel.VP9Profile2 };
        }
        if (type.equals("video/av01") && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            return new int[] { MediaCodecInfo.CodecProfileLevel.AV1ProfileMain10HDR10 };
        }
        return null;
    }

    /** Whether a decoder names this profile at any level */
    private static boolean names(MediaCodecInfo.CodecCapabilities caps, int profile) {
        for (MediaCodecInfo.CodecProfileLevel pl : caps.profileLevels) {
            if (pl.profile == profile) {
                return true;
            }
        }
        return false;
    }

    /** The HDR types the screen shows in its mode now (Display.HdrCapabilities' HDR_TYPE_*): the mode's own list
     * from Android 14 (the screen's list is out of use there), with the screen's list besides, which a device may
     * still fill where the mode's is empty; before Android 7.0 none */
    @SuppressWarnings("deprecation")
    private static int[] screenHdrTypes(Display display) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.N) {
            return new int[0];
        }
        Display.HdrCapabilities caps = display.getHdrCapabilities();
        int[] all = caps == null ? new int[0] : caps.getSupportedHdrTypes();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            int[] mode = display.getMode().getSupportedHdrTypes();
            int[] both = Arrays.copyOf(mode, mode.length + all.length);
            System.arraycopy(all, 0, both, mode.length, all.length);
            all = both;
        }
        return all;
    }

    /** The page's second copy (keep, kept): a power cut cannot break it, where the web view's own storage can lose
     * what was written after a write the cut broke (Android keeps the file before as a backup while it writes it anew
     * and syncs it to the disk, and goes back to the backup if a write did not end) */
    private static SharedPreferences copy(Context c) {
        return c.getSharedPreferences("page-copy", Context.MODE_PRIVATE);
    }


    /** What each page of the app's has of the shell, the one with no screen too (HomeRefresh): Android's version, the
     * home screen's cards, and the page's second copy by the key the shell gave that page (copyKey: in its address) */
    static class PageShell {
        private final Context c;
        private final String copyKey;

        PageShell(Context c, String copyKey) {
            this.c = c;
            this.copyKey = copyKey;
        }

        /** Android's release version alone ("14"), as the version check names it */
        @JavascriptInterface
        public String osVersion() {
            return Build.VERSION.RELEASE;
        }

        /** MeeTube's cards on the home screen made these (JSON, src/youtube/api/home-cards.ts), on the cards' own thread
         * (HomeCards) */
        @JavascriptInterface
        public void homeCards(String cards) {
            // Sem cards na home da TV no embutido (HomeCards fora).
        }

        /** A key the page keeps, as it is now stored there (null: removed), into its second copy (src/youtube/core/
         * store.ts), for the page that has the copy's key alone and for the page's own keys: written in the
         * background, at once */
        @JavascriptInterface
        public void keep(String key, String value, String token) {
            if (copyKey.equals(token) && key != null && key.startsWith("meetube.")) {
                copy(c).edit().putString(key, value).apply();
            }
        }

        /** The page's second copy, as JSON (each key with its value), for the page that has its key alone */
        @JavascriptInterface
        public String kept(String token) {
            return copyKey.equals(token) ? new JSONObject(copy(c).getAll()).toString() : "{}";
        }
    }

    /** The page's calls (src/core/platform.ts: AndroidShell); they come on a thread of their own */
    private class Shell extends PageShell {
        Shell() {
            super(host, copyKey);
        }

        /** The device's own kind of processor ("arm64-v8a", "armeabi-v7a"), for the APK that suits it */
        @JavascriptInterface
        public String abi() {
            return Build.SUPPORTED_ABIS[0];
        }

        /** What MeeTube TV 1.x kept of its sidebar in this app's files, every profile's (app_prefs/<profile>_sidebar_data),
         * joined by %FILE% ('' none); read only: api/oldapp.ts brings its playlists and channels over once */
        @JavascriptInterface
        public String oldSidebar() {
            File[] files = new File(host.getFilesDir(), "app_prefs").listFiles();
            StringBuilder all = new StringBuilder();
            for (File file : files != null ? files : new File[0]) {
                if (file.isFile() && file.getName().endsWith("sidebar_data") && file.length() < 200000) {
                    all.append(all.length() > 0 ? "%FILE%" : "").append(fileText(file));
                }
            }
            return all.toString();
        }

        private String fileText(File file) {
            try (InputStream in = new FileInputStream(file)) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buffer = new byte[8192];
                for (int n; (n = in.read(buffer)) > 0; ) {
                    out.write(buffer, 0, n);
                }
                return out.toString("UTF-8");
            } catch (Exception e) {
                return "";
            }
        }

        /** What MeeTube TV 1.x kept of its signed-in accounts in this app's files ('' none: a new install, or nothing
         * there); read only: api/oldapp.ts takes the sign-in from it once */
        @JavascriptInterface
        public String oldAccounts() {
            File file = new File(host.getFilesDir(), "global_prefs/media_service_account_data");
            if (!file.isFile() || file.length() > 200000) {
                return "";
            }
            try (InputStream in = new FileInputStream(file)) {
                ByteArrayOutputStream out = new ByteArrayOutputStream();
                byte[] buffer = new byte[8192];
                for (int n; (n = in.read(buffer)) > 0; ) {
                    out.write(buffer, 0, n);
                }
                return out.toString("UTF-8");
            } catch (Exception e) {
                return "";
            }
        }

        /** Sem @JavascriptInterface de proposito (beta181): a pagina
         * so checa versao nova se shell.update existir
         * (hasVersionCheck no update.ts upstream); quem atualiza o
         * MeeTube embutido e o Mosaico, entao a checagem fica
         * desligada e a tela morta de update nunca volta. */
        public void update(String url) {
        }

        /** MeeTune (MeeTune.java): the version installed ("" none, "no": this device cannot run it), its APK
         * downloaded and installed as update does, and the way to it */
        @JavascriptInterface
        public String meetune() {
            return "no";
        }

        @JavascriptInterface
        public void getMeetune(String url) {
        }

        @JavascriptInterface
        public void openMeetune(String account) {
        }

        /** The settings in a file (src/core/platform.ts), for the page that has the copy's key alone */
        @JavascriptInterface
        public void backup(String text, String token) {
            // Sem backup em arquivo no embutido (exigiria storage amplo).
            if (copyKey.equals(token)) backedUpNone();
        }

        @JavascriptInterface
        public void findBackup(String token) {
            if (copyKey.equals(token)) backedUpNone();
        }

        @JavascriptInterface
        public void seeFiles(String token) {
        }

        private void backedUpNone() {
            host.runOnUiThread(() -> web.evaluateJavascript(
                    "window.meetubeBackup&&meetubeBackup(\"none\",\"\")", null));
        }

        /** The YouTube link the app was opened with, once ("" when none or given already) */
        @JavascriptInterface
        public String link() {
            // Canal de teste do Mosaico: o host entrega o link da live
            // uma vez e a página abre direto nela (openLink/castPlay).
            String link = pendingLink;
            pendingLink = "";
            return link == null ? "" : link;
        }

        /** The device has a small window for a video (Picture in picture), and the page's choice of it */
        @JavascriptInterface
        public boolean canPip() {
            return false;
        }

        @JavascriptInterface
        public void pipOnHome(boolean on) {
        }

        @JavascriptInterface
        public void playOnHome(boolean on) {
        }

        /** The viewer asks for it from the player's menu */
        @JavascriptInterface
        public void pip() {
        }

        /** Legacy mode (Mode): whether this device has it, and the way to it */
        @JavascriptInterface
        public boolean hasLegacy() {
            return false;
        }

        @JavascriptInterface
        public void legacy() {
        }

        @JavascriptInterface
        public void exit() {
            // Na raiz a pagina pede pra sair: o host fecha o slot e volta pra home.
            host.runOnUiThread(onExit);
        }

        @JavascriptInterface
        public void homeRows(String rows) {
        }

        @JavascriptInterface
        public String homeLink() {
            return "";
        }

        @JavascriptInterface
        public boolean listen() {
            return false;
        }

        /** Listening in the app, by the device's speech service (hearHere), its progress told to the page (a page that
         * shows it: window.meetubeListening); its microphone permission asked once where not granted. No such service:
         * the voice screen over the app, as listen() */
        @JavascriptInterface
        public boolean listenHere() {
            return false;
        }

        /** The listening in the app stopped (the page's Back): nothing is said to the page after it */
        @JavascriptInterface
        public void stopListening() {
        }

        /** The screen at hz (0: the TV's own rate again, after a video). always: the app's own setting is on, whatever the
         * TV's says (issue #56); else only where the TV's own setting lets apps switch it (Android 12) */
        @JavascriptInterface
        public boolean preferFrameRate(float hz, boolean always) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
                return false;
            }
            if (hz <= 0) {
                preferMode(0);
                return true;
            }
            Display display = screen();
            if (Math.abs(display.getMode().getRefreshRate() - hz) < 0.1f) {
                return true;
            }
            // A switch blacks the screen a moment (this HDMI has no seamless
            // one), and again on leaving: only when the user asked for it
            if (!always && (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || host.getSystemService(DisplayManager.class)
                    .getMatchContentFrameRateUserPreference() != DisplayManager.MATCH_CONTENT_FRAMERATE_ALWAYS)) {
                return false;
            }
            // (a TV without the rate itself shows each frame evenly at twice it too: 24 at 48)
            int mode = modeAt(display, hz);
            if (mode == 0) {
                mode = modeAt(display, hz * 2);
            }
            // (none: the TV's own rate, not the one the video before asked for)
            preferMode(mode);
            return mode != 0;
        }

        /** Whether a decoder here plays this video codec (an MSE codec: avc1, vp9, av01) at this size and frame rate
         * (0: any): the page's one word on the sizes this device gets (the display does not cap them). AV1, and any
         * size past SOFTWARE_LINES, only in hardware: in software they are too slow for a TV box, whatever the decoder
         * names (4K VP9 in the emulator's software decoder dropped frames, 2026-11-02) */
        @JavascriptInterface
        public boolean decodes(String codec, int width, int height, double fps) {
            String type = videoType(codec);
            // (an upright picture before Android 9, as takes: asked of the hardware where the device has one for the
            // codec, the player's own choice; Android's software decoder takes any size and would say yes for it)
            boolean old = height > width && Build.VERSION.SDK_INT < Build.VERSION_CODES.P && decoder(type, true, new int[0], 640, 360, 0, false);
            return decoder(type, old || type.equals("video/av01") || Math.min(width, height) > SOFTWARE_LINES, new int[0], width, height, fps, false);
        }

        /** The HDR ranges the screen shows in its mode now (src/core/platform.ts hdrTypes): hdr10, hlg, hdr10+, dv,
         * commas between ("": none, and before Android 7.0). On an HDMI device it is the TV's own word (its EDID), so
         * the page asks again when the app comes back to the front */
        @JavascriptInterface
        public String hdrTypes() {
            StringBuilder names = new StringBuilder();
            for (int type : screenHdrTypes(screen())) {
                String name = type == Display.HdrCapabilities.HDR_TYPE_HDR10 ? "hdr10" : type == Display.HdrCapabilities.HDR_TYPE_HLG ? "hlg"
                        : type == Display.HdrCapabilities.HDR_TYPE_HDR10_PLUS ? "hdr10+"
                        : type == Display.HdrCapabilities.HDR_TYPE_DOLBY_VISION ? "dv" : null;
                if (name != null && (',' + names.toString() + ',').indexOf(',' + name + ',') < 0) {
                    names.append(names.length() > 0 ? "," : "").append(name);
                }
            }
            return names.toString();
        }

        /** Whether a decoder in hardware plays this video codec (vp9, vp09, av01) in HDR in range eotf (smpte2084,
         * arib-std-b67): it names the codec's HDR profiles for the range (hdrProfiles), and takes the size at the
         * frame rate (0: any), as decodes. Software decoders are left out: 10-bit 4K is too much for a TV box's
         * processor */
        @JavascriptInterface
        public boolean decodesHdr(String codec, String eotf, int width, int height, double fps) {
            String type = videoType(codec);
            int[] profiles = hdrProfiles(type, eotf);
            return profiles != null && decoder(type, true, profiles, width, height, fps, true);
        }

        /** Which build this is: "standard", or "with_legacy" (Legacy mode inside): api/update.ts */
        @JavascriptInterface
        public String kind() {
            return "standard";
        }

        @JavascriptInterface
        public void netAnew() {
            Net.anew();
        }

        @JavascriptInterface
        public void keepScreenOn(boolean on) {
            host.runOnUiThread(() -> web.setKeepScreenOn(on));
        }

        /** Android's own keyboard for the page's text field that has the
         * focus (the page asks: a focus a script gives brings none), or
         * put away; what was asked before and has not run yet is dropped
         * (a field left at once gets no keyboard after it). Its own Back
         * puts it away with nothing told: the page learns of that by the
         * next OK or arrow that reaches it, which the keyboard would have
         * taken */
        @JavascriptInterface
        public void keyboard(boolean shown) {
            typing = shown;
            web.removeCallbacks(showKeyboard);
            web.removeCallbacks(hideKeyboard);
            web.post(shown ? showKeyboard : hideKeyboard);
        }

        @JavascriptInterface
        public String device() {
            return Build.MANUFACTURER + " " + Build.MODEL + ", Android " + Build.VERSION.RELEASE;
        }

        /** The logos the home screen can show the app with: their ids, commas between ("": this app has one entry) */
        @JavascriptInterface
        public String homeLogos() {
            return "";
        }

        /** The page asks for this logo on the home screen: shown once the app is off the screen (onStop). False:
         * there is no entry of it */
        @JavascriptInterface
        public boolean setHomeLogo(String id) {
            return false;
        }

        @JavascriptInterface
        public boolean canListen() {
            return false;
        }

        /** The display's mode for Stats for nerds, as JSON (src/core/platform.ts display): hz, width, height, rates
         * (the modes' at this size), match (the user's match-content-frame-rate choice), asked (the rate this window
         * asks for, 0 none); what the API level does not tell is left out */
        @JavascriptInterface
        public String display() {
            JSONObject o = new JSONObject();
            try {
                Display display = screen();
                o.put("hz", display.getRefreshRate());
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    Display.Mode now = display.getMode();
                    o.put("width", now.getPhysicalWidth());
                    o.put("height", now.getPhysicalHeight());
                    int asked = host.getWindow().getAttributes().preferredDisplayModeId;
                    JSONArray rates = new JSONArray();
                    for (Display.Mode m : display.getSupportedModes()) {
                        if (m.getPhysicalWidth() == now.getPhysicalWidth() && m.getPhysicalHeight() == now.getPhysicalHeight()) {
                            rates.put((double) m.getRefreshRate());
                        }
                        if (asked != 0 && m.getModeId() == asked) {
                            o.put("asked", m.getRefreshRate());
                        }
                    }
                    o.put("rates", rates);
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    int match = host.getSystemService(DisplayManager.class).getMatchContentFrameRateUserPreference();
                    o.put("match", match == DisplayManager.MATCH_CONTENT_FRAMERATE_ALWAYS ? "always"
                            : match == DisplayManager.MATCH_CONTENT_FRAMERATE_SEAMLESSS_ONLY ? "seamless"
                            : match == DisplayManager.MATCH_CONTENT_FRAMERATE_NEVER ? "never" : "unknown");
                }
            } catch (JSONException e) {
                // (a rate that is not a number: what was put so far)
            }
            return o.toString();
        }

        /** The buttons the page takes of those the remote's codes do not name: while it asks for a shortcut's (Settings ›
         * Shortcuts) every one but the system's own, else those with a shortcut, its codes, commas between ('' none):
         * the others stay the system's. A new page starts with none, as the shell does (the page tells it so before it
         * goes: MeeTube TV's restartApp) */
        @JavascriptInterface
        public void takeKeys(boolean on, String codes) {
            int[] list = new int[0];
            if (codes != null && !codes.isEmpty()) {
                String[] parts = codes.split(",");
                list = new int[parts.length];
                for (int i = 0; i < parts.length; i++) {
                    try {
                        list[i] = Integer.parseInt(parts[i].trim());
                    } catch (NumberFormatException e) {
                        list[i] = 0;
                    }
                }
                Arrays.sort(list);
            }
            passed = list;
            asking = on;
        }

        /** Android's name of a key code ("KEYCODE_MEDIA_RECORD"; the number for one it does not name): the page names
         * a shortcut's button by it */
        @JavascriptInterface
        public String keyCodeName(int key) {
            return KeyEvent.keyCodeToString(key);
        }

        @JavascriptInterface
        public int screenHeight() {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) {
                return realLines(screen());
            }
            // (The largest mode: the UI often runs at 1080p on a 4K TV)
            int most = 0;
            for (Display.Mode m : screen().getSupportedModes()) {
                most = Math.max(most, Math.min(m.getPhysicalWidth(), m.getPhysicalHeight()));
            }
            return most;
        }
    }
}
