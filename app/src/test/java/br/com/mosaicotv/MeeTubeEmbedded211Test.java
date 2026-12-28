package br.com.mosaicotv;

import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import org.junit.Test;

/**
 * MeeTube tirado e recolocado limpo: 2.1.6 standard (beta199,
 * pedido do Helber: "tira ele e coloca de novo"), com botoes
 * Assistir proximo/Colocar na fila e miniplayer voltando no Play.
 */
public class MeeTubeEmbedded211Test {

    @Test public void embeddedVersionIs216CleanWithQueueAndMiniReturn() throws Exception {
        String path = "meetube/assets-src/meetube/appinfo.json";
        File file = new File(path);
        if (!file.isFile()) {
            file = new File("..", path);
        }
        String json = new String(Files.readAllBytes(file.toPath()),
                StandardCharsets.UTF_8);
        assertTrue(json.contains("\"version\": \"2.1.6\""));
    }

    @Test public void queueButtonsAndMiniReturnPatched() throws Exception {
        String path = "meetube/assets-src/meetube/app.js";
        File file = new File(path);
        if (!file.isFile()) {
            file = new File("..", path);
        }
        String js = new String(Files.readAllBytes(file.toPath()),
                StandardCharsets.UTF_8);
        assertTrue(js.contains("label:'Assistir próximo'"));
        assertTrue(js.contains("label:'Colocar na fila'"));
        assertTrue(js.contains(
                "if(own.miniId&&(b===a.PLAY||b===a.PLAY_PAUSE))"));
    }
}
