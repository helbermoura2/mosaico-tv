package br.com.mosaicotv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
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

    @Test public void dailyWeatherComForecastJsonRotaForecast() { Map<String, Object> extra = new HashMap<>(); extra.put("forecastJson", "{\"days\":[]}"); assertEquals(ArgosTarjaAdapter.Route.FORECAST, ArgosTarjaAdapter.route(event("daily_weather", "", extra))); assertTrue(ArgosTarjaAdapter.Route.FORECAST.isInfoContent()); assertEquals(ArgosTarjaAdapter.Route.INFO, ArgosTarjaAdapter.route(event("daily_weather", ""))); Map<String, Object> info = new HashMap<>(); info.put("infoKind", "daily_weather"); info.put("forecastJson", "{\"days\":[]}"); assertEquals(ArgosTarjaAdapter.Route.FORECAST, ArgosTarjaAdapter.route(event("unknown", "", info))); } @Test public void routeByRealArgosCategory() {
        // Categorias que o Banner do Argos TV realmente envia.
        assertEquals(ArgosTarjaAdapter.Route.SEISMIC,
                ArgosTarjaAdapter.route(event("breaking_news", "M6.8")));
        assertEquals(ArgosTarjaAdapter.Route.SEISMIC,
                ArgosTarjaAdapter.route(event("earthquake", "M5.5")));
        // Brasil tem rota própria: a tarja do Brasil pronta do core
        // (ArgosTarja.brazil), não mais a página sísmica genérica.
        assertEquals(ArgosTarjaAdapter.Route.BRAZIL,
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
        // Temperatura: tarja pronta do core (ArgosTarja.weather),
        // restaurada na beta97 — antes caía em NONE. Aliases são
        // os mesmos da animação ambiente do painel.
        assertEquals(ArgosTarjaAdapter.Route.ENTRANCE_WEATHER,
                ArgosTarjaAdapter.route(event("weather", "")));
        assertEquals(ArgosTarjaAdapter.Route.ENTRANCE_WEATHER,
                ArgosTarjaAdapter.route(event("temperature", "")));
        assertEquals(ArgosTarjaAdapter.Route.ENTRANCE_WEATHER,
                ArgosTarjaAdapter.route(event("temperatura", "")));
        assertEquals(ArgosTarjaAdapter.Route.ENTRANCE_WEATHER,
                ArgosTarjaAdapter.route(event("heat", "")));
        assertEquals(ArgosTarjaAdapter.Route.ENTRANCE_WEATHER,
                ArgosTarjaAdapter.route(event(" Weather ", "")));
        assertTrue(ArgosTarjaAdapter.Route.ENTRANCE_WEATHER
                .isInfoContent());
        assertEquals(ArgosTarjaAdapter.Route.ENTRANCE_STORM,
                ArgosTarjaAdapter.route(event("storm_hail", "hail")));
        assertEquals(ArgosTarjaAdapter.Route.ENTRANCE_STORM,
                ArgosTarjaAdapter.route(event("storm_potential", "severe_potential")));
        assertEquals(ArgosTarjaAdapter.Route.ENTRANCE_STORM,
                ArgosTarjaAdapter.route(event("storm_observation", "storm")));
        // Cotação: tarja oficial de mercado inteira do core
        // (ArgosTarja.marketHeadline, mapSpace 0) — antes caía
        // em NONE e a faixa era a reserva do host.
        assertEquals(ArgosTarjaAdapter.Route.ENTRANCE_MARKET,
                ArgosTarjaAdapter.route(event("market", "market")));
        assertEquals(ArgosTarjaAdapter.Route.ENTRANCE_MARKET,
                ArgosTarjaAdapter.route(event(" Market ", "")));
        assertTrue(ArgosTarjaAdapter.Route.ENTRANCE_MARKET
                .isInfoContent());
        // Conjunto Curilas (beta109): resumo e info têm rota
        // própria em L (tarja de resumo do core / entrada
        // oficial + conteúdo fiel), não mais reserva genérica.
        assertEquals(ArgosTarjaAdapter.Route.SUMMARY,
                ArgosTarjaAdapter.route(event("summary", "")));
        assertEquals(ArgosTarjaAdapter.Route.INFO,
                ArgosTarjaAdapter.route(event("daily_weather", "")));
        assertEquals(ArgosTarjaAdapter.Route.INFO,
                ArgosTarjaAdapter.route(event("voice", "")));
        assertEquals(ArgosTarjaAdapter.Route.INFO,
                ArgosTarjaAdapter.route(event("satellite", "")));
        assertEquals(ArgosTarjaAdapter.Route.INFO,
                ArgosTarjaAdapter.route(event("market_pending", "")));
        assertEquals(ArgosTarjaAdapter.Route.NONE,
                ArgosTarjaAdapter.route(event("", "")));
        assertTrue(ArgosTarjaAdapter.isBrazil(
                event("brazil_earthquake", "M4.2")));
        assertFalse(ArgosTarjaAdapter.isBrazil(event("earthquake", "M5.5")));
    }

    @Test public void brazilAlertDataCarriesWhatTheBrazilStripDraws() {
        // Os campos que a BrazilNationalBannerView desenha (título/
        // local, magnitude, profundidade, horário, fonte, epicentro
        // p/ o mapa do estado) já viajavam no SHOW_EVENT sísmico:
        // protocolo sem campo novo, ausência continua ausência.
        Map<String, Object> fields = new HashMap<>();
        fields.put("kind", "earthquake");
        fields.put("title", "M3,8 · Jacobina, Bahia, Brasil");
        fields.put("magnitude", 3.8);
        fields.put("depthKm", 10.0);
        fields.put("eventTimeEpochMs", 1763300000000L);
        fields.put("source", "RSBR / USP");
        fields.put("provider", "USP");
        fields.put("catalog", "USP");
        fields.put("countryCode", "BR");
        fields.put("originLatitude", -11.181);
        fields.put("originLongitude", -40.516);
        ArgosTarjaAdapter.AlertData data = ArgosTarjaAdapter.alertData(
                event("brazil_earthquake", "M3.8", fields));
        assertEquals("earthquake", data.kind);
        assertEquals("M3,8 · Jacobina, Bahia, Brasil", data.title);
        assertEquals(3.8, data.magnitude, 0.0);
        assertEquals(10.0, data.depthKm, 0.0);
        assertEquals(1763300000000L, data.eventTimeEpochMs);
        assertEquals("RSBR / USP", data.source);
        assertEquals("BR", data.countryCode);
        assertEquals("USP", data.catalog);
        assertEquals(-11.181, data.originLatitude, 0.0);
        assertEquals(-40.516, data.originLongitude, 0.0);
        // Brasil não é compact/regional: a tarja nacional recusa
        // compact no isBrazilAlert do core.
        assertFalse(data.compact);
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
        extra.put("populationSummary",
                "População exposta: ~53.000");
        extra.put("nearbySummary",
                "Cidades de referência: Luganville 197 km");
        extra.put("feltSummary", "Relatos: sentido em Port-Vila");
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
        // Resumos reais inteiros para o ticker da tarja pronta.
        assertEquals("População exposta: ~53.000",
                data.populationSummary);
        assertEquals("Cidades de referência: Luganville 197 km",
                data.nearbySummary);
        assertEquals("Relatos: sentido em Port-Vila",
                data.feltSummary);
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
        assertEquals("", data.populationSummary);
        assertEquals("", data.nearbySummary);
        assertEquals("", data.feltSummary);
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
        assertNull(ArgosTarjaAdapter.entranceHeadline(
                event("weather", "")));
        // Mercado idem: COTAÇÕES é headline oficial do core.
        assertNull(ArgosTarjaAdapter.entranceHeadline(
                event("market", "market")));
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

    @Test public void alertDataCarriesMapAndIdentityFields() {
        Map<String, Object> extra = new HashMap<>();
        extra.put("kind", "tsunami");
        extra.put("originLatitude", -17.7);
        extra.put("originLongitude", 178.1);
        extra.put("mapJson", "{\"lines\":[]}");
        extra.put("provider", "PTWC");
        extra.put("catalog", "PTWC");
        extra.put("officialEventId", "ptwc-1");
        extra.put("aliases", Arrays.asList("PTWC:ptwc-1"));
        extra.put("companionKind", "earthquake");
        extra.put("companionTitle", "M7,1 · Fiji");
        extra.put("companionOriginLatitude", -17.8);
        extra.put("companionOriginLongitude", 178.2);
        extra.put("companionMagnitude", 7.1);
        extra.put("companionDepthKm", 42.0);
        extra.put("companionProvider", "USGS");
        extra.put("companionOfficialEventId", "us7000abcd");
        extra.put("companionAliases",
                Arrays.asList("USGS:us7000abcd"));
        ArgosTarjaAdapter.AlertData data = ArgosTarjaAdapter.alertData(
                event("tsunami", "warning", extra));
        assertEquals(-17.7, data.originLatitude, 0.0);
        assertEquals(178.1, data.originLongitude, 0.0);
        assertEquals("{\"lines\":[]}", data.mapJson);
        assertEquals("PTWC", data.provider);
        assertEquals("ptwc-1", data.officialEventId);
        assertEquals(Arrays.asList("PTWC:ptwc-1"), data.aliases);
        assertNotNull(data.companion);
        assertEquals(7.1, data.companion.magnitude, 0.0);
        assertEquals(42.0, data.companion.depthKm, 0.0);
        assertEquals(-17.8, data.companion.originLatitude, 0.0);
        assertEquals("USGS", data.companion.provider);
        assertEquals("us7000abcd", data.companion.officialEventId);
        assertEquals(Arrays.asList("USGS:us7000abcd"),
                data.companion.aliases);
    }

    private static Map<String, Object> frameMeta() {
        Map<String, Object> extra = new HashMap<>();
        extra.put("framePresent", true);
        extra.put("frameAtEpochMs", 1_700_000_000_000L);
        extra.put("frameSource", "RADAR");
        extra.put("frameScopeName", "São Paulo");
        extra.put("frameScopeWest", -47.5);
        extra.put("frameScopeSouth", -24.5);
        extra.put("frameScopeEast", -45.5);
        extra.put("frameScopeNorth", -22.5);
        extra.put("frameCredit", "INPE / DECEA");
        return extra;
    }

    @Test public void radarInsetMatrix() {
        Map<String, Object> frame = frameMeta();
        // Civil em L efetivo: radar na lateral.
        assertTrue(ArgosTarjaAdapter.wantsRadarInset(
                event("civil_defense", "Extreme", frame), true));
        assertTrue(ArgosTarjaAdapter.wantsRadarInset(
                event("civil_phone", "Severe", frame), true));
        // Civil rebaixado para sobreposto: inset acima da tarja.
        assertTrue(ArgosTarjaAdapter.wantsRadarInset(
                event("civil_defense", "Severe", frame), false));
        // Storm sobreposto (não recolhe): inset com framePresent.
        assertTrue(ArgosTarjaAdapter.wantsRadarInset(
                event("storm_hail", "hail", frame), false));
        assertTrue(ArgosTarjaAdapter.wantsRadarInset(
                event("storm_observation", "storm", frame), false));
        // Sem meta, sem inset reservado em civil/storm.
        assertFalse(ArgosTarjaAdapter.wantsRadarInset(
                event("civil_defense", "Extreme"), true));
        assertFalse(ArgosTarjaAdapter.wantsRadarInset(
                event("storm_hail", "hail"), false));
        // Chuva com meta real: inset sobreposto, igual storm.
        assertTrue(ArgosTarjaAdapter.wantsRadarInset(
                event("rain", "forte", frame), false));
        // Chuva só com frameExpected (supplier vivo, frame a
        // caminho): reserva o inset sem meta inventado.
        Map<String, Object> expected = new HashMap<>();
        expected.put("frameExpected", true);
        assertTrue(ArgosTarjaAdapter.wantsRadarInset(
                event("rain", "forte", expected), false));
        // Chuva sem meta nem expectativa (Argos antigo/demo/sem
        // supplier): tarja de sempre, sem inset.
        assertFalse(ArgosTarjaAdapter.wantsRadarInset(
                event("rain", "forte"), false));
        // Temperatura segue a regra da chuva (o remetente marca
        // frameExpected no boletim com a mesma regra): meta real
        // ou frameExpected reservam, nenhum dos dois não reserva.
        assertTrue(ArgosTarjaAdapter.wantsRadarInset(
                event("weather", "", frame), true));
        assertTrue(ArgosTarjaAdapter.wantsRadarInset(
                event("weather", "", expected), true));
        assertTrue(ArgosTarjaAdapter.wantsRadarInset(
                event("temperatura", "", expected), false));
        assertFalse(ArgosTarjaAdapter.wantsRadarInset(
                event("weather", ""), true));
        // frameExpected não libera inset em outra rota.
        assertFalse(ArgosTarjaAdapter.wantsRadarInset(
                event("civil_defense", "Extreme", expected), true));
        assertFalse(ArgosTarjaAdapter.wantsRadarInset(
                event("storm_hail", "hail", expected), false));
        assertFalse(ArgosTarjaAdapter.wantsRadarInset(
                event("breaking_news", "M6.8", frame), true));
        assertFalse(ArgosTarjaAdapter.wantsRadarInset(null, true));
    }

    private static Map<String, Object> weatherExtra() {
        Map<String, Object> extra = new HashMap<>();
        extra.put("title", "Temperatura");
        extra.put("weatherTemperature", "24 °C agora");
        extra.put("weatherCondition", "Ensolarado");
        extra.put("weatherHumidity", "Umidade 60%");
        extra.put("weatherWind", "Vento 10 km/h");
        extra.put("weatherTiming", "agora");
        extra.put("weatherTemperatureValue", "24°");
        extra.put("weatherFeelsValue", "25°");
        extra.put("weatherHumidityValue", "60%");
        extra.put("weatherWindValue", "10 km/h");
        extra.put("weatherGustValue", "18 km/h");
        extra.put("weatherWindDirection", "NE");
        extra.put("weatherConditionKey", "Clear");
        extra.put("weatherExpiresEpochMs", 1_700_003_600_000L);
        extra.put("weatherGeneratedAtEpochMs", 1_700_000_100_000L);
        extra.put("weatherReferenceAtEpochMs", 1_700_000_000_000L);
        extra.put("weatherStormForecast", true);
        return extra;
    }

    @Test public void weatherDataMapsSixteenFieldsAndRealRain() {
        Map<String, Object> extra = weatherExtra();
        // Chuva real do mesmo cartão (campos rain* de sempre).
        extra.put("issuedAtEpochMs", 1_700_000_000_000L);
        extra.put("rainState", "now");
        extra.put("rainLevel", "forte");
        extra.put("rainTitle", "Chuva forte");
        extra.put("stopText", "Para às 18h");
        extra.put("rainDurationText", "Mais 40 min");
        extra.put("rainRateMmH", 12.0);
        extra.put("rainAmountMm", 8.5);
        extra.put("rainForecastRateMmH", 6.0);
        extra.put("rainExpiresEpochMs", 1_700_002_400_000L);
        extra.put("rainArrivalMinutes", 0);
        extra.put("rainEndMinutes", 40);
        extra.put("rainDurationMinutes", 40);
        extra.put("rainLiquid", true);
        ArgosTarjaAdapter.WeatherData data =
                ArgosTarjaAdapter.weatherData(
                        event("weather", "", extra));
        assertEquals("24 °C agora", data.temperature);
        assertEquals("Ensolarado", data.condition);
        assertEquals("Umidade 60%", data.humidity);
        assertEquals("Vento 10 km/h", data.wind);
        assertEquals("agora", data.timing);
        assertEquals("24°", data.temperatureValue);
        assertEquals("25°", data.feelsValue);
        assertEquals("60%", data.humidityValue);
        assertEquals("10 km/h", data.windValue);
        assertEquals("18 km/h", data.gustValue);
        assertEquals("NE", data.windDirection);
        assertEquals("Clear", data.conditionKey);
        assertEquals(1_700_003_600_000L, data.expiresEpochMs);
        assertEquals(1_700_000_100_000L, data.generatedAtEpochMs);
        assertEquals(1_700_000_000_000L, data.referenceAtEpochMs);
        assertTrue(data.stormForecast);
        // Chuva aninhada com os dados reais do cartão.
        assertNotNull(data.rain);
        assertEquals("now", data.rain.state);
        assertEquals("forte", data.rain.level);
        assertEquals("Chuva forte", data.rain.title);
        assertEquals("Para às 18h", data.rain.stopText);
        assertEquals("Mais 40 min", data.rain.durationText);
        assertEquals(12.0, data.rain.rateMmH, 0.0);
        assertEquals(8.5, data.rain.amountMm, 0.0);
        assertEquals(6.0, data.rain.forecastRateMmH, 0.0);
        assertEquals(1_700_000_000_000L, data.rain.atEpochMs);
        assertEquals(1_700_002_400_000L, data.rain.expiresEpochMs);
        assertEquals(40, data.rain.endMinutes);
        assertTrue(data.rain.rain);
    }

    @Test public void weatherDataWithoutRainKeepsRainAbsent() {
        // Sem sinal de chuva nos rain*: rain aninhado null —
        // nunca resumo inventado dos defaults nem do título do
        // evento ("Temperatura" não é chuva).
        ArgosTarjaAdapter.WeatherData data =
                ArgosTarjaAdapter.weatherData(
                        event("weather", "", weatherExtra()));
        assertNull(data.rain);
        assertFalse(ArgosTarjaAdapter.hasRealRain(
                event("weather", "", weatherExtra())));

        // Sem weather* (Argos antigo): valores curtos viram o
        // marcador honesto do core, textos longos ficam "".
        data = ArgosTarjaAdapter.weatherData(event("weather", ""));
        assertEquals("", data.temperature);
        assertEquals("", data.condition);
        assertEquals("—", data.temperatureValue);
        assertEquals("—", data.feelsValue);
        assertEquals("—", data.humidityValue);
        assertEquals("—", data.windValue);
        assertEquals("—", data.gustValue);
        assertEquals("N/D", data.windDirection);
        assertEquals("", data.conditionKey);
        assertEquals(0L, data.expiresEpochMs);
        assertFalse(data.stormForecast);
        assertNull(data.rain);
    }

    @Test public void officialMapOnlyInSeismicLWithRealData() {
        Map<String, Object> located = new HashMap<>();
        located.put("originLatitude", 35.6);
        located.put("originLongitude", 140.1);
        // Rota sísmica em L efetivo com epicentro: mapa na coluna.
        assertTrue(ArgosTarjaAdapter.wantsOfficialMap(
                event("breaking_news", "M6.8", located), true));
        assertTrue(ArgosTarjaAdapter.wantsOfficialMap(
                event("regional_earthquake", "M5.4", located), true));
        // Rodada 2: regional/Brasil em overlay também liberam o
        // mapa oficial como inset acima da tarja, sem squeeze.
        assertTrue(ArgosTarjaAdapter.wantsOfficialMap(
                event("regional_earthquake", "M5.4", located), false));
        assertTrue(ArgosTarjaAdapter.wantsOfficialMap(
                event("brazil_earthquake", "M4.2", located), false));
        assertTrue(ArgosTarjaAdapter.wantsOfficialMap(
                event("breaking_news", "M6.8", located), false));
        // Sem dado real, overlay também não inventa mapa.
        assertFalse(ArgosTarjaAdapter.wantsOfficialMap(
                event("regional_earthquake", "M5.4"), false));
        // Civil/chuva/storm não usam o mapa sísmico (radar é outro).
        assertFalse(ArgosTarjaAdapter.wantsOfficialMap(
                event("civil_defense", "Extreme", located), true));
        assertFalse(ArgosTarjaAdapter.wantsOfficialMap(
                event("rain", "forte", located), true));
        assertFalse(ArgosTarjaAdapter.wantsOfficialMap(
                event("storm_hail", "hail", located), true));
        // Sem dado real, sem mapa inventado: coluna de texto.
        assertFalse(ArgosTarjaAdapter.wantsOfficialMap(
                event("breaking_news", "M6.8"), true));
        // mapJson do tsunami (ou do companion) também é dado real.
        Map<String, Object> lines = new HashMap<>();
        lines.put("mapJson", "{\"lines\":[]}");
        assertTrue(ArgosTarjaAdapter.wantsOfficialMap(
                event("tsunami", "warning", lines), true));
        Map<String, Object> companionLocated = new HashMap<>();
        companionLocated.put("companionOriginLatitude", -17.7);
        companionLocated.put("companionOriginLongitude", 178.1);
        assertTrue(ArgosTarjaAdapter.wantsOfficialMap(
                event("tsunami", "warning", companionLocated), true));
        assertFalse(ArgosTarjaAdapter.wantsOfficialMap(null, true));
    }

    @Test public void marketRouteNeverReservesInset() {
        // marketHeadline é mapSpace 0 sempre: nem frameMeta/
        // frameExpected nem epicentro no evento reservam inset
        // ou mapa na rota de mercado — a lateral é dos cards,
        // sem quadro por cima deles, em L ou sobreposta.
        Map<String, Object> extra = frameMeta();
        extra.put("frameExpected", true);
        extra.put("originLatitude", -23.5);
        extra.put("originLongitude", -46.6);
        extra.put("marketLabels", new String[]{"Dólar"});
        extra.put("marketValues", new String[]{"R$ 5,43"});
        ArgosProtocol.Event market = event("market", "market", extra);
        assertEquals(ArgosTarjaAdapter.Route.ENTRANCE_MARKET,
                ArgosTarjaAdapter.route(market));
        assertTrue(market.market.present);
        assertFalse(ArgosTarjaAdapter.wantsOfficialMap(market, true));
        assertFalse(ArgosTarjaAdapter.wantsOfficialMap(market, false));
        assertFalse(ArgosTarjaAdapter.wantsRadarInset(market, true));
        assertFalse(ArgosTarjaAdapter.wantsRadarInset(market, false));
        assertFalse(ArgosTarjaAdapter.wantsInset(market, true));
        assertFalse(ArgosTarjaAdapter.wantsInset(market, false));
    }

    @Test public void mapGeometryFitsTheLColumn() {
        // Inset oficial 200x250: mapSpace 254, total 380; quadro
        // 748..948 dentro da coluna do 16:9 (736..960), sem vídeo.
        assertEquals(254, ArgosTarjaAdapter.MAP_SPACE);
        assertEquals(380f, ArgosTarjaAdapter.DESIGN_HEIGHT
                + ArgosTarjaAdapter.MAP_SPACE, 0f);
        assertEquals(948f, ArgosTarjaAdapter.MAP_RIGHT_EDGE, 0f);
        assertTrue(ArgosTarjaAdapter.MAP_RIGHT_EDGE - 200f >= 736f);
        assertEquals(250f,
                ArgosTarjaAdapter.mapFrameHeight(
                        ArgosTarjaAdapter.MAP_SPACE), 0f);
        assertEquals(200f,
                ArgosTarjaAdapter.mapFrameWidth(
                        ArgosTarjaAdapter.MAP_SPACE), 0f);
    }

    @Test public void seismicMapGrowsToFillTheLColumn() {
        // Beta107: sísmico no L efetivo pede o mapSpace maior
        // (356, quadro retrato 208x260 do core: altura
        // mapSpace-4, largura 0,8x) — o máximo dentro da coluna
        // 736..960 com a borda direita em 948 (quadro 740..948),
        // sem tocar o vídeo nem espremer a tarja (total 390).
        // Irmãos regional/Brasil/tsunami no mesmo padrão;
        // sobreposto continua o inset oficial 254 e radar idem.
        assertEquals(356, ArgosTarjaAdapter.SEISMIC_MAP_SPACE);
        assertEquals(482f, ArgosTarjaAdapter.DESIGN_HEIGHT
                + ArgosTarjaAdapter.SEISMIC_MAP_SPACE, 0f);
        assertEquals(352f,
                ArgosTarjaAdapter.mapFrameHeight(
                        ArgosTarjaAdapter.SEISMIC_MAP_SPACE), 0f);
        assertEquals(209f,
                ArgosTarjaAdapter.mapFrameWidth(
                        ArgosTarjaAdapter.SEISMIC_MAP_SPACE), 0.01f);
        assertTrue(ArgosTarjaAdapter.MAP_RIGHT_EDGE
                - ArgosTarjaAdapter.mapFrameWidth(
                        ArgosTarjaAdapter.SEISMIC_MAP_SPACE)
                >= 736f);
        // Acima do quadro maior sobram 150 virtuais da coluna
        // (414 acima da tarja no 16:9): placa + linhas + barra.
        assertEquals(58f, 414f
                - ArgosTarjaAdapter.SEISMIC_MAP_SPACE, 0f);

        Map<String, Object> located = new HashMap<>();
        located.put("originLatitude", -33.45);
        located.put("originLongitude", -70.66);
        for (String category : new String[]{
                "breaking_news", "earthquake", "tsunami",
                "brazil_earthquake", "regional_earthquake"}) {
            ArgosProtocol.Event seismic =
                    event(category, "M6.6", located);
            assertTrue(category,
                    ArgosTarjaAdapter.isSeismicRoute(seismic));
            assertEquals(category + " no L: mapa maior",
                    ArgosTarjaAdapter.SEISMIC_MAP_SPACE,
                    ArgosTarjaAdapter.mapSpace(seismic, true));
            assertEquals(category + " sobreposto: inset oficial",
                    ArgosTarjaAdapter.MAP_SPACE,
                    ArgosTarjaAdapter.mapSpace(seismic, false));
        }
        // Sem dado real de mapa: mapSpace 0, nenhum quadro
        // inventado (a lateral de linhas preenche a coluna).
        assertEquals(0, ArgosTarjaAdapter.mapSpace(
                event("breaking_news", "M6.6"), true));
        // Radar civil/chuva: no L o inset generico menor da
        // lateral cheia (356, beta112); sobreposto continua
        // o inset oficial de 254. Sismico segue 356 no L.
        Map<String, Object> radar = frameMeta();
        assertEquals(356, ArgosTarjaAdapter.L_MAP_SPACE);
        assertEquals(ArgosTarjaAdapter.L_MAP_SPACE,
                ArgosTarjaAdapter.mapSpace(
                        event("civil_defense", "Severe", radar),
                        true));
        assertEquals(ArgosTarjaAdapter.MAP_SPACE,
                ArgosTarjaAdapter.mapSpace(
                        event("civil_defense", "Severe", radar),
                        false));
        assertEquals(0, ArgosTarjaAdapter.mapSpace(null, true));
    }

    @Test public void marketDataMapsDollarAndBrentByRealLabels() {
        // Tarjas vivas (beta104): o MarketData do core recebe
        // Dólar/Brent identificados pelos labels reais, com
        // valor/variação/série como vieram — gráfico de área da
        // série do dólar atrás do título, seta pelo sinal do
        // Brent, nenhum valor repetido na tarja.
        Map<String, Object> extra = new HashMap<>();
        extra.put("marketLabels", new String[]{
                "DÓLAR USD/BRL", "BRENT", "Ibovespa"});
        extra.put("marketValues", new String[]{
                "R$ 5,6733", "US$ 87,34", "128.450"});
        extra.put("marketChanges", new String[]{
                "+0,42%", "-1,10%", "+0,10%"});
        extra.put("marketSeries", new String[]{
                "5.60,5.62,5.6733", "88.0,87.34", "128000,128450"});
        extra.put("marketAsOf", 1_700_000_000_000L);
        extra.put("marketSource", "BCB");
        ArgosTarjaAdapter.MarketDataData data =
                ArgosTarjaAdapter.marketData(
                        event("market", "market", extra));
        assertNotNull(data);
        assertEquals("R$ 5,6733", data.dollarValue);
        assertEquals("+0,42%", data.dollarChange);
        assertEquals(3, data.dollarSeries.length);
        assertEquals(5.6733, data.dollarSeries[2], 0.0);
        assertEquals("US$ 87,34", data.brentValue);
        assertEquals("-1,10%", data.brentChange);
        assertEquals(2, data.brentSeries.length);
        assertEquals(87.34, data.brentSeries[1], 0.0);
        assertEquals(1_700_000_000_000L, data.asOfEpochMs);
        assertEquals("BCB", data.source);

        // Labels tolerantes a caixa/acento e ordem trocada; o
        // primeiro de cada ativo vence, duplicado fica fora.
        Map<String, Object> swapped = new HashMap<>();
        swapped.put("marketLabels", new String[]{
                "Petróleo Brent", "dolar", "Dólar futuro"});
        swapped.put("marketValues", new String[]{
                "US$ 80,00", "R$ 5,00", "R$ 9,99"});
        swapped.put("marketChanges", new String[]{
                "+2,00%", "-0,50%", "+9,99%"});
        swapped.put("marketSeries", new String[]{"", "", ""});
        ArgosTarjaAdapter.MarketDataData swappedData =
                ArgosTarjaAdapter.marketData(
                        event("market", "market", swapped));
        assertNotNull(swappedData);
        assertEquals("R$ 5,00", swappedData.dollarValue);
        assertEquals("US$ 80,00", swappedData.brentValue);
        // Sem série real, série vazia — nunca inventada.
        assertEquals(0, swappedData.dollarSeries.length);
        assertEquals(0, swappedData.brentSeries.length);

        // Só um reconhecível: o outro fica ausente, sem inventar.
        Map<String, Object> onlyDollar = new HashMap<>();
        onlyDollar.put("marketLabels", new String[]{"Dólar", "Euro"});
        onlyDollar.put("marketValues",
                new String[]{"R$ 5,43", "R$ 6,10"});
        ArgosTarjaAdapter.MarketDataData partial =
                ArgosTarjaAdapter.marketData(
                        event("market", "market", onlyDollar));
        assertNotNull(partial);
        assertEquals("R$ 5,43", partial.dollarValue);
        assertEquals("", partial.brentValue);
        assertEquals("", partial.brentChange);
        assertEquals(0, partial.brentSeries.length);

        // Sem item reconhecível: null (bridge chama o
        // marketHeadline anterior); sem mercado, idem. Os cards
        // da lateral continuam desenhando todos os itens.
        Map<String, Object> unknown = new HashMap<>();
        unknown.put("marketLabels", new String[]{"Ibovespa", "Euro"});
        unknown.put("marketValues",
                new String[]{"128.450", "R$ 6,10"});
        ArgosProtocol.Event unknownEvent =
                event("market", "market", unknown);
        assertTrue(unknownEvent.market.present);
        assertNull(ArgosTarjaAdapter.marketData(unknownEvent));
        assertNull(ArgosTarjaAdapter.marketData(
                event("market", "market")));
        assertNull(ArgosTarjaAdapter.marketData(null));
        assertEquals("DOLAR USD/BRL",
                ArgosTarjaAdapter.normalizeMarketLabel(
                        " DÓLAR USD/BRL "));
    }

    @Test public void designSizeMatchesOfficialTarja() {
        // Canvas virtual oficial sem mapa; o painel encaixa na razão.
        assertEquals(960f, ArgosTarjaAdapter.DESIGN_WIDTH, 0f);
        assertEquals(126f, ArgosTarjaAdapter.DESIGN_HEIGHT, 0f);
    }

    @Test public void rainDataCarriesWeatherAndBriefingWhole() {
        // Ticker da chuva inteiro no L: weather do mesmo cartão
        // (temperatura/sensação) + análise IA do evento. Antes o
        // bridge passava weather=null e o core lia o cache local
        // vazio deste processo.
        Map<String, Object> fields = new HashMap<>();
        fields.put("rainState", "now");
        fields.put("rainLevel", "forte");
        fields.put("rainTitle", "Chuva forte estimada");
        fields.put("rainBriefing", "A chuva deve persistir.");
        fields.put("weatherTemperature", "24°C");
        fields.put("weatherTemperatureValue", "24°");
        fields.put("weatherFeelsValue", "25°");
        fields.put("weatherExpiresEpochMs", 1_700_003_600_000L);
        fields.put("weatherGeneratedAtEpochMs", 1_700_000_000_000L);
        ArgosTarjaAdapter.RainData data = ArgosTarjaAdapter.rainData(
                event("rain", "forte", fields));
        assertEquals("A chuva deve persistir.", data.briefing);
        assertNotNull(data.weather);
        assertEquals("24°", data.weather.temperatureValue);
        assertEquals("25°", data.weather.feelsValue);
        // Sem weather real no cartão: null, nunca inventado.
        fields.remove("weatherTemperature");
        fields.remove("weatherTemperatureValue");
        fields.remove("weatherFeelsValue");
        fields.remove("weatherExpiresEpochMs");
        fields.remove("weatherGeneratedAtEpochMs");
        data = ArgosTarjaAdapter.rainData(event("rain", "forte", fields));
        assertNull(data.weather);
        assertEquals("A chuva deve persistir.", data.briefing);
        // Argos antigo sem rainBriefing: ausência honesta.
        fields.remove("rainBriefing");
        assertEquals("", ArgosTarjaAdapter.rainData(
                event("rain", "forte", fields)).briefing);
    }

    @Test public void rainAlarmFactsReachAdapterWhole() {
        // Alarme de chuva da Liberdade (Argos TV 1.0.244): os
        // fatos rainAlarm* do Bundle atravessam protocolo e
        // adapter inteiros para o bridge chamar
        // RainData.withAlarm — sem eles o L caía na tarja de
        // chuva por previsão degradada.
        Map<String, Object> fields = new HashMap<>();
        fields.put("rainState", "soon");
        fields.put("rainTitle", "Chuva chegando à Liberdade");
        fields.put("rainAlarm", true);
        fields.put("rainAlarmRainNow", false);
        fields.put("rainAlarmPartial", false);
        fields.put("rainAlarmDistanceKm", 14.0);
        fields.put("rainAlarmDirection", "sudoeste");
        fields.put("rainAlarmIntensityScore", 9);
        fields.put("rainAlarmAreaScore", 1);
        fields.put("rainAlarmPeakRateMmH", 18.5);
        fields.put("rainAlarmMotionDirection", "nordeste");
        fields.put("rainAlarmSpeedKmh", 25.0);
        fields.put("rainAlarmEtaMinutes", 35);
        fields.put("rainAlarmFrameAtEpochMs", 1_700_000_000_000L);
        ArgosProtocol.Event event = event("rain", "forte", fields);
        assertTrue(ArgosTarjaAdapter.hasRainAlarm(event));
        assertTrue(ArgosTarjaAdapter.hasRealRain(event));
        ArgosTarjaAdapter.RainData data =
                ArgosTarjaAdapter.rainData(event);
        assertTrue(data.alarm);
        assertFalse(data.alarmRainNow);
        assertFalse(data.alarmPartial);
        assertEquals(14.0, data.alarmDistanceKm, 0.0);
        assertEquals("sudoeste", data.alarmDirection);
        assertEquals(9, data.alarmIntensityScore);
        assertEquals(1, data.alarmAreaScore);
        assertEquals(18.5, data.alarmPeakRateMmH, 0.0);
        assertEquals("nordeste", data.alarmMotionDirection);
        assertEquals(25.0, data.alarmSpeedKmh, 0.0);
        assertEquals(35, data.alarmEtaMinutes);
        assertEquals(1_700_000_000_000L, data.alarmFrameAtEpochMs);
        // Alarme inválido saneia para ausência inteira, nunca
        // meio fato desenhado (mesma regra do remetente).
        fields.put("rainAlarmIntensityScore", 99);
        data = ArgosTarjaAdapter.rainData(
                event("rain", "forte", fields));
        assertFalse(data.alarm);
        assertEquals(-1, data.alarmIntensityScore);
        assertEquals("", data.alarmDirection);
        assertEquals(0L, data.alarmFrameAtEpochMs);
        // Argos antigo sem rainAlarm*: ausência honesta, a
        // chuva por previsão de sempre.
        fields.remove("rainAlarm");
        fields.put("rainAlarmIntensityScore", 9);
        data = ArgosTarjaAdapter.rainData(
                event("rain", "forte", fields));
        assertFalse(data.alarm);
    }

    @Test public void alertDataCarriesRealIdOriginAndCompanionPage() {
        Map<String, Object> fields = new HashMap<>();
        fields.put("kind", "earthquake");
        fields.put("alertId", "USGS:us123456");
        fields.put("originTimeEpochMs", 1_699_999_999_000L);
        fields.put("issuedAtEpochMs", 1_700_000_001_000L);
        fields.put("eventTimeEpochMs", 1_700_000_000_000L);
        fields.put("companionKind", "tsunami");
        fields.put("companionTitle", "Tsunami · Honshu");
        fields.put("companionId", "ts-9");
        fields.put("companionIssuedAtEpochMs", 1_700_000_002_000L);
        fields.put("companionEventTimeEpochMs", 1_700_000_001_500L);
        fields.put("companionCountryCode", "JP");
        fields.put("companionTargetArea", "Costa de Honshu");
        fields.put("companionTsunamiSummary", "Ondas de 1 a 3 m");
        fields.put("companionRevision", "Nova estimativa");
        fields.put("companionPreviousMagnitude", 6.5);
        ArgosTarjaAdapter.AlertData data = ArgosTarjaAdapter.alertData(
                event("breaking_news", "M6.8", fields));
        assertEquals("USGS:us123456", data.id);
        assertEquals(1_699_999_999_000L, data.originTimeEpochMs);
        assertNotNull(data.companion);
        assertEquals("ts-9", data.companion.id);
        assertEquals(1_700_000_002_000L,
                data.companion.issuedAtEpochMs);
        assertEquals(1_700_000_001_500L,
                data.companion.eventTimeEpochMs);
        assertEquals("JP", data.companion.countryCode);
        assertEquals("Costa de Honshu", data.companion.targetArea);
        assertEquals("Ondas de 1 a 3 m", data.companion.tsunamiSummary);
        assertEquals(6.5, data.companion.previousMagnitude, 0.0);
        // Argos antigo: id do protocolo e tempos do principal,
        // comportamento anterior intacto.
        fields.remove("alertId");
        fields.remove("companionId");
        fields.remove("companionIssuedAtEpochMs");
        fields.remove("companionEventTimeEpochMs");
        data = ArgosTarjaAdapter.alertData(
                event("breaking_news", "M6.8", fields));
        assertEquals("evt-1", data.id);
        assertEquals("evt-1-companion", data.companion.id);
        assertEquals(1_700_000_001_000L,
                data.companion.issuedAtEpochMs);
    }

    @Test public void forecastHoursDaLateralVemDoJsonNaoDoTextoAntigo() {
        // Foto 2026-12-27 11:31: lateral repetindo o resumo
        // antigo do infoDetail em blocao. A lateral premium
        // nasce do forecastJson estruturado, mesmo com o texto
        // velho ainda no fio (remetente antigo).
        Map<String, Object> extra = new HashMap<>();
        extra.put("infoKind", "daily_weather");
        extra.put("infoDetail", "Mín. 23 °C · máx. 33 °C. "
                + "Chance de tempestade por volta das 15h. "
                + "Chance de chuva hora a hora: 11h · 59% de chuva");
        extra.put("forecastJson", "{\"peakHour\":15,\"hours\":["
                + "{\"hour\":11,\"temp\":30,\"chance\":59,\"code\":95},"
                + "{\"hour\":12,\"temp\":28,\"chance\":86,\"code\":61},"
                + "{\"hour\":15,\"temp\":29,\"chance\":100,\"code\":96},"
                + "{\"hour\":99,\"temp\":29,\"chance\":50,\"code\":61},"
                + "{\"hour\":16,\"temp\":26,\"chance\":140,\"code\":61}"
                + "]}");
        ArgosProtocol.Event event = event("daily_weather", "", extra);
        java.util.List<ArgosTarjaAdapter.ForecastHour> hours =
                ArgosTarjaAdapter.forecastHours(event);
        // Invalidas fora, validas inteiras, granizo so 96/99.
        assertEquals(3, hours.size());
        assertEquals(11, hours.get(0).hour);
        assertEquals(30, hours.get(0).temp, 0.001);
        assertEquals(59, hours.get(0).chance);
        assertFalse(hours.get(0).hail);
        assertTrue(hours.get(2).hail);
        assertEquals(15, ArgosTarjaAdapter.forecastPeakHour(event));
        // Sem forecastJson: ausencia honesta, lateral cai no texto.
        assertTrue(ArgosTarjaAdapter.forecastHours(
                event("daily_weather", "")).isEmpty());
        assertEquals(-1, ArgosTarjaAdapter.forecastPeakHour(
                event("daily_weather", "")));
    }
}
