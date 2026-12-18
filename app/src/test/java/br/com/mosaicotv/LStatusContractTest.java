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
import org.robolectric.shadows.ShadowSystemClock;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Contrato do painel de status visível da lateral do L
 * (beta96, lateral sem repetir a tarja; beta107, lateral
 * sísmica premium): weather (temperatura), civil e sísmico
 * (breaking/earthquake/tsunami/Brasil/regional) usam o
 * painel — cada um só com o que a tarja pronta não mostra
 * inteiro — e, quando o painel aparece, a atribuição da
 * fonte está visível nele. Chuva/storm/cotação seguem sem
 * este painel (meta do inset / cards já carregam o deles).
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

    @Test public void weatherCivilAndSeismicUseVisibleLStatusPanel() {
        // Weather (temperatura), civil e sísmico (beta107,
        // irmãos regional/Brasil/tsunami no mesmo padrão):
        // painel de status com placa DETALHES.
        for (String category : new String[]{
                "weather", "temperature", "temperatura", "heat",
                "civil_defense", "civil_phone", "civil_replay",
                "civil_phone_replay",
                "breaking_news", "earthquake", "tsunami",
                "brazil_earthquake", "regional_earthquake"}) {
            assertTrue(category + " usa o painel de status",
                    ArgosEventPanel.usesVisibleLStatusPanel(
                            event(category)));
        }
        // Todo o resto: sem painel — fonte/status já estão na
        // tarja pronta, na meta do inset ou no rodapé dos cards.
        for (String category : new String[]{
                "rain", "storm_observation", "storm_hail",
                "storm_potential", "market", "summary",
                "satellite", "voice", ""}) {
            assertFalse(category + " não usa o painel de status",
                    ArgosEventPanel.usesVisibleLStatusPanel(
                            event(category)));
        }
        assertFalse(ArgosEventPanel.usesVisibleLStatusPanel(null));

        Context context = RuntimeEnvironment.getApplication();
        // Desenhado: chuva/storm com fonte/validade/municípios
        // no evento não ganham bloco nenhum na coluna.
        for (String category : new String[]{
                "rain", "storm_observation"}) {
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

    @Test public void seismicColumnIsFullPremiumWithoutRepeatingTarja() {
        // Foto do Breaking M6,6 replay (beta107): lateral só
        // com mapa pequeno e preto morto, sem placa nem
        // informações. Agora: placa DETALHES + linhas reais
        // (intensidade estimada em romano, profundidade,
        // coordenadas, horário BRT, bandeira+país), fonte e
        // barra do slot no rodapé — sem repetir magnitude,
        // título, selo, AO VIVO/REPLAY nem instrução Voltar.
        Map<String, Object> fields = new HashMap<>();
        fields.put("eventId", "evt-breaking-m66");
        fields.put("title", "Terremoto perto de Santiago, Chile");
        fields.put("detail", "Detalhe da tarja pronta");
        fields.put("severity", "M6.6");
        fields.put("category", "breaking_news");
        fields.put("displayMode", "L");
        fields.put("durationMs", 45_000L);
        fields.put("expiresAtEpochMs",
                System.currentTimeMillis() + 105_000L);
        fields.put("kind", "earthquake");
        fields.put("magnitude", 6.6);
        fields.put("seismicMmi", 7.2);
        fields.put("depthKm", 35.0);
        fields.put("originLatitude", -33.45);
        fields.put("originLongitude", -70.66);
        // 18/12/2026 04:12:33 em Brasília.
        fields.put("eventTimeEpochMs", 1_797_577_953_000L);
        fields.put("countryCode", "CL");
        fields.put("source", "USGS");
        fields.put("replay", true);
        ArgosProtocol.Event event = ArgosProtocol.parseEvent(fields);
        assertNotNull(event);
        assertTrue(ArgosEventPanel.usesVisibleLStatusPanel(event));
        assertTrue(ArgosEventPanel.hasLivingColumnContent(event));

        List<ArgosEventPanel.SeismicRow> rows =
                ArgosEventPanel.seismicColumnRows(event);
        assertEquals(5, rows.size());
        assertEquals("INTENSIDADE ESTIMADA", rows.get(0).label);
        assertEquals("VII", rows.get(0).value);
        assertEquals("PROFUNDIDADE", rows.get(1).label);
        assertEquals("35 km", rows.get(1).value);
        assertEquals("COORDENADAS", rows.get(2).label);
        assertEquals("33,45° S · 70,66° O", rows.get(2).value);
        assertEquals("HORÁRIO (BRT)", rows.get(3).label);
        assertEquals("18/12 · 04:12:33", rows.get(3).value);
        assertEquals("PAÍS", rows.get(4).label);
        assertTrue("bandeira ao lado do país: " + rows.get(4).value,
                rows.get(4).value.endsWith(" Chile")
                        && rows.get(4).value.length() > 6);
        // Sem MMI no protocolo: linha ausente, nada inventado;
        // código de país inválido/oceano: sem bandeira.
        assertEquals("", ArgosEventPanel.countryRowValue("XX"));
        assertEquals("", ArgosEventPanel.countryRowValue(""));
        assertEquals("XII", ArgosEventPanel.mmiRoman(12.0));
        assertEquals("I", ArgosEventPanel.mmiRoman(0.2));

        Context context = RuntimeEnvironment.getApplication();
        ArgosEventPanel panel = new ArgosEventPanel(context);
        panel.setEvent(event, true);
        // Contagem da profundidade e stagger terminam; o slot
        // de 45 s continua inteiro (restam 43 s aos 2 s).
        ShadowSystemClock.advanceBy(
                java.time.Duration.ofMillis(2_000));
        List<String> column = columnTexts(panel);
        String joined = String.join(" ", column);
        for (String expected : new String[]{
                "DETALHES", "INTENSIDADE ESTIMADA", "VII",
                "PROFUNDIDADE", "35 km", "COORDENADAS",
                "33,45° S · 70,66° O", "HORÁRIO (BRT)",
                "18/12 · 04:12:33", "PAÍS", "Chile",
                "Fonte: USGS", "restam 43 s"}) {
            assertTrue("lateral sísmica com " + expected
                    + ": " + column, joined.contains(expected));
        }
        for (String repeated : new String[]{
                "M6,6", "M6.6", "Santiago", "AO VIVO", "REPLAY",
                "ARGOS ORBIS", "Voltar", "VÁLIDO ATÉ",
                "MUNICÍPIOS"}) {
            assertFalse("lateral não repete a tarja ("
                    + repeated + "): " + column,
                    joined.contains(repeated));
        }
    }
    @Test public void seismicSummariesAreWholeRowsAndPageWhenTight() {
        // Resumos reais da fonte na lateral: linhas inteiras
        // quebradas no card (população/cidades/percepção, na
        // ordem do ticker), ausente = linha ausente. Acima do
        // mapa (~88u) não cabe tudo legível: duas páginas
        // vivas; sem mapa, página única.
        Map<String, Object> fields = new HashMap<>();
        fields.put("eventId", "evt-quake-summaries");
        fields.put("title", "Terremoto perto de Luganville, Vanuatu");
        fields.put("detail", "Detalhe da tarja pronta");
        fields.put("severity", "M6.9");
        fields.put("category", "breaking_news");
        fields.put("displayMode", "L");
        fields.put("durationMs", 45_000L);
        fields.put("expiresAtEpochMs",
                System.currentTimeMillis() + 105_000L);
        fields.put("kind", "earthquake");
        fields.put("magnitude", 6.9);
        fields.put("seismicMmi", 7.2);
        fields.put("depthKm", 10.0);
        fields.put("originLatitude", -14.06);
        fields.put("originLongitude", 165.55);
        fields.put("eventTimeEpochMs", 1_797_577_953_000L);
        fields.put("countryCode", "VU");
        fields.put("source", "USGS");
        fields.put("populationSummary",
                "População potencialmente exposta: ~53.000"
                        + " · Não é contagem de vítimas");
        fields.put("nearbySummary",
                "Cidades de referência: Luganville 197 km;"
                        + " Port-Olry 210 km; Sola 240 km");
        fields.put("feltSummary",
                "Relatos de percepção: sentido em Port-Vila");
        ArgosProtocol.Event event = ArgosProtocol.parseEvent(fields);
        assertNotNull(event);
        assertTrue(ArgosEventPanel.hasLivingColumnContent(event));

        List<ArgosEventPanel.SeismicRow> rows =
                ArgosEventPanel.seismicColumnRows(event);
        assertEquals(8, rows.size());
        assertEquals("POPULAÇÃO EXPOSTA", rows.get(5).label);
        assertTrue(rows.get(5).wrapped);
        assertEquals(event.populationSummary, rows.get(5).value);
        assertEquals("CIDADES PRÓXIMAS", rows.get(6).label);
        assertEquals(event.nearbySummary, rows.get(6).value);
        assertEquals("RELATOS DE PERCEPÇÃO", rows.get(7).label);
        assertEquals(event.feltSummary, rows.get(7).value);

        // Coluna acima do mapa: duas páginas, curtas intactas
        // numa e resumos inteiros na outra; coluna livre:
        // página única com tudo.
        List<List<ArgosEventPanel.SeismicRow>> tight =
                ArgosEventPanel.seismicPages(rows, 81f);
        assertEquals(2, tight.size());
        assertEquals(5, tight.get(0).size());
        assertEquals(3, tight.get(1).size());
        assertEquals(1,
                ArgosEventPanel.seismicPages(rows, 400f).size());

        // Alturas somam o disponível (sem preto morto) e o
        // piso legível dos resumos é respeitado na página deles.
        float[] heights = ArgosEventPanel.seismicRowHeights(
                tight.get(1), 88f);
        float sum = 0f;
        for (float height : heights) {
            sum += height;
            assertTrue("card de resumo legível: " + height,
                    height >= 26f - 0.01f);
        }
        assertEquals(88f - 6f, sum, 0.05f);

        // Crossfade só no fim da página; tempo de leitura da
        // página dos resumos cresce com o texto real.
        assertEquals(0f,
                ArgosEventPanel.seismicPageAt(0L, tight)[0], 0f);
        assertTrue(ArgosEventPanel.seismicPageAt(5_800L, tight)[1]
                > 0f);
        assertEquals(1f,
                ArgosEventPanel.seismicPageAt(6_100L, tight)[0], 0f);
        assertTrue(ArgosEventPanel.seismicPageMs(tight.get(1))
                > ArgosEventPanel.seismicPageMs(tight.get(0)));

        // Desenho nas duas páginas: aos 2 s a página das
        // linhas curtas está na tela; passado o tempo dela
        // (6 s + crossfade), a página dos resumos entra com
        // rótulos e texto real inteiros, sem elipse cortando
        // resumo. Conferir os resumos aos 2 s cobraria da
        // página errada — eles moram na segunda.
        Context context = RuntimeEnvironment.getApplication();
        ArgosEventPanel panel = new ArgosEventPanel(context);
        panel.setEvent(event, true);
        ShadowSystemClock.advanceBy(
                java.time.Duration.ofMillis(2_000));
        String shortJoined = String.join(" ",
                columnTexts(panel));
        for (String expected : new String[]{
                "INTENSIDADE ESTIMADA", "VII", "PROFUNDIDADE",
                "10 km", "COORDENADAS", "HORÁRIO (BRT)",
                "PAÍS", "Vanuatu"}) {
            assertTrue("primeira página com " + expected
                    + ": " + shortJoined,
                    shortJoined.contains(expected));
        }
        ShadowSystemClock.advanceBy(
                java.time.Duration.ofMillis(4_600));
        String joined = String.join(" ", columnTexts(panel));
        for (String expected : new String[]{
                "POPULAÇÃO EXPOSTA", "53.000", "vítimas",
                "CIDADES PRÓXIMAS", "Luganville", "197 km",
                "RELATOS DE PERCEPÇÃO", "Port-Vila"}) {
            assertTrue("lateral com resumo " + expected
                    + ": " + joined, joined.contains(expected));
        }
        assertFalse("resumo nunca elipsado: " + joined,
                joined.contains("…"));
    }

}
