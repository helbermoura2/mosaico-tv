package br.com.mosaicotv;

import android.app.Activity;
import android.view.View;

/**
 * Ponte do MeeTube embutido da TV para o celular (beta13): o
 * motor que toca as lives do YouTube sem página e sem propaganda
 * (MeeTubeEnginePlayer + MeeTubeStreamResolver visitante +
 * ponte SABR única, compilados dos mesmos arquivos-fonte da TV,
 * sem cópia que diverge) e a página do MeeTube 2.1.6 limpo
 * (MeeTubeEmbeddedPlayer sobre o módulo vendorizado :meetube,
 * GPL-3.0) para o botão YouTube da home e para a emergência
 * anti-robô. Só a fachada é nova, porque as peças da TV são
 * internas do pacote dela.
 *
 * Nada aqui redesenha rota: visitante + freio de 10 minutos +
 * ponte SABR única sem foco já vêm dentro do motor da TV, e o
 * player oficial do YouTube não existe nesta ponte, igual à TV
 * desde a beta135.
 */
public final class TvMeeTubeBridge {

    private TvMeeTubeBridge() {}

    /** Recados do motor para a quadra do celular. */
    public interface EngineListener {
        /** Falha terminal: anti-robô/login, proteção ou fim. */
        void onFailed(String reason);
        /** Nova tentativa a caminho, com o motivo e a espera. */
        default void onRetrying(String reason, long delayMs) {}
        /** Tamanho real decodificado (selo honesto). */
        default void onVideoSize(int width, int height) {}
        /** Primeiro quadro tocando na superfície. */
        default void onPlaying() {}
    }

    /** Motor do MeeTube numa quadra do celular. */
    public static final class Engine {
        private final MeeTubeEnginePlayer player;

        private Engine(MeeTubeEnginePlayer player) {
            this.player = player;
        }

        public View view() { return player.view(); }
        public void start() { player.start(); }
        public String videoId() { return player.videoId(); }
        public boolean failed() { return player.failed(); }

        /** Áudio só na quadra do áudio, como os demais players. */
        public void setAudible(boolean audible) {
            player.setAudible(audible);
        }

        /** Expandir sobe o teto no mesmo motor; voltar desce. */
        public void upgrade(int maxHeight) {
            player.upgrade(maxHeight);
        }

        public void close() { player.close(); }
    }

    /**
     * Nasce o motor para a live resolvida, com o teto da
     * superfície (quadra 720p, tela cheia 2160p). Id fora do
     * formato de vídeo do YouTube não nasce motor nenhum:
     * devolve null e quem chama mostra o status honesto, sem
     * inventar rota nem cair no player oficial.
     */
    public static Engine createEngine(Activity activity,
                                      String videoId,
                                      int maxHeight,
                                      boolean audible,
                                      EngineListener listener) {
        if (!MeeTubeChannelRoute.shouldRouteTile(videoId, true)) {
            return null;
        }
        MeeTubeEnginePlayer player = new MeeTubeEnginePlayer(
                activity, videoId, maxHeight, false,
                new MeeTubeEnginePlayer.Listener() {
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

    /** Recados da página do MeeTube para o celular. */
    public interface PageListener {
        /** A página pediu para sair (raiz/Voltar nela). */
        void onExit();
        /** Falha honesta da página, sem voltar ao oficial. */
        void onFailed(String reason);
        /** Tamanho real decodificado (selo honesto). */
        default void onVideoSize(int width, int height) {}
        /** Mini player da página aberto/fechado. */
        default void onMiniPlayerChanged(boolean active) {}
        /** Vídeo em tela cheia dentro da página. */
        default void onWatchingFullscreenChanged(boolean active) {}
    }

    /** Página do MeeTube embutida (home ou emergência). */
    public static final class Page {
        private final MeeTubeEmbeddedPlayer player;

        private Page(MeeTubeEmbeddedPlayer player) {
            this.player = player;
        }

        public View view() { return player.view(); }
        public void start() { player.start(); }
        public String videoId() { return player.videoId(); }
        public boolean canGoBack() { return player.canGoBack(); }
        public void goBack() { player.goBack(); }
        public boolean miniPlayerActive() {
            return player.miniPlayerActive();
        }
        public void returnFromMiniPlayer() {
            player.returnFromMiniPlayer();
        }
        public boolean previewMode() { return player.previewMode(); }

        /** Prévia/emergência: muda, sem foco e sem interface. */
        public void setPreviewMode(boolean preview) {
            player.setPreviewMode(preview);
        }

        /** Áudio da emergência só na quadra do áudio. */
        public void setAudible(boolean audible) {
            player.setAudible(audible);
        }

        public void close() { player.close(); }
    }

    /**
     * Nasce a página do MeeTube: sem videoId abre na página
     * inicial dele (botão YouTube da home, com Assistir
     * próximo/fila/miniplayer íntegros do 2.1.6 limpo); com
     * videoId e preview=true é a emergência anti-robô da
     * quadra, coberta e sem interface até o quadro tocar.
     */
    public static Page createPage(Activity activity,
                                  String videoId,
                                  boolean preview,
                                  PageListener listener) {
        MeeTubeEmbeddedPlayer player = new MeeTubeEmbeddedPlayer(
                activity, videoId, preview,
                new MeeTubeEmbeddedPlayer.Listener() {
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

    /** true só para id de vídeo do YouTube (11 caracteres). */
    public static boolean isVideoId(String videoId) {
        return MeeTubeChannelRoute.isYouTubeVideoId(videoId);
    }

    /**
     * O player oficial nunca é rota: só o embed que não é do
     * YouTube (Dailymotion) é permitido, decisão da TV.
     */
    public static boolean officialEmbedAllowed(String videoId) {
        return MeeTubeChannelRoute.officialEmbedAllowed(videoId);
    }

    /** Selo honesto com a resolução realmente decodificada. */
    public static String streamInfoLabel(int width, int height) {
        return MeeTubeChannelRoute.streamInfoLabel(width, height);
    }
}
