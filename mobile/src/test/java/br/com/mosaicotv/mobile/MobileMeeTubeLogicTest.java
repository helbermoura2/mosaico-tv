package br.com.mosaicotv.mobile;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * YouTube sem propaganda no celular (beta13), igual à TV: motor
 * do MeeTube na quadra com teto de 720p, tela cheia em 2160p,
 * player oficial nunca é rota, página só como emergência
 * anti-robô (até uma por quadra, beta201) e freio de 10 min.
 */
public class MobileMeeTubeLogicTest {

    @Test public void tileCapIs720AndFullscreenIs2160() {
        assertEquals(720, MobileMeeTubeLogic.capHeight(4, -1, 0));
        assertEquals(720, MobileMeeTubeLogic.capHeight(2, -1, 1));
        assertEquals(720, MobileMeeTubeLogic.capHeight(3, 0, 2));
        assertEquals(2160, MobileMeeTubeLogic.capHeight(1, -1, 0));
        assertEquals(2160, MobileMeeTubeLogic.capHeight(4, 2, 2));
    }

    @Test public void officialEmbedNeverAllowedForYouTube() {
        assertFalse(MobileMeeTubeLogic.officialEmbedAllowed(
                "dQw4w9WgXcQ"));
        assertFalse(MobileMeeTubeLogic.officialEmbedAllowed(""));
        assertFalse(MobileMeeTubeLogic.officialEmbedAllowed(null));
        assertFalse(MobileMeeTubeLogic.officialEmbedAllowed(
                "dailymotion:"));
        assertTrue(MobileMeeTubeLogic.officialEmbedAllowed(
                "dailymotion:xa50i1c"));
    }

    @Test public void emergencyPageOnlyOnBotOrLoginRefusal() {
        assertEquals(
                MobileMeeTubeLogic.FailureAction.EMERGENCY_PAGE,
                MobileMeeTubeLogic.failureAction(
                        "bot-check", false, 0, true, false));
        assertEquals(
                MobileMeeTubeLogic.FailureAction.EMERGENCY_PAGE,
                MobileMeeTubeLogic.failureAction(
                        "login-required", false, 0, false, false));
        // Proteção, live encerrada e o resto esperam o freio:
        // página de emergência não é rota comum de sintonia.
        assertEquals(
                MobileMeeTubeLogic.FailureAction.WAIT_AND_RETRY,
                MobileMeeTubeLogic.failureAction(
                        "protection", false, 0, true, false));
        assertEquals(
                MobileMeeTubeLogic.FailureAction.WAIT_AND_RETRY,
                MobileMeeTubeLogic.failureAction(
                        "live encerrada", false, 0, true, false));
        // Com HLS aprovado para cair, nenhuma página abre.
        assertEquals(
                MobileMeeTubeLogic.FailureAction.WAIT_AND_RETRY,
                MobileMeeTubeLogic.failureAction(
                        "bot-check", true, 0, true, false));
    }

    @Test public void emergencyPagePerTileLikeTvBeta201() {
        // Foto da beta14: CNN Brasil na página única e TN/T13
        // pretas esperando. Igual à TV (beta201): até uma
        // página por quadra, ninguém espera atrás da irmã.
        assertEquals(4, MobileMeeTubeLogic.MAX_EMERGENCY_PAGES);
        for (int open = 0; open < 4; open++) {
            assertEquals(
                    MobileMeeTubeLogic.FailureAction.EMERGENCY_PAGE,
                    MobileMeeTubeLogic.failureAction(
                            "bot-check", false, open, false, false));
        }
        // Com as quatro abertas, a página passa para o áudio.
        assertEquals(
                MobileMeeTubeLogic.FailureAction.TRANSFER_EMERGENCY,
                MobileMeeTubeLogic.failureAction(
                        "bot-check", false, 4, true, false));
        assertEquals(
                MobileMeeTubeLogic.FailureAction.WAIT_AND_RETRY,
                MobileMeeTubeLogic.failureAction(
                        "bot-check", false, 4, false, false));
    }

