package br.com.mosaicotv;

import android.os.Messenger;

/**
 * Ponte entre o {@link ArgosEventSinkService} (que pode viver sem a tela)
 * e a MainActivity (dona do vídeo, do painel e das teclas). A Activity se
 * registra ao criar e se desregistra ao destruir; sem Activity registrada
 * ou fora de fullscreen/mosaico, o serviço responde not_watching e o
 * Argos desenha o overlay dele — nunca os dois ao mesmo tempo.
 *
 * Todos os métodos são chamados na thread principal (o Handler do
 * Messenger do serviço roda nela).
 */
final class ArgosEventBridge {
    interface Host {
        /** true só assistindo: fullscreen ou mosaico, sem home/Canais. */
        boolean argosWatching();

        /**
         * Mostra o evento (substituindo o atual, se houver, sem expandir
         * o L entre eventos). Quem mostra manda ACK_SHOWING e, no fim,
         * ACK_DONE pelo replyTo recebido.
         */
        void argosShow(ArgosProtocol.Event event, Messenger replyTo);

        /**
         * Esconde o evento se ele for o atual (HIDE_EVENT/BYE; eventId
         * null esconde qualquer um). Devolve true se havia evento atual
         * e o ACK_DONE já foi mandado por quem escondeu.
         */
        boolean argosHide(String eventId);
    }

    private static Host host;
    private static volatile long lastContactMs;

    /** Contato autenticado do Argos (serviço); status nos ajustes. */
    static void noteContact(long epochMs) {
        if (epochMs > lastContactMs) lastContactMs = epochMs;
    }

    static long lastContactMs() {
        return lastContactMs;
    }

    static void register(Host candidate) {
        host = candidate;
    }

    static void unregister(Host candidate) {
        if (host == candidate) host = null;
    }

    static Host host() {
        return host;
    }

    private ArgosEventBridge() {
    }
}
