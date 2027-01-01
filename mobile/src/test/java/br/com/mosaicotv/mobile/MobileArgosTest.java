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

    @Test
    public void protocolAcceptsWholeTvCategorySetWithTvTimes() {
        // Conjunto inteiro da TV (beta14): toda categoria que a TV
        // desenha em L entra, com os tempos da TV.
        for (String category : Arrays.asList(
                "breaking_news", "brazil_earthquake", "regional_earthquake",
                "civil_defense", "civil_phone", "civil_replay",
                "civil_phone_replay", "rain", "weather", "temperature",
                "storm_hail", "storm_potential", "storm_observation",
                "market", "summary", "cge", "daily_weather", "voice",
                "satellite", "market_pending")) {
            assertTrue(category, MobileArgosProtocol.isTvCategory(category));
            Map<String, Object> fields = new HashMap<>();
            fields.put("eventId", "tv-" + category);
            fields.put("category", category);
            fields.put("title", "Aviso " + category);
            fields.put("detail", "Detalhe");
            fields.put("severity", "Severe");
            fields.put("durationMs", 45_000L);
            fields.put("expiresAtEpochMs", 1_700_003_600_000L);
            MobileArgosEvent ev = MobileArgosProtocol.parseEvent(fields);
            assertNotNull(category, ev);
            assertEquals(category, ev.category);
            assertTrue(ev.hasCategory());
            assertEquals(1_700_003_600_000L, ev.expiresAtEpochMs);
            // Campos crus guardados para o parse oficial da TV.
            assertEquals(category, ev.fields.get("category"));
        }
        // Defesa Civil no máximo ~17 s; cell mantém os 20 s do Argos.
        assertEquals(17_000L,
                MobileArgosProtocol.cappedDuration("civil_defense", 30_000L));
        assertEquals(17_000L,
                MobileArgosProtocol.cappedDuration("civil_replay", 30_000L));
        assertEquals(20_000L,
                MobileArgosProtocol.cappedDuration("civil_phone", 20_000L));
        // Tempo inteiro da TV: M6 de 45 s não é cortado; sanidade
        // só nos extremos (3 s..15 min).
        assertEquals(45_000L,
                MobileArgosProtocol.cappedDuration("earthquake", 45_000L));
        assertEquals(3_000L,
                MobileArgosProtocol.cappedDuration("market", 1_000L));
        assertEquals(900_000L,
                MobileArgosProtocol.cappedDuration("summary", 9_999_999L));
        // Capacidades iguais às da TV com core: L+overlay+serial+
        // tarja+mapa+radar+sequência.
        assertEquals(1 | 2 | 32 | 4 | 8 | 16 | 64,
                MobileArgosProtocol.capabilities(true));
        assertEquals(1 | 2 | 32, MobileArgosProtocol.capabilities(false));
        assertEquals(6, MobileArgosProtocol.MSG_EVENT_FRAME);
    }

    @Test
    public void legacyNoticeMapsToTvRouteWithoutInventingData() {
        MobileArgosEvent.Builder b = new MobileArgosEvent.Builder();
        b.id = "notice-weather";
        b.kind = "weather";
        b.title = "Tempo na Liberdade";
        b.detail = "24 graus agora";
        b.issuedAtEpochMs = 1_700_000_000_000L;
        b.eventTimeEpochMs = 1_700_000_000_000L;
        MobileArgosEvent weather = b.build();
        // Boletim horario nunca vira PREVISAO (foto 2026-12-31
        // 01h00): rota TEMPERATURA da TV, sem infoKind de previsao.
        // vira a info fiel da TV com título/detalhe reais.
        assertEquals("weather",
                MobileArgosProtocol.legacyCategory(weather));
        Map<String, Object> fields = MobileArgosProtocol.tvFields(weather);
        assertEquals("weather", fields.get("category"));
        assertEquals(null, fields.get("infoKind"));
        assertEquals("Tempo na Liberdade", fields.get("infoTitle"));
        assertEquals("24 graus agora", fields.get("infoDetail"));

        MobileArgosEvent.Builder quake = new MobileArgosEvent.Builder();
        quake.id = "br-1";
        quake.kind = "earthquake";
        quake.title = "Sismo no Brasil";
        quake.countryCode = "BR";
        quake.magnitude = 4.2;
        quake.latitude = -23.5;
        quake.longitude = -46.6;
        quake.issuedAtEpochMs = 1_700_000_000_000L;
        quake.eventTimeEpochMs = 1_700_000_000_000L;
        assertEquals("brazil_earthquake",
                MobileArgosProtocol.legacyCategory(quake.build()));
        Map<String, Object> quakeFields =
                MobileArgosProtocol.tvFields(quake.build());
        assertEquals(-23.5, (Double) quakeFields.get("originLatitude"), 0.001);
        assertEquals("earthquake", quakeFields.get("kind"));
    }

    @Test
    public void severityLabelsCoverTvCategories() {
        MobileArgosEvent.Builder b = new MobileArgosEvent.Builder();
        b.id = "civil-1";
        b.kind = "civil_defense";
        b.category = "civil_defense";
        b.severity = "Extreme";
        b.title = "Alerta extremo";
        assertEquals("ALERTA EXTREMO",
                MobileArgosMapper.severityLabel(b.build()));
        assertTrue(MobileArgosMapper.severe(b.build()));
        b.category = "market";
        b.kind = "market";
        b.severity = "";
        assertEquals("COTAÇÕES", MobileArgosMapper.severityLabel(b.build()));
        b.category = "cge";
        assertEquals("CGE SÃO PAULO",
                MobileArgosMapper.severityLabel(b.build()));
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
    public void portraitMosaicHeightIsExactSixteenNineStack() {
        // Beta25 (fotos 2027-01-01: quadras enormes pretas com
        // video em faixa): grade recolhida a 756px de largura
        // empilha quadras 16:9 exatas de 425px, nunca a altura
        // inteira da tela. Zona de 2000px acima da tarja.
        assertEquals(425, MobileArgosMapper
                .portraitMosaicHeight(756, 1, 2000));
        assertEquals(850, MobileArgosMapper
                .portraitMosaicHeight(756, 2, 2000));
        assertEquals(1275, MobileArgosMapper
                .portraitMosaicHeight(756, 3, 2000));
        assertEquals(1700, MobileArgosMapper
                .portraitMosaicHeight(756, 4, 2000));
        // Tela curta: a soma nunca passa da zona acima da
        // tarja, entao a tarja nunca cai sobre Canais.
        assertEquals(900, MobileArgosMapper
                .portraitMosaicHeight(756, 4, 900));
        assertEquals(0, MobileArgosMapper
                .portraitMosaicHeight(0, 4, 2000));
        // Expandida empilha uma quadra so; modo manda no resto.
        assertEquals(1, MobileArgosMapper
                .portraitVisibleTiles(4, 2));
        assertEquals(4, MobileArgosMapper
                .portraitVisibleTiles(4, -1));
        assertEquals(1, MobileArgosMapper
                .portraitVisibleTiles(1, -1));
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