    @Test public void retryRespectsTenMinuteBotBrake() {
        assertEquals(600_000L,
                MobileMeeTubeLogic.retryDelayMs("bot-check"));
        assertEquals(600_000L,
                MobileMeeTubeLogic.retryDelayMs("login-required"));
        assertTrue(MobileMeeTubeLogic.waitingLabel("bot-check")
                .contains("10 min"));
        assertTrue(MobileMeeTubeLogic.waitingLabel("login-required")
                .contains("visitante"));
    }

    @Test public void emergencyPageWithoutFrameRetriesInTwoMinutes() {
        // Foto da beta15: CNN Brasil preta no anti-robô, sem
        // nunca rodar. Página sem quadro (instalação nova,
        // sem o login que a TV já tem) tenta de novo em
        // 2 min e diz o caminho do login, sem reperguntar o
        // visitante antes do freio de 10 min dele.
        assertEquals(120_000L, MobileMeeTubeLogic
                .emergencyRetryDelayMs("page-cover-timeout"));
        assertEquals(600_000L, MobileMeeTubeLogic
                .emergencyRetryDelayMs("page-exit"));
        assertTrue(MobileMeeTubeLogic.emergencyWaitingLabel(
                "bot-check", "page-cover-timeout")
                .contains("entre na conta"));
        assertTrue(MobileMeeTubeLogic.emergencyWaitingLabel(
                "bot-check", "page-cover-timeout")
                .contains("2 min"));
        assertEquals(MobileMeeTubeLogic.waitingLabel("bot-check"),
                MobileMeeTubeLogic.emergencyWaitingLabel(
                        "bot-check", "page-exit"));
    }

    @Test public void nativeStatusNeverOverPlayingVideo() {
        // Foto da beta15: T13 tocando pela reserva com
        // "Sinal indisponível" sobre a imagem, e depois
        // parada. Estado do player nativo só antes do
        // primeiro quadro; depois dele a reconexão da TV é
        // invisível, sem texto sobre o vídeo.
        assertTrue(MobileMeeTubeLogic.nativeStatusVisible(
                "Carregando…", false));
        assertTrue(MobileMeeTubeLogic.nativeStatusVisible(
                "Reconectando…", false));
        assertFalse(MobileMeeTubeLogic.nativeStatusVisible(
                "Reconectando…", true));
        assertFalse(MobileMeeTubeLogic.nativeStatusVisible(
                "", false));
        assertFalse(MobileMeeTubeLogic.nativeStatusVisible(
                null, false));
        // Celular sem tecla OK: resintonia sozinha depois
        // das reconexões da TV, sem morrer de vez.
        assertEquals(10_000L,
                MobileMeeTubeLogic.NATIVE_RETRY_MS);
    }

    @Test public void onlyAudioTileHearsAndHomePageMutesTiles() {
        assertTrue(MobileMeeTubeLogic.tileAudible(1, 1, false, false));
        assertFalse(MobileMeeTubeLogic.tileAudible(0, 1, false, false));
        assertFalse(MobileMeeTubeLogic.tileAudible(1, 1, true, false));
        // Página do YouTube da home aberta: quadras calam.
        assertFalse(MobileMeeTubeLogic.tileAudible(1, 1, false, true));
    }

    @Test public void homeBackNavigatesPageBeforeExiting() {
        assertEquals(
                MobileMeeTubeLogic.HomeBackAction
                        .RETURN_FROM_MINI_PLAYER,
                MobileMeeTubeLogic.homeBackAction(true, true));
        assertEquals(
                MobileMeeTubeLogic.HomeBackAction.GO_BACK_IN_PAGE,
                MobileMeeTubeLogic.homeBackAction(false, true));
        assertEquals(
                MobileMeeTubeLogic.HomeBackAction.EXIT_TO_HOME,
                MobileMeeTubeLogic.homeBackAction(false, false));
    }
}
