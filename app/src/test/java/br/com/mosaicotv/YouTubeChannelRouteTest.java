package br.com.mosaicotv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;


/**
 * Todos os canais do YouTube no motor do YouTube (beta129,
 * decisão do Helber depois da prova da TN na beta128): tela
 * cheia, quadra do mosaico, prévia da home e prévia de Canais.
 * Embed que não é do YouTube (Dailymotion) e sinal sem live
 * embutida seguem no player de sempre. O player oficial do
 * YouTube foi arrancado na beta135: falha do motor tenta de
 * novo sem teto, nascendo na cabeça da live.
 */
public class YouTubeChannelRouteTest {

    @Test public void everyYouTubeLiveRoutesToYouTube() {
        assertTrue(YouTubeChannelRoute.isYouTubeVideoId("abcdefghijk"));
        assertTrue(YouTubeChannelRoute.shouldRoute(
                "abcdefghijk", true, true, false));
        assertTrue(YouTubeChannelRoute.shouldRouteTile(
                "abcdefghijk", true));
        assertTrue(YouTubeChannelRoute.shouldRouteHomePreview(
                "abcdefghijk", true));
        assertTrue(YouTubeChannelRoute.shouldRouteBrowserPreview(
                "abcdefghijk", true));
    }

    @Test public void nonYouTubeEmbedStaysOnEmbeddedPlayer() {
        assertFalse(YouTubeChannelRoute.isYouTubeVideoId(
                "dailymotion:xa50i1c"));
        assertFalse(YouTubeChannelRoute.shouldRoute(
                "dailymotion:xa50i1c", true, true, false));
        assertFalse(YouTubeChannelRoute.shouldRouteTile(
                "dailymotion:xa50i1c", true));
        assertFalse(YouTubeChannelRoute.shouldRouteHomePreview(
                "dailymotion:xa50i1c", true));
        assertFalse(YouTubeChannelRoute.shouldRouteBrowserPreview(
                "dailymotion:xa50i1c", true));
        assertFalse(YouTubeChannelRoute.shouldRoute(
                null, true, true, false));
        assertFalse(YouTubeChannelRoute.shouldRoute(
                "", true, true, false));
    }

