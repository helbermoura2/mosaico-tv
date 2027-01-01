package br.com.mosaicotv;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;

/**
 * Cobalt embutido no slot de tela cheia do Mosaico
 * (beta220): o botão YouTube da home e a emergência
 * anti-robô/login em tela cheia abrem a activity do
 * TizenTube Cobalt v2.0.2 do módulo :cobalt, dentro do
 * mesmo aplicativo — sem APK separado, sem segundo ícone e
 * sem player oficial. O Cobalt é página YouTube TV em tela
 * cheia: não desenha em quadra nem prévia, então este
 * player só existe em tela cheia; quadra/prévia tocam o HLS
 * da mesma live no Media3 do host ({@link YouTubeHlsPlayer}).
 * A view daqui é a cortina honesta do slot enquanto o
 * Cobalt está na frente; voltar dele fecha o slot pelo
 * ciclo de vida do host, com o L por cima pela
 * {@link CobaltLBridge}.
 */
final class CobaltEmbeddedPlayer
        implements InternalYouTubePlayer {
    interface Listener {
        void onExit();
        void onFailed(String reason);
        default void onVideoSize(int width, int height) {}
        default void onMiniPlayerChanged(boolean active) {}
        default void onWatchingFullscreenChanged(boolean active) {}
    }

    private final Activity activity;
    private final FrameLayout view;
    private final String videoId;
    private Listener listener;
    private boolean preview;
    private boolean launched;
    private boolean closed;

    CobaltEmbeddedPlayer(Activity activity, Listener listener) {
        this(activity, null, false, listener);
    }

    CobaltEmbeddedPlayer(Activity activity, String videoId,
                         Listener listener) {
        this(activity, videoId, false, listener);
    }

    CobaltEmbeddedPlayer(Activity activity, String videoId,
                         boolean preview, Listener listener) {
        this.activity = activity;
        this.videoId = videoId == null ? "" : videoId;
        this.preview = preview;
        this.listener = listener;
        view = new FrameLayout(activity);
        view.setBackgroundColor(Color.BLACK);
        view.setKeepScreenOn(true);
        TextView status = new TextView(activity);
        status.setText("Abrindo o YouTube…");
        status.setTextColor(Color.WHITE);
        status.setTextSize(18);
        status.setGravity(Gravity.CENTER);
        view.addView(status, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
    }

    void setListener(Listener listener) {
        this.listener = listener;
    }

    /** Cobalt não tem modo prévia: prévia nunca lança a
     * activity; quem chama usa o HLS da quadra. */
    void setPreviewMode(boolean preview) {
        this.preview = preview;
    }

    boolean previewMode() {
        return preview;
    }

    String videoId() {
        return videoId;
    }

    void setAudible(boolean audible) {
        // Tela cheia do Cobalt tem o áudio dele; quadra muda
        // não nasce aqui.
    }

    boolean miniPlayerActive() {
        return false;
    }

    void returnFromMiniPlayer() {
    }

    boolean launched() {
        return launched;
    }

    @Override public View view() {
        return view;
    }

    @Override public void start() {
        if (closed || launched || preview) return;
        launched = true;
        try {
            Intent intent = new Intent(Intent.ACTION_VIEW);
            intent.setClass(activity,
                    CobaltYouTubeActivity.class);
            if (YouTubeChannelRoute.isYouTubeVideoId(videoId)) {
                // Deep link canônico watch?v= (o data não é a
                // URL carregada, é a string que o YouTube TV
                // recebe via h5vcc.runtime), url_params v=<id>
                // para a página nascer no vídeo no cold start
                // e o id no extra para a activity injetar o
                // script de guarda que segura a navegação na
                // live e mata o popup de update do TizenTube
                // (beta26: toque na quadra anti-robô caía na
                // home com "Update Available").
                intent.setData(Uri.parse(
                        YouTubeChannelRoute.watchUrl(videoId)));
                CharSequence[] urlParams = YouTubeChannelRoute
                        .cobaltUrlParams(videoId);
                if (urlParams != null) {
                    intent.putExtra("url_params", urlParams);
                }
                intent.putExtra(
                        CobaltYouTubeActivity.EXTRA_VIDEO_ID,
                        videoId);
            }
            activity.startActivity(intent);
        } catch (Exception e) {
            launched = false;
            listener.onFailed("cobalt-nao-abriu");
        }
    }

    @Override public boolean canGoBack() {
        return false;
    }

    @Override public void goBack() {
    }

    @Override public boolean dispatchKey(KeyEvent event) {
        return false;
    }

    @Override public void close() {
        closed = true;
        view.setVisibility(View.GONE);
    }
}
