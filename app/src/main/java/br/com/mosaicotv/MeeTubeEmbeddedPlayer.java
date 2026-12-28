package br.com.mosaicotv;

import android.app.Activity;
import android.view.KeyEvent;
import android.view.View;

import io.yash.meetube.tv.MeeTubeView;

/**
 * MeeTube sem anúncio dentro do Mosaico: o container vendorizado
 * no módulo :meetube é o destino direto do botão YouTube da home,
 * então o L recolhe igual a canal, sem reload e sem app separado.
 * No botão da home, Back navega dentro da página dele; na raiz
 * ela pede pra sair e o host fecha o slot pra home. No canal de
 * teste (TN em tela cheia) quem manda no controle é o host
 * (MeeTubeChannelKeys): OK abre o menu do Mosaico e Voltar sai
 * direto para Canais/mosaico, sem entregar a tecla à página.
 * A prévia grande da home da TN (beta128) usa o mesmo player em
 * modo prévia: mudo, sem foco e sem a interface da página; ao
 * Retomar, o mesmo player vira tela cheia sem recarregar. Com o
 * mini player aberto, o host sabe pelo listener e o Voltar volta
 * para a tela do vídeo (como no Cobalt), com selo visível na
 * página dizendo isso. Falha do processo da página vira falha
 * honesta com tentar de novo, sem voltar ao oficial.
 */
final class MeeTubeEmbeddedPlayer implements InternalYouTubePlayer {
    interface Listener {
        void onExit();
        void onFailed(String reason);
        /** Tamanho real do vídeo decodificado (selo honesto). */
        default void onVideoSize(int width, int height) {}
        /** Mini player da página aberto/fechado (beta128). */
        default void onMiniPlayerChanged(boolean active) {}
        /** Vídeo em tela cheia na página (beta130): o Voltar
         * sai do MeeTube assistindo filme. */
        default void onWatchingFullscreenChanged(boolean active) {}
    }

    private final MeeTubeView view;
    private final String videoId;
    private Listener listener;
    private boolean closed;

    MeeTubeEmbeddedPlayer(Activity activity, Listener listener) {
        this(activity, null, false, listener);
    }

    /** Canal de teste (TN, beta126): abre direto na live oficial
     * resolvida pelo snapshot, pelo deep link da página. Sem id
     * válido, abre na página inicial como o botão da home. */
    MeeTubeEmbeddedPlayer(Activity activity, String videoId,
                          Listener listener) {
        this(activity, videoId, false, listener);
    }

    /** Prévia da home (TN, beta128): mesmo deep link, modo prévia. */
    MeeTubeEmbeddedPlayer(Activity activity, String videoId,
                          boolean preview, Listener listener) {
        this.videoId = videoId == null ? "" : videoId;
        this.listener = listener;
        view = new MeeTubeView(activity,
                () -> this.listener.onExit(),
                reason -> this.listener.onFailed(reason),
                MeeTubeChannelRoute.watchUrl(videoId), preview);
        // Página visível segura a tela acordada (beta164):
        // sem depender do keepScreenOn que a página pede
        // pelo bridge — em modo prévia/emergência ela pode
        // não pedir, e a superfície nativa do tile fica
        // INVISIBLE nesta rota, então nada segurava a tela
        // e o Fire Stick apagava em ~5 min sem controle.
        view.setKeepScreenOn(true);
        view.setTokenListener((cached, last) -> {
            if (MeeTubeStreamResolver.parseTokens(cached, last))
                MeeTubeStreamResolver.persistToken(
                        activity.getSharedPreferences(
                                "mosaico",
                                android.content.Context.MODE_PRIVATE));
        });
        setListener(listener);
    }

    /** Prévia adotada (Canais/mosaico -> tela cheia, beta140):
     * o mesmo player/live continua, mas quem responde às
     * falhas e ao selo passa a ser a tela cheia. */
    void setListener(Listener listener) {
        this.listener = listener;
        view.setVideoSizeListener(listener::onVideoSize);
        view.setMiniPlayerListener(listener::onMiniPlayerChanged);
        view.setWatchingFullscreenListener(
                listener::onWatchingFullscreenChanged);
    }

    /** Liga/desliga o modo prévia sem recriar o player: Retomar
     * promove a prévia da home a tela cheia no mesmo vídeo. */
    void setPreviewMode(boolean preview) {
        if (!closed) view.setPreviewMode(preview);
    }

    boolean previewMode() {
        return view.previewMode();
    }

    String videoId() {
        return videoId;
    }

    /** Áudio da quadra focada na página de emergência do
     * mosaico (beta140), sem mostrar a interface da página. */
    void setAudible(boolean audible) {
        if (!closed) view.setAudible(audible);
    }

    /** Beta195: emergência visível/com foco na quadra. */
    boolean focusEmergency() {
        return !closed && view.focusEmergency();
    }

    /** Mini player aberto na página agora? */
    boolean miniPlayerActive() {
        return !closed && view.miniPlayerActive();
    }

    /** Volta do mini player para a tela do vídeo (Play/Pause da
     * página, o caminho que ela já tinha — o host só garante a
     * tecla e o selo visível, beta128). */
    void returnFromMiniPlayer() {
        if (!closed) view.returnFromMiniPlayer();
    }

    @Override public View view() {
        return view;
    }

    @Override public void start() {
        if (!closed) view.start();
    }

    @Override public boolean canGoBack() {
        return !closed && view.canGoBack();
    }

    @Override public void goBack() {
        if (canGoBack()) view.goBack();
    }

    @Override public boolean dispatchKey(KeyEvent event) {
        return !closed && view.dispatchKeyEvent(event);
    }

    @Override public void close() {
        if (closed) return;
        closed = true;
        view.close();
    }
}
