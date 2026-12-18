package br.com.mosaicotv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Base64;
import org.junit.Test;

/**
 * Fonte das bandeiras: app/flags-src/<iso>.png.b64 (texto versionavel;
 * PNG binario nao atravessa o push pelo conector). A tarefa Gradle
 * decodeFlagAssets gera assets/flags/<iso>.png, que o CountryFlag do
 * core abre; sem asset ele devolve null e a tarja fica sem bandeira.
 * Este teste trava a fonte: contagem e PNG valido 128x96.
 */
public class FlagAssetsTest {
    @Test
    public void flagSourcesAreCompleteValidPngs() throws Exception {
        File dir = new File("flags-src");
        File[] sources = dir.listFiles(
                (d, name) -> name.endsWith(".png.b64"));
        assertTrue("flags-src presente", sources != null);
        assertTrue(">= 250 bandeiras: " + sources.length,
                sources.length >= 250);
        for (String iso : new String[] {"br", "id", "us", "jp"}) {
            File f = new File(dir, iso + ".png.b64");
            assertTrue(iso + " presente", f.isFile());
            String text = new String(Files.readAllBytes(f.toPath()),
                    StandardCharsets.UTF_8).replaceAll("\\s", "");
            byte[] png = Base64.getDecoder().decode(text);
            assertEquals(iso + " magic PNG", (byte) 0x89, png[0]);
            assertEquals(iso + " magic P", (byte) 'P', png[1]);
            int width = ((png[16] & 0xff) << 24) | ((png[17] & 0xff) << 16)
                    | ((png[18] & 0xff) << 8) | (png[19] & 0xff);
            int height = ((png[20] & 0xff) << 24) | ((png[21] & 0xff) << 16)
                    | ((png[22] & 0xff) << 8) | (png[23] & 0xff);
            assertEquals(iso + " largura", 128, width);
            assertEquals(iso + " altura", 96, height);
        }
    }
}
