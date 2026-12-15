package br.com.mosaicotv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.HashMap;
import java.util.Map;

public class ArgosProtocolTest {
    private static Map<String, Object> validEvent() {
        Map<String, Object> fields = new HashMap<>();
        fields.put("eventId", "evt-1");
        fields.put("title", "Alerta severo de chuva");
        fields.put("detail", "Defesa Civil: evite áreas alagadas");
        fields.put("severity", "ALERTA SEVERO");
        fields.put("category", "Defesa Civil");
        fields.put("displayMode", "L");
        fields.put("durationMs", 20_000L);
        fields.put("expiresAtEpochMs", 0L);
        return fields;
    }

    @Test public void parsesValidEvent() {
        ArgosProtocol.Event event = ArgosProtocol.parseEvent(validEvent());
        assertNotNull(event);
        assertEquals("evt-1", event.eventId);
        assertEquals("Alerta severo de chuva", event.title);
        assertTrue(event.squeezes());
        assertEquals(20_000L, event.durationMs);
    }

    @Test public void rejectsEventWithoutIdOrTitle() {
        Map<String, Object> fields = validEvent();
        fields.remove("eventId");
        assertNull(ArgosProtocol.parseEvent(fields));
        fields = validEvent();
        fields.put("title", "   ");
        assertNull(ArgosProtocol.parseEvent(fields));
        assertNull(ArgosProtocol.parseEvent(null));
    }

    @Test public void displayModeDecidesSqueeze() {
        assertEquals(ArgosProtocol.DisplayMode.L,
                ArgosProtocol.DisplayMode.parse("L"));
        assertEquals(ArgosProtocol.DisplayMode.L,
                ArgosProtocol.DisplayMode.parse(" l "));
        assertEquals(ArgosProtocol.DisplayMode.OVERLAY,
                ArgosProtocol.DisplayMode.parse("OVERLAY"));
        // Desconhecido/ausente nunca recolhe o vídeo.
        assertEquals(ArgosProtocol.DisplayMode.OVERLAY,
                ArgosProtocol.DisplayMode.parse("fullscreen"));
        assertEquals(ArgosProtocol.DisplayMode.OVERLAY,
                ArgosProtocol.DisplayMode.parse(null));
    }

    @Test public void durationIsClampedAndDefaults() {
        Map<String, Object> fields = validEvent();
        fields.put("durationMs", 1L);
        assertEquals(ArgosProtocol.MIN_DURATION_MS,
                ArgosProtocol.parseEvent(fields).durationMs);
        fields.put("durationMs", 999_999_999L);
        assertEquals(ArgosProtocol.MAX_DURATION_MS,
                ArgosProtocol.parseEvent(fields).durationMs);
        fields.remove("durationMs");
        assertEquals(ArgosProtocol.DEFAULT_DURATION_MS,
                ArgosProtocol.parseEvent(fields).durationMs);
    }

    @Test public void expiryCapsVisibleTime() {
        Map<String, Object> fields = validEvent();
        fields.put("expiresAtEpochMs", 105_000L);
        ArgosProtocol.Event event = ArgosProtocol.parseEvent(fields);
        assertEquals(5_000L, event.visibleMs(100_000L));
        assertFalse(event.expired(100_000L));
        assertTrue(event.expired(105_000L));
    }

    @Test public void authenticationNeedsPackageAndFingerprint() {
        String[] argos = {ArgosProtocol.ARGOS_PACKAGE};
        assertTrue(ArgosProtocol.isAuthorized(argos,
                ArgosProtocol.ARGOS_CERT_SHA256));
        // Fingerprint com ':' e caixa alta também confere.
        assertTrue(ArgosProtocol.isAuthorized(argos,
                ArgosProtocol.ARGOS_CERT_SHA256.toUpperCase()
                        .replaceAll("(.{2})", "$1:")));
        // Pacote certo, certificado errado: recusa.
        assertFalse(ArgosProtocol.isAuthorized(argos,
                "0000000000000000000000000000000000000000000000000000000000000000"));
        // Certificado certo, pacote errado: recusa.
        assertFalse(ArgosProtocol.isAuthorized(
                new String[] {"com.example.fake"},
                ArgosProtocol.ARGOS_CERT_SHA256));
        assertFalse(ArgosProtocol.isAuthorized(null,
                ArgosProtocol.ARGOS_CERT_SHA256));
        assertFalse(ArgosProtocol.isAuthorized(argos, null));
    }
}
