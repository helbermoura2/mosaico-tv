package br.com.mosaicotv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.HashMap;
import java.util.Map;

public class ArgosTarjaAdapterTest {
    private static ArgosProtocol.Event event(String category,
                                             String severity,
                                             Map<String, Object> extra) {
        Map<String, Object> fields = new HashMap<>();
        fields.put("eventId", "evt-1");
        fields.put("title", "M6,8 · Honshu, Japão");
        fields.put("detail", "Profundidade: 28 km · USGS");
        fields.put("severity", severity);
        fields.put("category", category);
        fields.put("displayMode", "L");
        fields.put("durationMs", 30_000L);
        fields.putAll(extra);
        ArgosProtocol.Event event = ArgosProtocol.parseEvent(fields);
        assertNotNull(event);
        return event;
    }

    private static ArgosProtocol.Event event(String category, String severity) {
        return event(category, severity, new HashMap<>());
    }

    @Test public void routeByRealArgosCategory() {
        // Categorias que o Banner do Argos TV realmente envia.
        assertEquals(ArgosTarjaAdapter.Route.SEISMIC,
                ArgosTarjaAdapter.route(event("breaking_news", "M6.8")));
        assertEquals(ArgosTarjaAdapter.Route.SEISMIC,
                ArgosTarjaAdapter.route(event("earthquake", "M5.5")));
        assertEquals(ArgosTarjaAdapter.Route.SEISMIC,
                ArgosTarjaAdapter.route(event("brazil_earthquake", "M4.2")));
        assertEquals(ArgosTarjaAdapter.Route.SEISMIC,
                ArgosTarjaAdapter.route(event("tsunami", "warning")));
        assertEquals(ArgosTarjaAdapter.Route.REGIONAL,
                ArgosTarjaAdapter.route(event("regional_earthquake", "M5.4")));
        assertEquals(ArgosTarjaAdapter.Route.ENTRANCE_CIVIL_EXTREME,
                ArgosTarjaAdapter.route(event("civil_defense", "Extreme")));
        assertEquals(ArgosTarjaAdapter.Route.ENTRANCE_CIVIL_SEVERE,
                ArgosTarjaAdapter.route(event("civil_phone", "Severe")));
        assertEquals(ArgosTarjaAdapter.Route.ENTRANCE_CIVIL_SEVERE,
                ArgosTarjaAdapter.route(event("civil_replay", "Severe")));
        assertEquals(ArgosTarjaAdapter.Route.ENTRANCE_CIVIL_EXTREME,
                ArgosTarjaAdapter.route(event("civil_phone_replay", "Extreme")));
        assertEquals(ArgosTarjaAdapter.Route.ENTRANCE_RAIN,
                ArgosTarjaAdapter.route(event("rain", "forte")));
        assertEquals(ArgosTarjaAdapter.Route.ENTRANCE_STORM,
                ArgosTarjaAdapter.route(event("storm_hail", "hail")));
        assertEquals(ArgosTarjaAdapter.Route.ENTRANCE_STORM,
                ArgosTarjaAdapter.route(event("storm_potential", "severe_potential")));
        assertEquals(ArgosTarjaAdapter.Route.ENTRANCE_STORM,
                ArgosTarjaAdapter.route(event("storm_observation", "storm")));
        // Sem rota oficial nesta fase: reserva da Fase 0.
        assertEquals(ArgosTarjaAdapter.Route.NONE,
                ArgosTarjaAdapter.route(event("summary", "")));
        assertEquals(ArgosTarjaAdapter.Route.NONE,
                ArgosTarjaAdapter.route(event("market", "")));
        assertEquals(ArgosTarjaAdapter.Route.NONE,
                ArgosTarjaAdapter.route(event("", "")));
        assertTrue(ArgosTarjaAdapter.isBrazil(
                event("brazil_earthquake", "M4.2")));
        assertFalse(ArgosTarjaAdapter.isBrazil(event("earthquake", "M5.5")));
    }

    @Test public void civilWithoutSeverityIsSevereNeverExtreme() {
        assertEquals(ArgosTarjaAdapter.Route.ENTRANCE_CIVIL_SEVERE,
                ArgosTarjaAdapter.route(event("civil_defense", "")));
    }

