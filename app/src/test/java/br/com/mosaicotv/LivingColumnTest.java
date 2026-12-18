package br.com.mosaicotv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * L vivo premium (beta104): matemática pura das peças vivas da
 * lateral — brilho viajando sem strobe, rolante de municípios
 * com pausa legível nas pontas e loop sem emenda, destaque das
 * instruções linha a linha, fração real de validade (sem
 * inventar sem início), contagem preservando o formato real e
 * sparkline progressiva com ponta pulsando.
 */
public class LivingColumnTest {

    @Test public void livingRateAdaptsToSimultaneousVideos() {
        // Canal único e 2 quadros: ~30 fps cheios. Mosaico de 3
        // desce a ~24 e o de 4 (lag relatado na TV) a 20 fps
        // contínuos — animação não para, só devolve fôlego aos
        // decodes; fases pelo relógio, sem salto.
        assertEquals(33, LivingColumn.frameMsForVideoLoad(1));
        assertEquals(33, LivingColumn.frameMsForVideoLoad(2));
        assertEquals(42, LivingColumn.frameMsForVideoLoad(3));
        assertEquals(50, LivingColumn.frameMsForVideoLoad(4));
        assertEquals(50, LivingColumn.frameMsForVideoLoad(8));
    }

    @Test public void shineTravelsOncePerCycleWithoutStrobe() {
        assertEquals(33, LivingColumn.FRAME_MS);
        assertEquals(-0.35f, LivingColumn.shineCenter(0f), 0.0001f);
        assertEquals(0.5f, LivingColumn.shineCenter(0.5f), 0.0001f);
        assertTrue(LivingColumn.shineCenter(0.25f)
                < LivingColumn.shineCenter(0.75f));
        // Opacidade nasce e morre fora da peça: sem salto no wrap.
        assertEquals(0f, LivingColumn.shineAlpha(0f), 0.0001f);
        assertEquals(0f, LivingColumn.shineAlpha(1f), 0.0001f);
        assertTrue(LivingColumn.shineAlpha(0.5f) > 0.9f);
        for (float phase = 0f; phase <= 1f; phase += 0.01f) {
            float alpha = LivingColumn.shineAlpha(phase);
            assertTrue(alpha >= 0f && alpha <= 1f);
        }
    }

    @Test public void scrollPausesAtBothEndsAndLoopsSeamlessly() {
        float overflow = 150f;
        long pause = LivingColumn.SCROLL_PAUSE_MS;
        long travel = LivingColumn.scrollTravelMs(overflow);
        long cycle = LivingColumn.scrollCycleMs(overflow);
        assertEquals(2 * pause + 2 * travel, cycle);
        // Pausa legível no topo (início da lista completa).
        assertEquals(0f, LivingColumn.scrollOffset(0, overflow),
                0.0001f);
        assertEquals(0f,
                LivingColumn.scrollOffset(pause - 1, overflow),
                0.0001f);
        // Meio da descida: metade do caminho, sempre dentro.
        float mid = LivingColumn.scrollOffset(
                pause + travel / 2, overflow);
        assertTrue(mid > overflow * 0.4f && mid < overflow * 0.6f);
        // Pausa legível no fim: última linha alcançável, sem +3.
        assertEquals(overflow, LivingColumn.scrollOffset(
                pause + travel, overflow), 0.0001f);
        assertEquals(overflow, LivingColumn.scrollOffset(
                pause + travel + pause - 1, overflow), 0.0001f);
        // Volta suave e emenda perfeita com o ciclo seguinte.
        assertEquals(0f, LivingColumn.scrollOffset(cycle, overflow),
                0.0001f);
        assertEquals(LivingColumn.scrollOffset(1234, overflow),
                LivingColumn.scrollOffset(cycle + 1234, overflow),
                0.0001f);
        // Monotônico na descida, nunca passa do excesso.
        float previous = -1f;
        for (long t = pause; t <= pause + travel; t += 100) {
            float offset = LivingColumn.scrollOffset(t, overflow);
            assertTrue(offset >= previous && offset <= overflow);
            previous = offset;
        }
        // Sem excesso, parado como hoje.
        assertEquals(0f, LivingColumn.scrollOffset(999_999, 0f),
                0.0001f);
        assertEquals(0, LivingColumn.scrollCycleMs(0f));
    }

