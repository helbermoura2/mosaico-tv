package br.com.mosaicotv;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.view.View;

import top.monitorglobal.tv.Alert;
import top.monitorglobal.tv.ArgosBannerConfig;
import top.monitorglobal.tv.ArgosTarja;

/**
 * Bridge REAL para a tarja oficial do android-core. Só é compilado
 * quando o core está presente no build (source set condicional em
 * app/build.gradle: checkout pinado em external/Monitor-Global
 * (argos-core.pin, PR Monitor-Global #894 ou posterior) — sem a
 * fachada ArgosTarja a compilação falha de propósito, sinal visível
 * de pin velho, em vez de reserva silenciosa).
 *
 * Chamada direta e tipada, sem reflexão: seismic/brazil/regional
 * para sismo/Brasil/tsunami/regional e civil/rain/weather/storm/
 * marketHeadline para Defesa Civil, chuva forte, boletim de
 * temperatura, storm e cotação — tudo tarja pronta do core,
 * com as mesmas informações do overlay do Argos, nada
 * redesenhado pelo host. A temperatura (ArgosTarja.weather
 * inteira, com o WeatherData dos 16 campos weather* e a chuva
 * real aninhada) foi restaurada na beta97: a fábrica já
 * existia no core pinado e o remetente já enviava os campos;
 * faltavam parse e rota no Mosaico. Idem cotação nesta rodada:
 * ArgosTarja.marketHeadline inteira (chrome oficial, corpo só
 * "COTAÇÕES") já existe no pin, com mapSpace 0 (mercado nunca
 * reserva inset: wantsInset é falso na rota, então o config
 * nasce mapSpace 0) e os cards da lateral intactos no host.
 * Pin das tarjas vivas (Argos TV 1.0.228): marketOpeningHold
 * ligado só na rota de cotação (abertura oficial centralizada
 * segurada até o fim do slot, agora com o gráfico de área da
 * série real do dólar atrás do título e a seta pelo sinal do
 * Brent via MarketData mapeado no adapter) e rainAmbient só
 * na rota de chuva (chuva realista atrás do conteúdo da tarja
 * oficial, sem cobrir texto/logo).
 * Temperatura leva briefing/outlook/trend via withBriefing.
 * Fase 3: rota sísmica com dado real de mapa reserva o
 * mapSpace do adapter (254; sísmico no L, 264 na beta107)
 * com a factory oficial do core
 * (ArgosBannerConfig.defaultMapHostFactory(), o mesmo MapInset do
 * overlay) ancorada em mapRightEdge — na coluna do L e, rodada 2,
 * também como inset acima da tarja sobreposta (regional/Brasil).
 * Rodada 2 + pendência chuva: civil/storm/chuva/temperatura com
 * framePresent reservam o mesmo mapSpace/mapRightEdge para o
 * inset de radar; o placeholder (ArgosTarja.MapFrameData com o
 * meta e imagem null) vai na criação para o core reservar e
 * desenhar o inset antes do frame, e o frame tardio entra por
 * Handle.setMapFrame(MapFrameData), sem re-entrada. Chuva e
 * temperatura com frameExpected e sem meta ainda reservam o
 * mesmo espaço com weatherMapEnabled ligado: o core desenha o
 * texto de reserva dele até o EVENT_FRAME tardio chegar. Sem
 * meta nem expectativa, mapSpace 0. Efeitos FULL, acento
 * original do Argos; o core não lê Prefs de ninguém e o volume do
 * canal não abaixa (sem ducking).
 *
 * API do core que esta rodada exige (pin novo; pin velho quebra a
 * compilação aqui, de propósito): ArgosTarja.marketHeadline(Context,
 * boolean demo, long durationMs, ArgosBannerConfig, MarketData) e
 * ArgosTarja.MarketData(String, String, double[], String, String,
 * double[], long, String) das tarjas vivas, ArgosTarja.brazil(Context, Alert,
 * boolean demo, boolean replay, long durationMs, ArgosBannerConfig)
 * — a tarja do Brasil pronta do core — e ArgosTarja.MapFrameData(Bitmap,
 * long atEpochMs, String source, String scopeName, double
 * scopeWest, double scopeSouth, double scopeEast, double
 * scopeNorth, String credit, boolean partialCoverage) — imagem
 * null = placeholder —, overloads civil(..., MapFrameData),
 * rain(..., MapFrameData) e storm(..., MapFrameData) e
 * Handle.setMapFrame(MapFrameData)
 * devolvendo boolean (false sem inset reservado). Ticker
 * inteiro no L: rain(Context, RainData, boolean demo, long,
 * ArgosBannerConfig, MapFrameData) com
 * RainData.withWeather(WeatherData, String briefing),
 * RainData.withAlarm(...) do alarme de chuva da Liberdade
 * (Argos TV 1.0.244: o core reconstrói o Summary do alarme
 * via RainForecast.Summary.alarmFacts e desenha a tarja
 * central premium do L; withWeather preserva o alarme),
 * MapFrameData.withMotion(String, long, long) e
 * MarketData.withContext(String) do core novo — pin velho
 * quebra a compilação aqui, de propósito.
 */