    @Test public void surfacesKeepTheirOwnRoute() {
        // Mosaico 2/3/4: sem rota de tela cheia, mas a quadra
        // roda no motor sem página.
        assertFalse(YouTubeChannelRoute.shouldRoute(
                "abcdefghijk", true, false, false));
        // Prévia nunca abre a rota de tela cheia.
        assertFalse(YouTubeChannelRoute.shouldRoute(
                "abcdefghijk", true, true, true));
        // Sem live embutida do YouTube não há o que abrir.
        assertFalse(YouTubeChannelRoute.shouldRoute(
                "abcdefghijk", false, true, false));
        assertFalse(YouTubeChannelRoute.shouldRouteTile(
                "abcdefghijk", false));
        assertFalse(YouTubeChannelRoute.shouldRouteHomePreview(
                "abcdefghijk", false));
        assertFalse(YouTubeChannelRoute.shouldRouteBrowserPreview(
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
        assertEquals(5_000L, YouTubeChannelRoute
                .engineRetryDelayMs("media", 0));
        assertEquals(15_000L, YouTubeChannelRoute
                .engineRetryDelayMs("stream", 1));
        assertEquals(30_000L, YouTubeChannelRoute
                .engineRetryDelayMs("network", 2));
        assertEquals(60_000L, YouTubeChannelRoute
                .engineRetryDelayMs("media", 3));
        assertEquals(60_000L, YouTubeChannelRoute
                .engineRetryDelayMs("media", 4));
        assertEquals(60_000L, YouTubeChannelRoute
                .engineRetryDelayMs("expired", 50));
        // Proteção/live encerrada/anti-robô/login não repetem
        // no motor: a reserva é o HLS/DASH aprovado, a página
        // de emergência em tela cheia ou o fim do freio.
        assertEquals(-1L, YouTubeChannelRoute
                .engineRetryDelayMs("protection", 0));
        assertEquals(-1L, YouTubeChannelRoute
                .engineRetryDelayMs("live encerrada", 0));
        assertEquals(-1L, YouTubeChannelRoute
                .engineRetryDelayMs("bot-check", 0));
        assertEquals(-1L, YouTubeChannelRoute
                .engineRetryDelayMs("login-required", 0));
    }

    @Test public void blackScreenAlternatesRouteWithWatchdog() {
        // Beta136 (fotos do Helber: C5N/TN/A24 pretos com selo
        // YouTube na beta135): primeira sintonia pelos formatos
        // numerados; sem quadro, a seguinte pelo HLS da mesma
        // live, alternando — nunca preto para sempre numa rota
        // só, e o vigia do primeiro quadro tem prazo finito.
        assertFalse(YouTubeChannelRoute.preferHlsOnAttempt(0));
        assertTrue(YouTubeChannelRoute.preferHlsOnAttempt(1));
        assertFalse(YouTubeChannelRoute.preferHlsOnAttempt(2));
        assertTrue(YouTubeChannelRoute.preferHlsOnAttempt(3));
        assertTrue(YouTubeChannelRoute.FIRST_FRAME_WATCHDOG_MS
                > 0);
        assertTrue(YouTubeChannelRoute.FIRST_FRAME_WATCHDOG_MS
                <= 30_000L);
    }

    @Test public void tileCapsFpsAndDiagNamesRoute() {
        // Beta156 (Helber na beta155: "continua igual"):
        // quadra nasce 720p30 e o estado diz rota/formato.
        assertEquals(30, YouTubeChannelRoute
                .fpsCapForHeight(720));
        assertEquals(30, YouTubeChannelRoute
                .fpsCapForHeight(480));
        assertEquals(0, YouTubeChannelRoute
                .fpsCapForHeight(2160));
        assertEquals("motor HLS · teto 720p30",
                YouTubeChannelRoute.loadDiag(
                        true, 720, 0, 0, 0, ""));
        assertEquals("motor itag 136 · 720p30 avc",
                YouTubeChannelRoute.loadDiag(false, 720, 136,
                        720, 30, "video/mp4; codecs=\"avc1\""));
    }

    @Test public void guestLadderIsVisionOsThenProducerOnly() {
        // Beta138 (foto do Helber na beta137: LOGIN_REQUIRED na
        // tentativa 5): a escada de visitante é só a do próprio
        // YouTube — VISIONOS, depois IOS_PRODUCER para o que o
        // VISIONOS recusa. ANDROID/IOS fora: o IOS recusa
        // visitante mesmo em rede limpa e era o erro dele que a
        // beta137 mostrava, escondendo a causa real.
        assertEquals(2, YouTubeChannelRoute.guestClientCount());
        assertEquals("VISIONOS",
                YouTubeChannelRoute.guestClientName(0));
        assertEquals("IOS_PRODUCER",
                YouTubeChannelRoute.guestClientName(1));
        assertEquals("", YouTubeChannelRoute.guestClientName(2));
        assertEquals("", YouTubeChannelRoute.guestClientName(3));
        // Teto de altura continua descendo nas tentativas.
        assertEquals(2160, YouTubeChannelRoute
                .heightCapOnAttempt(2160, 0));
        assertEquals(720, YouTubeChannelRoute
                .heightCapOnAttempt(2160, 2));
        assertEquals(480, YouTubeChannelRoute
                .heightCapOnAttempt(2160, 4));
        assertEquals(720, YouTubeChannelRoute
                .heightCapOnAttempt(720, 0));
    }

    @Test public void botCheckIsSeparatedFromLoginRequired() {
        // LOGIN_REQUIRED sozinho também é idade/membros: quem
        // separa o anti-robô é o motivo, descartado pela
        // beta137 no parse.
        assertTrue(YouTubeChannelRoute.isBotCheck(
                "LOGIN_REQUIRED",
                "Sign in to confirm you're not a bot"));
        assertFalse(YouTubeChannelRoute.isBotCheck(
                "LOGIN_REQUIRED",
                "This video may be inappropriate for some users"));
        assertFalse(YouTubeChannelRoute.isBotCheck(
                "UNPLAYABLE", "bot"));
        assertFalse(YouTubeChannelRoute.isBotCheck(
                "LOGIN_REQUIRED", null));
        assertTrue(YouTubeChannelRoute
                .isLoginRequired("LOGIN_REQUIRED"));
        assertFalse(YouTubeChannelRoute.isLoginRequired("OK"));
    }

    @Test public void botBrakeWaitsTenWithoutEscalating() {
        // Beta150 (foto do Helber na beta149: C5N esperando
        // 19 min): o freio não dobra mais — a sondagem é uma
        // pergunta só, espaçada e compartilhada, escalar só
        // deixava a quadra morta mais tempo.
        assertEquals(600_000L,
                YouTubeChannelRoute.nextBotWaitMs(0, 0));
        assertEquals(600_000L,
                YouTubeChannelRoute.nextBotWaitMs(600_000L, 0));
        assertEquals(600_000L,
                YouTubeChannelRoute.nextBotWaitMs(1_200_000L, 0));
        assertEquals(600_000L,
                YouTubeChannelRoute.nextBotWaitMs(3_600_000L, 0));
        assertEquals(600_000L,
                YouTubeChannelRoute.nextBotWaitMs(3_600_000L, 1));
        // Freio escalado persistido por versão antiga é
        // cortado no teto atual ao ser relido.
        assertEquals(600_000L,
                YouTubeChannelRoute.clampBotWaitMs(1_200_000L));
        assertEquals(300_000L,
                YouTubeChannelRoute.clampBotWaitMs(300_000L));
        assertEquals(0L,
                YouTubeChannelRoute.clampBotWaitMs(0L));
        // Restante honesto; relógio para trás não segura.
        assertEquals(600_000L, YouTubeChannelRoute
                .botWaitRemainingMs(1_000L, 600_000L, 1_000L));
        assertEquals(300_000L, YouTubeChannelRoute
                .botWaitRemainingMs(1_000L, 600_000L, 301_000L));
        assertEquals(0L, YouTubeChannelRoute
                .botWaitRemainingMs(1_000L, 600_000L, 601_000L));
        assertEquals(0L, YouTubeChannelRoute
                .botWaitRemainingMs(1_000L, 600_000L, 500L));
        assertEquals("10 min",
                YouTubeChannelRoute.botWaitLabel(600_000L));
        assertEquals("1 min",
                YouTubeChannelRoute.botWaitLabel(30_000L));
        assertEquals("agora",
                YouTubeChannelRoute.botWaitLabel(0L));
        assertEquals("10:00",
                YouTubeChannelRoute.botCountdownLabel(600_000L));
        assertEquals("0:01",
                YouTubeChannelRoute.botCountdownLabel(1L));
    }

    @Test public void pageFallbackOnlyFullscreenWithoutHls() {
        // Emergência beta138: página em tela cheia só sem HLS
        // aprovado e só em recusa anti-robô/login.
        assertTrue(YouTubeChannelRoute.shouldOpenCobaltFallback(
                true, false, true));
        assertFalse(YouTubeChannelRoute.shouldOpenCobaltFallback(
                false, false, true));
        assertFalse(YouTubeChannelRoute.shouldOpenCobaltFallback(
                true, true, true));
        assertFalse(YouTubeChannelRoute.shouldOpenCobaltFallback(
                true, false, false));
    }




    @Test public void officialYouTubeEmbedNeverAllowed() {
        // O oficial arrancado não volta por superfície nenhuma:
        // id do YouTube nunca abre embed oficial; só o embed
        // que não é do YouTube (Dailymotion) segue embutido.
        assertFalse(YouTubeChannelRoute
                .officialEmbedAllowed("abcdefghijk"));
        assertTrue(YouTubeChannelRoute
                .officialEmbedAllowed("dailymotion:xa50i1c"));
        assertFalse(YouTubeChannelRoute.officialEmbedAllowed(null));
        assertFalse(YouTubeChannelRoute.officialEmbedAllowed(""));
        assertFalse(YouTubeChannelRoute
                .officialEmbedAllowed("dailymotion:"));
        assertFalse(YouTubeChannelRoute
                .officialEmbedAllowed("qualquer-outro-id"));
    }

    @Test public void streamInfoLabelIsHonestResolution() {
        assertEquals("YouTube · 4K 3840×2160",
                YouTubeChannelRoute.streamInfoLabel(3840, 2160));
        assertEquals("YouTube · Full HD 1920×1080",
                YouTubeChannelRoute.streamInfoLabel(1920, 1080));
        assertEquals("YouTube · HD 1280×720",
                YouTubeChannelRoute.streamInfoLabel(1280, 720));
        assertEquals("YouTube",
                YouTubeChannelRoute.streamInfoLabel(0, 0));
    }

    @Test public void watchUrlOnlyForRealVideoIds() {
        // Beta226/beta27 (foto Helber beta26: toque na quadra
        // anti-robô abria a home do YouTube com popup de
        // update, não a live): o data do Intent é deep link
        // entregue ao web app, não a URL carregada; a rota
        // interna tv#/watch tem path /tv e o v no fragmento,
        // então o parser tratava como lançamento sem conteúdo.
        // O formato que ele reconhece é o canônico watch?v=.
        assertEquals("https://www.youtube.com/watch?v=abcdefghijk",
                YouTubeChannelRoute.watchUrl("abcdefghijk"));
        assertEquals("https://www.youtube.com/watch?v=aB3-_xY9z01",
                YouTubeChannelRoute.watchUrl("aB3-_xY9z01"));
        assertEquals("", YouTubeChannelRoute.watchUrl(null));
        assertEquals("", YouTubeChannelRoute.watchUrl(""));
        assertEquals("", YouTubeChannelRoute.watchUrl("curto"));
        assertEquals("", YouTubeChannelRoute.watchUrl(
                "abcdefghijk?x=1"));
        assertEquals("", YouTubeChannelRoute.watchUrl(
                "dailymotion:xa50i1c"));
    }

    @Test public void cobaltUrlParamsSkipHyphenIds() {
        // url_params v=<id> faz a página nascer no vídeo no
        // cold start, mas o filtro do Cobalt descarta hífen
        // em silêncio: id com hífen não vai no extra (quem
        // segura é deep link + script de guarda).
        CharSequence[] params = YouTubeChannelRoute
                .cobaltUrlParams("abcdefghijk");
        assertEquals(1, params.length);
        assertEquals("v=abcdefghijk", params[0].toString());
        assertEquals("v=aB3_xY9z01Q", YouTubeChannelRoute
                .cobaltUrlParams("aB3_xY9z01Q")[0].toString());
        org.junit.Assert.assertNull(YouTubeChannelRoute
                .cobaltUrlParams("aB3-_xY9z01"));
        org.junit.Assert.assertNull(YouTubeChannelRoute
                .cobaltUrlParams(null));
        org.junit.Assert.assertNull(YouTubeChannelRoute
                .cobaltUrlParams("curto"));
    }

    @Test public void cobaltGuardScriptKillsUpdaterAndNavigates() {
        String guard = YouTubeChannelRoute
                .cobaltGuardScript("abcdefghijk", true);
        // Config do TizenTube semeada sem updater, sem
        // boas-vindas e sem reload-home: embutido, o
        // GetVersion devolve a versão do Mosaico e o popup
        // "Update Available" nascia em toda abertura.
        assertTrue(guard.contains("ytaf-configuration"));
        assertTrue(guard.contains("c.enableUpdater=false"));
        assertTrue(guard.contains("c.showWelcomeToast=false"));
        assertTrue(guard.contains(
                "c.reloadHomeOnStartup=false"));
        // Nesta abertura, a consulta de release responde a
        // própria versão: modal nenhum, toast nenhum.
        assertTrue(guard.contains(
                "api.github.com/repos/reisxd/"
                        + "TizenTubeCobalt/releases/latest"));
        assertTrue(guard.contains("GetVersion()"));
        // Navegação segura a rota na live pedida.
        assertTrue(guard.contains(
                "location.hash='/watch?v=abcdefghijk'"));
        // Sem navegação, o script não mexe na rota (não
        // arranca o Helber de volta depois de abrir).
        String noNav = YouTubeChannelRoute
                .cobaltGuardScript("abcdefghijk", false);
        assertTrue(!noNav.contains("location.hash="));
        // Id inválido nunca vira rota inventada, mas a
        // guarda do popup continua valendo.
        String invalid = YouTubeChannelRoute
                .cobaltGuardScript("curto';alert(1);//", true);
        assertTrue(!invalid.contains("location.hash="));
        assertTrue(!invalid.contains("alert(1)"));
        assertTrue(invalid.contains("c.enableUpdater=false"));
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
                if (YouTubeChannelRoute.audioFocusFor(
                        audible, false)) asking++;
                assertEquals(audible,
                        YouTubeChannelRoute.audioFocusFor(
                                audible, false));
            }
            assertEquals(1, asking);
        }
        // Prévia muda da home nunca pede, mesmo "audível";
        // prévia de Canais com som e tela cheia pedem.
        assertFalse(YouTubeChannelRoute.audioFocusFor(true, true));
        assertFalse(YouTubeChannelRoute.audioFocusFor(false, true));
        assertTrue(YouTubeChannelRoute.audioFocusFor(true, false));
    }