    @Test public void scrollSpeedAndPausesAreReadable() {
        // Correção do dono (2026-12-18): rolante rápido demais
        // p/ ler. Velocidade média <= 6 u/s (~meia linha/s),
        // pausa >= 2,5 s nas pontas e viagem mínima de 3 s p/
        // excesso pequeno não virar tremida.
        assertTrue(LivingColumn.SCROLL_UNITS_PER_SECOND <= 6f);
        assertTrue(LivingColumn.SCROLL_PAUSE_MS >= 2_500L);
        assertTrue(LivingColumn.scrollTravelMs(10f) >= 3_000L);
        // Excesso de uma janela típica (20u): pelo menos 3,3 s
        // de viagem — dá p/ acompanhar linha a linha.
        assertTrue(LivingColumn.scrollTravelMs(20f) >= 3_300L);
        // No primeiro segundo após a pausa andou pouco.
        float early = LivingColumn.scrollOffset(
                LivingColumn.SCROLL_PAUSE_MS + 1_000L, 40f);
        assertTrue(early < 4f);
    }

    @Test public void civilListPagesWithinSeventeenSeconds() {
        // Defesa Civil teto ~17 s: lista longa de municípios
        // pagina em telas paradas legíveis e chega ao fim
        // antes do aviso sair, sem acelerar ilegível.
        long duration = 17_000L;
        int lines = 20;
        int viewport = 2;
        float lineHeight = 16f;
        float overflow = (lines - viewport) * lineHeight;
        assertTrue(!LivingColumn.scrollFitsDuration(
                overflow, duration));
        assertEquals(0f, LivingColumn.pagedScrollOffset(
                0L, lines, viewport, lineHeight, duration),
                0.001f);
        // Primeira tela parada a maior parte do seu tempo.
        assertEquals(0f, LivingColumn.pagedScrollOffset(
                1_000L, lines, viewport, lineHeight, duration),
                0.001f);
        // Fim alcançado e pausado antes dos 17 s.
        assertEquals(overflow, LivingColumn.pagedScrollOffset(
                duration - 500L, lines, viewport, lineHeight,
                duration), 0.001f);
        assertEquals(overflow, LivingColumn.pagedScrollOffset(
                duration, lines, viewport, lineHeight, duration),
                0.001f);
        // Monotônico, nunca passa do excesso.
        float previous = -1f;
        for (long t = 0; t <= duration; t += 250) {
            float offset = LivingColumn.pagedScrollOffset(
                    t, lines, viewport, lineHeight, duration);
            assertTrue(offset >= previous
                    && offset <= overflow);
            previous = offset;
        }
        // Lista curta: rolante contínuo cabe e não pagina.
        assertTrue(LivingColumn.scrollFitsDuration(
                2 * lineHeight, duration));
        assertEquals(0f, LivingColumn.pagedScrollOffset(
                5_000L, 2, viewport, lineHeight, duration),
                0.001f);
    }

    @Test public void instructionHighlightTravelsLineByLine() {
        assertEquals(-1, LivingColumn.instructionHighlight(0, 0));
        assertEquals(0, LivingColumn.instructionHighlight(0, 4));
        assertEquals(1, LivingColumn.instructionHighlight(
                LivingColumn.INSTRUCTION_STEP_MS, 4));
        assertEquals(3, LivingColumn.instructionHighlight(
                LivingColumn.INSTRUCTION_STEP_MS * 3, 4));
        assertEquals(0, LivingColumn.instructionHighlight(
                LivingColumn.INSTRUCTION_STEP_MS * 4, 4));
        // Janela acompanha o destaque e rebobina ao voltar.
        assertEquals(0f, LivingColumn.instructionScrollLines(
                0, 3, 5), 0.0001f);
        float late = LivingColumn.instructionScrollLines(
                LivingColumn.INSTRUCTION_STEP_MS * 9
                        + LivingColumn.INSTRUCTION_STEP_MS - 1,
                10, 4);
        assertEquals(6f, late, 0.01f);
        float rewound = LivingColumn.instructionScrollLines(
                LivingColumn.INSTRUCTION_STEP_MS * 10
                        + LivingColumn.INSTRUCTION_STEP_MS - 1,
                10, 4);
        assertEquals(0f, rewound, 0.01f);
        // Pulso do destaque respira sem strobe.
        assertEquals(0f, LivingColumn.instructionPulse(0), 0.0001f);
        assertTrue(LivingColumn.instructionPulse(
                LivingColumn.INSTRUCTION_STEP_MS / 2) > 0.9f);
    }

