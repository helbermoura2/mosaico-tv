package br.com.mosaicotv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.view.View;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Contrato do painel de status visível da lateral do L
 * (beta96, lateral sem repetir a tarja): os blocos
 * FONTE/municípios/instruções/validade só aparecem para
 * weather (temperatura) e civil — as demais categorias já
 * carregam fonte/status na tarja pronta e/ou na meta honesta
 * do inset — e, quando o painel aparece, a atribuição da
 * fonte está visível nele, mesmo com inset reservado (espaço
 * curto acima do quadro) ou com lista completa de municípios
 * e instruções longas cortando os blocos de baixo.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, qualifiers = "w1920dp-h1080dp-land-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class LStatusContractTest {

    private static final int WIDTH = 1920;
    private static final int HEIGHT = 1080;

    /** Canvas que grava cada drawText com a posição. */
    private static class RecordingCanvas extends Canvas {
        final List<String> texts = new ArrayList<>();
        final List<float[]> positions = new ArrayList<>();

        RecordingCanvas(Bitmap bitmap) {
            super(bitmap);
        }

        @Override public void drawText(String text, float x,
                                       float y, Paint paint) {
            texts.add(text);
            positions.add(new float[]{x, y});
            super.drawText(text, x, y, paint);
        }
    }

    /**
     * Textos desenhados na coluna lateral, acima da tarja. A
     * tarja oficial desenha em coordenadas virtuais (x < 960) e
     * a reserva na faixa de baixo (y >= topo da faixa), então o
     * filtro isola a lateral.
     */
    private static List<String> columnTexts(ArgosEventPanel panel) {
        panel.setSqueeze(1f);
        panel.setReveal(1f);
        panel.measure(
                View.MeasureSpec.makeMeasureSpec(WIDTH,
                        View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(HEIGHT,
                        View.MeasureSpec.EXACTLY));
        panel.layout(0, 0, WIDTH, HEIGHT);
        Bitmap frame = Bitmap.createBitmap(WIDTH, HEIGHT,
                Bitmap.Config.ARGB_8888);
        try {
            RecordingCanvas recording = new RecordingCanvas(frame);
            panel.draw(recording);
            int columnLeft = Math.round(WIDTH
                    * ArgosEventPanel.videoScale(WIDTH, HEIGHT));
            int stripTop = HEIGHT - Math.round(
                    ArgosEventPanel.stripHeight(WIDTH));
            List<String> column = new ArrayList<>();
            for (int i = 0; i < recording.texts.size(); i++) {
                float x = recording.positions.get(i)[0];
                float y = recording.positions.get(i)[1];
                if (x >= columnLeft && y < stripTop) {
                    column.add(recording.texts.get(i));
                }
            }
            return column;
        } finally {
            frame.recycle();
        }
    }

    private static Map<String, Object> baseFields(String category) {
        Map<String, Object> fields = new HashMap<>();
        fields.put("eventId", "evt-" + category);
        fields.put("title", "Evento " + category);
        fields.put("severity", "Severe");
        fields.put("category", category);
        fields.put("displayMode", "L");
        fields.put("durationMs", 30_000L);
        // Fonte/validade/municípios presentes em todas: é o
        // painel que decide mostrar, não a ausência de campo.
        fields.put("issuer", "Defesa Civil");
        fields.put("source", "INMET");
        fields.put("message", "Mensagem completa");
        fields.put("area", "São Paulo/SP");
        fields.put("expiresAtEpochMs", 1_700_003_600_000L);
        fields.put("civilExpiresEpochMs", 1_700_003_600_000L);
        fields.put("municipalities",
                java.util.Arrays.asList("Itu", "Salto"));
        fields.put("safetyInstructions", "Evite áreas alagadas");
        return fields;
    }

    private static ArgosProtocol.Event event(String category) {
        ArgosProtocol.Event event =
                ArgosProtocol.parseEvent(baseFields(category));
        assertNotNull(event);
        return event;
    }

    private static void putFrameMeta(Map<String, Object> fields,
                                     long atEpochMs) {
        fields.put("framePresent", true);
        fields.put("frameAtEpochMs", atEpochMs);
        fields.put("frameSource", "NASA");
        fields.put("frameScopeName", "São Paulo");
        fields.put("frameScopeWest", -47.5);
        fields.put("frameScopeSouth", -24.5);
        fields.put("frameScopeEast", -45.5);
        fields.put("frameScopeNorth", -22.5);
        fields.put("frameCredit", "INPE / DECEA");
        fields.put("framePartialCoverage", false);
    }

    @Test public void onlyWeatherAndCivilUseVisibleLStatusPanel() {
        // Weather (temperatura) e civil: painel de status.
        for (String category : new String[]{
                "weather", "temperature", "temperatura", "heat",
                "civil_defense", "civil_phone", "civil_replay",
                "civil_phone_replay"}) {
            assertTrue(category + " usa o painel de status",
                    ArgosEventPanel.usesVisibleLStatusPanel(
                            event(category)));
        }
        // Todo o resto: sem painel — fonte/status já estão na
        // tarja pronta, na meta do inset ou no rodapé dos cards.
        for (String category : new String[]{
                "rain", "storm_observation", "storm_hail",
                "storm_potential", "earthquake", "tsunami",
                "brazil_earthquake", "regional_earthquake",
                "breaking_news", "market", "summary",
                "satellite", "voice", ""}) {
            assertFalse(category + " não usa o painel de status",
                    ArgosEventPanel.usesVisibleLStatusPanel(
                            event(category)));
        }
        assertFalse(ArgosEventPanel.usesVisibleLStatusPanel(null));

        Context context = RuntimeEnvironment.getApplication();
        // Desenhado: sísmico e chuva com fonte/validade/
        // municípios no evento não ganham bloco nenhum na
        // coluna (só a instrução de dispensa).
        for (String category : new String[]{
                "earthquake", "rain", "storm_observation"}) {
            ArgosEventPanel panel = new ArgosEventPanel(context);
            panel.setEvent(event(category), true);
            List<String> column = columnTexts(panel);
            assertFalse(category + " sem FONTE na coluna: "
                            + column,
                    column.contains("FONTE"));
            assertFalse(category + " sem VÁLIDO ATÉ na coluna: "
                            + column,
                    column.contains("VÁLIDO ATÉ"));
            assertFalse(category + " sem municípios na coluna: "
                            + column,
                    column.contains("MUNICÍPIOS AFETADOS"));
            assertFalse(category + " sem instrução de dispensa: "
                            + column,
                    column.contains("Voltar ou OK dispensa"));
        }
        // Cotação com dados: cards com fonte no rodapé, sem o
        // bloco FONTE do painel de status.
        Map<String, Object> market = baseFields("market");
        market.put("marketLabels", new String[]{"Dólar"});
        market.put("marketValues", new String[]{"R$ 5,43"});
        market.put("marketSource", "BCB");
        ArgosProtocol.Event marketEvent =
                ArgosProtocol.parseEvent(market);
        assertNotNull(marketEvent);
        assertFalse(ArgosEventPanel.usesVisibleLStatusPanel(
                marketEvent));
        ArgosEventPanel marketPanel = new ArgosEventPanel(context);
        marketPanel.setEvent(marketEvent, true);
        List<String> marketColumn = columnTexts(marketPanel);
        assertFalse("cotação sem bloco FONTE: " + marketColumn,
                marketColumn.contains("FONTE"));
        assertTrue("fonte da cotação no rodapé dos cards: "
                        + marketColumn,
                String.join(" ", marketColumn).contains("BCB"));
    }

    @Test public void sourceAttributionIsPresentInVisibleLStatus() {
        Context context = RuntimeEnvironment.getApplication();
        long at = System.currentTimeMillis() - 5 * 60_000L;

        // Civil sem inset, lista completa longa (40 municípios)
        // e instruções longas: os blocos de baixo cortam no
        // limite, a FONTE continua visível e inteira.
        Map<String, Object> civilFields = baseFields("civil_defense");
        civilFields.put("severity", "Extreme");
        List<String> cities = new ArrayList<>();
        for (int i = 0; i < 40; i++) {
            cities.add("Cidade " + (char) ('A' + i / 26)
                    + (char) ('a' + i % 26));
        }
        civilFields.put("municipalities", cities);
        StringBuilder instructions = new StringBuilder();
        for (int i = 0; i < 12; i++) {
            instructions.append("Evite áreas alagadas e não "
                    + "atravesse ruas com correnteza. ");
        }
        civilFields.put("safetyInstructions",
                instructions.toString());
        ArgosProtocol.Event civil =
                ArgosProtocol.parseEvent(civilFields);
        assertNotNull(civil);
        assertEquals(40, civil.municipalities.size());
        ArgosEventPanel civilPanel = new ArgosEventPanel(context);
        civilPanel.setEvent(civil, true);
        List<String> civilColumn = columnTexts(civilPanel);
        assertFalse("sem bloco FONTE solto no painel civil: "
                        + civilColumn,
                civilColumn.contains("FONTE"));
        assertTrue("placa DETALHES no topo civil: " + civilColumn,
                civilColumn.contains("DETALHES"));
        assertTrue("atribuição visível e inteira no rodapé/meta: "
                        + civilColumn,
                civilColumn.contains("Fonte: Defesa Civil"));

        // Civil com inset de radar reservado: o espaço acima do
        // quadro é curto, a atribuição continua visível nele.
        Map<String, Object> civilFrameFields =
                baseFields("civil_defense");
        civilFrameFields.put("severity", "Extreme");
        putFrameMeta(civilFrameFields, at);
        ArgosProtocol.Event civilFrame =
                ArgosProtocol.parseEvent(civilFrameFields);
        assertNotNull(civilFrame);
        ArgosEventPanel civilFramePanel =
                new ArgosEventPanel(context);
        civilFramePanel.setEvent(civilFrame, true);
        if (ArgosTarjaAdapter.available()) {
            assertTrue("inset civil reservado",
                    civilFramePanel.insetShowing());
        }
        List<String> civilFrameColumn =
                columnTexts(civilFramePanel);
        assertTrue("atribuição visível acima do inset civil: "
                        + civilFrameColumn,
                !civilFrameColumn.contains("FONTE")
                        && civilFrameColumn.contains(
                                "Fonte: Defesa Civil"));

        // Weather com frame no inset de reserva: fonte do
        // evento visível no painel acima do quadro (a meta do
        // frame é outra atribuição, dentro do inset).
        Map<String, Object> weatherFields = baseFields("weather");
        weatherFields.remove("issuer");
        weatherFields.remove("municipalities");
        weatherFields.remove("safetyInstructions");
        putFrameMeta(weatherFields, at);
        ArgosProtocol.Event weather =
                ArgosProtocol.parseEvent(weatherFields);
        assertNotNull(weather);
        ArgosEventPanel weatherPanel = new ArgosEventPanel(context);
        weatherPanel.setEvent(weather, true);
        Bitmap satellite = Bitmap.createBitmap(400, 500,
                Bitmap.Config.ARGB_8888);
        satellite.eraseColor(Color.GREEN);
        Map<String, Object> metaFields = new HashMap<>();
        putFrameMeta(metaFields, at);
        ArgosProtocol.FrameMeta meta =
                ArgosProtocol.FrameMeta.parse(metaFields);
        assertTrue(meta.present);
        assertTrue("frame weather aceito no inset de reserva",
                weatherPanel.setRadarFrame(weather.eventId,
                        satellite, meta));
        assertTrue(weatherPanel.insetShowing());
        List<String> weatherColumn = columnTexts(weatherPanel);
        assertFalse("sem bloco FONTE solto no painel weather: "
                        + weatherColumn,
                weatherColumn.contains("FONTE"));
        assertTrue("fonte weather visível e inteira no rodapé/meta: "
                        + weatherColumn,
                weatherColumn.contains("Fonte: INMET"));
    }
}
