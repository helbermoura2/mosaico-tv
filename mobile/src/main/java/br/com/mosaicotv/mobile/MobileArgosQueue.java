package br.com.mosaicotv.mobile;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/**
 * Fila serial dos avisos do Argos no Mosaico Mobile: um de cada vez,
 * tempo cheio de cada exibição, nada atropela, nada se perde e nada
 * repete (o anti-repetição de 24 h é do MobileArgosDedupe, aplicado
 * ao enfileirar). Classe pura para os testes de unidade.
 */
final class MobileArgosQueue {
    static final class Item {
        final MobileArgosEvent event;
        final boolean replay;
        final MobileArgosBridge.DoneListener done;

        Item(MobileArgosEvent event, boolean replay,
             MobileArgosBridge.DoneListener done) {
            this.event = event;
            this.replay = replay;
            this.done = done;
        }
    }

    private final ArrayDeque<Item> items = new ArrayDeque<>();

    synchronized void enqueue(MobileArgosEvent event, boolean replay,
                              MobileArgosBridge.DoneListener done) {
        if (event != null) items.addLast(new Item(event, replay, done));
    }

    synchronized Item poll() {
        return items.pollFirst();
    }

    synchronized boolean isEmpty() {
        return items.isEmpty();
    }

    synchronized int size() {
        return items.size();
    }

    /** Remove os itens do id (null = todos) e devolve os removidos. */
    synchronized List<Item> remove(String eventId) {
        List<Item> removed = new ArrayList<>();
        items.removeIf(item -> {
            boolean match = eventId == null || eventId.equals(item.event.id);
            if (match) removed.add(item);
            return match;
        });
        return removed;
    }
}
