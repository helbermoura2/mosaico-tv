package br.com.mosaicotv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import android.app.Activity;import android.content.Context;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;

import org.junit.After;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric; import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;

/**
 * Regressão do relato do Helber em 2027-01-01 (beta222):
 * "no cobalt o L entra, mas a tela nao encolhe, entao a
 * imagem fica cortada. No mosaico o L funciona
 * normalmente". Causa: a CobaltLBridge só reparentava o
 * painel do L por cima do Cobalt em tela cheia, sem
 * recolher o conteúdo dele como a grade do host recolhe —
 * a coluna e a tarja cobriam a direita e a faixa de baixo
 * do vídeo. Correção coberta aqui: o conteúdo da janela do
 * Cobalt (android.R.id.content) encolhe para o retângulo
 * topo-esquerdo com a mesma geometria do host enquanto o L
 * está visível, o painel continua em tela cheia por cima,
 * o foco de dentro do Cobalt não se perde e tudo restaura
 * ao tamanho original quando o L sai ou o Cobalt sai.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, qualifiers = "w1920dp-h1080dp-land-mdpi")
public class CobaltLSqueezeTest {

    @After public void limpaEstadoEstatico() {
        CobaltLBridge.restoreContent();
        CobaltLBridge.cobaltStopped();
    }

    @Test public void geometriaIgualAoHostSemDistorcer() {
        // Sem L: tela inteira.
        int[] cheio = CobaltLBridge.contentSize(1920, 1080, 0f);
        assertEquals(1920, cheio[0]);
        assertEquals(1080, cheio[1]);
        // L inteiro em 1080p: coluna de 448 a direita e faixa
        // de 252 embaixo (tarja oficial 960x126 em largura
        // total), mesma escala nos dois eixos.
        int[] recolhido =
                CobaltLBridge.contentSize(1920, 1080, 1f);
        assertEquals(1472, recolhido[0]);
        assertEquals(828, recolhido[1]);
        assertEquals(1920.0 / 1080.0,
                (double) recolhido[0] / recolhido[1], 0.001);
        // Grau anda em passos de 1/4, como a grade do host:
        // no maximo 4 tamanhos por entrada/saida do L.
        assertEquals(0f, CobaltLBridge.steppedDegree(0.1f), 0f);
        assertEquals(0.25f,
                CobaltLBridge.steppedDegree(0.2f), 0f);
        assertEquals(0.5f,
                CobaltLBridge.steppedDegree(0.5f), 0f);
        assertEquals(1f, CobaltLBridge.steppedDegree(1.4f), 0f);
        int[] meio = CobaltLBridge.contentSize(1920, 1080, 0.5f);
        assertTrue(meio[0] > recolhido[0]
                && meio[0] < cheio[0]);
        assertTrue(meio[1] > recolhido[1]
                && meio[1] < cheio[1]);
        // Celular em pe: mesma conta, medida par, sem estourar.
        int[] retrato =
                CobaltLBridge.contentSize(1080, 2400, 1f);
        assertEquals(1016, retrato[0]);
        assertEquals(2258, retrato[1]);
    }

    @Test public void conteudoEncolheERestauraSemPerderFoco() {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get(); Context context = activity;
        FrameLayout decor = (FrameLayout) activity.getWindow().getDecorView();
        FrameLayout content = (FrameLayout) activity.findViewById(android.R.id.content);
        content.setId(android.R.id.content);
        View superficie = new View(context);
        superficie.setFocusable(true);
        content.addView(superficie,
                new FrameLayout.LayoutParams(
                        FrameLayout.LayoutParams.MATCH_PARENT,
                        FrameLayout.LayoutParams.MATCH_PARENT));
        if (content.getParent() == null) decor.addView(content, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        FrameLayout home = new FrameLayout(context);
        View painel = new View(context);
        home.addView(painel, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        medir(decor);
        assertTrue(superficie.requestFocus());

        CobaltLBridge.cobaltStarted(decor);
        CobaltLBridge.registerL(painel, home);
        CobaltLBridge.applyDegree(1f, 1f);
        medir(decor);

        // Conteudo recolhido no topo-esquerdo, painel do L em
        // tela cheia por cima e foco intacto dentro do Cobalt.
        FrameLayout.LayoutParams params =
                (FrameLayout.LayoutParams)
                        content.getLayoutParams();
        assertEquals(1472, params.width);
        assertEquals(828, params.height);
        assertEquals(Gravity.TOP | Gravity.START,
                params.gravity);
        assertEquals(1472, content.getWidth());
        assertEquals(828, content.getHeight());
        assertEquals(0, content.getLeft());
        assertEquals(0, content.getTop());
        assertSame(decor, painel.getParent());
        assertEquals(1920, painel.getWidth());
        assertEquals(1080, painel.getHeight());
        assertTrue(superficie.isFocused());

        // L sai: conteudo de volta ao tamanho original exato.
        CobaltLBridge.applyDegree(0f, 0f); assertEquals(1472, contentParams().width); painel.setVisibility(View.GONE); CobaltLBridge.applyDegree(0f, 0f);
        medir(decor);
        params = (FrameLayout.LayoutParams)
                content.getLayoutParams();
        assertEquals(FrameLayout.LayoutParams.MATCH_PARENT,
                params.width);
        assertEquals(FrameLayout.LayoutParams.MATCH_PARENT,
                params.height);
        assertEquals(1920, content.getWidth());
        assertEquals(1080, content.getHeight());

        // Cobalt sai com o L aberto: conteudo restaurado e
        // painel de volta a casa dele no host.
        CobaltLBridge.applyDegree(1f, 1f);
        CobaltLBridge.cobaltStopped();
        params = (FrameLayout.LayoutParams)
                content.getLayoutParams();
        assertEquals(FrameLayout.LayoutParams.MATCH_PARENT,
                params.width);
        assertEquals(FrameLayout.LayoutParams.MATCH_PARENT,
                params.height);
        assertSame(home, painel.getParent());
    }

    @Test public void grauGuardadoRecolheNaEntradaDoCobalt() {
        Activity activity = Robolectric.buildActivity(Activity.class).setup().get(); Context context = activity;
        FrameLayout decor = (FrameLayout) activity.getWindow().getDecorView();
        FrameLayout content = (FrameLayout) activity.findViewById(android.R.id.content);
        content.setId(android.R.id.content);
        if (content.getParent() == null) decor.addView(content, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT));
        medir(decor);

        // L ja aberto no host antes de abrir o Cobalt: o
        // conteudo ja nasce recolhido, sem um frame cortado.
        CobaltLBridge.applyDegree(1f, 1f);
        CobaltLBridge.cobaltStarted(decor);
        FrameLayout.LayoutParams params =
                (FrameLayout.LayoutParams)
                        content.getLayoutParams();
        assertEquals(1472, params.width);
        assertEquals(828, params.height);
    }

    private static void medir(View view) {
        view.measure(
                View.MeasureSpec.makeMeasureSpec(
                        1920, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(
                        1080, View.MeasureSpec.EXACTLY));
        view.layout(0, 0, 1920, 1080);
    }
}