    @Test public void retryWithoutFrameReusesCachedResolution() {
        // Beta149 (foto do Helber na beta148: assistiu vídeos
        // no YouTube, voltou ao mosaico 4 e as quadras do
        // YouTube não carregavam, só áudio — Gaules preso em
        // "Carregando...", TN no freio anti-robô de 10 min):
        // sem quadro/decoder disputado não é endereço
        // recusado; retry reusa a resolução em cache em vez
        // de martelar a rota de visitante até o freio ligar.
        assertFalse(YouTubeChannelRoute
                .freshResolutionOnRetry("sem quadro"));
        assertFalse(YouTubeChannelRoute
                .freshResolutionOnRetry("media"));
        assertFalse(YouTubeChannelRoute
                .freshResolutionOnRetry("player"));
        assertFalse(YouTubeChannelRoute
                .freshResolutionOnRetry(null));
        // Beta150: só endereço expirado pede resolução
        // fresca; rede/stream reusam o cache alternando a
        // rota (numerados ↔ HLS) em vez de reperguntar.
        assertTrue(YouTubeChannelRoute
                .freshResolutionOnRetry("expired"));
        assertFalse(YouTubeChannelRoute
                .freshResolutionOnRetry("network"));
        assertFalse(YouTubeChannelRoute
                .freshResolutionOnRetry("stream"));
    }

