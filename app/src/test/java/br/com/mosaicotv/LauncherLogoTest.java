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
 * A home do Fire TV, para app fora da Appstore, mostra o ícone
 * quadrado embutido no APK com faixas cinzas nas laterais — não o
 * android:banner (esse é do leanback). Na beta143 o banner já era
 * o logo oficial e o ícone continuou o da primeira versão: era um
 * único PNG gigante em drawable-nodpi e o launcher ficou com o
 * cache antigo. O ícone agora é o conjunto padrão por densidade
 * gerado do logo oficial, com nome novo.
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
                "android:icon=\"@mipmap/ic_launcher_oficial\""));
        assertTrue(manifest.contains(
                "android:roundIcon=\"@mipmap/ic_launcher_oficial\""));
        assertFalse(manifest.contains(
                "android:icon=\"@drawable/logo_dourado\""));
        assertTrue(manifest.contains(
                "android.intent.category.LEANBACK_LAUNCHER"));
        assertFalse(manifest.contains("@drawable/tv_banner\""));
        // Banner tambem na activity leanback, para o launcher que
        // le banner; a home do Fire TV le o icone quadrado.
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

    @Test
    public void launcherIconsGeneratedPerDensityFromOfficialLogo()
            throws Exception {
        String gradle = read("build.gradle");
        assertTrue(gradle.contains("GenerateLauncherIconsTask"));
        assertTrue(gradle.contains(
                "src/main/res/drawable-nodpi/logo_dourado.png"));
        assertTrue(gradle.contains("'mipmap-mdpi'   : 48"));
        assertTrue(gradle.contains("'mipmap-hdpi'   : 72"));
        assertTrue(gradle.contains("'mipmap-xhdpi'  : 96"));
        assertTrue(gradle.contains("'mipmap-xxhdpi' : 144"));
        assertTrue(gradle.contains("'mipmap-xxxhdpi': 192"));
        assertTrue(gradle.contains("'mipmap-nodpi'  : 512"));
        assertTrue(gradle.contains("ic_launcher_oficial.png"));
    }
}
