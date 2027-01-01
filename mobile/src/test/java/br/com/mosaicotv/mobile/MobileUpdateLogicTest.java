package br.com.mosaicotv.mobile;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Beta25: Atualizar do celular compara o numero da beta e
 * busca a pagina cheia de releases, em vez de igualdade de
 * tag nas 15 primeiras releases (as da TV empurravam a do
 * celular para fora da lista).
 */
public class MobileUpdateLogicTest {

    @Test public void betaNumberFromTagAndVersion() {
        assertEquals(25, MobileUpdateLogic.betaNumber(
                "mosaico-mobile-v1.0.0-beta25"));
        assertEquals(24, MobileUpdateLogic.betaNumber(
                "1.0.0-beta24"));
        assertEquals(-1, MobileUpdateLogic.betaNumber(
                "1.0.0"));
        assertEquals(-1, MobileUpdateLogic.betaNumber(null));
        assertEquals(-1, MobileUpdateLogic.betaNumber(""));
    }

    @Test public void onlyNewerBetaIsOffered() {
        assertTrue(MobileUpdateLogic.updateAvailable(
                "mosaico-mobile-v1.0.0-beta25",
                "1.0.0-beta24"));
        assertFalse(MobileUpdateLogic.updateAvailable(
                "mosaico-mobile-v1.0.0-beta25",
                "1.0.0-beta25"));
        // Instalada mais nova que a publicada: nunca oferece
        // voltar para tras.
        assertFalse(MobileUpdateLogic.updateAvailable(
                "mosaico-mobile-v1.0.0-beta24",
                "1.0.0-beta25"));
        assertFalse(MobileUpdateLogic.updateAvailable(
                null, "1.0.0-beta24"));
    }

    @Test public void releasesPageIsFull() {
        assertEquals(100,
                MobileUpdateLogic.RELEASES_PER_PAGE);
    }
}