    @Test public void validityFractionIsRealOrHonestlyAbsent() {
        long start = 1_000_000L;
        long expires = start + 3_600_000L;
        assertEquals(1f, LivingColumn.validityFraction(
                start, expires, start), 0.0001f);
        assertEquals(0.5f, LivingColumn.validityFraction(
                start, expires, start + 1_800_000L), 0.0001f);
        assertEquals(0f, LivingColumn.validityFraction(
                start, expires, expires), 0.0001f);
        assertEquals(0f, LivingColumn.validityFraction(
                start, expires, expires + 60_000L), 0.0001f);
        // Sem início real: NaN, fração nunca inventada.
        assertTrue(Float.isNaN(LivingColumn.validityFraction(
                0, expires, start)));
        assertTrue(Float.isNaN(LivingColumn.validityFraction(
                start, start, start)));
        assertTrue(Float.isNaN(LivingColumn.validityFraction(
                expires, start, start)));
    }

    @Test public void slotBarEmptiesExactlyWithWholeDuration() {
        // Barra do slot sísmico: fração real restante do
        // durationMs inteiro (M6 45 s), 1 na exibição
        // confirmada e 0 exatamente no auto-exit.
        assertEquals(1f, LivingColumn.slotRemainingFraction(
                0, 45_000L), 0.0001f);
        assertEquals(0.5f, LivingColumn.slotRemainingFraction(
                22_500L, 45_000L), 0.0001f);
        assertEquals(0f, LivingColumn.slotRemainingFraction(
                45_000L, 45_000L), 0.0001f);
        assertEquals(0f, LivingColumn.slotRemainingFraction(
                60_000L, 45_000L), 0.0001f);
        assertTrue(Float.isNaN(
                LivingColumn.slotRemainingFraction(0, 0)));
    }

    @Test public void countPreservesRealFormatAndStopsOnValue() {
        // Formatos reais do protocolo, caractere a caractere no
        // fim da contagem.
        assertEquals("R$ 5,6733",
                LivingColumn.countValue("R$ 5,6733", 1f));
        assertEquals("US$ 87,34",
                LivingColumn.countValue("US$ 87,34", 1f));
        assertEquals("128.450",
                LivingColumn.countValue("128.450", 1f));
        assertEquals("1.234,56",
                LivingColumn.countValue("1.234,56", 1f));
        // Começo zerado no mesmo formato; meio do caminho entre.
        assertEquals("R$ 0,0000",
                LivingColumn.countValue("R$ 5,6733", 0f));
        assertEquals("US$ 0,00",
                LivingColumn.countValue("US$ 87,34", 0f));
        assertEquals("0",
                LivingColumn.countValue("128.450", 0f));
        assertEquals("R$ 2,8367",
                LivingColumn.countValue("R$ 5,6733", 0.5f));
        assertEquals("64.225",
                LivingColumn.countValue("128.450", 0.5f));
        assertEquals("617,28",
                LivingColumn.countValue("1.234,56", 0.5f));
        // Sem número reconhecível: intacto, nada inventado.
        assertEquals("—", LivingColumn.countValue("—", 0.5f));
        assertEquals("", LivingColumn.countValue("", 0.5f));
        // Progresso da contagem: ease-out, para no real, stagger.
        assertEquals(0f, LivingColumn.countProgress(0, 0), 0.0001f);
        assertEquals(1f, LivingColumn.countProgress(
                LivingColumn.COUNT_MS, 0), 0.0001f);
        assertEquals(1f, LivingColumn.countProgress(
                LivingColumn.COUNT_MS * 4, 0), 0.0001f);
        assertTrue(LivingColumn.countProgress(
                LivingColumn.COUNT_MS / 2, 0) > 0.8f);
        assertEquals(0f, LivingColumn.countProgress(
                LivingColumn.CARD_STAGGER_MS - 1, 1), 0.0001f);
    }

