package br.com.mosaicotv.mobile;

import org.junit.Test;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class MobileArgosTest {

    @Test
    public void protocolAuthorizesValidArgosPackageAndCert() {
        assertTrue(MobileArgosProtocol.isAuthorized(
                new String[]{"top.monitorglobal.mobile.dev"},
                MobileArgosProtocol.ARGOS_CERT_SHA256));
        assertTrue(MobileArgosProtocol.isAuthorized(
                new String[]{"top.monitorglobal.mobile"},
                MobileArgosProtocol.ARGOS_CERT_SHA256));
        assertFalse(MobileArgosProtocol.isAuthorized(
                new String[]{"top.monitorglobal.tv"},
                MobileArgosProtocol.ARGOS_CERT_SHA256));
        assertFalse(MobileArgosProtocol.isAuthorized(
                new String[]{"com.evil.app"},
                MobileArgosProtocol.ARGOS_CERT_SHA256));
        assertFalse(MobileArgosProtocol.isAuthorized(
                new String[]{"top.monitorglobal.mobile.dev"},
                "00:11:22:33"));
    }

    @Test
    public void protocolParsesEventAndCapsDuration() {
        Map<String, Object> fields = new HashMap<>();
        fields.put("eventId", "us7000abc");
        fields.put("kind", "earthquake");
        fields.put("title", "Sismo M6.2");
        fields.put("detail", "Costa do Chile");
        fields.put("issuedAtEpochMs", 1_700_000_060_000L);
        fields.put("eventTimeEpochMs", 1_700_000_000_000L);
        fields.put("latitude", -33.4);
        fields.put("longitude", -71.6);
        fields.put("magnitude", 6.2);
        fields.put("durationMs", 999_999L);

        MobileArgosEvent ev = MobileArgosProtocol.parseEvent(fields);
        assertNotNull(ev);
        assertEquals("us7000abc", ev.id);
        assertEquals("earthquake", ev.kind);
        assertEquals("Costa do Chile", ev.detail);
        assertEquals(1_700_000_060_000L, ev.issuedAtEpochMs);
        assertEquals(1_700_000_000_000L, ev.eventTimeEpochMs);
        assertEquals(-33.4, ev.latitude, 0.001);
        assertEquals(-71.6, ev.longitude, 0.001);
        assertEquals(6.2, ev.magnitude, 0.01);
        assertEquals(MobileArgosProtocol.MAX_DURATION_MS, ev.durationMs);
    }

    @Test
    public void protocolAcceptsArgosNoticeKinds() {
        for (String kind : Arrays.asList("rain", "weather", "daily", "tsunami")) {
            Map<String, Object> fields = new HashMap<>();
            fields.put("eventId", "notice-" + kind);
            fields.put("kind", kind);
            fields.put("title", "Aviso " + kind);
            fields.put("detail", "Detalhe");
            fields.put("issuedAtEpochMs", 1_700_000_000_000L);
            fields.put("eventTimeEpochMs", 1_700_000_000_000L);
            MobileArgosEvent ev = MobileArgosProtocol.parseEvent(fields);
            assertNotNull(kind, ev);
            assertEquals(kind, ev.kind);
        }
        assertTrue(MobileArgosProtocol.isSeismicKind("earthquake"));
        assertTrue(MobileArgosProtocol.isSeismicKind("tsunami"));
        assertFalse(MobileArgosProtocol.isSeismicKind("rain"));
    }

    @Test
    public void protocolRejectsEmptyEventIdAndUnknownKind() {
        Map<String, Object> fields = new HashMap<>();
        fields.put("kind", "earthquake");
        assertNull(MobileArgosProtocol.parseEvent(fields));

        fields.put("eventId", "x1");
        fields.put("kind", "unknown");
        fields.put("title", "Aviso");
        fields.put("issuedAtEpochMs", 1_700_000_000_000L);
        assertNull(MobileArgosProtocol.parseEvent(fields));
    }

    private static MobileArgosEvent event(String id, String kind, long eventTime) {
        MobileArgosEvent.Builder b = new MobileArgosEvent.Builder();
        b.id = id;
        b.kind = kind;
        b.title = "Aviso " + id;
        b.issuedAtEpochMs = eventTime;
        b.eventTimeEpochMs = eventTime;
        b.magnitude = 6.1;
        b.latitude = -33.4;
        b.longitude = -71.6;
        return b.build();
    }

    @Test
    public void dedupeDetectsDuplicateByIdAndSignature() {
        MobileArgosDedupe dedupe = new MobileArgosDedupe();
        long now = 1_700_000_000_000L;

        MobileArgosEvent first = event("usgs-1", "earthquake", now);
        assertFalse(dedupe.seen(first, now));
        assertTrue(dedupe.claim(first, now));

        // Mesmo id: não repete.
        assertTrue(dedupe.seen(first, now + 5_000L));
        assertFalse(dedupe.claim(first, now + 5_000L));

        // Id diferente, mesma assinatura física dentro da janela.
        MobileArgosEvent mirror = event("argos-1", "earthquake", now + 10_000L);
        assertTrue(dedupe.seen(mirror, now + 15_000L));
        assertFalse(dedupe.claim(mirror, now + 15_000L));

        // Aviso de chuva com id novo não funde com o sismo.
        MobileArgosEvent rain = event("rain-1", "rain", now + 10_000L);
        assertTrue(dedupe.claim(rain, now + 15_000L));
    }

    @Test
    public void portraitLGeometryKeepsVideoReadable() {
        // Celular em pé 1080px: vídeo com 70% (756px), DETALHES 30%.
        assertEquals(756, MobileArgosMapper.portraitVideoWidth(1080));
        assertEquals(324, MobileArgosMapper.portraitColumnWidth(1080));
        assertEquals(1080, MobileArgosMapper.portraitVideoWidth(1080)
                + MobileArgosMapper.portraitColumnWidth(1080));
    }

    @Test
    public void queueIsSerialFifoAndHideRemovesQueued() {
        MobileArgosQueue queue = new MobileArgosQueue();
        long now = 1_700_000_000_000L;
        queue.enqueue(event("a", "earthquake", now), false, null);
        queue.enqueue(event("b", "rain", now), false, null);
        queue.enqueue(event("c", "daily", now), false, null);
        assertEquals(3, queue.size());
        assertEquals("a", queue.poll().event.id);

        List<MobileArgosQueue.Item> removed = queue.remove("b");
        assertEquals(1, removed.size());
        assertEquals("b", removed.get(0).event.id);
        assertEquals("c", queue.poll().event.id);
        assertTrue(queue.isEmpty());
    }
}
