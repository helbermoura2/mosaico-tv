package br.com.mosaicotv;

import android.content.Context;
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
 * Chamada direta e tipada, sem reflexão: seismic/regional para
 * sismo/tsunami/regional e civil/rain/storm para Defesa Civil, chuva
 * forte e storm — tudo tarja pronta do core, com as mesmas
 * informações do overlay do Argos, nada redesenhado pelo host.
 * Fase 3: rota sísmica em L efetivo com dado real de mapa reserva
 * mapSpace 254 com a factory oficial do core
 * (ArgosBannerConfig.defaultMapHostFactory(), o mesmo MapInset do
 * overlay) ancorada na borda da coluna (mapRightEdge); todo o resto
 * — civil/chuva/storm e tarja sobreposta — continua mapSpace 0.
 * Efeitos FULL, acento original do Argos; o core não lê Prefs de
 * ninguém e o volume do canal não abaixa (sem ducking).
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
        ArgosBannerConfig.Builder builder = new ArgosBannerConfig.Builder()
                .effectsMode(ArgosBannerConfig.EffectsMode.FULL)
                .mapSpace(officialMap
                        ? ArgosTarjaAdapter.MAP_SPACE : 0)
                .mapBelow(false);
        if (officialMap) {
            builder.mapHostFactory(
                    ArgosBannerConfig.defaultMapHostFactory())
                    .mapRightEdge(ArgosTarjaAdapter.MAP_RIGHT_EDGE);
        }
        ArgosBannerConfig config = builder
                .globalM6IntroEnabled(true)
                .cinemaModeEnabled(false)
                .brazilAlert(ArgosTarjaAdapter.isBrazil(event))
                .build();
        ArgosTarja.Handle handle;
        switch (ArgosTarjaAdapter.route(event)) {
            case SEISMIC:
                handle = ArgosTarja.seismic(context,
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
                        event.durationMs, config);
                break;
            }
            case ENTRANCE_RAIN: {
                ArgosTarjaAdapter.RainData data =
                        ArgosTarjaAdapter.rainData(event);
                handle = ArgosTarja.rain(context,
                        new ArgosTarja.RainData(data.state, data.level,
                                data.title, data.stopText, data.durationText,
                                data.rateMmH, data.amountMm,
                                data.forecastRateMmH, data.atEpochMs,
                                data.expiresEpochMs, data.arrivalMinutes,
                                data.endMinutes, data.durationMinutes,
                                data.rain),
                        event.durationMs, config);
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
                        event.durationMs, config);
                break;
            }
            default:
                return null;
        }
        return handle == null ? null : new CorePresentation(handle);
    }

    /** AlertData (mapeamento puro/testável) -> Alert do core. */
    private static Alert toAlert(ArgosTarjaAdapter.AlertData data) {
        Alert alert = new Alert(data.id, data.kind, "", data.title,
                data.detail, data.state, data.issuedAtEpochMs,
                data.eventTimeEpochMs, true);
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
    }
}
