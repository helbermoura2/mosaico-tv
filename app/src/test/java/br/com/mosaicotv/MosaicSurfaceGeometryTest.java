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
     * O controle não dispensa o evento (Helber, 2026-12-16):
     * Voltar e OK são as teclas consumidas sem interferir, e as
     * setas de canal ficam fora — trocar de canal mantém o L.
     */
    @Test public void argosControlKeysAreBackAndOkOnly() {
        assertTrue(MainActivity.isArgosControlKey(KeyEvent.KEYCODE_BACK));
        assertTrue(MainActivity.isArgosControlKey(
                KeyEvent.KEYCODE_DPAD_CENTER));
        assertTrue(MainActivity.isArgosControlKey(KeyEvent.KEYCODE_ENTER));
        assertTrue(MainActivity.isArgosControlKey(
                KeyEvent.KEYCODE_NUMPAD_ENTER));
        assertFalse(MainActivity.isArgosControlKey(
                KeyEvent.KEYCODE_DPAD_LEFT));
        assertFalse(MainActivity.isArgosControlKey(
                KeyEvent.KEYCODE_DPAD_RIGHT));
        assertFalse(MainActivity.isArgosControlKey(
                KeyEvent.KEYCODE_CHANNEL_UP));
        assertFalse(MainActivity.isArgosControlKey(
                KeyEvent.KEYCODE_CHANNEL_DOWN));
    }
}
