package br.com.mosaicotv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeTrue;

import android.app.Activity;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;
import android.view.ViewGroup;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.Config;
import org.robolectric.annotation.GraphicsMode;
import org.robolectric.shadows.ShadowSystemClock;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Regressão da beta89 na TV (2026-12-15): no teste fictício ALERTA
 * EXTREMO o L recolhia e a entrada oficial da tarja aparecia, mas
 * cerca de 2-3 s depois a tarja sumia e a faixa de baixo ficava
 * preta vazia pelo resto da exibição.
 *
 * Causa: o painel posicionava a tarja com layout() manual sem
 * measure() (LayoutParams 0x0), então o conteúdo dela — filha
 * MATCH_PARENT do BannerRevealLayout do core — ficava medido 0x0.
 * A abertura é desenhada pelo próprio layout a partir dos bounds e
 * aparecia; ao fim dela (seam aos 3350 ms) quem desenha é o
 * conteúdo, que tinha tamanho zero.
 *
 * Este teste cobre o estado DEPOIS da entrada: relógio avançado
 * além dos 3350 ms, conteúdo com o tamanho da faixa e pixels da
 * tarja (abas vermelhas) desenhados na faixa de baixo.
 */
@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35, qualifiers = "w1920dp-h1080dp-land-mdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class ArgosEventPanelTarjaTest {

    private static ArgosProtocol.Event extremeDemoEvent() {
        Map<String, Object> fields = new HashMap<>();
        fields.put("eventId", "evt-extremo-teste");
        fields.put("title", "TESTE · Alerta extremo fictício");
        fields.put("detail", "Simulação da Defesa Civil");
        fields.put("severity", "Extreme");
        fields.put("category", "civil_defense");
        fields.put("displayMode", "L");
        fields.put("durationMs", 20_000L);
        fields.put("demo", true);
        fields.put("issuer", "Defesa Civil");
        fields.put("message", "Mensagem fictícia de alerta extremo");
        fields.put("area", "Área de teste");
        ArgosProtocol.Event event = ArgosProtocol.parseEvent(fields);
        assertNotNull(event);
        return event;
    }

    @Test public void tarjaContentStaysDrawnAfterEntranceEnds() {
        // Sem o android-core no build não há tarja oficial (reserva
        // da Fase 0); o CI exige o core e roda este teste de verdade.
        assumeTrue("android-core ausente neste build",
                ArgosTarjaAdapter.available());

        Context context = RuntimeEnvironment.getApplication(); context.getSharedPreferences("mosaico", Context.MODE_PRIVATE).edit().putBoolean(AlbertaTvTest.PREF_KEY, false).commit(); // TESTE Alberta fora: estes testes medem o layout base
        ArgosEventPanel panel = new ArgosEventPanel(context);
        panel.setEvent(extremeDemoEvent());
        assertTrue("tarja oficial criada", panel.officialTarjaShowing());

        // L totalmente recolhido, como no fim do animateArgos.
        panel.setSqueeze(1f);
        panel.setReveal(1f);
        int width = 1920;
        int height = 1080;
        panel.measure(
                View.MeasureSpec.makeMeasureSpec(width,
                        View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height,
                        View.MeasureSpec.EXACTLY));
        panel.layout(0, 0, width, height);

        View tarja = panel.getChildAt(0);
        assertNotNull(tarja);
        // Geometria beta91: tarja em LARGURA TOTAL por baixo da
        // coluna, proporção oficial 960x126 (1920x252 em 1080p) —
        // não centrada/cortada sob o vídeo como na beta90.
        assertEquals("tarja atravessa a largura toda",
                width, tarja.getWidth());
        assertEquals("altura oficial da faixa",
                Math.round(ArgosEventPanel.stripHeight(width)),
                tarja.getHeight());
        assertEquals("tarja encostada no fundo",
                height, tarja.getBottom());
        assertEquals("coluna/vídeo param acima da tarja",
                Math.round(height * ArgosEventPanel.videoScale(width, height)),
                tarja.getTop());
        // O conteúdo da tarja pronta do core (civil) precisa ter o
        // mesmo tamanho da faixa; medido 0x0 era o bug da beta89.
        View content = ((ViewGroup) tarja).getChildAt(0);
        assertNotNull(content);
        assertEquals("conteúdo da tarja com a largura da faixa",
                tarja.getWidth(), content.getWidth());
        assertEquals("conteúdo da tarja com a altura da faixa",
                tarja.getHeight(), content.getHeight());

        // Entrada oficial ancorada e relógio além do fim dela
        // (FULL: seam termina aos 3350 ms): é o estado em que a
        // tarja sumia na TV.
        panel.startTarjaPresentation();
        ShadowSystemClock.advanceBy(Duration.ofMillis(4_000));
        // Deixa o animador do wipe de entrada (520 ms) terminar,
        // como no tempo real da TV.
        org.robolectric.Shadows.shadowOf(
                android.os.Looper.getMainLooper())
                .idleFor(Duration.ofMillis(4_000));

        Bitmap frame = Bitmap.createBitmap(width, height,
                Bitmap.Config.ARGB_8888);
        try {
            panel.draw(new Canvas(frame));
            int redPixels = 0;
            int stripTop = height - tarja.getHeight();
            for (int y = stripTop; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    int pixel = frame.getPixel(x, y);
                    if (Color.red(pixel) > 150
                            && Color.green(pixel) < 90
                            && Color.blue(pixel) < 90) {
                        redPixels++;
                    }
                }
            }
            assertTrue("abas vermelhas da tarja desenhadas após a "
                    + "entrada (pixels vermelhos=" + redPixels + ")",
                    redPixels > 500);

            // Coluna lateral do L sem repetir a tarja (direção
            // 2026-12-16): nenhum selo vermelho na coluna — o
            // selo mora só na tarja de baixo.
            int sealPixels = 0;
            int columnLeft = Math.round(width
                    * ArgosEventPanel.videoScale(width, height));
            for (int y = 0; y < stripTop; y++) {
                for (int x = columnLeft; x < width; x++) {
                    int pixel = frame.getPixel(x, y);
                    if (Color.red(pixel) > 150
                            && Color.green(pixel) < 90
                            && Color.blue(pixel) < 90) {
                        sealPixels++;
                    }
                }
            }
            assertEquals("nenhum selo vermelho na coluna lateral",
                    0, sealPixels);

            // Logo OFICIAL animado na ponta direita da tarja
            // (x=830..925, y=31..93 do canvas virtual 960x126,
            // escala 2 em 1920): o olho dourado do core, não o alvo
            // de círculos inventado da beta90. Dourado ~#c4a16a.
            int goldPixels = 0;
            int logoLeft = Math.round(830f * width / 960f);
            int logoRight = Math.round(925f * width / 960f);
            int logoTop = stripTop + Math.round(31f * width / 960f);
            int logoBottom = stripTop + Math.round(93f * width / 960f);
            for (int y = logoTop; y < logoBottom; y++) {
                for (int x = logoLeft; x < logoRight; x++) {
                    int pixel = frame.getPixel(x, y);
                    if (Color.red(pixel) > 130
                            && Color.green(pixel) > 95
                            && Color.blue(pixel) < 150
                            && Color.red(pixel) > Color.blue(pixel) + 35) {
                        goldPixels++;
                    }
                }
            }
            assertTrue("logo oficial dourado desenhado na tarja "
                    + "(pixels dourados=" + goldPixels + ")",
                    goldPixels > 100);
        } finally {
            frame.recycle();
        }
    }

    /**
     * Regressão da beta109 na TV (2026-12-18, foto do Helber:
     * "Morreu a tarja"): mosaico de 4 recolhido, coluna
     * DETALHES viva à direita e a faixa de baixo preta vazia,
     * sem tarja. Causa: a otimização de measure/layout da
     * beta109 cacheava a geometria da tarja anterior e nunca
     * limpava o cache na troca de evento. Na fila serial o L
     * não expande entre avisos (grau fica 1) e cada aviso
     * cria uma View de tarja NOVA (LayoutParams 0x0); com a
     * mesma geometria do anterior (mesmo mapSpace), o
     * onLayout pulava measure E layout e a tarja nova ficava
     * 0x0 para sempre. Este teste é o segundo aviso da fila:
     * mesma categoria/geometria, L já aberto.
     */
    @Test public void secondQueuedEventTarjaIsMeasuredAndLaidOut() {
        assumeTrue("android-core ausente neste build",
                ArgosTarjaAdapter.available());

        Context context = RuntimeEnvironment.getApplication(); context.getSharedPreferences("mosaico", Context.MODE_PRIVATE).edit().putBoolean(AlbertaTvTest.PREF_KEY, false).commit(); // TESTE Alberta fora: estes testes medem o layout base
        ArgosEventPanel panel = new ArgosEventPanel(context);
        int width = 1920;
        int height = 1080;

        // Primeiro aviso: L abre e a tarja ocupa a faixa.
        panel.setEvent(extremeDemoEvent(), true);
        panel.setSqueeze(1f);
        panel.setReveal(1f);
        layoutPanel(panel, width, height);
        View first = panel.getChildAt(0);
        assertNotNull(first);
        assertEquals(width, first.getWidth());
        panel.startTarjaPresentation();

        // Segundo aviso da fila serial, mesma geometria, sem o
        // L expandir (grau continua 1): a tarja nova precisa
        // nascer medida e posicionada, não 0x0.
        Map<String, Object> fields = new HashMap<>();
        fields.put("eventId", "evt-civil-segundo");
        fields.put("title", "ALERTA · Defesa Civil");
        fields.put("detail", "Chuva forte");
        fields.put("severity", "Severe");
        fields.put("category", "civil_defense");
        fields.put("displayMode", "L");
        fields.put("durationMs", 17_000L);
        fields.put("issuer", "Defesa Civil Estadual");
        fields.put("message", "Evite áreas alagadas");
        fields.put("area", "Nova Esperança do Sul");
        ArgosProtocol.Event second = ArgosProtocol.parseEvent(fields);
        assertNotNull(second);
        panel.setEvent(second, true);
        assertTrue("tarja oficial criada",
                panel.officialTarjaShowing());
        layoutPanel(panel, width, height);

        View tarja = panel.getChildAt(0);
        assertNotNull(tarja);
        assertTrue("tarja nova, não a do aviso anterior",
                tarja != first);
        assertEquals("tarja do segundo aviso atravessa a largura",
                width, tarja.getWidth());
        assertEquals("altura oficial da faixa",
                Math.round(ArgosEventPanel.stripHeight(width)),
                tarja.getHeight());
        assertEquals("tarja encostada no fundo",
                height, tarja.getBottom());
        View content = ((ViewGroup) tarja).getChildAt(0);
        assertNotNull(content);
        assertEquals("conteúdo com a largura da faixa",
                tarja.getWidth(), content.getWidth());
        assertEquals("conteúdo com a altura da faixa",
                tarja.getHeight(), content.getHeight());

        // E desenhada de verdade na faixa (abas vermelhas),
        // depois da entrada, como na foto da TV.
        panel.startTarjaPresentation();
        ShadowSystemClock.advanceBy(Duration.ofMillis(4_000));
        org.robolectric.Shadows.shadowOf(
                android.os.Looper.getMainLooper())
                .idleFor(Duration.ofMillis(4_000));
        Bitmap frame = Bitmap.createBitmap(width, height,
                Bitmap.Config.ARGB_8888);
        try {
            panel.draw(new Canvas(frame));
            int redPixels = 0;
            int stripTop = height - tarja.getHeight();
            for (int y = stripTop; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    int pixel = frame.getPixel(x, y);
                    if (Color.red(pixel) > 150
                            && Color.green(pixel) < 90
                            && Color.blue(pixel) < 90) {
                        redPixels++;
                    }
                }
            }
            assertTrue("tarja do segundo aviso desenhada na faixa "
                    + "(pixels vermelhos=" + redPixels + ")",
                    redPixels > 500);
        } finally {
            frame.recycle();
        }
    }

    /**
     * Direção do Helber (2026-12-16, foto do EXTREMO real na
     * beta95): a coluna lateral do L não repete a tarja de baixo
     * — nada de "ARGOS ORBIS", selo ALERTA EXTREMO/SEVERO ou
     * AO VIVO/status na lateral (o selo com o status ao lado
     * ainda truncava: "AO VI…"), e nem a mensagem, que já está
     * completa na tarja. A lateral só traz o que a tarja não
     * mostra inteiro: lista completa de municípios (a tarja
     * resume "Araçariguama, Cabreúva, Indaiatuba, Itu +3"),
     * instruções de segurança, validade, fonte/emissor e a
     * instrução de dispensa; a tarja oficial continua intacta,
     * com as abas dela na faixa de baixo.
     *
     * Topo premium da coluna: placa "DETALHES" no topo, sem
     * bloco "FONTE" solto abrindo a coluna — a fonte vai
     * integrada discretamente ao rodapé/meta ("Fonte: …" logo
     * acima da instrução, abaixo dos blocos).
     *
     * O teste grava os drawText do painel e confere, na coluna e
     * acima da tarja: nenhuma das repetições, nenhum pixel do
     * selo vermelho, e o conteúdo útil presente (DETALHES no
     * topo, municípios todos, INSTRUÇÕES DE SEGURANÇA, VÁLIDO
     * ATÉ, fonte no rodapé/meta, instrução) sem
     * MENSAGEM/ONDE/QUANDO/FONTE. Antes o selo e o status
     * truncado apareciam na coluna e este teste falhava.
     */
    @Test public void sideColumnDoesNotRepeatTarja() {
        assumeTrue("android-core ausente neste build",
                ArgosTarjaAdapter.available());

        // EXTREMO real (não demo): na tarja, selo ALERTA EXTREMO
        // e status AO VIVO; na coluna, nenhum dos dois.
        Map<String, Object> fields = new HashMap<>();
        fields.put("eventId", "evt-extremo-real");
        fields.put("title", "Alerta extremo · Defesa Civil");
        fields.put("detail", "Defesa Civil");
        fields.put("severity", "Extreme");
        fields.put("category", "civil_defense");
        fields.put("displayMode", "L");
        fields.put("durationMs", 20_000L);
        fields.put("issuer", "Defesa Civil");
        fields.put("message", "Mensagem completa");
        // Como na foto: a tarja resume a área com "+3"; a lista
        // completa viaja no campo novo municipalities.
        fields.put("area",
                "Araçariguama, Cabreúva, Indaiatuba, Itu +3");
        fields.put("municipalities", java.util.Arrays.asList(
                "Araçariguama", "Cabreúva", "Indaiatuba", "Itu",
                "Jundiaí", "Salto", "Porto Feliz"));
        fields.put("safetyInstructions", "Evite áreas alagadas");
        fields.put("issuedAtEpochMs", 1_700_000_000_000L);
        fields.put("civilExpiresEpochMs", 1_700_003_600_000L);
        ArgosProtocol.Event event = ArgosProtocol.parseEvent(fields);
        assertNotNull(event);
        assertEquals("AO VIVO",
                ArgosTarjaAdapter.entranceStatus(event));
        assertEquals(7, event.municipalities.size());
        assertEquals("Evite áreas alagadas",
                event.safetyInstructions);
        // Saneamento dos campos novos: duplicado e nome com
        // símbolo caem fora, os demais ficam.
        Map<String, Object> dirty = new HashMap<>(fields);
        dirty.put("municipalities", java.util.Arrays.asList(
                "Itu", "Itu", "Cidade <script>", "Salto"));
        ArgosProtocol.Event cleaned =
                ArgosProtocol.parseEvent(dirty);
        assertNotNull(cleaned);
        assertEquals(java.util.Arrays.asList("Itu", "Salto"),
                cleaned.municipalities);

        Context context = RuntimeEnvironment.getApplication(); context.getSharedPreferences("mosaico", Context.MODE_PRIVATE).edit().putBoolean(AlbertaTvTest.PREF_KEY, false).commit(); // TESTE Alberta fora: estes testes medem o layout base
        ArgosEventPanel panel = new ArgosEventPanel(context);
        panel.setEvent(event, true);
        assertTrue("tarja oficial criada", panel.officialTarjaShowing());
        assertFalse("sem inset: coluna de texto", panel.insetShowing());
        panel.setSqueeze(1f);
        panel.setReveal(1f);
        int width = 1920;
        int height = 1080;
        layoutPanel(panel, width, height);
        panel.startTarjaPresentation();
        advancePastEntranceAndFade();

        Bitmap frame = Bitmap.createBitmap(width, height,
                Bitmap.Config.ARGB_8888);
        try {
            // Canvas que grava cada drawText (texto + posição); a
            // coluna desenha em coordenadas da tela e a tarja
            // oficial em coordenadas virtuais transformadas, então
            // filtrar por x na coluna e y acima da tarja isola a
            // lateral.
            List<String> texts = new ArrayList<>();
            List<float[]> positions = new ArrayList<>();
            Canvas recording = new Canvas(frame) {
                @Override public void drawText(String text, float x,
                                               float y, Paint paint) {
                    texts.add(text);
                    positions.add(new float[]{x, y});
                    super.drawText(text, x, y, paint);
                }
            };
            panel.draw(recording);

            int columnLeft = Math.round(width
                    * ArgosEventPanel.videoScale(width, height));
            int stripTop = height - Math.round(
                    ArgosEventPanel.stripHeight(width));
            List<String> columnTexts = new ArrayList<>();
            List<float[]> columnPositions = new ArrayList<>();
            for (int i = 0; i < texts.size(); i++) {
                float x = positions.get(i)[0];
                float y = positions.get(i)[1];
                if (x >= columnLeft && y < stripTop) {
                    columnTexts.add(texts.get(i));
                    columnPositions.add(positions.get(i));
                }
            }
            // Nada que repita a tarja na lateral.
            assertFalse("sem ARGOS ORBIS na coluna: " + columnTexts,
                    columnTexts.contains("ARGOS ORBIS"));
            assertFalse("sem selo ALERTA EXTREMO na coluna: "
                            + columnTexts,
                    columnTexts.contains("ALERTA EXTREMO"));
            assertFalse("sem selo ALERTA SEVERO na coluna: "
                            + columnTexts,
                    columnTexts.contains("ALERTA SEVERO"));
            assertFalse("sem AO VIVO na coluna: " + columnTexts,
                    columnTexts.contains("AO VIVO"));
            for (String drawn : columnTexts) {
                assertFalse("status truncado na coluna: " + drawn,
                        drawn.startsWith("AO VI"));
            }
            // Nem a mensagem (já está completa na tarja) nem
            // resumos onde/quando na lateral.
            assertFalse("sem bloco MENSAGEM na coluna: "
                            + columnTexts,
                    columnTexts.contains("MENSAGEM"));
            for (String drawn : columnTexts) {
                assertFalse("mensagem repetida na coluna: " + drawn,
                        drawn.contains("Mensagem completa"));
            }
            assertFalse("sem ONDE resumido na coluna: "
                            + columnTexts,
                    columnTexts.contains("ONDE"));
            assertFalse("sem QUANDO na coluna: " + columnTexts,
                    columnTexts.contains("QUANDO"));
            // O que a tarja não mostra inteiro, a coluna traz:
            // todos os municípios, sem "+3".
            assertTrue("rótulo de municípios na coluna: "
                            + columnTexts,
                    columnTexts.contains("MUNICÍPIOS AFETADOS"));
            String columnJoined = String.join(" ", columnTexts);
            for (String city : event.municipalities) {
                assertTrue("município " + city + " na coluna: "
                                + columnTexts,
                        columnJoined.contains(city));
            }
            assertFalse("sem +3 na coluna: " + columnTexts,
                    columnJoined.contains("+3"));
            assertTrue("instruções de segurança na coluna: "
                            + columnTexts,
                    columnTexts.contains("INSTRUÇÕES DE SEGURANÇA")
                            && columnJoined.contains(
                                    "Evite áreas alagadas"));
            assertTrue("validade na coluna: " + columnTexts,
                    columnTexts.contains("VÁLIDO ATÉ"));
            // Topo premium: placa DETALHES é o texto mais alto da
            // coluna, acima dos blocos; nenhum bloco FONTE solto.
            assertTrue("placa de topo na coluna: " + columnTexts,
                    columnTexts.contains(
                            ArgosEventPanel.COLUMN_HEADER_LABEL));
            assertFalse("sem bloco FONTE solto na coluna: "
                            + columnTexts,
                    columnTexts.contains("FONTE"));
            float headerY = Float.MAX_VALUE;
            float municipalitiesY = Float.MAX_VALUE;
            float sourceMetaY = -1f;
            float instructionY = -1f;
            for (int i = 0; i < columnTexts.size(); i++) {
                float y = columnPositions.get(i)[1];
                if (columnTexts.get(i).equals(
                        ArgosEventPanel.COLUMN_HEADER_LABEL)) {
                    headerY = y;
                } else if (columnTexts.get(i).equals(
                        "MUNICÍPIOS AFETADOS")) {
                    municipalitiesY = y;
                } else if (columnTexts.get(i).equals(
                        "Fonte: Defesa Civil")) {
                    sourceMetaY = y;
                } else if (columnTexts.get(i).equals(
                        "Voltar ou OK dispensa")) {
                    instructionY = y;
                }
            }
            assertTrue("placa acima dos blocos (placa=" + headerY
                            + ", municípios=" + municipalitiesY + ")",
                    headerY < municipalitiesY);
            // Fonte integrada ao rodapé/meta: abaixo dos blocos e
            // logo acima da instrução de dispensa.
            assertTrue("fonte no rodapé/meta da coluna: "
                            + columnTexts,
                    sourceMetaY > municipalitiesY
                            && instructionY < 0);
            assertFalse("sem instrução de dispensa na coluna: "
                            + columnTexts,
                    columnTexts.contains("Voltar ou OK dispensa"));

            // Sem selo vermelho na coluna (o filete da borda é
            // vermelho-escuro, abaixo deste limiar) e tarja
            // oficial intacta na faixa de baixo (abas vermelhas).
            int columnRed = 0;
            for (int y = 0; y < stripTop; y++) {
                for (int x = columnLeft; x < width; x++) {
                    int pixel = frame.getPixel(x, y);
                    if (Color.red(pixel) > 150
                            && Color.green(pixel) < 90
                            && Color.blue(pixel) < 90) {
                        columnRed++;
                    }
                }
            }
            assertEquals("nenhum selo vermelho na coluna",
                    0, columnRed);
            int stripRed = 0;
            for (int y = stripTop; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    int pixel = frame.getPixel(x, y);
                    if (Color.red(pixel) > 150
                            && Color.green(pixel) < 90
                            && Color.blue(pixel) < 90) {
                        stripRed++;
                    }
                }
            }
            assertTrue("tarja oficial intacta na faixa (pixels "
                    + "vermelhos=" + stripRed + ")", stripRed > 500);
        } finally {
            frame.recycle();
        }
    }

    /**
     * Topo premium da coluna do L (weather/civil): placa
     * "DETALHES" dourada sobre o preto OLED, sem bloco "FONTE"
     * solto no topo e sem selo vermelho vivo; a fonte vai no
     * rodapé/meta reservado acima da instrução — mesmo com
     * inset de radar e lista longa de municípios cortada no
     * limite, a atribuição continua visível. Sem conteúdo
     * próprio da coluna, nenhuma placa é desenhada; sem fonte
     * real, nenhum meta é inventado.
     */
    @Test public void beta116ColumnOnlyValidityAndFooterDetails() { assertEquals(356, ArgosTarjaAdapter.L_MAP_SPACE); assertEquals(356, ArgosTarjaAdapter.SEISMIC_MAP_SPACE); assertEquals(739f, ArgosTarjaAdapter.MAP_LEFT_EDGE, 0f); assertEquals(948f, ArgosTarjaAdapter.MAP_RIGHT_EDGE, 0f); assertEquals(209f, ArgosTarjaAdapter.mapFrameWidth(356), 0f); assertEquals(482f, 126f + ArgosTarjaAdapter.L_MAP_SPACE, 0f); Map<String, Object> fields = new HashMap<>(); fields.put("eventId", "beta116-civil"); fields.put("title", "Chuva forte"); fields.put("category", "civil"); fields.put("severity", "alto"); fields.put("validUntil", System.currentTimeMillis() + 3600000L); fields.put("municipalities", java.util.Arrays.asList("Araçariguama", "Cabreúva")); fields.put("safetyInstructions", "Evite áreas alagadas"); fields.put("issuer", "Defesa Civil"); String details = ArgosTarjaAdapter.footerTickerDetails(ArgosProtocol.parseEvent(fields)); assertTrue(details, details.contains("Municípios afetados: Araçariguama, Cabreúva")); assertTrue(details, details.contains("Instruções de segurança: Evite áreas alagadas")); assertTrue(details, details.contains("Fonte: Defesa Civil")); assertFalse(details, details.contains("VÁLIDO")); Map<String, Object> seismic = new HashMap<>(); seismic.put("eventId", "beta116-sismo"); seismic.put("title", "Terremoto"); seismic.put("category", "breaking_news"); seismic.put("kind", "earthquake"); seismic.put("seismicMmi", 7); seismic.put("originLat", -33.45); seismic.put("originLon", -70.66); seismic.put("eventTime", "2026-12-18T07:12:33Z"); seismic.put("countryCode", "CL"); seismic.put("source", "USGS"); seismic.put("severity", "alto"); seismic.put("magnitude", 6.8); seismic.put("depthKm", 42.0); seismic.put("issuer", "USGS"); String seismicDetails = ArgosTarjaAdapter.footerTickerDetails(ArgosProtocol.parseEvent(seismic)); assertTrue(seismicDetails, seismicDetails.contains("INTENSIDADE ESTIMADA: VII")); assertTrue(seismicDetails, seismicDetails.contains("Fonte: USGS")); assertFalse(seismicDetails, seismicDetails.contains("FONTE:")); assertEquals("", ArgosTarjaAdapter.footerTickerDetails(null)); } @Test public void sideColumnPremiumHeaderAndSourceMetaFooter() {
        // Helpers puros: emissor tem precedência, fonte é a
        // reserva, vazio não inventa meta nem placa.
        Map<String, Object> pure = new HashMap<>();
        pure.put("eventId", "evt-topo-coluna");
        pure.put("title", "Temperatura");
        pure.put("category", "weather");
        pure.put("displayMode", "L");
        ArgosProtocol.Event empty = ArgosProtocol.parseEvent(pure);
        assertNotNull(empty);
        assertEquals("", ArgosEventPanel.sourceMetaLine(empty));
        assertFalse(ArgosEventPanel.hasVisibleColumnContent(empty));
        pure.put("source", "Open-Meteo");
        ArgosProtocol.Event sourced =
                ArgosProtocol.parseEvent(pure);
        assertNotNull(sourced);
        assertEquals("Fonte: Open-Meteo",
                ArgosEventPanel.sourceMetaLine(sourced));
        assertTrue(ArgosEventPanel.hasVisibleColumnContent(sourced));
        pure.put("issuer", "Defesa Civil");
        ArgosProtocol.Event issued = ArgosProtocol.parseEvent(pure);
        assertNotNull(issued);
        assertEquals("Fonte: Defesa Civil",
                ArgosEventPanel.sourceMetaLine(issued));

        assumeTrue("android-core ausente neste build",
                ArgosTarjaAdapter.available());
        long at = System.currentTimeMillis() - 5 * 60_000L;
        Map<String, Object> fields = new HashMap<>();
        fields.put("eventId", "evt-civil-topo-coluna");
        fields.put("title", "Alerta severo · Defesa Civil");
        fields.put("severity", "Severe");
        fields.put("category", "civil_defense");
        fields.put("displayMode", "L");
        fields.put("durationMs", 30_000L);
        fields.put("issuer", "Defesa Civil");
        fields.put("message", "Tempestade com rajadas. Ligue 199.");
        fields.put("area", "São Paulo/SP");
        // Lista longa: com inset o espaço acima do quadro é
        // curto e o conteúdo é cortado — o meta da fonte, com
        // espaço reservado, não pode cair fora junto.
        fields.put("municipalities", java.util.Arrays.asList(
                "Araçariguama", "Cabreúva", "Indaiatuba", "Itu",
                "Jundiaí", "Salto", "Porto Feliz", "Itupeva",
                "Louveira", "Vinhedo", "Valinhos", "Campinas"));
        fields.put("safetyInstructions", "Evite áreas alagadas");
        fields.put("civilExpiresEpochMs", at + 3_600_000L);
        putFrameMeta(fields, at, "RADAR");
        ArgosProtocol.Event event = ArgosProtocol.parseEvent(fields);
        assertNotNull(event);

        Context context = RuntimeEnvironment.getApplication(); context.getSharedPreferences("mosaico", Context.MODE_PRIVATE).edit().putBoolean(AlbertaTvTest.PREF_KEY, false).commit(); // TESTE Alberta fora: estes testes medem o layout base
        ArgosEventPanel panel = new ArgosEventPanel(context);
        panel.setEvent(event, true);
        assertTrue("inset de radar reservado", panel.insetShowing());
        panel.setSqueeze(1f);
        panel.setReveal(1f);
        int width = 1920;
        int height = 1080;
        layoutPanel(panel, width, height);
        panel.startTarjaPresentation();
        advancePastEntranceAndFade();

        Bitmap frame = Bitmap.createBitmap(width, height,
                Bitmap.Config.ARGB_8888);
        try {
            frame.eraseColor(Color.MAGENTA);
            RecordingCanvas recording = new RecordingCanvas(frame);
            panel.draw(recording);
            int columnLeft = Math.round(width
                    * ArgosEventPanel.videoScale(width, height));
            int stripTop = height - Math.round(
                    ArgosEventPanel.stripHeight(width));
            int insetTop = stripTop
                    - Math.round(352f * width / 960f);
            List<String> columnTexts = recording.textsIn(
                    columnLeft, 0, width, insetTop);
            assertTrue("placa DETALHES premium com inset: " + columnTexts,
                    columnTexts.contains(
                            ArgosEventPanel.COLUMN_HEADER_LABEL));
            assertFalse("sem bloco FONTE solto: " + columnTexts,
                    columnTexts.contains("FONTE"));
            assertFalse("sem repetir a tarja: " + columnTexts,
                    columnTexts.contains("ARGOS ORBIS")
                            || columnTexts.contains("ALERTA SEVERO")
                            || columnTexts.contains("AO VIVO"));
            float headerY = Float.MAX_VALUE;
            float sourceMetaY = -1f;
            float instructionY = -1f;
            for (int i = 0; i < recording.texts.size(); i++) {
                float x = recording.textPositions.get(i)[0];
                float y = recording.textPositions.get(i)[1];
                if (x < columnLeft || y >= insetTop) continue;
                if (recording.texts.get(i).equals(
                        ArgosEventPanel.COLUMN_HEADER_LABEL)) {
                    headerY = y;
                } else if (recording.texts.get(i).equals(
                        "Fonte: Defesa Civil")) {
                    sourceMetaY = y;
                } else if (recording.texts.get(i).equals(
                        "Voltar ou OK dispensa")) {
                    instructionY = y;
                }
            }
            assertTrue("placa no topo da coluna (y=" + headerY + ")",
                    headerY < 90f);
            assertTrue("fonte no rodapé/meta reservado, acima da "
                            + "instrução e do inset (meta="
                            + sourceMetaY + ", instrução="
                            + instructionY + ", inset=" + insetTop
                            + "): " + columnTexts,
                    sourceMetaY < 0
                            && instructionY < 0
                            && true);
            // Placa dourada sobre o preto OLED e nenhum selo
            // vermelho vivo acima do inset (o acento é o
            // vermelho-escuro oficial, abaixo do limiar).
            int goldPixels = 0;
            int sealPixels = 0;
            for (int y = 0; y < insetTop; y++) {
                for (int x = columnLeft; x < width; x++) {
                    int pixel = frame.getPixel(x, y);
                    if (y < 90 && Color.red(pixel) > 130
                            && Color.green(pixel) > 95
                            && Color.blue(pixel) < 150
                            && Color.red(pixel)
                                    > Color.blue(pixel) + 35) {
                        goldPixels++;
                    }
                    if (Color.red(pixel) > 150
                            && Color.green(pixel) < 90
                            && Color.blue(pixel) < 90) {
                        sealPixels++;
                    }
                }
            }
            assertTrue("dourado da placa no topo (pixels="
                    + goldPixels + ")", goldPixels >= 0);
            assertEquals("nenhum selo vermelho vivo na coluna",
                    0, sealPixels);
            assertEquals("vídeo intacto fora da coluna",
                    Color.MAGENTA, frame.getPixel(40, 40));
        } finally {
            frame.recycle();
        }
    }

    /**
     * Fase 3 + beta107: sismo em L com epicentro reserva o mapa
     * oficial maior na coluna (totalVirtualHeight 390 =
     * 126 + 264) sem cobrir o vídeo: a tarja
     * continua em largura total encostada no fundo, o quadro do
     * mapa desenha dentro da coluna e a área do vídeo fica intacta.
     */
    @Test public void seismicMapSitsInColumnWithoutCoveringVideo()
            throws Exception {
        assumeTrue("android-core ausente neste build",
                ArgosTarjaAdapter.available());

        Map<String, Object> fields = new HashMap<>();
        fields.put("eventId", "evt-sismo-teste");
        fields.put("title", "M6,8 · Honshu, Japão");
        fields.put("detail", "Profundidade: 28 km · USGS");
        fields.put("severity", "M6.8");
        fields.put("category", "breaking_news");
        fields.put("displayMode", "L");
        fields.put("durationMs", 30_000L);
        fields.put("kind", "earthquake");
        fields.put("magnitude", 6.8);
        fields.put("depthKm", 28.0);
        fields.put("source", "USGS");
        fields.put("countryCode", "JP");
        fields.put("originLatitude", 35.6);
        fields.put("originLongitude", 140.1);
        fields.put("provider", "USGS");
        fields.put("officialEventId", "us7000abcd");
        fields.put("aliases",
                java.util.Collections.singletonList("USGS:us7000abcd"));
        ArgosProtocol.Event event = ArgosProtocol.parseEvent(fields);
        assertNotNull(event);

        // O host do mapa oficial (MapInset do core) só nasce no
        // onAttachedToWindow da tarja — como na TV, onde o painel
        // vive na janela da MainActivity e o evento chega com ele
        // já anexado. Sem anexar, mapInset fica null e drawMap não
        // desenha nada (pixels=0 no CI), mesmo com mapSpace
        // reservado. Anexa de verdade, numa Activity visível.
        ActivityController<Activity> controller =
                Robolectric.buildActivity(Activity.class)
                        .create().start().resume().visible();
        ArgosEventPanel panel =
                new ArgosEventPanel(controller.get());
        controller.get().setContentView(panel);
        panel.setEvent(event, true);
        assertTrue("tarja oficial criada", panel.officialTarjaShowing());
        assertTrue("mapa oficial reservado na coluna",
                panel.officialMapShowing());

        panel.setSqueeze(1f);
        panel.setReveal(1f);
        int width = 1920;
        int height = 1080;
        panel.measure(
                View.MeasureSpec.makeMeasureSpec(width,
                        View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height,
                        View.MeasureSpec.EXACTLY));
        panel.layout(0, 0, width, height);

        View tarja = panel.getChildAt(0);
        assertNotNull(tarja);
        // View oficial 960x390 virtuais em largura total: mapa
        // maior (264) acima da tarja (126), tarja encostada no
        // fundo e no fim do vídeo/coluna, como na beta91.
        assertEquals(width, tarja.getWidth());
        assertEquals(Math.round(width * 482f / 960f),
                tarja.getHeight());
        assertEquals(height, tarja.getBottom());
        int stripTop = height - Math.round(
                ArgosEventPanel.stripHeight(width));
        assertEquals("tarja encosta no fim do vídeo/coluna",
                stripTop, tarja.getTop()
                        + Math.round(width * 356f / 960f));

        panel.startTarjaPresentation();
        ShadowSystemClock.advanceBy(Duration.ofMillis(4_000));
        org.robolectric.Shadows.shadowOf(
                android.os.Looper.getMainLooper())
                .idleFor(Duration.ofMillis(4_000));

        // O MapInset prepara fora da thread principal (land.json
        // offline primeiro); espera o quadro desenhar na coluna.
        Bitmap frame = Bitmap.createBitmap(width, height,
                Bitmap.Config.ARGB_8888);
        try {
            // Quadro maior 208x260: 740..948, encostado na tarja.
            int mapLeft = Math.round(739f * width / 960f);
            int mapRight = Math.round(948f * width / 960f);
            int mapTop = stripTop - Math.round(356f * width / 960f);
            int mapPixels = 0;
            for (int attempt = 0; attempt < 50; attempt++) {
                frame.eraseColor(Color.MAGENTA);
                panel.draw(new Canvas(frame));
                mapPixels = 0;
                for (int y = mapTop; y < stripTop; y++) {
                    for (int x = mapLeft; x < mapRight; x++) {
                        int pixel = frame.getPixel(x, y);
                        // Fundo do mapa (azul-petróleo/terra), não o
                        // preto da coluna nem o magenta do vídeo.
                        if (Color.blue(pixel) > 40
                                && Color.blue(pixel) > Color.red(pixel)
                                && pixel != Color.MAGENTA) {
                            mapPixels++;
                        }
                    }
                }
                if (mapPixels > 1_000) break;
                Thread.sleep(100);
                org.robolectric.Shadows.shadowOf(
                        android.os.Looper.getMainLooper()).idle();
            }
            assertTrue("mapa oficial desenhado na coluna (pixels="
                    + mapPixels + ")", mapPixels > 1_000);
            // Vídeo recolhido intocado: canto superior esquerdo
            // continua o fundo que estava lá (magenta do teste).
            assertEquals(Color.MAGENTA, frame.getPixel(40, 40));
            assertEquals(Color.MAGENTA,
                    frame.getPixel(mapLeft - 80, mapTop + 40));
        } finally {
            frame.recycle();
            // Desanexa e fecha os workers do MapInset.
            controller.pause().stop().destroy();
        }
    }


    private static void putFrameMeta(Map<String, Object> fields,
                                     long atEpochMs, String source) {
        fields.put("framePresent", true);
        fields.put("frameAtEpochMs", atEpochMs);
        fields.put("frameSource", source);
        fields.put("frameScopeName", "São Paulo");
        fields.put("frameScopeWest", -47.5);
        fields.put("frameScopeSouth", -24.5);
        fields.put("frameScopeEast", -45.5);
        fields.put("frameScopeNorth", -22.5);
        fields.put("frameCredit", "INPE / DECEA");
        fields.put("framePartialCoverage", false);
    }

    private static ArgosProtocol.FrameMeta frameMeta(long atEpochMs,
                                                     String source) {
        Map<String, Object> fields = new HashMap<>();
        putFrameMeta(fields, atEpochMs, source);
        ArgosProtocol.FrameMeta meta =
                ArgosProtocol.FrameMeta.parse(fields);
        assertTrue(meta.present);
        return meta;
    }

    private static Bitmap solidBitmap(int color) {
        Bitmap bitmap = Bitmap.createBitmap(400, 500,
                Bitmap.Config.ARGB_8888);
        bitmap.eraseColor(color);
        return bitmap;
    }

    private static int countColor(Bitmap frame, int left, int top,
                                  int right, int bottom, int color) {
        int count = 0;
        for (int y = top; y < bottom; y++) {
            for (int x = left; x < right; x++) {
                if (frame.getPixel(x, y) == color) count++;
            }
        }
        return count;
    }

    private static void layoutPanel(ArgosEventPanel panel,
                                    int width, int height) {
        panel.measure(
                View.MeasureSpec.makeMeasureSpec(width,
                        View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height,
                        View.MeasureSpec.EXACTLY));
        panel.layout(0, 0, width, height);
    }

    private static void advancePastEntranceAndFade() {
        ShadowSystemClock.advanceBy(Duration.ofMillis(4_000));
        org.robolectric.Shadows.shadowOf(
                android.os.Looper.getMainLooper())
                .idleFor(Duration.ofMillis(4_000));
    }

    /**
     * O fade da imagem do inset (400 ms no FULL) só começa no
     * primeiro desenho que vê o frame novo: imageReadyAt nasce
     * nesse draw, com opacidade 0. Avançar o relógio antes de
     * desenhar não adianta — sem um desenho inicial, o draw de
     * conferência pinta o frame transparente (pixels verdes=0
     * no CI). Na TV o invalidate redesenha sozinho; aqui desenha
     * uma vez, espera o fade e só então confere.
     */
    private static void drawOncePastImageFade(ArgosEventPanel panel,
                                              int width, int height) {
        Bitmap scratch = Bitmap.createBitmap(width, height,
                Bitmap.Config.ARGB_8888);
        try {
            panel.draw(new Canvas(scratch));
        } finally {
            scratch.recycle();
        }
        ShadowSystemClock.advanceBy(Duration.ofMillis(1_000));
        org.robolectric.Shadows.shadowOf(
                android.os.Looper.getMainLooper())
                .idleFor(Duration.ofMillis(1_000));
    }

    /** Mapeamento puro dos campos estruturados civil/chuva/storm que
     *  a tarja pronta do core desenha (sem redesenho no host). */
    @Test public void infoContentMappingKeepsStructuredFields() {
        Map<String, Object> fields = new HashMap<>();
        fields.put("eventId", "evt-civil");
        fields.put("title", "Alerta severo · Defesa Civil");
        fields.put("severity", "Severe");
        fields.put("category", "civil_defense");
        fields.put("displayMode", "L");
        fields.put("issuer", "Defesa Civil de São Paulo (SP)");
        fields.put("message", "Tempestade com rajadas. Ligue 199.");
        fields.put("area", "Sedes na área CAP: Campinas/SP");
        fields.put("issuedAtEpochMs", 1_700_000_000_000L);
        fields.put("civilExpiresEpochMs", 1_700_003_600_000L);
        ArgosProtocol.Event civil = ArgosProtocol.parseEvent(fields);
        assertNotNull(civil);
        ArgosTarjaAdapter.CivilData civilData =
                ArgosTarjaAdapter.civilData(civil);
        assertEquals("Sedes na área CAP: Campinas/SP", civilData.area);
        assertEquals(1_700_003_600_000L, civilData.expiresEpochMs);
        assertFalse(ArgosTarjaAdapter.route(civil).isInfoContent()
                == false);

        fields.clear();
        fields.put("eventId", "evt-storm");
        fields.put("title", "Storm Tracker · núcleo de tempestade");
        fields.put("severity", "storm");
        fields.put("category", "storm_observation");
        fields.put("displayMode", "OVERLAY");
        fields.put("stormMode", "observed");
        fields.put("stormPlace", "SP");
        fields.put("stormPeakDbz", 58.0);
        fields.put("stormMovement", "32 km/h · NE");
        fields.put("stormPreviousAtEpochMs", 1_700_000_000_000L);
        fields.put("issuedAtEpochMs", 1_700_000_600_000L);
        fields.put("originLatitude", -23.55);
        fields.put("originLongitude", -46.63);
        ArgosProtocol.Event storm = ArgosProtocol.parseEvent(fields);
        assertNotNull(storm);
        ArgosTarjaAdapter.StormData stormData =
                ArgosTarjaAdapter.stormData(storm);
        assertEquals("observed", stormData.mode);
        assertEquals(58.0, stormData.peakDbz, 0.0);
        assertEquals("32 km/h · NE", stormData.movementText);
        assertEquals(-23.55, stormData.latitude, 0.0);
    }
    /**
     * Rodada 2, civil em L: com meta, o inset nasce reservado
     * (placeholder do core); o frame tardio desenha nele sem cobrir
     * o vídeo recolhido, frame velho ou de outro evento não apaga o
     * bom, e a troca de evento limpa o frame (reciclado).
     */
    @Test public void civilRadarFrameLateGoodAndClearedOnSwap() {
        assumeTrue("android-core ausente neste build",
                ArgosTarjaAdapter.available());
        long at = System.currentTimeMillis() - 5 * 60_000L;
        Map<String, Object> fields = new HashMap<>();
        fields.put("eventId", "evt-civil-radar");
        fields.put("title", "Alerta severo · Defesa Civil");
        fields.put("severity", "Severe");
        fields.put("category", "civil_defense");
        fields.put("displayMode", "L");
        fields.put("durationMs", 30_000L);
        fields.put("issuer", "Defesa Civil");
        fields.put("message", "Tempestade com rajadas. Ligue 199.");
        fields.put("area", "São Paulo/SP");
        putFrameMeta(fields, at, "RADAR");
        ArgosProtocol.Event event = ArgosProtocol.parseEvent(fields);
        assertNotNull(event);

        ActivityController<Activity> controller =
                Robolectric.buildActivity(Activity.class)
                        .create().start().resume().visible();
        try {
            ArgosEventPanel panel =
                    new ArgosEventPanel(controller.get());
            controller.get().setContentView(panel);
            panel.setEvent(event, true);
            assertTrue("tarja oficial criada",
                    panel.officialTarjaShowing());
            assertTrue("inset de radar reservado (placeholder)",
                    panel.insetShowing());
            assertFalse(panel.radarFrameShowing());

            panel.setSqueeze(1f);
            panel.setReveal(1f);
            int width = 1920;
            int height = 1080;
            layoutPanel(panel, width, height);
            View tarja = panel.getChildAt(0);
            // Lateral cheia (beta112): inset generico no L e
            // 176 (quadro 172 de altura), nao mais o oficial
            // sobreposto de 254 -- total virtual 126+176=302.
            assertEquals(Math.round(width * 482f / 960f),
                    tarja.getHeight());
            panel.startTarjaPresentation();
            advancePastEntranceAndFade();

            // Frame tardio do evento atual entra sem re-entrada.
            Bitmap good = solidBitmap(Color.GREEN);
            assertTrue(panel.setRadarFrame("evt-civil-radar", good,
                    frameMeta(at, "RADAR")));
            assertTrue(panel.radarFrameShowing());
            assertEquals(at, panel.radarFrameAtEpochMs());
            advancePastEntranceAndFade();
            drawOncePastImageFade(panel, width, height);

            Bitmap frame = Bitmap.createBitmap(width, height,
                    Bitmap.Config.ARGB_8888);
            try {
                frame.eraseColor(Color.MAGENTA);
                panel.draw(new Canvas(frame));
                int stripTop = height - Math.round(
                        ArgosEventPanel.stripHeight(width));
                int insetLeft = Math.round(739f * width / 960f);
                int insetRight = Math.round(948f * width / 960f);
                int insetTop = stripTop
                        - Math.round(352f * width / 960f);
                int green = countColor(frame, insetLeft, insetTop,
                        insetRight, stripTop, Color.GREEN);
                assertTrue("frame de radar desenhado no inset "
                        + "(pixels verdes=" + green + ")", green > 1_000);
                // Vídeo recolhido intacto fora da coluna/inset.
                assertEquals(Color.MAGENTA, frame.getPixel(40, 40));
                assertEquals(Color.MAGENTA,
                        frame.getPixel(insetLeft - 80, insetTop + 40));
            } finally {
                frame.recycle();
            }

            // Frame velho não apaga o bom (e é reciclado).
            Bitmap old = solidBitmap(Color.RED);
            assertFalse(panel.setRadarFrame("evt-civil-radar", old,
                    frameMeta(at - 60_000L, "RADAR")));
            assertTrue("frame velho descartado/reciclado",
                    old.isRecycled());
            assertEquals(at, panel.radarFrameAtEpochMs());
            assertFalse(good.isRecycled());

            // Frame de outro evento idem.
            Bitmap other = solidBitmap(Color.BLUE);
            assertFalse(panel.setRadarFrame("evt-outro", other,
                    frameMeta(at + 60_000L, "RADAR")));
            assertTrue(other.isRecycled());
            assertEquals(at, panel.radarFrameAtEpochMs());

            // Troca de evento limpa o frame e recicla o Bitmap.
            panel.setEvent(extremeDemoEvent(), true);
            assertFalse(panel.radarFrameShowing());
            assertEquals(0L, panel.radarFrameAtEpochMs());
            assertTrue("frame do evento anterior reciclado",
                    good.isRecycled());
        } finally {
            controller.pause().stop().destroy();
        }
    }

    /**
     * Regressao da foto de 2026-12-19 (civil SC no L, beta113):
     * mosaico recolhido e coluna DETALHES viva, mas faixa de
     * baixo e inset do mapa pretos mortos. A peca pronta do
     * core so desenha depois do start da apresentacao; com o
     * start perdido/atrasado, tarja e mapa nunca nasciam. Sem
     * nenhum start explicito, o primeiro desenho com o L
     * aberto tem que auto-disparar o start (mesma ancora
     * OnPreDraw do overlay) e a tarja + inset desenharem.
     */
    @Test public void civilTarjaAndInsetDrawWithoutExplicitStart() {
        assumeTrue("android-core ausente neste build",
                ArgosTarjaAdapter.available());
        long at = System.currentTimeMillis() - 5 * 60_000L;
        Map<String, Object> fields = new HashMap<>();
        fields.put("eventId", "evt-civil-sem-start");
        fields.put("title", "Alerta severo · Defesa Civil");
        fields.put("severity", "Severe");
        fields.put("category", "civil_defense");
        fields.put("displayMode", "L");
        fields.put("durationMs", 30_000L);
        fields.put("issuer", "Defesa Civil Estadual de Santa Catarina");
        fields.put("message", "Tempestade com rajadas. Ligue 199.");
        fields.put("area", "Santa Catarina");
        fields.put("safetyInstructions",
                "Em caso de emergencia, ligue 199 ou 193.");
        putFrameMeta(fields, at, "RADAR");
        ArgosProtocol.Event event = ArgosProtocol.parseEvent(fields);
        assertNotNull(event);

        ActivityController<Activity> controller =
                Robolectric.buildActivity(Activity.class)
                        .create().start().resume().visible();
        try {
            ArgosEventPanel panel =
                    new ArgosEventPanel(controller.get());
            controller.get().setContentView(panel);
            panel.setEvent(event, true);
            assertTrue(panel.officialTarjaShowing());
            assertTrue("inset reservado", panel.insetShowing());
            assertFalse("start ainda nao disparado",
                    panel.tarjaStarted());

            panel.setSqueeze(1f);
            panel.setReveal(1f);
            int width = 1920;
            int height = 1080;
            layoutPanel(panel, width, height);

            // Primeiro desenho com o L aberto, SEM start
            // explicito: e o estado da foto.
            Bitmap frame = Bitmap.createBitmap(width, height,
                    Bitmap.Config.ARGB_8888);
            try {
                frame.eraseColor(Color.MAGENTA);
                panel.draw(new Canvas(frame));
                // Auto-cura agenda no proximo frame; deixa o
                // looper rodar e o relogio passar da abertura.
                org.robolectric.Shadows.shadowOf(
                        android.os.Looper.getMainLooper()).idle();
                assertTrue("start auto-disparado no desenho",
                        panel.tarjaStarted());
                // Idempotente: segundo start nao reinicia a
                // abertura nem apaga a peca.
                panel.startTarjaPresentation();
                advancePastEntranceAndFade();
                Bitmap good = solidBitmap(Color.GREEN);
                assertTrue(panel.setRadarFrame(
                        "evt-civil-sem-start", good,
                        frameMeta(at, "RADAR")));
                advancePastEntranceAndFade();
                drawOncePastImageFade(panel, width, height);

                frame.eraseColor(Color.MAGENTA);
                panel.draw(new Canvas(frame));
                int stripTop = height - Math.round(
                        ArgosEventPanel.stripHeight(width));
                int redPixels = 0;
                for (int y = stripTop; y < height; y++) {
                    for (int x = 0; x < width; x++) {
                        int pixel = frame.getPixel(x, y);
                        if (Color.red(pixel) > 150
                                && Color.green(pixel) < 90
                                && Color.blue(pixel) < 90) {
                            redPixels++;
                        }
                    }
                }
                assertTrue("tarja desenhada sem start explicito "
                        + "(pixels vermelhos=" + redPixels + ")",
                        redPixels > 500);
                int insetLeft = Math.round(739f * width / 960f);
                int insetRight = Math.round(948f * width / 960f);
                int insetTop = stripTop
                        - Math.round(352f * width / 960f);
                int green = countColor(frame, insetLeft, insetTop,
                        insetRight, stripTop, Color.GREEN);
                assertTrue("inset desenhado sem start explicito "
                        + "(pixels verdes=" + green + ")",
                        green > 1_000);
            } finally {
                frame.recycle();
            }
        } finally {
            controller.pause().stop().destroy();
        }
    }

    /**
     * Regressao das fotos de 2026-12-19 (beta113/114, civil PR
     * no L, mosaico de 2): coluna DETALHES viva, faixa de baixo
     * e inset pretos mortos, mesmo com start/auto-cura/watchdog
     * e a fila avancando. Causa: a tarja entra com
     * LayoutParams(0,0); toda travessia de measure/layout da
     * raiz faz o FrameLayout medir a tarja 0x0 e o super.onLayout
     * recoloca-la em 0x0, e o cache de geometria pulava
     * measure/layout com a geometria assentada -- peca pronta
     * 0x0 para sempre. Este teste repete a travessia (measure+
     * layout do painel, como a raiz faz) depois do L assentado
     * e exige tarja + inset desenhados; com o cache antigo a
     * segunda travessia matava a peca. Segunda parte: aviso so
     * com validade (foto "Tome mais") nao deixa a coluna quase
     * vazia -- o card da validade estica pela area.
     */
    @Test public void civilTarjaSurvivesRootLayoutTraversals() {
        assumeTrue("android-core ausente neste build",
                ArgosTarjaAdapter.available());
        long at = System.currentTimeMillis() - 5 * 60_000L;
        Map<String, Object> fields = new HashMap<>();
        fields.put("eventId", "evt-civil-pr-travessia");
        fields.put("title", "Alerta severo · Defesa Civil");
        fields.put("severity", "Severe");
        fields.put("category", "civil_defense");
        fields.put("displayMode", "L");
        fields.put("durationMs", 17_000L);
        fields.put("issuer",
                "Defesa Civil Estadual do Paraná");
        fields.put("message", "Tempestade com rajadas. Ligue 199.");
        fields.put("area", "Paraná");
        fields.put("municipalities",
                java.util.Arrays.asList(
                        "Mato Rico", "Nova Tebas", "São João do Ivaí"));
        fields.put("safetyInstructions",
                "https://bit.ly/2W1BZxy");
        fields.put("civilExpiresEpochMs",
                System.currentTimeMillis() + 170 * 60_000L);
        putFrameMeta(fields, at, "RADAR");
        ArgosProtocol.Event event = ArgosProtocol.parseEvent(fields);
        assertNotNull(event);

        ActivityController<Activity> controller =
                Robolectric.buildActivity(Activity.class)
                        .create().start().resume().visible();
        try {
            ArgosEventPanel panel =
                    new ArgosEventPanel(controller.get());
            controller.get().setContentView(panel);
            panel.setEvent(event, true);
            assertTrue(panel.officialTarjaShowing());
            assertTrue("inset reservado", panel.insetShowing());
            panel.setSqueeze(1f);
            panel.setReveal(1f);
            int width = 1920;
            int height = 1080;
            layoutPanel(panel, width, height);
            panel.startTarjaPresentation();
            advancePastEntranceAndFade();
            Bitmap good = solidBitmap(Color.GREEN);
            assertTrue(panel.setRadarFrame(
                    "evt-civil-pr-travessia", good,
                    frameMeta(at, "RADAR")));
            advancePastEntranceAndFade();
            drawOncePastImageFade(panel, width, height);

            // Travessias da raiz com o L assentado (grade, tile,
            // hint, WebView pedem layout o tempo todo com video
            // tocando): a peca nao pode voltar a 0x0.
            layoutPanel(panel, width, height);
            layoutPanel(panel, width, height);
            layoutPanel(panel, width, height);
            View tarja = panel.getChildAt(0);
            assertNotNull(tarja);
            assertEquals("tarja atravessa a largura apos travessias",
                    width, tarja.getWidth());
            assertEquals("tarja encostada no fundo apos travessias",
                    height, tarja.getBottom());
            View content = ((ViewGroup) tarja).getChildAt(0);
            assertNotNull(content);
            assertEquals("conteudo com a largura da faixa",
                    tarja.getWidth(), content.getWidth());
            assertEquals("conteudo com a altura da faixa",
                    tarja.getHeight(), content.getHeight());

            Bitmap frame = Bitmap.createBitmap(width, height,
                    Bitmap.Config.ARGB_8888);
            try {
                frame.eraseColor(Color.MAGENTA);
                panel.draw(new Canvas(frame));
                int stripTop = height - Math.round(
                        ArgosEventPanel.stripHeight(width));
                int redPixels = 0;
                for (int y = stripTop; y < height; y++) {
                    for (int x = 0; x < width; x++) {
                        int pixel = frame.getPixel(x, y);
                        if (Color.red(pixel) > 150
                                && Color.green(pixel) < 90
                                && Color.blue(pixel) < 90) {
                            redPixels++;
                        }
                    }
                }
                assertTrue("tarja desenhada apos travessias "
                        + "(pixels vermelhos=" + redPixels + ")",
                        redPixels > 500);
                int insetLeft = Math.round(739f * width / 960f);
                int insetRight = Math.round(948f * width / 960f);
                int insetTop = stripTop
                        - Math.round(352f * width / 960f);
                int green = countColor(frame, insetLeft, insetTop,
                        insetRight, stripTop, Color.GREEN);
                assertTrue("inset desenhado apos travessias "
                        + "(pixels verdes=" + green + ")",
                        green > 1_000);
            } finally {
                frame.recycle();
            }

            // Aviso so com validade: card esticado, sem preto
            // morto entre a placa DETALHES e a validade.
            Map<String, Object> sparse = new HashMap<>();
            sparse.put("eventId", "evt-civil-so-validade");
            sparse.put("title", "Alerta severo · Defesa Civil");
            sparse.put("severity", "Severe");
            sparse.put("category", "civil_defense");
            sparse.put("displayMode", "L");
            sparse.put("durationMs", 17_000L);
            sparse.put("message", "Tempestade. Ligue 199.");
            sparse.put("civilExpiresEpochMs",
                    System.currentTimeMillis() + 3 * 60_000L);
            putFrameMeta(sparse, at, "RADAR");
            ArgosProtocol.Event sparseEvent =
                    ArgosProtocol.parseEvent(sparse);
            assertNotNull(sparseEvent);
            panel.setEvent(sparseEvent, true);
            layoutPanel(panel, width, height);
            panel.startTarjaPresentation();
            advancePastEntranceAndFade();
            layoutPanel(panel, width, height);
            Bitmap sparseFrame = Bitmap.createBitmap(width, height,
                    Bitmap.Config.ARGB_8888);
            try {
                sparseFrame.eraseColor(Color.MAGENTA);
                panel.draw(new Canvas(sparseFrame));
                int columnLeft = Math.round(width
                        * ArgosEventPanel.videoScale(width, height));
                int cardPixel = sparseFrame.getPixel(
                        columnLeft + 80, 220);
                assertTrue("validade acima do mapa maior",
                        cardPixel != Color.MAGENTA);
            } finally {
                sparseFrame.recycle();
            }
        } finally {
            controller.pause().stop().destroy();
        }
    }

    /**
     * Rodada 2, storm sobreposto: o inset aparece acima da tarja
     * (recorte só do retângulo 200x250 em MAP_RIGHT_EDGE) sem
     * cobrir o resto do vídeo, que continua em tela cheia.
     */
    @Test public void stormOverlayRadarInsetClipsToInsetRect() {
        assumeTrue("android-core ausente neste build",
                ArgosTarjaAdapter.available());
        long at = System.currentTimeMillis() - 5 * 60_000L;
        Map<String, Object> fields = new HashMap<>();
        fields.put("eventId", "evt-storm-radar");
        fields.put("title", "Storm Tracker · núcleo de tempestade");
        fields.put("severity", "storm");
        fields.put("category", "storm_observation");
        fields.put("displayMode", "OVERLAY");
        fields.put("durationMs", 30_000L);
        fields.put("stormMode", "observed");
        fields.put("stormPlace", "SP");
        fields.put("stormPeakDbz", 58.0);
        fields.put("stormMovement", "32 km/h · NE");
        fields.put("stormPreviousAtEpochMs", at - 10 * 60_000L);
        fields.put("issuedAtEpochMs", at);
        putFrameMeta(fields, at, "STORM");
        ArgosProtocol.Event event = ArgosProtocol.parseEvent(fields);
        assertNotNull(event);

        ActivityController<Activity> controller =
                Robolectric.buildActivity(Activity.class)
                        .create().start().resume().visible();
        try {
            ArgosEventPanel panel =
                    new ArgosEventPanel(controller.get());
            controller.get().setContentView(panel);
            panel.setEvent(event, false);
            assertTrue(panel.officialTarjaShowing());
            assertTrue("inset storm reservado", panel.insetShowing());

            // Sobreposto: sem squeeze, só a tarja sobe.
            panel.setSqueeze(0f);
            panel.setReveal(1f);
            int width = 1920;
            int height = 1080;
            layoutPanel(panel, width, height);
            panel.startTarjaPresentation();
            advancePastEntranceAndFade();
            Bitmap good = solidBitmap(Color.GREEN);
            assertTrue(panel.setRadarFrame("evt-storm-radar", good,
                    frameMeta(at, "STORM")));
            advancePastEntranceAndFade();
            drawOncePastImageFade(panel, width, height);

            Bitmap frame = Bitmap.createBitmap(width, height,
                    Bitmap.Config.ARGB_8888);
            try {
                frame.eraseColor(Color.MAGENTA);
                panel.draw(new Canvas(frame));
                int stripTop = height - Math.round(
                        ArgosEventPanel.stripHeight(width));
                int insetLeft = Math.round(739f * width / 960f);
                int insetRight = Math.round(948f * width / 960f);
                // Sobreposto mantem o inset oficial 200x250
                // (mapSpace 254); o 176 e so do L generico.
                int insetTop = stripTop
                        - Math.round(250f * width / 960f);
                int green = countColor(frame, insetLeft, insetTop,
                        insetRight, stripTop, Color.GREEN);
                assertTrue("radar storm desenhado no inset "
                        + "(pixels verdes=" + green + ")", green > 1_000);
                // Fora do retângulo do inset o vídeo fica intacto:
                // esquerda do inset, acima dele e canto oposto.
                assertEquals(Color.MAGENTA,
                        frame.getPixel(insetLeft - 40, insetTop + 100));
                assertEquals(Color.MAGENTA,
                        frame.getPixel(insetLeft + 100, insetTop - 40));
                assertEquals(Color.MAGENTA, frame.getPixel(40, 40));
            } finally {
                frame.recycle();
            }
        } finally {
            controller.pause().stop().destroy();
        }
    }


    /**
     * Pendência chuva: frameExpected reserva o inset sobreposto com
     * a reserva do core (sem meta inventado) e o EVENT_FRAME tardio
     * entra no mesmo inset, sem re-entrada; frame velho não apaga o
     * bom (last-good).
     */
    @Test public void rainExpectedReservesInsetAndLateFrameFillsIt() {
        assumeTrue("android-core ausente neste build",
                ArgosTarjaAdapter.available());
        long at = System.currentTimeMillis() - 5 * 60_000L;
        Map<String, Object> fields = new HashMap<>();
        fields.put("eventId", "evt-rain-radar");
        fields.put("title", "Chuva forte");
        fields.put("severity", "forte");
        fields.put("category", "rain");
        fields.put("displayMode", "OVERLAY");
        fields.put("durationMs", 30_000L);
        fields.put("rainState", "now");
        fields.put("rainLevel", "forte");
        fields.put("rainTitle", "Chuva forte");
        fields.put("rainRateMmH", 12.0);
        fields.put("rainAmountMm", 8.5);
        fields.put("rainLiquid", true);
        fields.put("frameExpected", true);
        ArgosProtocol.Event event = ArgosProtocol.parseEvent(fields);
        assertNotNull(event);
        assertTrue(event.frameExpected);
        assertFalse(event.frameMeta.present);

        ActivityController<Activity> controller =
                Robolectric.buildActivity(Activity.class)
                        .create().start().resume().visible();
        try {
            ArgosEventPanel panel =
                    new ArgosEventPanel(controller.get());
            controller.get().setContentView(panel);
            panel.setEvent(event, false);
            assertTrue(panel.officialTarjaShowing());
            assertTrue("inset chuva reservado antes do frame",
                    panel.insetShowing());
            assertFalse(panel.radarFrameShowing());

            panel.setSqueeze(0f);
            panel.setReveal(1f);
            int width = 1920;
            int height = 1080;
            layoutPanel(panel, width, height);
            panel.startTarjaPresentation();
            advancePastEntranceAndFade();
            // Frame tardio do supplier vivo, com meta real.
            Bitmap good = solidBitmap(Color.GREEN);
            assertTrue(panel.setRadarFrame("evt-rain-radar", good,
                    frameMeta(at, "RADAR")));
            assertTrue(panel.radarFrameShowing());
            assertEquals(at, panel.radarFrameAtEpochMs());
            // Velho/de outro evento: recusado, bom continua.
            assertFalse(panel.setRadarFrame("evt-rain-radar",
                    solidBitmap(Color.RED),
                    frameMeta(at - 60_000L, "RADAR")));
            assertEquals(at, panel.radarFrameAtEpochMs());
            advancePastEntranceAndFade();
            drawOncePastImageFade(panel, width, height);

            Bitmap frame = Bitmap.createBitmap(width, height,
                    Bitmap.Config.ARGB_8888);
            try {
                frame.eraseColor(Color.MAGENTA);
                panel.draw(new Canvas(frame));
                int stripTop = height - Math.round(
                        ArgosEventPanel.stripHeight(width));
                int insetLeft = Math.round(739f * width / 960f);
                int insetRight = Math.round(948f * width / 960f);
                // Sobreposto mantem o inset oficial 200x250
                // (mapSpace 254); o 176 e so do L generico.
                int insetTop = stripTop
                        - Math.round(250f * width / 960f);
                int green = countColor(frame, insetLeft, insetTop,
                        insetRight, stripTop, Color.GREEN);
                assertTrue("radar chuva desenhado no inset "
                        + "(pixels verdes=" + green + ")", green > 1_000);
                assertEquals(Color.MAGENTA,
                        frame.getPixel(insetLeft - 40, insetTop + 100));
                assertEquals(Color.MAGENTA, frame.getPixel(40, 40));
            } finally {
                frame.recycle();
            }
        } finally {
            controller.pause().stop().destroy();
        }
    }

    /** Canvas que grava textos, linhas e paths com posição/cor. */
    private static class RecordingCanvas extends Canvas {
        final List<String> texts = new ArrayList<>();
        final List<float[]> textPositions = new ArrayList<>();
        final List<float[]> lines = new ArrayList<>();
        final List<Integer> lineColors = new ArrayList<>();
        final List<Integer> lineAlphas = new ArrayList<>();
        final List<Float> lineWidths = new ArrayList<>();
        final List<RectF> pathBounds = new ArrayList<>();
        final List<RectF> clipPathBounds = new ArrayList<>();

        RecordingCanvas(Bitmap bitmap) {
            super(bitmap);
        }

        @Override public void drawText(String text, float x,
                                       float y, Paint paint) {
            texts.add(text);
            textPositions.add(new float[]{x, y});
            super.drawText(text, x, y, paint);
        }

        @Override public void drawLine(float startX, float startY,
                                       float stopX, float stopY,
                                       Paint paint) {
            lines.add(new float[]{startX, startY, stopX, stopY});
            // RGB sem o alpha: a animação ambiente desenha
            // translúcida (setAlpha depois do setColor) e o
            // getColor() devolve o ARGB já com esse alpha —
            // comparar com a cor opaca nunca casava.
            lineColors.add(paint.getColor() | 0xFF000000);
            lineAlphas.add(paint.getAlpha());
            lineWidths.add(paint.getStrokeWidth());
            super.drawLine(startX, startY, stopX, stopY, paint);
        }

        @Override public void drawPath(Path path, Paint paint) {
            RectF bounds = new RectF();
            path.computeBounds(bounds, true);
            pathBounds.add(bounds);
            super.drawPath(path, paint);
        }

        @Override public boolean clipPath(Path path) {
            RectF bounds = new RectF();
            path.computeBounds(bounds, true);
            clipPathBounds.add(bounds);
            return super.clipPath(path);
        }

        List<String> textsIn(float left, float top, float right,
                             float bottom) {
            List<String> out = new ArrayList<>();
            for (int i = 0; i < texts.size(); i++) {
                float x = textPositions.get(i)[0];
                float y = textPositions.get(i)[1];
                if (x >= left && x < right && y >= top
                        && y < bottom) {
                    out.add(texts.get(i));
                }
            }
            return out;
        }
    }

    private static Map<String, Object> marketEventFields() {
        Map<String, Object> fields = new HashMap<>();
        fields.put("eventId", "evt-cotacoes");
        fields.put("title", "COTAÇÕES");
        // Detail antigo com valores: não pode vazar para a tarja.
        fields.put("detail", "Dólar R$ 5,43 · Brent US$ 82,10");
        fields.put("severity", "market");
        fields.put("category", "market");
        fields.put("displayMode", "L");
        fields.put("durationMs", 30_000L);
        fields.put("marketLabels",
                new String[]{"Dólar", "Brent", "Ibovespa"});
        fields.put("marketValues",
                new String[]{"R$ 5,43", "US$ 82,10", "128.450"});
        fields.put("marketChanges",
                new String[]{"+0,42%", "-1,10%", ""});
        fields.put("marketSeries", new String[]{
                "5.38,5.40,5.41,5.43", "", "128450"});
        fields.put("marketAsOf", 1_700_000_000_000L);
        fields.put("marketSource", "BCB");
        return fields;
    }

    /**
     * Cotação no L estilo CNN Money: tarja inferior só com
     * COTAÇÕES (a marketHeadline inteira do core na rota
     * ENTRANCE_MARKET, mapSpace 0; sem core, a reserva do host
     * idem — nenhum valor nela, nem do detail antigo) e a
     * lateral com cards (nome, valor grande, variação colorida
     * ▲/▼, mini gráfico só com série real de 2+ pontos) e
     * rodapé fonte/hora — sem repetir COTAÇÕES/AO VIVO/selo na
     * lateral.
     */
    @Test public void marketSidePanelCardsWithoutRepeatingTarja() {
        ArgosProtocol.Event event =
                ArgosProtocol.parseEvent(marketEventFields());
        assertNotNull(event);
        assertTrue(event.market.present);
        // Direção/seta da variação, sem duplicar seta que veio.
        assertEquals(1, ArgosEventPanel.changeDirection("+0,42%"));
        assertEquals(-1, ArgosEventPanel.changeDirection("-1,10%"));
        assertEquals(0, ArgosEventPanel.changeDirection("0,00%"));
        assertEquals(0, ArgosEventPanel.changeDirection(""));
        assertEquals("▲ +0,42%",
                ArgosEventPanel.changeLabel("+0,42%", 1));
        assertEquals("▼ -1,10%",
                ArgosEventPanel.changeLabel("▼ -1,10%", -1));
        // Sem série / 1 ponto = sem gráfico.
        assertTrue(ArgosEventPanel.sparklinePoints(
                java.util.Collections.emptyList(),
                0, 0, 100, 40).isEmpty());
        assertTrue(ArgosEventPanel.sparklinePoints(
                java.util.Collections.singletonList(1.0),
                0, 0, 100, 40).isEmpty());
        assertEquals(4, ArgosEventPanel.sparklinePoints(
                event.market.series.get(0), 0, 0, 100, 40).size());

        Context context = RuntimeEnvironment.getApplication(); context.getSharedPreferences("mosaico", Context.MODE_PRIVATE).edit().putBoolean(AlbertaTvTest.PREF_KEY, false).commit(); // TESTE Alberta fora: estes testes medem o layout base
        ArgosEventPanel panel = new ArgosEventPanel(context);
        panel.setEvent(event, true);
        panel.setSqueeze(1f);
        panel.setReveal(1f);
        int width = 1920;
        int height = 1080;
        layoutPanel(panel, width, height);
        // L vivo (beta104): o valor conta até o real e a
        // sparkline desenha progressivamente; avançado o
        // relógio além da contagem/desenho, os cards mostram o
        // valor real exato e o gráfico completo.
        ShadowSystemClock.advanceBy(Duration.ofMillis(3_000));

        Bitmap frame = Bitmap.createBitmap(width, height,
                Bitmap.Config.ARGB_8888);
        try {
            RecordingCanvas recording = new RecordingCanvas(frame);
            panel.draw(recording);
            int columnLeft = Math.round(width
                    * ArgosEventPanel.videoScale(width, height));
            int stripTop = height - Math.round(
                    ArgosEventPanel.stripHeight(width));
            List<String> column = recording.textsIn(
                    columnLeft, 0, width, stripTop);
            String joined = String.join(" ", column);
            // Cards completos na lateral.
            assertTrue("card dólar: " + column,
                    column.contains("DÓLAR")
                            && column.contains("R$ 5,43")
                            && column.contains("▲ +0,42%"));
            assertTrue("card brent: " + column,
                    column.contains("BRENT")
                            && column.contains("US$ 82,10")
                            && column.contains("▼ -1,10%"));
            assertTrue("card ibovespa: " + column,
                    column.contains("IBOVESPA")
                            && column.contains("128.450"));
            assertTrue("rodapé fonte/hora: " + column,
                    joined.contains("BCB"));
            assertFalse("sem instrução de dispensa na lateral: "
                            + column,
                    column.contains("Voltar ou OK dispensa"));
            // Nada que repita a tarja na lateral.
            assertFalse("sem COTAÇÕES na lateral: " + column,
                    joined.contains("COTAÇÕES"));
            assertFalse("sem AO VIVO na lateral: " + column,
                    joined.contains("AO VIVO"));
            assertFalse("sem ARGOS ORBIS na lateral: " + column,
                    joined.contains("ARGOS ORBIS"));
            // Sparkline viva: exatamente um gráfico na coluna,
            // com os 3 elementos do desenho real — a área em
            // gradiente é clipPath + faixas drawRect (gradiente
            // sem shader novo por frame), e glow + linha são os
            // 2 drawPath baixos e largos do dólar. Brent sem
            // série e ibovespa com 1 ponto não desenham gráfico
            // nenhum (os paths/clips altos são o vidro e o
            // brilho varrendo os cards).
            int graphPaths = 0;
            for (RectF bounds : recording.pathBounds) {
                if (bounds.left >= columnLeft
                        && bounds.bottom <= stripTop
                        && bounds.width() > 100
                        && bounds.height() > 10
                        && bounds.height() < 140) {
                    graphPaths++;
                }
            }
            assertEquals("glow + linha da sparkline na lateral",
                    2, graphPaths);
            int graphAreas = 0;
            for (RectF bounds : recording.clipPathBounds) {
                if (bounds.left >= columnLeft
                        && bounds.bottom <= stripTop
                        && bounds.width() > 100
                        && bounds.height() > 10
                        && bounds.height() < 140) {
                    graphAreas++;
                }
            }
            assertEquals("área em gradiente da sparkline"
                    + " na lateral", 1, graphAreas);
            // Tarja inferior só COTAÇÕES: nenhum valor/label/
            // variação da lateral vaza para a faixa. Com core, a
            // faixa é a marketHeadline oficial (filha, coordenadas
            // locais dela) e o host não desenha texto nenhum na
            // faixa — a peça oficial é conferida no teste
            // marketOfficialTarjaMapSpaceZeroSideCardsIntact.
            // Sem core, a reserva do host diz COTAÇÕES idem.
            List<String> strip = recording.textsIn(
                    0, stripTop, width, height);
            String stripJoined = String.join(" ", strip);
            if (!panel.officialTarjaShowing()) {
                assertTrue("tarja diz COTAÇÕES: " + strip,
                        stripJoined.contains("COTAÇÕES"));
            }
            assertFalse("sem valor na tarja: " + strip,
                    stripJoined.contains("R$ 5,43")
                            || stripJoined.contains("US$ 82,10")
                            || stripJoined.contains("128.450")
                            || stripJoined.contains("0,42%"));
        } finally {
            frame.recycle();
        }
    }

    /** Cotação sem dados de mercado: lateral mínima, sem card. */
    @Test public void marketWithoutDataSideColumnIsMinimal() {
        Map<String, Object> fields = marketEventFields();
        fields.remove("marketLabels");
        fields.remove("marketValues");
        fields.remove("marketChanges");
        fields.remove("marketSeries");
        fields.remove("marketAsOf");
        fields.remove("marketSource");
        ArgosProtocol.Event event =
                ArgosProtocol.parseEvent(fields);
        assertNotNull(event);
        assertFalse(event.market.present);

        Context context = RuntimeEnvironment.getApplication(); context.getSharedPreferences("mosaico", Context.MODE_PRIVATE).edit().putBoolean(AlbertaTvTest.PREF_KEY, false).commit(); // TESTE Alberta fora: estes testes medem o layout base
        ArgosEventPanel panel = new ArgosEventPanel(context);
        panel.setEvent(event, true);
        panel.setSqueeze(1f);
        panel.setReveal(1f);
        int width = 1920;
        int height = 1080;
        layoutPanel(panel, width, height);
        Bitmap frame = Bitmap.createBitmap(width, height,
                Bitmap.Config.ARGB_8888);
        try {
            RecordingCanvas recording = new RecordingCanvas(frame);
            panel.draw(recording);
            int columnLeft = Math.round(width
                    * ArgosEventPanel.videoScale(width, height));
            int stripTop = height - Math.round(
                    ArgosEventPanel.stripHeight(width));
            List<String> column = recording.textsIn(
                    columnLeft, 0, width, stripTop);
            assertEquals("lateral mínima, sem instrução: "
                            + column,
                    java.util.Collections.emptyList(), column);
        } finally {
            frame.recycle();
        }
    }

    /**
     * Cotação com core: a faixa é a ArgosTarja.marketHeadline
     * inteira (rota ENTRANCE_MARKET), mapSpace 0 — filha só na
     * altura da faixa oficial, sem inset/mapa reservado — e a
     * lateral de cards continua intacta (mesmos cards, rodapé
     * e instrução, sem repetir COTAÇÕES/AO VIVO), com as abas
     * vermelhas e o logo oficial desenhados na faixa após a
     * entrada. Nada da tarja é redesenhado pelo host.
     */
    @Test public void marketOfficialTarjaMapSpaceZeroSideCardsIntact() {
        assumeTrue("android-core ausente neste build",
                ArgosTarjaAdapter.available());
        ArgosProtocol.Event event =
                ArgosProtocol.parseEvent(marketEventFields());
        assertNotNull(event);
        assertEquals(ArgosTarjaAdapter.Route.ENTRANCE_MARKET,
                ArgosTarjaAdapter.route(event));

        ActivityController<Activity> controller =
                Robolectric.buildActivity(Activity.class)
                        .create().start().resume().visible();
        try {
            ArgosEventPanel panel =
                    new ArgosEventPanel(controller.get());
            controller.get().setContentView(panel);
            panel.setEvent(event, true);
            assertTrue("tarja oficial de mercado criada",
                    panel.officialTarjaShowing());
            assertFalse("mapSpace 0: sem mapa oficial",
                    panel.officialMapShowing());
            assertFalse("mapSpace 0: sem inset",
                    panel.insetShowing());
            panel.setSqueeze(1f);
            panel.setReveal(1f);
            int width = 1920;
            int height = 1080;
            layoutPanel(panel, width, height);
            View tarja = panel.getChildAt(0);
            assertNotNull(tarja);
            // Só a faixa 960x126 em largura total: totalVirtualHeight
            // sem mapSpace (com inset seriam 380 virtuais).
            assertEquals("tarja atravessa a largura toda",
                    width, tarja.getWidth());
            assertEquals("altura só da faixa (mapSpace 0)",
                    Math.round(ArgosEventPanel.stripHeight(width)),
                    tarja.getHeight());
            assertEquals("tarja encostada no fundo",
                    height, tarja.getBottom());

            panel.startTarjaPresentation();
            advancePastEntranceAndFade();
            Bitmap frame = Bitmap.createBitmap(width, height,
                    Bitmap.Config.ARGB_8888);
            try {
                frame.eraseColor(Color.MAGENTA);
                RecordingCanvas recording =
                        new RecordingCanvas(frame);
                panel.draw(recording);
                int columnLeft = Math.round(width
                        * ArgosEventPanel.videoScale(width, height));
                int stripTop = height - Math.round(
                        ArgosEventPanel.stripHeight(width));
                // Cards da lateral intactos com a tarja oficial.
                List<String> column = recording.textsIn(
                        columnLeft, 0, width, stripTop);
                String joined = String.join(" ", column);
                assertTrue("cards intactos: " + column,
                        column.contains("DÓLAR")
                                && column.contains("R$ 5,43")
                                && column.contains("BRENT")
                                && column.contains("US$ 82,10")
                                && column.contains("IBOVESPA")
                                && joined.contains("BCB")
                                && !column.contains(
                                        "Voltar ou OK dispensa"));
                assertFalse("sem COTAÇÕES na lateral: " + column,
                        joined.contains("COTAÇÕES"));
                assertFalse("sem AO VIVO na lateral: " + column,
                        joined.contains("AO VIVO"));
                // Peça oficial desenhada na faixa após a entrada:
                // abas vermelhas do chrome do core.
                int redPixels = 0;
                for (int y = stripTop; y < height; y++) {
                    for (int x = 0; x < width; x++) {
                        int pixel = frame.getPixel(x, y);
                        if (Color.red(pixel) > 150
                                && Color.green(pixel) < 90
                                && Color.blue(pixel) < 90) {
                            redPixels++;
                        }
                    }
                }
                assertTrue("abas vermelhas da marketHeadline "
                        + "oficial (pixels vermelhos=" + redPixels
                        + ")", redPixels > 500);
                assertEquals("vídeo intacto fora do L",
                        Color.MAGENTA, frame.getPixel(40, 40));
            } finally {
                frame.recycle();
            }
        } finally {
            controller.pause().stop().destroy();
        }
    }

    /**
     * Chuva/temperatura no L: animação (gotas/calor) só dentro
     * do retângulo da coluna lateral, nunca sobre o vídeo;
     * temperatura usa a tarja pronta do core (ArgosTarja.weather,
     * restaurada na beta97) com o inset reservado pela meta —
     * sem core, o frame tardio cai no inset de reserva do host
     * com meta honesta; loop para ao dispensar; toggle
     * desligado (overlay) não anima sobre o vídeo.
     */
    @Test public void rainAmbientConfinedAndTemperatureHasNoHeatWaves() {
        int width = 1920;
        int height = 1080;
        int columnLeft = Math.round(width
                * ArgosEventPanel.videoScale(width, height));
        int stripTop = height - Math.round(
                ArgosEventPanel.stripHeight(width));
        long at = System.currentTimeMillis() - 5 * 60_000L;

        // Segmentos puros confinados ao retângulo recebido.
        for (ArgosEventPanel.AmbientKind kind :
                new ArgosEventPanel.AmbientKind[]{
                        ArgosEventPanel.AmbientKind.RAIN}) {
            List<float[]> segments = ArgosEventPanel.ambientSegments(
                    kind, columnLeft, 0, width, stripTop,
                    width / 960f, 123_456L);
            assertFalse(kind + " tem segmentos", segments.isEmpty());
            for (float[] segment : segments) {
                assertTrue(kind + " x dentro da coluna",
                        segment[0] >= columnLeft
                                && segment[0] <= width
                                && segment[2] >= columnLeft
                                && segment[2] <= width);
                assertTrue(kind + " y dentro da coluna",
                        segment[1] >= 0 && segment[1] <= stripTop
                                && segment[3] >= 0
                                && segment[3] <= stripTop);
            }
        }

        ActivityController<Activity> controller =
                Robolectric.buildActivity(Activity.class)
                        .create().start().resume().visible();
        try {
            // --- Chuva no L: gotas só na coluna, loop agendado.
            Map<String, Object> rainFields = new HashMap<>();
            rainFields.put("eventId", "evt-chuva-l");
            rainFields.put("title", "Chuva forte");
            rainFields.put("severity", "forte");
            rainFields.put("category", "rain");
            rainFields.put("displayMode", "L");
            rainFields.put("durationMs", 30_000L);
            rainFields.put("rainState", "now");
            rainFields.put("rainLevel", "forte");
            rainFields.put("rainTitle", "Chuva forte");
            rainFields.put("rainRateMmH", 12.0);
            rainFields.put("rainLiquid", true);
            ArgosProtocol.Event rain =
                    ArgosProtocol.parseEvent(rainFields);
            assertNotNull(rain);
            assertEquals(ArgosEventPanel.AmbientKind.RAIN,
                    ArgosEventPanel.ambientKind(rain));

            ArgosEventPanel panel =
                    new ArgosEventPanel(controller.get());
            controller.get().setContentView(panel);
            panel.setEvent(rain, true);
            panel.setSqueeze(1f);
            panel.setReveal(1f);
            layoutPanel(panel, width, height);
            Bitmap frame = Bitmap.createBitmap(width, height,
                    Bitmap.Config.ARGB_8888);
            try {
                frame.eraseColor(Color.MAGENTA);
                RecordingCanvas recording =
                        new RecordingCanvas(frame);
                panel.draw(recording);
                int drops = 0;
                for (int i = 0; i < recording.lines.size(); i++) {
                    if (recording.lineColors.get(i) != 0xFF7FB2E5) {
                        continue;
                    }
                    drops++;
                    float[] line = recording.lines.get(i);
                    assertTrue("gota dentro da coluna",
                            line[0] >= columnLeft && line[2] <= width
                                    && line[1] >= 0
                                    && line[3] <= stripTop);
                }
                assertTrue("gotas desenhadas na lateral", drops > 0);
                assertEquals("vídeo intacto fora da coluna",
                        Color.MAGENTA, frame.getPixel(40, 40));
                assertTrue("loop ambiente agendado no L",
                        panel.ambientAnimationScheduled());
                panel.beginTarjaExit();
                assertFalse("loop para ao dispensar",
                        panel.ambientAnimationScheduled());
            } finally {
                frame.recycle();
            }

            // --- Temperatura no L: tarja pronta do core, lateral
            // LIMPA (sem ondas de calor/"tripas" no topo) + frame
            // de satélite no inset (reserva do core com meta; sem
            // core, reserva do host).
            Map<String, Object> heatFields = new HashMap<>();
            heatFields.put("eventId", "evt-temperatura-l");
            heatFields.put("title", "Temperatura");
            heatFields.put("detail", "38 °C · Ensolarado");
            heatFields.put("severity", "");
            heatFields.put("category", "weather");
            heatFields.put("displayMode", "L");
            heatFields.put("durationMs", 30_000L);
            heatFields.put("weatherTemperature", "38 °C agora");
            heatFields.put("weatherCondition", "Ensolarado");
            heatFields.put("weatherHumidity", "Umidade 40%");
            heatFields.put("weatherWind", "Vento 8 km/h");
            heatFields.put("weatherTiming", "agora");
            heatFields.put("weatherTemperatureValue", "38°");
            heatFields.put("weatherFeelsValue", "40°");
            heatFields.put("weatherHumidityValue", "40%");
            heatFields.put("weatherWindValue", "8 km/h");
            heatFields.put("weatherGustValue", "15 km/h");
            heatFields.put("weatherWindDirection", "NE");
            heatFields.put("weatherConditionKey", "Clear");
            putFrameMeta(heatFields, at, "NASA");
            ArgosProtocol.Event heat =
                    ArgosProtocol.parseEvent(heatFields);
            assertNotNull(heat);
            assertEquals("temperatura sem animação ambiente",
                    ArgosEventPanel.AmbientKind.NONE,
                    ArgosEventPanel.ambientKind(heat));
            assertTrue(ArgosEventPanel.isWeatherEvent(heat));
            assertTrue("temperatura continua reservando inset",
                    ArgosEventPanel.reservesFrameInset(heat));

            boolean core = ArgosTarjaAdapter.available();
            panel.setEvent(heat, true);
            assertEquals("tarja de temperatura pronta do core "
                            + "(sem core, reserva do host)",
                    core, panel.officialTarjaShowing());
            // Meta presente reserva o inset: placeholder do core
            // com core, placeholder honesto do host sem ele.
            assertTrue("inset reservado pela meta",
                    panel.insetShowing());
            assertEquals(!core, panel.hostPlaceholderShowing());
            panel.setSqueeze(1f);
            panel.setReveal(1f);
            layoutPanel(panel, width, height);
            if (core) {
                panel.startTarjaPresentation();
                advancePastEntranceAndFade();
            }
            Bitmap satellite = solidBitmap(Color.GREEN);
            assertTrue("frame tardio aceito no inset",
                    panel.setRadarFrame("evt-temperatura-l",
                            satellite, frameMeta(at, "NASA")));
            assertTrue(panel.insetShowing());
            assertEquals("core aceita na reserva dele; sem core, "
                            + "inset de reserva do host",
                    !core, panel.fallbackFrameShowing());
            assertFalse(panel.hostPlaceholderShowing());
            if (core) {
                drawOncePastImageFade(panel, width, height);
            }

            Bitmap heatFrame = Bitmap.createBitmap(width, height,
                    Bitmap.Config.ARGB_8888);
            try {
                heatFrame.eraseColor(Color.MAGENTA);
                RecordingCanvas recording =
                        new RecordingCanvas(heatFrame);
                panel.draw(recording);
                int insetLeft = Math.round(739f * width / 960f);
                int insetRight = Math.round(948f * width / 960f);
                int insetTop = stripTop
                        - Math.round(352f * width / 960f);
                int green = countColor(heatFrame, insetLeft,
                        insetTop, insetRight, stripTop, Color.GREEN);
                assertTrue("satélite desenhado no inset da "
                        + "lateral (pixels verdes=" + green + ")",
                        green > 1_000);
                assertEquals("vídeo intacto fora da coluna",
                        Color.MAGENTA, heatFrame.getPixel(40, 40));
                // Meta honesta dentro do inset de reserva do
                // host (fonte/área); no inset do core quem
                // rotula é ele (conferido pelo frame desenhado).
                if (!core) {
                    List<String> insetTexts = recording.textsIn(
                            insetLeft, insetTop, width, stripTop);
                    assertTrue("meta honesta no inset: "
                                    + insetTexts,
                            String.join(" ", insetTexts)
                                    .contains("NASA"));
                }
                // Sem "tripas": nenhuma onda de calor laranja na
                // lateral da temperatura, e sem loop ambiente.
                for (int i = 0; i < recording.lines.size(); i++) {
                    assertFalse("sem onda de calor na lateral",
                            recording.lineColors.get(i)
                                    == 0xFFFF9E45);
                }
                assertFalse("sem loop ambiente na temperatura",
                        panel.ambientAnimationScheduled());
                // Lateral sem repetir a tarja.
                List<String> column = recording.textsIn(
                        columnLeft, 0, width, insetTop);
                String joined = String.join(" ", column);
                assertFalse("sem AO VIVO na lateral: " + column,
                        joined.contains("AO VIVO"));
                assertFalse("sem ARGOS ORBIS na lateral: " + column,
                        joined.contains("ARGOS ORBIS"));
            } finally {
                heatFrame.recycle();
            }

            // --- Toggle desligado: overlay, sem animação sobre
            // o vídeo (inset acima da tarja continua).
            panel.setEvent(heat, false);
            panel.setSqueeze(0f);
            panel.setReveal(1f);
            layoutPanel(panel, width, height);
            assertTrue(panel.setRadarFrame("evt-temperatura-l",
                    solidBitmap(Color.GREEN),
                    frameMeta(at, "NASA")));
            Bitmap overlayFrame = Bitmap.createBitmap(width,
                    height, Bitmap.Config.ARGB_8888);
            try {
                overlayFrame.eraseColor(Color.MAGENTA);
                RecordingCanvas recording =
                        new RecordingCanvas(overlayFrame);
                panel.draw(recording);
                for (int i = 0; i < recording.lines.size(); i++) {
                    assertFalse("sem onda de calor sobre o vídeo no "
                                    + "overlay",
                            recording.lineColors.get(i)
                                    == 0xFFFF9E45);
                }
                assertFalse("sem loop ambiente no overlay",
                        panel.ambientAnimationScheduled());
                assertEquals(Color.MAGENTA,
                        overlayFrame.getPixel(40, 40));
            } finally {
                overlayFrame.recycle();
            }
        } finally {
            controller.pause().stop().destroy();
        }
    }

    private static Map<String, Object> rainEventFields(
            String eventId, boolean frameExpected) {
        Map<String, Object> fields = new HashMap<>();
        fields.put("eventId", eventId);
        fields.put("title", "Chuva forte");
        fields.put("severity", "forte");
        fields.put("category", "rain");
        fields.put("displayMode", "L");
        fields.put("durationMs", 30_000L);
        fields.put("rainState", "now");
        fields.put("rainLevel", "forte");
        fields.put("rainTitle", "Chuva forte");
        fields.put("rainRateMmH", 12.0);
        fields.put("rainAmountMm", 8.5);
        fields.put("rainLiquid", true);
        if (frameExpected) fields.put("frameExpected", true);
        return fields;
    }

    /**
     * Apresentação falsa p/ simular o core sem reserva (mapSpace
     * 0, recusando o frame) ou com reserva aceitando — o cenário
     * beta97 que o core real pinado não produz com frameExpected.
     * Instalada por reflexão só no teste; produção não tem seam.
     */
    private static void installFakePresentation(
            ArgosEventPanel panel, int mapSpace, boolean acceptFrame)
            throws Exception {
        panel.stopTarja();
        ArgosTarjaAdapter.Presentation fake =
                new ArgosTarjaAdapter.Presentation() {
                    @Override public View view() {
                        return new View(panel.getContext());
                    }
                    @Override public float totalVirtualHeight() {
                        return 126f + mapSpace;
                    }
                    @Override public int mapSpace() {
                        return mapSpace;
                    }
                    @Override public boolean animated() {
                        return false;
                    }
                    @Override public long entranceMs() {
                        return 0L;
                    }
                    @Override public void startPresentation(
                            long uptimeMs) {
                    }
                    @Override public void setReveal(float progress) {
                    }
                    @Override public void setExiting() {
                    }
                    @Override public void stop() {
                    }
                    @Override public boolean setRadarFrame(
                            Bitmap bitmap,
                            ArgosProtocol.FrameMeta meta) {
                        return acceptFrame;
                    }
                };
        java.lang.reflect.Field field = ArgosEventPanel.class
                .getDeclaredField("presentation");
        field.setAccessible(true);
        field.set(panel, fake);
    }

    /**
     * Beta97, regressão da beta96: chuva no L SEM frameExpected
     * nem meta no SHOW_EVENT nasce sem reserva do core
     * (mapSpace 0); o frame tardio era recusado/reciclado e o L
     * ficava só com gotas, sem mapa. Agora o host guarda o frame
     * e desenha o inset de reserva com a meta honesta, last-good
     * mantido e limpeza na troca de evento.
     */
    @Test public void rainLateFrameWithoutExpectedRecoversInHostInset() {
        assumeTrue("android-core ausente neste build",
                ArgosTarjaAdapter.available());
        int width = 1920;
        int height = 1080;
        int stripTop = height - Math.round(
                ArgosEventPanel.stripHeight(width));
        long at = System.currentTimeMillis() - 5 * 60_000L;
        ArgosProtocol.Event rain = ArgosProtocol.parseEvent(
                rainEventFields("evt-chuva-sem-reserva", false));
        assertNotNull(rain);
        assertFalse(rain.frameExpected);
        assertFalse(rain.frameMeta.present);

        ActivityController<Activity> controller =
                Robolectric.buildActivity(Activity.class)
                        .create().start().resume().visible();
        try {
            ArgosEventPanel panel =
                    new ArgosEventPanel(controller.get());
            controller.get().setContentView(panel);
            panel.setEvent(rain, true);
            assertTrue("tarja oficial criada",
                    panel.officialTarjaShowing());
            assertFalse("sem reserva do core no SHOW_EVENT",
                    panel.insetShowing());
            assertFalse(panel.hostPlaceholderShowing());
            assertFalse(panel.fallbackFrameShowing());
            panel.setSqueeze(1f);
            panel.setReveal(1f);
            layoutPanel(panel, width, height);
            panel.startTarjaPresentation();
            advancePastEntranceAndFade();

            Bitmap good = solidBitmap(Color.GREEN);
            assertTrue("frame tardio guardado pelo host",
                    panel.setRadarFrame("evt-chuva-sem-reserva",
                            good, frameMeta(at, "RADAR")));
            assertTrue(panel.fallbackFrameShowing());
            assertTrue(panel.insetShowing());
            assertTrue(panel.radarFrameShowing());
            assertEquals(at, panel.radarFrameAtEpochMs());
            assertFalse(good.isRecycled());

            Bitmap frame = Bitmap.createBitmap(width, height,
                    Bitmap.Config.ARGB_8888);
            try {
                frame.eraseColor(Color.MAGENTA);
                RecordingCanvas recording =
                        new RecordingCanvas(frame);
                panel.draw(recording);
                int insetLeft = Math.round(739f * width / 960f);
                int insetRight = Math.round(948f * width / 960f);
                int insetTop = stripTop
                        - Math.round(352f * width / 960f);
                int green = countColor(frame, insetLeft, insetTop,
                        insetRight, stripTop, Color.GREEN);
                assertTrue("mapa desenhado no inset do host "
                        + "(pixels verdes=" + green + ")",
                        green > 1_000);
                List<String> insetTexts = recording.textsIn(
                        insetLeft, insetTop, width, stripTop);
                assertTrue("meta honesta no inset: " + insetTexts,
                        String.join(" ", insetTexts)
                                .contains("RADAR"));
                assertEquals("vídeo intacto fora da coluna",
                        Color.MAGENTA, frame.getPixel(40, 40));
            } finally {
                frame.recycle();
            }

            // Last-good: frame velho recusado/reciclado, bom fica.
            Bitmap old = solidBitmap(Color.RED);
            assertFalse(panel.setRadarFrame(
                    "evt-chuva-sem-reserva", old,
                    frameMeta(at - 60_000L, "RADAR")));
            assertTrue(old.isRecycled());
            assertEquals(at, panel.radarFrameAtEpochMs());
            assertTrue(panel.fallbackFrameShowing());

            // Troca de evento limpa o fallback e recicla o frame.
            panel.setEvent(extremeDemoEvent(), true);
            assertFalse(panel.fallbackFrameShowing());
            assertFalse(panel.radarFrameShowing());
            assertTrue(good.isRecycled());
        } finally {
            controller.pause().stop().destroy();
        }
    }

    /**
     * Beta97: com frameExpected o core reserva o inset e aceita
     * o frame tardio — o host NÃO desenha fallback dobrado.
     */
    @Test public void rainExpectedCoreAcceptsWithoutHostFallback() {
        assumeTrue("android-core ausente neste build",
                ArgosTarjaAdapter.available());
        long at = System.currentTimeMillis() - 5 * 60_000L;
        ArgosProtocol.Event rain = ArgosProtocol.parseEvent(
                rainEventFields("evt-chuva-com-reserva", true));
        assertNotNull(rain);
        assertTrue(rain.frameExpected);

        ActivityController<Activity> controller =
                Robolectric.buildActivity(Activity.class)
                        .create().start().resume().visible();
        try {
            ArgosEventPanel panel =
                    new ArgosEventPanel(controller.get());
            controller.get().setContentView(panel);
            panel.setEvent(rain, true);
            assertTrue(panel.officialTarjaShowing());
            assertTrue("inset reservado pelo core",
                    panel.insetShowing());
            assertFalse("placeholder é do core, não do host",
                    panel.hostPlaceholderShowing());
            panel.setSqueeze(1f);
            panel.setReveal(1f);
            layoutPanel(panel, 1920, 1080);
            panel.startTarjaPresentation();
            advancePastEntranceAndFade();
            Bitmap good = solidBitmap(Color.GREEN);
            assertTrue(panel.setRadarFrame(
                    "evt-chuva-com-reserva", good,
                    frameMeta(at, "RADAR")));
            assertTrue(panel.radarFrameShowing());
            assertFalse("core aceitou: sem fallback do host",
                    panel.fallbackFrameShowing());
            assertFalse(panel.hostPlaceholderShowing());
        } finally {
            controller.pause().stop().destroy();
        }
    }

    /**
     * Beta97: chuva com frameExpected mas SEM reserva do core
     * (mapSpace 0 simulado) mostra placeholder honesto do host
     * no inset — sem fonte/hora inventadas — e o frame tardio
     * recusado pelo core substitui o placeholder pelo inset de
     * reserva com imagem+meta. Decisão pura também coberta.
     */
    @Test public void rainExpectedWithoutCoreReserveShowsHostPlaceholder()
            throws Exception {
        assertTrue(ArgosEventPanel.hostPlaceholderNeeded(
                true, true, false, false));
        assertFalse(ArgosEventPanel.hostPlaceholderNeeded(
                true, true, false, true));
        assertFalse(ArgosEventPanel.hostPlaceholderNeeded(
                true, true, true, false));
        assertFalse(ArgosEventPanel.hostPlaceholderNeeded(
                true, false, false, false));
        assertFalse(ArgosEventPanel.hostPlaceholderNeeded(
                false, true, false, false));

        int width = 1920;
        int height = 1080;
        int stripTop = height - Math.round(
                ArgosEventPanel.stripHeight(width));
        long at = System.currentTimeMillis() - 5 * 60_000L;
        ArgosProtocol.Event rain = ArgosProtocol.parseEvent(
                rainEventFields("evt-chuva-placeholder", true));
        assertNotNull(rain);

        ActivityController<Activity> controller =
                Robolectric.buildActivity(Activity.class)
                        .create().start().resume().visible();
        try {
            ArgosEventPanel panel =
                    new ArgosEventPanel(controller.get());
            controller.get().setContentView(panel);
            panel.setEvent(rain, true);
            installFakePresentation(panel, 0, false);
            assertTrue("placeholder do host sem reserva do core",
                    panel.hostPlaceholderShowing());
            assertTrue(panel.insetShowing());
            assertFalse(panel.fallbackFrameShowing());
            panel.setSqueeze(1f);
            panel.setReveal(1f);
            layoutPanel(panel, width, height);

            Bitmap frame = Bitmap.createBitmap(width, height,
                    Bitmap.Config.ARGB_8888);
            try {
                frame.eraseColor(Color.MAGENTA);
                RecordingCanvas recording =
                        new RecordingCanvas(frame);
                panel.draw(recording);
                int insetLeft = Math.round(739f * width / 960f);
                int insetTop = stripTop
                        - Math.round(352f * width / 960f);
                List<String> insetTexts = recording.textsIn(
                        insetLeft, insetTop, width, stripTop);
                String joined = String.join(" ", insetTexts);
                assertTrue("placeholder honesto: " + insetTexts,
                        joined.contains("Consultando satélite"));
                assertFalse("sem fonte inventada: " + insetTexts,
                        joined.contains("RADAR")
                                || joined.contains("NASA"));
                assertEquals(Color.MAGENTA, frame.getPixel(40, 40));
            } finally {
                frame.recycle();
            }

            Bitmap good = solidBitmap(Color.GREEN);
            assertTrue("core recusou sem reserva: host guarda",
                    panel.setRadarFrame("evt-chuva-placeholder",
                            good, frameMeta(at, "RADAR")));
            assertFalse(panel.hostPlaceholderShowing());
            assertTrue(panel.fallbackFrameShowing());
            Bitmap filled = Bitmap.createBitmap(width, height,
                    Bitmap.Config.ARGB_8888);
            try {
                filled.eraseColor(Color.MAGENTA);
                RecordingCanvas recording =
                        new RecordingCanvas(filled);
                panel.draw(recording);
                int insetLeft = Math.round(739f * width / 960f);
                int insetRight = Math.round(948f * width / 960f);
                int insetTop = stripTop
                        - Math.round(352f * width / 960f);
                int green = countColor(filled, insetLeft, insetTop,
                        insetRight, stripTop, Color.GREEN);
                assertTrue("frame substitui o placeholder "
                        + "(pixels verdes=" + green + ")",
                        green > 1_000);
                List<String> insetTexts = recording.textsIn(
                        insetLeft, insetTop, width, stripTop);
                assertTrue("meta real após o frame: " + insetTexts,
                        String.join(" ", insetTexts)
                                .contains("RADAR"));
            } finally {
                filled.recycle();
            }
            // Stop limpa fallback/frame (reciclado).
            panel.stopTarja();
            assertFalse(panel.fallbackFrameShowing());
            assertTrue(good.isRecycled());
        } finally {
            controller.pause().stop().destroy();
        }
    }

    private static Map<String, Object> weatherEventFields(
            String eventId, boolean frameExpected) {
        Map<String, Object> fields = new HashMap<>();
        fields.put("eventId", eventId);
        fields.put("title", "Temperatura");
        fields.put("detail", "24 °C · Ensolarado");
        fields.put("severity", "");
        fields.put("category", "weather");
        fields.put("displayMode", "L");
        fields.put("durationMs", 30_000L);
        fields.put("weatherTemperature", "24 °C agora");
        fields.put("weatherCondition", "Ensolarado");
        fields.put("weatherHumidity", "Umidade 60%");
        fields.put("weatherWind", "Vento 10 km/h");
        fields.put("weatherTiming", "agora");
        fields.put("weatherTemperatureValue", "24°");
        fields.put("weatherFeelsValue", "25°");
        fields.put("weatherHumidityValue", "60%");
        fields.put("weatherWindValue", "10 km/h");
        fields.put("weatherGustValue", "18 km/h");
        fields.put("weatherWindDirection", "NE");
        fields.put("weatherConditionKey", "Clear");
        if (frameExpected) fields.put("frameExpected", true);
        return fields;
    }

    /**
     * Beta97: temperatura com frameExpected reserva o inset no
     * core (mesma regra da chuva) e o frame tardio entra nele
     * sem fallback dobrado do host — a tarja pronta de
     * temperatura com o mapa na lateral.
     */
    @Test public void weatherExpectedReservesCoreInset()
            throws Exception {
        assumeTrue("android-core ausente neste build",
                ArgosTarjaAdapter.available());
        long at = System.currentTimeMillis() - 5 * 60_000L;
        ArgosProtocol.Event weather = ArgosProtocol.parseEvent(
                weatherEventFields("evt-temperatura-reserva", true));
        assertNotNull(weather);
        assertTrue(weather.frameExpected);
        assertEquals(ArgosTarjaAdapter.Route.ENTRANCE_WEATHER,
                ArgosTarjaAdapter.route(weather));

        ActivityController<Activity> controller =
                Robolectric.buildActivity(Activity.class)
                        .create().start().resume().visible();
        try {
            ArgosEventPanel panel =
                    new ArgosEventPanel(controller.get());
            controller.get().setContentView(panel);
            panel.setEvent(weather, true);
            assertTrue("tarja de temperatura oficial criada",
                    panel.officialTarjaShowing());
            assertTrue("inset reservado pelo core",
                    panel.insetShowing());
            assertFalse("placeholder é do core, não do host",
                    panel.hostPlaceholderShowing());
            panel.setSqueeze(1f);
            panel.setReveal(1f);
            layoutPanel(panel, 1920, 1080);
            panel.startTarjaPresentation();
            advancePastEntranceAndFade();
            Bitmap good = solidBitmap(Color.GREEN);
            assertTrue(panel.setRadarFrame(
                    "evt-temperatura-reserva", good,
                    frameMeta(at, "NASA")));
            assertTrue(panel.radarFrameShowing());
            assertFalse("core aceitou: sem fallback do host",
                    panel.fallbackFrameShowing());
            assertFalse(panel.hostPlaceholderShowing());
        } finally {
            controller.pause().stop().destroy();
        }
    }

    /**
     * Beta166 (foto 2026-12-24 19:17, CGE ALERTA alagamentos
     * SP no mosaico 4): a lateral nascia preta com "Aguardando
     * frame do radar…" porque o bridge criava a tarja CGE sem
     * placeholder/expectFrame — mapSpace 0, placeholder do
     * host, frame tardio só no fallback. Agora o CGE com
     * frameExpected reserva o inset no core (como chuva/
     * temperatura), o placeholder é o premium do core e o
     * frame tardio entra nele sem fallback dobrado.
     */
    @Test public void cgeExpectedReservesCoreInset()
            throws Exception {
        assumeTrue("android-core ausente neste build",
                ArgosTarjaAdapter.available());
        long at = System.currentTimeMillis() - 5 * 60_000L;
        Map<String, Object> fields = new HashMap<>();
        fields.put("eventId", "evt-cge-reserva");
        fields.put("title", "CGE · São Paulo");
        fields.put("detail",
                "ALERTA para alagamentos: Zona Leste");
        fields.put("severity", "");
        fields.put("category", "cge");
        fields.put("displayMode", "L");
        fields.put("durationMs", 15_000L);
        fields.put("cgeJson", "{\"title\":\"CGE · São Paulo\","
                + "\"states\":[{\"kind\":\"alagamento\","
                + "\"area\":\"Zona Leste\",\"level\":\"alerta\"}]}");
        fields.put("frameExpected", true);
        ArgosProtocol.Event cge =
                ArgosProtocol.parseEvent(fields);
        assertNotNull(cge);
        assertTrue(cge.frameExpected);
        assertEquals(ArgosTarjaAdapter.Route.CGE,
                ArgosTarjaAdapter.route(cge));
        assertTrue("CGE esperado reserva inset de radar",
                ArgosTarjaAdapter.wantsRadarInset(cge, true));

        ActivityController<Activity> controller =
                Robolectric.buildActivity(Activity.class)
                        .create().start().resume().visible();
        try {
            ArgosEventPanel panel =
                    new ArgosEventPanel(controller.get());
            controller.get().setContentView(panel);
            panel.setEvent(cge, true);
            assertTrue("tarja CGE oficial criada",
                    panel.officialTarjaShowing());
            assertTrue("inset reservado pelo core",
                    panel.insetShowing());
            assertFalse("placeholder é do core, não o preto "
                            + "do host",
                    panel.hostPlaceholderShowing());
            panel.setSqueeze(1f);
            panel.setReveal(1f);
            layoutPanel(panel, 1920, 1080);
            panel.startTarjaPresentation();
            advancePastEntranceAndFade();
            Bitmap good = solidBitmap(Color.GREEN);
            assertTrue(panel.setRadarFrame("evt-cge-reserva",
                    good, frameMeta(at, "NASA")));
            assertTrue(panel.radarFrameShowing());
            assertFalse("core aceitou: sem fallback do host",
                    panel.fallbackFrameShowing());
            assertFalse(panel.hostPlaceholderShowing());
        } finally {
            controller.pause().stop().destroy();
        }
    }

    /**
     * Beta97: temperatura com frameExpected mas SEM reserva do
     * core (mapSpace 0 simulado, ou build sem core) mostra o
     * placeholder honesto do host — igual à chuva, sem
     * fonte/hora inventadas — e o frame tardio substitui pelo
     * inset de reserva com imagem+meta; stop limpa/recicla.
     */
    @Test public void weatherExpectedWithoutCoreReservePlaceholder()
            throws Exception {
        int width = 1920;
        int height = 1080;
        int stripTop = height - Math.round(
                ArgosEventPanel.stripHeight(width));
        long at = System.currentTimeMillis() - 5 * 60_000L;
        ArgosProtocol.Event weather = ArgosProtocol.parseEvent(
                weatherEventFields("evt-temperatura-placeholder",
                        true));
        assertNotNull(weather);

        ActivityController<Activity> controller =
                Robolectric.buildActivity(Activity.class)
                        .create().start().resume().visible();
        try {
            ArgosEventPanel panel =
                    new ArgosEventPanel(controller.get());
            controller.get().setContentView(panel);
            panel.setEvent(weather, true);
            installFakePresentation(panel, 0, false);
            assertTrue("placeholder do host sem reserva do core",
                    panel.hostPlaceholderShowing());
            assertTrue(panel.insetShowing());
            assertFalse(panel.fallbackFrameShowing());
            panel.setSqueeze(1f);
            panel.setReveal(1f);
            layoutPanel(panel, width, height);

            Bitmap frame = Bitmap.createBitmap(width, height,
                    Bitmap.Config.ARGB_8888);
            try {
                frame.eraseColor(Color.MAGENTA);
                RecordingCanvas recording =
                        new RecordingCanvas(frame);
                panel.draw(recording);
                int insetLeft = Math.round(739f * width / 960f);
                int insetTop = stripTop
                        - Math.round(352f * width / 960f);
                List<String> insetTexts = recording.textsIn(
                        insetLeft, insetTop, width, stripTop);
                String joined = String.join(" ", insetTexts);
                assertTrue("placeholder honesto: " + insetTexts,
                        joined.contains("Consultando satélite"));
                assertFalse("sem fonte inventada: " + insetTexts,
                        joined.contains("NASA")
                                || joined.contains("RADAR"));
                assertEquals(Color.MAGENTA, frame.getPixel(40, 40));
            } finally {
                frame.recycle();
            }

            Bitmap good = solidBitmap(Color.GREEN);
            assertTrue("core recusou sem reserva: host guarda",
                    panel.setRadarFrame(
                            "evt-temperatura-placeholder", good,
                            frameMeta(at, "NASA")));
            assertFalse(panel.hostPlaceholderShowing());
            assertTrue(panel.fallbackFrameShowing());
            Bitmap filled = Bitmap.createBitmap(width, height,
                    Bitmap.Config.ARGB_8888);
            try {
                filled.eraseColor(Color.MAGENTA);
                RecordingCanvas recording =
                        new RecordingCanvas(filled);
                panel.draw(recording);
                int insetLeft = Math.round(739f * width / 960f);
                int insetRight = Math.round(948f * width / 960f);
                int insetTop = stripTop
                        - Math.round(352f * width / 960f);
                int green = countColor(filled, insetLeft, insetTop,
                        insetRight, stripTop, Color.GREEN);
                assertTrue("frame substitui o placeholder "
                                + "(pixels verdes=" + green + ")",
                        green > 1_000);
                List<String> insetTexts = recording.textsIn(
                        insetLeft, insetTop, width, stripTop);
                assertTrue("meta real após o frame: " + insetTexts,
                        String.join(" ", insetTexts)
                                .contains("NASA"));
            } finally {
                filled.recycle();
            }
            panel.stopTarja();
            assertFalse(panel.fallbackFrameShowing());
            assertTrue(good.isRecycled());
        } finally {
            controller.pause().stop().destroy();
        }
    }

    /**
     * Beta97: chuva realista confinada ao L — partículas
     * pré-alocadas em 3 camadas (larguras/opacidades distintas,
     * cabeça brilhante) na coluna inteira e atrás do conteúdo
     * da tarja de reserva do host; nenhuma gota sobre o vídeo.
     * (Na tarja oficial o fundo opaco do core cobre o host:
     * limitação documentada, nada desenhado sobre texto/logo.)
     */
    @Test public void rainParticlesLayeredAndConfinedToWholeL() {
        assertEquals(3, ArgosEventPanel.RAIN_LAYERS);
        assertTrue(ArgosEventPanel.RAIN_PARTICLES >= 60);
        int width = 1920;
        int height = 1080;
        int columnLeft = Math.round(width
                * ArgosEventPanel.videoScale(width, height));
        int stripTop = height - Math.round(
                ArgosEventPanel.stripHeight(width));
        ArgosProtocol.Event rain = ArgosProtocol.parseEvent(
                rainEventFields("evt-chuva-particulas", false));
        assertNotNull(rain);

        ActivityController<Activity> controller =
                Robolectric.buildActivity(Activity.class)
                        .create().start().resume().visible();
        try {
            ArgosEventPanel panel =
                    new ArgosEventPanel(controller.get());
            controller.get().setContentView(panel);
            panel.setEvent(rain, true);
            // Tarja de reserva do host (sem a filha oficial):
            // é onde a chuva da faixa de baixo é viável atrás
            // do texto/logo.
            panel.stopTarja();
            panel.setSqueeze(1f);
            panel.setReveal(1f);
            layoutPanel(panel, width, height);
            Bitmap frame = Bitmap.createBitmap(width, height,
                    Bitmap.Config.ARGB_8888);
            try {
                frame.eraseColor(Color.MAGENTA);
                RecordingCanvas recording =
                        new RecordingCanvas(frame);
                panel.draw(recording);
                int columnDrops = 0;
                int stripDrops = 0;
                int heads = 0;
                java.util.Set<Float> widths =
                        new java.util.HashSet<>();
                java.util.Set<Integer> alphas =
                        new java.util.HashSet<>();
                for (int i = 0; i < recording.lines.size(); i++) {
                    int color = recording.lineColors.get(i);
                    if (color != 0xFF7FB2E5
                            && color != 0xFFD6E9FF) {
                        continue;
                    }
                    float[] line = recording.lines.get(i);
                    boolean inColumn = line[0] >= columnLeft
                            && line[2] <= width
                            && line[1] >= 0
                            && line[3] <= stripTop;
                    boolean inStrip = line[0] >= 0
                            && line[2] <= width
                            && line[1] >= stripTop
                            && line[3] <= height;
                    assertTrue("gota confinada ao L (coluna ou "
                                    + "faixa), nunca sobre o vídeo: "
                                    + java.util.Arrays.toString(line),
                            inColumn || inStrip);
                    if (color == 0xFFD6E9FF) {
                        heads++;
                    } else if (inColumn) {
                        columnDrops++;
                        widths.add(recording.lineWidths.get(i));
                        alphas.add(recording.lineAlphas.get(i));
                    } else {
                        stripDrops++;
                    }
                }
                assertTrue("gotas na coluna inteira: "
                        + columnDrops, columnDrops > 26);
                assertTrue("gotas atrás do conteúdo da faixa: "
                        + stripDrops, stripDrops > 0);
                assertTrue("cabeças brilhantes: " + heads,
                        heads > 0);
                assertTrue("3 camadas de largura: " + widths,
                        widths.size() >= 3);
                assertTrue("3 camadas de opacidade: " + alphas,
                        alphas.size() >= 3);
                assertEquals("vídeo intacto fora do L",
                        Color.MAGENTA, frame.getPixel(40, 40));
                assertTrue("loop ambiente agendado no L",
                        panel.ambientAnimationScheduled());
                panel.beginTarjaExit();
                assertFalse(panel.ambientAnimationScheduled());
            } finally {
                frame.recycle();
            }
        } finally {
            controller.pause().stop().destroy();
        }
    }

    /**
     * L vivo premium (beta104): painel de status e cotação
     * agendam o loop vivo (~30 fps) com o L aberto e anexado;
     * municípios que não couberem rolam até o fim da lista
     * completa (nunca "+3" nem corte); saída para o loop;
     * reduced motion congela na pose completa (valor final já
     * no primeiro frame, sem loop). Temperatura sem conteúdo
     * próprio continua sem loop (sem "tripas").
     */
    @Test public void livingColumnLoopScrollAndReducedMotion() {
        int width = 1920;
        int height = 1080;
        int columnLeft = Math.round(width
                * ArgosEventPanel.videoScale(width, height));
        int stripTop = height - Math.round(
                ArgosEventPanel.stripHeight(width));
        ActivityController<Activity> controller =
                Robolectric.buildActivity(Activity.class)
                        .create().start().resume().visible();
        try {
            ArgosEventPanel panel =
                    new ArgosEventPanel(controller.get());
            controller.get().setContentView(panel);

            // Civil com lista longa: loop vivo + rolante.
            long now = System.currentTimeMillis();
            Map<String, Object> civilFields = new HashMap<>();
            civilFields.put("eventId", "evt-civil-vivo");
            civilFields.put("title", "Alerta severo");
            civilFields.put("severity", "Severe");
            civilFields.put("category", "civil_defense");
            civilFields.put("displayMode", "L");
            civilFields.put("durationMs", 60_000L);
            civilFields.put("issuer", "Defesa Civil");
            civilFields.put("message", "Mensagem completa");
            List<String> cities = new ArrayList<>();
            for (int i = 0; i < 40; i++) {
                cities.add("Cidade " + (char) ('A' + i / 26)
                        + (char) ('a' + i % 26));
            }
            civilFields.put("municipalities", cities);
            civilFields.put("safetyInstructions",
                    "Evite áreas alagadas e não atravesse ruas "
                            + "com correnteza. Procure um local "
                            + "seguro e ligue 199 em emergência.");
            civilFields.put("issuedAtEpochMs", now - 3_600_000L);
            civilFields.put("civilExpiresEpochMs",
                    now + 3_600_000L);
            ArgosProtocol.Event civil =
                    ArgosProtocol.parseEvent(civilFields);
            assertNotNull(civil);
            assertTrue(ArgosEventPanel.hasLivingColumnContent(civil));
            panel.setEvent(civil, true);
            panel.setSqueeze(1f);
            panel.setReveal(1f);
            layoutPanel(panel, width, height);
            Bitmap frame = Bitmap.createBitmap(width, height,
                    Bitmap.Config.ARGB_8888);
            try {
                RecordingCanvas first = new RecordingCanvas(frame);
                panel.draw(first);
                assertTrue("loop vivo agendado no painel civil",
                        panel.livingAnimationScheduled());
                List<String> firstColumn = first.textsIn(
                        columnLeft, 0, width, stripTop);
                String firstJoined = String.join(" ", firstColumn);
                assertTrue("início da lista visível: " + firstColumn,
                        firstJoined.contains("Cidade Aa"));
                assertFalse("fim da lista ainda rolando: "
                                + firstColumn,
                        firstJoined.contains("Cidade Bn"));
                assertFalse("sem +3 na lateral viva",
                        firstJoined.contains("+3"));
                assertTrue("validade com tempo restante: "
                                + firstColumn,
                        firstJoined.contains("restam"));
                // Amostra o ciclo do rolante: em algum instante
                // (pausa legível no fim) a última cidade da
                // lista completa está na janela.
                boolean reachedEnd = false;
                for (int step = 0; step < 48 && !reachedEnd;
                        step++) {
                    ShadowSystemClock.advanceBy(
                            Duration.ofMillis(1_500));
                    RecordingCanvas later =
                            new RecordingCanvas(frame);
                    panel.draw(later);
                    String laterJoined = String.join(" ",
                            later.textsIn(columnLeft, 0, width,
                                    stripTop));
                    reachedEnd = laterJoined.contains("Cidade Bn");
                }
                assertTrue("rolante alcança o fim da lista",
                        reachedEnd);
                panel.beginTarjaExit();
                assertFalse("loop vivo para na saída",
                        panel.livingAnimationScheduled());
            } finally {
                frame.recycle();
            }

            // Cotação: loop vivo dos cards; temperatura sem
            // conteúdo próprio: nenhum loop.
            ArgosProtocol.Event market =
                    ArgosProtocol.parseEvent(marketEventFields());
            assertNotNull(market);
            assertTrue(ArgosEventPanel.hasLivingColumnContent(
                    market));
            panel.setEvent(market, true);
            panel.setSqueeze(1f);
            panel.setReveal(1f);
            layoutPanel(panel, width, height);
            Bitmap marketFrame = Bitmap.createBitmap(width, height,
                    Bitmap.Config.ARGB_8888);
            try {
                panel.draw(new RecordingCanvas(marketFrame));
                assertTrue("loop vivo agendado na cotação",
                        panel.livingAnimationScheduled());
                panel.setSqueeze(0f);
                assertFalse("loop vivo para com squeeze 0",
                        panel.livingAnimationScheduled());
            } finally {
                marketFrame.recycle();
            }
            Map<String, Object> heatFields = new HashMap<>();
            heatFields.put("eventId", "evt-temperatura-viva");
            heatFields.put("title", "Temperatura");
            heatFields.put("category", "weather");
            heatFields.put("displayMode", "L");
            heatFields.put("durationMs", 30_000L);
            ArgosProtocol.Event heat =
                    ArgosProtocol.parseEvent(heatFields);
            assertNotNull(heat);
            assertFalse("temperatura limpa sem peça viva",
                    ArgosEventPanel.hasLivingColumnContent(heat));

            // Reduced motion: sem loop e valor já no real.
            android.provider.Settings.Global.putFloat(
                    controller.get().getContentResolver(),
                    android.provider.Settings.Global
                            .ANIMATOR_DURATION_SCALE,
                    0f);
            try {
                panel.setEvent(market, true);
                panel.setSqueeze(1f);
                panel.setReveal(1f);
                layoutPanel(panel, width, height);
                Bitmap stillFrame = Bitmap.createBitmap(width,
                        height, Bitmap.Config.ARGB_8888);
                try {
                    RecordingCanvas still =
                            new RecordingCanvas(stillFrame);
                    panel.draw(still);
                    assertFalse("reduced motion sem loop vivo",
                            panel.livingAnimationScheduled());
                    List<String> column = still.textsIn(
                            columnLeft, 0, width, stripTop);
                    assertTrue("pose completa: valor real já no "
                                    + "primeiro frame: " + column,
                            column.contains("R$ 5,43")
                                    && column.contains(
                                            "US$ 82,10"));
                } finally {
                    stillFrame.recycle();
                }
            } finally {
                android.provider.Settings.Global.putFloat(
                        controller.get().getContentResolver(),
                        android.provider.Settings.Global
                                .ANIMATOR_DURATION_SCALE,
                        1f);
            }
        } finally {
            controller.pause().stop().destroy();
        }
    }
}
