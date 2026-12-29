package br.com.mosaicotv;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertTrue;

import io.yash.meetube.tv.NativeVideo;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import org.junit.Test;

/**
 * Beta209 (vídeo do Helber em 2026-12-29: mosaico 4 com
 * CNN Brasil, SIC Notícias, TN Argentina e CHV Noticias, e a
 * imagem do CHV em tela cheia translúcida sobre as quadras;
 * nas palavras dele, toda vez que trocava de canal aparecia
 * essa tela).
 *
 * Causa: a superfície do MeeTube guardava largura, altura e
 * margens explícitas da sintonia anterior; trocando de canal
 * com o contêiner ainda em tamanho de tela cheia, a geometria
 * ficava gravada em tela cheia dentro da quadra pequena, e
 * superfície de vídeo é camada separada atrás da janela, que
 * o clip dos ancestrais não contém. Segundo furo: nem toda
 * sintonia nova liberava a quadra inteira, e a página de
 * emergência antiga seguia viva sob o motor novo.
 *
 * Correção coberta aqui: geometria zerada em toda carga e
 * travada dentro do pai, liberação completa da quadra em
 * toda rota de nascimento, grade sem resíduo em tela cheia
 * e ponte SABR sem superfície desenhando.
 */
public class SurfaceLeakChannelChangeTest {

    private static String read(String path) throws Exception {
        File file = new File(path);
        if (!file.isFile()) {
            file = new File("app", path);
        }
        if (!file.isFile()) {
            file = new File("../", path);
        }
        return new String(Files.readAllBytes(file.toPath()),
                StandardCharsets.UTF_8);
    }

    private static String body(String source, String startMarker,
                               String endMarker) {
        int start = source.indexOf(startMarker);
        assertTrue("presente: " + startMarker, start >= 0);
        // O fim é procurado depois da assinatura inicial: quando
        // o marcador de fim é prefixo da própria assinatura
        // (ex.: "private void release" dentro de
        // "private void releaseEnginePlayer(...)"), procurar a
        // partir de start casava com a assinatura e o corpo
        // vinha vazio, mesmo com o método presente e correto.
        int end = source.indexOf(endMarker,
                start + startMarker.length());
        assertTrue("fim presente: " + endMarker, end > start);
        return source.substring(start, end);
    }

    /** Geometria de tela cheia nunca sobrevive a uma quadra. */
    @Test
    public void surfaceRectIsClampedInsideItsContainer() {
        // Gravado em tela cheia 1920x1080, quadra de 960x540.
        assertArrayEquals(new int[] {0, 0, 960, 540},
                NativeVideo.clampSurfaceRect(
                        0, 0, 1920, 1080, 960, 540));
        // Margem velha empurrando para fora da quadra.
        assertArrayEquals(new int[] {900, 500, 60, 40},
                NativeVideo.clampSurfaceRect(
                        900, 500, 960, 540, 960, 540));
        // Margem negativa e tamanho maior que a caixa.
        assertArrayEquals(new int[] {0, 0, 960, 540},
                NativeVideo.clampSurfaceRect(
                        -480, -270, 1920, 1080, 960, 540));
        // Caixa ainda sem layout: nada desenhado fora.
        assertArrayEquals(new int[] {0, 0, 0, 0},
                NativeVideo.clampSurfaceRect(
                        0, 0, 1920, 1080, 0, 0));
        // Retângulo já certo passa intacto (fullscreen legítimo).
        assertArrayEquals(new int[] {0, 0, 1920, 1080},
                NativeVideo.clampSurfaceRect(
                        0, 0, 1920, 1080, 1920, 1080));
        // Letterbox centrado dentro da quadra passa intacto.
        assertArrayEquals(new int[] {0, 90, 960, 360},
                NativeVideo.clampSurfaceRect(
                        0, 90, 960, 360, 960, 540));
    }

    @Test
    public void everyLoadResetsAndClampsSurfaceGeometry()
            throws Exception {
        String nativeVideo = read(
                "meetube/src/main/java/io/yash/meetube/tv/"
                        + "NativeVideo.java");
        String begin = body(nativeVideo,
                "private void begin(String json, boolean host)",
                "hls = false;");
        assertTrue("carga nova zera a geometria anterior",
                begin.contains("resetSurfaceGeometry();"));
        assertTrue("carga da página também reposiciona",
                begin.contains("place();"));
        String place = body(nativeVideo,
                "private void place()",
                "private void tell()");
        assertTrue("largura zero volta a acompanhar o pai",
                place.contains("resetSurfaceGeometry();"));
        assertTrue("retângulo travado dentro do pai",
                place.contains("clampSurfaceRect(left, top, w, h,"));
        assertTrue("ponte suprimida nunca desenha",
                place.contains("if (surfaceSuppressed)"));
        assertTrue("anexar recalcula a geometria",
                nativeVideo.contains("addOnAttachStateChangeListener"));
        String destroy = body(nativeVideo,
                "public synchronized void destroy()",
                "private synchronized void build()");
        int hide = destroy.indexOf(
                "surface.setVisibility(View.GONE);");
        int remove = destroy.indexOf("parent.removeView(back);");
        assertTrue("esconde antes de remover no destroy",
                hide >= 0 && remove > hide);
    }

