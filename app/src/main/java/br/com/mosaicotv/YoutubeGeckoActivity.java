package br.com.mosaicotv;

import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.mozilla.geckoview.AllowOrDeny;
import org.mozilla.geckoview.GeckoResult;
import org.mozilla.geckoview.GeckoRuntime;
import org.mozilla.geckoview.GeckoSession;
import org.mozilla.geckoview.GeckoSessionSettings;
import org.mozilla.geckoview.GeckoView;
import org.mozilla.geckoview.WebRequestError;

public final class YoutubeGeckoActivity extends Activity {
    private static final String EXTENSION_ID = "youtube-filter@mosaicotv.local";
    private final TvPanels panels = new TvPanels(this);
    private FrameLayout screen;
    private GeckoView browser;
    private GeckoSession session;
    private TextView loading;
    private Dialog options;
    private boolean canGoBack;
    private boolean fullscreen;
    private boolean heldBack;
    private String videoId;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        screen = new FrameLayout(this);
        screen.setBackgroundColor(Color.BLACK);
        setContentView(screen);
        try {
            startEngine();
        } catch (RuntimeException | LinkageError failure) {
            android.util.Log.w("MosaicoYouTube", "GeckoView indisponível", failure);
            showOptions("O motor Firefox não iniciou neste aparelho.");
        }
    }

    private void startEngine() {
        GeckoRuntime runtime = GeckoRuntime.getDefault(getApplicationContext());
        session = new GeckoSession(new GeckoSessionSettings.Builder()
                .userAgentOverride(YoutubeActivity.TV_USER_AGENT).build());
        session.setNavigationDelegate(new GeckoSession.NavigationDelegate() {
            @Override public void onLocationChange(GeckoSession current, String url,
                    java.util.List<GeckoSession.PermissionDelegate.ContentPermission> permissions,
                    Boolean hasUserGesture) {
                videoId = YoutubeActivity.videoIdFromPage(url);
            }

            @Override public void onCanGoBack(GeckoSession current, boolean possible) {
                canGoBack = possible;
            }

            @Override public GeckoResult<AllowOrDeny> onLoadRequest(
                    GeckoSession current, LoadRequest request) {
                Uri address = Uri.parse(request.uri);
                String host = address.getHost();
                boolean allowed = "https".equalsIgnoreCase(address.getScheme()) && host != null
                        && (host.equals("youtube.com") || host.endsWith(".youtube.com")
                                || host.equals("accounts.google.com"));
                return allowed && request.target != TARGET_WINDOW_NEW
                        ? GeckoResult.allow() : GeckoResult.deny();
            }

            @Override public GeckoResult<String> onLoadError(GeckoSession current, String uri,
                                                             WebRequestError error) {
                showOptions("O motor Firefox não conseguiu abrir o YouTube.");
                return GeckoResult.fromValue(null);
            }
        });
        session.setContentDelegate(new GeckoSession.ContentDelegate() {
            @Override public void onFullScreen(GeckoSession current, boolean enabled) {
                fullscreen = enabled;
            }

            @Override public void onFirstContentfulPaint(GeckoSession current) {
                if (loading != null) loading.setVisibility(View.GONE);
            }

            @Override public void onCrash(GeckoSession current) {
                showOptions("O motor Firefox foi interrompido.");
            }

            @Override public void onKill(GeckoSession current) {
                showOptions("O motor Firefox foi encerrado pela TV.");
            }
        });
        session.open(runtime);
        browser = new GeckoView(this);
        browser.setSession(session);
        screen.addView(browser, new FrameLayout.LayoutParams(-1, -1));
        loading = panels.text("Abrindo YouTube…", 17, Color.WHITE, true);
        screen.addView(loading, new FrameLayout.LayoutParams(-2, -2, Gravity.CENTER));
        browser.requestFocus();

        runtime.getWebExtensionController()
                .ensureBuiltIn("resource://android/assets/youtube-firefox/", EXTENSION_ID)
                .accept(extension -> {
                    if (session != null && !isFinishing()) session.loadUri(YoutubeActivity.TV_URL);
                }, error -> {
                    android.util.Log.w("MosaicoYouTube", "Filtro do GeckoView indisponível", error);
                    showOptions("O filtro de anúncios não iniciou.");
                });
    }

    private void showOptions(String message) {
        if (isFinishing() || isDestroyed() || (options != null && options.isShowing())) return;
        if (loading != null) loading.setVisibility(View.GONE);
        LinearLayout content = panels.surface();
        options = panels.dialog(content);
        panels.heading(content, "YouTube · Firefox", message);
        View preferred = null;
        String currentVideo = videoId;
        if (currentVideo != null) {
            preferred = panels.button("Reproduzir live em Full HD", () ->
                    openInternalPlayer(currentVideo, true));
            content.addView(preferred);
        }
        content.addView(panels.button("Abrir no app oficial do YouTube", () -> {
            if (YoutubeActivity.openOfficialApp(this, currentVideo)) options.dismiss();
        }));
        View previous = panels.button("Abrir navegador alternativo", () ->
                openInternalPlayer(currentVideo, false));
        content.addView(previous);
        content.addView(panels.button("Voltar ao Mosaico", this::finish));
        panels.show(options, 505, -2, Gravity.CENTER);
        (preferred == null ? previous : preferred).requestFocus();
    }

    private void openInternalPlayer(String currentVideo, boolean fullHd) {
        options.dismiss();
        startActivity(new Intent(this, YoutubeActivity.class)
                .putExtra(YoutubeActivity.EXTRA_VIDEO_ID, currentVideo)
                .putExtra(YoutubeActivity.EXTRA_FULL_HD, fullHd));
        finish();
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getKeyCode() == KeyEvent.KEYCODE_MENU && event.getAction() == KeyEvent.ACTION_UP) {
            showOptions(null);
            return true;
        }
        if (event.getKeyCode() == KeyEvent.KEYCODE_BACK) {
            if (event.getAction() == KeyEvent.ACTION_DOWN && event.isLongPress()) {
                heldBack = true;
                showOptions(null);
                return true;
            }
            if (event.getAction() == KeyEvent.ACTION_UP && heldBack) {
                heldBack = false;
                return true;
            }
        }
        return super.dispatchKeyEvent(event);
    }

    @Override public void onBackPressed() {
        if (session != null && session.isOpen() && fullscreen) session.exitFullScreen();
        else if (session != null && session.isOpen() && canGoBack) session.goBack();
        else finish();
    }

    @Override protected void onDestroy() {
        if (options != null) options.dismiss();
        if (browser != null) browser.releaseSession();
        if (session != null && session.isOpen()) session.close();
        session = null;
        super.onDestroy();
    }
}