final class ArgosTarjaBridge {
    private ArgosTarjaBridge() {
    }

    static boolean available() {
        return true;
    }

    /** Logo oficial animado do core, canvas em coordenadas 960x126. */
    static boolean drawOfficialBrand(Context context, Canvas canvas,
                                     long elapsedMs, boolean animate,
                                     int alpha) {
        ArgosTarja.prepareLogo(context);
        return ArgosTarja.drawOfficialBrand(
                canvas, elapsedMs, animate, alpha);
    }

    static ArgosTarjaAdapter.Presentation create(
            Context context, ArgosProtocol.Event event,
            boolean effectiveSqueeze) {
        ArgosTarja.prepareLogo(context);
        boolean officialMap = ArgosTarjaAdapter.wantsOfficialMap(
                event, effectiveSqueeze);
        boolean radarInset = ArgosTarjaAdapter.wantsRadarInset(
                event, effectiveSqueeze);
        boolean inset = officialMap || radarInset;
        // Mercado: inset é sempre falso na rota ENTRANCE_MARKET,
        // então este config nasce mapSpace 0 (só a faixa
        // marketHeadline, sem área de mapa/inset). Sísmico no L
        // efetivo pede o mapSpace maior da coluna (beta107,
        // quadro 208x260 — o core aceita parametrizado, quem
        // limita é a largura da coluna); radar e sísmico
        // sobreposto ficam no inset oficial 200x250.
        ArgosBannerConfig.Builder builder = new ArgosBannerConfig.Builder()
                .effectsMode(ArgosBannerConfig.EffectsMode.FULL)
                .mapSpace(ArgosTarjaAdapter.mapSpace(
                        event, effectiveSqueeze,
                        context.getResources()
                                .getDisplayMetrics().widthPixels,
                        context.getResources()
                                .getDisplayMetrics().heightPixels))
                .weatherMapEnabled(radarInset)
                .mapBelow(false);
        if (inset) {
            builder.mapRightEdge(ArgosTarjaAdapter.MAP_RIGHT_EDGE); if (effectiveSqueeze) builder.mapLeftEdge(ArgosTarjaAdapter.MAP_LEFT_EDGE).stripRightEdge(ArgosTarjaAdapter.MAP_RIGHT_EDGE).footerTickerDetails(ArgosTarjaAdapter.footerTickerDetails(event));
        }
        if (officialMap) {
            // Só o mapa sísmico usa o MapHost; o inset de radar é
            // desenhado pelo próprio conteúdo civil/chuva/storm do core a
            // partir do MapFrameData, sem factory.
            builder.mapHostFactory(
                    ArgosBannerConfig.defaultMapHostFactory());
        }
        // Placeholder do radar: meta sem imagem, para o core
        // reservar/desenhar o inset antes do EVENT_FRAME chegar.
        // Chuva/temperatura só com frameExpected: placeholder
        // null (sem meta inventado), a reserva é o texto do
        // core no espaço aberto.
        ArgosTarja.MapFrameData placeholder = radarInset
                && event.frameMeta.present
                ? toMapFrameData(null, event.frameMeta) : null;
        ArgosTarjaAdapter.Route route = ArgosTarjaAdapter.route(event);
        builder.rainAmbient(
                        route == ArgosTarjaAdapter.Route.ENTRANCE_RAIN)
                .marketOpeningHold(
                        route == ArgosTarjaAdapter.Route.ENTRANCE_MARKET)
                // Fato explicito do host (filme 2026-12-29): no L
                // efetivo a lateral HORA A HORA esta aberta, entao
                // a central nao repete as celulas hora a hora.
                // Sem isto o core desenhava hora a hora na
                // central E na lateral E no ticker.
                .forecastSideColumn(effectiveSqueeze
                        && route == ArgosTarjaAdapter.Route.FORECAST);
        ArgosBannerConfig config = builder
                .globalM6IntroEnabled(true)
                .cinemaModeEnabled(false)
                .brazilAlert(ArgosTarjaAdapter.isBrazil(event))
                .build();
        ArgosTarja.Handle handle;
        switch (route) {
            case SEISMIC:
                handle = ArgosTarja.seismic(context,
                        toAlert(ArgosTarjaAdapter.alertData(event)),
                        event.demo, event.replay, event.durationMs, config);
                break;
            case BRAZIL:
                handle = ArgosTarja.brazil(context,
                        toAlert(ArgosTarjaAdapter.alertData(event)),
                        event.demo, event.replay, event.durationMs, config);
                break;
            case REGIONAL:
                handle = ArgosTarja.regional(context,
                        toAlert(ArgosTarjaAdapter.alertData(event)),
                        event.demo, event.replay, event.durationMs, config);
                break;
            case ENTRANCE_CIVIL_SEVERE:
            case ENTRANCE_CIVIL_EXTREME: {
                ArgosTarjaAdapter.CivilData data =
                        ArgosTarjaAdapter.civilData(event);
                handle = ArgosTarja.civil(context,
                        new ArgosTarja.CivilData(data.issuer, data.message,
                                data.severity, data.area, data.sentEpochMs,
                                data.expiresEpochMs),
                        event.demo, event.replay, event.fromPhone,
                        event.durationMs, config, placeholder);
                break;
            }
            case ENTRANCE_RAIN: {
                // Tarja da chuva inteira: demo (TESTE
                // FICTÍCIO), weather do mesmo cartão
                // (temperatura/sensação do ticker) e a
                // análise IA do evento — sem isto o core lia
                // weather=null e o cache local vazio deste
                // processo, e o ticker perdia os três.
                ArgosTarjaAdapter.RainData rain =
                        ArgosTarjaAdapter.rainData(event);
                handle = ArgosTarja.rain(context,
                        toCoreRainData(rain).withWeather(
                                rain.weather == null ? null
                                        : toCoreWeatherData(
                                                rain.weather),
                                rain.briefing),
                        event.demo, event.durationMs, config,
                        placeholder);
                break;
            }
            case ENTRANCE_WEATHER: {
                // Tarja de temperatura pronta inteira do core:
                // os 16 campos weather* na ordem do WeatherData
                // dele + a chuva real do mesmo cartão aninhada
                // (null sem chuva — nunca resumo inventado).
                ArgosTarjaAdapter.WeatherData data =
                        ArgosTarjaAdapter.weatherData(event);
                handle = ArgosTarja.weather(context,
                        toCoreWeatherData(data),
                        event.demo, event.durationMs, config,
                        placeholder);
                break;
            }
            case ENTRANCE_STORM: {
                ArgosTarjaAdapter.StormData data =
                        ArgosTarjaAdapter.stormData(event);
                ArgosTarja.StormData storm;
                if ("observed".equals(data.mode)) {
                    storm = ArgosTarja.StormData.observed(data.place,
                            data.peakDbz, data.movementText, data.hailSignal,
                            data.previousAtEpochMs, data.atEpochMs,
                            data.radarSource, data.severePotentialLabel);
                } else if ("observation".equals(data.mode)) {
                    storm = ArgosTarja.StormData.observation(data.lightning,
                            data.title, data.stateUf, data.station,
                            data.startEpochMs, data.endEpochMs, data.count);
                } else {
                    storm = ArgosTarja.StormData.forecast(data.title,
                            data.latitude, data.longitude, data.models,
                            data.atEpochMs, data.radarPresent);
                }
                handle = ArgosTarja.storm(context, storm,
                        event.durationMs, config, placeholder);
                break;
            }
            case ENTRANCE_MARKET: {
                // Tarja oficial de mercado inteira do core, só
                // "COTAÇÕES" no corpo; valores/variação/gráfico
                // moram nos cards da lateral do host. Pin das
                // tarjas vivas (1.0.228): com Dólar/Brent
                // reconhecíveis nos labels reais, o MarketData
                // alimenta o gráfico de área da série do dólar
                // atrás do título e a seta pelo sinal do Brent —
                // nenhum valor repetido na faixa. Sem item
                // reconhecível, null = comportamento anterior.
                ArgosTarjaAdapter.MarketDataData market =
                        ArgosTarjaAdapter.marketData(event);
                handle = ArgosTarja.marketHeadline(context,
                        event.demo, event.durationMs, config,
                        market == null ? null
                                : new ArgosTarja.MarketData(
                                        market.dollarValue,
                                        market.dollarChange,
                                        market.dollarSeries,
                                        market.brentValue,
                                        market.brentChange,
                                        market.brentSeries,
                                        market.asOfEpochMs,
                                        market.source)
                                        .withContext(
                                                market.context));
                break;
            }
            case FORECAST: { handle = ArgosTarja.forecast(context, event.title, event.detail, event.forecastJson, event.durationMs, config); break; } case SUMMARY: {
                // Tarja de resumo pronta do core (NewsBannerView
                // de resumo inteira) com os Alerts do
                // summaryAlertsJson. Totais do dia não entram:
                // o core não expõe overload com
                // DailySeismicTotals — eles moram na lateral.
                // Sem lista/dia válidos, null = reserva fiel.
                java.util.List<ArgosTarjaAdapter.AlertData> alerts =
                        ArgosTarjaAdapter.summaryAlerts(event);
                if (alerts.isEmpty()) return null;
                java.util.List<Alert> coreAlerts =
                        new java.util.ArrayList<>();
                for (ArgosTarjaAdapter.AlertData alert : alerts) {
                    coreAlerts.add(toAlert(alert));
                }
                handle = ArgosTarja.summary(context, coreAlerts,
                        event.summaryDay, event.replay,
                        event.summaryComplete, event.durationMs,
                        config);
                break;
            }
            case CGE: {
                // Frame satelite+IR de Sao Paulo sempre esperado
                // (frameExpected do remetente): placeholder com a
                // meta real quando ela ja veio, expectFrame sem
                // meta -- o core reserva o inset e o frame tardio
                // entra por setMapFrame. Sem isto (foto
                // 2026-12-24 19:17) a lateral nascia no
                // placeholder preto do host, "Aguardando frame
                // do radar...", ate o mapa chegar.
                handle = ArgosTarja.cge(context, event.title,
                        event.detail, event.cgeJson,
                        event.durationMs, config, placeholder,
                        event.frameExpected
                                || event.frameMeta.present);
                break;
            } case INFO: {
                // Sem fachada info no core pinado
                // (TvBroadcastInfoView.dailyWeather/voiceStatus/
                // satellite/marketPending são package-private):
                // entrada oficial do core sobre conteúdo fiel do
                // host. Satélite fica na reserva + inset do
                // frame real na lateral (o Handle de entrada
                // não aceita setMapFrame).
                String kind = ArgosTarjaAdapter.infoKind(event);
                if ("satellite".equals(kind)) return null;
                handle = ArgosTarja.entrance(context,
                        "market_pending".equals(kind)
                                ? ArgosTarja.Category.MARKET
                                : ArgosTarja.Category.VOICE,
                        ArgosTarjaAdapter.infoHeadline(event),
                        ArgosTarjaAdapter.entranceStatus(event),
                        new ArgosInfoTarjaView(context, event),
                        event.durationMs, event.replay, event.demo,
                        config);
                break;
            }
            default:
                return null;
        }
        return handle == null ? null : new CorePresentation(handle);
    }

