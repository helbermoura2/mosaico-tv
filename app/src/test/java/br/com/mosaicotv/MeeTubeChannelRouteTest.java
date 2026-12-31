package br.com.mosaicotv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import io.yash.meetube.tv.MeeTubeView;
import io.yash.meetube.tv.NativeVideo;

/**
 * Todos os canais do YouTube no motor do MeeTube (beta129,
 * decisão do Helber depois da prova da TN na beta128): tela
 * cheia, quadra do mosaico, prévia da home e prévia de Canais.
 * Embed que não é do YouTube (Dailymotion) e sinal sem live
 * embutida seguem no player de sempre. O player oficial do
 * YouTube foi arrancado na beta135: falha do motor tenta de
 * novo sem teto, nascendo na cabeça da live.
 */
public class MeeTubeChannelRouteTest {

    @Test public void everyYouTubeLiveRoutesToMeeTube() {
        assertTrue(MeeTubeChannelRoute.isYouTubeVideoId("abcdefghijk"));
        assertTrue(MeeTubeChannelRoute.shouldRoute(
                "abcdefghijk", true, true, false));
        assertTrue(MeeTubeChannelRoute.shouldRouteTile(
                "abcdefghijk", true));
        assertTrue(MeeTubeChannelRoute.shouldRouteHomePreview(
                "abcdefghijk", true));
        assertTrue(MeeTubeChannelRoute.shouldRouteBrowserPreview(
                "abcdefghijk", true));
    }

    @Test public void nonYouTubeEmbedStaysOnEmbeddedPlayer() {
        assertFalse(MeeTubeChannelRoute.isYouTubeVideoId(
                "dailymotion:xa50i1c"));
        assertFalse(MeeTubeChannelRoute.shouldRoute(
                "dailymotion:xa50i1c", true, true, false));
        assertFalse(MeeTubeChannelRoute.shouldRouteTile(
                "dailymotion:xa50i1c", true));
        assertFalse(MeeTubeChannelRoute.shouldRouteHomePreview(
                "dailymotion:xa50i1c", true));
        assertFalse(MeeTubeChannelRoute.shouldRouteBrowserPreview(
                "dailymotion:xa50i1c", true));
        assertFalse(MeeTubeChannelRoute.shouldRoute(
                null, true, true, false));
        assertFalse(MeeTubeChannelRoute.shouldRoute(
                "", true, true, false));
    }

    @Test public void surfacesKeepTheirOwnRoute() {
        // Mosaico 2/3/4: sem rota de tela cheia, mas a quadra
        // roda no motor sem página.
        assertFalse(MeeTubeChannelRoute.shouldRoute(
                "abcdefghijk", true, false, false));
        // Prévia nunca abre a rota de tela cheia.
        assertFalse(MeeTubeChannelRoute.shouldRoute(
                "abcdefghijk", true, true, true));
        // Sem live embutida do YouTube não há o que abrir.
        assertFalse(MeeTubeChannelRoute.shouldRoute(
                "abcdefghijk", false, true, false));
        assertFalse(MeeTubeChannelRoute.shouldRouteTile(
                "abcdefghijk", false));
        assertFalse(MeeTubeChannelRoute.shouldRouteHomePreview(
                "abcdefghijk", false));
        assertFalse(MeeTubeChannelRoute.shouldRouteBrowserPreview(
                "abcdefghijk", false));
    }

