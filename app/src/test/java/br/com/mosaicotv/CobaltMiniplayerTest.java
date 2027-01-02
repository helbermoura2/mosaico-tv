package br.com.mosaicotv;

import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class CobaltMiniplayerTest {
    @Test
    public void scriptInsertsFocusableIconBeforeLikeButton() {
        String script = CobaltMiniplayer.script();
        assertTrue(script.contains("mosaico-miniplayer"));
        assertTrue(script.contains("insertBefore(btn,a)"));
        assertTrue(script.contains("btn.tabIndex=0"));
        assertTrue(script.contains("'Miniplayer'"));         assertTrue(script.contains("location.hash"));         assertTrue(script.contains("route.indexOf('/watch')"));
    }

    @Test
    public void scriptWiresFireRemoteFocusAndActivation() {
        String script = CobaltMiniplayer.script();
        assertTrue(script.contains("ArrowLeft"));
        assertTrue(script.contains("ArrowRight"));
        assertTrue(script.contains("btn.focus()"));
        assertTrue(script.contains("window.history.back()"));
    }
}