    /** WeatherData puro do adapter -> WeatherData do core,
     *  com briefing/outlook/trend e a chuva aninhada quando
     *  houver (temperatura) ou sem ela (ticker da chuva). */
    private static ArgosTarja.WeatherData toCoreWeatherData(
            ArgosTarjaAdapter.WeatherData data) {
        return new ArgosTarja.WeatherData(data.temperature,
                data.condition, data.humidity, data.wind,
                data.timing, data.temperatureValue,
                data.feelsValue, data.humidityValue,
                data.windValue, data.gustValue,
                data.windDirection, data.conditionKey,
                data.expiresEpochMs, data.generatedAtEpochMs,
                data.referenceAtEpochMs, data.stormForecast,
                data.rain == null ? null : toCoreRainData(data.rain))
                .withBriefing(data.briefing, data.outlook, data.trend);
    }

    /** RainData puro do adapter -> RainData do core (chuva e o
     *  aninhado da temperatura usam a mesma conversão). Com o
     *  alarme da Liberdade válido, withAlarm leva os fatos do
     *  eco inteiros: é ele que faz o core desenhar a variante
     *  premium do alarme na tarja central do L (distância/
     *  direção, intensidade·área, chegada estimada), igual ao
     *  overlay do Argos TV — sem redesenho no host. */
    private static ArgosTarja.RainData toCoreRainData(
            ArgosTarjaAdapter.RainData data) {
        ArgosTarja.RainData rain = new ArgosTarja.RainData(
                data.state, data.level,
                data.title, data.stopText, data.durationText,
                data.rateMmH, data.amountMm, data.forecastRateMmH,
                data.atEpochMs, data.expiresEpochMs,
                data.arrivalMinutes, data.endMinutes,
                data.durationMinutes, data.rain);
        return data.alarm
                ? rain.withAlarm(data.alarmRainNow, data.alarmPartial,
                        data.alarmDistanceKm, data.alarmDirection,
                        data.alarmIntensityScore, data.alarmAreaScore,
                        data.alarmPeakRateMmH,
                        data.alarmMotionDirection, data.alarmSpeedKmh,
                        data.alarmEtaMinutes, data.alarmFrameAtEpochMs)
                : rain;
    }