    @Test public void engineFailureRetriesWithoutCeiling() {
        // Beta135 (Helber: "tem que arrancar aquilo e colocar
        // outro", "nada de atraso"): sem player oficial para
        // cair, a falha transitória tenta de novo para sempre
        // com espera crescente e teto de 60 s, cada tentativa
        // com resolução fresca na cabeça da live. Beta138:
        // espera mais espaçada — a da beta137 martelava a rota
        // de visitante a cada 1–15 s.
        // Beta150: mais espaçado ainda — quadras irmãs
        // tentando juntas eram rajada contra o visitante.
        assertEquals(5_000L, MeeTubeChannelRoute
                .engineRetryDelayMs("media", 0));
        assertEquals(15_000L, MeeTubeChannelRoute
                .engineRetryDelayMs("stream", 1));
        assertEquals(30_000L, MeeTubeChannelRoute
                .engineRetryDelayMs("network", 2));
        assertEquals(60_000L, MeeTubeChannelRoute
                .engineRetryDelayMs("media", 3));
        assertEquals(60_000L, MeeTubeChannelRoute
                .engineRetryDelayMs("media", 4));
        assertEquals(60_000L, MeeTubeChannelRoute
                .engineRetryDelayMs("expired", 50));
        // Proteção/live encerrada/anti-robô/login não repetem
        // no motor: a reserva é o HLS/DASH aprovado, a página
        // de emergência em tela cheia ou o fim do freio.
        assertEquals(-1L, MeeTubeChannelRoute
                .engineRetryDelayMs("protection", 0));
        assertEquals(-1L, MeeTubeChannelRoute
                .engineRetryDelayMs("live encerrada", 0));
        assertEquals(-1L, MeeTubeChannelRoute
                .engineRetryDelayMs("bot-check", 0));
        assertEquals(-1L, MeeTubeChannelRoute
                .engineRetryDelayMs("login-required", 0));
    }

    @Test public void blackScreenAlternatesRouteWithWatchdog() {
        // Beta136 (fotos do Helber: C5N/TN/A24 pretos com selo
        // MeeTube na beta135): primeira sintonia pelos formatos
        // numerados; sem quadro, a seguinte pelo HLS da mesma
        // live, alternando — nunca preto para sempre numa rota
        // só, e o vigia do primeiro quadro tem prazo finito.
        assertFalse(MeeTubeChannelRoute.preferHlsOnAttempt(0));
        assertTrue(MeeTubeChannelRoute.preferHlsOnAttempt(1));
        assertFalse(MeeTubeChannelRoute.preferHlsOnAttempt(2));
        assertTrue(MeeTubeChannelRoute.preferHlsOnAttempt(3));
        assertTrue(MeeTubeChannelRoute.FIRST_FRAME_WATCHDOG_MS
                > 0);
        assertTrue(MeeTubeChannelRoute.FIRST_FRAME_WATCHDOG_MS
                <= 30_000L);
    }

    @Test public void tileCapsFpsAndDiagNamesRoute() {
        // Beta156 (Helber na beta155: "continua igual"):
        // quadra nasce 720p30 e o estado diz rota/formato.
        assertEquals(30, MeeTubeChannelRoute
                .fpsCapForHeight(720));
        assertEquals(30, MeeTubeChannelRoute
                .fpsCapForHeight(480));
        assertEquals(0, MeeTubeChannelRoute
                .fpsCapForHeight(2160));
        assertEquals("motor HLS · teto 720p30",
                MeeTubeChannelRoute.loadDiag(
                        true, 720, 0, 0, 0, ""));
        assertEquals("motor itag 136 · 720p30 avc",
                MeeTubeChannelRoute.loadDiag(false, 720, 136,
                        720, 30, "video/mp4; codecs=\"avc1\""));
    }

    @Test public void guestLadderIsVisionOsThenProducerOnly() {
        // Beta138 (foto do Helber na beta137: LOGIN_REQUIRED na
        // tentativa 5): a escada de visitante é só a do próprio
        // MeeTube — VISIONOS, depois IOS_PRODUCER para o que o
        // VISIONOS recusa. ANDROID/IOS fora: o IOS recusa
        // visitante mesmo em rede limpa e era o erro dele que a
        // beta137 mostrava, escondendo a causa real.
        assertEquals(2, MeeTubeChannelRoute.guestClientCount());
        assertEquals("VISIONOS",
                MeeTubeChannelRoute.guestClientName(0));
        assertEquals("IOS_PRODUCER",
                MeeTubeChannelRoute.guestClientName(1));
        assertEquals("", MeeTubeChannelRoute.guestClientName(2));
        assertEquals("", MeeTubeChannelRoute.guestClientName(3));
        // Teto de altura continua descendo nas tentativas.
        assertEquals(2160, MeeTubeChannelRoute
                .heightCapOnAttempt(2160, 0));
        assertEquals(720, MeeTubeChannelRoute
                .heightCapOnAttempt(2160, 2));
        assertEquals(480, MeeTubeChannelRoute
                .heightCapOnAttempt(2160, 4));
        assertEquals(720, MeeTubeChannelRoute
                .heightCapOnAttempt(720, 0));
    }

