package br.com.mosaicotv;

import android.app.Activity;
import android.view.View;
import android.view.ViewGroup;

/**
 * Ponte do YouTube da TV para o celular (beta22, troca
 * MeeTube -> Cobalt): a live oficial toca na quadra pelo HLS
 * da mesma live no Media3 do host, resolvida como visitante
 * pelos mesmos arquivos-fonte da TV, sem cópia que diverge;
 * o botão YouTube da home e a emergência em tela cheia
 * abrem o TizenTube Cobalt v2.0.2 embutido no módulo
 * :cobalt, dentro do mesmo aplicativo, sem APK separado e
 * sem segundo ícone. O L do Argos entra por cima do Cobalt
 * pela mesma ponte da TV, na mesma fila serial e no mesmo
 * tempo. Só a fachada é nova, porque as peças da TV são
 * internas do pacote dela.
 */
public final class TvYouTubeBridge {

    private TvYouTubeBridge() {}

    public interface EngineListener {
        void onFailed(String reason);
        default void onRetrying(String reason, long delayMs) {}
        default void onVideoSize(int width, int height) {}
        default void onPlaying() {}
    }

    /** Live do YouTube na quadra do celular (HLS/Media3). */
    public static final class Engine {
        private final YouTubeHlsPlayer player;

        private Engine(YouTubeHlsPlayer player) {
            this.player = player;
        }

        public View view() { return player.view(); }
        public void start() { player.start(); }
        public String videoId() { return player.videoId(); }
        public boolean failed() { return player.failed(); }

        public void setAudible(boolean audible) {
            player.setAudible(audible);
        }

        public void upgrade(int maxHeight) {
            player.upgrade(maxHeight);
        }

        public void close() { player.close(); }
    }

    public static Engine createEngine(Activity activity,
                                      String videoId,
                                      int maxHeight,
                                      boolean audible,
                                      EngineListener listener) {
        if (!YouTubeChannelRoute.shouldRouteTile(videoId, true)) {
            return null;
        }
        YouTubeHlsPlayer player = new YouTubeHlsPlayer(
                activity, videoId, maxHeight, false,
                new YouTubeHlsPlayer.Listener() {
                    @Override public void onFailed(String reason) {
                        listener.onFailed(reason);
                    }
                    @Override public void onRetrying(
                            String reason, long delayMs) {
                        listener.onRetrying(reason, delayMs);
                    }
                    @Override public void onVideoSize(
                            int width, int height) {
                        listener.onVideoSize(width, height);
                    }
                    @Override public void onPlaying() {
                        listener.onPlaying();
                    }
                });
        Engine engine = new Engine(player);
        engine.setAudible(audible);
        return engine;
    }

    public interface PageListener {
        void onExit();
        void onFailed(String reason);
        default void onVideoSize(int width, int height) {}
        default void onMiniPlayerChanged(boolean active) {}
        default void onWatchingFullscreenChanged(boolean active) {}
    }

    /** Cobalt embutido em tela cheia (home ou emergência). */
    public static final class Page {
        private final CobaltEmbeddedPlayer player;

        private Page(CobaltEmbeddedPlayer player) {
            this.player = player;
        }

        public View view() { return player.view(); }
        public void start() { player.start(); }
        public String videoId() { return player.videoId(); }
        public boolean launched() { return player.launched(); }
        public boolean canGoBack() { return player.canGoBack(); }
        public void goBack() { player.goBack(); }
        public boolean miniPlayerActive() {
            return player.miniPlayerActive();
        }
        public void returnFromMiniPlayer() {
            player.returnFromMiniPlayer();
        }
        public boolean previewMode() {
            return player.previewMode();
        }

        public void setPreviewMode(boolean preview) {
            player.setPreviewMode(preview);
        }

        public void setAudible(boolean audible) {
            player.setAudible(audible);
        }

        public void close() { player.close(); }
    }

    /**
     * Nasce o Cobalt embutido: sem videoId abre na página
     * inicial do YouTube TV (botão da home, com fila e
     * miniplayer nativos); com videoId abre direto na live
     * (emergência em tela cheia). preview=true nunca lança:
     * o Cobalt não desenha em quadra nem prévia.
     */
    public static Page createPage(Activity activity,
                                  String videoId,
                                  boolean preview,
                                  PageListener listener) {
        CobaltEmbeddedPlayer player = new CobaltEmbeddedPlayer(
                activity, videoId, preview,
                new CobaltEmbeddedPlayer.Listener() {
                    @Override public void onExit() {
                        listener.onExit();
                    }
                    @Override public void onFailed(String reason) {
                        listener.onFailed(reason);
                    }
                    @Override public void onVideoSize(
                            int width, int height) {
                        listener.onVideoSize(width, height);
                    }
                    @Override public void onMiniPlayerChanged(
                            boolean active) {
                        listener.onMiniPlayerChanged(active);
                    }
                    @Override public void onWatchingFullscreenChanged(
                            boolean active) {
                        listener.onWatchingFullscreenChanged(active);
                    }
                });
        return new Page(player);
    }

    /** L do celular sobre o Cobalt: registra a view do painel
     * e a casa dela; a ponte reparenta para a janela do
     * Cobalt enquanto ele está na frente. */
    public static void registerL(View view, ViewGroup home) {
        CobaltLBridge.registerL(view, home);
    }

    public static void attachLIfCobalt(View view) {
        CobaltLBridge.attachIfCobalt(view);
    }

    /** Grau do L do celular para o recolhimento do conteudo
     * do Cobalt (beta24, igual a TV beta223): o conteudo
     * encolhe para o retangulo topo-esquerdo enquanto o L
     * esta visivel sobre ele, sem cortar a imagem, e
     * restaura no grau zero. */
    public static void applyCobaltDegree(float squeeze,
                                         float reveal) {
        CobaltLBridge.applyDegree(squeeze, reveal);
    }

    /** Painel do L removido: conteudo do Cobalt de volta a
     * tela cheia, mesmo sem animacao de saida. */
    public static void restoreCobaltContent() {
        CobaltLBridge.restoreContent();
    }

    public static boolean cobaltForeground() {
        return CobaltLBridge.foreground();
    }

    public static void registerCobaltHostGone(Runnable callback) {
        CobaltLBridge.registerHostGone(callback);
    }

    public static void cobaltHostResumed() {
        CobaltLBridge.hostResumed();
    }

    public static boolean isVideoId(String videoId) {
        return YouTubeChannelRoute.isYouTubeVideoId(videoId);
    }

    public static boolean officialEmbedAllowed(String videoId) {
        return YouTubeChannelRoute.officialEmbedAllowed(videoId);
    }

    public static String streamInfoLabel(int width, int height) {
        return YouTubeChannelRoute.streamInfoLabel(width, height);
    }
}