    /**
     * Meta saneado do protocolo -> MapFrameData do core. Bitmap
     * null é o placeholder da criação; com imagem é o frame tardio.
     * A posse do Bitmap é do painel (recicla o antigo após a
     * troca); o core nunca recicla.
     */
    private static ArgosTarja.MapFrameData toMapFrameData(
            Bitmap bitmap, ArgosProtocol.FrameMeta meta) {
        ArgosTarja.MapFrameData data = new ArgosTarja.MapFrameData(
                bitmap, meta.atEpochMs,
                meta.source, meta.scopeName, meta.scopeWest,
                meta.scopeSouth, meta.scopeEast, meta.scopeNorth,
                meta.credit, meta.partialCoverage)
                .withMotion(meta.motionText,
                        meta.motionNewerAtEpochMs,
                        meta.motionOlderAtEpochMs);
        // Furo corrigido: a base satelite atravessa para o core,
        // que rotula o header SATELITE + RADAR (antes CAPPI/
        // RADAR). Idade da base ja validada no host (gate 35 min).
        // Requer o pin do core com withSatelliteBase (merge
        // aguardando; ver argos-core.pin).
        if (meta.satelliteBase) {
            data = data.withSatelliteBase(meta.satelliteAtEpochMs);
        }
        return data;
    }