    @Test public void guestAskIsSharedAndSpaced() {
        // Beta150: cache compartilhado jovem não é
        // reperguntado por outra quadra/superfície, e a
        // pergunta ao visitante tem espaçamento global.
        assertFalse(YouTubeChannelRoute
                .freshAskAllowed(true, 0L));
        assertFalse(YouTubeChannelRoute.freshAskAllowed(
                true,
                YouTubeChannelRoute.FRESH_CACHE_MIN_AGE_MS - 1));
        assertTrue(YouTubeChannelRoute.freshAskAllowed(
                true,
                YouTubeChannelRoute.FRESH_CACHE_MIN_AGE_MS));
        assertTrue(YouTubeChannelRoute
                .freshAskAllowed(false, 0L));
        assertEquals(0L, YouTubeChannelRoute
                .guestAskDelayMs(0L, 10_000L));
        assertEquals(
                YouTubeChannelRoute.GUEST_ASK_MIN_SPACING_MS,
                YouTubeChannelRoute
                        .guestAskDelayMs(10_000L, 10_000L));
        assertEquals(0L, YouTubeChannelRoute.guestAskDelayMs(
                10_000L,
                10_000L
                        + YouTubeChannelRoute
                                .GUEST_ASK_MIN_SPACING_MS));
        // Relógio para trás não segura a pergunta.
        assertEquals(0L, YouTubeChannelRoute
                .guestAskDelayMs(10_000L, 5_000L));
    }

