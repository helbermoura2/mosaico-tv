package br.com.mosaicotv;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import org.junit.Test;

/**
 * Abertura em preto OLED puro, numa cor só (vídeo do Helber na
 * beta144): o logo animado era um VideoView com fundo cinza-azulado
 * gravado, retângulo claro sobre o preto, e o canal da prévia da
 * home vazava por trás antes de a abertura terminar.
 */
public class OpeningOledTest {

    private static String read(String path) throws Exception {
        File file = new File(path);
        if (!file.isFile()) {
            file = new File("app", path);
        }
        return new String(Files.readAllBytes(file.toPath()),
                StandardCharsets.UTF_8);
    }

    @Test
    public void openingIsNativeLogoOnPureBlack() throws Exception {
        String logo = read(
                "src/main/java/br/com/mosaicotv/MosaicLogo.java");
        assertFalse(logo.contains("VideoView"));
        assertFalse(logo.contains("logo_animado"));
        assertTrue(logo.contains("logo_dourado_transparente"));
        assertTrue(logo.contains("Color.BLACK"));
        String styles = read("src/main/res/values/styles.xml");
        assertTrue(styles.contains(
                "android:windowBackground\">#000000<"));
        assertFalse(styles.contains("#0A1021"));
    }

    @Test
    public void noChannelPlaysOrShowsDuringOpening() throws Exception {
        String main = read(
                "src/main/java/br/com/mosaicotv/MainActivity.java");
        assertTrue(main.contains("openingActive = state == null;"));
        assertTrue(main.contains(
                "if (!openingActive && hasResume"));
        assertTrue(main.contains(
                "if (hasResume && !openingActive)"));
        assertTrue(main.contains("openingActive = false;"));
    }
}
