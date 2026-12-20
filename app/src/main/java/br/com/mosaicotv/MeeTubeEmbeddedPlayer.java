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
 * Falha do processo da página vira falha honesta com tentar de
 * novo, sem voltar ao oficial.
 */
final class MeeTubeEmbeddedPlayer implements InternalYouTubePlayer {
    interface Listener {
        void onExit();
        void onFailed(String reason);
        /** Tamanho real do vídeo decodificado (selo honesto). */
        default void onVideoSize(int width, int height) {}
    }

    private final MeeTubeView view;
    private boolean closed;

    MeeTubeEmbeddedPlayer(Activity activity, Listener listener) {
        this(activity, null, listener);
    }

    /** Canal de teste (TN, beta126): abre direto na live oficial
     * resolvida pelo snapshot, pelo deep link da página. Sem id
     * válido, abre na página inicial como o botão da home. */
    MeeTubeEmbeddedPlayer(Activity activity, String videoId,
                          Listener listener) {
        view = new MeeTubeView(activity, listener::onExit,
                listener::onFailed,
                MeeTubeChannelRoute.watchUrl(videoId));
        view.setVideoSizeListener(listener::onVideoSize);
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
