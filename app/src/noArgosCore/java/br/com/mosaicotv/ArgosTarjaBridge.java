package br.com.mosaicotv;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;

/**
 * Stub sem o android-core: compilado quando o checkout pinado
 * external/Monitor-Global não está presente (clone sem
 * {@code sh tools/fetch-argos-core.sh}). O app compila e roda com a
 * tarja reserva da Fase 0 e NÃO anuncia o bit 4
 * CAPABILITY_OFFICIAL_TARJA, o bit 8 CAPABILITY_OFFICIAL_MAP nem
 * o bit 16 CAPABILITY_RADAR_FRAME —
 * capacidade anunciada é capacidade
 * entregue. O build oficial exige o core
 * (-PmosaicoRequireArgosCore=true) e nunca sai com este stub em
 * silêncio. Ver app/build.gradle (source set condicional) e
 * ArgosTarjaAdapter (mapeamento comum).
 */
final class ArgosTarjaBridge {
    private ArgosTarjaBridge() {
    }

    static boolean available() {
        return false;
    }

    /** Sem core não há logo oficial: nada é desenhado no lugar. */
    static boolean drawOfficialBrand(Context context, Canvas canvas,
                                     long elapsedMs, boolean animate,
                                     int alpha) {
        return false;
    }

    static ArgosTarjaAdapter.Presentation create(
            Context context, ArgosProtocol.Event event,
            boolean effectiveSqueeze) {
        if (ArgosTarjaAdapter.route(event) == ArgosTarjaAdapter.Route.FORECAST) { return null; } return null;
    }

    /** Sem core não há inset de radar: frame tardio é recusado. */
    static boolean setRadarFrame(
            ArgosTarjaAdapter.Presentation presentation, Bitmap bitmap,
            ArgosProtocol.FrameMeta meta) {
        return false;
    }
    /** Sem core nao ha inset animado: sequencia e recusada. */
    static boolean setMapSequence(
            ArgosTarjaAdapter.Presentation presentation,
            java.util.List<ArgosMapSequenceAssembler.Frame<Bitmap>> frames) {
        return false;
    }

}
