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
 * sismo/tsunami/regional com Alert montado dos campos do SHOW_EVENT;
 * entrance sobre conteúdo do host para civil severo/extremo, chuva e
 * storm (entrada oficial já no core; conteúdo dessas categorias ainda
 * mora no Argos TV — ver ArgosTarjaAdapter). Config só-tarja:
 * mapSpace 0 (mapa rico é fase seguinte), efeitos FULL, acento
 * original do Argos; o core não lê Prefs de ninguém.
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
            Context context, ArgosProtocol.Event event, View hostContent) {
        ArgosTarja.prepareLogo(context);
        ArgosBannerConfig config = new ArgosBannerConfig.Builder()
                .effectsMode(ArgosBannerConfig.EffectsMode.FULL)
                .mapSpace(0)
                .mapBelow(false)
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
                handle = entrance(context, ArgosTarja.Category.CIVIL_SEVERE,
                        event, hostContent, config);
                break;
            case ENTRANCE_CIVIL_EXTREME:
                handle = entrance(context, ArgosTarja.Category.CIVIL_EXTREME,
                        event, hostContent, config);
                break;
            case ENTRANCE_RAIN:
                handle = entrance(context, ArgosTarja.Category.RAIN,
                        event, hostContent, config);
                break;
            case ENTRANCE_STORM:
                // Storm/granizo usa a categoria de efeitos VOICE no
                // Argos TV; o headline (título do evento) escolhe a
                // variante granizo/potencial severo da entrada.
                handle = entrance(context, ArgosTarja.Category.VOICE,
                        event, hostContent, config);
                break;
            default:
                return null;
        }
        return handle == null ? null : new CorePresentation(handle);
    }

    private static ArgosTarja.Handle entrance(
            Context context, ArgosTarja.Category category,
            ArgosProtocol.Event event, View hostContent,
            ArgosBannerConfig config) {
        return ArgosTarja.entrance(context, category,
                ArgosTarjaAdapter.entranceHeadline(event),
                ArgosTarjaAdapter.entranceStatus(event),
                hostContent, event.durationMs, event.replay, event.demo,
                config);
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
