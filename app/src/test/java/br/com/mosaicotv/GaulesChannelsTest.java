package br.com.mosaicotv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

/**
 * Ciclo dos 3 Gaules (beta109): Kick + Gaules YouTube +
 * Gaules 1 YouTube, nomes que distinguem em todo lugar e
 * setas laterais ciclando os três nos dois sentidos, com
 * volta completa. Só no app; catálogo intocado.
 */
public class GaulesChannelsTest {

    @Test public void threeGaulesWithDistinguishingNames() {
        assertEquals("Gaules · Kick", GaulesChannels.KICK_NAME);
        assertEquals("Gaules · YouTube",
                GaulesChannels.displayName("BR:Gaules"));
        assertEquals("Gaules 1 · YouTube",
                GaulesChannels.displayName("BR:Gaules 1"));
        assertTrue(GaulesChannels.isGaulesId("BR:Gaules"));
        assertTrue(GaulesChannels.isGaulesId("BR:Gaules 1"));
        assertFalse(GaulesChannels.isGaulesId("BR:CNN Brasil"));
        assertFalse(GaulesChannels.isGaulesId(null));
        assertNull(GaulesChannels.displayName("BR:CNN Brasil"));
        // Ordem do ciclo/lista: Kick, depois os dois YouTube.
        assertEquals(Arrays.asList("BR:Gaules", "BR:Gaules 1"),
                GaulesChannels.YOUTUBE_IDS);
        // Entrada do catálogo: nome distinguido; fora dos
        // Gaules, o nome do catálogo fica como está.
        NewsCatalog.Entry gaules1 = new NewsCatalog.Entry(
                "BR:Gaules 1", "Gaules 1", "BR", "", "",
                Collections.emptyList());
        assertEquals("Gaules 1 · YouTube",
                GaulesChannels.displayName(gaules1));
        NewsCatalog.Entry other = new NewsCatalog.Entry(
                "BR:CNN Brasil", "CNN Brasil", "BR", "", "",
                Collections.emptyList());
        assertEquals("CNN Brasil",
                GaulesChannels.displayName(other));
    }

    @Test public void lateralArrowsCycleAllThreeBothWays() {
        // Índices da lista gaulesChannels(): 0 Kick,
        // 1 Gaules YouTube, 2 Gaules 1 YouTube.
        assertEquals(1, GaulesChannels.nextIndex(0, 1, 3));
        assertEquals(2, GaulesChannels.nextIndex(1, 1, 3));
        assertEquals(0, GaulesChannels.nextIndex(2, 1, 3));
        assertEquals(2, GaulesChannels.nextIndex(0, -1, 3));
        assertEquals(1, GaulesChannels.nextIndex(2, -1, 3));
        assertEquals(0, GaulesChannels.nextIndex(1, -1, 3));
        // Volta completa nos dois sentidos visita os três.
        int at = 0;
        boolean[] seen = new boolean[3];
        for (int i = 0; i < 3; i++) {
            seen[at] = true;
            at = GaulesChannels.nextIndex(at, 1, 3);
        }
        assertEquals(0, at);
        assertTrue(seen[0] && seen[1] && seen[2]);
        // Sem para onde ciclar: nada muda.
        assertEquals(-1, GaulesChannels.nextIndex(0, 1, 1));
        assertEquals(-1, GaulesChannels.nextIndex(0, 1, 0));
        assertEquals(-1, GaulesChannels.nextIndex(-1, 1, 3));
        assertEquals(-1, GaulesChannels.nextIndex(3, -1, 3));
        // Catálogo ainda sem um dos YouTube: ciclo de 2 fecha.
        assertEquals(1, GaulesChannels.nextIndex(0, 1, 2));
        assertEquals(0, GaulesChannels.nextIndex(1, 1, 2));
        assertEquals(1, GaulesChannels.nextIndex(0, -1, 2));
    }
}