    @Test public void botCheckIsSeparatedFromLoginRequired() {
        // LOGIN_REQUIRED sozinho também é idade/membros: quem
        // separa o anti-robô é o motivo, descartado pela
        // beta137 no parse.
        assertTrue(MeeTubeChannelRoute.isBotCheck(
                "LOGIN_REQUIRED",
                "Sign in to confirm you're not a bot"));
        assertFalse(MeeTubeChannelRoute.isBotCheck(
                "LOGIN_REQUIRED",
                "This video may be inappropriate for some users"));
        assertFalse(MeeTubeChannelRoute.isBotCheck(
                "UNPLAYABLE", "bot"));
        assertFalse(MeeTubeChannelRoute.isBotCheck(
                "LOGIN_REQUIRED", null));
        assertTrue(MeeTubeChannelRoute
                .isLoginRequired("LOGIN_REQUIRED"));
        assertFalse(MeeTubeChannelRoute.isLoginRequired("OK"));
    }

    @Test public void botBrakeWaitsTenWithoutEscalating() {
        // Beta150 (foto do Helber na beta149: C5N esperando
        // 19 min): o freio não dobra mais — a sondagem é uma
        // pergunta só, espaçada e compartilhada, escalar só
        // deixava a quadra morta mais tempo.
        assertEquals(600_000L,
                MeeTubeChannelRoute.nextBotWaitMs(0, 0));
        assertEquals(600_000L,
                MeeTubeChannelRoute.nextBotWaitMs(600_000L, 0));
        assertEquals(600_000L,
                MeeTubeChannelRoute.nextBotWaitMs(1_200_000L, 0));
        assertEquals(600_000L,
                MeeTubeChannelRoute.nextBotWaitMs(3_600_000L, 0));
        assertEquals(600_000L,
                MeeTubeChannelRoute.nextBotWaitMs(3_600_000L, 1));
        // Freio escalado persistido por versão antiga é
        // cortado no teto atual ao ser relido.
        assertEquals(600_000L,
                MeeTubeChannelRoute.clampBotWaitMs(1_200_000L));
        assertEquals(300_000L,
                MeeTubeChannelRoute.clampBotWaitMs(300_000L));
        assertEquals(0L,
                MeeTubeChannelRoute.clampBotWaitMs(0L));
        // Restante honesto; relógio para trás não segura.
        assertEquals(600_000L, MeeTubeChannelRoute
                .botWaitRemainingMs(1_000L, 600_000L, 1_000L));
        assertEquals(300_000L, MeeTubeChannelRoute
                .botWaitRemainingMs(1_000L, 600_000L, 301_000L));
        assertEquals(0L, MeeTubeChannelRoute
                .botWaitRemainingMs(1_000L, 600_000L, 601_000L));
        assertEquals(0L, MeeTubeChannelRoute
                .botWaitRemainingMs(1_000L, 600_000L, 500L));
        assertEquals("10 min",
                MeeTubeChannelRoute.botWaitLabel(600_000L));
        assertEquals("1 min",
                MeeTubeChannelRoute.botWaitLabel(30_000L));
        assertEquals("agora",
                MeeTubeChannelRoute.botWaitLabel(0L));
        assertEquals("10:00",
                MeeTubeChannelRoute.botCountdownLabel(600_000L));
        assertEquals("0:01",
                MeeTubeChannelRoute.botCountdownLabel(1L));
        assertTrue(MeeTubeChannelRoute
                .shouldTransferMosaicPage(true, false, true));
        assertTrue(MeeTubeChannelRoute
                .shouldTransferMosaicPage(false, true, true));
        assertFalse(MeeTubeChannelRoute
                .shouldTransferMosaicPage(false, false, true));
        assertFalse(MeeTubeChannelRoute
                .shouldTransferMosaicPage(true, true, false));
    }

    @Test public void pageFallbackOnlyFullscreenWithoutHls() {
        // Emergência beta138: página em tela cheia só sem HLS
        // aprovado e só em recusa anti-robô/login.
        assertTrue(MeeTubeChannelRoute.shouldOpenPageFallback(
                true, false, true));
        assertFalse(MeeTubeChannelRoute.shouldOpenPageFallback(
                false, false, true));
        assertFalse(MeeTubeChannelRoute.shouldOpenPageFallback(
                true, true, true));
        assertFalse(MeeTubeChannelRoute.shouldOpenPageFallback(
                true, false, false));
    }