    @Test
    public void everyTileBirthReleasesTheWholeTile()
            throws Exception {
        String main = read(
                "src/main/java/br/com/mosaicotv/MainActivity.java");

        String engine = body(main,
                "private void startEngineTile(Tile tile",
                "private int mosaicPageCount(Tile tile)");
        assertTrue("motor libera a quadra inteira",
                engine.contains("releasePlayer(tile);"));
        assertTrue("reuso do motor libera página e oficial",
                engine.contains("releasePagePlayer(tile);")
                        && engine.contains(
                                "releaseOfficialPagePlayer(tile);"));

        String page = body(main,
                "private void startPageTile(Tile tile",
                "private void onPageTileFailed(Tile tile,");
        assertTrue("página libera a quadra inteira",
                page.contains("releasePlayer(tile);"));

        String official = body(main,
                "private void startOfficialPageTile(Tile tile,",
                "private void startDailymotionPlayer(Tile tile,");
        assertTrue("oficial libera a quadra inteira",
                official.contains("releasePlayer(tile);"));

        String embed = body(main,
                "private void startDailymotionPlayer(Tile tile,",
                "private boolean startNativeFallbackPlayer(Tile tile,");
        assertTrue("embed libera página e oficial também",
                embed.contains("releasePagePlayer(tile);")
                        && embed.contains(
                                "releaseOfficialPagePlayer(tile);"));

        String exo = body(main,
                "private void startExoPlayer(Tile tile)",
                "private void applyDecodeCap(Tile tile)");
        assertTrue("nativo libera a quadra inteira",
                exo.contains("releasePlayer(tile);"));

        String release = body(main,
                "private void releasePlayer(Tile tile)",
                "private void updateSubtitle()");
        for (String kind : new String[] {
                "releaseYouTubePlayer(tile);",
                "releaseEnginePlayer(tile);",
                "releasePagePlayer(tile);",
                "releaseOfficialPagePlayer(tile);",
                "releaseNativePlayer(tile);"}) {
            assertTrue("release completo fecha " + kind,
                    release.contains(kind));
        }
    }

    @Test
    public void pendingBrowserPageNotAdoptedIsClosed()
            throws Exception {
        String main = read(
                "src/main/java/br/com/mosaicotv/MainActivity.java");
        String tune = body(main,
                "private void tuneInternationalNews(Tile tile, "
                        + "NewsCatalog.Entry entry, boolean fromFavorites,",
                "private void applyUnifiedOrderToCollections(");
        // Contagem literal, sem regex: split() trata o texto
        // como expressão regular e "close();" virava grupo
        // vazio, contando zero mesmo com os fechamentos
        // presentes no código.
        int closes = 0;
        for (int at = tune.indexOf(
                        "pendingBrowserPage.close();");
                at >= 0;
                at = tune.indexOf(
                        "pendingBrowserPage.close();", at + 1)) {
            closes++;
        }
        assertTrue("prévia não adotada fecha em toda rota ("
                + closes + " fechamentos)", closes >= 3);
    }

    @Test
    public void gridZeroesStrangerAndHiddenChildren()
            throws Exception {
        String main = read(
                "src/main/java/br/com/mosaicotv/MainActivity.java");
        String grid = body(main,
                "private final class MosaicGrid extends FrameLayout",
                "private void chooseMode()");
        assertTrue("grade reconhece só quadra exibida",
                grid.contains("isGridTileChild(child)"));
        assertTrue("filho estranho escondido e zerado",
                grid.contains("child.layout(0, 0, 0, 0);")
                        && grid.contains(
                                "child.setVisibility(View.GONE);"));
        String restore = body(main,
                "private void restoreTilesToMosaicGrid()",
                "private void destroyMeeTube()");
        assertTrue("restauração força layout novo",
                restore.contains("mosaicGrid.requestLayout();"));
        assertTrue("ordem declarada pelo índice da quadra",
                restore.contains("Math.min(tile.index,"));
    }

    @Test
    public void sabrBridgeSurfaceIsSuppressed()
            throws Exception {
        String view = read(
                "meetube/src/main/java/io/yash/meetube/tv/"
                        + "MeeTubeView.java");
        String bridge = body(view,
                "public void setBridgeMode(boolean bridge)",
                "public boolean bridgeMode()");
        assertTrue("ponte suprime a superfície de vídeo",
                bridge.contains("setSurfaceSuppressed(true)"));
    }

    @Test
    public void closingPlayersHidesBeforeRemoving()
            throws Exception {
        String main = read(
                "src/main/java/br/com/mosaicotv/MainActivity.java");
        for (String marker : new String[] {
                "private void releaseEnginePlayer(Tile tile)",
                "private void releasePagePlayer(Tile tile)"}) {
            String release = body(main, marker,
                    "private void release");
            int hide = release.indexOf(
                    "view.setVisibility(View.GONE);");
            int remove = release.indexOf(
                    "parent.removeView(view);");
            assertTrue(marker + " esconde antes de remover",
                    hide >= 0 && remove > hide);
        }
    }
}
