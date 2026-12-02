package br.com.mosaicotv;

import android.app.Activity;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.webkit.CookieManager;
import android.webkit.RenderProcessGoneDetail;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Collections;

public final class YoutubeActivity extends Activity {
    private static final String TV_URL = "https://www.youtube.com/tv";
    private static final String WEB_URL = "https://m.youtube.com/";
    private static final String TV_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 12; TV) AppleWebKit/537.36 "
                    + "(KHTML, like Gecko) Cobalt/25.lts.1.1034942-gold Safari/537.36";

    private FrameLayout screen;
    private WebView web;
    private LinearLayout notice;
    private View fullscreen;
    private WebChromeClient.CustomViewCallback fullscreenCallback;
    private boolean tvMode = true;
    private String standardUserAgent;
    private String adFilter = "";

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        screen = new FrameLayout(this);
        screen.setBackgroundColor(Color.BLACK);
        setContentView(screen);
        restoreImmersive();
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        try (InputStream input = getAssets().open("youtube-ad-filter.js");
             ByteArrayOutputStream buffer = new ByteArrayOutputStream()) {
            byte[] bytes = new byte[4096];
            int read;
            while ((read = input.read(bytes)) != -1) buffer.write(bytes, 0, read);
            adFilter = new String(buffer.toByteArray(), StandardCharsets.UTF_8);
        } catch (IOException error) {
            android.util.Log.w("MosaicoYouTube", "Filtro local indisponível", error);
        }
        openYoutube(true);
    }

    private void restoreImmersive() {
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    private void openYoutube(boolean forTv) {
        clearNotice();
        tvMode = forTv;
        if (web == null) {
            try {
                createWebView();
            } catch (RuntimeException error) {
                showProblem("O navegador interno desta TV está indisponível.", false);
                return;
            }
        }
        web.getSettings().setUserAgentString(tvMode ? TV_USER_AGENT : standardUserAgent);
        web.loadUrl(tvMode ? TV_URL : WEB_URL);
        web.requestFocus();
    }

    @SuppressWarnings("SetJavaScriptEnabled")
    private void createWebView() {
        web = new WebView(this);
        web.setBackgroundColor(Color.BLACK);
        web.setFocusable(true);
        web.setFocusableInTouchMode(true);
        WebSettings settings = web.getSettings();
        standardUserAgent = settings.getUserAgentString();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setUseWideViewPort(true);
        settings.setLoadWithOverviewMode(true);
        settings.setAllowFileAccess(false);
        settings.setAllowContentAccess(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
        settings.setMediaPlaybackRequiresUserGesture(false);
        CookieManager.getInstance().setAcceptCookie(true);
        web.setWebViewClient(new YoutubeBrowser());
        if (!adFilter.isEmpty() && WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            WebViewCompat.addDocumentStartJavaScript(web, adFilter,
                    Collections.singleton("https://*.youtube.com"));
        }
        web.setWebChromeClient(new WebChromeClient() {
            @Override public void onShowCustomView(View view, CustomViewCallback callback) {
                if (fullscreen != null) {
                    callback.onCustomViewHidden();
                    return;
                }
                fullscreen = view;
                fullscreenCallback = callback;
                web.setVisibility(View.INVISIBLE);
                screen.addView(view, new FrameLayout.LayoutParams(-1, -1));
                view.requestFocus();
                restoreImmersive();
            }

            @Override public void onHideCustomView() {
                closeFullscreen();
            }
        });
        screen.addView(web, new FrameLayout.LayoutParams(-1, -1));
    }

    private final class YoutubeBrowser extends WebViewClient {
        @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
            return request.isForMainFrame() && !isYoutube(request.getUrl());
        }

        @Override public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
            String host = request.getUrl().getHost();
            if (request.isForMainFrame() || host == null) return null;
            host = host.toLowerCase(Locale.ROOT);
            if (matchesHost(host, "doubleclick.net") || matchesHost(host, "googlesyndication.com")
                    || matchesHost(host, "googleadservices.com")) {
                return new WebResourceResponse("text/plain", "UTF-8", new ByteArrayInputStream(new byte[0]));
            }
            return null;
        }

        @Override public void onPageCommitVisible(WebView view, String url) {
            applyFilter(view, url);
        }

        @Override public void onPageFinished(WebView view, String url) {
            Uri page = Uri.parse(url);
            if (tvMode && notice == null && isYoutube(page) && "/".equals(page.getPath())) {
                showProblem("A interface de TV não abriu neste aparelho.", true);
            }
            applyFilter(view, url);
        }

        @Override public void onReceivedError(WebView view, WebResourceRequest request, WebResourceError error) {
            if (request.isForMainFrame()) showProblem("Não foi possível abrir o YouTube.", true);
        }

        @Override public void onReceivedHttpError(WebView view, WebResourceRequest request, WebResourceResponse error) {
            if (request.isForMainFrame()) {
                showProblem("O YouTube respondeu com erro " + error.getStatusCode() + ".", true);
            }
        }

        @Override public boolean onRenderProcessGone(WebView view, RenderProcessGoneDetail detail) {
            closeFullscreen();
            screen.removeView(view);
            web = null;
            view.destroy();
            showProblem("O navegador do YouTube foi interrompido.", true);
            return true;
        }
    }

    private static boolean isYoutube(Uri url) {
        String host = url.getHost();
        return "https".equalsIgnoreCase(url.getScheme()) && host != null
                && matchesHost(host.toLowerCase(Locale.ROOT), "youtube.com");
    }

    private static boolean matchesHost(String host, String domain) {
        return host.equals(domain) || host.endsWith("." + domain);
    }

    private void applyFilter(WebView view, String url) {
        if (view == web && isYoutube(Uri.parse(url)) && !adFilter.isEmpty()) {
            view.evaluateJavascript(adFilter, null);
        }
    }

    private void clearNotice() {
        if (notice == null) return;
        screen.removeView(notice);
        notice = null;
    }

    private void showProblem(String message, boolean canRetry) {
        clearNotice();
        TvPanels panels = new TvPanels(this);
        notice = panels.surface();
        panels.heading(notice, "YouTube", message);
        if (canRetry) {
            notice.addView(panels.button("Tentar novamente", () -> openYoutube(tvMode)));
            notice.addView(panels.button(tvMode ? "Abrir modo compatível" : "Abrir modo TV",
                    () -> openYoutube(!tvMode)));
        }
        notice.addView(panels.button("Voltar ao Mosaico", this::finish));
        screen.addView(notice, new FrameLayout.LayoutParams(panels.dp(510), -2, Gravity.CENTER));
        notice.getChildAt(canRetry ? notice.getChildCount() - 3 : notice.getChildCount() - 1).requestFocus();
    }

    private void closeFullscreen() {
        if (fullscreen == null) return;
        screen.removeView(fullscreen);
        fullscreen = null;
        WebChromeClient.CustomViewCallback callback = fullscreenCallback;
        fullscreenCallback = null;
        if (web != null) {
            web.setVisibility(View.VISIBLE);
            web.requestFocus();
        }
        callback.onCustomViewHidden();
        restoreImmersive();
    }

    @Override public boolean onKeyUp(int key, KeyEvent event) {
        if (key == KeyEvent.KEYCODE_MENU && fullscreen == null) {
            showProblem(tvMode ? "Modo TV" : "Modo compatível", true);
            return true;
        }
        return super.onKeyUp(key, event);
    }

    @Override public void onBackPressed() {
        if (fullscreen != null) closeFullscreen();
        else if (notice != null && web != null && web.canGoBack()) {
            clearNotice();
            web.requestFocus();
        }
        else if (web != null && web.canGoBack()) web.goBack();
        else finish();
    }

    @Override protected void onResume() {
        super.onResume();
        if (web != null) web.onResume();
    }

    @Override protected void onPause() {
        if (web != null) {
            web.evaluateJavascript("document.querySelectorAll('video').forEach(v => v.pause())", null);
            web.onPause();
        }
        super.onPause();
    }

    @Override protected void onDestroy() {
        closeFullscreen();
        if (web != null) {
            screen.removeView(web);
            web.stopLoading();
            web.destroy();
            web = null;
        }
        super.onDestroy();
    }
}
