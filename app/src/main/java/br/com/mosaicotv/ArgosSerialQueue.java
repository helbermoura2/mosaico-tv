package br.com.mosaicotv;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;

/**
 * Fila serial do host (regra do dono, 2026-12-18: tudo entra em
 * L, fila serial, um de cada vez, tempo inteiro, nada atropela,
 * nenhum aviso perdido — inclusive crítico espera a vez).
 *
 * Segunda linha de defesa do Mosaico: o Argos continua o cérebro
 * da fila dele, mas um SHOW_EVENT que chegue com outro aviso na
 * tela NUNCA substitui o atual em silêncio aqui. Ele enfileira
 * (FIFO, sem teto) e só vira o atual quando o anterior termina
 * o tempo inteiro dele. Quem chama (MainActivity) manda os acks
 * nesta ordem por aviso: ACK_RECEIVED ao aceitar/enfileirar
 * (serviço, antes daqui), ACK_SHOWING só quando o aviso é
 * exibido de verdade e ACK_DONE no fim do tempo dele — nunca
 * "replaced" por ocupação.
 *
 * Dedup só de duplicata EXATA (todos os campos do protocolo
 * iguais, ver {@link ArgosProtocol.Event#exactDuplicateOf}):
 * reenvio idêntico do mesmo aviso enquanto ele está na tela ou
 * na fila não entra duas vezes; mesmo eventId com qualquer
 * campo diferente é atualização/aviso novo e enfileira como
 * qualquer outro — na dúvida, mostra, nunca perde.
 *
 * expiresAtEpochMs não é reavaliado aqui: validade vencida
 * ANTES da chegada é barrada no serviço (ACK_DONE error, o
 * Argos cobre pelo overlay); depois de aceito, o aviso espera
 * a vez dele sem vencer na fila e o tempo em tela
 * (durationMs inteiro) conta da exibição confirmada.
 *
 * Classe pura (sem Android): o payload é o replyTo de quem
 * chamou, opaco para a fila. Uso só na thread principal, como
 * o resto da ponte Argos.
 */
final class ArgosSerialQueue<T> {

    /** Um aviso aceito: evento + payload (replyTo) de quem mandou. */
    static final class Entry<T> {
        /** Trocado só pelo merge de contexto silencioso. */
        ArgosProtocol.Event event;
        /** Atualizado no reenvio exato: ack vai ao remetente novo. */
        T payload;

        Entry(ArgosProtocol.Event event, T payload) {
            this.event = event;
            this.payload = payload;
        }
    }

    enum Offer {
        /** Fila vazia: este aviso é o atual e exibe já. */
        SHOW_NOW,
        /** Há aviso na tela (ou na frente): espera a vez, FIFO. */
        QUEUED,
        /** Duplicata exata do atual ou de um enfileirado: não entra. */
        DUPLICATE
    }

    private Entry<T> current;
    private final Deque<Entry<T>> waiting = new ArrayDeque<>();

    /**
     * Aceita um aviso. Sem teto silencioso: quantos chegarem,
     * quantos esperam — nenhum é descartado por ocupação, por
     * categoria ou por severidade (crítico também espera a vez;
     * quem ordena prioridade é a fila do Argos, aqui é FIFO
     * estrito da ordem de chegada).
     */
    Offer offer(ArgosProtocol.Event event, T payload) {
        Entry<T> duplicate = exactDuplicateOf(event);
        if (duplicate != null) {
            // Mesmo aviso reenviado (ex.: Argos reiniciou):
            // SHOWING/DONE vão para o replyTo mais novo, senão
            // quem reenviou ficaria sem ack e cairia no overlay
            // duplicado por timeout.
            duplicate.payload = payload;
            return Offer.DUPLICATE;
        }
        Entry<T> entry = new Entry<>(event, payload);
        if (current == null && waiting.isEmpty()) {
            current = entry;
            return Offer.SHOW_NOW;
        }
        waiting.addLast(entry);
        return Offer.QUEUED;
    }

