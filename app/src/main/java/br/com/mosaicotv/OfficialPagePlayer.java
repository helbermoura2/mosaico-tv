package br.com.mosaicotv;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.graphics.Bitmap;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.net.http.SslError;
import android.webkit.CookieManager;
import android.webkit.GeolocationPermissions;
import android.webkit.PermissionRequest;
import android.webkit.SslErrorHandler;
import android.webkit.ValueCallback;
import android.webkit.WebResourceResponse;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import java.util.function.Consumer;

/**
 * Página oficial da emissora embutida (TV Aberta trial,
 * 2026-12-24): Globo/Band/SBT/Record e reserva de
 * RedeTV/Gazeta/TV Brasil sem live no motor.
 *
 * É a página de verdade da emissora — login gratuito dela
 * (cookies persistem entre aberturas), anúncios dela ficam,
 * DRM dela manda. Nada de restream: a URL vem da allowlist
 * fechada de {@link TvAbertaChannels}.
 *
 * Controle: fora do modo controle, o controle é do Mosaico
 * (setas trocam de canal, OK abre o menu, Voltar sai), igual
 * a qualquer canal; o menu oferece "Controlar página oficial"
 * para navegar/fazer login com o controle, e Voltar devolve
 * o controle ao Mosaico. O L do Argos desenha por cima, sem
 * contato com o controle, como em toda superfície.
 *
 * Uma página por vez, SÓ em tela cheia (login/DRM/peso no
 * Fire Stick de 2 GB): nunca na quadra do mosaico 2/3/4 nem
 * carregando na prévia de Canais/home — quem chama garante a
 * superfície, aqui a WebView é endurecida: navegação só
 * HTTPS (intent:/file:/data:/http bloqueados), sem acesso a
 * arquivo/conteúdo local, sem bridge JavaScript para a
 * página, permissão e seletor de arquivo negados, erro de
 * SSL cancela e processo de renderização morto falha honesto.
 */
final class OfficialPagePlayer {
    interface Listener {
        default void onFailed(String reason) {
        }
    }

    private final Activity activity;
    private final WebView webView;
    private final String url;
    private Consumer<String> showStatus;
    private Listener listener;
    private boolean audible;
    private boolean closed;
    private boolean loaded;
    private boolean failed;
    private View customView;
    private WebChromeClient.CustomViewCallback customCallback;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable muteTick = new Runnable() {
        @Override public void run() {
            if (closed) return;
            applyAudible();
            handler.postDelayed(this, 2_000L);
        }
    };

