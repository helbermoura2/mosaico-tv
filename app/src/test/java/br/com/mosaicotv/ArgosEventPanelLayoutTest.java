package br.com.mosaicotv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import org.junit.Test;

/** Beta163: lateral com inset nunca sobrepoe placa/validade. */
public class ArgosEventPanelLayoutTest {
    @Test public void layoutNuncaSobrepoeNemEstouraArea() {
        for (float avail = 30f; avail <= 260f; avail += 5f) {
            float[] l = ArgosEventPanel.insetColumnLayout(avail);
            assertTrue("headerTop>=0 avail=" + avail, l[0] >= 0f);
            assertTrue("header dentro avail=" + avail,
                    l[0] + l[1] <= avail);
            assertTrue("conteudo abaixo da placa avail=" + avail,
                    l[2] >= l[0] + l[1]);
            assertTrue("conteudo dentro avail=" + avail,
                    l[2] <= avail);
        }
    }

    @Test public void areaFolgadaMantemBeta162() {
        float[] l = ArgosEventPanel.insetColumnLayout(216f);
        assertTrue(l[0] == 12f && l[1] == 30f && l[2] == 54f);
    }

    /** Filme 2026-12-29: lateral hora a hora espremida
     *  ilegiveis sob a Alberta. Area curta pagina linhas
     *  grandes; area folgada mostra as 8 como sempre. */
    @Test public void lateralPrevisaoPaginaLinhasGrandes() {
        // Area do filme (~84u): nunca 8 linhas espremidas.
        assertTrue(ArgosEventPanel.forecastRowsPerPage(84f) <= 3);
        // Area garantida na previsao (~160u de card): 5 linhas.
        assertEquals(5, ArgosEventPanel.forecastRowsPerPage(160f));
        // Area folgada sem Alberta: 8 de uma vez.
        assertEquals(8, ArgosEventPanel.forecastRowsPerPage(300f));
        // Paginas ciclam com movimento e param sem ele.
        assertEquals(0, ArgosEventPanel.forecastPage(0, 8, 5, true));
        assertEquals(1, ArgosEventPanel.forecastPage(4500, 8, 5, true));
        assertEquals(0, ArgosEventPanel.forecastPage(9000, 8, 5, true));
        assertEquals(0, ArgosEventPanel.forecastPage(4500, 8, 5, false));
        assertEquals(0, ArgosEventPanel.forecastPage(4500, 5, 5, true));
    }

    /** Filme 2026-12-29: o bridge nunca ligava o fato
     *  explicito da lateral, entao o core repetia hora a
     *  hora na central com a lateral aberta. */
    @Test public void bridgeLigaFatoDaLateralNaPrevisao()
            throws Exception {
        String path = "app/src/argosCore/java/br/com/mosaicotv/"
                + "ArgosTarjaBridge.java";
        File file = new File(path);
        if (!file.isFile()) file = new File("..", path);
        String bridge = new String(
                Files.readAllBytes(file.toPath()),
                StandardCharsets.UTF_8);
        assertTrue(bridge.contains(".forecastSideColumn("
                + "effectiveSqueeze"));
        assertTrue(bridge.contains(
                "route == ArgosTarjaAdapter.Route.FORECAST"));
    }

    @Test public void radarGrandeAreaCurtaCabe() {
        // Foto radar PR: ~60u acima do quadro.
        float[] l = ArgosEventPanel.insetColumnLayout(60f);
        assertTrue(l[0] + l[1] < 60f);
        assertTrue(l[2] < 60f);
    }
}
