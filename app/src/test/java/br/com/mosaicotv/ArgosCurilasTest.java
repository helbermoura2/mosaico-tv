package br.com.mosaicotv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Conjunto Curilas no host (beta109, Argos TV 1.0.233): parse
 * dos campos novos do fio (summary/info/validade), desenho do
 * resumo a partir do JSON do AlertCodec + totais validados na
 * lateral, info fiel sem fachada do core e update silencioso
 * de contexto lateral sem reentrada/som/relógio — revisão de
 * magnitude continua aviso novo na fila serial.
 */
public class ArgosCurilasTest {

    private static Map<String, Object> base(String category) {
        Map<String, Object> fields = new HashMap<>();
        fields.put("eventId", "evt-" + category);
        fields.put("title", "Título " + category);
        fields.put("detail", "Detalhe " + category);
        fields.put("severity", "");
        fields.put("category", category);
        fields.put("displayMode", "OVERLAY");
        fields.put("durationMs", 30_000L);
        return fields;
    }

    private static ArgosProtocol.Event event(
            Map<String, Object> fields) {
        ArgosProtocol.Event event = ArgosProtocol.parseEvent(fields);
        assertNotNull(event);
        return event;
    }

    private static String summaryAlertsJson() {
        return "[{\"id\":\"us7000abcd\",\"kind\":\"earthquake\","
                + "\"title\":\"M6,6 · Mar de Savu, Indonésia\","
                + "\"detail\":\"Profundidade: 91 km · USGS\","
                + "\"state\":\"\",\"issuedAt\":1766000000000,"
                + "\"eventTime\":1765999000000,\"eligible\":true,"
                + "\"magnitude\":6.6,\"depth\":91.0,"
                + "\"source\":\"USGS\",\"countryCode\":\"ID\","
                + "\"originLatitude\":-7.1,\"originLongitude\":124.5,"
                + "\"provider\":\"USGS\",\"catalog\":\"USGS\","
                + "\"officialEventId\":\"us7000abcd\","
                + "\"populationSummary\":\"População exposta: ~12.000\","
                + "\"nearbySummary\":\"Cidades: Kupang (120 km)\"},"
                + "{\"id\":\"emsc-1\",\"kind\":\"earthquake\","
                + "\"title\":\"M5,4 · Honshu, Japão\","
                + "\"detail\":\"Profundidade: 40 km · EMSC\","
                + "\"state\":\"\",\"issuedAt\":1766001000000,"
                + "\"eventTime\":1766000000000,\"eligible\":true,"
                + "\"magnitude\":5.4,\"depth\":40.0,"
                + "\"source\":\"EMSC\",\"countryCode\":\"JP\"}]";
    }

    private static Map<String, Object> summaryFields() {
        Map<String, Object> fields = base("summary");
        fields.put("title", "Resumo · 18/12/2026");
        fields.put("detail", "2 sismos · maiores magnitudes do dia");
        fields.put("summaryDay", "2026-12-18");
        fields.put("summaryComplete", true);
        fields.put("summaryAlertsJson", summaryAlertsJson());
        fields.put("summaryTotalsJson",
                "{\"day\":\"2026-12-18\",\"total\":123,\"m6\":2,"
                        + "\"m5\":10,\"m4\":40,\"below4\":71,"
                        + "\"partial\":false}");
        fields.put("source", "USGS · EMSC · GEOFON");
        return fields;
    }

