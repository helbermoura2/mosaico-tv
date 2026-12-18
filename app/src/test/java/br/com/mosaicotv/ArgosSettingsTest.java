package br.com.mosaicotv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.HashMap;
import java.util.Map;

/** Ajustes do Argos no Mosaico (Fase 3): toggle do L e status. */
public class ArgosSettingsTest {
    private static ArgosProtocol.Event event(String displayMode) {
        Map<String, Object> fields = new HashMap<>();
        fields.put("eventId", "evt-1");
        fields.put("title", "Alerta");
        fields.put("displayMode", displayMode);
        return ArgosProtocol.parseEvent(fields);
    }

    @Test public void squeezeToggleDefaultsOnAndAllEntersL() {
        assertTrue(ArgosSettings.DEFAULT_SQUEEZE_L);
        // Ligado: tudo em L no host (2026-12-18) — displayMode
        // OVERLAY não rebaixa categoria nenhuma. (Comportamento
        // anterior revogado pela regra nova.)
        assertTrue(ArgosSettings.effectiveSqueeze(event("L"), true));
        assertTrue(ArgosSettings.effectiveSqueeze(
                event("OVERLAY"), true));
        assertTrue(ArgosSettings.effectiveSqueeze(
                event("desconhecido"), true));
        // Desligado pelo usuário: tudo rebaixa para tarja
        // sobreposta (sem protocolo novo: quem rebaixa é a
        // tela, escolha explícita dele preservada).
        assertTrue(event("L").squeezes());
        assertFalse(ArgosSettings.effectiveSqueeze(event("L"), false));
        assertFalse(ArgosSettings.effectiveSqueeze(
                event("OVERLAY"), false));
        assertFalse(ArgosSettings.effectiveSqueeze(null, true));
    }

    @Test public void labelsNameTheToggleAndLastContact() {
        assertEquals("Recolher o vídeo no alerta (L): Ligado",
                ArgosSettings.squeezeToggleLabel(true));
        assertEquals("Recolher o vídeo no alerta (L): Desligado",
                ArgosSettings.squeezeToggleLabel(false));
        assertEquals("Último contato do Argos: ainda sem contato",
                ArgosSettings.lastContactLabel(0L));
        // 2026-12-15 20:30 em America/Sao_Paulo.
        assertEquals("Último contato do Argos: 15/12 às 20:30",
                ArgosSettings.lastContactLabel(1_797_377_400_000L));
    }
}
