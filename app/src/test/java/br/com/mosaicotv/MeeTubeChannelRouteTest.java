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
 * embutida seguem no player de sempre.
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

    @Test public void nonYouTubeEmbedStaysOnOfficialPlayer() {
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

    @Test public void engineFailureRetriesBeforeOfficialFallback() {
        assertEquals(3_000L, MeeTubeChannelRoute
                .engineRetryDelayMs("media", 0));
        assertEquals(8_000L, MeeTubeChannelRoute
                .engineRetryDelayMs("stream", 1));
        assertEquals(3_000L, MeeTubeChannelRoute
                .engineRetryDelayMs("network", 0));
        assertEquals(-1L, MeeTubeChannelRoute
                .engineRetryDelayMs("media", 2));
        assertEquals(-1L, MeeTubeChannelRoute
                .engineRetryDelayMs("protection", 0));
        assertEquals(-1L, MeeTubeChannelRoute
                .engineRetryDelayMs("live encerrada", 0));
    }

    @Test public void officialFallbackReturnsToEngine() {
        // Rota perdida sem falha: volta na hora.
        assertTrue(MeeTubeChannelRoute.shouldReturnToEngine(
                true, true, false, 0, 0));
        // Mesma live que caiu: só após o resfriamento.
        assertFalse(MeeTubeChannelRoute.shouldReturnToEngine(
                true, true, true, 1, 10_000L));
        assertTrue(MeeTubeChannelRoute.shouldReturnToEngine(
                true, true, true, 1, 45_000L));
        // Teto de quedas seguidas: sem loop de tela preta.
        assertFalse(MeeTubeChannelRoute.shouldReturnToEngine(
                true, true, true, 4, 600_000L));
        // Sem player oficial ou sem rota, nada a devolver.
        assertFalse(MeeTubeChannelRoute.shouldReturnToEngine(
                false, true, false, 0, 0));
        assertFalse(MeeTubeChannelRoute.shouldReturnToEngine(
                true, false, false, 0, 0));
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
