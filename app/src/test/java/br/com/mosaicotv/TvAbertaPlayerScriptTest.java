package br.com.mosaicotv;

import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Beta170: player oficial preenche quadrante/tela cheia,
 * sem site/vitrine em volta. */
public class TvAbertaPlayerScriptTest {
    @Test public void promotesVideoOrIframeToFillWebView() {
        String script = TvAbertaPlayerScript.script(true);
        assertTrue(script.contains("querySelectorAll('video,iframe')"));
        assertTrue(script.contains("position:fixed!important"));
        assertTrue(script.contains("width:100vw!important"));
        assertTrue(script.contains("height:100vh!important"));
        assertTrue(script.contains("MutationObserver"));
        assertTrue(script.contains("m.play()"));
        assertTrue(script.contains("audible=true"));
    }

    @Test public void mutedTileStaysMuted() {
        assertTrue(TvAbertaPlayerScript.script(false)
                .contains("audible=false"));
    }
}