    @Test public void refusedCacheNeverReturns() {
        // Beta202: a condição antiga do resolvedor (OU de
        // três termos) devolvia o endereço recusado 403 pelo
        // termo "sem pedido fresco", mesmo com
        // addressesRefused e cache com menos de 60 s — a
        // beta201 dizia que cache jovem recusado nunca volta,
        // mas voltava na renovação silenciosa e no retry.
        long young = YouTubeChannelRoute
                .FRESH_CACHE_MIN_AGE_MS - 1;
        // Recusado: nunca volta, fresco ou não, jovem ou não.
        assertFalse(YouTubeChannelRoute
                .cachedResolutionReturned(true, 0L, false, true));
        assertFalse(YouTubeChannelRoute
                .cachedResolutionReturned(true, young, false,
                        true));
        assertFalse(YouTubeChannelRoute
                .cachedResolutionReturned(true, young, true,
                        true));
        assertFalse(YouTubeChannelRoute
                .cachedResolutionReturned(true, 3_600_000L,
                        false, true));
        // Sem recusa: pedido comum reusa o cache válido;
        // pedido fresco só repergunta depois do minuto.
        assertTrue(YouTubeChannelRoute
                .cachedResolutionReturned(true, young, false,
                        false));
        assertTrue(YouTubeChannelRoute
                .cachedResolutionReturned(true, 3_600_000L,
                        false, false));
        assertTrue(YouTubeChannelRoute
                .cachedResolutionReturned(true, young, true,
                        false));
        assertFalse(YouTubeChannelRoute
                .cachedResolutionReturned(true,
                        YouTubeChannelRoute
                                .FRESH_CACHE_MIN_AGE_MS,
                        true, false));
        // Sem cache, nada volta.
        assertFalse(YouTubeChannelRoute
                .cachedResolutionReturned(false, 0L, false,
                        false));
    }

