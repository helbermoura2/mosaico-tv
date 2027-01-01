package br.com.mosaicotv;

import android.os.Bundle;
import android.view.ViewGroup;

/**
 * YouTube sem propaganda dentro do Mosaico (beta220): a
 * activity do TizenTube Cobalt v2.0.2 embutido no módulo
 * :cobalt (binário oficial pinado por SHA-256), aberta pelo
 * botão YouTube da home e pela emergência em tela cheia.
 * Sem APK separado, sem segundo ícone no launcher e sem
 * debuggable: quem declara esta activity é o manifest do
 * Mosaico, sem filtro de launcher e sem disputar links do
 * YouTube no aparelho. Fila, miniplayer e Voltar são os
 * nativos da interface YouTube TV + TizenTube. O L do Argos
 * entra por cima pela {@link CobaltLBridge}, na mesma fila
 * serial e no mesmo tempo do host.
 */
public final class CobaltYouTubeActivity
        extends dev.cobalt.app.MainActivity {

    public static final String EXTRA_VIDEO_ID =
            "br.com.mosaicotv.extra.COBALT_VIDEO_ID";

    @Override public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(
                android.view.WindowManager.LayoutParams
                        .FLAG_KEEP_SCREEN_ON);
    }

    @Override protected void onStart() {
        super.onStart();
        ViewGroup decor = (ViewGroup) getWindow().getDecorView();
        CobaltLBridge.cobaltStarted(decor);
    }

    @Override protected void onStop() {
        CobaltLBridge.cobaltStopped();
        super.onStop();
    }
}
