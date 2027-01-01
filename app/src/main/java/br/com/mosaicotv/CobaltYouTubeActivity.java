package br.com.mosaicotv;

import android.os.Bundle;
import android.view.KeyEvent;
import android.view.ViewGroup;
import android.widget.Toast;

/**
 * YouTube sem propaganda dentro do Mosaico (beta220): a
 * activity do TizenTube Cobalt v2.0.2 embutido no módulo
 * :cobalt (binário oficial pinado por SHA-256), aberta pelo
 * botão YouTube da home e pela emergência em tela cheia.
 * Sem APK separado, sem segundo ícone no launcher e sem
 * debuggable: quem declara esta activity é o manifest do
 * Mosaico, sem filtro de launcher e sem disputar links do
 * YouTube no aparelho. Fila, miniplayer e Voltar curto são os
 * nativos da interface YouTube TV + TizenTube; segurar o
 * Voltar é a saída garantida do Mosaico (beta224: na raiz a
 * interface do YouTube não fecha a activity e o Helber ficou
 * preso nela sem voltar para a home). O L do Argos
 * entra por cima pela {@link CobaltLBridge}, na mesma fila
 * serial e no mesmo tempo do host.
 */
public final class CobaltYouTubeActivity
        extends dev.cobalt.app.MainActivity {

    public static final String EXTRA_VIDEO_ID =
            "br.com.mosaicotv.extra.COBALT_VIDEO_ID";

    /** Voltar segurado já fechou: a soltura não vaza. */
    private boolean exitFired;

    @Override public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(
                android.view.WindowManager.LayoutParams
                        .FLAG_KEEP_SCREEN_ON);
        // Saída clara desde a entrada: sem este aviso, segurar
        // o Voltar é um gesto escondido e a raiz da interface
        // do YouTube continua parecendo beco sem saída.
        Toast.makeText(this,
                "Segure Voltar para voltar ao Mosaico",
                Toast.LENGTH_LONG).show();
    }

    /**
     * Voltar curto passa inteiro para a interface do Cobalt
     * (fila, miniplayer e histórico nativos intactos);
     * Voltar segurado fecha esta activity e devolve o
     * controle para o Mosaico, que pelo ciclo de vida volta
     * para a home, o mosaico ou Canais de onde o Cobalt foi
     * aberto. Nenhuma outra tecla é consumida aqui.
     */
    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getKeyCode() == KeyEvent.KEYCODE_BACK) {
            if (exitFired) return true;
            if (CobaltExitLogic.shouldExitOnLongBack(true,
                    event.getAction() == KeyEvent.ACTION_DOWN,
                    event.getRepeatCount(),
                    event.getDownTime(),
                    event.getEventTime())) {
                exitFired = true;
                finish();
                return true;
            }
        }
        return super.dispatchKeyEvent(event);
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
