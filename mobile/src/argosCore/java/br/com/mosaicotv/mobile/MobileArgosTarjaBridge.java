package br.com.mosaicotv.mobile;

import android.content.Context;
import android.view.View;
import top.monitorglobal.tv.Alert;
import top.monitorglobal.tv.ArgosBannerConfig;
import top.monitorglobal.tv.ArgosTarja;

/**
 * Bridge real (android-core presente): a tarja OFICIAL do Argos, a
 * mesma do Argos TV/celular e do Mosaico TV, sem redesenho. Chamada
 * direta tipada contra a fachada ArgosTarja — pin do core sem ela
 * quebra a compilação de propósito. Rotas: sismo no Brasil ->
 * ArgosTarja.brazil (a tarja SISMO NO BRASIL do Argos), demais sismos
 * e tsunami -> ArgosTarja.seismic (Breaking News M6+ incluído). Só a
 * faixa (mapSpace 0): no celular não há coluna de mapa oficial ainda,
 * então nada de área de mapa vazia.
 */
final class MobileArgosTarjaBridge {
    private MobileArgosTarjaBridge() {
    }

    static boolean available() {
        return true;
    }

    static MobileArgosPresentation create(Context context, MobileArgosEvent event,
                                          boolean replay) {
        if (context == null || event == null) return null;
        // Chuva/tempo/resumo não têm tarja oficial sísmica: a reserva
        // desenha o aviso, sem redesenhar a tarja pronta do Argos.
        if (!event.isSeismic()) return null;
        ArgosTarja.prepareLogo(context);
        Alert alert = toAlert(event);
        boolean brazil = !event.isTsunami()
                && (event.isBrazil() || ArgosTarja.isBrazilAlert(context, alert));
        ArgosBannerConfig config = new ArgosBannerConfig.Builder()
                .effectsMode(ArgosBannerConfig.EffectsMode.FULL)
                .mapSpace(0)
                .mapBelow(false)
                .weatherMapEnabled(false)
                .globalM6IntroEnabled(true)
                .cinemaModeEnabled(false)
                .brazilAlert(brazil)
                .build();
        ArgosTarja.Handle handle = brazil
                ? ArgosTarja.brazil(context, alert, false, replay, event.durationMs, config)
                : ArgosTarja.seismic(context, alert, false, replay, event.durationMs, config);
        return handle == null ? null : new CorePresentation(handle);
    }

    static Alert toAlert(MobileArgosEvent e) {
        Alert alert = new Alert(e.id, e.kind, e.version, e.title, e.detail,
                e.state.isEmpty() ? e.kind : e.state,
                e.issuedAtEpochMs, e.eventTimeEpochMs, e.eligible);
        alert.originTime = e.eventTimeEpochMs;
        alert.magnitude = e.magnitude;
        alert.depth = e.depthKm;
        alert.source = e.source;
        alert.countryCode = e.countryCode;
        alert.targetArea = e.targetArea;
        if (!e.targetArea.isEmpty()) alert.targetAreas.add(e.targetArea);
        alert.tsunamiSummary = e.tsunamiSummary;
        alert.populationSummary = e.populationSummary;
        alert.nearbySummary = e.nearbySummary;
        alert.feltSummary = e.feltSummary;
        alert.officialEventId = e.officialEventId;
        alert.aliases = new java.util.ArrayList<>(e.aliases);
        if (e.located()) {
            alert.originLatitude = e.latitude;
            alert.originLongitude = e.longitude;
        }
        return alert;
    }

    private static final class CorePresentation implements MobileArgosPresentation {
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

        @Override public void start(long uptimeMs) {
            handle.startPresentation(uptimeMs, handle.animated());
        }

        @Override public void setReveal(float progress) {
            handle.setReveal(progress);
        }

        @Override public void stop() {
            handle.stop();
        }
    }
}
