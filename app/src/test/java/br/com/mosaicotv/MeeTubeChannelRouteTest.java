package br.com.mosaicotv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Rota MeeTube num canal só (beta126): a TN da Argentina em tela
 * cheia abre no MeeTube embutido para o Helber comparar com o
 * player oficial dos canais do YouTube. Nenhum outro canal muda,
 * e a própria TN no mosaico/prévia segue no player oficial.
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
        // Mosaico 2/3/4: sem tela cheia, sem rota.
        assertFalse(MeeTubeChannelRoute.shouldRoute(
                "AR:TN", true, false, false));
        // Prévia da home/Canais: nunca abre o cliente inteiro.
        assertFalse(MeeTubeChannelRoute.shouldRoute(
                "AR:TN", true, true, true));
        // Sem live embutida do YouTube não há o que abrir.
        assertFalse(MeeTubeChannelRoute.shouldRoute(
                "AR:TN", false, true, false));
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
