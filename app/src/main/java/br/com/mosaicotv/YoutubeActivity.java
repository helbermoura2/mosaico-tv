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
import android.widget.TextView;

import androidx.media3.common.MediaItem;
import androidx.webkit.WebViewCompat;
import androidx.webkit.WebViewFeature;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Collections;

public final class YoutubeActivity extends Activity {
    static final String EXTRA_VIDEO_ID = "video_id";
    static final String EXTRA_FULL_HD = "full_hd";
    static final String TV_URL = "https://www.youtube.com/tv";
    private static final String WEB_URL = "https://www.youtube.com/";
    static final String TV_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 12; TV) AppleWebKit/537.36 "
                    + "(KHTML, like Gecko) Cobalt/25.lts.1.1034942-gold Safari/537.36";

    private FrameLayout screen;
    private WebView web;
    private LinearLayout notice;
    private View fullscreen;
    private WebChromeClient.CustomViewCallback fullscreenCallback;
    private boolean tvMode = true;
    private boolean browserBackPending;
    private boolean backHeld;
    private YoutubeLivePlayback nativeLive;
    private YoutubeSabrPlayback sabrLive;
    private boolean nativeRequest;
    private final java.util.concurrent.ExecutorService manifestWorker =
            java.util.concurrent.Executors.newSingleThreadExecutor();
    private java.util.concurrent.Future<?> manifestLookup;
    private Runnable manifestTimeout;
    private boolean resumeWebVideo;
    private static final String BROWSER_BACK = """
            (() => {
                const route = location.pathname + location.hash;
                const video = Array.from(document.querySelectorAll('video')).some(element => {
                    const rect = element.getBoundingClientRect();
                    return element.readyState > 0 && rect.width >= innerWidth / 2
                        && rect.height >= innerHeight / 2;
                });
                const dialog = Array.from(document.querySelectorAll('[role="dialog"],[aria-modal="true"]'))
                    .some(element => element.getClientRects().length && getComputedStyle(element).visibility === 'visible');
                if (!/\\bwatch\\b/.test(route) && !video && !dialog) return false;
                const target = document.activeElement || document.body || document.documentElement;
                for (const type of ['keydown', 'keyup']) {
                    const event = new KeyboardEvent(type, {
                        key: 'Escape', code: 'Escape', keyCode: 27, which: 27,
                        bubbles: true, cancelable: true, composed: true
                    });
                    target.dispatchEvent(event);
                }
                return true;
            })()
            """;
    private String standardUserAgent;
    private String adFilter = "";

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        screen = new FrameLayout(this);
        screen.setBackgroundColor(Color.BLACK);
        setContentView(screen);
        restoreImmersive();
        getWindow().addFlags(android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        try (InputStream input = getAssets().open("youtube-firefox/content.js");
             ByteArrayOutputStream buffer = new ByteArrayOutputStream()) {
            byte[] bytes = new byte[4096];
            int read;
            while ((read = input.read(bytes)) != -1) buffer.write(bytes, 0, read);
            adFilter = new String(buffer.toByteArray(), StandardCharsets.UTF_8);
        } catch (IOException error) {
            android.util.Log.w("MosaicoYouTube", "Filtro local indisponível", error);
        }
        String videoId = getIntent().getStringExtra(EXTRA_VIDEO_ID);
        if (videoId != null && videoId.matches("[A-Za-z0-9_-]{11}")) {
            if (getIntent().getBooleanExtra(EXTRA_FULL_HD, false)) {
                startDirectLive(videoId);
                return;
            }
        } else {
            videoId = null;
        }
        openYoutube(true, videoId);
    }

    private void restoreImmersive() {
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    private void openYoutube(boolean forTv) {
        openYoutube(forTv, null);
    }

    private void openYoutube(boolean forTv, String videoId) {
        clearNotice();
        if (fullscreen != null) closeFullscreen();
        tvMode = forTv;
        if (web == null) {
            try {
                createWebView();
            } catch (RuntimeException error) {
                showProblem("O navegador interno desta TV está indisponível.", false);
                return;
            }
        }
        web.getSettings().setUserAgentString(tvMode ? TV_USER_AGENT : desktopUserAgent());
        String page = tvMode ? TV_URL : WEB_URL;
        if (videoId != null) page += tvMode ? "#/watch?v=" + videoId : "watch?v=" + videoId;
        web.loadUrl(page);
        web.requestFocus();
    }

    private String desktopUserAgent() {
        // Keep the Chromium version of the installed WebView when requesting the desktop site.
        return standardUserAgent
                .replaceFirst("[(]Linux; Android[^)]*[)]", "(X11; Linux x86_64)")
                .replace("; wv", "")
                .replace(" Version/4.0", "")
                .replace(" Mobile Safari/", " Safari/");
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
            closeNativeLive(false);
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
            notice.addView(panels.button("Testar Full HD nesta live", this::testNativeLive));
            if (web != null) notice.addView(panels.button("Testar motor SABR diretamente", this::testSabrLive));
            if (web != null) notice.addView(panels.button("Diagnóstico de 1080p60", this::showVideoDiagnostics));
            notice.addView(panels.button("Tentar novamente", () -> openYoutube(tvMode, currentVideoId())));
            notice.addView(panels.button(tvMode ? "Abrir site para computador" : "Voltar ao modo TV",
                    this::switchPlaybackMode));
        }
        notice.addView(panels.button("Voltar ao Mosaico", this::finish));
        screen.addView(notice, new FrameLayout.LayoutParams(panels.dp(510), -2, Gravity.CENTER));
        notice.getChildAt(canRetry ? notice.getChildCount() - (web == null ? 4 : 6) : notice.getChildCount() - 1).requestFocus();
    }

    private void showVideoDiagnostics() {
        WebView active = web;
        if (active == null) return;
        TvPanels panels = new TvPanels(this);
        clearNotice();
        LinearLayout reportPanel = panels.surface();
        notice = reportPanel;
        panels.heading(reportPanel, "Diagnóstico de 1080p60", null);
        TextView report = panels.text("Consultando os decodificadores…", 15, Color.WHITE, false);
        reportPanel.addView(report);
        View close = panels.button("Fechar", () -> {
            clearNotice();
            (fullscreen == null ? active : fullscreen).requestFocus();
        });
        reportPanel.addView(close);
        screen.addView(reportPanel, new FrameLayout.LayoutParams(panels.dp(580), -2, Gravity.CENTER));
        close.requestFocus();

        active.evaluateJavascript("delete window.__mosaicoVideoDiagnostics;", null);
        active.evaluateJavascript(YoutubeVideoDiagnostics.WEB_PROBE, null);
        readVideoDiagnostics(active, reportPanel, report, 8);
    }

    private void readVideoDiagnostics(WebView active, LinearLayout panel, TextView report, int attempts) {
        report.postDelayed(() -> {
            if (web != active || notice != panel || isFinishing()) return;
            active.evaluateJavascript("window.__mosaicoVideoDiagnostics || null", value -> {
                if (web != active || notice != panel || isFinishing()) return;
                if (attempts > 0 && (value == null || "null".equals(value))) {
                    readVideoDiagnostics(active, panel, report, attempts - 1);
                } else {
                    report.setText(YoutubeVideoDiagnostics.formatReport(value));
                }
            });
        }, 250);
    }

    private void testSabrLive() {
        if (web == null || nativeRequest) return;
        nativeRequest = true;
        clearNotice();
        WebView active = web;
        active.evaluateJavascript("""
                (() => {
                    const player = document.getElementById('movie_player');
                    return player?.getVideoData?.()?.video_id
                        || player?.getPlayerResponse?.()?.videoDetails?.videoId || null;
                })()
                """, result -> {
            if (!nativeRequest || active != web || isFinishing()) return;
            String videoId = result != null && result.matches("\"[A-Za-z0-9_-]{11}\"")
                    ? result.substring(1, result.length() - 1) : currentVideoId();
            if (videoId == null) {
                nativeRequest = false;
                showProblem("Não foi possível identificar a live que está aberta.", true);
                return;
            }
            pauseWebForNative(active, () -> startSabrLive(videoId));
        });
    }

    private void testNativeLive() {
        if (web == null || nativeRequest) return;
        nativeRequest = true;
        clearNotice();
        WebView active = web;
        active.evaluateJavascript(YoutubeLivePlayback.FIND_MANIFEST, result -> {
            if (!nativeRequest || active != web || isFinishing()) return;
            List<MediaItem> manifests = YoutubeLivePlayback.findManifests(result);
            if (manifests.isEmpty()) {
                String videoId = currentVideoId();
                if (videoId == null) {
                    nativeRequest = false;
                    showProblem("Abra uma live antes de iniciar o player nativo.", true);
                    return;
                }
                findAlternateManifests(active, videoId);
                return;
            }
            pauseWebForNative(active, () -> openNativeManifests(manifests, reason -> {
                String videoId = currentVideoId();
                if (videoId == null) {
                    showNativeFailure(reason);
                    return;
                }
                closeNativeLive(true);
                nativeRequest = true;
                findAlternateManifests(active, videoId);
            }));
        });
    }

    private void findAlternateManifests(WebView active, String videoId) {
        manifestTimeout = () -> {
            cancelManifestLookup();
            if (!nativeRequest || active != web || isFinishing() || isDestroyed()) return;
            pauseWebForNative(active, () -> startSabrLive(videoId));
        };
        screen.postDelayed(manifestTimeout, 18_000);
        manifestLookup = manifestWorker.submit(() -> {
            List<MediaItem> manifests;
            try {
                manifests = YoutubeAlternateManifest.resolve(getApplicationContext(), videoId);
            } catch (RuntimeException | LinkageError error) {
                manifests = java.util.Collections.emptyList();
            }
            List<MediaItem> available = manifests;
            if (Thread.currentThread().isInterrupted()) return;
            runOnUiThread(() -> {
                if (!nativeRequest || active != web || isFinishing() || isDestroyed()) return;
                if (manifestLookup == null) return;
                manifestLookup = null;
                cancelManifestLookup();
                pauseWebForNative(active, () -> {
                    if (available.isEmpty()) startSabrLive(videoId);
                    else openNativeManifests(available, reason -> {
                        nativeLive.close();
                        nativeLive = null;
                        startSabrLive(videoId);
                    });
                });
            });
        });
    }

    private void openNativeManifests(List<MediaItem> manifests, java.util.function.Consumer<String> onFailure) {
        nativeLive = new YoutubeLivePlayback(this, screen, manifests, onFailure);
    }

    private void pauseWebForNative(WebView active, Runnable start) {
        active.evaluateJavascript("""
                (() => {
                    const video = document.querySelector('video');
                    if (!video || video.paused) return false;
                    video.pause();
                    return true;
                })()
                """, playing -> {
            if (!nativeRequest || active != web || isFinishing()) return;
            nativeRequest = false;
            resumeWebVideo = "true".equals(playing);
            (fullscreen == null ? web : fullscreen).setVisibility(View.INVISIBLE);
            start.run();
        });
    }

    private void startSabrLive(String videoId) {
        sabrLive = new YoutubeSabrPlayback(this, screen, videoId, this::showNativeFailure);
    }

    private void startDirectLive(String videoId) {
        sabrLive = new YoutubeSabrPlayback(this, screen, videoId, reason -> {
            closeNativeLive(false);
            findDirectManifests(videoId, reason);
        });
    }

    private void findDirectManifests(String videoId, String previousFailure) {
        TvPanels panels = new TvPanels(this);
        notice = panels.surface();
        panels.heading(notice, "YouTube", "Buscando outras faixas Full HD para esta live…");
        screen.addView(notice, new FrameLayout.LayoutParams(panels.dp(510), -2, Gravity.CENTER));
        manifestTimeout = () -> {
            cancelManifestLookup();
            showDirectPlaybackOptions(previousFailure);
        };
        screen.postDelayed(manifestTimeout, 18_000);
        LinearLayout lookupNotice = notice;
        manifestLookup = manifestWorker.submit(() -> {
            List<MediaItem> available;
            try {
                available = YoutubeAlternateManifest.resolve(getApplicationContext(), videoId);
            } catch (RuntimeException | LinkageError failure) {
                available = Collections.emptyList();
            }
            List<MediaItem> manifests = available;
            runOnUiThread(() -> {
                if (notice != lookupNotice || manifestLookup == null || isFinishing() || isDestroyed()) return;
                cancelManifestLookup();
                clearNotice();
                if (manifests.isEmpty()) showDirectPlaybackOptions(previousFailure);
                else openNativeManifests(manifests, this::showNativeFailure);
            });
        });
    }

    private void showNativeFailure(String reason) {
        closeNativeLive(true);
        if (web == null) {
            showDirectPlaybackOptions(reason);
            return;
        }
        showProblem(reason, true);
    }

    private void showDirectPlaybackOptions(String reason) {
        clearNotice();
        String videoId = getIntent().getStringExtra(EXTRA_VIDEO_ID);
        TvPanels panels = new TvPanels(this);
        notice = panels.surface();
        panels.heading(notice, "YouTube", reason);
        View official = panels.button("Abrir no app oficial do YouTube", () ->
                openOfficialApp(this, videoId));
        notice.addView(official);
        notice.addView(panels.button("Tentar Full HD novamente", () -> {
            clearNotice();
            startDirectLive(videoId);
        }));
        notice.addView(panels.button("Abrir live no navegador", () -> openYoutube(true, videoId)));
        notice.addView(panels.button("Voltar ao Mosaico", this::finish));
        screen.addView(notice, new FrameLayout.LayoutParams(panels.dp(510), -2, Gravity.CENTER));
        official.requestFocus();
    }

    static boolean openOfficialApp(Activity activity, String videoId) {
        android.content.Intent intent = new android.content.Intent(android.content.Intent.ACTION_VIEW,
                Uri.parse(videoId == null ? WEB_URL : WEB_URL + "watch?v=" + videoId));
        String[] packages = {
                "com.google.android.youtube.tv", "com.amazon.firetv.youtube", "com.google.android.youtube"
        };
        for (String packageName : packages) {
            try {
                activity.startActivity(intent.setPackage(packageName));
                return true;
            } catch (android.content.ActivityNotFoundException unavailable) {
                // Try the official package for the next platform.
            }
        }
        for (String packageName : packages) {
            try {
                activity.startActivity(new android.content.Intent(android.content.Intent.ACTION_MAIN)
                        .addCategory(android.content.Intent.CATEGORY_LEANBACK_LAUNCHER)
                        .setPackage(packageName));
                if (videoId != null) {
                    android.widget.Toast.makeText(activity, "Selecione a live no app do YouTube.",
                            android.widget.Toast.LENGTH_LONG).show();
                }
                return true;
            } catch (android.content.ActivityNotFoundException unavailable) {
                // Try the official package for the next platform.
            }
        }
        android.widget.Toast.makeText(activity, "O app oficial do YouTube não pôde abrir.",
                android.widget.Toast.LENGTH_LONG).show();
        return false;
    }

    private void cancelManifestLookup() {
        if (manifestTimeout != null) screen.removeCallbacks(manifestTimeout);
        manifestTimeout = null;
        if (manifestLookup != null) manifestLookup.cancel(true);
        manifestLookup = null;
    }

    private void closeNativeLive(boolean resumeWeb) {
        nativeRequest = false;
        cancelManifestLookup();
        if (nativeLive == null && sabrLive == null) return;
        if (nativeLive != null) nativeLive.close();
        if (sabrLive != null) sabrLive.close();
        nativeLive = null;
        sabrLive = null;
        View target = fullscreen == null ? web : fullscreen;
        if (target != null) {
            target.setVisibility(View.VISIBLE);
            target.requestFocus();
        }
        if (resumeWeb && resumeWebVideo && web != null) {
            web.evaluateJavascript("document.querySelector('video')?.play().catch(() => {})", null);
        }
        resumeWebVideo = false;
    }

    private void switchPlaybackMode() {
        openYoutube(!tvMode, currentVideoId());
    }

    private String currentVideoId() {
        return web == null ? null : videoIdFromPage(web.getUrl());
    }

    static String videoIdFromPage(String url) {
        if (url == null) return null;
        Uri uri = Uri.parse(url);
        if (!isYoutube(uri)) return null;
        if (uri.getPath() != null && uri.getPath().startsWith("/live/")) {
            String liveId = uri.getPath().substring(6);
            return liveId.matches("[A-Za-z0-9_-]{11}") ? liveId : null;
        }
        String videoId = uri.isHierarchical() ? uri.getQueryParameter("v") : null;
        if (videoId == null && uri.getFragment() != null) {
            videoId = Uri.parse("https://www.youtube.com" + uri.getFragment()).getQueryParameter("v");
        }
        return videoId != null && videoId.matches("[A-Za-z0-9_-]{11}") ? videoId : null;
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

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        int key = event.getKeyCode();
        if (nativeLive != null || sabrLive != null) return super.dispatchKeyEvent(event);
        if (key == KeyEvent.KEYCODE_MENU && event.getAction() == KeyEvent.ACTION_UP) {
            showProblem(tvMode ? "Modo TV" : "Modo navegador", true);
            return true;
        }
        if (key == KeyEvent.KEYCODE_BACK) {
            if (event.getAction() == KeyEvent.ACTION_DOWN && event.isLongPress()) {
                backHeld = true;
                showProblem(tvMode ? "Modo TV" : "Modo navegador", true);
                return true;
            }
            if (event.getAction() == KeyEvent.ACTION_UP && backHeld) {
                backHeld = false;
                return true;
            }
        }
        return super.dispatchKeyEvent(event);
    }

    @Override public void onBackPressed() {
        if (web == null) {
            finish();
            return;
        }
        if (nativeLive != null || sabrLive != null || nativeRequest) {
            closeNativeLive(true);
            return;
        }
        if (notice != null && web != null) {
            clearNotice();
            if (fullscreen != null) fullscreen.requestFocus();
            else web.requestFocus();
            return;
        }
        if (web == null) {
            finish();
            return;
        }
        if (browserBackPending) return;
        browserBackPending = true;
        WebView active = web;
        active.evaluateJavascript(BROWSER_BACK, handled -> {
            browserBackPending = false;
            if (active != web || isFinishing() || "true".equals(handled)) return;
            if (fullscreen != null) closeFullscreen();
            else if (active.canGoBack()) active.goBack();
            else finish();
        });
    }

    @Override protected void onResume() {
        super.onResume();
        if (web != null) web.onResume();
    }

    @Override protected void onPause() {
        boolean directPlayback = web == null
                && (sabrLive != null || nativeLive != null || manifestLookup != null);
        closeNativeLive(false);
        if (directPlayback && !isFinishing()) {
            showDirectPlaybackOptions("Reprodução em Full HD interrompida.");
        }
        if (web != null) {
            web.evaluateJavascript("document.querySelectorAll('video').forEach(v => v.pause())", null);
            web.onPause();
        }
        super.onPause();
    }

    @Override protected void onDestroy() {
        manifestWorker.shutdownNow();
        closeNativeLive(false);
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