    @Test public void sparklineDrawsProgressivelyTipPulses() {
        assertEquals(0f, LivingColumn.sparkProgress(0, 0), 0.0001f);
        assertEquals(0.5f, LivingColumn.sparkProgress(
                LivingColumn.SPARK_MS / 2, 0), 0.0001f);
        assertEquals(1f, LivingColumn.sparkProgress(
                LivingColumn.SPARK_MS, 0), 0.0001f);
        assertEquals(1f, LivingColumn.sparkProgress(
                LivingColumn.SPARK_MS * 3, 2), 0.0001f);
        float previous = -1f;
        for (long t = 0; t <= LivingColumn.SPARK_MS; t += 80) {
            float progress = LivingColumn.sparkProgress(t, 0);
            assertTrue(progress >= previous && progress <= 1f);
            previous = progress;
        }
        // Ponta pulsando sempre, em faixa contida.
        for (long t = 0; t < 3200; t += 80) {
            float pulse = LivingColumn.tipPulse(t);
            assertTrue(pulse >= 1f && pulse <= 1.9f);
            float halo = LivingColumn.tipHaloAlpha(t);
            assertTrue(halo >= 0f && halo <= 0.55f);
        }
        assertTrue(LivingColumn.tipPulse(800)
                > LivingColumn.tipPulse(0));
    }

    @Test public void pillSwaysInRealSignDirection() {
        // Alta flutua para cima, queda afunda, zero quase parado.
        for (long t = 0; t < 4400; t += 100) {
            assertTrue(LivingColumn.pillSway(t, 1) <= 0f);
            assertTrue(LivingColumn.pillSway(t, -1) >= 0f);
            assertTrue(Math.abs(LivingColumn.pillSway(t, 0))
                    <= 0.25f);
        }
        assertTrue(LivingColumn.pillSway(1100, 1) < -1.5f);
        assertTrue(LivingColumn.pillSway(1100, -1) > 1.5f);
    }

    @Test public void viewportsShareSpaceWithoutCuttingBlocks() {
        // Tudo cabe: janela é o tamanho real de cada lista.
        long packed = LivingColumn.allocateViewports(3, 2, 10);
        assertEquals(3, LivingColumn.viewportA(packed));
        assertEquals(2, LivingColumn.viewportB(packed));
        // Excesso nos dois: ninguém some, soma usa todo o espaço.
        packed = LivingColumn.allocateViewports(20, 12, 10);
        int a = LivingColumn.viewportA(packed);
        int b = LivingColumn.viewportB(packed);
        assertTrue(a >= 2 && b >= 2);
        assertEquals(10, a + b);
        assertTrue(a > b);
        // Um bloco só: fica com o espaço, sem passar do real.
        packed = LivingColumn.allocateViewports(20, 0, 7);
        assertEquals(7, LivingColumn.viewportA(packed));
        assertEquals(0, LivingColumn.viewportB(packed));
        packed = LivingColumn.allocateViewports(0, 20, 7);
        assertEquals(0, LivingColumn.viewportA(packed));
        assertEquals(7, LivingColumn.viewportB(packed));
        // Sobra de quem cabe vai para quem rola.
        packed = LivingColumn.allocateViewports(20, 2, 10);
        assertEquals(8, LivingColumn.viewportA(packed));
        assertEquals(2, LivingColumn.viewportB(packed));
    }

    @Test public void fullColumnCardsFillHeightWithoutDeadBlack() {
        // Lateral cheia: cards somam a area exata (sem preto
        // morto), lista curta estica em vez de empilhar no topo.
        float[] h = ArgosEventPanel.distributeCardHeights(
                new int[]{0, 3, 2}, 2, 300f, 10f, 40f);
        assertEquals(0f, h[0], 0.01f);
        assertEquals(290f, h[1] + h[2], 0.01f);
        assertTrue(h[1] > h[2] && h[2] >= 40f);
        // Com inset (area curta): os dois cards continuam
        // presentes e somando a area, nenhum some.
        h = ArgosEventPanel.distributeCardHeights(
                new int[]{0, 8, 6}, 2, 90f, 10f, 37f);
        assertEquals(80f, h[1] + h[2], 0.01f);
        assertTrue(h[1] > 0f && h[2] > 0f);
        // Um bloco so: fica com a coluna inteira.
        h = ArgosEventPanel.distributeCardHeights(
                new int[]{0, 2, 0}, 1, 300f, 10f, 40f);
        assertEquals(300f, h[1], 0.01f);
    }
}
