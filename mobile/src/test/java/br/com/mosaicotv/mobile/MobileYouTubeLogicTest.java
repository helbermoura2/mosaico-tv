package br.com.mosaicotv.mobile;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * YouTube sem propaganda no celular (beta13), igual à TV: motor
 * do YouTube na quadra com teto de 720p, tela cheia em 2160p,
 * player oficial nunca é rota, página só como emergência
 * anti-robô (até uma por quadra, beta201) e freio de 10 min.
 */
public class MobileYouTubeLogicTest {

    @Test public void tileCapIs720AndFullscreenIs2160() {
        assertEquals(720, MobileYouTubeLogic.capHeight(4, -1, 0));
        assertEquals(720, MobileYouTubeLogic.capHeight(2, -1, 1));
        assertEquals(720, MobileYouTubeLogic.capHeight(3, 0, 2));
        assertEquals(2160, MobileYouTubeLogic.capHeight(1, -1, 0));
        assertEquals(2160, MobileYouTubeLogic.capHeight(4, 2, 2));
    }

    @Test public void officialEmbedNeverAllowedForYouTube() {
        assertFalse(MobileYouTubeLogic.officialEmbedAllowed(
                "dQw4w9WgXcQ"));
        assertFalse(MobileYouTubeLogic.officialEmbedAllowed(""));
        assertFalse(MobileYouTubeLogic.officialEmbedAllowed(null));
        assertFalse(MobileYouTubeLogic.officialEmbedAllowed(
                "dailymotion:"));
        assertTrue(MobileYouTubeLogic.officialEmbedAllowed(
                "dailymotion:xa50i1c"));
    }

    @Test public void emergencyCobaltOnlyFullscreenBotOrLogin() {
        // Cobalt não desenha em quadra: emergência só em tela
        // cheia, só em recusa anti-robô/login, só sem HLS
        // aprovado para cair.
        assertEquals(
                MobileYouTubeLogic.FailureAction.EMERGENCY_COBALT,
                MobileYouTubeLogic.failureAction(
                        "bot-check", false, true));
        assertEquals(
                MobileYouTubeLogic.FailureAction.EMERGENCY_COBALT,
                MobileYouTubeLogic.failureAction(
                        "login-required", false, true));
        assertEquals(
                MobileYouTubeLogic.FailureAction.WAIT_AND_RETRY,
                MobileYouTubeLogic.failureAction(
                        "bot-check", false, false));
        assertEquals(
                MobileYouTubeLogic.FailureAction.WAIT_AND_RETRY,
                MobileYouTubeLogic.failureAction(
                        "protection", false, true));
        assertEquals(
                MobileYouTubeLogic.FailureAction.WAIT_AND_RETRY,
                MobileYouTubeLogic.failureAction(
                        "bot-check", true, true));
    }

    @Test public void retryRespectsTenMinuteBotBrake() {
        assertEquals(600_000L,
                MobileYouTubeLogic.retryDelayMs("bot-check"));
        assertEquals(600_000L,
                MobileYouTubeLogic.retryDelayMs("login-required"));
        assertTrue(MobileYouTubeLogic.waitingLabel("bot-check")
                .contains("10 min"));
        assertTrue(MobileYouTubeLogic.waitingLabel("login-required")
                .contains("visitante"));
        // Beta25 (CNN Brasil da foto de 2027-01-01): a quadra
        // em espera diz a saida tocavel, nao so a promessa de
        // nova tentativa.
        assertTrue(MobileYouTubeLogic.waitingLabel("bot-check")
                .contains("toque nesta quadra"));
        assertTrue(MobileYouTubeLogic.waitingLabel(
                "login-required").contains("toque nesta quadra"));
    }