    @Test public void summaryFieldsParseWithSenderCaps() {
        ArgosProtocol.Event event = event(summaryFields());
        assertEquals("2026-12-18", event.summaryDay);
        assertTrue(event.summaryComplete);
        assertEquals(summaryAlertsJson(), event.summaryAlertsJson);
        assertTrue(event.summaryTotalsJson.contains("\"total\":123"));
        assertEquals(ArgosTarjaAdapter.Route.SUMMARY,
                ArgosTarjaAdapter.route(event));
        // Tudo em L também no resumo (displayMode OVERLAY não
        // rebaixa; L sempre ligado, sem toggle).
        assertTrue(ArgosSettings.effectiveSqueeze(event));

        // Dia fora do ISO, JSON fora do formato/teto: ausência
        // inteira, evento continua de pé (reserva fiel em L).
        Map<String, Object> bad = summaryFields();
        bad.put("summaryDay", "18/12/2026");
        bad.put("summaryAlertsJson", "{\"não\":\"array\"}");
        bad.put("summaryTotalsJson", "[1,2]");
        ArgosProtocol.Event absent = event(bad);
        assertEquals("", absent.summaryDay);
        assertEquals("", absent.summaryAlertsJson);
        assertEquals("", absent.summaryTotalsJson);
        assertTrue(ArgosTarjaAdapter.summaryAlerts(absent).isEmpty());
        assertNull(ArgosTarjaAdapter.summaryTotals(absent));

        // Argos antigo sem os campos: ausência, nada inventado.
        ArgosProtocol.Event old = event(base("summary"));
        assertEquals("", old.summaryDay);
        assertFalse(old.summaryComplete);
        assertEquals("", old.infoKind);
        assertEquals(0L, old.validUntilEpochMs);
    }

    @Test public void forecastJsonParseiaObjetoComTeto4000() { Map<String, Object> f = base("daily_weather"); f.put("forecastJson", "{\"city\":\"SP\",\"days\":[]}"); assertEquals("{\"city\":\"SP\",\"days\":[]}", event(f).forecastJson); Map<String, Object> arr = base("daily_weather"); arr.put("forecastJson", "[1,2]"); assertEquals("", event(arr).forecastJson); Map<String, Object> big = base("daily_weather"); StringBuilder sb = new StringBuilder("{\"x\":\""); for (int i = 0; i < 4100; i++) { sb.append('a'); } sb.append("\"}"); big.put("forecastJson", sb.toString()); assertEquals("", event(big).forecastJson); assertEquals("", event(base("daily_weather")).forecastJson); } @Test public void summaryAlertsAndTotalsDrawFromWireJson() {
        ArgosProtocol.Event event = event(summaryFields());
        List<ArgosTarjaAdapter.AlertData> alerts =
                ArgosTarjaAdapter.summaryAlerts(event);
        assertEquals(2, alerts.size());
        assertEquals("us7000abcd", alerts.get(0).id);
        assertEquals("earthquake", alerts.get(0).kind);
        assertEquals(6.6, alerts.get(0).magnitude, 0.001);
        assertEquals(91.0, alerts.get(0).depthKm, 0.001);
        assertEquals("USGS", alerts.get(0).source);
        assertEquals(-7.1, alerts.get(0).originLatitude, 0.001);
        assertEquals("População exposta: ~12.000",
                alerts.get(0).populationSummary);
        // Mapa oficial do resumo entra com lat/lon real da página.
        assertTrue(ArgosTarjaAdapter.wantsOfficialMap(event, true));
        assertEquals(ArgosTarjaAdapter.SEISMIC_MAP_SPACE,
                ArgosTarjaAdapter.mapSpace(event, true));

        ArgosTarjaAdapter.SummaryTotals totals =
                ArgosTarjaAdapter.summaryTotals(event);
        assertNotNull(totals);
        assertEquals(123, totals.total);
        assertEquals(2, totals.m6);
        assertEquals(71, totals.below4);

        // Parcial nunca vira total definitivo; soma errada e
        // dia trocado também caem para ausência.
        Map<String, Object> partial = summaryFields();
        partial.put("summaryTotalsJson",
                "{\"day\":\"2026-12-18\",\"total\":123,\"m6\":2,"
                        + "\"m5\":10,\"m4\":40,\"below4\":71,"
                        + "\"partial\":true}");
        assertNull(ArgosTarjaAdapter.summaryTotals(event(partial)));
        Map<String, Object> wrongSum = summaryFields();
        wrongSum.put("summaryTotalsJson",
                "{\"day\":\"2026-12-18\",\"total\":124,\"m6\":2,"
                        + "\"m5\":10,\"m4\":40,\"below4\":71}");
        assertNull(ArgosTarjaAdapter.summaryTotals(event(wrongSum)));

        // Item inválido derruba a lista inteira (sem página
        // inventada); mais de 5 idem.
        Map<String, Object> invalid = summaryFields();
        invalid.put("summaryAlertsJson",
                "[{\"id\":\"\",\"kind\":\"earthquake\","
                        + "\"issuedAt\":1,\"eventTime\":1}]");
        assertTrue(ArgosTarjaAdapter.summaryAlerts(
                event(invalid)).isEmpty());
    }