    @Test public void pagePreviewFallbackOnlyWhenGuestRefused() {
        // Beta139 (foto/vídeo do Helber na beta138: Canais preso
        // no freio de 8 min, tela cheia na página com a CHV ao
        // vivo): prévia única usa a página em modo prévia na
        // recusa do visitante sem HLS aprovado — nunca como
        // rota normal, nunca por cima do HLS aprovado.
        assertTrue(MeeTubeChannelRoute
                .shouldOpenPagePreviewFallback(false, true));
        assertFalse(MeeTubeChannelRoute
                .shouldOpenPagePreviewFallback(true, true));
        assertFalse(MeeTubeChannelRoute
                .shouldOpenPagePreviewFallback(false, false));
        assertFalse(MeeTubeChannelRoute
                .shouldOpenPagePreviewFallback(true, false));
    }

    @Test public void mosaicGetsOneEmergencyPageOnly() {
        // Beta140 (vídeo do Helber na beta139): A24 ficou morta
        // 17-18 min na quadra esperando o freio, enquanto a
        // página tocava em tela cheia. Uma página cabe no
        // Stick; quatro não. HLS aprovado continua primeiro.
        assertTrue(MeeTubeChannelRoute
                .shouldOpenMosaicPageFallback(false, true, 0));
        assertFalse(MeeTubeChannelRoute
                .shouldOpenMosaicPageFallback(false, true, 4));
        assertFalse(MeeTubeChannelRoute
                .shouldOpenMosaicPageFallback(true, true, 0));
        assertFalse(MeeTubeChannelRoute
                .shouldOpenMosaicPageFallback(false, false, 0));
    }

    @Test public void channelPageCoverUntilFullPlayerAndFrame() {
        // Beta140 (vídeo do Helber na beta139): a página de
        // canal nascia na home/recomendações dela em Canais,
        // tela cheia e home. A cobertura só sai com o player
        // da live cheio E quadro decodificado; o botão YouTube
        // da home (sem canal) nunca é coberto.
        assertTrue(MeeTubeView.channelCoverVisible(
                true, false, false));
        assertTrue(MeeTubeView.channelCoverVisible(
                true, true, false));
        assertFalse(MeeTubeView.channelCoverVisible(
                true, false, true));
        assertFalse(MeeTubeView.channelCoverVisible(
                true, true, true));
        assertFalse(MeeTubeView.channelCoverVisible(
                false, false, false));
        // Beta150 (foto do Helber na beta149: Gaules 1 preso
        // em "Carregando..." no mosaico de 4, só áudio atrás)
        // pôs graça de 10 s; beta157 (vídeo dele na beta156:
        // A24 "quadro pronto, revelando" por 10 s+ na quadra
        // antes de aparecer): quadro pronto revela na hora,
        // sem player cheio e sem graça — o poll para de ler
        // player cheio com o quadro pronto, então a graça
        // era espera obrigatória. Sem quadro no prazo a
        // cobertura expira para falha honesta — nunca
        // "Carregando..." infinito.
        assertFalse(MeeTubeView.channelCoverVisible(
                true, false, true, 0L));
        assertFalse(MeeTubeView.channelCoverVisible(
                true, false, true,
                MeeTubeView.CHANNEL_COVER_REVEAL_GRACE_MS));
        assertFalse(MeeTubeView.channelCoverTimedOut(
                true, false,
                MeeTubeView.CHANNEL_COVER_TIMEOUT_MS - 1));
        assertTrue(MeeTubeView.channelCoverTimedOut(
                true, false,
                MeeTubeView.CHANNEL_COVER_TIMEOUT_MS));
        assertFalse(MeeTubeView.channelCoverTimedOut(
                true, true,
                MeeTubeView.CHANNEL_COVER_TIMEOUT_MS * 2));
        assertFalse(MeeTubeView.channelCoverTimedOut(
                false, false,
                MeeTubeView.CHANNEL_COVER_TIMEOUT_MS * 2));
    }

