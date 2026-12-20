package br.com.mosaicotv;

import android.annotation.SuppressLint;
import android.content.Context;
import android.graphics.Color;
import android.net.http.SslError;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.SslErrorHandler;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import java.net.URI;
import java.util.Locale;

/**
 * YouTube interno opcional (Fase 4): a interface de TV do YouTube
 * (youtube.com/tv, leanback) numa WebView tela cheia dentro do
 * Mosaico, para os alertas do Argos recolherem o vídeo em L como
 * em qualquer canal — a grade encolhe, a página não recarrega.
 *
 * Só entra com o toggle ligado (YouTubeSettings, padrão desligado);
 * desligado, o botão continua abrindo o aplicativo da TV. Se a
 * página não carregar (erro no frame principal, HTTP de erro, SSL
 * ou watchdog), quem chama é avisado uma vez e oferece o caminho
 * externo — nunca uma tela morta em silêncio.
 *
 * Cookies persistem (login da conta Google sobrevive a fechar e
 * reabrir): CookieManager aceita cookies da página e de terceiros
 * (o login mora em accounts.google.com) e grava no fechamento.
 * Navegação só para YouTube/Google (allowlist pura, testada);
 * qualquer outro destino é bloqueado aqui dentro, sem abrir
 * navegador nem aplicativo por conta própria.
 *
 * Lifecycle igual ao YouTubeTilePlayer: criado para uma abertura e
 * destruído por close() (Voltar na raiz, Voltar longo, onStop),
 * para nenhum player sobreviver à activity parada.
 */
final class YouTubeLeanbackPlayer implements InternalYouTubePlayer {
    interface Listener {
        /** A página não abriu; a activity fecha e oferece o externo. */
        void onFailed(String reason);
    }

    private static final String TAG = "MosaicoYouTubeTv";

    /** Interface de TV (leanback) do YouTube. */
    static final String LEANBACK_URL = "https://www.youtube.com/tv";

    /**
     * User-Agent de smart-TV: é ele que faz o youtube.com/tv servir
     * a interface leanback em vez de redirecionar para a web comum.
     * Constante isolada de propósito — se o YouTube passar a recusar
     * este UA, a troca é só aqui (e a falha cai no fallback externo
     * honesto, nunca numa tela quebrada).
     */
    static final String USER_AGENT =
            "Mozilla/5.0 (SMART-TV; Linux; Tizen 7.0) "
                    + "AppleWebKit/537.36 (KHTML, like Gecko) "
                    + "SamsungBrowser/6.0 Chrome/120.0.6099.254 "
                    + "TV Safari/537.36";

    /** Sem terminar o primeiro carregamento neste prazo = falha. */
    static final int LOAD_TIMEOUT_MS = 30_000;

    private final WebView webView;
    private Listener listener;
    private boolean closed;
    private boolean failed;
    private boolean loaded;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable loadWatchdog = () -> {
        if (!loaded) fail("timeout");
    };

