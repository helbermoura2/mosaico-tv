package br.com.mosaicotv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.HashMap;
import java.util.Map;

public class ArgosTarjaAdapterTest {
    private static ArgosProtocol.Event event(Map<String, Object> extra) {
        Map<String, Object> fields = new HashMap<>();
        fields.put("eventId", "evt-1");
        fields.put("title", "Alerta extremo");
        fields.put("detail", "Defesa Civil");
        fields.put("severity", "Extreme");
        fields.put("category", "civil_defense");
        fields.put("displayMode", "L");
        fields.put("durationMs", 30_000L);
        fields.putAll(extra);
        ArgosProtocol.Event event = ArgosProtocol.parseEvent(fields);
        assertNotNull(event);
        return event;
    }

    @Test public void modelFieldsCarryCivilTarjaData() {
        Map<String, Object> extra = new HashMap<>();
        extra.put("issuer", "Defesa Civil de São Paulo");
        extra.put("message", "Evite áreas alagadas. Emergência: 199.");
        extra.put("area", "São Paulo, capital");
        extra.put("issuedAtEpochMs", 1_700_000_000_000L);
        Map<String, Object> model = ArgosTarjaAdapter.modelFields(event(extra));
        assertEquals("civil_defense", model.get("category"));
        assertEquals("Extreme", model.get("severity"));
        assertEquals("Defesa Civil de São Paulo", model.get("issuer"));
        assertEquals("Evite áreas alagadas. Emergência: 199.",
                model.get("message"));
        assertEquals("São Paulo, capital", model.get("area"));
        assertEquals(1_700_000_000_000L, model.get("issuedAtEpochMs"));
        assertEquals(30_000L, model.get("durationMs"));
    }

    @Test public void modelFieldsKeepAbsentAbsent() {
        Map<String, Object> model =
                ArgosTarjaAdapter.modelFields(event(new HashMap<>()));
        // Sem dado do Argos, o Model recebe ausência — nunca número
        // inventado para a tarja desenhar como se fosse real.
        assertTrue(Double.isNaN((Double) model.get("magnitude")));
        assertEquals("", model.get("ticker"));
        assertEquals(-1, model.get("rainArrivalMinutes"));
        assertFalse((Boolean) model.get("demo"));
    }

    @Test public void designSizeMatchesOfficialTarja() {
        // Desenho oficial sem mapa; o painel encaixa mantendo a razão.
        assertEquals(960f, ArgosTarjaAdapter.DESIGN_WIDTH, 0f);
        assertEquals(126f, ArgosTarjaAdapter.DESIGN_HEIGHT, 0f);
    }
}
