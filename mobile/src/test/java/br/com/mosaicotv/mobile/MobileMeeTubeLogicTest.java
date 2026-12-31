package br.com.mosaicotv.mobile;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * YouTube sem propaganda no celular (beta13), igual à TV: motor
 * do MeeTube na quadra com teto de 720p, tela cheia em 2160p,
 * player oficial nunca é rota, página só como emergência
 * anti-robô única e freio de 10 minutos respeitado.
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

    @Test public void singleEmergencyPageTransfersToAudioTile() {
        // Página única ocupada por quadra muda: passa para a
        // quadra do áudio em vez de ela esperar atrás da irmã.
        assertEquals(
                MobileMeeTubeLogic.FailureAction.TRANSFER_EMERGENCY,
                MobileMeeTubeLogic.failureAction(
                        "bot-check", false, 1, true, false));
        // Quadra muda não rouba a página de ninguém.
        assertEquals(
                MobileMeeTubeLogic.FailureAction.WAIT_AND_RETRY,
                MobileMeeTubeLogic.failureAction(
                        "bot-check", false, 1, false, false));
        // Quem já é a quadra do áudio com a página fica com ela.
        assertEquals(
                MobileMeeTubeLogic.FailureAction.WAIT_AND_RETRY,
                MobileMeeTubeLogic.failureAction(
                        "bot-check", false, 1, true, true));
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