    @SuppressLint("SetJavaScriptEnabled")
    YouTubeLeanbackPlayer(Context context, Listener listener) {
        this.listener = listener;
        webView = new WebView(context);
        webView.setBackgroundColor(Color.BLACK);
        webView.setKeepScreenOn(true);
        webView.setFocusable(true);
        webView.setFocusableInTouchMode(true);

        CookieManager cookies = CookieManager.getInstance();
        cookies.setAcceptCookie(true);
        cookies.setAcceptThirdPartyCookies(webView, true);

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setUserAgentString(USER_AGENT);
        settings.setMediaPlaybackRequiresUserGesture(false);
        settings.setCacheMode(WebSettings.LOAD_DEFAULT);
        settings.setSupportMultipleWindows(false);
        settings.setJavaScriptCanOpenWindowsAutomatically(false);
        settings.setBuiltInZoomControls(false);
        settings.setDisplayZoomControls(false);

        webView.setWebChromeClient(new WebChromeClient());
        webView.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(
                    WebView view, WebResourceRequest request) {
                return !isAllowedUrl(
                        request.getUrl() == null
                                ? null : request.getUrl().toString());
            }

            @SuppressWarnings("deprecation")
            @Override public boolean shouldOverrideUrlLoading(
                    WebView view, String url) {
                return !isAllowedUrl(url);
            }

            @Override public void onPageFinished(WebView view, String url) {
                if (closed || failed) return;
                loaded = true;
                handler.removeCallbacks(loadWatchdog);
                CookieManager.getInstance().flush();
            }

            @Override public void onReceivedError(
                    WebView view, WebResourceRequest request,
                    WebResourceError error) {
                if (!request.isForMainFrame()) return;
                int code = error == null ? 0 : error.getErrorCode();
                // Só códigos de rede inequívocos fecham: navegação
                // interrompida por outra (redirect/Voltar) pode vir
                // como código genérico e não é falha de abertura —
                // quem cobre página que nunca termina é o watchdog.
                if (code == WebViewClient.ERROR_HOST_LOOKUP
                        || code == WebViewClient.ERROR_CONNECT
                        || code == WebViewClient.ERROR_TIMEOUT
                        || code == WebViewClient.ERROR_IO
                        || code == WebViewClient.ERROR_FAILED_SSL_HANDSHAKE
                        || code == WebViewClient.ERROR_TOO_MANY_REQUESTS
                        || code == WebViewClient.ERROR_REDIRECT_LOOP
                        || code == WebViewClient.ERROR_BAD_URL) {
                    fail("erro_" + code);
                }
            }

            @Override public void onReceivedHttpError(
                    WebView view, WebResourceRequest request,
                    WebResourceResponse response) {
                if (!request.isForMainFrame() || response == null) return;
                int status = response.getStatusCode();
                // 403 aqui é o YouTube recusando o cliente: fallback
                // externo honesto em vez de página de erro presa.
                if (status >= 400) fail("http_" + status);
            }

            @Override public void onReceivedSslError(
                    WebView view, SslErrorHandler sslHandler,
                    SslError error) {
                sslHandler.cancel();
                fail("ssl");
            }
        });
    }

    @Override public View view() {
        return webView;
    }

    /** Carrega o leanback e fica com o foco do controle. */
    @Override public void start() {
        if (closed || failed) return;
        webView.requestFocus();
        handler.removeCallbacks(loadWatchdog);
        handler.postDelayed(loadWatchdog, LOAD_TIMEOUT_MS);
        webView.loadUrl(LEANBACK_URL);
    }

    @Override public boolean canGoBack() {
        return !closed && webView.canGoBack();
    }

    @Override public void goBack() {
        if (canGoBack()) webView.goBack();
    }

    boolean failed() {
        return failed;
    }

    private void fail(String reason) {
        if (closed || failed) return;
        failed = true;
        handler.removeCallbacks(loadWatchdog);
        Log.w(TAG, "YouTube interno não abriu: " + reason);
        try {
            webView.stopLoading();
        } catch (Exception ignored) {
            // WebView já desanexada.
        }
        Listener current = listener;
        if (current != null) current.onFailed(reason);
    }

    /** Mesmo fechamento do YouTubeTilePlayer, com flush dos cookies
     * antes de destruir para o login persistir. Idempotente. */
    @Override public void close() {
        if (closed) return;
        closed = true;
        listener = null;
        handler.removeCallbacksAndMessages(null);
        try {
            CookieManager.getInstance().flush();
        } catch (Exception ignored) {
            // Sem CookieManager, nada a gravar.
        }
        try {
            webView.stopLoading();
            webView.loadUrl("about:blank");
        } catch (Exception ignored) {
            // WebView já desanexada.
        }
        ViewGroup parent = (ViewGroup) webView.getParent();
        if (parent != null) parent.removeView(webView);
        webView.destroy();
    }

    /**
     * Allowlist de navegação, pura/testável: só HTTPS para
     * YouTube/Google (leanback, login em accounts.*, consentimento
     * e os domínios regionais google.com.br/youtube.com.br).
     * Qualquer outro esquema/host — inclusive intent:// e hosts
     * que só contêm "youtube"/"google" no nome — fica bloqueado.
     */
    static boolean isAllowedUrl(String url) {
        if (url == null) return false;
        URI uri;
        try {
            uri = new URI(url.trim());
        } catch (Exception invalid) {
            return false;
        }
        if (!"https".equalsIgnoreCase(uri.getScheme())) return false;
        String host = uri.getHost();
        if (host == null) return false;
        host = host.toLowerCase(Locale.ROOT);
        return isDomainOrSubdomain(host, "youtube.com")
                || isDomainOrSubdomain(host, "youtube-nocookie.com")
                || isDomainOrSubdomain(host, "youtu.be")
                || isDomainOrSubdomain(host, "google.com")
                || isDomainOrSubdomain(host, "googleapis.com")
                || isDomainOrSubdomain(host, "googlevideo.com")
                || isRegionalDomain(host, "youtube")
                || isRegionalDomain(host, "google");
    }

    private static boolean isDomainOrSubdomain(String host, String domain) {
        return host.equals(domain) || host.endsWith("." + domain);
    }

    /** youtube.com.br, accounts.google.co.uk etc.: o rótulo da marca
     * seguido só de sufixo de país, nunca de outro domínio. */
    private static boolean isRegionalDomain(String host, String brand) {
        String[] labels = host.split("\\.");
        for (int index = 0; index < labels.length; index++) {
            if (!labels[index].equals(brand)) continue;
            int suffix = labels.length - index - 1;
            if (suffix == 1) {
                // google.br / youtube.de
                return labels[index + 1].length() == 2;
            }
            if (suffix == 2) {
                // google.com.br / google.co.uk — nunca google.evil.com
                String middle = labels[index + 1];
                return (middle.equals("com") || middle.equals("co")
                        || middle.equals("net") || middle.equals("org"))
                        && labels[index + 2].length() == 2;
            }
            return false;
        }
        return false;
    }
}