    /** Frame tardio: a apresentação converte e chama o core. */
    static boolean setRadarFrame(
            ArgosTarjaAdapter.Presentation presentation, Bitmap bitmap,
            ArgosProtocol.FrameMeta meta) {
        return presentation != null
                && presentation.setRadarFrame(bitmap, meta);
    }

    /** AlertData (mapeamento puro/testável) -> Alert do core. */
    private static Alert toAlert(ArgosTarjaAdapter.AlertData data) {
        Alert alert = new Alert(data.id, data.kind, "", data.title,
                data.detail, data.state, data.issuedAtEpochMs,
                data.eventTimeEpochMs, true);
        alert.originTime = data.originTimeEpochMs;
        alert.magnitude = data.magnitude;
        alert.previousMagnitude = data.previousMagnitude;
        alert.depth = data.depthKm;
        alert.revision = data.revision;
        alert.source = data.source;
        alert.countryCode = data.countryCode;
        alert.targetArea = data.targetArea;
        if (!data.targetArea.isEmpty()) {
            alert.targetAreas.add(data.targetArea);
        }
        alert.tsunamiSummary = data.tsunamiSummary;
        alert.populationSummary = data.populationSummary;
        alert.nearbySummary = data.nearbySummary;
        alert.feltSummary = data.feltSummary;
        alert.compact = data.compact;
        // Fase 3: epicentro/costas do mapa oficial + identidade do
        // ShakeMap (provider/catalog/officialEventId/aliases), do
        // evento e do companion (a recursão copia os dele).
        alert.originLatitude = data.originLatitude;
        alert.originLongitude = data.originLongitude;
        alert.mapJson = data.mapJson;
        alert.provider = data.provider;
        alert.catalog = data.catalog;
        alert.officialEventId = data.officialEventId;
        alert.aliases = new java.util.ArrayList<>(data.aliases);
        if (data.companion != null) {
            alert.companion = toAlert(data.companion);
        }
        return alert;
    }