    @Test public void hostCurtainNeverCoversPicture() {
        // Beta154 (Helber na beta153: quadrante preto sem
        // nada, tela cheia só áudio): a cortina do motor
        // nunca cobre superfície do host, tocando ou não;
        // na página ela só cobre quadro escondido.
        assertFalse(NativeVideo.curtainVisible(true, true, false));
        assertFalse(NativeVideo.curtainVisible(true, false, false));
        assertFalse(NativeVideo.curtainVisible(true, false, true));
        assertTrue(NativeVideo.curtainVisible(false, false, false));
        assertFalse(NativeVideo.curtainVisible(false, true, false));
        assertFalse(NativeVideo.curtainVisible(false, false, true));
        // Beta155 (vídeo dele na beta154: Gaules 1 preto no
        // quadrante, tela cheia toda preta, volta presa em
        // "Carregando..."): canal na página de emergência
        // também nunca é coberto — show=false da página
        // escondida não apaga a live; página de navegação
        // (sem canal) segue cobrindo quadro escondido.
        assertFalse(NativeVideo.curtainVisible(
                false, true, false, false));
        assertFalse(NativeVideo.curtainVisible(
                false, true, true, false));
        assertTrue(NativeVideo.curtainVisible(
                false, false, false, false));
    }

    @Test public void officialYouTubeEmbedNeverAllowed() {
        // O oficial arrancado não volta por superfície nenhuma:
        // id do YouTube nunca abre embed oficial; só o embed
        // que não é do YouTube (Dailymotion) segue embutido.
        assertFalse(MeeTubeChannelRoute
                .officialEmbedAllowed("abcdefghijk"));
        assertTrue(MeeTubeChannelRoute
                .officialEmbedAllowed("dailymotion:xa50i1c"));
        assertFalse(MeeTubeChannelRoute.officialEmbedAllowed(null));
        assertFalse(MeeTubeChannelRoute.officialEmbedAllowed(""));
        assertFalse(MeeTubeChannelRoute
                .officialEmbedAllowed("dailymotion:"));
        assertFalse(MeeTubeChannelRoute
                .officialEmbedAllowed("qualquer-outro-id"));
    }

    @Test public void streamInfoLabelIsHonestResolution() {
        assertEquals("MeeTube · 4K 3840×2160",
                MeeTubeChannelRoute.streamInfoLabel(3840, 2160));
        assertEquals("MeeTube · Full HD 1920×1080",
                MeeTubeChannelRoute.streamInfoLabel(1920, 1080));
        assertEquals("MeeTube · HD 1280×720",
                MeeTubeChannelRoute.streamInfoLabel(1280, 720));
        assertEquals("MeeTube",
                MeeTubeChannelRoute.streamInfoLabel(0, 0));
    }

    @Test public void watchUrlOnlyForRealVideoIds() {
        assertEquals("https://www.youtube.com/watch?v=abcdefghijk",
                MeeTubeChannelRoute.watchUrl("abcdefghijk"));
        assertEquals("https://www.youtube.com/watch?v=aB3-_xY9z01",
                MeeTubeChannelRoute.watchUrl("aB3-_xY9z01"));
        assertEquals("", MeeTubeChannelRoute.watchUrl(null));
        assertEquals("", MeeTubeChannelRoute.watchUrl(""));
        assertEquals("", MeeTubeChannelRoute.watchUrl("curto"));
        assertEquals("", MeeTubeChannelRoute.watchUrl(
                "abcdefghijk?x=1"));
        assertEquals("", MeeTubeChannelRoute.watchUrl(
                "dailymotion:xa50i1c"));
    }

    @Test public void onlyAudibleSurfaceAsksAudioFocus() {
        // Beta148 (vídeo do Helber na beta147, mosaico de 4
        // com Gaules e TN no YouTube: um rodando, o outro
        // parado no quadro, sem erro): cada motor/página
        // pedia foco de áudio mesmo mudo e o Android pausava
        // quem perdia o foco. Em mosaico 2, 3 e 4 só a
        // quadra audível pede foco; as mudas tocam sem foco
        // e nunca são pausadas pela irmã que entra.
        for (int tiles = 2; tiles <= 4; tiles++) {
            int asking = 0;
            for (int tile = 0; tile < tiles; tile++) {
                boolean audible = tile == 0;
                if (MeeTubeChannelRoute.audioFocusFor(
                        audible, false)) asking++;
                assertEquals(audible,
                        MeeTubeChannelRoute.audioFocusFor(
                                audible, false));
            }
            assertEquals(1, asking);
        }
        // Prévia muda da home nunca pede, mesmo "audível";
        // prévia de Canais com som e tela cheia pedem.
        assertFalse(MeeTubeChannelRoute.audioFocusFor(true, true));
        assertFalse(MeeTubeChannelRoute.audioFocusFor(false, true));
        assertTrue(MeeTubeChannelRoute.audioFocusFor(true, false));
    }