    @Test public void infoFieldsParseAndRouteByCategory() {
        for (String kind : new String[]{"daily_weather", "voice",
                "satellite", "market_pending"}) {
            Map<String, Object> fields = base(kind);
            fields.put("infoKind", kind);
            fields.put("infoTitle", "Título real " + kind);
            fields.put("infoDetail", "Detalhe real " + kind);
            fields.put("validUntilEpochMs", 1_900_000_000_000L);
            ArgosProtocol.Event event = event(fields);
            assertEquals(kind, event.infoKind);
            assertEquals("Título real " + kind, event.infoTitle);
            assertEquals("Detalhe real " + kind, event.infoDetail);
            assertEquals(1_900_000_000_000L,
                    event.validUntilEpochMs);
            assertEquals(ArgosTarjaAdapter.Route.INFO,
                    ArgosTarjaAdapter.route(event));
            assertEquals(kind, ArgosTarjaAdapter.infoKind(event));
            assertTrue(ArgosSettings.effectiveSqueeze(event));
        }
        // O token() do remetente apaga infoKind com underscore:
        // sem infoKind, a categoria continua mandando.
        ArgosProtocol.Event blanked = event(base("daily_weather"));
        assertEquals("", blanked.infoKind);
        assertEquals("daily_weather",
                ArgosTarjaAdapter.infoKind(blanked));
        assertEquals("PREVISÃO",
                ArgosTarjaAdapter.infoHeadline(blanked));
        assertEquals("SATÉLITE", ArgosTarjaAdapter.infoHeadline(
                event(base("satellite"))));
        assertEquals("COTAÇÕES", ArgosTarjaAdapter.infoHeadline(
                event(base("market_pending"))));
        assertEquals("RESUMO DIÁRIO",
                ArgosTarjaAdapter.infoHeadline(
                        event(summaryFields())));

        // Satélite com frame esperado reserva inset na lateral;
        // demais info, não.
        Map<String, Object> satellite = base("satellite");
        satellite.put("frameExpected", true);
        assertTrue(ArgosTarjaAdapter.wantsRadarInset(
                event(satellite), true));
        Map<String, Object> voice = base("voice");
        voice.put("frameExpected", true);
        assertFalse(ArgosTarjaAdapter.wantsRadarInset(
                event(voice), true));
    }

    private static Map<String, Object> quakeFields(
            String population, String nearby, double magnitude) {
        Map<String, Object> fields = base("breaking_news");
        fields.put("eventId", "quake-1");
        fields.put("title", "M6,6 · Mar de Savu, Indonésia");
        fields.put("detail", "Profundidade: 91 km · USGS");
        fields.put("severity", "M6.6");
        fields.put("kind", "earthquake");
        fields.put("magnitude", magnitude);
        fields.put("populationSummary", population);
        fields.put("nearbySummary", nearby);
        fields.put("durationMs", 45_000L);
        return fields;
    }