    @Test public void alertDataCarriesSeismicFieldsAndCompanion() {
        Map<String, Object> extra = new HashMap<>();
        extra.put("title", "TESTE · M6,8 · Honshu, Japão");
        extra.put("detail", "Nova estimativa · Profundidade: 28 km · USGS");
        extra.put("kind", "earthquake");
        extra.put("state", "");
        extra.put("magnitude", 6.8);
        extra.put("previousMagnitude", 6.5);
        extra.put("depthKm", 28.0);
        extra.put("revision", "Nova estimativa");
        extra.put("source", "USGS");
        extra.put("countryCode", "JP");
        extra.put("targetArea", "Honshu");
        extra.put("tsunamiSummary", "Boletim de tsunami emitido");
        extra.put("issuedAtEpochMs", 1_700_000_000_000L);
        extra.put("eventTimeEpochMs", 1_699_999_900_000L);
        extra.put("demo", true);
        extra.put("companionKind", "tsunami");
        extra.put("companionState", "warning");
        extra.put("companionTitle", "Tsunami · Honshu");
        extra.put("companionDetail", "Ondas de até 1 m");
        extra.put("companionSource", "JMA");
        ArgosTarjaAdapter.AlertData data = ArgosTarjaAdapter.alertData(
                event("breaking_news", "M6.8", extra));
        // Prefixos da Fase 0 não duplicam com os booleanos/campos novos.
        assertEquals("M6,8 · Honshu, Japão", data.title);
        assertEquals("Profundidade: 28 km · USGS", data.detail);
        assertEquals("earthquake", data.kind);
        assertEquals(6.8, data.magnitude, 0.0);
        assertEquals(6.5, data.previousMagnitude, 0.0);
        assertEquals(28.0, data.depthKm, 0.0);
        assertEquals("Nova estimativa", data.revision);
        assertEquals("USGS", data.source);
        assertEquals("JP", data.countryCode);
        assertEquals("Honshu", data.targetArea);
        assertEquals(1_700_000_000_000L, data.issuedAtEpochMs);
        assertFalse(data.compact);
        assertNotNull(data.companion);
        assertEquals("tsunami", data.companion.kind);
        assertEquals("warning", data.companion.state);
        assertEquals("Tsunami · Honshu", data.companion.title);
        assertEquals("JMA", data.companion.source);
    }

    @Test public void alertDataKeepsAbsentAbsent() {
        ArgosTarjaAdapter.AlertData data = ArgosTarjaAdapter.alertData(
                event("regional_earthquake", "M5.4"));
        // Sem dado do Argos, ausência — nunca número inventado para a
        // tarja desenhar como se fosse real. Kind cai na categoria.
        assertEquals("earthquake", data.kind);
        assertTrue(Double.isNaN(data.magnitude));
        assertTrue(Double.isNaN(data.depthKm));
        assertEquals("", data.source);
        assertEquals(0L, data.issuedAtEpochMs);
        assertTrue(data.compact);
        assertNull(data.companion);
        assertEquals("tsunami", ArgosTarjaAdapter.alertData(
                event("tsunami", "warning")).kind);
    }

    @Test public void entranceHeadlineAndStatusMirrorArgosTv() {
        // Civil/chuva: headline oficial do core (null aqui).
        assertNull(ArgosTarjaAdapter.entranceHeadline(
                event("civil_defense", "Extreme")));
        assertNull(ArgosTarjaAdapter.entranceHeadline(event("rain", "forte")));
        // Storm: título do evento escolhe a variante da entrada.
        Map<String, Object> storm = new HashMap<>();
        storm.put("title", "Possibilidade de granizo");
        assertEquals("Possibilidade de granizo",
                ArgosTarjaAdapter.entranceHeadline(
                        event("storm_hail", "hail", storm)));

        assertEquals("AO VIVO", ArgosTarjaAdapter.entranceStatus(
                event("civil_defense", "Severe")));
        Map<String, Object> phone = new HashMap<>();
        phone.put("fromPhone", true);
        assertEquals("CELULAR", ArgosTarjaAdapter.entranceStatus(
                event("civil_phone", "Severe", phone)));
        Map<String, Object> demo = new HashMap<>();
        demo.put("demo", true);
        assertEquals("TESTE FICTÍCIO", ArgosTarjaAdapter.entranceStatus(
                event("civil_defense", "Extreme", demo)));
        Map<String, Object> replay = new HashMap<>();
        replay.put("replay", true);
        assertEquals("REPLAY", ArgosTarjaAdapter.entranceStatus(
                event("civil_replay", "Severe", replay)));
    }

    @Test public void designSizeMatchesOfficialTarja() {
        // Canvas virtual oficial sem mapa; o painel encaixa na razão.
        assertEquals(960f, ArgosTarjaAdapter.DESIGN_WIDTH, 0f);
        assertEquals(126f, ArgosTarjaAdapter.DESIGN_HEIGHT, 0f);
    }
}