    @Test public void retryWithoutFrameReusesCachedResolution() {
        // Beta149 (foto do Helber na beta148: assistiu vídeos
        // no MeeTube, voltou ao mosaico 4 e as quadras do
        // YouTube não carregavam, só áudio — Gaules preso em
        // "Carregando...", TN no freio anti-robô de 10 min):
        // sem quadro/decoder disputado não é endereço
        // recusado; retry reusa a resolução em cache em vez
        // de martelar a rota de visitante até o freio ligar.
        assertFalse(MeeTubeChannelRoute
                .freshResolutionOnRetry("sem quadro"));
        assertFalse(MeeTubeChannelRoute
                .freshResolutionOnRetry("media"));
        assertFalse(MeeTubeChannelRoute
                .freshResolutionOnRetry("player"));
        assertFalse(MeeTubeChannelRoute
                .freshResolutionOnRetry(null));
        // Beta150: só endereço expirado pede resolução
        // fresca; rede/stream reusam o cache alternando a
        // rota (numerados ↔ HLS) em vez de reperguntar.
        assertTrue(MeeTubeChannelRoute
                .freshResolutionOnRetry("expired"));
        assertFalse(MeeTubeChannelRoute
                .freshResolutionOnRetry("network"));
        assertFalse(MeeTubeChannelRoute
                .freshResolutionOnRetry("stream"));
    }

    @Test public void guestAskIsSharedAndSpaced() {
        // Beta150: cache compartilhado jovem não é
        // reperguntado por outra quadra/superfície, e a
        // pergunta ao visitante tem espaçamento global.
        assertFalse(MeeTubeChannelRoute
                .freshAskAllowed(true, 0L));
        assertFalse(MeeTubeChannelRoute.freshAskAllowed(
                true,
                MeeTubeChannelRoute.FRESH_CACHE_MIN_AGE_MS - 1));
        assertTrue(MeeTubeChannelRoute.freshAskAllowed(
                true,
                MeeTubeChannelRoute.FRESH_CACHE_MIN_AGE_MS));
        assertTrue(MeeTubeChannelRoute
                .freshAskAllowed(false, 0L));
        assertEquals(0L, MeeTubeChannelRoute
                .guestAskDelayMs(0L, 10_000L));
        assertEquals(
                MeeTubeChannelRoute.GUEST_ASK_MIN_SPACING_MS,
                MeeTubeChannelRoute
                        .guestAskDelayMs(10_000L, 10_000L));
        assertEquals(0L, MeeTubeChannelRoute.guestAskDelayMs(
                10_000L,
                10_000L
                        + MeeTubeChannelRoute
                                .GUEST_ASK_MIN_SPACING_MS));
        // Relógio para trás não segura a pergunta.
        assertEquals(0L, MeeTubeChannelRoute
                .guestAskDelayMs(10_000L, 5_000L));
    }

    @Test public void refusedCacheNeverReturns() {
        // Beta202: a condição antiga do resolvedor (OU de
        // três termos) devolvia o endereço recusado 403 pelo
        // termo "sem pedido fresco", mesmo com
        // addressesRefused e cache com menos de 60 s — a
        // beta201 dizia que cache jovem recusado nunca volta,
        // mas voltava na renovação silenciosa e no retry.
        long young = MeeTubeChannelRoute
                .FRESH_CACHE_MIN_AGE_MS - 1;
        // Recusado: nunca volta, fresco ou não, jovem ou não.
        assertFalse(MeeTubeChannelRoute
                .cachedResolutionReturned(true, 0L, false, true));
        assertFalse(MeeTubeChannelRoute
                .cachedResolutionReturned(true, young, false,
                        true));
        assertFalse(MeeTubeChannelRoute
                .cachedResolutionReturned(true, young, true,
                        true));
        assertFalse(MeeTubeChannelRoute
                .cachedResolutionReturned(true, 3_600_000L,
                        false, true));
        // Sem recusa: pedido comum reusa o cache válido;
        // pedido fresco só repergunta depois do minuto.
        assertTrue(MeeTubeChannelRoute
                .cachedResolutionReturned(true, young, false,
                        false));
        assertTrue(MeeTubeChannelRoute
                .cachedResolutionReturned(true, 3_600_000L,
                        false, false));
        assertTrue(MeeTubeChannelRoute
                .cachedResolutionReturned(true, young, true,
                        false));
        assertFalse(MeeTubeChannelRoute
                .cachedResolutionReturned(true,
                        MeeTubeChannelRoute
                                .FRESH_CACHE_MIN_AGE_MS,
                        true, false));
        // Sem cache, nada volta.
        assertFalse(MeeTubeChannelRoute
                .cachedResolutionReturned(false, 0L, false,
                        false));
    }

