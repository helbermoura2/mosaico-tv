package br.com.mosaicotv.mobile;

import android.view.View;

/**
 * Tarja oficial do Argos (android-core) atrás de uma interface comum,
 * para o MobileMainActivity não depender do core: com o core, o
 * MobileArgosTarjaBridge de src/argosCore embrulha o ArgosTarja.Handle;
 * sem ele, o stub de src/noArgosCore devolve null e a reserva
 * (MobileArgosOverlay) desenha sozinha.
 */
interface MobileArgosPresentation {
    /** View da tarja: proporção oficial 960 x totalVirtualHeight. */
    View view();

    float totalVirtualHeight();

    boolean animated();

    long entranceMs();

    /** Ancora a abertura no primeiro quadro visível. */
    void start(long uptimeMs);

    /** Wipe: 0 escondida, 1 revelada. */
    void setReveal(float progress);

    void stop();
}