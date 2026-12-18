package br.com.mosaicotv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Tela Canais abre na lista do canal tocando — nunca sempre
 * na primeira lista (Portugal), defeito relatado 2026-12-18.
 */
public class BrowserOpenTargetTest {
    private static final int GAULES = 7;

    @Test public void iptvChannelOpensItsOwnList() {
        // Fonte IPTV índice 3 (não a primeira): coleção 3+2.
        assertEquals(5, BrowserOpenTarget.initialCollection(
                false, "https://lista.example/br.m3u", 3, -1,
                GAULES, false));
    }

    @Test public void internationalOpensItsCountry() {
        assertEquals(11, BrowserOpenTarget.initialCollection(
                false, "news:BR:CNN Brasil", -1, 11, GAULES,
                false));
        assertEquals(9, BrowserOpenTarget.initialCollection(
                false, "news:PT:SIC Notícias", -1, 9, GAULES,
                false));
    }

    @Test public void countryGroupedAndFavoritesAndGaules() {
        // Agrupado por país: coleção do país, não a fonte.
        assertEquals(10, BrowserOpenTarget.initialCollection(
                false, "https://iptv-org.example/world.m3u", 0,
                10, GAULES, true));
        assertEquals(1, BrowserOpenTarget.initialCollection(
                true, "https://lista.example/br.m3u", 3, -1,
                GAULES, false));
        assertEquals(GAULES,
                BrowserOpenTarget.initialCollection(
                        false, KickLive.GAULES, -1, -1, GAULES,
                        false));
        assertEquals(GAULES,
                BrowserOpenTarget.initialCollection(
                        false, "news:BR:Gaules 1", -1, 11,
                        GAULES, false));
    }

    @Test public void fixedSourcesSurviveChooseSource() {
        // Regressão da foto 2026-12-18: Gaules Kick tocando,
        // Canais pelo display caiu em Portugal porque a
        // fonte fixa Kick (fora de sources) era trocada
        // pela primeira lista antes da decisão.
        assertTrue(BrowserOpenTarget.keepsPlayingSource(
                KickLive.GAULES, false));
        assertTrue(BrowserOpenTarget.keepsPlayingSource(
                "news:BR:Gaules", false));
        assertTrue(BrowserOpenTarget.keepsPlayingSource(
                "news:BR:Gaules 1", false));
        assertTrue(BrowserOpenTarget.keepsPlayingSource(
                "news:PT:SIC Notícias", false));
        // Mundial agrupada por país também é fonte fixa.
        assertTrue(BrowserOpenTarget.keepsPlayingSource(
                CountryChannels.WORLD_URL, false));
        // IPTV conhecida fica; apagada/desconhecida não
        // vira a primeira lista.
        assertTrue(BrowserOpenTarget.keepsPlayingSource(
                "https://lista.example/br.m3u", true));
        assertFalse(BrowserOpenTarget.keepsPlayingSource(
                "https://lista.example/apagada.m3u", false));
        assertFalse(BrowserOpenTarget.keepsPlayingSource(
                "", false));
        assertFalse(BrowserOpenTarget.keepsPlayingSource(
                null, false));
    }

    @Test public void unknownFallsToRecentNotFirstList() {
        assertEquals(0, BrowserOpenTarget.initialCollection(
                false, "", -1, -1, GAULES, false));
    }
}
