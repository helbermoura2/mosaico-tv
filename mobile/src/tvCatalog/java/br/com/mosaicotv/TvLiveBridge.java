package br.com.mosaicotv;

import android.content.Context;

import androidx.media3.exoplayer.ExoPlayer;

/**
 * Ponte do player nativo da TV para o celular (beta16): o
 * HLS/DASH aprovado — reserva oficial da TN/T13 no anti-robô
 * e canal direto — toca no mesmo LivePlayback da TV, compilado
 * do mesmo arquivo-fonte, sem cópia que diverge. É ele que
 * manda o User-Agent de TV, segue redirect entre protocolos,
 * usa os decodificadores FFmpeg de reserva e reconecta
 * sozinho no erro de rede/HTTP (token vencido do redirector),
 * atrás da janela ao vivo, no fim do stream e no buffer
 * travado, com as esperas da TV.
 *
 * Antes (beta15) o celular montava um ExoPlayer pelado: sem
 * User-Agent de TV, sem reconexão e com o erro terminal
 * escrito por cima do último quadro congelado — a T13 tocava
 * pela reserva e parava em menos de um minuto com "Sinal
 * indisponível" sobre a imagem (foto do Helber, 2026-12-30
 * às 22h18). Só a fachada é nova, porque a peça da TV é
 * interna do pacote dela.
 */
public final class TvLiveBridge {

    private TvLiveBridge() {}

    /** Recados do player nativo para a quadra do celular. */
    public interface LiveListener {
        /**
         * Estado da TV: "Carregando…", "Reconectando…" ou ""
         * quando está tocando. Texto terminal da TV ("Canal
         * indisponível…") não vem por aqui: quem decide o
         * que a quadra mostra e quando resintoniza é o host,
         * pelo onTerminalFailure.
         */
        void onStatus(String status);
        /** Tamanho real do vídeo, para a proporção da quadra. */
        void onVideoSize(int width, int height);
        /**
         * As reconexões da TV acabaram. No celular não há
         * tecla OK para tentar de novo como na TV: o host
         * resintoniza a quadra depois de uma espera curta,
         * para canal ao vivo nunca morrer de vez na tela.
         */
        void onTerminalFailure();
    }

    /** Player nativo vivo numa quadra do celular. */
    public static final class Live {
        private final ExoPlayer player;
        private final LivePlayback playback;

        private Live(ExoPlayer player, LivePlayback playback) {
            this.player = player;
            this.playback = playback;
        }

        /** O ExoPlayer por baixo, para superfície/volume/pausa. */
        public ExoPlayer player() { return player; }

        public void start() { playback.start(); }

        /** Fecha e libera o player, igual à TV. */
        public void close() { playback.close(); }
    }

    /**
     * Nasce o player nativo da TV para a URL aprovada. Quem
     * chama põe a superfície e o volume no player() antes do
     * start(), como o host da TV faz.
     */
    public static Live createLive(Context context, String url,
                                  LiveListener listener) {
        ExoPlayer player = LivePlayback.buildPlayer(context);
        LivePlayback playback = new LivePlayback(player, url,
                status -> {
                    // O texto terminal da TV pede a tecla OK,
                    // que o celular não tem: ele vira o recado
                    // de falha terminal, e o host mostra o
                    // estado dele e resintoniza.
                    if (status == null || status.isEmpty()
                            || "Carregando…".equals(status)
                            || "Reconectando…".equals(status)) {
                        listener.onStatus(
                                status == null ? "" : status);
                    }
                },
                size -> listener.onVideoSize(
                        size.width, size.height));
        playback.onTerminalFailure(listener::onTerminalFailure);
        return new Live(player, playback);
    }
}
