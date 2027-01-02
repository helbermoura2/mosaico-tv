package br.com.mosaicotv;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Beta224 (Helber em 2027-01-01: entrou no Cobalt na TV e o
 * Voltar ficou preso na interface do YouTube, sem voltar
 * para a home do Mosaico): segurar o Voltar é a saída
 * garantida; Voltar curto continua inteiro da interface do
 * Cobalt, com fila e miniplayer nativos intactos.
 */
public class CobaltExitLogicTest { @Test public void playReturnsFullscreenOnlyFromMiniPlayer() { assertTrue(CobaltExitLogic.shouldReturnFullscreen(true, 85, 0)); assertTrue(CobaltExitLogic.shouldReturnFullscreen(true, 126, 0)); assertFalse(CobaltExitLogic.shouldReturnFullscreen(false, 85, 0)); assertFalse(CobaltExitLogic.shouldReturnFullscreen(true, 85, 1)); assertFalse(CobaltExitLogic.shouldReturnFullscreen(true, 23, 0)); }

    @Test public void longBackExitsCobalt() {
        assertTrue(CobaltExitLogic.shouldExitOnLongBack(
                true, true, 3, 1_000L,
                1_000L + CobaltExitLogic.LONG_BACK_MS));
        assertTrue(CobaltExitLogic.shouldExitOnLongBack(
                true, true, 9, 1_000L, 3_000L));
    }

    @Test public void shortBackStaysNative() {
        // Toque curto: sem repeticao do sistema, nunca sai.
        assertFalse(CobaltExitLogic.shouldExitOnLongBack(
                true, true, 0, 1_000L, 1_100L));
        // Segurando, mas ainda antes do limiar: nao sai.
        assertFalse(CobaltExitLogic.shouldExitOnLongBack(
                true, true, 2, 1_000L,
                1_000L + CobaltExitLogic.LONG_BACK_MS - 1L));
        // Soltura da tecla nao e saida.
        assertFalse(CobaltExitLogic.shouldExitOnLongBack(
                true, false, 0, 1_000L, 3_000L));
        // Outra tecla segurada nao fecha o Cobalt.
        assertFalse(CobaltExitLogic.shouldExitOnLongBack(
                false, true, 9, 1_000L, 3_000L));
    }
}
