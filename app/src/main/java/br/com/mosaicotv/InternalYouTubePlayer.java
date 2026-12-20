package br.com.mosaicotv;

import android.view.KeyEvent;
import android.view.View;

/**
 * Contrato do slot interno do botão YouTube: uma View filha extra da
 * grade do mosaico, que o L do Argos recolhe redimensionando a grade
 * sem recarregar. Oficial (leanback) e MeeTube embutido cumprem o
 * mesmo contrato; grade, Argos, teclas e lifecycle não sabem qual é.
 */
interface InternalYouTubePlayer {
    View view();
    void start();
    boolean canGoBack();
    void goBack();
    void close();

    /** Tecla entregue ao player antes do caminho normal; true se ele
     * consumiu (MeeTube traduz pro código da página dele). */
    default boolean dispatchKey(KeyEvent event) {
        return false;
    }
}
