package br.com.mosaicotv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Fila serial do host (2026-12-18, regra do dono: tudo entra
 * em L, um de cada vez, tempo inteiro, nada atropela, nenhum
 * aviso perdido — inclusive crítico espera a vez). SHOW com
 * aviso na tela enfileira FIFO sem teto e exibe depois, com o
 * tempo inteiro; dedup só de duplicata exata; expiresAt de
 * enfileirado não vence esperando.
 */
public class ArgosSerialQueueTest {

    private static Map<String, Object> fields(String eventId,
                                              String category,
                                              long durationMs) {
        Map<String, Object> fields = new HashMap<>();
        fields.put("eventId", eventId);
        fields.put("title", "Aviso " + eventId);
        fields.put("category", category);
        fields.put("severity", "Severe");
        fields.put("displayMode", "OVERLAY");
        fields.put("durationMs", durationMs);
        return fields;
    }

    private static ArgosProtocol.Event event(String eventId,
                                             String category,
                                             long durationMs) {
        ArgosProtocol.Event event = ArgosProtocol.parseEvent(
                fields(eventId, category, durationMs));
        assertNotNull(event);
        return event;
    }

    @Test public void showDuringActiveQueuesAndShowsAfterFullTime() {
        ArgosSerialQueue<String> queue = new ArgosSerialQueue<>();
        // Boletim tsunami sem ameaça na tela; atualização
        // sísmica chega no meio: enfileira, não substitui.
        assertEquals(ArgosSerialQueue.Offer.SHOW_NOW,
                queue.offer(event("tsunami-1", "tsunami", 30_000L),
                        "reply-tsunami"));
        assertEquals(ArgosSerialQueue.Offer.QUEUED,
                queue.offer(event("quake-1", "earthquake", 45_000L),
                        "reply-quake"));
        assertEquals("tsunami-1", queue.current().event.eventId);
        assertEquals(1, queue.waitingCount());

        // Atual termina o tempo inteiro; o próximo é promovido
        // com o tempo inteiro dele, sem desconto de espera.
        ArgosSerialQueue.Entry<String> next = queue.advance();
        assertNotNull(next);
        assertEquals("quake-1", next.event.eventId);
        assertEquals("reply-quake", next.payload);
        assertEquals(45_000L, next.event.visibleMs());
        assertEquals(0, queue.waitingCount());
        assertNull(queue.advance());
        assertNull(queue.current());
    }

    @Test public void fifoOrderWithNoCapAndNothingLost() {
        ArgosSerialQueue<String> queue = new ArgosSerialQueue<>();
        List<String> shown = new ArrayList<>();
        int total = 200;
        for (int i = 0; i < total; i++) {
            // Crítico no meio também espera a vez: FIFO estrito.
            String category = i == 100
                    ? "civil_defense" : "regional_earthquake";
            ArgosSerialQueue.Offer offer = queue.offer(
                    event("evt-" + i, category, 15_000L), "r" + i);
            assertEquals(i == 0
                            ? ArgosSerialQueue.Offer.SHOW_NOW
                            : ArgosSerialQueue.Offer.QUEUED,
                    offer);
        }
        assertEquals(total - 1, queue.waitingCount());
        while (queue.current() != null) {
            shown.add(queue.current().event.eventId);
            queue.advance();
        }
        assertEquals(total, shown.size());
        for (int i = 0; i < total; i++) {
            assertEquals("evt-" + i, shown.get(i));
        }
    }

    @Test public void dedupOnlyExactDuplicate() {
        ArgosSerialQueue<String> queue = new ArgosSerialQueue<>();
        Map<String, Object> original =
                fields("evt-1", "earthquake", 30_000L);
        original.put("magnitude", 6.6);
        assertEquals(ArgosSerialQueue.Offer.SHOW_NOW,
                queue.offer(ArgosProtocol.parseEvent(original), "r1"));
        // Reenvio idêntico: duplicata exata, não entra de novo.
        assertEquals(ArgosSerialQueue.Offer.DUPLICATE,
                queue.offer(ArgosProtocol.parseEvent(
                        new HashMap<>(original)), "r1-retry"));
        // Ack do original passa a ir para quem reenviou.
        assertEquals("r1-retry", queue.current().payload);
        // Mesmo eventId, magnitude revisada: atualização, entra.
        Map<String, Object> revised = new HashMap<>(original);
        revised.put("magnitude", 5.9);
        assertEquals(ArgosSerialQueue.Offer.QUEUED,
                queue.offer(ArgosProtocol.parseEvent(revised), "r2"));
        // Duplicata exata do enfileirado também não entra.
        assertEquals(ArgosSerialQueue.Offer.DUPLICATE,
                queue.offer(ArgosProtocol.parseEvent(
                        new HashMap<>(revised)), "r2-retry"));
        // Mesmo conteúdo, outro eventId: aviso novo, entra.
        Map<String, Object> other = new HashMap<>(original);
        other.put("eventId", "evt-2");
        assertEquals(ArgosSerialQueue.Offer.QUEUED,
                queue.offer(ArgosProtocol.parseEvent(other), "r3"));
        assertEquals(2, queue.waitingCount());
    }

