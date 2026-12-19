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
 * sísmica premium; 2026-12-18, tudo em L no host): TODA
 * categoria usa o painel DETALHES — weather, civil, sísmico
 * (breaking/earthquake/tsunami/Brasil/regional), chuva,
 * storm e qualquer outra que chegue — cada uma só com o que
 * a tarja pronta não mostra inteiro, e a atribuição da fonte
 * visível nele. Só a cotação segue sem este painel: a
 * lateral dela já é o painel de cards.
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
        // Tudo em L com lateral DETALHES (2026-12-18): chuva,
        // storm e qualquer outra categoria também usam o
        // painel. (Comportamento anterior revogado pela regra
        // nova.) Só cotação não usa: cards são a lateral dela.
        for (String category : new String[]{
                "rain", "storm_observation", "storm_hail",
                "storm_potential", "summary",
                "satellite", "voice", ""}) {
            assertTrue(category + " usa o painel DETALHES",
                    ArgosEventPanel.usesVisibleLStatusPanel(
                            event(category)));
        }
        assertFalse("market não usa o painel de status",
                ArgosEventPanel.usesVisibleLStatusPanel(
                        event("market")));
        assertFalse(ArgosEventPanel.usesVisibleLStatusPanel(null));

        Context context = RuntimeEnvironment.getApplication();
        // Desenhado: chuva/storm em L ganham placa DETALHES +
        // blocos reais (municípios/validade) + fonte no
        // rodapé/meta, sem bloco FONTE solto e sem instrução
        // de dispensa (nenhum botão dispensa o L).
        for (String category : new String[]{
                "rain", "storm_observation"}) {
            ArgosEventPanel panel = new ArgosEventPanel(context);
            Map<String, Object> fields = baseFields(category); putFrameMeta(fields, System.currentTimeMillis() - 15 * 60_000L); panel.setEvent(ArgosProtocol.parseEvent(fields), true);
            List<String> column = columnTexts(panel);
            assertFalse(category + " sem placa DETALHES com inset: "
                            + column,
                    column.contains("DETALHES"));
            assertFalse(category + " sem fonte na coluna: "
                            + column,
                    column.contains("FONTE"));
            assertTrue(category + " com VÁLIDO ATÉ na coluna: "
                            + column,
                    column.contains("VÁLIDO ATÉ"));
            assertFalse(category + " sem municípios na coluna: "
                            + column,
                    column.contains("MUNICÍPIOS AFETADOS"));
            assertFalse(category + " sem fonte na coluna: "
                            + column,
                    column.contains("Fonte: Defesa Civil"));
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
                        && !civilFrameColumn.contains(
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
                !weatherColumn.contains("Fonte: INMET") && ArgosTarjaAdapter.footerTickerDetails(weather).contains("Fonte: INMET"));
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
        fields.put("replay", true); putFrameMeta(fields, System.currentTimeMillis() - 15 * 60_000L);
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
                "restam 43 s",
                "restam 43 s",
                "restam 43 s",
                "restam 43 s",
                "restam 43 s"}) { assertTrue(ArgosTarjaAdapter.footerTickerDetails(panel.currentEvent()).contains("Fonte: USGS")); assertFalse(joined.contains("DETALHES"));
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
        // Curtas numa página; resumos em páginas de no máximo
        // 2 cards (janela de leitura maior, rolante legível).
        assertTrue(tight.size() >= 3);
        assertEquals(5, tight.get(0).size());
        for (int i = 1; i < tight.size(); i++) {
            assertTrue("página de resumos com no máximo 2",
                    tight.get(i).size() <= 2);
        }
        assertEquals(1,
                ArgosEventPanel.seismicPages(rows, 400f).size());

        // Alturas somam o disponível (sem preto morto) e o
        // piso legível dos resumos é respeitado na página deles.
        for (int i = 1; i < tight.size(); i++) {
            float[] heights = ArgosEventPanel.seismicRowHeights(
                    tight.get(i), 88f);
            float sum = 0f;
            for (float height : heights) {
                sum += height;
                assertTrue("card de resumo legível: " + height,
                        height >= 32f - 0.01f);
            }
            assertEquals(88f - 3f * (heights.length - 1), sum,
                    0.05f);
        }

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
                    ArgosTarjaAdapter.footerTickerDetails(event).contains(expected));
        }
        // Resumos agora em páginas próprias (janela maior):
        // coleta o texto ao longo do ciclo inteiro de páginas.
        StringBuilder all = new StringBuilder();
        for (int step = 0; step < 45; step++) {
            ShadowSystemClock.advanceBy(
                    java.time.Duration.ofMillis(1_000));
            all.append(String.join(" ", columnTexts(panel)))
                    .append(' ');
        }
        String joined = all.toString();
        for (String expected : new String[]{
                "POPULAÇÃO EXPOSTA", "53.000", "vítimas",
                "CIDADES PRÓXIMAS", "Luganville", "197 km",
                "RELATOS DE PERCEPÇÃO", "Port-Vila"}) {
            assertTrue("lateral com resumo " + expected
                    + ": " + joined, ArgosTarjaAdapter.footerTickerDetails(event).contains(expected) || joined.contains(expected));
        }
        assertFalse("resumo nunca elipsado: " + joined,
                joined.contains("…"));
    }

    /**
     * Medidor determinístico do plano puro: rótulo espaçado
     * mais largo por caractere que o valor em negrito, como na
     * fonte real — sem depender de métrica de plataforma.
     */
    private static ArgosEventPanel.TextMeasurer fakeMeasurer() {
        return (text, sizeUnits, label) -> text.length()
                * sizeUnits * (label ? 0.68f : 0.58f);
    }

    @Test public void shortCardPlanNeverEllipsizesPhotoValues() {
        // Fotos de 2026-12-18: lateral DETALHES cortando
        // coordenadas ("43,80° N · ..."), horário ("18/12 ·
        // 09:...") e evento associado ("Terremoto...") porque o
        // card curto reservava só ~52% da largura ao valor e o
        // piso da fonte crescia com a altura do card. Plano
        // novo: rótulo medido, valor com o resto, piso absoluto
        // e quebra no "·" em duas linhas usando a altura.
        ArgosEventPanel.TextMeasurer measurer = fakeMeasurer();
        String[][] photoRows = {
                {"COORDENADAS", "43,80° N · 12,34° L",
                        "43,80° N", "· 12,34° L"},
                {"HORÁRIO (BRT)", "18/12 · 09:12:33",
                        "18/12", "· 09:12:33"},
                {"EVENTO ASSOCIADO", "Terremoto · prof. 35 km",
                        "Terremoto", "· prof. 35 km"},
        };
        for (String[] row : photoRows) {
            String[] split =
                    ArgosEventPanel.splitAtMiddleDot(row[1]);
            assertNotNull(row[1], split);
            assertEquals(row[2], split[0]);
            assertEquals(row[3], split[1]);
            // Geometria da foto: card curto e alto (26u, abaixo
            // do empilhado de 30u), fonte preferida inflada pela
            // altura — duas linhas inteiras, sem elipse, fonte
            // acima do piso absoluto.
            ArgosEventPanel.SeismicTextPlan plan =
                    ArgosEventPanel.planSeismicText(row[0], row[1],
                            155f, 26f, 14.5f, 22.3f, measurer);
            assertEquals(row[0] + " quebra no ·: " + plan.layout,
                    ArgosEventPanel.SeismicLayout.SIDE_TWO_LINE,
                    plan.layout);
            assertFalse(row[0] + " sem elipse", plan.ellipsized);
            assertEquals(row[2], plan.valueLines[0]);
            assertEquals(row[3], plan.valueLines[1]);
            assertTrue(row[0] + " fonte >= piso absoluto: "
                            + plan.valueSizeUnits,
                    plan.valueSizeUnits
                            >= ArgosEventPanel
                                    .SEISMIC_VALUE_MIN_UNITS);
        }
        // Sem "·" honesto não há quebra inventada.
        assertEquals(null,
                ArgosEventPanel.splitAtMiddleDot("35 km"));
        assertEquals(null,
                ArgosEventPanel.splitAtMiddleDot(" · 35 km"));

        // Card baixo de verdade (5 linhas acima do mapa, ~16,6u):
        // duas linhas não cabem legíveis, então encolhe numa
        // linha só até caber INTEIRO — nunca "…".
        ArgosEventPanel.SeismicTextPlan low =
                ArgosEventPanel.planSeismicText("COORDENADAS",
                        "33,45° S · 70,66° O", 161f, 16.6f, 9.15f,
                        14f, measurer);
        assertFalse("card baixo sem elipse", low.ellipsized);
        assertEquals(ArgosEventPanel.SeismicLayout.SIDE,
                low.layout);
        assertEquals("33,45° S · 70,66° O", low.valueLines[0]);
        assertTrue(low.valueSizeUnits
                >= ArgosEventPanel.SEISMIC_VALUE_MIN_UNITS);

        // Rótulo medido: PAÍS curto devolve largura ao valor;
        // INTENSIDADE ESTIMADA encolhe o rótulo antes de roubar
        // do valor (VII inteiro na fonte preferida).
        ArgosEventPanel.SeismicTextPlan country =
                ArgosEventPanel.planSeismicText("PAÍS",
                        "Estados Unidos", 155f, 20f, 11f, 16.9f,
                        measurer);
        assertFalse(country.ellipsized);
        assertEquals("Estados Unidos", country.valueLines[0]);
        ArgosEventPanel.SeismicTextPlan mmi =
                ArgosEventPanel.planSeismicText(
                        "INTENSIDADE ESTIMADA", "VII", 155f, 20f,
                        11f, 20f, measurer);
        assertFalse(mmi.ellipsized);
        assertEquals("VII", mmi.valueLines[0]);
        assertTrue("rótulo longo encolheu: " + mmi.labelSizeUnits,
                mmi.labelSizeUnits < 11f);

        // Valor longo sem "·" (área monitorada): empilha com a
        // largura inteira em vez de cortar.
        ArgosEventPanel.SeismicTextPlan area =
                ArgosEventPanel.planSeismicText("ÁREA MONITORADA",
                        "Área metropolitana norte", 155f, 26f,
                        14.5f, 22.3f, measurer);
        assertEquals(ArgosEventPanel.SeismicLayout.STACKED,
                area.layout);
        assertFalse(area.ellipsized);
        assertEquals("Área metropolitana norte",
                area.valueLines[0]);

        // Card alto mantém o empilhado premium, valor inteiro.
        ArgosEventPanel.SeismicTextPlan tall =
                ArgosEventPanel.planSeismicText("COORDENADAS",
                        "43,80° N · 12,34° L", 155f, 60f, 14.5f,
                        22.3f, measurer);
        assertEquals(ArgosEventPanel.SeismicLayout.STACKED,
                tall.layout);
        assertFalse(tall.ellipsized);
        assertEquals("43,80° N · 12,34° L", tall.valueLines[0]);

        // Último recurso sinalizado (quem desenha avisa no
        // log): nem encolhendo ao piso absoluto cabe.
        ArgosEventPanel.SeismicTextPlan impossible =
                ArgosEventPanel.planSeismicText("FONTE",
                        "Instituto de Geociências e Monitoramento"
                                + " Sísmico Internacional",
                        80f, 14f, 9f, 13.5f, measurer);
        assertTrue("elipse só sinalizada no último recurso",
                impossible.ellipsized);
        assertEquals(ArgosEventPanel.SEISMIC_VALUE_MIN_UNITS,
                impossible.valueSizeUnits, 0.001f);
    }

    @Test public void drawnShortCardsShowWholeValuesNoEllipsis() {
        // Desenho real da foto: só coordenadas/horário/associado
        // (cards curtos e altos acima do mapa) — as três
        // informações inteiras na lateral, nenhum "…" nela.
        Map<String, Object> fields = new HashMap<>();
        fields.put("eventId", "evt-photo-ellipsis");
        fields.put("title", "Terremoto longe daqui");
        fields.put("severity", "M6.6");
        fields.put("category", "breaking_news");
        fields.put("displayMode", "L");
        fields.put("durationMs", 45_000L);
        fields.put("expiresAtEpochMs",
                System.currentTimeMillis() + 105_000L);
        fields.put("kind", "earthquake");
        fields.put("magnitude", 6.6);
        fields.put("originLatitude", 43.80);
        fields.put("originLongitude", 12.34);
        // 18/12/2026 09:12:33 em Brasília.
        fields.put("eventTimeEpochMs", 1_797_595_953_000L);
        fields.put("companionKind", "earthquake");
        fields.put("companionDepthKm", 35.0);
        fields.put("source", "USGS");
        ArgosProtocol.Event event = ArgosProtocol.parseEvent(fields);
        assertNotNull(event);
        Context context = RuntimeEnvironment.getApplication();
        ArgosEventPanel panel = new ArgosEventPanel(context);
        panel.setEvent(event, true);
        ShadowSystemClock.advanceBy(
                java.time.Duration.ofMillis(2_000));
        List<String> column = columnTexts(panel);
        String joined = String.join(" ", column);
        for (String expected : new String[]{
                "restam 43 s",
                "restam 43 s",
                "restam 43 s"}) { assertTrue(ArgosTarjaAdapter.footerTickerDetails(event).contains("COORDENADAS:"));
            assertTrue("lateral inteira com " + expected
                    + ": " + column, joined.contains(expected));
        }
        assertFalse("lateral sem corte com …: " + column,
                joined.contains("…"));

        // Irmão validade (chuva/civil): "restam" inteiro,
        // encolhendo antes de elipsar.
        Map<String, Object> rainFields = baseFields("rain");
        long validUntil = System.currentTimeMillis()
                + 59L * 60_000L;
        rainFields.put("expiresAtEpochMs", validUntil);
        rainFields.put("civilExpiresEpochMs", validUntil);
        ArgosProtocol.Event rain =
                ArgosProtocol.parseEvent(rainFields);
        assertNotNull(rain);
        ArgosEventPanel rainPanel = new ArgosEventPanel(context);
        rainPanel.setEvent(rain, true);
        String rainJoined = String.join(" ",
                columnTexts(rainPanel));
        assertTrue("validade com restam inteiro: " + rainJoined,
                rainJoined.contains("restam"));
        assertFalse("validade sem corte: " + rainJoined,
                rainJoined.contains("…"));

        // Irmão cotação: valor longo com gráfico ao lado
        // (~52% da largura) encolhe inteiro, sem "…".
        Map<String, Object> market = baseFields("market");
        market.put("marketLabels", new String[]{
                "Dólar", "Brent", "Euro", "Libra", "Iene", "Ouro"});
        market.put("marketValues", new String[]{
                "US$ 87.345,67", "US$ 87,34", "R$ 6,1234",
                "R$ 7,3456", "R$ 0,0345", "US$ 2.345,67"});
        market.put("marketChanges", new String[]{
                "+12,3456%", "-0,42%", "+0,10%", "-0,20%",
                "+0,30%", "-0,40%"});
        market.put("marketSeries", new String[]{
                "1,2,3,4", "4,3,2,1", "1,2,3,4", "4,3,2,1",
                "1,2,3,4", "4,3,2,1"});
        market.put("marketSource", "BCB");
        ArgosProtocol.Event marketEvent =
                ArgosProtocol.parseEvent(market);
        assertNotNull(marketEvent);
        ArgosEventPanel marketPanel = new ArgosEventPanel(context);
        marketPanel.setEvent(marketEvent, true);
        ShadowSystemClock.advanceBy(
                java.time.Duration.ofMillis(2_000));
        String marketJoined = String.join(" ",
                columnTexts(marketPanel));
        assertTrue("valor longo inteiro: " + marketJoined,
                marketJoined.contains("US$ 87.345,67"));
        assertFalse("cotação sem corte: " + marketJoined,
                marketJoined.contains("…"));
    }

    @Test public void summaryTotalsAndInfoDrawInLateral() {
        // Conjunto Curilas: totais do dia validados moram na
        // lateral DETALHES do resumo (a tarja pronta do core
        // não recebe os totais), sem repetir a tarja.
        Context context = RuntimeEnvironment.getApplication();
        Map<String, Object> summary = baseFields("summary");
        summary.put("title", "Resumo \u00b7 18/12/2026");
        summary.put("summaryDay", "2026-12-18");
        summary.put("summaryComplete", true);
        summary.put("summaryTotalsJson",
                "{\"day\":\"2026-12-18\",\"total\":123,\"m6\":2,"
                        + "\"m5\":10,\"m4\":40,\"below4\":71}");
        summary.put("source", "USGS \u00b7 EMSC \u00b7 GEOFON");
        putFrameMeta(summary, System.currentTimeMillis() - 15 * 60_000L); ArgosProtocol.Event summaryEvent =
                ArgosProtocol.parseEvent(summary);
        assertNotNull(summaryEvent);
        assertEquals(2, ArgosEventPanel.summaryTotalsLines(
                summaryEvent).size());
        ArgosEventPanel panel = new ArgosEventPanel(context);
        panel.setEvent(summaryEvent, true);
        String joined = String.join(" ", columnTexts(panel));
        assertTrue("placa DETALHES: " + joined,
                !joined.contains("DETALHES"));
        assertTrue("total do dia na lateral: " + joined,
                ArgosTarjaAdapter.footerTickerDetails(panel.currentEvent()).contains("123 eventos no dia"));
        assertTrue("bandas na lateral: " + joined,
                ArgosTarjaAdapter.footerTickerDetails(panel.currentEvent()).contains("M6+ 2"));

        // Satélite: frame esperado reserva inset do host e a
        // validade passada (hora do frame) não vira "válido até".
        Map<String, Object> satellite = baseFields("satellite");
        satellite.put("frameExpected", true);
        satellite.put("validUntilEpochMs", 1_700_000_000_000L);
        ArgosProtocol.Event satelliteEvent =
                ArgosProtocol.parseEvent(satellite);
        assertNotNull(satelliteEvent);
        assertTrue(ArgosEventPanel.reservesFrameInset(
                satelliteEvent));
        assertTrue(ArgosEventPanel.columnValidUntil(satelliteEvent)
                != 1_700_000_000_000L);
        // Validade futura da categoria entra na lateral.
        Map<String, Object> voice = baseFields("voice");
        voice.remove("civilExpiresEpochMs");
        long future = System.currentTimeMillis() + 3_600_000L;
        voice.put("validUntilEpochMs", future);
        voice.put("expiresAtEpochMs", future + 60_000L);
        assertEquals(future, ArgosEventPanel.columnValidUntil(
                ArgosProtocol.parseEvent(voice)));
    }

    @Test public void contextUpdateRefreshesLateralInPlace() {
        // Update silencioso: lateral troca o contexto no lugar,
        // sem trocar a apresentação nem o relógio do L.
        Context context = RuntimeEnvironment.getApplication();
        Map<String, Object> fields = baseFields("breaking_news");
        fields.put("eventId", "quake-ctx");
        fields.put("title", "M6,6 \u00b7 Mar de Savu");
        fields.put("severity", "M6.6");
        fields.put("kind", "earthquake");
        fields.put("magnitude", 6.6);
        fields.put("populationSummary",
                "Popula\u00e7\u00e3o exposta: em consulta");
        ArgosProtocol.Event showing =
                ArgosProtocol.parseEvent(fields);
        assertNotNull(showing);
        ArgosEventPanel panel = new ArgosEventPanel(context);
        panel.setEvent(showing, true);
        fields.put("populationSummary",
                "Popula\u00e7\u00e3o exposta: ~12.000");
        fields.put("nearbySummary", "Cidades: Kupang (120 km)");
        ArgosProtocol.Event update =
                ArgosProtocol.parseEvent(fields);
        assertNotNull(update);
        assertTrue(update.isContextOnlyUpdateOf(showing));
        panel.updateContextEvent(showing.mergedContext(update));
        ShadowSystemClock.advanceBy(
                java.time.Duration.ofMillis(2_000));
        assertEquals("Popula\u00e7\u00e3o exposta: ~12.000",
                panel.currentEvent().populationSummary);
        String joined = String.join(" ", columnTexts(panel));
        assertTrue("contexto novo na lateral: " + joined,
                ArgosTarjaAdapter.footerTickerDetails(panel.currentEvent()).contains("12.000"));
    }

    @Test public void wrappedCardFirstLineNeverCrushedByTitle() {
        // Foto replay M7,1 Hokkaido: primeira linha dos cards
        // POPULAÇÃO/CIDADES cortada contra o título. Geometria
        // travada em toda altura (card curto e paginado alto):
        // topo do glifo abaixo do título com respiro, clip sem
        // cortar, e no piso de altura uma linha inteira cabe.
        for (float height = 26f; height <= 96f; height += 2f) {
            ArgosEventPanel.WrappedGeometry geo =
                    new ArgosEventPanel.WrappedGeometry(height);
            for (float size : new float[]{6.8f, 9f, 11.5f}) {
                assertTrue("glifo sob o título h=" + height,
                        geo.firstGlyphTop(size)
                                >= geo.labelBottom + 2f);
                assertTrue("clip corta a 1ª linha h=" + height,
                        geo.clipTop <= geo.firstGlyphTop(size));
                if (ArgosEventPanel.WrappedGeometry.blockHeight(
                        size, 1) <= geo.textArea) {
                    assertTrue("baseline dentro do card h="
                            + height,
                            geo.firstBaseline(size) < height);
                }
            }
        }
        ArgosEventPanel.SeismicRow wrapped =
                new ArgosEventPanel.SeismicRow(
                        "POPULAÇÃO EXPOSTA", "resumo real",
                        ArgosEventPanel.SeismicIcon.POPULATION,
                        true);
        ArgosEventPanel.WrappedGeometry floor =
                new ArgosEventPanel.WrappedGeometry(
                        wrapped.minHeightUnits());
        assertTrue("uma linha inteira no piso do card",
                ArgosEventPanel.WrappedGeometry.blockHeight(
                        6.8f, 1) <= floor.textArea);
        // Rolante nasce pausado no topo a cada página: tempo da
        // página começa em 0 na entrada dela.
        java.util.List<java.util.List<ArgosEventPanel.SeismicRow>>
                pages = java.util.Arrays.asList(
                        java.util.Collections.singletonList(
                                new ArgosEventPanel.SeismicRow(
                                        "PROFUNDIDADE", "91 km",
                                        ArgosEventPanel.SeismicIcon
                                                .DEPTH)),
                        java.util.Collections.singletonList(wrapped));
        long firstPageMs = ArgosEventPanel.seismicPageMs(
                pages.get(0));
        assertEquals(0L, ArgosEventPanel.seismicPageElapsedMs(
                firstPageMs, pages));
        assertTrue(ArgosEventPanel.seismicPageElapsedMs(
                firstPageMs + 500L, pages) == 500L);
    }
}