    /**
     * Update silencioso de contexto (SHOW do mesmo eventId só
     * com contexto sísmico melhor, ver
     * ArgosProtocol.Event.isContextOnlyUpdateOf): aplica o
     * merge no atual ou no enfileirado com esse id, no lugar,
     * sem entrar na fila de novo, sem reentrada e sem relógio
     * novo. Devolve a entrada atualizada (o chamador atualiza
     * a lateral se for a atual) ou null se não é update de
     * contexto de nenhum aviso conhecido — aí o SHOW segue o
     * caminho normal da fila (revisão de magnitude incluída).
     * O payload não troca: SHOWING/DONE continuam do original.
     */
    Entry<T> applyContextUpdate(ArgosProtocol.Event event) {
        if (event == null) return null;
        if (current != null
                && event.isContextOnlyUpdateOf(current.event)) {
            current.event = current.event.mergedContext(event);
            return current;
        }
        for (Entry<T> entry : waiting) {
            if (event.isContextOnlyUpdateOf(entry.event)) {
                entry.event = entry.event.mergedContext(event);
                return entry;
            }
        }
        return null;
    }

    private Entry<T> exactDuplicateOf(ArgosProtocol.Event event) {
        if (current != null
                && current.event.exactDuplicateOf(event)) {
            return current;
        }
        for (Entry<T> entry : waiting) {
            if (entry.event.exactDuplicateOf(event)) return entry;
        }
        return null;
    }

    /** Aviso na tela agora, ou null. */
    Entry<T> current() {
        return current;
    }

    /** Quantos esperam atrás do atual. */
    int waitingCount() {
        return waiting.size();
    }

    /** true se algum aviso (atual ou enfileirado) tem este id. */
    boolean contains(String eventId) {
        if (eventId == null) return false;
        if (current != null
                && eventId.equals(current.event.eventId)) {
            return true;
        }
        for (Entry<T> entry : waiting) {
            if (eventId.equals(entry.event.eventId)) return true;
        }
        return false;
    }

    /**
     * O atual terminou (tempo inteiro, ou HIDE dele): promove o
     * próximo da fila a atual e o devolve para exibição
     * imediata, ou null se a fila esvaziou. O chamador manda o
     * ACK_DONE do que terminou ANTES do ACK_SHOWING do próximo.
     * Nenhuma validade é reavaliada na promoção: quem esperou
     * na fila exibe com o tempo inteiro, mesmo que o
     * expiresAtEpochMs tenha passado enquanto esperava.
     */
    Entry<T> advance() {
        current = waiting.pollFirst();
        return current;
    }

    /**
     * Remove da fila de espera todos os avisos com este id
     * (HIDE_EVENT de aviso ainda não exibido) e os devolve na
     * ordem em que esperavam, para o chamador fechar cada um
     * com ACK_DONE hidden. O atual não é tocado aqui. Lista
     * vazia = nenhum enfileirado com esse id.
     */
    List<Entry<T>> removeWaiting(String eventId) {
        if (eventId == null) return Collections.emptyList();
        List<Entry<T>> removed = new ArrayList<>();
        waiting.removeIf(entry -> {
            if (eventId.equals(entry.event.eventId)) {
                removed.add(entry);
                return true;
            }
            return false;
        });
        return removed;
    }

    /**
     * Esvazia tudo (BYE do Argos, sair de assistindo): devolve
     * o atual seguido dos enfileirados, na ordem, para o
     * chamador fechar CADA um com ACK_DONE — nenhum aviso
     * aceito some sem ack, para o Argos poder cobrir pelo
     * overlay dele o que não foi exibido aqui.
     */
    List<Entry<T>> drainAll() {
        List<Entry<T>> drained = new ArrayList<>();
        if (current != null) drained.add(current);
        drained.addAll(waiting);
        current = null;
        waiting.clear();
        return drained;
    }
}
