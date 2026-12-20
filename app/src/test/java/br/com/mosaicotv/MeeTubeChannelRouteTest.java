package br.com.mosaicotv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Rota MeeTube num canal só (beta126): a TN da Argentina em tela
 * cheia abre no MeeTube embutido para o Helber comparar com o
 * player oficial dos canais do YouTube. Nenhum outro canal muda;
 * desde a beta128 a TN roda no motor sem página em tela cheia,
 * quadra do mosaico e prévia grande da home.
 */
public class MeeTubeChannelRouteTest {

    @Test public void tnFullscreenEmbeddedRoutesToMeeTube() {
        assertTrue(MeeTubeChannelRoute.isTestChannel("AR:TN"));
        assertTrue(MeeTubeChannelRoute.shouldRoute(
                "AR:TN", true, true, false));
    }

    @Test public void otherChannelsStayOnOfficialPlayer() {
        assertFalse(MeeTubeChannelRoute.isTestChannel("AR:C5N"));
        assertFalse(MeeTubeChannelRoute.isTestChannel("BR:CNN Brasil"));
        assertFalse(MeeTubeChannelRoute.isTestChannel(null));
        assertFalse(MeeTubeChannelRoute.shouldRoute(
                "AR:C5N", true, true, false));
        assertFalse(MeeTubeChannelRoute.shouldRoute(
                null, true, true, false));
    }

    @Test public void tnInMosaicOrPreviewStaysOfficial() {
        // Mosaico 2/3/4: sem rota de tela cheia, mas a quadra
        // roda no motor sem página (beta128).
        assertFalse(MeeTubeChannelRoute.shouldRoute(
                "AR:TN", true, false, false));
        assertTrue(MeeTubeChannelRoute.shouldRouteTile(
                "AR:TN", true));
        assertFalse(MeeTubeChannelRoute.shouldRouteTile(
                "AR:C5N", true));
        assertFalse(MeeTubeChannelRoute.shouldRouteTile(
                "AR:TN", false));
        // Prévia de Canais: nunca abre o cliente inteiro.
        assertFalse(MeeTubeChannelRoute.shouldRoute(
                "AR:TN", true, true, true));
        // Sem live embutida do YouTube não há o que abrir.
        assertFalse(MeeTubeChannelRoute.shouldRoute(
                "AR:TN", false, true, false));
    }

    @Test public void tnHomePreviewRoutesToMeeTube() {
        // Beta128: "Continuar assistindo" com a TN não pode voltar
        // ao player oficial só por estar na home.
        assertTrue(MeeTubeChannelRoute.shouldRouteHomePreview(
                "AR:TN", true));
        assertFalse(MeeTubeChannelRoute.shouldRouteHomePreview(
                "AR:TN", false));
        assertFalse(MeeTubeChannelRoute.shouldRouteHomePreview(
                "BR:CNN Brasil", true));
        assertFalse(MeeTubeChannelRoute.shouldRouteHomePreview(
                null, true));
    }

    @Test public void streamInfoLabelIsHonestResolution() {
        // Selo só com o tamanho real decodificado: 4K de verdade
        // aparece 4K, 1080p não vira 4K e desconhecido não inventa.
        assertEquals("MeeTube · teste · 4K 3840×2160",
                MeeTubeChannelRoute.streamInfoLabel(3840, 2160));
        assertEquals("MeeTube · teste · Full HD 1920×1080",
                MeeTubeChannelRoute.streamInfoLabel(1920, 1080));
        assertEquals("MeeTube · teste · HD 1280×720",
                MeeTubeChannelRoute.streamInfoLabel(1280, 720));
        assertEquals("MeeTube · teste",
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
