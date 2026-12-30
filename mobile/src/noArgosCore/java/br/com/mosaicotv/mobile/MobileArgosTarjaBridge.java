package br.com.mosaicotv.mobile;

import android.content.Context;

/**
 * Stub sem o android-core (clone sem {@code sh tools/fetch-argos-core.sh}):
 * o app compila e roda com a reserva MobileArgosOverlay e NÃO anuncia
 * a capacidade de tarja oficial ao Argos. O build oficial exige o
 * core (-PmosaicoRequireArgosCore=true) e nunca sai com este stub em
 * silêncio.
 */
final class MobileArgosTarjaBridge {
    private MobileArgosTarjaBridge() {
    }

    static boolean available() {
        return false;
    }

    static MobileArgosPresentation create(Context context, MobileArgosEvent event,
                                          boolean replay) {
        return null;
    }
}