    @Test public void contextOnlyUpdateMergesInPlace() {
        ArgosSerialQueue<String> queue = new ArgosSerialQueue<>();
        ArgosProtocol.Event showing = event(quakeFields(
                "População potencialmente exposta: em consulta",
                "Cidades próximas: em consulta", 6.6));
        assertEquals(ArgosSerialQueue.Offer.SHOW_NOW,
                queue.offer(showing, "reply-1"));
        // Outro aviso atrás, para provar que nada enfileira.
        assertEquals(ArgosSerialQueue.Offer.QUEUED,
                queue.offer(event(base("rain")), "reply-rain"));

        ArgosProtocol.Event update = event(quakeFields(
                "População potencialmente exposta: ~12.000",
                "Cidades próximas: Kupang (120 km)", 6.6));
        ArgosSerialQueue.Entry<String> updated =
                queue.applyContextUpdate(update);
        assertNotNull(updated);
        assertEquals(queue.current(), updated);
        assertEquals("População potencialmente exposta: ~12.000",
                updated.event.populationSummary);
        assertEquals("Cidades próximas: Kupang (120 km)",
                updated.event.nearbySummary);
        // Sem fila nova, sem relógio novo, payload do original.
        assertEquals(1, queue.waitingCount());
        assertEquals(45_000L, updated.event.visibleMs());
        assertEquals("reply-1", updated.payload);

        // Rebaixar contexto real para pendente não é update.
        ArgosProtocol.Event downgrade = event(quakeFields(
                "População potencialmente exposta: em consulta",
                "Cidades próximas: em consulta", 6.6));
        assertNull(queue.applyContextUpdate(downgrade));
        assertEquals("População potencialmente exposta: ~12.000",
                queue.current().event.populationSummary);
    }

    @Test public void magnitudeRevisionIsNewNoticeInQueue() {
        ArgosSerialQueue<String> queue = new ArgosSerialQueue<>();
        assertEquals(ArgosSerialQueue.Offer.SHOW_NOW, queue.offer(
                event(quakeFields("População: ~12.000",
                        "Cidades: Kupang", 6.6)), "reply-1"));
        // Mesma identidade, magnitude revisada + contexto
        // melhor: NÃO é update silencioso, é aviso novo.
        Map<String, Object> revised = quakeFields(
                "População: ~20.000", "Cidades: Kupang, Dili", 6.9);
        revised.put("title", "M6,9 · Mar de Savu, Indonésia");
        revised.put("severity", "M6.9");
        revised.put("revision", "Magnitude revisada");
        revised.put("previousMagnitude", 6.6);
        ArgosProtocol.Event revision = event(revised);
        assertNull(queue.applyContextUpdate(revision));
        assertEquals(ArgosSerialQueue.Offer.QUEUED,
                queue.offer(revision, "reply-2"));
        assertEquals(1, queue.waitingCount());
        assertEquals(6.6, queue.current().event.magnitude, 0.001);

        // Update de contexto do enfileirado aplica nele, sem
        // entrar de novo: quando exibir, já vem com o melhor.
        Map<String, Object> queuedUpdate = quakeFields(
                "População: ~20.000", "Cidades: Kupang, Dili", 6.6);
        // O enfileirado é a revisão (6.9): contexto dela mesma.
        queuedUpdate.put("title", "M6,9 · Mar de Savu, Indonésia");
        queuedUpdate.put("severity", "M6.9");
        queuedUpdate.put("revision", "Magnitude revisada");
        queuedUpdate.put("previousMagnitude", 6.6);
        queuedUpdate.put("magnitude", 6.9);
        queuedUpdate.put("feltSummary",
                "Relatos de percepção: 42 relatos");
        ArgosSerialQueue.Entry<String> updated =
                queue.applyContextUpdate(event(queuedUpdate));
        assertNotNull(updated);
        assertEquals(1, queue.waitingCount());
        assertEquals("Relatos de percepção: 42 relatos",
                updated.event.feltSummary);
    }
}
