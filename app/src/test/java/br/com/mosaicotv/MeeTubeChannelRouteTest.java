package br.com.mosaicotv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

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
        // com resolução fresca na cabeça da live.
        assertEquals(1_000L, MeeTubeChannelRoute
                .engineRetryDelayMs("media", 0));
        assertEquals(2_000L, MeeTubeChannelRoute
                .engineRetryDelayMs("stream", 1));
        assertEquals(4_000L, MeeTubeChannelRoute
                .engineRetryDelayMs("network", 2));
        assertEquals(8_000L, MeeTubeChannelRoute
                .engineRetryDelayMs("media", 3));
        assertEquals(15_000L, MeeTubeChannelRoute
                .engineRetryDelayMs("media", 4));
        assertEquals(15_000L, MeeTubeChannelRoute
                .engineRetryDelayMs("expired", 50));
        // Proteção/live encerrada não repetem no motor: a
        // reserva é o HLS/DASH aprovado ou a live nova.
        assertEquals(-1L, MeeTubeChannelRoute
                .engineRetryDelayMs("protection", 0));
        assertEquals(-1L, MeeTubeChannelRoute
                .engineRetryDelayMs("live encerrada", 0));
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

    @Test public void reconnectRotatesClientAndHeight() {
        // Beta137 (fotos do Helber: home/tela cheia presas em
        // "Reconectando no motor…" na beta136): cada tentativa
        // começa por outro cliente de resolução e desce o
        // teto de altura, em vez de repetir a mesma recusa.
        assertEquals(0, MeeTubeChannelRoute
                .resolverClientOnAttempt(0));
        assertEquals(1, MeeTubeChannelRoute
                .resolverClientOnAttempt(1));
        assertEquals(2, MeeTubeChannelRoute
                .resolverClientOnAttempt(2));
        assertEquals(3, MeeTubeChannelRoute
                .resolverClientOnAttempt(3));
        assertEquals(0, MeeTubeChannelRoute
                .resolverClientOnAttempt(4));
        assertEquals(2160, MeeTubeChannelRoute
                .heightCapOnAttempt(2160, 0));
        assertEquals(720, MeeTubeChannelRoute
                .heightCapOnAttempt(2160, 2));
        assertEquals(480, MeeTubeChannelRoute
                .heightCapOnAttempt(2160, 4));
        assertEquals(720, MeeTubeChannelRoute
                .heightCapOnAttempt(720, 0));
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
}
