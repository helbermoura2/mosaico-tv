package br.com.mosaicotv;

import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import org.junit.Test;

/**
 * Tela preta em ~5 min na quadra do MeeTube expandida do
 * mosaico de 4 (Helber, beta163): o host marcava
 * keepScreenOn só na superfície nativa do tile, que fica
 * INVISIBLE nas rotas do motor e da página — view invisível
 * não segura a tela acordada. Ao expandir, as irmãs são
 * liberadas e nenhuma view visível segurava a tela, então o
 * Fire Stick entrava no Ambient Mode/preto sem controle.
 * A view visível de cada player do MeeTube segura a tela,
 * como já faziam o player nativo (superfície visível) e o
 * embed Dailymotion (WebView visível).
 */
public class MeeTubeKeepScreenOnTest {

    private static String read(String path) throws Exception {
        File file = new File(path);
        if (!file.isFile()) {
            file = new File("app", path);
        }
        return new String(Files.readAllBytes(file.toPath()),
                StandardCharsets.UTF_8);
    }

    @Test
    public void engineViewKeepsScreenOn() throws Exception {
        String engine = read(
                "src/main/java/br/com/mosaicotv/"
                        + "MeeTubeEnginePlayer.java");
        assertTrue(engine.contains("view.setKeepScreenOn(true);"));
    }

    @Test
    public void embeddedPageViewKeepsScreenOn() throws Exception {
        String embedded = read(
                "src/main/java/br/com/mosaicotv/"
                        + "MeeTubeEmbeddedPlayer.java");
        assertTrue(embedded.contains("view.setKeepScreenOn(true);"));
    }
}
