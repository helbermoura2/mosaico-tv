package br.com.mosaicotv;

import static org.junit.Assert.assertTrue;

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

    @Test public void radarGrandeAreaCurtaCabe() {
        // Foto radar PR: ~60u acima do quadro.
        float[] l = ArgosEventPanel.insetColumnLayout(60f);
        assertTrue(l[0] + l[1] < 60f);
        assertTrue(l[2] < 60f);
    }
}
