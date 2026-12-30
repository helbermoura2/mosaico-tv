package br.com.mosaicotv.mobile;

import android.content.Context;
import android.view.View;
import br.com.mosaicotv.TvArgosBridge;

/**
 * Tarja oficial do Argos no mobile (beta14): delega para a
 * TvArgosBridge, que compila os mesmos arquivos-fonte da TV
 * (ArgosTarjaAdapter + ArgosTarjaBridge condicional ao
 * android-core pinado). Sem core, available() é false e a
 * reserva desenha; o build oficial exige o core
 * (-PmosaicoRequireArgosCore=true). A rota é a do adapter da TV
 * para TODAS as categorias, não só sismo/tsunami.
 */
final class MobileArgosTarjaBridge {
    private MobileArgosTarjaBridge() {
    }

    static boolean available() {
        return TvArgosBridge.officialAvailable();
    }

    static MobileArgosPresentation create(Context context,
                                          MobileArgosEvent event,
                                          boolean replay) {
        if (context == null || event == null) return null;
        TvArgosBridge.TvEvent tv = TvArgosBridge.parse(
                MobileArgosProtocol.tvFields(event));
        if (tv == null) return null;
        TvArgosBridge.Presentation inner =
                TvArgosBridge.createPresentation(context, tv, false);
        return inner == null ? null : new CorePresentation(inner);
    }

    private static final class CorePresentation
            implements MobileArgosPresentation {
        private final TvArgosBridge.Presentation inner;

        CorePresentation(TvArgosBridge.Presentation inner) {
            this.inner = inner;
        }

        @Override public View view() {
            return inner.view();
        }

        @Override public float totalVirtualHeight() {
            return inner.totalVirtualHeight();
        }

        @Override public boolean animated() {
            return inner.animated();
        }

        @Override public long entranceMs() {
            return inner.entranceMs();
        }

        @Override public void start(long uptimeMs) {
            inner.start(uptimeMs);
        }

        @Override public void setReveal(float progress) {
            inner.setReveal(progress);
        }

        @Override public void stop() {
            inner.stop();
        }
    }
}
