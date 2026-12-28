package br.com.mosaicotv;

import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import org.junit.Test;

/**
 * Segurar OK numa sugestão do MeeTube embutido (Helber, beta145):
 * assistindo um vídeo, ele foi nas sugestões, segurou o OK para
 * salvar em Assistir mais tarde e o vídeo sugerido abriu na hora,
 * saindo do que ele assistia. Causa: com o player ocupado
 * (own.busy), tileUnder()/holdTile() devolviam null, então o
 * okFirst tratava o OK como imediato (yc='now') já no key-down,
 * sem esperar o HOLD de 400 ms. A sugestão focada da WatchPage
 * (zona related) agora é segurável igual ao tile da home: OK
 * curto abre no soltar, OK longo abre o menu do tile (Watch
 * later) sem trocar o vídeo atual.
 */
public class MeeTubeHoldOkTest {

    private static String appJs() throws Exception {
        String path = "meetube/assets-src/meetube/app.js";
        File file = new File(path);
        if (!file.isFile()) {
            file = new File("..", path);
        }
        return new String(Files.readAllBytes(file.toPath()),
                StandardCharsets.UTF_8);
    }

    @Test
    public void focusedSuggestionIsHoldableWhilePlaying()
            throws Exception {
        String js = appJs();
        // A WatchPage expõe a sugestão focada só na zona related,
        // sem painel/comentários abertos por cima.
        assertTrue(js.contains(
                "WatchPage.prototype.relatedTile=function(){"));
        assertTrue(js.contains("this.zone!=='related'"));
        assertTrue(js.contains(
                "OwnPlayer.prototype.relatedTile=function(){"));
        // holdTile enxerga a sugestão com o player ocupado, mas
        // nunca com o menu já aberto (OK no menu é imediato).
        assertTrue(js.contains(
                "return!ia.shown&&!asking()?own.relatedTile():null;"));
    }

    @Test
    public void holdOpensTileMenuWithoutLeavingCurrentVideo()
            throws Exception {
        String js = appJs();
        // HOLD na sugestão abre o mesmo menu do tile da home
        // (Save to Watch later), sem fila da tela de trás e sem
        // pintar o estado pressionado nela.
        assertTrue(js.contains(
                "openTileMenu(ia,f,{play:play,open:openPage});"));
        assertTrue(js.contains("if(c&&!own.busy){"));
    }

    @Test
    public void miniPlayerPlayReturnsToVideo() throws Exception {
        String js = appJs();
        // Beta197: staysPut engolia Play/Play-Pause do mini
        // (previewing=true) antes do comeBack do pressKey.
        assertTrue(js.contains(
                "if(own.miniId&&(b===a.PLAY||b===a.PLAY_PAUSE)){"));
    }
}
