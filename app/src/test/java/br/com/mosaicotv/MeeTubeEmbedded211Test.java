package br.com.mosaicotv;

import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import org.junit.Test;

/**
 * MeeTube embutido volta a 2.1.1 da beta179 (beta197, pedido do
 * Helber: "Nao quer colocar a versao anterior que estava no mosaico
 * do meetube?" / "Vai"). O resto do app fica como na beta196.
 */
public class MeeTubeEmbedded211Test {

    @Test public void embeddedVersionIs211() throws Exception {
        String path = "meetube/assets-src/meetube/appinfo.json";
        File file = new File(path);
        if (!file.isFile()) {
            file = new File("..", path);
        }
        String json = new String(Files.readAllBytes(file.toPath()),
                StandardCharsets.UTF_8);
        assertTrue(json.contains("\"version\": \"2.1.1\""));
    }
}