    @Test public void emergencyPageWithoutFrameRetriesInTwoMinutes() {
        // Foto da beta15: CNN Brasil preta no anti-robô, sem
        // nunca rodar. Página sem quadro (instalação nova,
        // sem o login que a TV já tem) tenta de novo em
        // 2 min e diz o caminho do login, sem reperguntar o
        // visitante antes do freio de 10 min dele.
        assertEquals(120_000L, MobileYouTubeLogic
                .emergencyRetryDelayMs("page-cover-timeout"));
        assertEquals(600_000L, MobileYouTubeLogic
                .emergencyRetryDelayMs("page-exit"));
        assertTrue(MobileYouTubeLogic.emergencyWaitingLabel(
                "bot-check", "page-cover-timeout")
                .contains("entre na conta"));
        assertTrue(MobileYouTubeLogic.emergencyWaitingLabel(
                "bot-check", "page-cover-timeout")
                .contains("2 min"));
        assertTrue(MobileYouTubeLogic.emergencyWaitingLabel(
                "bot-check", "page-cover-timeout")
                .contains("toque nesta quadra"));
        assertEquals(MobileYouTubeLogic.waitingLabel("bot-check"),
                MobileYouTubeLogic.emergencyWaitingLabel(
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
        assertTrue(MobileYouTubeLogic.snapshotFetchDue(
                100_000L, 0L));
        assertFalse(MobileYouTubeLogic.snapshotFetchDue(
                100_000L, 99_000L));
        assertFalse(MobileYouTubeLogic.snapshotFetchDue(
                159_999L, 100_000L));
        assertTrue(MobileYouTubeLogic.snapshotFetchDue(
                160_000L, 100_000L));
    }

    @Test public void nativeRouteNeverWaitsSnapshotFetch() {
        // Reserva oficial TN/T13, HLS direto e live já
        // conhecida tocam com o snapshot em cache, sem esperar
        // rede; só a rota vazia (CNN Brasil, só YouTube)
        // espera a busca única antes de desistir.
        assertFalse(MobileYouTubeLogic
                .catalogRouteWaitsSnapshot(
                        "https://live-01-01-tn.vodgc.net"
                                + "/TN_DAI_Beta/index.m3u8"));
        assertFalse(MobileYouTubeLogic
                .catalogRouteWaitsSnapshot(
                        "youtube-embed:dQw4w9WgXcQ"));
        assertFalse(MobileYouTubeLogic
                .catalogRouteWaitsSnapshot(
                        "official-page:https://example.com"));
        assertTrue(MobileYouTubeLogic
                .catalogRouteWaitsSnapshot(""));
        assertTrue(MobileYouTubeLogic
                .catalogRouteWaitsSnapshot(null));
    }

    @Test public void nativeStatusNeverOverPlayingVideo() {
        // Foto da beta15: T13 tocando pela reserva com
        // "Sinal indisponível" sobre a imagem, e depois
        // parada. Estado do player nativo só antes do
        // primeiro quadro; depois dele a reconexão da TV é
        // invisível, sem texto sobre o vídeo.
        assertTrue(MobileYouTubeLogic.nativeStatusVisible(
                "Carregando…", false));
        assertTrue(MobileYouTubeLogic.nativeStatusVisible(
                "Reconectando…", false));
        assertFalse(MobileYouTubeLogic.nativeStatusVisible(
                "Reconectando…", true));
        assertFalse(MobileYouTubeLogic.nativeStatusVisible(
                "", false));
        assertFalse(MobileYouTubeLogic.nativeStatusVisible(
                null, false));
        // Celular sem tecla OK: resintonia sozinha depois
        // das reconexões da TV, sem morrer de vez.
        assertEquals(10_000L,
                MobileYouTubeLogic.NATIVE_RETRY_MS);
    }

    @Test public void liveEndedSwapsToNewLiveWithoutBotBrake() {
        // Foto da beta17 às 23h07: CNN Portugal, TN e T13
        // tocando e a CNN Brasil preta em "Live encerrada ·
        // nova tentativa em 10 min", com outro programa já
        // no ar. Live encerrada não é recusa do visitante:
        // em segundos busca o snapshot fresco e troca para
        // a live nova, sem os 10 minutos do freio anti-robô,
        // que continua valendo para bot-check/login.
        assertTrue(MobileYouTubeLogic.liveEnded(
                "live encerrada"));
        assertFalse(MobileYouTubeLogic.liveEnded("bot-check"));
        assertEquals(5_000L, MobileYouTubeLogic
                .retryDelayMs("live encerrada"));
        assertEquals(600_000L,
                MobileYouTubeLogic.retryDelayMs("bot-check"));
        assertEquals(600_000L, MobileYouTubeLogic
                .retryDelayMs("login-required"));
        assertEquals(600_000L,
                MobileYouTubeLogic.retryDelayMs("protection"));
        assertTrue(MobileYouTubeLogic
                .waitingLabel("live encerrada")
                .contains("procurando a live nova"));
        assertFalse(MobileYouTubeLogic
                .waitingLabel("live encerrada")
                .contains("10 min"));
        // Snapshot ainda nomeando a mesma live morta: não
        // religa o motor nela; reconfere em um minuto.
        // Video_id diferente é a live nova e entra na hora.
        assertTrue(MobileYouTubeLogic.sameEndedLive(
                "abc12345678", "abc12345678"));
        assertFalse(MobileYouTubeLogic.sameEndedLive(
                "xyz12345678", "abc12345678"));
        assertFalse(MobileYouTubeLogic.sameEndedLive(
                "abc12345678", ""));
        assertFalse(MobileYouTubeLogic.sameEndedLive(
                "", "abc12345678"));
        assertEquals(60_000L,
                MobileYouTubeLogic.LIVE_ENDED_RECHECK_MS);
        // Busca forçada do snapshot depois da encerrada não
        // espera o cache de um minuto que nomeia a morta.
        assertTrue(MobileYouTubeLogic.snapshotForcedFetchDue(
                100_000L, 0L));
        assertFalse(MobileYouTubeLogic.snapshotForcedFetchDue(
                114_999L, 100_000L));
        assertTrue(MobileYouTubeLogic.snapshotForcedFetchDue(
                115_000L, 100_000L));
    }

    @Test public void onlyAudioTileHearsAndHomePageMutesTiles() {
        assertTrue(MobileYouTubeLogic.tileAudible(1, 1, false, false));
        assertFalse(MobileYouTubeLogic.tileAudible(0, 1, false, false));
        assertFalse(MobileYouTubeLogic.tileAudible(1, 1, true, false));
        // Página do YouTube da home aberta: quadras calam.
        assertFalse(MobileYouTubeLogic.tileAudible(1, 1, false, true));
    }

    @Test public void homeBackNavigatesPageBeforeExiting() {
        assertEquals(
                MobileYouTubeLogic.HomeBackAction
                        .RETURN_FROM_MINI_PLAYER,
                MobileYouTubeLogic.homeBackAction(true, true));
        assertEquals(
                MobileYouTubeLogic.HomeBackAction.GO_BACK_IN_PAGE,
                MobileYouTubeLogic.homeBackAction(false, true));
        assertEquals(
                MobileYouTubeLogic.HomeBackAction.EXIT_TO_HOME,
                MobileYouTubeLogic.homeBackAction(false, false));
    }
}
