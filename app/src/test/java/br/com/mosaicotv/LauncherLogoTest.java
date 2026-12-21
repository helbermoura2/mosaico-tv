package br.com.mosaicotv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Base64;
import org.junit.Test;

/**
 * A home do Fire TV mostra o android:banner, não o ícone: o banner
 * antigo era um vetor de blocos planos da primeira versão e o logo
 * oficial dourado nunca aparecia lá.
 */
public class LauncherLogoTest {

    private static String read(String path) throws Exception {
        File file = new File(path);
        if (!file.isFile()) {
            file = new File("app", path);
        }
        return new String(Files.readAllBytes(file.toPath()),
                StandardCharsets.UTF_8);
    }

    @Test
    public void bannerAndIconUseOfficialGoldenLogo() throws Exception {
        String manifest = read("src/main/AndroidManifest.xml");
        assertTrue(manifest.contains(
                "android:banner=\"@drawable/tv_banner_oficial\""));
        assertTrue(manifest.contains(
                "android:icon=\"@drawable/logo_dourado\""));
        assertTrue(manifest.contains(
                "android:roundIcon=\"@drawable/logo_dourado\""));
        assertTrue(manifest.contains(
                "android.intent.category.LEANBACK_LAUNCHER"));
        assertFalse(manifest.contains("@drawable/tv_banner\""));
        // Banner tambem na activity leanback: o launcher do Fire TV
        // le o card dela; sem banner raster ele cai para o icone
        // quadrado antigo centralizado com faixas cinzas nas laterais.
        assertEquals(2, manifest.split(
                "android:banner=\"@drawable/tv_banner_oficial\"",
                -1).length - 1);
    }

    @Test
    public void bannerSourceIs1280x720Png() throws Exception {
        String b64 = read("banner-src/tv_banner_oficial.png.b64")
                .replaceAll("\\s", "");
        byte[] png = Base64.getDecoder().decode(b64);
        assertEquals((byte) 0x89, png[0]);
        assertEquals((byte) 'P', png[1]);
        assertEquals((byte) 'N', png[2]);
        assertEquals((byte) 'G', png[3]);
        int width = ((png[16] & 0xff) << 24) | ((png[17] & 0xff) << 16)
                | ((png[18] & 0xff) << 8) | (png[19] & 0xff);
        int height = ((png[20] & 0xff) << 24) | ((png[21] & 0xff) << 16)
                | ((png[22] & 0xff) << 8) | (png[23] & 0xff);
        assertEquals(1280, width);
        assertEquals(720, height);
    }
}