    /** Handle do core atrás da interface comum do painel. */
    private static final class CorePresentation
            implements ArgosTarjaAdapter.Presentation {
        private final ArgosTarja.Handle handle;

        CorePresentation(ArgosTarja.Handle handle) {
            this.handle = handle;
        }

        @Override public View view() {
            return handle.view();
        }

        @Override public float totalVirtualHeight() {
            return handle.totalVirtualHeight();
        }

        @Override public int mapSpace() {
            return handle.mapSpace();
        }

        @Override public boolean animated() {
            return handle.animated();
        }

        @Override public long entranceMs() {
            return handle.entranceMs();
        }

        @Override public void startPresentation(long uptimeMs) {
            handle.startPresentation(uptimeMs, handle.animated());
        }

        @Override public void setReveal(float progress) {
            handle.setReveal(progress);
        }

        @Override public void setExiting() {
            handle.setExiting();
        }

        @Override public void stop() {
            handle.stop();
        }

        @Override public boolean setRadarFrame(
                Bitmap bitmap, ArgosProtocol.FrameMeta meta) {
            if (bitmap == null || meta == null || !meta.present) {
                return false;
            }
            return handle.setMapFrame(toMapFrameData(bitmap, meta));
        }

        @Override public boolean setMapSequence(
                java.util.List<ArgosMapSequenceAssembler.Frame<Bitmap>>
                        frames) {
            if (frames == null || frames.isEmpty()) return false;
            java.util.List<ArgosTarja.MapFrameData> data =
                    new java.util.ArrayList<>();
            for (ArgosMapSequenceAssembler.Frame<Bitmap> frame
                    : frames) {
                if (frame.payload == null || frame.meta == null
                        || !frame.meta.present) {
                    return false;
                }
                data.add(toMapFrameData(frame.payload, frame.meta));
            }
            return handle.setMapSequence(data);
        }
    }
    /**
     * Sequencia animada: delega a apresentacao, que converte
     * cada frame e chama Handle.setMapSequence do core (pin
     * aguardando o merge dessa API; ver argos-core.pin). Posse
     * dos Bitmaps da sequencia passa ao core quando aceita.
     */
    static boolean setMapSequence(
            ArgosTarjaAdapter.Presentation presentation,
            java.util.List<ArgosMapSequenceAssembler.Frame<android.graphics.Bitmap>> frames) {
        return presentation != null
                && presentation.setMapSequence(frames);
    }

}