    @Test public void playingTileRenewsSilently() {
        // Beta151 (fotos do Helber na beta150: overlay
        // "Reconectando no motor…" sobre C5N/Gaules 1 com o
        // vídeo tocando atrás, mosaico travando): quadra que
        // já tocava renova invisível e imediata; sintonia
        // fria mantém espera espaçada e visível.
        assertTrue(MeeTubeChannelRoute.silentRenewal(
                "expired", true));
        assertTrue(MeeTubeChannelRoute.silentRenewal(
                "network", true));
        assertTrue(MeeTubeChannelRoute.silentRenewal(
                "stream", true));
        assertFalse(MeeTubeChannelRoute.silentRenewal(
                "expired", false));
        assertFalse(MeeTubeChannelRoute.silentRenewal(
                "bot-check", true));
        assertEquals(0L, MeeTubeChannelRoute
                .engineRetryDelayMs("expired", 0, true));
        assertEquals(5_000L, MeeTubeChannelRoute
                .engineRetryDelayMs("expired", 0, false));
        assertEquals(15_000L, MeeTubeChannelRoute
                .engineRetryDelayMs("expired", 1, true));
        // Endereço recusado nunca volta pelo cache jovem.
        assertTrue(MeeTubeChannelRoute.freshAskAllowed(
                true, 0L, true));
        assertFalse(MeeTubeChannelRoute.freshAskAllowed(
                true, 0L, false));
        // Renovação urgente não dorme no espaçamento nem
        // atrás da falha compartilhada por 30 s.
        assertEquals(0L, MeeTubeChannelRoute.guestAskDelayMs(
                10_000L, 10_000L, true));
        assertEquals(
                MeeTubeChannelRoute.GUEST_ASK_MIN_SPACING_MS,
                MeeTubeChannelRoute.guestAskDelayMs(
                        10_000L, 10_000L, false));
        assertFalse(MeeTubeChannelRoute.sharedFailureBlocks(
                6_000L, true));
        assertTrue(MeeTubeChannelRoute.sharedFailureBlocks(
                6_000L, false));
        assertTrue(MeeTubeChannelRoute.sharedFailureBlocks(
                4_000L, true));
    }

    @Test public void nextLiveOnlyWhenSnapshotNamesAnother() {
        // Beta218/beta20 (Helber: CNN Brasil terminava o
        // jornal e parava): o próximo jornal só sintoniza
        // quando o snapshot nomeia outro vídeo; o encerrado
        // nunca resintoniza nem repergunta o visitante.
        assertFalse(MeeTubeChannelRoute.nextLiveReady(
                "abcdefghijk", "abcdefghijk"));
        assertTrue(MeeTubeChannelRoute.nextLiveReady(
                "abcdefghijk", "lmnopqrstuv"));
        assertFalse(MeeTubeChannelRoute.nextLiveReady(
                "abcdefghijk", ""));
        assertFalse(MeeTubeChannelRoute.nextLiveReady(
                "abcdefghijk", null));
        assertEquals(-1L, MeeTubeChannelRoute
                .engineRetryDelayMs("live encerrada", 0, true));
    }

    @Test public void artworkUsesLiveThumbnail() {
        assertEquals("https://i.ytimg.com/vi/abcdefghijk/hqdefault.jpg",
                MeeTubeChannelRoute.artworkUrl("abcdefghijk", "logo"));
        assertEquals("logo",
                MeeTubeChannelRoute.artworkUrl("", "logo"));
    }
}
