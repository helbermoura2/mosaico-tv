package br.com.mosaicotv;

import android.graphics.Bitmap;
import android.os.Messenger;

/**
 * Ponte entre o {@link ArgosEventSinkService} (que pode viver sem a tela)
 * e a MainActivity (dona do vídeo, do painel e das teclas). A Activity se
 * registra ao criar e se desregistra ao destruir; sem Activity registrada,
 * fora de fullscreen/mosaico ou fora de primeiro plano (beta211: outro
 * app na frente, flag onStart/onStop no host), o serviço responde
 * not_watching e o Argos desenha o overlay dele — nunca os dois ao
 * mesmo tempo, e nunca aceite para L invisível em background.
 *
 * Todos os métodos são chamados na thread principal (o Handler do
 * Messenger do serviço roda nela).
 */
final class ArgosEventBridge {
    interface Host {
        /**
         * true só assistindo em primeiro plano: Activity visível
         * (onStart..onStop) e fullscreen/mosaico/YouTube ou fila
         * hospedada, sem home/Canais sem fila. Em background é
         * sempre false, mesmo assistindo fullscreen por dentro.
         */
        boolean argosWatching();

        /**
         * Aceita o evento na fila serial do host (2026-12-18:
         * um de cada vez, tempo inteiro, nada atropela). Sem
         * aviso na tela, exibe já; com aviso na tela, enfileira
         * FIFO sem teto e exibe quando o atual terminar o tempo
         * inteiro dele — nunca substitui em silêncio. O
         * ACK_RECEIVED já foi mandado pelo serviço e significa
         * aceito/enfileirado; quem exibe manda ACK_SHOWING só na
         * exibição de verdade e ACK_DONE no fim, pelo replyTo
         * recebido. Duplicata exata do atual/enfileirado não
         * entra de novo (os acks do original valem por ela).
         */
        void argosShow(ArgosProtocol.Event event, Messenger replyTo);

        /**
         * Esconde o evento (HIDE_EVENT/BYE): se for o atual,
         * encerra e o próximo da fila entra; se estiver
         * enfileirado, sai da fila sem tocar no atual; eventId
         * null (BYE) esvazia atual + fila. Devolve true se
         * havia algo com esse id e o ACK_DONE hidden de cada
         * um já foi mandado por quem escondeu.
         */
        boolean argosHide(String eventId);

        /**
         * Frame de radar tardio (MSG_EVENT_FRAME, rodada 2) já
         * validado e decodificado pelo serviço. Vale para o
         * evento atual e para enfileirado (guardado e aplicado
         * quando ele exibir, last-good por eventId); outro
         * eventId é descartado. A posse do Bitmap passa para
         * quem recebe: aceito, o painel/host guarda e recicla
         * na troca/fim; recusado, quem recusou recicla.
         * Fire-and-forget: sem ack de volta.
         */
        void argosEventFrame(String eventId, Bitmap bitmap,
                             ArgosProtocol.FrameMeta meta);

        /**
         * Frame de sequencia animada (beta117): EVENT_FRAME
         * repetido com frameIndex (0 = mais antigo)/frameCount
         * (2..6)/sequenceId, ja validado, com gate da base
         * satelite e decodificado em ate 512 px pelo servico.
         * O host monta por (sequenceId, frameIndex), descarta
         * sequencia velha/evento trocado e so entrega a completa
         * ao painel/core; incompleta nunca bloqueia o evento
         * (critico nao espera sequencia). Posse do Bitmap igual
         * a do frame unico: aceito guarda, recusado recicla.
         */
        void argosEventSequenceFrame(String eventId, Bitmap bitmap,
                ArgosProtocol.FrameMeta meta, int frameIndex,
                int frameCount, String sequenceId);
    }

    private static Host host;
    private static volatile long lastContactMs;
    private static volatile int lastHeartbeat = -1;
    private static volatile String lastShowResult = "nenhum";

    /** Contato autenticado do Argos (serviço); status nos ajustes. */
    static void noteContact(long epochMs) {
        if (epochMs > lastContactMs) lastContactMs = epochMs;
    }

    static void noteHeartbeat(boolean watching) {
        lastHeartbeat = watching ? 1 : 0;
    }

    static void noteShowResult(String result) {
        if (result != null && !result.isEmpty()) lastShowResult = result;
    }

    static String lastDiag() {
        String hb = lastHeartbeat < 0 ? "-" : String.valueOf(lastHeartbeat);
        return "HB: " + hb + " · SHOW: " + lastShowResult;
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
