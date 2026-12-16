package br.com.mosaicotv;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.assertEquals;


import org.junit.Test;

import java.util.Arrays;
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

    @Test public void phase1FieldsParseAndSanitize() {
        Map<String, Object> fields = validEvent();
        fields.put("kind", "earthquake");
        fields.put("state", "warning");
        fields.put("magnitude", 6.4);
        fields.put("previousMagnitude", 6.1);
        fields.put("depthKm", 35.0);
        fields.put("source", "USGS");
        fields.put("countryCode", "JP");
        fields.put("issuedAtEpochMs", 1_700_000_000_000L);
        fields.put("eventTimeEpochMs", 1_699_999_900_000L);
        fields.put("companionKind", "tsunami");
        fields.put("companionState", "warning");
        fields.put("demo", Boolean.TRUE);
        ArgosProtocol.Event event = ArgosProtocol.parseEvent(fields);
        assertNotNull(event);
        assertEquals("earthquake", event.kind);
        assertEquals(6.4, event.magnitude, 0.0001);
        assertEquals(35.0, event.depthKm, 0.0001);
        assertEquals("tsunami", event.companionKind);
        assertTrue(event.demo);
        assertFalse(event.replay);
    }

    @Test public void phase1AbsentFieldsStayAbsent() {
        // Argos da Fase 0 não manda os campos novos: nada é inventado.
        ArgosProtocol.Event event = ArgosProtocol.parseEvent(validEvent());
        assertNotNull(event);
        assertEquals("", event.kind);
        assertEquals("", event.message);
        assertTrue(Double.isNaN(event.magnitude));
        assertTrue(Double.isNaN(event.rainRateMmH));
        assertEquals(0L, event.issuedAtEpochMs);
        assertEquals(-1, event.rainArrivalMinutes);
        assertFalse(event.demo);
    }

    @Test public void phase1GarbageFieldsAreDropped() {
        Map<String, Object> fields = validEvent();
        fields.put("magnitude", 99.0);            // fora da faixa
        fields.put("depthKm", "fundo");           // tipo errado
        fields.put("rainRateMmH", Double.NaN);
        fields.put("issuedAtEpochMs", -5L);
        fields.put("rainArrivalMinutes", 999_999);
        fields.put("demo", "sim");                // só Boolean vale
        ArgosProtocol.Event event = ArgosProtocol.parseEvent(fields);
        assertNotNull(event);
        assertTrue(Double.isNaN(event.magnitude));
        assertTrue(Double.isNaN(event.depthKm));
        assertTrue(Double.isNaN(event.rainRateMmH));
        assertEquals(0L, event.issuedAtEpochMs);
        assertEquals(-1, event.rainArrivalMinutes);
        assertFalse(event.demo);
    }

    @Test public void phase3MapFieldsParseAndSanitize() {
        Map<String, Object> fields = validEvent();
        fields.put("kind", "tsunami");
        fields.put("mapJson", "{\"frame\":{\"minLon\":-180}}");
        fields.put("provider", "USGS");
        fields.put("catalog", "USGS_BR");
        fields.put("officialEventId", "us7000abcd");
        fields.put("aliases", Arrays.asList(
                "USGS:us7000abcd", "EMSC:20261215_0001", "lixo com espaço"));
        fields.put("companionKind", "earthquake");
        fields.put("companionOriginLatitude", -17.7);
        fields.put("companionOriginLongitude", 178.1);
        fields.put("companionMagnitude", 7.1);
        fields.put("companionDepthKm", 42.0);
        fields.put("companionMapJson", "{\"lines\":[]}");
        fields.put("companionProvider", "USGS");
        fields.put("companionCatalog", "USGS");
        fields.put("companionOfficialEventId", "us7000abce");
        fields.put("companionAliases",
                Arrays.asList("USGS:us7000abce"));
        ArgosProtocol.Event event = ArgosProtocol.parseEvent(fields);
        assertNotNull(event);
        assertEquals("{\"frame\":{\"minLon\":-180}}", event.mapJson);
        assertEquals("USGS", event.provider);
        assertEquals("USGS_BR", event.catalog);
        assertEquals("us7000abcd", event.officialEventId);
        // Alias inválido cai fora sem derrubar os demais.
        assertEquals(Arrays.asList(
                "USGS:us7000abcd", "EMSC:20261215_0001"), event.aliases);
        assertEquals(-17.7, event.companionOriginLatitude, 0.0);
        assertEquals(178.1, event.companionOriginLongitude, 0.0);
        assertEquals(7.1, event.companionMagnitude, 0.0);
        assertEquals(42.0, event.companionDepthKm, 0.0);
        assertEquals("{\"lines\":[]}", event.companionMapJson);
        assertEquals("us7000abce", event.companionOfficialEventId);
        assertEquals(Arrays.asList("USGS:us7000abce"),
                event.companionAliases);
    }

    @Test public void phase3AbsentAndGarbageStayAbsent() {
        // Argos antigo sem os campos da Fase 3: ausência, sem inventar.
        ArgosProtocol.Event absent = ArgosProtocol.parseEvent(validEvent());
        assertNotNull(absent);
        assertEquals("", absent.mapJson);
        assertEquals("", absent.provider);
        assertTrue(absent.aliases.isEmpty());
        assertTrue(Double.isNaN(absent.companionOriginLatitude));
        assertTrue(Double.isNaN(absent.companionMagnitude));
        assertEquals("", absent.companionMapJson);
        assertTrue(absent.companionAliases.isEmpty());

        Map<String, Object> fields = validEvent();
        fields.put("mapJson", "não é objeto");
        fields.put("provider", "com espaço");
        fields.put("aliases", "USGS:us1"); // tipo errado: lista ou nada
        // Par incompleto de coordenada do companion: cai inteiro.
        fields.put("companionOriginLatitude", -17.7);
        fields.put("companionMagnitude", 99.0);
        fields.put("companionDepthKm", "fundo");
        StringBuilder huge = new StringBuilder("{");
        for (int i = 0; i < 16_000; i++) huge.append('x');
        fields.put("companionMapJson", huge.append('}').toString());
        ArgosProtocol.Event event = ArgosProtocol.parseEvent(fields);
        assertNotNull(event);
        assertEquals("", event.mapJson);
        assertEquals("", event.provider);
        assertTrue(event.aliases.isEmpty());
        assertTrue(Double.isNaN(event.companionOriginLatitude));
        assertTrue(Double.isNaN(event.companionOriginLongitude));
        assertTrue(Double.isNaN(event.companionMagnitude));
        assertTrue(Double.isNaN(event.companionDepthKm));
        assertEquals("", event.companionMapJson);
    }

    private static Map<String, Object> frameFields() {
        Map<String, Object> fields = validEvent();
        fields.put("framePresent", true);
        fields.put("frameAtEpochMs", 1_700_000_000_000L);
        fields.put("frameSource", "radar");
        fields.put("frameScopeName", "São Paulo");
        fields.put("frameScopeWest", -47.5);
        fields.put("frameScopeSouth", -24.5);
        fields.put("frameScopeEast", -45.5);
        fields.put("frameScopeNorth", -22.5);
        fields.put("frameCredit", "INPE / DECEA");
        fields.put("framePartialCoverage", true);
        return fields;
    }

    @Test public void radarFrameMetaParsesAndCanonicalizes() {
        ArgosProtocol.Event event =
                ArgosProtocol.parseEvent(frameFields());
        assertNotNull(event);
        assertTrue(event.frameMeta.present);
        assertEquals(1_700_000_000_000L, event.frameMeta.atEpochMs);
        // Fonte da whitelist, canonizada em maiúsculas.
        assertEquals("RADAR", event.frameMeta.source);
        assertEquals("São Paulo", event.frameMeta.scopeName);
        assertEquals(-47.5, event.frameMeta.scopeWest, 0.0);
        assertEquals(-22.5, event.frameMeta.scopeNorth, 0.0);
        assertEquals("INPE / DECEA", event.frameMeta.credit);
        assertTrue(event.frameMeta.partialCoverage);
    }

    @Test public void rainFrameExpectedParsesWithoutMeta() {
        // Chuva, frame a caminho: expectativa sem meta inventado.
        Map<String, Object> fields = validEvent();
        fields.put("category", "rain");
        fields.put("frameExpected", true);
        ArgosProtocol.Event event = ArgosProtocol.parseEvent(fields);
        assertNotNull(event);
        assertTrue(event.frameExpected);
        assertFalse(event.frameMeta.present);
        // Argos antigo sem o campo: false. Só Boolean vale.
        assertFalse(ArgosProtocol.parseEvent(validEvent()).frameExpected);
        fields.put("frameExpected", "sim");
        assertFalse(ArgosProtocol.parseEvent(fields).frameExpected);
    }

    @Test public void radarFrameMetaAbsentStaysAbsent() {
        // Argos antigo sem o meta: ausência, nunca placeholder.
        ArgosProtocol.Event event = ArgosProtocol.parseEvent(validEvent());
        assertNotNull(event);
        assertFalse(event.frameMeta.present);
        // framePresent falso ignora o resto dos campos.
        Map<String, Object> fields = frameFields();
        fields.put("framePresent", false);
        assertFalse(ArgosProtocol.parseEvent(fields).frameMeta.present);
        fields.put("framePresent", "sim"); // só Boolean vale
        assertFalse(ArgosProtocol.parseEvent(fields).frameMeta.present);
    }

    @Test public void radarFrameMetaGarbageBecomesAbsence() {
        // Qualquer lixo essencial derruba o meta inteiro.
        String[] keys = {"frameAtEpochMs", "frameSource",
                "frameScopeName", "frameScopeWest", "frameScopeSouth",
                "frameScopeEast", "frameScopeNorth"};
        Object[] garbage = {-5L, "pirata", "  ", Double.NaN,
                -91.0, "leste", 91.0};
        for (int i = 0; i < keys.length; i++) {
            Map<String, Object> fields = frameFields();
            fields.put(keys[i], garbage[i]);
            assertFalse(keys[i] + " lixo vira ausência",
                    ArgosProtocol.parseEvent(fields).frameMeta.present);
        }
        // Escopo desordenado (oeste >= leste, sul >= norte).
        Map<String, Object> fields = frameFields();
        fields.put("frameScopeWest", -45.5);
        fields.put("frameScopeEast", -47.5);
        assertFalse(ArgosProtocol.parseEvent(fields).frameMeta.present);
        fields = frameFields();
        fields.put("frameScopeSouth", -22.5);
        fields.put("frameScopeNorth", -24.5);
        assertFalse(ArgosProtocol.parseEvent(fields).frameMeta.present);
        // Crédito gigante só apara no teto, não derruba o meta.
        fields = frameFields();
        StringBuilder huge = new StringBuilder();
        for (int i = 0; i < 500; i++) huge.append('x');
        fields.put("frameCredit", huge.toString());
        ArgosProtocol.Event event = ArgosProtocol.parseEvent(fields);
        assertTrue(event.frameMeta.present);
        assertEquals(160, event.frameMeta.credit.length());
    }

    @Test public void eventFrameParsesAndValidates() {
        Map<String, Object> fields = frameFields();
        fields.put("frameMime", "image/jpeg");
        fields.put("frameWidth", 400);
        fields.put("frameHeight", 500);
        fields.put("frameBytes", new byte[1024]);
        ArgosProtocol.EventFrame frame =
                ArgosProtocol.parseEventFrame(fields);
        assertNotNull(frame);
        assertEquals("evt-1", frame.eventId);
        assertTrue(frame.meta.present);
        assertEquals("image/jpeg", frame.mime);
        assertEquals(400, frame.width);
        assertEquals(1024, frame.bytes.length);

        // Lixo em qualquer campo: null, descartado em silêncio.
        fields.put("frameBytes",
                new byte[ArgosProtocol.MAX_FRAME_BYTES + 1]);
        assertNull(ArgosProtocol.parseEventFrame(fields));
        fields.put("frameBytes", new byte[0]);
        assertNull(ArgosProtocol.parseEventFrame(fields));
        fields.put("frameBytes", "não é byte[]");
        assertNull(ArgosProtocol.parseEventFrame(fields));
        fields.put("frameBytes", new byte[16]);
        fields.put("frameMime", "image/gif");
        assertNull(ArgosProtocol.parseEventFrame(fields));
        fields.put("frameMime", "image/png");
        fields.put("frameWidth",
                ArgosProtocol.MAX_FRAME_DIMENSION + 1);
        assertNull(ArgosProtocol.parseEventFrame(fields));
        fields.put("frameWidth", 0);
        assertNull(ArgosProtocol.parseEventFrame(fields));
        fields.put("frameWidth", 400);
        fields.remove("eventId");
        assertNull(ArgosProtocol.parseEventFrame(fields));
        assertNull(ArgosProtocol.parseEventFrame(null));
    }

    @Test public void radarFrameCapabilityIsSeparateBit() {
        assertEquals(16, ArgosProtocol.CAPABILITY_RADAR_FRAME);
        assertEquals(6, ArgosProtocol.MSG_EVENT_FRAME);
        assertEquals(262_144, ArgosProtocol.MAX_FRAME_BYTES);
        assertEquals(0, ArgosProtocol.CAPABILITIES
                & ArgosProtocol.CAPABILITY_RADAR_FRAME);
        assertEquals(1, ArgosProtocol.VERSION);
    }

    @Test public void officialMapCapabilityIsSeparateBit() {
        assertEquals(8, ArgosProtocol.CAPABILITY_OFFICIAL_MAP);
        assertEquals(0, ArgosProtocol.CAPABILITIES
                & ArgosProtocol.CAPABILITY_OFFICIAL_MAP);
    }

    @Test public void officialTarjaCapabilityIsSeparateBit() {
        // VERSION continua 1 (cliente da Fase 0 recusa outra versão);
        // a tarja oficial é bit novo, fora das capacidades base.
        assertEquals(1, ArgosProtocol.VERSION);
        assertEquals(0, ArgosProtocol.CAPABILITIES
                & ArgosProtocol.CAPABILITY_OFFICIAL_TARJA);
        assertTrue((ArgosProtocol.CAPABILITIES
                & ArgosProtocol.CAPABILITY_L) != 0);
        assertTrue((ArgosProtocol.CAPABILITIES
                & ArgosProtocol.CAPABILITY_OVERLAY) != 0);
    }
}