    @SuppressLint("SetJavaScriptEnabled")
    OfficialPagePlayer(Activity activity, String url,
                       Consumer<String> showStatus, Listener listener) {
        String allowed = TvAbertaChannels.BAND_EMBED.equals(url)
                ? url : TvAbertaChannels.allowedPageUrl(url);
        if (allowed.isEmpty())
            throw new IllegalArgumentException("Página fora da allowlist oficial");
        this.activity = activity;
        this.url = allowed;
        this.showStatus = showStatus;
        this.listener = listener;
        webView = new WebView(activity);
        webView.setKeepScreenOn(true);
        webView.setFocusable(false);
        webView.setFocusableInTouchMode(false);
        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);
        settings.setSupportZoom(false);
        // Endurecimento: a página da emissora não lê arquivo
        // nem conteúdo local, não mistura HTTP e não recebe
        // bridge JavaScript nenhuma do Mosaico.
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setAllowFileAccessFromFileURLs(false);
        settings.setAllowUniversalAccessFromFileURLs(false);
        settings.setMixedContentMode(
                WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O)
            settings.setSafeBrowsingEnabled(true);
        // Login da emissora persiste: cookies de primeira e
        // terceira parte (SSO da Conta Globo/Bandplay).
        CookieManager cookies = CookieManager.getInstance();
        cookies.setAcceptCookie(true);
        cookies.setAcceptThirdPartyCookies(webView, true);
        webView.setWebChromeClient(new WebChromeClient() {
            @Override public void onShowCustomView(
                    View view, CustomViewCallback callback) {
                // Vídeo HTML5 em tela cheia dentro do tile: o
                // L continua por cima na raiz do Mosaico.
                hideCustomView();
                customView = view;
                customCallback = callback;
                ViewGroup parent = (ViewGroup) webView.getParent();
                if (parent != null) {
                    parent.addView(view, new ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT));
                }
            }

            @Override public void onHideCustomView() {
                hideCustomView();
            }

            @Override public void onPermissionRequest(
                    PermissionRequest request) {
                // Câmera/microfone/etc.: negado. Só o ID de
                // mídia protegida (DRM da própria emissora)
                // passa, senão o player dela não abre.
                String[] resources = request.getResources();
                if (resources.length == 1
                        && PermissionRequest
                                .RESOURCE_PROTECTED_MEDIA_ID
                                .equals(resources[0]))
                    request.grant(resources);
                else
                    request.deny();
            }

            @Override public boolean onShowFileChooser(
                    WebView view,
                    ValueCallback<android.net.Uri[]> callback,
                    FileChooserParams params) {
                // Sem seletor de arquivo na página oficial.
                if (callback != null) callback.onReceiveValue(null);
                return true;
            }

            @Override public void onGeolocationPermissionsShowPrompt(
                    String origin,
                    GeolocationPermissions.Callback callback) {
                callback.invoke(origin, false, false);
            }
        });
        webView.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(
                    WebView view, WebResourceRequest request) {
                // Só HTTPS navega (SSO da emissora incluso);
                // intent:/file:/data:/http e afins morrem aqui,
                // sem sair para outro app nem tela morta.
                if (request.isForMainFrame() && TvAbertaChannels.BAND_EMBED.equals(url))
                    return !url.equals(request.getUrl().toString());
                return !TvAbertaChannels.allowedNavigationUrl(
                        request.getUrl().toString());
            }

            @SuppressWarnings("deprecation")
            @Override public boolean shouldOverrideUrlLoading(
                    WebView view, String pageUrl) {
                if (TvAbertaChannels.BAND_EMBED.equals(url)) return !url.equals(pageUrl);
                return !TvAbertaChannels.allowedNavigationUrl(pageUrl);
            }

            @Override public WebResourceResponse shouldInterceptRequest(
                    WebView view, WebResourceRequest request) {
                String scheme = request.getUrl().getScheme();
                if (scheme != null && (scheme.equalsIgnoreCase("file")
                        || scheme.equalsIgnoreCase("content")
                        || scheme.equalsIgnoreCase("intent"))) {
                    return new WebResourceResponse(
                            "text/plain", "utf-8", null);
                }
                return null;
            }

            @Override public void onReceivedSslError(
                    WebView view, SslErrorHandler handler,
                    SslError error) {
                handler.cancel();
                failHonestly();
            }

            @Override public boolean onRenderProcessGone(
                    WebView view, android.webkit.RenderProcessGoneDetail detail) {
                // Processo morto (memória no Stick de 2 GB):
                // falha honesta, OK recria a página do zero.
                failHonestly();
                return true;
            }

            @Override public void onPageStarted(
                    WebView view, String pageUrl, Bitmap favicon) {
                loaded = false;
                if (showStatus != null)
                    showStatus.accept("Carregando transmissão…");
            }

            @Override public void onPageFinished(
                    WebView view, String pageUrl) {
                loaded = true;
                failed = false;
                if (showStatus != null) showStatus.accept("");
                applyAudible();
            }

            @Override public void onReceivedError(
                    WebView view, WebResourceRequest request,
                    WebResourceError error) {
                if (request.isForMainFrame() && !loaded && !closed)
                    failHonestly();
            }
        });
    }

    View view() {
        return webView;
    }

    String url() {
        return url;
    }

    boolean failed() {
        return failed;
    }

    void start() {
        if (showStatus != null)
            showStatus.accept("Carregando transmissão…");
        if (TvAbertaChannels.BAND_EMBED.equals(url)) {
            handler.removeCallbacks(bandTimeout);
            handler.postDelayed(bandTimeout, 25_000L);
        }
        webView.loadUrl(url);
        handler.removeCallbacks(muteTick);
        handler.postDelayed(muteTick, 2_000L);
    }

    void retry() {
        // Depois de processo morto/SSL a WebView não revive:
        // quem chama recria o player (startPlayer) quando
        // failed(); aqui só recarrega página viva.
        if (closed || failed) return;
        start();
    }

    private void failHonestly() {
        if (closed) return;
        failed = true;
        loaded = false;
        if (showStatus != null) showStatus.accept(
                "Transmissão indisponível · OK tenta de novo");
        if (listener != null) listener.onFailed("page_error");
    }

    /** Modo controle: setas/OK vão para a página (login). */
    boolean focusControls() {
        if (closed || failed) return false;
        webView.setFocusable(true);
        webView.setFocusableInTouchMode(true);
        return webView.requestFocus();
    }

    void leaveControls() {
        webView.clearFocus();
        webView.setFocusable(false);
        webView.setFocusableInTouchMode(false);
    }

    boolean canGoBack() {
        return !closed && !failed && webView.canGoBack();
    }

    void goBack() {
        if (!closed && !failed) webView.goBack();
    }

    void setAudible(boolean audible) {
        this.audible = audible;
        applyAudible();
    }

    private final Runnable bandTimeout = this::failHonestly;

    private void applyAudible() {
        if (closed) return;
        // Beta170: extrai o player oficial e preenche a
        // WebView inteira (quadrante ou tela cheia), sem o
        // site/vitrine em volta — ver TvAbertaPlayerScript.
        try {
            if (TvAbertaChannels.BAND_EMBED.equals(url)) {
                // O embed já preenche a quadra e controla a própria transmissão.
                webView.evaluateJavascript("(function(){var v=document.querySelector('video');"
                        + "if(!v)return false;v.muted=" + !audible + ";"
                        + "if(v.paused)v.play().catch(function(){});"
                        + "return !v.paused && v.readyState>=2 && v.videoWidth>0;})()",
                        result -> {
                            if ("true".equals(result)) handler.removeCallbacks(bandTimeout);
                        });
                return;
            }
            webView.evaluateJavascript(
                    TvAbertaPlayerScript.script(audible), null);
        } catch (Exception ignored) {
            // Página ainda carregando; o tick reaplica.
        }
    }

    private void hideCustomView() {
        if (customView != null) {
            ViewGroup parent = (ViewGroup) customView.getParent();
            if (parent != null) parent.removeView(customView);
            customView = null;
        }
        if (customCallback != null) {
            try {
                customCallback.onCustomViewHidden();
            } catch (Exception ignored) {
                // Callback já encerrado pela página.
            }
            customCallback = null;
        }
    }

    void close() {
        if (closed) return;
        closed = true;
        handler.removeCallbacksAndMessages(null);
        // Beta209: GONE antes de remover/destruir.
        webView.setVisibility(View.GONE);
        hideCustomView();
        try {
            CookieManager.getInstance().flush();
            webView.stopLoading();
            webView.loadUrl("about:blank");
        } catch (Exception ignored) {
            // WebView já destacada.
        }
        ViewGroup parent = (ViewGroup) webView.getParent();
        if (parent != null) parent.removeView(webView);
        webView.destroy();
    }
}
