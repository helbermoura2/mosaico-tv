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

    @Test public void visibleTimeIsWholeDurationNotExpiry() {
        // Beta107 (foto do Breaking M6,6: tempo parecendo ~10 s
        // em vez dos 45 s do overlay): visibleMs é o durationMs
        // inteiro (slot + tail), ancorado na exibição confirmada
        // por quem agenda — expiresAt é validade separada, com
        // folga do remetente, e NÃO desconta latência de
        // chegada/fila. expired() continua barrando o evento já
        // vencido antes de exibir.
        Map<String, Object> fields = validEvent();
        fields.put("durationMs", 45_000L);
        fields.put("expiresAtEpochMs", 105_000L);
        ArgosProtocol.Event event = ArgosProtocol.parseEvent(fields);
        assertNotNull(event);
        assertEquals(45_000L, event.visibleMs());
        assertFalse(event.expired(100_000L));
        assertTrue(event.expired(105_000L));
        // Mesmo com a validade vencendo no meio da presença, o
        // tempo em tela não encolhe: quem já está exibindo fica
        // o tempo que era no overlay.
        assertEquals(45_000L, event.visibleMs());
    }

    @Test public void hostCapNeverCutsRealPresenceTime() {
        // Nenhum teto do host corta o tempo que era: presença
        // real de todas as categorias (M6 45 s, M7/M8 com tail,
        // pareado 32 s, irmãos Brasil/regional) passa inteira;
        // o teto é só sanidade anti-trava para o absurdo.
        for (long duration : new long[]{
                32_000L, 45_000L, 60_000L, 75_000L, 180_000L}) {
            Map<String, Object> fields = validEvent();
            fields.put("durationMs", duration);
            ArgosProtocol.Event event =
                    ArgosProtocol.parseEvent(fields);
            assertNotNull(event);
            assertEquals(duration, event.durationMs);
            assertEquals(duration, event.visibleMs());
        }
        assertTrue(ArgosProtocol.MAX_DURATION_MS >= 600_000L);
    }

    @Test public void civilDefenseCappedAt17SecondsInL() {
        // Defesa Civil no máximo ~17 s também no L, mesmo se um
        // Argos antigo mandar 30 s; cell broadcast (civil_phone*)
        // segue com 20 s próprios e o resto não é cortado.
        Map<String, Object> fields = validEvent();
        fields.put("category", "civil_defense");
        fields.put("durationMs", 30_000L);
        assertEquals(17_000L,
                ArgosProtocol.parseEvent(fields).durationMs);
        assertEquals(17_000L,
                ArgosProtocol.parseEvent(fields).visibleMs());
        fields.put("category", "civil_replay");
        fields.put("durationMs", 20_000L);
        assertEquals(17_000L,
                ArgosProtocol.parseEvent(fields).durationMs);
        fields.put("category", "civil_phone");
        assertEquals(20_000L,
                ArgosProtocol.parseEvent(fields).durationMs);
        fields.put("category", "civil_phone_replay");
        assertEquals(20_000L,
                ArgosProtocol.parseEvent(fields).durationMs);
        fields.put("category", "breaking_news");
        fields.put("durationMs", 45_000L);
        assertEquals(45_000L,
                ArgosProtocol.parseEvent(fields).durationMs);
    }

    @Test public void seismicMmiParsesSanitizesAndStaysAbsent() {
        // Intensidade estimada opcional da lateral sísmica:
        // faixa 0..12, NaN/ausente = sem intensidade.
        Map<String, Object> fields = validEvent();
        fields.put("seismicMmi", 7.2);
        ArgosProtocol.Event event = ArgosProtocol.parseEvent(fields);
        assertNotNull(event);
        assertEquals(7.2, event.seismicMmi, 0.0001);

        fields.put("seismicMmi", 0.0);
        assertEquals(0.0,
                ArgosProtocol.parseEvent(fields).seismicMmi, 0.0);
        fields.put("seismicMmi", 12.0);
        assertEquals(12.0,
                ArgosProtocol.parseEvent(fields).seismicMmi, 0.0);

        for (Object garbage : new Object[]{
                -0.1, 12.1, Double.NaN,
                Double.POSITIVE_INFINITY, "VII"}) {
            fields.put("seismicMmi", garbage);
            assertTrue("lixo vira ausência: " + garbage,
                    Double.isNaN(ArgosProtocol
                            .parseEvent(fields).seismicMmi));
        }
        fields.remove("seismicMmi");
        assertTrue(Double.isNaN(
                ArgosProtocol.parseEvent(fields).seismicMmi));
    }

    @Test public void seismicSummariesParseSanitizeAndStayAbsent() {
        // Resumos reais opcionais da fonte: teto 320 (o mesmo
        // do remetente), controle fora, espaços colapsados;
        // ausente/não-texto = "" e nenhuma linha é inventada.
        Map<String, Object> fields = validEvent();
        fields.put("populationSummary",
                "  População exposta: ~53.000\n\u0007 pessoas  ");
        fields.put("nearbySummary",
                "Cidades de referência: Luganville 197 km");
        fields.put("feltSummary", "Relatos: sentido em Port-Vila");
        ArgosProtocol.Event event = ArgosProtocol.parseEvent(fields);
        assertNotNull(event);
        assertEquals("População exposta: ~53.000 pessoas",
                event.populationSummary);
        assertEquals("Cidades de referência: Luganville 197 km",
                event.nearbySummary);
        assertEquals("Relatos: sentido em Port-Vila",
                event.feltSummary);

        StringBuilder longText = new StringBuilder();
        for (int i = 0; i < 400; i++) longText.append('a');
        fields.put("populationSummary", longText.toString());
        assertEquals(320, ArgosProtocol.parseEvent(fields)
                .populationSummary.length());

        fields.put("populationSummary", 42);
        fields.remove("nearbySummary");
        fields.put("feltSummary", "   ");
        event = ArgosProtocol.parseEvent(fields);
        assertEquals("", event.populationSummary);
        assertEquals("", event.nearbySummary);
        assertEquals("", event.feltSummary);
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

    @Test public void serialAllLCapabilityAnnouncedInBase() {
        // Fila serial + tudo em L no host: bit 32 nas
        // capacidades base (o host sempre enfileira/recolhe),
        // VERSION continua 1. Com ele, ACK_RECEIVED =
        // aceito/enfileirado e demora do ACK_SHOWING não é
        // falha nem motivo de overlay duplicado no Argos.
        assertEquals(32, ArgosProtocol.CAPABILITY_SERIAL_ALL_L);
        assertTrue((ArgosProtocol.CAPABILITIES
                & ArgosProtocol.CAPABILITY_SERIAL_ALL_L) != 0);
        assertEquals(1, ArgosProtocol.VERSION);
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

    private static Map<String, Object> marketFields() {
        Map<String, Object> fields = validEvent();
        fields.put("category", "market");
        fields.put("title", "COTAÇÕES");
        fields.put("marketLabels",
                new String[]{"Dólar", "Brent", "Ibovespa"});
        fields.put("marketValues",
                new String[]{"R$ 5,43", "US$ 82,10", "128.450"});
        fields.put("marketChanges",
                new String[]{"+0,42%", "-1,10%", ""});
        fields.put("marketSeries", new String[]{
                "5.38,5.40,5.41,5.43", "", "128450"});
        fields.put("marketAsOf", 1_700_000_000_000L);
        fields.put("marketSource", "BCB");
        return fields;
    }

    @Test public void marketParsesParallelArraysAndSeries() {
        ArgosProtocol.Event event =
                ArgosProtocol.parseEvent(marketFields());
        assertNotNull(event);
        assertTrue(event.market.present);
        assertEquals(3, event.market.size());
        assertEquals("Dólar", event.market.labels.get(0));
        assertEquals("R$ 5,43", event.market.values.get(0));
        assertEquals("+0,42%", event.market.changes.get(0));
        assertEquals("", event.market.changes.get(2));
        assertEquals(4, event.market.series.get(0).size());
        assertEquals(5.43, event.market.series.get(0).get(3), 0.0);
        // Série vazia = sem gráfico; 1 ponto idem no desenho.
        assertTrue(event.market.series.get(1).isEmpty());
        assertEquals(1, event.market.series.get(2).size());
        assertEquals(1_700_000_000_000L, event.market.asOfEpochMs);
        assertEquals("BCB", event.market.source);
        assertTrue(event.squeezes());
    }

    @Test public void marketAbsentStaysAbsent() {
        ArgosProtocol.Event event =
                ArgosProtocol.parseEvent(validEvent());
        assertNotNull(event);
        assertFalse(event.market.present);
        assertEquals(0, event.market.size());
        // changes/series ausentes = vazio por item, cards ficam.
        Map<String, Object> fields = marketFields();
        fields.remove("marketChanges");
        fields.remove("marketSeries");
        ArgosProtocol.Event partial =
                ArgosProtocol.parseEvent(fields);
        assertNotNull(partial);
        assertTrue(partial.market.present);
        assertEquals("", partial.market.changes.get(0));
        assertTrue(partial.market.series.get(0).isEmpty());
    }

    @Test public void marketDivergentSizesDiscardWholeMarket() {
        // All-or-nothing, como a meta do frame: qualquer array
        // paralelo com tamanho divergente derruba o mercado
        // inteiro — nenhum card pela metade.
        String[] keys = {"marketValues", "marketChanges",
                "marketSeries"};
        for (String key : keys) {
            Map<String, Object> fields = marketFields();
            fields.put(key, new String[]{"só um"});
            ArgosProtocol.Event event =
                    ArgosProtocol.parseEvent(fields);
            assertNotNull(event);
            assertFalse(key + " divergente derruba o mercado",
                    event.market.present);
        }
        Map<String, Object> fields = marketFields();
        fields.put("marketLabels", new String[0]);
        fields.put("marketValues", new String[0]);
        fields.put("marketChanges", new String[0]);
        fields.put("marketSeries", new String[0]);
        assertFalse(ArgosProtocol.parseEvent(fields).market.present);
    }

    @Test public void marketCapsDiscardWholeMarket() {
        // Mais de 6 ativos.
        Map<String, Object> fields = marketFields();
        String[] seven = {"A", "B", "C", "D", "E", "F", "G"};
        fields.put("marketLabels", seven);
        fields.put("marketValues", seven);
        fields.put("marketChanges", seven);
        fields.put("marketSeries",
                new String[]{"", "", "", "", "", "", ""});
        assertFalse("7 ativos", ArgosProtocol.parseEvent(fields)
                .market.present);
        // Tetos por item: label/value 24, change 16 — sem
        // truncar (valor cortado viraria outro preço).
        fields = marketFields();
        fields.put("marketLabels", new String[]{
                "1234567890123456789012345", "Brent", "Ibovespa"});
        assertFalse("label 25", ArgosProtocol.parseEvent(fields)
                .market.present);
        fields = marketFields();
        fields.put("marketValues", new String[]{
                "1234567890123456789012345", "US$ 82,10", "128.450"});
        assertFalse("value 25", ArgosProtocol.parseEvent(fields)
                .market.present);
        fields = marketFields();
        fields.put("marketChanges", new String[]{
                "+123456789012345%", "-1,10%", ""});
        assertFalse("change 17", ArgosProtocol.parseEvent(fields)
                .market.present);
        // Label/value vazios ou com controle.
        fields = marketFields();
        fields.put("marketValues",
                new String[]{"", "US$ 82,10", "128.450"});
        assertFalse("value vazio", ArgosProtocol.parseEvent(fields)
                .market.present);
        fields = marketFields();
        fields.put("marketLabels",
                new String[]{"Dólar\nX", "Brent", "Ibovespa"});
        assertFalse("label com controle",
                ArgosProtocol.parseEvent(fields).market.present);
    }

    private static Map<String, Object> weatherFields() {
        Map<String, Object> fields = validEvent();
        fields.put("category", "weather");
        fields.put("title", "Temperatura");
        fields.put("weatherTemperature", "24 °C agora");
        fields.put("weatherCondition", "Ensolarado");
        fields.put("weatherHumidity", "Umidade 60%");
        fields.put("weatherWind", "Vento 10 km/h");
        fields.put("weatherTiming", "agora");
        fields.put("weatherTemperatureValue", "24°");
        fields.put("weatherFeelsValue", "25°");
        fields.put("weatherHumidityValue", "60%");
        fields.put("weatherWindValue", "10 km/h");
        fields.put("weatherGustValue", "18 km/h");
        fields.put("weatherWindDirection", "NE");
        fields.put("weatherConditionKey", "Clear");
        fields.put("weatherExpiresEpochMs", 1_700_003_600_000L);
        fields.put("weatherGeneratedAtEpochMs", 1_700_000_100_000L);
        fields.put("weatherReferenceAtEpochMs", 1_700_000_000_000L);
        fields.put("weatherStormForecast", true);
        return fields;
    }

    @Test public void weatherFieldsParseAllSixteen() {
        // Os 16 weather* que o remetente já enviava e o parse
        // descartava (beta97): nenhum campo trocado de lugar.
        ArgosProtocol.Event event =
                ArgosProtocol.parseEvent(weatherFields());
        assertNotNull(event);
        assertEquals("24 °C agora", event.weatherTemperature);
        assertEquals("Ensolarado", event.weatherCondition);
        assertEquals("Umidade 60%", event.weatherHumidity);
        assertEquals("Vento 10 km/h", event.weatherWind);
        assertEquals("agora", event.weatherTiming);
        assertEquals("24°", event.weatherTemperatureValue);
        assertEquals("25°", event.weatherFeelsValue);
        assertEquals("60%", event.weatherHumidityValue);
        assertEquals("10 km/h", event.weatherWindValue);
        assertEquals("18 km/h", event.weatherGustValue);
        assertEquals("NE", event.weatherWindDirection);
        assertEquals("Clear", event.weatherConditionKey);
        assertEquals(1_700_003_600_000L, event.weatherExpiresEpochMs);
        assertEquals(1_700_000_100_000L,
                event.weatherGeneratedAtEpochMs);
        assertEquals(1_700_000_000_000L,
                event.weatherReferenceAtEpochMs);
        assertTrue(event.weatherStormForecast);
    }

    @Test public void weatherAbsentStaysAbsent() {
        // Argos antigo sem weather*: ausência, nada inventado.
        ArgosProtocol.Event event = ArgosProtocol.parseEvent(validEvent());
        assertNotNull(event);
        assertEquals("", event.weatherTemperature);
        assertEquals("", event.weatherCondition);
        assertEquals("", event.weatherTemperatureValue);
        assertEquals("", event.weatherWindDirection);
        assertEquals("", event.weatherConditionKey);
        assertEquals(0L, event.weatherExpiresEpochMs);
        assertEquals(0L, event.weatherGeneratedAtEpochMs);
        assertEquals(0L, event.weatherReferenceAtEpochMs);
        assertFalse(event.weatherStormForecast);
    }

    @Test public void weatherCapsMirrorSenderAndGarbageDrops() {
        Map<String, Object> fields = weatherFields();
        StringBuilder longText = new StringBuilder();
        for (int i = 0; i < 81; i++) longText.append('a');
        fields.put("weatherTemperature", longText.toString());
        fields.put("weatherTemperatureValue",
                "1234567890123456789012345"); // 25 > teto 24
        ArgosProtocol.Event event = ArgosProtocol.parseEvent(fields);
        assertNotNull(event);
        // Tetos do remetente: texto longo 80, valor curto 24.
        assertEquals(80, event.weatherTemperature.length());
        assertEquals(24, event.weatherTemperatureValue.length());

        String[] badKeys = {"Clear123", "clear sky", "",
                "ABCDEFGHIJKLMNOPQRSTUVWXYZABCDEFG"}; // 33 letras
        for (String bad : badKeys) {
            fields = weatherFields();
            fields.put("weatherConditionKey", bad);
            assertEquals("conditionKey lixo vira ausência: " + bad,
                    "", ArgosProtocol.parseEvent(fields)
                            .weatherConditionKey);
        }
        fields = weatherFields();
        fields.put("weatherConditionKey", 42);
        fields.put("weatherExpiresEpochMs", -5L);
        fields.put("weatherGeneratedAtEpochMs", "agora");
        fields.put("weatherReferenceAtEpochMs", 9_999_999_999_999L);
        fields.put("weatherStormForecast", "sim");
        fields.put("weatherWindValue", 10);
        event = ArgosProtocol.parseEvent(fields);
        assertNotNull(event);
        assertEquals("", event.weatherConditionKey);
        assertEquals(0L, event.weatherExpiresEpochMs);
        assertEquals(0L, event.weatherGeneratedAtEpochMs);
        assertEquals(0L, event.weatherReferenceAtEpochMs);
        assertFalse(event.weatherStormForecast);
        assertEquals("", event.weatherWindValue);
    }

    @Test public void marketSeriesCapsAndGarbageDiscardWhole() {
        StringBuilder many = new StringBuilder();
        for (int i = 0; i < 49; i++) {
            if (i > 0) many.append(',');
            many.append("1.0");
        }
        String[] badSeries = {many.toString(), "1.0,NaN",
                "1.0,Infinity", "1.0,abc", "1.0,,2.0", "1.0,"};
        for (String bad : badSeries) {
            Map<String, Object> fields = marketFields();
            fields.put("marketSeries",
                    new String[]{bad, "", "128450"});
            assertFalse("série inválida: " + bad,
                    ArgosProtocol.parseEvent(fields).market.present);
        }
        // 48 pontos é o teto e passa.
        StringBuilder max = new StringBuilder();
        for (int i = 0; i < 48; i++) {
            if (i > 0) max.append(',');
            max.append("2.5");
        }
        Map<String, Object> fields = marketFields();
        fields.put("marketSeries",
                new String[]{max.toString(), "", "128450"});
        ArgosProtocol.Event event = ArgosProtocol.parseEvent(fields);
        assertNotNull(event);
        assertTrue(event.market.present);
        assertEquals(48, event.market.series.get(0).size());
        // Fonte fora do teto / asOf lixo: só o rodapé cai,
        // os cards reais ficam.
        fields = marketFields();
        fields.put("marketSource",
                "1234567890123456789012345678901234567890123456789");
        fields.put("marketAsOf", -5L);
        event = ArgosProtocol.parseEvent(fields);
        assertNotNull(event);
        assertTrue(event.market.present);
        assertEquals("", event.market.source);
        assertEquals(0L, event.market.asOfEpochMs);
    }

    @Test public void wholeTickerFieldsParseWithSenderCaps() {
        // Ticker da chuva inteiro + página do companion: os
        // campos opcionais novos parseiam com os tetos do
        // remetente; ausência continua ausência.
        Map<String, Object> fields = validEvent();
        fields.put("category", "rain");
        fields.put("rainBriefing", "A chuva deve persistir.");
        fields.put("alertId", "USGS:us123456");
        fields.put("originTimeEpochMs", 1_699_999_999_000L);
        fields.put("companionId", "ts-9");
        fields.put("companionIssuedAtEpochMs", 1_700_000_002_000L);
        fields.put("companionEventTimeEpochMs", 1_700_000_001_500L);
        fields.put("companionOriginTimeEpochMs", 1_700_000_001_400L);
        fields.put("companionCountryCode", "JP");
        fields.put("companionTargetArea", "Costa de Honshu");
        fields.put("companionTsunamiSummary", "Ondas de 1 a 3 m");
        fields.put("companionRevision", "Nova estimativa");
        fields.put("companionPreviousMagnitude", 6.5);
        fields.put("companionPopulationSummary", "População exposta");
        ArgosProtocol.Event event = ArgosProtocol.parseEvent(fields);
        assertNotNull(event);
        assertEquals("A chuva deve persistir.", event.rainBriefing);
        assertEquals("USGS:us123456", event.alertId);
        assertEquals(1_699_999_999_000L, event.originTimeEpochMs);
        assertEquals("ts-9", event.companionId);
        assertEquals(1_700_000_002_000L,
                event.companionIssuedAtEpochMs);
        assertEquals("JP", event.companionCountryCode);
        assertEquals("Costa de Honshu", event.companionTargetArea);
        assertEquals(6.5, event.companionPreviousMagnitude, 0.0);
        assertEquals("População exposta",
                event.companionPopulationSummary);
        // Argos antigo sem os campos: ausência, nada inventado.
        ArgosProtocol.Event absent =
                ArgosProtocol.parseEvent(validEvent());
        assertEquals("", absent.rainBriefing);
        assertEquals("", absent.alertId);
        assertEquals(0L, absent.originTimeEpochMs);
        assertEquals("", absent.companionId);
        assertTrue(Double.isNaN(absent.companionPreviousMagnitude));
        // Briefing no teto do remetente (800) não é cortado aqui:
        // 600 cortava briefing/outlook reais de temperatura.
        StringBuilder briefing = new StringBuilder();
        for (int i = 0; i < 800; i++) briefing.append('a');
        fields.put("weatherBriefing", briefing.toString());
        fields.put("rainBriefing", briefing.toString());
        event = ArgosProtocol.parseEvent(fields);
        assertEquals(800, event.weatherBriefing.length());
        assertEquals(800, event.rainBriefing.length());
        // Área civil no teto da fonte (350) passa inteira.
        StringBuilder area = new StringBuilder();
        for (int i = 0; i < 350; i++) area.append('b');
        fields.put("area", area.toString());
        assertEquals(350,
                ArgosProtocol.parseEvent(fields).area.length());
    }

    @Test public void frameMotionAndMarketContextParse() {
        Map<String, Object> fields = frameFields();
        fields.put("frameMotionText",
                "Nuvens deslocando-se para leste · 20 km/h");
        fields.put("frameMotionNewerAtEpochMs", 1_700_000_000_000L);
        fields.put("frameMotionOlderAtEpochMs", 1_699_999_400_000L);
        ArgosProtocol.Event event = ArgosProtocol.parseEvent(fields);
        assertNotNull(event);
        assertTrue(event.frameMeta.present);
        assertEquals("Nuvens deslocando-se para leste · 20 km/h",
                event.frameMeta.motionText);
        assertEquals(1_700_000_000_000L,
                event.frameMeta.motionNewerAtEpochMs);
        // Quadros desordenados: só o segmento some, frame fica.
        fields.put("frameMotionOlderAtEpochMs", 1_700_000_600_000L);
        event = ArgosProtocol.parseEvent(fields);
        assertTrue(event.frameMeta.present);
        assertEquals("", event.frameMeta.motionText);
        assertEquals(0L, event.frameMeta.motionNewerAtEpochMs);
        // Contexto de mercado: segmento opcional, teto 320.
        fields = marketFields();
        fields.put("marketContext", "Sessão regular NYMEX/CME");
        event = ArgosProtocol.parseEvent(fields);
        assertTrue(event.market.present);
        assertEquals("Sessão regular NYMEX/CME", event.market.context);
        StringBuilder huge = new StringBuilder();
        for (int i = 0; i < 321; i++) huge.append('c');
        fields.put("marketContext", huge.toString());
        event = ArgosProtocol.parseEvent(fields);
        // Acima do teto: segmento cai, cards reais ficam.
        assertTrue(event.market.present);
        assertEquals("", event.market.context);
    }
}