    @Test public void queuedEventDoesNotExpireWhileWaiting() {
        ArgosSerialQueue<String> queue = new ArgosSerialQueue<>();
        long now = 1_700_000_000_000L;
        assertEquals(ArgosSerialQueue.Offer.SHOW_NOW,
                queue.offer(event("longo", "earthquake", 45_000L),
                        "r1"));
        Map<String, Object> queuedFields =
                fields("esperando", "storm_observation", 20_000L);
        // Validade curta: vence enquanto espera atrás do atual.
        queuedFields.put("expiresAtEpochMs", now + 5_000L);
        ArgosProtocol.Event queued =
                ArgosProtocol.parseEvent(queuedFields);
        assertNotNull(queued);
        assertFalse(queued.expired(now));
        assertEquals(ArgosSerialQueue.Offer.QUEUED,
                queue.offer(queued, "r2"));

        // 45 s depois a validade passou, mas quem foi aceito
        // exibe mesmo assim, com o tempo inteiro contado da
        // exibição — expiresAt não vence na fila.
        assertTrue(queued.expired(now + 45_000L));
        ArgosSerialQueue.Entry<String> next = queue.advance();
        assertNotNull(next);
        assertEquals("esperando", next.event.eventId);
        assertEquals(20_000L, next.event.visibleMs());
    }

    @Test public void hideQueuedAndDrainAckEveryone() {
        ArgosSerialQueue<String> queue = new ArgosSerialQueue<>();
        queue.offer(event("a", "tsunami", 30_000L), "ra");
        queue.offer(event("b", "earthquake", 30_000L), "rb");
        queue.offer(event("c", "brazil_earthquake", 30_000L), "rc");

        // HIDE do enfileirado: sai só ele, atual intacto.
        List<ArgosSerialQueue.Entry<String>> removed =
                queue.removeWaiting("b");
        assertEquals(1, removed.size());
        assertEquals("rb", removed.get(0).payload);
        assertEquals("a", queue.current().event.eventId);
        assertTrue(queue.removeWaiting("b").isEmpty());
        assertTrue(queue.contains("c"));
        assertFalse(queue.contains("b"));

        // Drenar (BYE/sair de assistindo): atual + fila, na
        // ordem, para ACK_DONE de cada um — ninguém some.
        List<ArgosSerialQueue.Entry<String>> drained =
                queue.drainAll();
        assertEquals(2, drained.size());
        assertEquals("a", drained.get(0).event.eventId);
        assertEquals("c", drained.get(1).event.eventId);
        assertNull(queue.current());
        assertEquals(0, queue.waitingCount());
        assertTrue(queue.drainAll().isEmpty());
    }

    @Test public void everyCategorySqueezesIntoLWhenToggleOn() {
        // Tudo em L no host: categoria que chegava OVERLAY
        // (regional/Brasil/storm/tsunami sem ameaça e irmãs)
        // recolhe com o toggle ligado; desligado pelo usuário
        // continua sobreposta (escolha explícita dele).
        for (String category : new String[]{
                "breaking_news", "earthquake", "tsunami",
                "brazil_earthquake", "regional_earthquake",
                "civil_defense", "civil_phone", "rain",
                "weather", "storm_hail", "storm_potential",
                "storm_observation", "market", "summary",
                "satellite", "voice", ""}) {
            ArgosProtocol.Event event =
                    event("evt-" + category, category, 15_000L);
            assertFalse(category + " chegou OVERLAY",
                    event.squeezes());
            assertTrue(category + " entra em L",
                    ArgosSettings.effectiveSqueeze(event, true));
            assertFalse(category + " toggle desligado = sobreposta",
                    ArgosSettings.effectiveSqueeze(event, false));
        }
    }
}
