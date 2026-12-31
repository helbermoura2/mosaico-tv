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
        // Proteção e live encerrada não abrem página:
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

    @Test public void snapshotAttemptSharedAndFailureCached() {
        // Foto da beta16: as quatro quadras em
        // "Carregando <canal>…", inclusive a CNN Portugal que
        // tocava na beta15. A sintonia dividia a fila única de
        // IO com download de catálogo, playlist mundial e arte
        // da home, e cada quadra refazia a busca do snapshot
        // que tinha acabado de falhar. Agora: uma tentativa
        // por minuto, compartilhada, falha incluída.
        assertTrue(MobileMeeTubeLogic.snapshotFetchDue(
                100_000L, 0L));
        assertFalse(MobileMeeTubeLogic.snapshotFetchDue(
                100_000L, 99_000L));
        assertFalse(MobileMeeTubeLogic.snapshotFetchDue(
                159_999L, 100_000L));
        assertTrue(MobileMeeTubeLogic.snapshotFetchDue(
                160_000L, 100_000L));
    }

    @Test public void nativeRouteNeverWaitsSnapshotFetch() {
        // Reserva oficial TN/T13, HLS direto e live já
        // conhecida tocam com o snapshot em cache, sem esperar
        // rede; só a rota vazia (CNN Brasil, só YouTube)
        // espera a busca única antes de desistir.
        assertFalse(MobileMeeTubeLogic
                .catalogRouteWaitsSnapshot(
                        "https://live-01-01-tn.vodgc.net"
                                + "/TN_DAI_Beta/index.m3u8"));
        assertFalse(MobileMeeTubeLogic
                .catalogRouteWaitsSnapshot(
                        "youtube-embed:dQw4w9WgXcQ"));
        assertFalse(MobileMeeTubeLogic
                .catalogRouteWaitsSnapshot(
                        "official-page:https://example.com"));
        assertTrue(MobileMeeTubeLogic
                .catalogRouteWaitsSnapshot(""));
        assertTrue(MobileMeeTubeLogic
                .catalogRouteWaitsSnapshot(null));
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

    @Test public void liveEndedSwapsToNewLiveWithoutBotBrake() {
        // Foto da beta17 às 23h07: CNN Portugal, TN e T13
        // tocando e a CNN Brasil preta em "Live encerrada ·
        // nova tentativa em 10 min", com outro programa já
        // no ar. Live encerrada não é recusa do visitante:
        // em segundos busca o snapshot fresco e troca para
        // a live nova, sem os 10 minutos do freio anti-robô,
        // que continua valendo para bot-check/login.
        assertTrue(MobileMeeTubeLogic.liveEnded(
                "live encerrada"));
        assertFalse(MobileMeeTubeLogic.liveEnded("bot-check"));
        assertEquals(5_000L, MobileMeeTubeLogic
                .retryDelayMs("live encerrada"));
        assertEquals(600_000L,
                MobileMeeTubeLogic.retryDelayMs("bot-check"));
        assertEquals(600_000L, MobileMeeTubeLogic
                .retryDelayMs("login-required"));
        assertEquals(600_000L,
                MobileMeeTubeLogic.retryDelayMs("protection"));
        assertTrue(MobileMeeTubeLogic
                .waitingLabel("live encerrada")
                .contains("procurando a live nova"));
        assertFalse(MobileMeeTubeLogic
                .waitingLabel("live encerrada")
                .contains("10 min"));
        // Snapshot ainda nomeando a mesma live morta: não
        // religa o motor nela; reconfere em um minuto.
        // Video_id diferente é a live nova e entra na hora.
        assertTrue(MobileMeeTubeLogic.sameEndedLive(
                "abc12345678", "abc12345678"));
        assertFalse(MobileMeeTubeLogic.sameEndedLive(
                "xyz12345678", "abc12345678"));
        assertFalse(MobileMeeTubeLogic.sameEndedLive(
                "abc12345678", ""));
        assertFalse(MobileMeeTubeLogic.sameEndedLive(
                "", "abc12345678"));
        assertEquals(60_000L,
                MobileMeeTubeLogic.LIVE_ENDED_RECHECK_MS);
        // Busca forçada do snapshot depois da encerrada não
        // espera o cache de um minuto que nomeia a morta.
        assertTrue(MobileMeeTubeLogic.snapshotForcedFetchDue(
                100_000L, 0L));
        assertFalse(MobileMeeTubeLogic.snapshotForcedFetchDue(
                114_999L, 100_000L));
        assertTrue(MobileMeeTubeLogic.snapshotForcedFetchDue(
                115_000L, 100_000L));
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