    @Test public void playingTileRenewsSilently() {
        // Beta151 (fotos do Helber na beta150: overlay
        // "Reconectando no motor…" sobre C5N/Gaules 1 com o
        // vídeo tocando atrás, mosaico travando): quadra que
        // já tocava renova invisível e imediata; sintonia
        // fria mantém espera espaçada e visível.
        assertTrue(YouTubeChannelRoute.silentRenewal(
                "expired", true));
        assertTrue(YouTubeChannelRoute.silentRenewal(
                "network", true));
        assertTrue(YouTubeChannelRoute.silentRenewal(
                "stream", true));
        assertFalse(YouTubeChannelRoute.silentRenewal(
                "expired", false));
        assertFalse(YouTubeChannelRoute.silentRenewal(
                "bot-check", true));
        assertEquals(0L, YouTubeChannelRoute
                .engineRetryDelayMs("expired", 0, true));
        assertEquals(5_000L, YouTubeChannelRoute
                .engineRetryDelayMs("expired", 0, false));
        assertEquals(15_000L, YouTubeChannelRoute
                .engineRetryDelayMs("expired", 1, true));
        // Endereço recusado nunca volta pelo cache jovem.
        assertTrue(YouTubeChannelRoute.freshAskAllowed(
                true, 0L, true));
        assertFalse(YouTubeChannelRoute.freshAskAllowed(
                true, 0L, false));
        // Renovação urgente não dorme no espaçamento nem
        // atrás da falha compartilhada por 30 s.
        assertEquals(0L, YouTubeChannelRoute.guestAskDelayMs(
                10_000L, 10_000L, true));
        assertEquals(
                YouTubeChannelRoute.GUEST_ASK_MIN_SPACING_MS,
                YouTubeChannelRoute.guestAskDelayMs(
                        10_000L, 10_000L, false));
        assertFalse(YouTubeChannelRoute.sharedFailureBlocks(
                6_000L, true));
        assertTrue(YouTubeChannelRoute.sharedFailureBlocks(
                6_000L, false));
        assertTrue(YouTubeChannelRoute.sharedFailureBlocks(
                4_000L, true));
    }

    @Test public void nextLiveOnlyWhenSnapshotNamesAnother() {
        // Beta218/beta20 (Helber: CNN Brasil terminava o
        // jornal e parava): o próximo jornal só sintoniza
        // quando o snapshot nomeia outro vídeo; o encerrado
        // nunca resintoniza nem repergunta o visitante.
        assertFalse(YouTubeChannelRoute.nextLiveReady(
                "abcdefghijk", "abcdefghijk"));
        assertTrue(YouTubeChannelRoute.nextLiveReady(
                "abcdefghijk", "lmnopqrstuv"));
        assertFalse(YouTubeChannelRoute.nextLiveReady(
                "abcdefghijk", ""));
        assertFalse(YouTubeChannelRoute.nextLiveReady(
                "abcdefghijk", null));
        assertEquals(-1L, YouTubeChannelRoute
                .engineRetryDelayMs("live encerrada", 0, true));
    }

    @Test public void artworkUsesLiveThumbnail() {
        assertEquals("https://i.ytimg.com/vi/abcdefghijk/hqdefault.jpg",
                YouTubeChannelRoute.artworkUrl("abcdefghijk", "logo"));
        assertEquals("logo",
                YouTubeChannelRoute.artworkUrl("", "logo"));
    }
}
