package br.com.mosaicotv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.view.KeyEvent;
import android.view.View;

import androidx.media3.common.VideoSize;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.annotation.Config;

/**
 * Regressão da foto do Helber na TV (2026-12-15 18:22): mosaico de
 * 4 quadrantes com o L do Argos ativo (alerta severo real), o
 * quadrante 3 (CNN Brasil, inferior esquerdo, com selo Áudio)
 * duplicava a imagem lado a lado dentro do quadrante — duas metades
 * com as tarjas VIVO/CNN repetidas — e os outros quadrantes estavam
 * normais.
 *
 * Causa provável: não há TextureView nem matriz no caminho; cada
 * tile é um SurfaceView e o recolhimento para o L redimensionava a
 * grade (e as 4 superfícies) a cada frame dos 600 ms, com o
 * quadrante caindo em largura ímpar (743 px na beta90; 725 px na
 * geometria da beta91 em 1080p). Buffer da superfície acompanhando
 * a view + largura ímpar é o caminho de crop/transform velho e
 * tiling no compositor/HWC da TV; o tile com áudio é o único com a
 * faixa de áudio ativa (os outros têm TRACK_TYPE_AUDIO
 * desabilitado), mas a geometria é igual para todos — quem quebra é
 * a superfície daquele stream.
 *
 * Correção coberta aqui: medida da superfície sempre par, buffer
 * fixo no tamanho do stream (setFixedSize, sem resize junto com a
 * view) e grau da grade em passos de 1/4 no mosaico, para a grade
 * mudar de tamanho no máximo 4 vezes por entrada/saída do L.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, qualifiers = "w1920dp-h1080dp-land-mdpi")
public class MosaicSurfaceGeometryTest {

    @Test public void mosaicHasNoHeaderLogoOrButtons() {
        assertFalse(MainActivity.mosaicHeaderVisible(true, false));
        assertFalse(MainActivity.mosaicHeaderVisible(true, true));
        assertFalse(MainActivity.mosaicHeaderVisible(false, true));
        assertTrue(MainActivity.mosaicHeaderVisible(false, false));
    }

    @Test public void evenPixelsFloorsToEven() {
        assertEquals(742, MainActivity.evenPixels(743));
        assertEquals(724, MainActivity.evenPixels(725));
        assertEquals(1920, MainActivity.evenPixels(1920));
        assertEquals(2, MainActivity.evenPixels(1));
        assertEquals(0, MainActivity.evenPixels(0));
    }

    @Test public void mosaicSqueezeMovesInQuarterSteps() {
        assertEquals(0f, MainActivity.mosaicSqueezeStep(0f), 0f);
        assertEquals(0f, MainActivity.mosaicSqueezeStep(0.1f), 0f);
        assertEquals(0.25f, MainActivity.mosaicSqueezeStep(0.2f), 0f);
        assertEquals(0.5f, MainActivity.mosaicSqueezeStep(0.5f), 0f);
        assertEquals(0.75f, MainActivity.mosaicSqueezeStep(0.8f), 0f);
        assertEquals(1f, MainActivity.mosaicSqueezeStep(1f), 0f);
        // Fora da faixa, preso nas pontas (entrada/saída do L).
        assertEquals(0f, MainActivity.mosaicSqueezeStep(-0.3f), 0f);
        assertEquals(1f, MainActivity.mosaicSqueezeStep(1.3f), 0f);
    }

    /**
     * O quadrante recolhido da beta91 em 1080p: grade 1472x828,
     * quadrante 730x408, e um stream 16:9 media 725x408 (largura
     * ímpar, a do bug). A superfície tem que medir par, caber no
     * quadrante e manter a proporção do stream.
     */
    @Test public void squeezedQuadrantSurfaceMeasuresEven() {
        Activity activity = Robolectric.buildActivity(Activity.class).get();
        MainActivity.VideoSurface surface = new MainActivity.VideoSurface(activity);
        surface.setVideoSize(new VideoSize(1920, 1080));
        surface.measure(
                View.MeasureSpec.makeMeasureSpec(730, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(408, View.MeasureSpec.EXACTLY));
        assertEquals("largura par", 0, surface.getMeasuredWidth() % 2);
        assertEquals("altura par", 0, surface.getMeasuredHeight() % 2);
        assertTrue("cabe no quadrante",
                surface.getMeasuredWidth() <= 730
                        && surface.getMeasuredHeight() <= 408);
        float ratio = surface.getMeasuredWidth()
                / (float) surface.getMeasuredHeight();
        assertEquals("proporção 16:9 preservada", 16f / 9f, ratio, 0.01f);
    }

    /** Quadrante da beta90 (743x426) com stream 16:9: idem, par. */
    @Test public void beta90QuadrantSurfaceMeasuresEven() {
        Activity activity = Robolectric.buildActivity(Activity.class).get();
        MainActivity.VideoSurface surface = new MainActivity.VideoSurface(activity);
        surface.setVideoSize(new VideoSize(1920, 1080));
        surface.measure(
                View.MeasureSpec.makeMeasureSpec(743, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(426, View.MeasureSpec.EXACTLY));
        assertEquals("largura par", 0, surface.getMeasuredWidth() % 2);
        assertEquals("altura par", 0, surface.getMeasuredHeight() % 2);
        assertTrue("cabe no quadrante",
                surface.getMeasuredWidth() <= 743
                        && surface.getMeasuredHeight() <= 426);
    }

    /**
     * Saída do L no mosaico de 4 (Helber, 2026-12-16): lags ao
     * voltar ao normal. O progresso da saída anda nos mesmos
     * passos de 1/4 da geometria — no máximo 5 aplicações de
     * fração nos 600 ms, sem redesenhar o painel a cada frame
     * com os 4 vídeos expandindo.
     */
    @Test public void argosExitMovesInQuarterSteps() {
        assertEquals(0f, MainActivity.argosExitStep(0f), 0f);
        assertEquals(0f, MainActivity.argosExitStep(0.1f), 0f);
        assertEquals(0.25f, MainActivity.argosExitStep(0.2f), 0f);
        assertEquals(0.5f, MainActivity.argosExitStep(0.5f), 0f);
        assertEquals(0.75f, MainActivity.argosExitStep(0.8f), 0f);
        assertEquals(1f, MainActivity.argosExitStep(1f), 0f);
        assertEquals(0f, MainActivity.argosExitStep(-0.3f), 0f);
        assertEquals(1f, MainActivity.argosExitStep(1.3f), 0f);
        // Amostragem de 60 fps: só 5 valores distintos em 600 ms.
        java.util.Set<Float> steps = new java.util.HashSet<>();
        for (int frame = 0; frame <= 36; frame++) {
            steps.add(MainActivity.argosExitStep(frame / 36f));
        }
        assertEquals(5, steps.size());
    }

    /**
     * O L é incorporado e não consome o controle (Helber,
     * 2026-12-20): a fração da superfície vai de tela cheia ao
     * retângulo recolhido, e controles/home/Canais cabem nela
     * enquanto OK/Voltar comandam a tela de baixo. Não há mais
     * trava de tecla do Argos para testar — a regressão é a
     * geometria que mantém aviso e controle visíveis juntos.
     */
    @Test public void argosSurfaceFractionFitsControlsBesideTheL() {
        assertEquals(1f, MainActivity.argosSurfaceFraction(0f, 0.77f), 0f);
        assertEquals(0.77f, MainActivity.argosSurfaceFraction(1f, 0.77f), 0.0001f);
        assertEquals(0.885f, MainActivity.argosSurfaceFraction(0.5f, 0.77f), 0.0001f);
        assertEquals(1f, MainActivity.argosSurfaceFraction(-1f, 0.77f), 0f);
        assertEquals(0.77f, MainActivity.argosSurfaceFraction(2f, 0.77f), 0.0001f);
        assertEquals(0f, MainActivity.argosSurfaceFraction(1f, -1f), 0f);
        assertEquals(1f, MainActivity.argosSurfaceFraction(1f, 2f), 0f);
    }

    /**
     * Todos os layouts (2, 3, 4 e variantes) particionam a grade
     * 12x12 sem sobreposição e sem buraco: a geometria dos tiles
     * em si estava certa; o lascado vinha da superfície vazando
     * do tile no formato Preencher (teste abaixo).
     */
    /** Prints 2026-12-25: foco 3->4 travado, 4->3 errado no
     * mosaico de 4. Vizinhos da grade 2x2 são determinísticos. */
    @Test public void fourTileFocusNeighborsAreDeterministic() {
        MosaicLayout four = MosaicLayout.FOUR;
        assertEquals(3, four.neighbor(2, false, true));
        assertEquals(2, four.neighbor(3, false, false));
        assertEquals(1, four.neighbor(0, false, true));
        assertEquals(2, four.neighbor(0, true, true));
        assertEquals(3, four.neighbor(1, true, true));
        assertEquals(1, four.neighbor(3, true, false));
    }

    /**
     * Beta217 (Helber, foto do Mosaico Mobile com 4 quadras
     * grudadas, 2026-12-30: "Na tv nao pode ser assim, um grudado
     * no outro?"): na TV as quadras também ficam grudadas, sem
     * respiro entre elas e sem margem externa. Em todo layout
     * 2/3/4 (e variantes de tamanhos diferentes), em 1080p e 4K,
     * a borda compartilhada é idêntica dos dois lados, as bordas
     * externas são 0 e o tamanho cheio, e a soma das áreas cobre
     * a grade inteira sem buraco nem sobreposição.
     */
    @Test public void tilesAreGluedEdgeToEdgeInEveryLayout() {
        int[][] screens = {{1920, 1080}, {3840, 2160}, {1472, 828}};
        for (int[] screen : screens) {
            for (MosaicLayout layout : MosaicLayout.values()) {
                long area = 0;
                for (int tile = 0; tile < layout.count; tile++) {
                    int left = MainActivity.mosaicEdgePixels(
                            layout.edge(tile, 0), screen[0]);
                    int top = MainActivity.mosaicEdgePixels(
                            layout.edge(tile, 1), screen[1]);
                    int right = MainActivity.mosaicEdgePixels(
                            layout.edge(tile, 2), screen[0]);
                    int bottom = MainActivity.mosaicEdgePixels(
                            layout.edge(tile, 3), screen[1]);
                    String where = layout.name() + " tile " + tile
                            + " em " + screen[0] + "x" + screen[1];
                    if (layout.edge(tile, 0) == 0)
                        assertEquals(where + ": encosta na esquerda",
                                0, left);
                    if (layout.edge(tile, 1) == 0)
                        assertEquals(where + ": encosta no topo", 0, top);
                    if (layout.edge(tile, 2) == MosaicLayout.UNITS)
                        assertEquals(where + ": encosta na direita",
                                screen[0], right);
                    if (layout.edge(tile, 3) == MosaicLayout.UNITS)
                        assertEquals(where + ": encosta embaixo",
                                screen[1], bottom);
                    area += (long) (right - left) * (bottom - top);
                    for (int other = 0; other < layout.count; other++) {
                        if (other == tile) continue;
                        // Vizinho à direita encosta sem respiro.
                        if (layout.edge(other, 0) == layout.edge(tile, 2)
                                && layout.edge(other, 1) < layout.edge(tile, 3)
                                && layout.edge(other, 3) > layout.edge(tile, 1)) {
                            assertEquals(where + ": grudado no vizinho",
                                    right, MainActivity.mosaicEdgePixels(
                                            layout.edge(other, 0),
                                            screen[0]));
                        }
                        if (layout.edge(other, 1) == layout.edge(tile, 3)
                                && layout.edge(other, 0) < layout.edge(tile, 2)
                                && layout.edge(other, 2) > layout.edge(tile, 0)) {
                            assertEquals(where + ": grudado embaixo",
                                    bottom, MainActivity.mosaicEdgePixels(
                                            layout.edge(other, 1),
                                            screen[1]));
                        }
                    }
                }
                assertEquals(layout.name() + " cobre a tela grudado em "
                                + screen[0] + "x" + screen[1],
                        (long) screen[0] * screen[1], area);
            }
        }
    }

    @Test public void everyLayoutPartitionsTheGrid() {
        for (MosaicLayout layout : MosaicLayout.values()) {
            int area = 0;
            for (int tile = 0; tile < layout.count; tile++) {
                int left = layout.edge(tile, 0);
                int top = layout.edge(tile, 1);
                int right = layout.edge(tile, 2);
                int bottom = layout.edge(tile, 3);
                assertTrue(layout.name() + " dentro da grade",
                        left >= 0 && top >= 0
                                && right <= MosaicLayout.UNITS
                                && bottom <= MosaicLayout.UNITS
                                && right > left && bottom > top);
                area += (right - left) * (bottom - top);
                for (int other = tile + 1; other < layout.count; other++) {
                    int overlapX = Math.min(right, layout.edge(other, 2))
                            - Math.max(left, layout.edge(other, 0));
                    int overlapY = Math.min(bottom, layout.edge(other, 3))
                            - Math.max(top, layout.edge(other, 1));
                    assertTrue(layout.name() + " sem sobreposição",
                            overlapX <= 0 || overlapY <= 0);
                }
            }
            assertEquals(layout.name() + " cobre a grade",
                    MosaicLayout.UNITS * MosaicLayout.UNITS, area);
        }
    }

    /**
     * Mosaico lascado (Helber, 2026-12-16, fotos do de 3 e do de
     * 2): no formato Preencher a superfície media MAIOR que o
     * tile (16:9 numa caixa 1280x1080 media 1920x1080) e vazava
     * sobre os vizinhos — a divisória do de 3 caía em ~60% em
     * vez dos 66% do layout. Em todo layout, em toda fração da
     * entrada/saída do L (grade cheia até recolhida a 0,767) e
     * em todo formato, a superfície tem que caber no tile, par;
     * Preencher/Estender ocupam o tile inteiro e o corte fica
     * com o codec, dentro do quadro.
     */
    @Test public void surfaceNeverExceedsItsTileInAnyLayout() {
        Activity activity = Robolectric.buildActivity(Activity.class).get();
        int[][] streams = {{1920, 1080}, {1440, 1080}, {720, 480}};
        float[] fractions = {1f, 0.942f, 0.884f, 0.825f, 0.767f};
        for (MosaicLayout layout : MosaicLayout.values()) {
            for (float fraction : fractions) {
                int gridWidth = Math.round(1920 * fraction);
                int gridHeight = Math.round(1080 * fraction);
                for (int tile = 0; tile < layout.count; tile++) {
                    int tileWidth = gridWidth
                            * (layout.edge(tile, 2) - layout.edge(tile, 0))
                            / MosaicLayout.UNITS;
                    int tileHeight = gridHeight
                            * (layout.edge(tile, 3) - layout.edge(tile, 1))
                            / MosaicLayout.UNITS;
                    for (MainActivity.PictureFormat format
                            : MainActivity.PictureFormat.values()) {
                        for (int[] stream : streams) {
                            MainActivity.VideoSurface surface =
                                    new MainActivity.VideoSurface(activity);
                            surface.setPictureFormat(format);
                            surface.setVideoSize(
                                    new VideoSize(stream[0], stream[1]));
                            surface.measure(
                                    View.MeasureSpec.makeMeasureSpec(
                                            tileWidth,
                                            View.MeasureSpec.EXACTLY),
                                    View.MeasureSpec.makeMeasureSpec(
                                            tileHeight,
                                            View.MeasureSpec.EXACTLY));
                            String where = layout.name() + " tile " + tile
                                    + " fração " + fraction + " " + format
                                    + " stream " + stream[0] + "x" + stream[1];
                            assertTrue(where + ": largura cabe",
                                    surface.getMeasuredWidth() <= tileWidth);
                            assertTrue(where + ": altura cabe",
                                    surface.getMeasuredHeight() <= tileHeight);
                            assertEquals(where + ": largura par",
                                    0, surface.getMeasuredWidth() % 2);
                            assertEquals(where + ": altura par",
                                    0, surface.getMeasuredHeight() % 2);
                            if (format == MainActivity.PictureFormat.FILL
                                    || format
                                            == MainActivity.PictureFormat.STRETCH) {
                                assertEquals(where + ": ocupa o tile",
                                        MainActivity.evenPixels(tileWidth),
                                        surface.getMeasuredWidth());
                                assertEquals(where + ": ocupa o tile",
                                        MainActivity.evenPixels(tileHeight),
                                        surface.getMeasuredHeight());
                            }
                        }
                    }
                }
            }
        }
    }
}
