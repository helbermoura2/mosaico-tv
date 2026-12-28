package br.com.mosaicotv;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import org.junit.Test;

/** Beta192 (foto T13 so artwork): badge cobria texto/pagina e
 * refresh vencido mascarava o freio, loop artwork eterno. */
public class MeeTubeArtworkLoopTest {
    private static String main() throws Exception {
        File f = new File("src/main/java/br/com/mosaicotv/MainActivity.java");
        if (!f.isFile()) f = new File("app", f.getPath());
        return new String(Files.readAllBytes(f.toPath()),
                StandardCharsets.UTF_8);
    }

    @Test public void artworkNeverCoversStatusText() throws Exception {
        assertTrue(main().contains("tile.center.bringToFront();"));
    }

    @Test public void refreshOnlyDoesNotMaskBotBrake() throws Exception {
        String s = main();
        assertTrue(s.contains("MeeTubeStreamResolver.authenticated() ? 0"));
        assertFalse(s.contains("MeeTubeStreamResolver.authAvailable() ? 0"));
    }
}
