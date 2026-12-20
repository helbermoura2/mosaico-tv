package br.com.mosaicotv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.HashMap;
import java.util.Map;

/** Ajustes do Argos no Mosaico: L sempre ligado e status. */
public class ArgosSettingsTest {
    private static ArgosProtocol.Event event(String displayMode) {
        Map<String, Object> fields = new HashMap<>();
        fields.put("eventId", "evt-1");
        fields.put("title", "Alerta");
        fields.put("displayMode", displayMode);
        return ArgosProtocol.parseEvent(fields);
    }

    @Test public void squeezeIsAlwaysOnForEveryCategory() {
        // Sem toggle: displayMode OVERLAY não rebaixa categoria
        // nenhuma e um argos_squeeze_l=false antigo é ignorado
        // porque a regra nem recebe mais o ajuste.
        assertTrue(ArgosSettings.effectiveSqueeze(event("L")));
        assertTrue(ArgosSettings.effectiveSqueeze(event("OVERLAY")));
        assertTrue(ArgosSettings.effectiveSqueeze(
                event("desconhecido")));
        assertFalse(ArgosSettings.effectiveSqueeze(null));
    }

    @Test public void labelsNameTheAlwaysOnLAndLastContact() {
        assertEquals("Recolher o vídeo no alerta (L): Ligado",
                ArgosSettings.squeezeLabel());
        assertEquals("Último contato do Argos: ainda sem contato",
                ArgosSettings.lastContactLabel(0L));
        // 2026-12-15 20:30 em America/Sao_Paulo.
        assertEquals("Último contato do Argos: 15/12 às 20:30",
                ArgosSettings.lastContactLabel(1_797_377_400_000L));
    }
}
