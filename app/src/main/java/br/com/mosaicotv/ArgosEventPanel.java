package br.com.mosaicotv;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.provider.Settings;
import android.util.Log;
import android.view.View;
import android.widget.FrameLayout;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * Painel do evento do Argos dentro do Mosaico. Geometria do L
 * (beta91, corrigida do vídeo da beta90): a tarja atravessa a
 * LARGURA TODA por baixo, na proporção oficial 960x126 (numa tela
 * 16:9 ela ocupa 23,3% da altura, igual ao overlay do Argos), a
 * coluna da direita para ACIMA dela e o vídeo recolhe no canto
 * superior esquerdo preservando a proporção da tela. Antes a tarja
 * era centrada numa faixa de 20% (mais estreita que a tela) e o
 * canto dela — aba de status e logo — ficava embaixo da coluna,
 * parecendo que a coluna tinha roubado o canto da tarja.
 *
 * Fase 1: a faixa de baixo é a tarja OFICIAL do android-core
 * (ArgosTarjaAdapter -> ArgosTarja.seismic/regional/entrance), com
 * logo olho-radar dourado ANIMADO e entradas por evento, em largura
 * total no canvas virtual 960x126. Civil severo/extremo, chuva e
 * storm são a tarja pronta do core (ArgosTarja.civil/rain/storm,
 * conteúdo promovido do Argos TV), com as mesmas informações do
 * overlay e o logo oficial animado. O trabalho novo do L é só a
 * barra lateral. Sem o core no APK — ou categoria sem rota
 * oficial — desenha a reserva da Fase 0, nunca faixa em branco.
 *
 * Fase 3: rota sísmica com dado real reserva o mapa oficial do
 * core acima da tarja (totalVirtualHeight 380 = 126 + 254 de
 * mapSpace). A view oficial continua em largura total, mas o mapa
 * dela nasce ancorado em mapRightEdge e o painel recorta o desenho
 * da filha: no L, coluna + faixa da tarja (a área transparente
 * acima da tarja nunca cobre o vídeo, nem durante o
 * recolhimento); sobreposta (rodada 2: regional/Brasil em overlay,
 * storm e civil rebaixado com radar), só o retângulo do inset
 * quadro do L acima da tarja + a faixa — o resto do vídeo intacto.
 * Coluna sem repetir a tarja (sem ARGOS ORBIS/selo/status): com
 * inset, blocos + instrução acima do quadro oficial (que
 * encosta na tarja); sem inset, municípios/instruções/validade
 * sob a placa de topo da coluna, fonte integrada discretamente
 * no rodapé/meta acima da instrução, instrução no rodapé. Sem
 * ducking.
 *
 * Rodada 2: o frame de radar chega tarde por setRadarFrame, fora
 * de banda. Antes dele, com meta presente, o inset reservado é o
 * placeholder do core; sem meta, nada muda. Last-good por evento:
 * só entra frame com at >= o exibido, troca sem re-entrada, o
 * Bitmap antigo é reciclado após a troca e tudo limpa na troca de
 * evento, no stop e no detach. Frame velho, de outro evento ou
 * recusado pelo core é descartado (reciclado) sem apagar o bom.
 *
 * Cotação no L (2026-12-16, estilo CNN Money): a tarja inferior
 * é a ArgosTarja.marketHeadline inteira do core (rota
 * ENTRANCE_MARKET, mapSpace 0: só a faixa, sem inset/mapa; na
 * reserva do host sem core/falha, idem: nenhum valor/label de
 * mercado é desenhado na faixa) e a coluna lateral vira o
 * painel de cotações — cards por ativo com
 * nome, valor grande, variação colorida com ▲/▼ e mini gráfico
 * de linha só quando a série real vem no protocolo; rodapé com
 * fonte/horário quando vierem. Sem dados de mercado, lateral
 * mínima de sempre, nenhum card inventado, e sem repetir
 * "COTAÇÕES"/selo/AO VIVO na lateral.
 *
 * Chuva/temperatura no L (2026-12-16): animação ambiente só
 * na chuva (gotas), desenhada SOMENTE dentro do retângulo da
 * coluna lateral — nunca sobre o vídeo nem em tela toda.
 * Temperatura sem efeito ambiente: as ondas de calor laranja
 * no topo da lateral foram rejeitadas na TV ("tripas",
 * beta98) e removidas; a lateral fica limpa, com o frame de
 * radar/satélite reservado e intocado com a meta honesta. A tarja de temperatura é a pronta do core
 * (ArgosTarja.weather, restaurada na beta97: a fábrica já
 * existia no pin e o remetente já enviava os weather*; faltavam
 * parse/rota aqui). Sem apresentação oficial (build sem core
 * ou falha dele), o frame tardio aceito desenha no mesmo
 * retângulo de inset da lateral com fonte/área/hora reais do
 * meta; sem frame, sem inset e sem caixa preta. Animação
 * leve (loop vivo ~30 fps na beta104), para ao dispensar/terminar/
 * desanexar e respeita a escala de animação do sistema zerada
 * (redução de efeitos). Toggle do L desligado = overlay de
 * sempre, sem coluna e sem animação ambiente, mesmos acks.
 *
 * Beta97 (chuva no L só com gotas, sem mapa): a reserva do inset
 * só nascia do SHOW_EVENT inicial (frameMeta/frameExpected). Sem
 * ela, o core recusava o frame tardio (mapSpace 0), o painel
 * reciclava o Bitmap e o inset de reserva do host estava desligado
 * com a tarja oficial presente — mapa nenhum. Agora o frame tardio
 * de chuva/temperatura recusado pelo core sem reserva (mapSpace 0)
 * é guardado pelo host e desenhado no inset da lateral com a meta
 * honesta, sem dobrar quando o core aceita (reserva dele desenha) e
 * com last-good/limpeza na troca/stop de sempre. Chuva e
 * temperatura com frameExpected mas sem reserva do core ganham
 * placeholder honesto do host no mesmo retângulo (sem
 * fonte/hora inventadas). Recusas
 * são logadas (Log.w) só com o motivo, sem payload. A chuva do L
 * vira partículas pré-alocadas em 3 camadas de profundidade
 * (tamanhos/velocidades/opacidades, inclinação leve, cabeça
 * brilhante, respingo/névoa sutis, sem alocação por
 * frame) na coluna inteira, atrás do conteúdo/inset/instrução, e
 * atrás do texto/logo na tarja de reserva do host. Limitação
 * verificada no pin do core: a tarja oficial pinta fundo OLED
 * opaco (OledNewsChrome.base) por cima do fundo do host, então
 * chuva atrás do texto/logo dela exigiria flag/efeito no
 * android-core (Monitor-Global) — fora desta PR; sobre a tarja
 * oficial não desenhamos, para nunca cobrir texto/logo.
 *
 * L vivo premium (beta104, regra do dono: sempre o máximo,
 * sempre premium, sempre animado enquanto na tela): a lateral
 * inteira vive em loop ~30 fps só com o L aberto/anexado —
 * placa DETALHES com brilho dourado viajando, municípios que
 * não couberem em rolante vertical suave com fade nas bordas
 * e pausa legível nas pontas (lista completa, nunca "+3"),
 * instruções com destaque viajando linha a linha, validade
 * com barra da fração real restante e shimmer, cards de
 * cotação em vidro azul-noite com fio dourado, brilho
 * varrendo, sparkline desenhando progressivamente com área em
 * gradiente e ponta pulsando, valor contando até o real e
 * pílula percentual balançando na direção do sinal. Chuva
 * ambiente preservada, temperatura sem "tripas", inset/mapa
 * intocados, nada sobre o vídeo, lateral sem repetir a tarja.
 * Reduced motion congela na pose completa (valor final,
 * sparkline inteira, lista no topo). Matemática pura em
 * LivingColumn; desenho sem alocação por frame (Paint/Path/
 * RectF reusados, linhas quebradas em cache por evento).
 *
 * Sísmico premium no L (beta107, foto do Breaking M6,6 replay:
 * mapa pequeno, ~40% de preto morto acima, sem placa nem
 * informações, tempo parecendo ~10 s): categoria sísmica
 * (breaking/earthquake/tsunami/Brasil/regional, pareado
 * incluído) ganha placa DETALHES + linhas vivas de informação
 * real que a tarja não mostra inteira (intensidade estimada
 * em romano, profundidade, coordenadas, horário BRT,
 * bandeira+país, área monitorada, evento associado) em cards
 * de vidro com ícone animado, brilho viajando, destaque
 * viajando e barra do slot — tudo contínuo enquanto na tela,
 * sem repetir magnitude/título/selo/AO VIVO e sem tocar a
 * tarja pronta. O mapa oficial cresce para o máximo da
 * coluna (mapSpace 264, quadro 208x260) e placa+linhas+barra
 * preenchem o resto: sem preto morto. O L fica o tempo
 * inteiro de presença do overlay (durationMs slot+tail,
 * ancorado no ACK_SHOWING na MainActivity).
 *
 * Ciclo da apresentação oficial: startPresentation no frame do
 * ACK_SHOWING (MainActivity), setReveal 0->1 em entranceMs na
 * entrada (inclusive na troca de evento com o L já aberto),
 * setExiting + setReveal 1->0 acompanhando o grau na saída, stop ao
 * trocar de evento/remover o painel.
 *
 * Dois graus independentes, animados pela MainActivity:
 * squeeze (0..1) recolhe o vídeo e abre a coluna da direita (modo L);
 * reveal (0..1) mostra a tarja de baixo. No modo OVERLAY o squeeze fica
 * em 0 e só a tarja sobe sobre o vídeo; trocar de evento mantém o grau
 * atual, então o L não expande e recolhe de novo entre eventos.
 */
final class ArgosEventPanel extends FrameLayout {
    private static final String TAG = "ArgosEventPanel";
    /**
     * Altura da faixa da tarja para a largura dada: a proporção
     * oficial 960x126 em largura total, como no overlay do Argos.
     */
    static float stripHeight(float width) {
        return width * ArgosTarjaAdapter.DESIGN_HEIGHT
                / ArgosTarjaAdapter.DESIGN_WIDTH;
    }

    /**
     * Escala final do vídeo recolhido (mesma fração em largura e
     * altura, preservando a proporção): o que sobra acima da faixa
     * da tarja em largura total. Numa tela 16:9, 0,767 — coluna de
     * 23,3% à direita e faixa de 23,3% embaixo.
     */
    static float videoScale(int width, int height) {
        if (width <= 0 || height <= 0) return 1f;
        return Math.max(0.5f, 1f - stripHeight(width) / height);
    }

    private static final int RED_LIGHT = 0xFFED1231;
    private static final int RED_DARK = 0xFF850008;
    private static final int GOLD = 0xFFC4A16A;
    private static final int BODY = 0xFFDBE5ED;
    // Chrome da coluna coerente com a tarja oficial do core
    // (OledNewsChrome): preto OLED, vermelho-escuro da borda,
    // dourado da inscrição, mute e hairline do rodapé e o
    // gradiente escuro da faixa inferior — nada de cor nova,
    // selo vermelho vivo ou logo inventado na lateral.
    private static final int MUTE = 0xFFB9C2C8;
    private static final int HAIRLINE = 0xFF36383F;
    private static final int PLATE_TOP = 0xFF25262A;
    private static final int PLATE_BOTTOM = 0xFF090A0E;
    /** Rótulo da placa de topo da coluna: não repete a tarja. */
    static final String COLUMN_HEADER_LABEL = "DETALHES";

    /**
     * Diagramação da lateral com inset (beta163, foto radar PR
     * 2026-12-23 17:56): devolve {headerTop, headerHeight,
     * contentTop} em unidades, sempre dentro da área acima do
     * quadro e sem sobreposição. Área folgada (>=120u): placa
     * 30u em 12u, conteúdo em 54u, como na beta162. Área curta
     * (inset de radar grande, ~60u acima do quadro): placa
     * compacta em 6u, conteúdo logo abaixo — a validade cabe
     * inteira abaixo da placa, nunca sobre DETALHES nem cortada
     * no topo. Área mínima: tudo encolhe proporcionalmente e
     * contentTop nunca passa do fim da área.
     */
    static float[] insetColumnLayout(float availUnits) {
        if (availUnits >= 120f) {
            return new float[]{12f, 30f, 54f};
        }
        float headerTop = Math.min(6f, availUnits * 0.1f);
        float headerHeight = availUnits < 90f ? 20f : 24f;
        headerHeight = Math.min(headerHeight,
                Math.max(14f, availUnits * 0.4f));
        float contentTop = Math.min(availUnits,
                headerTop + headerHeight + 4f);
        return new float[]{headerTop, headerHeight, contentTop};
    }
    private static final int CARD_BORDER = 0xFF2A3542;
    // Vidro azul-noite dos cards premium (beta104): topo mais
    // claro descendo ao quase-preto azulado, fio dourado oficial
    // e brilho dourado claro viajando — mesma família do chrome
    // da tarja, nada de cor nova fora do azul-noite do card.
    private static final int CARD_GLASS_TOP = 0xFF1B2A3D;
    private static final int CARD_GLASS_MID = 0xFF111C2A;
    private static final int CARD_GLASS_BOTTOM = 0xFF070D16;
    private static final int GOLD_LIGHT = 0xFFF4CD8B;
    private static final int CHANGE_UP = 0xFF2ECC71;
    private static final int CHANGE_DOWN = 0xFFFF526B;
    private static final int RAIN_BLUE = 0xFF7FB2E5;
    private static final int RAIN_HEAD = 0xFFD6E9FF;

    /**
     * Partículas de chuva pré-alocadas (beta97): 3 camadas de
     * profundidade x 30 gotas. Cada partícula é um descritor fixo
     * (posição/fase/comprimento/velocidade por camada); o desenho
     * só lê os arrays e calcula a posição pelo relógio — nenhuma
     * alocação por frame, nenhum estado mutável entre frames.
     * Colunas: xFrac, phase0, periodMs, lengthUnits, widthUnits,
     * alphaFrac. Longe = curta/fina/lenta/translúcida; perto =
     * longa/grossa/rápida/opaca, com cabeça brilhante.
     */
    static final int RAIN_LAYERS = 3;
    private static final int RAIN_PER_LAYER = 30;
    static final int RAIN_PARTICLES = RAIN_LAYERS * RAIN_PER_LAYER;
    private static final float[][] RAIN_DROPS = buildRainDrops();

    private static float[][] buildRainDrops() {
        float[][] drops = new float[RAIN_PARTICLES][6];
        // Por camada: período base (ms p/ atravessar), comprimento
        // e largura em unidades virtuais, opacidade.
        float[][] layers = {
                {1500f, 10f, 1.0f, 0.20f},
                {1000f, 17f, 1.6f, 0.34f},
                {680f, 26f, 2.4f, 0.52f},
        };
        int index = 0;
        for (int layer = 0; layer < RAIN_LAYERS; layer++) {
            for (int i = 0; i < RAIN_PER_LAYER; i++) {
                double seed = (layer * RAIN_PER_LAYER + i + 1)
                        * 0.61803398875;
                drops[index][0] = fraction(seed);
                drops[index][1] = fraction(seed * 7.13 + layer);
                // Variação determinística de +-25% no período e
                // +-30% no comprimento dentro da camada.
                drops[index][2] = layers[layer][0]
                        * (0.78f + 0.44f * fraction(seed * 3.71));
                drops[index][3] = layers[layer][1]
                        * (0.72f + 0.56f * fraction(seed * 5.37));
                drops[index][4] = layers[layer][2];
                drops[index][5] = layers[layer][3];
                index++;
            }
        }
        return drops;
    }

    /** Animação ambiente da lateral: só gotas, na chuva. */
    enum AmbientKind { NONE, RAIN }

    /**
     * Categoria -> animação da lateral. Só chuva ("rain") anima.
     * Temperatura/clima ("weather" e aliases) NÃO ganha efeito
     * ambiente: as ondas de calor laranja no topo da lateral
     * foram rejeitadas na TV (2026-12-16, "tripas") — a lateral
     * da temperatura fica limpa/premium, com placa, validade,
     * fonte e mapa, sem desenho por trás do conteúdo.
     */
    static AmbientKind ambientKind(ArgosProtocol.Event event) {
        if (event != null && event.category != null
                && "rain".equals(event.category.trim()
                        .toLowerCase(Locale.ROOT))) {
            return AmbientKind.RAIN;
        }
        return AmbientKind.NONE;
    }

    /** Temperatura/clima: rota própria, sem animação ambiente. */
    static boolean isWeatherEvent(ArgosProtocol.Event event) {
        if (event == null || event.category == null) return false;
        switch (event.category.trim().toLowerCase(Locale.ROOT)) {
            case "weather":
            case "temperature":
            case "temperatura":
            case "heat":
                return true;
            default:
                return false;
        }
    }

    /**
     * Chuva ou temperatura: as duas rotas que reservam inset de
     * frame (radar/satélite) na lateral/overlay e aceitam o
     * frame tardio no host. Separado da animação ambiente —
     * temperatura reserva mapa sem animar a coluna.
     */
    static boolean reservesFrameInset(ArgosProtocol.Event event) {
        return ambientKind(event) == AmbientKind.RAIN
                || isWeatherEvent(event)
                // Satélite (info): o frame real mora no inset da
                // lateral, desenhado pelo host (sem fachada info
                // no core); placeholder honesto enquanto espera.
                || "satellite".equals(
                        ArgosTarjaAdapter.infoKind(event))
                // CGE: mapa satelite+IR de Sao Paulo na lateral;
                // sem reserva o frame tardio era recusado e a
                // coluna ficava vazia (foto 2026-12-23 16:21).
                || ArgosTarjaAdapter.route(event)
                        == ArgosTarjaAdapter.Route.CGE;
    }

    /** Cotação: dado de mercado presente ou categoria market. */
    static boolean isMarketEvent(ArgosProtocol.Event event) {
        return event != null && (event.market.present
                || "market".equalsIgnoreCase(
                        event.category == null ? ""
                                : event.category.trim()));
    }

    /**
     * Painel de status visível da lateral (placa DETALHES +
     * blocos próprios + fonte no rodapé/meta). Tudo em L no
     * host (2026-12-18): TODA categoria ganha a lateral
     * DETALHES — weather, civil, sísmico (breaking/
     * earthquake/tsunami/Brasil/regional, tsunami sem ameaça
     * incluído), chuva, storm e qualquer outra que chegue
     * (summary/satellite/voice/desconhecida). Os blocos são
     * só o que a tarja pronta não mostra inteiro (genérico:
     * municípios/instruções/validade; sísmico: intensidade
     * estimada/profundidade/coordenadas/horário/bandeira),
     * nunca magnitude/título/selo/AO VIVO repetidos. Só a
     * cotação fica sem este painel: a lateral dela já é o
     * painel de cards (excelente no L, intocado). Sem
     * conteúdo próprio real, hasVisibleColumnContent barra a
     * placa — nada inventado para preencher coluna.
     */
    static boolean usesVisibleLStatusPanel(
            ArgosProtocol.Event event) {
        return event != null && !isMarketEvent(event);
    }

    /**
     * Validade real da lateral, por categoria: a específica
     * que o protocolo já carrega (civil/chuva/temperatura/
     * storm) antes da genérica do SHOW_EVENT. 0 = sem
     * validade real, sem bloco inventado.
     */
    static long columnValidUntil(ArgosProtocol.Event event) {
        if (event == null) return 0L;
        if (event.civilExpiresEpochMs > 0) {
            return event.civilExpiresEpochMs;
        }
        if (event.rainExpiresEpochMs > 0) {
            return event.rainExpiresEpochMs;
        }
        if (event.weatherExpiresEpochMs > 0) {
            return event.weatherExpiresEpochMs;
        }
        if (event.stormEndEpochMs > 0) {
            return event.stormEndEpochMs;
        }
        // Validade da categoria do conjunto Curilas (info/
        // resumo/storm): só quando ainda está no futuro —
        // satélite manda validUntil = hora do frame (passado),
        // que não é "válido até" nenhum.
        if (event.validUntilEpochMs
                > System.currentTimeMillis()) {
            return event.validUntilEpochMs;
        }
        // CGE nao publica expiracao do estado: o fim do slot
        // (expiresAt) nunca vira "VALIDO ATE" (foto 16:21).
        if (ArgosTarjaAdapter.route(event)
                == ArgosTarjaAdapter.Route.CGE) {
            return 0L;
        }
        return event.expiresAtEpochMs;
    }

    /** Fonte/emissor do evento, como veio; vazio sem atribuição. */
    static String columnSource(ArgosProtocol.Event event) {
        if (event == null) return "";
        if (event.fromPhone && !event.civilSender.isEmpty()) {
            return event.civilSender;
        }
        return !event.issuer.isEmpty() ? event.issuer : event.source;
    }

    /**
     * Linha discreta de fonte do rodapé/meta da coluna (acima da
     * instrução de dispensa, com espaço reservado): a atribuição
     * continua sempre visível quando o painel aparece, mas não
     * abre mais a coluna como bloco "FONTE" solto no topo.
     * Vazia sem fonte real — nada é inventado.
     */
    static String sourceMetaLine(ArgosProtocol.Event event) {
        String source = columnSource(event);
        return source.isEmpty() ? "" : "Fonte: " + source;
    }

    /**
     * Há conteúdo próprio da coluna para ancorar a placa de topo?
     * Blocos (municípios/instruções/validade) ou a fonte do
     * rodapé/meta. Sem nada além da tarja, a lateral fica mínima
     * de sempre, sem placa prometendo detalhes que não existem.
     */
    static boolean hasVisibleColumnContent(
            ArgosProtocol.Event event) {
        if (event == null) return false;
        if (isSeismicEvent(event)) {
            return hasSeismicColumnContent(event);
        }
        return !ArgosTarjaAdapter.forecastHours(event).isEmpty()
                || !event.municipalities.isEmpty()
                || ArgosTarjaAdapter.summaryTotals(event) != null
                || !event.safetyInstructions.isEmpty()
                || columnValidUntil(event) > 0
                || event.frameMeta.present
                || event.frameExpected
                || !columnSource(event).isEmpty();
    }

    /**
     * Linhas dos totais do dia na lateral do resumo: a tarja
     * pronta do core não recebe os totais (sem overload no
     * core pinado), então eles moram aqui, validados pelo
     * adapter — contagem real do fio, nada inventado. Vazia
     * sem totais válidos.
     */
    static List<String> summaryTotalsLines(
            ArgosProtocol.Event event) {
        ArgosTarjaAdapter.SummaryTotals totals =
                ArgosTarjaAdapter.summaryTotals(event);
        if (totals == null) return Collections.emptyList();
        List<String> lines = new ArrayList<>();
        lines.add(totals.total
                + (totals.total == 1
                        ? " evento no dia" : " eventos no dia"));
        lines.add("M6+ " + totals.m6 + " · M5 " + totals.m5
                + " · M4 " + totals.m4
                + " · abaixo de M4 " + totals.below4);
        return lines;
    }

    /** Vídeos simultâneos na tela (1 = canal único, 4 = mosaico cheio). */
    void setVideoLoad(int simultaneousVideos) {
        videoLoad = Math.max(1, Math.min(8, simultaneousVideos));
    }

    int videoLoad() {
        return videoLoad;
    }

    /** Totais do resumo em cache: sem parse JSON por frame vivo. */
    private List<String> cachedTotalsLines() {
        if (totalsCacheEvent != event) {
            totalsCacheEvent = event;
            totalsCacheLines = summaryTotalsLines(event);
        }
        return totalsCacheLines;
    }

    private String cachedSourceMetaLine() {
        if (sourceMetaCacheEvent != event) {
            sourceMetaCacheEvent = event;
            sourceMetaCacheLine = sourceMetaLine(event);
        }
        return sourceMetaCacheLine;
    }

    private boolean cachedVisibleColumnContent() {
        if (visibleCacheEvent != event) {
            visibleCacheEvent = event;
            visibleCacheValue = hasVisibleColumnContent(event);
        }
        return visibleCacheValue;
    }

    /** Categoria sísmica do L (breaking/earthquake/tsunami/Brasil/regional). */
    static boolean isSeismicEvent(ArgosProtocol.Event event) {
        return ArgosTarjaAdapter.isSeismicRoute(event);
    }

    /** Ícone vivo de cada linha da lateral sísmica. */
    enum SeismicIcon {
        MMI, DEPTH, COORDS, TIME, PLACE, AREA, COMPANION, SOURCE,
        POPULATION, NEARBY, FELT
    }

    /** Linha real da lateral sísmica: rótulo, valor e ícone. */
    static final class SeismicRow {
        final String label;
        final String value;
        final SeismicIcon icon;
        /** Resumo real longo: quebra em linhas, nunca elipsa. */
        final boolean wrapped;
        // Cache da quebra (largura/altura do card): o loop vivo
        // redesenha a ~30 fps sem realocar texto por frame.
        List<String> wrappedLines;
        float wrappedTextSize;
        WrappedGeometry wrappedGeo;
        float wrappedGeoHeight = -1f;
        long wrappedKey = Long.MIN_VALUE;
        // Cache do plano de texto do card curto (largura/altura/
        // valor): medir rótulo+valor de verdade a cada frame do
        // loop vivo seria desperdício; o plano só muda com a
        // geometria ou com o valor contando (profundidade).
        SeismicTextPlan textPlan;
        float textPlanWidthUnits = -1f;
        float textPlanHeightUnits = -1f;
        String textPlanValue;

        SeismicRow(String label, String value, SeismicIcon icon) {
            this(label, value, icon, false);
        }

        SeismicRow(String label, String value, SeismicIcon icon,
                   boolean wrapped) {
            this.label = label;
            this.value = value;
            this.icon = icon;
            this.wrapped = wrapped;
        }

        /** Peso de altura: resumo ganha pelo tamanho real. */
        float heightWeight() {
            return wrapped
                    ? 1.15f + value.length() / 48f : 1f;
        }

        /** Altura mínima legível do card, em unidades. */
        float minHeightUnits() {
            // Resumo: título + respiro + ao menos uma linha
            // inteira na fonte mínima, sem rolar cortado contra
            // o título (foto M7,1 Hokkaido: 26 esmagava a
            // primeira linha).
            return wrapped ? 32f : 13f;
        }

        /** Altura que o conteúdo pede inteiro, em unidades. */
        float neededHeightUnits() {
            if (!wrapped) return 14f;
            int lines = (int) Math.ceil(value.length() / 36.0);
            // Bloco do título (rótulo+respiro) + linhas.
            return 17f + Math.max(1, lines) * 11.5f;
        }
    }

    /**
     * Pisos ABSOLUTOS de fonte do card curto da lateral, em
     * unidades virtuais — nunca multiplicados pela escala da
     * altura do card. Era o defeito das fotos (2026-12-18):
     * card mais alto inflava fonte e piso juntos, sobrava
     * altura e faltava largura, e coordenadas/horário/evento
     * associado cortavam com "…". Com piso absoluto, encolher
     * a fonte é sempre um caminho real antes de elipsar.
     */
    /**
     * Geometria do card de resumo em unidades virtuais (pura,
     * testável): título no topo, respiro real, primeira linha
     * inteira abaixo dele — topo do glifo nunca sob o título
     * nem cortado pelo clip. Era o defeito da foto do replay
     * M7,1 (Hokkaido): card curto + rolante em fase arbitrária
     * esmagava a primeira linha contra o título.
     */
    static final class WrappedGeometry {
        final float scale;
        final float labelBaseline;
        final float labelBottom;
        final float textTop;
        final float clipTop;
        final float textArea;

        WrappedGeometry(float heightUnits) {
            scale = Math.min(1.15f,
                    Math.max(0.82f, heightUnits / 30f));
            labelBaseline = 13f * scale;
            labelBottom = labelBaseline + 2.4f * scale;
            textTop = labelBottom + 2.5f;
            clipTop = textTop - 0.5f;
            textArea = Math.max(6f,
                    heightUnits - 3f - textTop);
        }

        /** Baseline da primeira linha (sala p/ o ascendente). */
        float firstBaseline(float sizeUnits) {
            return textTop + sizeUnits;
        }

        /** Topo do glifo da primeira linha. */
        float firstGlyphTop(float sizeUnits) {
            return firstBaseline(sizeUnits) - sizeUnits * 0.92f;
        }

        /** Altura do bloco de texto inteiro no tamanho dado. */
        static float blockHeight(float sizeUnits, int lines) {
            if (lines <= 0) return 0f;
            return sizeUnits * 1.25f
                    + (lines - 1) * sizeUnits * 1.22f;
        }
    }

    static final float SEISMIC_VALUE_MIN_UNITS = 8f;
    static final float SEISMIC_LABEL_MIN_UNITS = 6.5f;
    /** Teto do rótulo do card curto: ele não cresce com a altura. */
    static final float SEISMIC_LABEL_MAX_UNITS = 12f;

    /** Mede texto em unidades virtuais no tamanho dado. */
    interface TextMeasurer {
        float measure(String text, float sizeUnits, boolean label);
    }

    /** Arranjos do card curto: lado a lado ou empilhado, 1/2 linhas. */
    enum SeismicLayout {
        SIDE, SIDE_TWO_LINE, STACKED, STACKED_TWO_LINE
    }

    /**
     * Plano de texto do card curto da lateral: arranjo, tamanhos
     * já ajustados à largura real e as linhas do valor inteiras.
     * ellipsized só é true no último recurso (nem encolhendo até
     * o piso absoluto, nem quebrando no "·", nem empilhando o
     * valor inteiro coube) — e quem desenha avisa no log.
     */
    static final class SeismicTextPlan {
        final SeismicLayout layout;
        final float labelSizeUnits;
        /** Largura medida do rótulo (valor começa depois dela). */
        final float labelWidthUnits;
        final float valueSizeUnits;
        final String[] valueLines;
        final boolean ellipsized;

        SeismicTextPlan(SeismicLayout layout, float labelSizeUnits,
                        float labelWidthUnits, float valueSizeUnits,
                        String[] valueLines, boolean ellipsized) {
            this.layout = layout;
            this.labelSizeUnits = labelSizeUnits;
            this.labelWidthUnits = labelWidthUnits;
            this.valueSizeUnits = valueSizeUnits;
            this.valueLines = valueLines;
            this.ellipsized = ellipsized;
        }
    }

    /**
     * Quebra o valor no primeiro " · " em duas linhas inteiras
     * ("43,80° N" / "· 12,34° L", "18/12" / "· 09:12:33",
     * "Terremoto" / "· prof. 35 km"): o separador fica na
     * segunda linha, nenhum dado some. Sem " · " (ou com parte
     * vazia), null — não há quebra honesta a fazer.
     */
    static String[] splitAtMiddleDot(String value) {
        if (value == null) return null;
        int at = value.indexOf(" · ");
        if (at <= 0 || at + 3 >= value.length()) return null;
        String first = value.substring(0, at).trim();
        String second = value.substring(at + 3).trim();
        if (first.isEmpty() || second.isEmpty()) return null;
        return new String[]{first, "· " + second};
    }

    /**
     * Maior tamanho (do preferido até o piso absoluto) em que
     * TODAS as linhas cabem na largura; -1 se nem no piso
     * couberem. Encolher vem sempre antes de elipsar.
     */
    private static float fitValueSize(String[] lines,
                                      float preferredUnits,
                                      float maxWidthUnits,
                                      TextMeasurer measurer) {
        float size = Math.max(SEISMIC_VALUE_MIN_UNITS,
                preferredUnits);
        while (true) {
            boolean fits = true;
            for (String line : lines) {
                if (measurer.measure(line, size, false)
                        > maxWidthUnits) {
                    fits = false;
                    break;
                }
            }
            if (fits) return size;
            if (size <= SEISMIC_VALUE_MIN_UNITS) return -1f;
            size = Math.max(SEISMIC_VALUE_MIN_UNITS, size - 0.25f);
        }
    }

    /**
     * Candidato lado a lado: o rótulo é MEDIDO de verdade (nada
     * de reserva fixa de 48% da largura) e o valor ganha TODO o
     * resto. Varre o tamanho do rótulo do teto ao piso e fica
     * com o melhor equilíbrio valor+rótulo — rótulo curto
     * (PAÍS) devolve largura ao valor sem virar miúdo só para
     * inflar a fonte, rótulo longo (INTENSIDADE ESTIMADA)
     * encolhe antes de roubar do valor. Null se nem no piso
     * dos dois couber inteiro.
     */
    private static SeismicTextPlan sidePlan(
            SeismicLayout layout, String label, String[] lines,
            float availWidthUnits, float valueCapUnits,
            float preferredLabelUnits, float preferredValueUnits,
            TextMeasurer measurer) {
        float gapUnits = 6f;
        SeismicTextPlan best = null;
        float labelSize = Math.min(SEISMIC_LABEL_MAX_UNITS,
                Math.max(SEISMIC_LABEL_MIN_UNITS,
                        preferredLabelUnits));
        while (true) {
            float labelWidth = measurer.measure(label, labelSize,
                    true);
            float valueWidth = availWidthUnits - gapUnits
                    - labelWidth;
            if (valueWidth > 0f) {
                float valueSize = fitValueSize(lines,
                        Math.min(preferredValueUnits, valueCapUnits),
                        valueWidth, measurer);
                // Equilíbrio: encolher o rótulo só vale se o
                // ganho do valor compensar (peso 0,5 no rótulo).
                if (valueSize > 0f && (best == null
                        || valueSize + 0.5f * labelSize
                                > best.valueSizeUnits
                                        + 0.5f
                                                * best.labelSizeUnits
                                        + 0.01f)) {
                    best = new SeismicTextPlan(layout, labelSize,
                            labelWidth, valueSize, lines, false);
                }
            }
            if (labelSize <= SEISMIC_LABEL_MIN_UNITS) break;
            labelSize = Math.max(SEISMIC_LABEL_MIN_UNITS,
                    labelSize - 0.25f);
        }
        return best;
    }

    /**
     * Candidato empilhado: rótulo em cima, valor embaixo com a
     * largura INTEIRA do texto — o arranjo do card alto e o
     * socorro do valor longo sem "·" (área monitorada, país,
     * fonte). A altura manda no teto do valor: rótulo + linhas
     * têm que caber no card sem vazar.
     */
    private static SeismicTextPlan stackedPlan(
            SeismicLayout layout, String label, String[] lines,
            float availWidthUnits, float heightUnits,
            float preferredLabelUnits, float preferredValueUnits,
            TextMeasurer measurer) {
        float labelSize = Math.min(SEISMIC_LABEL_MAX_UNITS,
                Math.max(SEISMIC_LABEL_MIN_UNITS,
                        preferredLabelUnits));
        while (labelSize > SEISMIC_LABEL_MIN_UNITS
                && measurer.measure(label, labelSize, true)
                        > availWidthUnits) {
            labelSize = Math.max(SEISMIC_LABEL_MIN_UNITS,
                    labelSize - 0.25f);
        }
        if (measurer.measure(label, labelSize, true)
                > availWidthUnits) {
            return null;
        }
        float valueCap = (heightUnits - 3f - labelSize * 1.05f)
                / (lines.length * 1.18f);
        if (valueCap < SEISMIC_VALUE_MIN_UNITS) return null;
        float valueSize = fitValueSize(lines,
                Math.min(preferredValueUnits, valueCap),
                availWidthUnits, measurer);
        if (valueSize < 0f) return null;
        return new SeismicTextPlan(layout, labelSize,
                availWidthUnits, valueSize, lines, false);
    }

    /**
     * Plano do card curto da lateral sísmica (e o padrão dos
     * irmãos): rótulo medido, valor com o resto da largura,
     * piso de fonte absoluto, quebra no "·" em duas linhas
     * quando uma linha só apertaria a fonte (coordenadas/
     * horário/associado — sobra altura, falta largura),
     * empilhado quando nem assim, encolher sempre antes de
     * elipsar e "…" só no último recurso, sinalizado no plano
     * para quem desenha avisar. Card alto mantém o empilhado
     * premium de sempre, agora com o mesmo piso absoluto.
     */
    static SeismicTextPlan planSeismicText(
            String label, String value, float availWidthUnits,
            float heightUnits, float preferredLabelUnits,
            float preferredValueUnits, TextMeasurer measurer) {
        String[] oneLine = {value};
        String[] twoLines = splitAtMiddleDot(value);
        float twoLineCap = (heightUnits - 3f) / 2.3f;
        SeismicTextPlan side = sidePlan(SeismicLayout.SIDE, label,
                oneLine, availWidthUnits, heightUnits,
                preferredLabelUnits, preferredValueUnits, measurer);
        SeismicTextPlan sideTwo = twoLines == null
                || twoLineCap < SEISMIC_VALUE_MIN_UNITS ? null
                : sidePlan(SeismicLayout.SIDE_TWO_LINE, label,
                        twoLines, availWidthUnits, twoLineCap,
                        preferredLabelUnits, preferredValueUnits,
                        measurer);
        SeismicTextPlan stacked = stackedPlan(
                SeismicLayout.STACKED, label, oneLine,
                availWidthUnits, heightUnits, preferredLabelUnits,
                preferredValueUnits, measurer);
        SeismicTextPlan stackedTwo = twoLines == null ? null
                : stackedPlan(SeismicLayout.STACKED_TWO_LINE,
                        label, twoLines, availWidthUnits,
                        heightUnits, preferredLabelUnits,
                        preferredValueUnits, measurer);
        // Card alto (sem mapa): empilhado premium de sempre.
        if (heightUnits >= 30f && stacked != null) return stacked;
        // Lado a lado confortável: fonte perto da preferida,
        // sem precisar quebrar nem empilhar.
        float comfortable = Math.max(9.5f,
                Math.min(preferredValueUnits, 16f) * 0.75f);
        if (side != null && side.valueSizeUnits >= comfortable) {
            return side;
        }
        // Apertou numa linha e há "·": duas linhas usando a
        // altura que sobra, em vez de fonte miúda ou corte.
        if (sideTwo != null) return sideTwo;
        // Sem quebra honesta: empilhar se ganhar fonte de
        // verdade sobre o lado a lado encolhido.
        if (stacked != null && (side == null
                || stacked.valueSizeUnits
                        > side.valueSizeUnits + 1f)) {
            return stacked;
        }
        if (side != null) return side;
        if (stacked != null) return stacked;
        if (stackedTwo != null) return stackedTwo;
        // Último recurso, avisado: o arranjo mais largo que a
        // altura aceita, fonte no piso absoluto, e quem desenha
        // elipsa o que passar — nunca em silêncio.
        if (twoLines != null
                && twoLineCap >= SEISMIC_VALUE_MIN_UNITS) {
            return new SeismicTextPlan(SeismicLayout.SIDE_TWO_LINE,
                    SEISMIC_LABEL_MIN_UNITS,
                    measurer.measure(label,
                            SEISMIC_LABEL_MIN_UNITS, true),
                    SEISMIC_VALUE_MIN_UNITS, twoLines, true);
        }
        return new SeismicTextPlan(SeismicLayout.STACKED,
                SEISMIC_LABEL_MIN_UNITS, availWidthUnits,
                SEISMIC_VALUE_MIN_UNITS, oneLine, true);
    }

    /**
     * Linhas da lateral sísmica premium (beta107): só dado real
     * do evento que a tarja pronta não mostra inteiro —
     * intensidade estimada (seismicMmi em romano, só se
     * presente), profundidade, coordenadas formatadas, horário
     * do evento em BRT, bandeira + país (código válido),
     * área monitorada (regional), evento associado (pareado,
     * tipo + profundidade dele) e os resumos reais da fonte
     * quando presentes (população exposta, cidades próximas,
     * relatos de percepção — texto inteiro quebrado no card).
     * Sem magnitude nem título —
     * isso mora inteiro na tarja, que não é repetida nem
     * alterada. Campo ausente = linha ausente, nada inventado;
     * sem linha nenhuma, a fonte vira a linha (placa nunca
     * promete detalhe que não existe). A fonte, quando há
     * linhas, mora no rodapé com a barra do slot.
     */
    static List<SeismicRow> seismicColumnRows(
            ArgosProtocol.Event event) {
        List<SeismicRow> rows = new ArrayList<>();
        if (event == null || !isSeismicEvent(event)) {
            return Collections.unmodifiableList(rows);
        }
        if (Double.isFinite(event.seismicMmi)) {
            rows.add(new SeismicRow("INTENSIDADE ESTIMADA",
                    mmiRoman(event.seismicMmi), SeismicIcon.MMI));
        }
        if (Double.isFinite(event.depthKm) && event.depthKm >= 0) {
            rows.add(new SeismicRow("PROFUNDIDADE",
                    formatDepthKm(event.depthKm), SeismicIcon.DEPTH));
        }
        if (Double.isFinite(event.originLatitude)
                && Double.isFinite(event.originLongitude)) {
            rows.add(new SeismicRow("COORDENADAS",
                    formatCoordinates(event.originLatitude,
                            event.originLongitude),
                    SeismicIcon.COORDS));
        }
        if (event.eventTimeEpochMs > 0) {
            rows.add(new SeismicRow("HORÁRIO (BRT)",
                    formatEventTimeBrt(event.eventTimeEpochMs),
                    SeismicIcon.TIME));
        }
        String country = countryRowValue(event.countryCode);
        if (!country.isEmpty()) {
            rows.add(new SeismicRow("PAÍS", country,
                    SeismicIcon.PLACE));
        }
        if (!event.targetArea.isEmpty()) {
            rows.add(new SeismicRow("ÁREA MONITORADA",
                    event.targetArea, SeismicIcon.AREA));
        }
        if (!event.companionKind.isEmpty()) {
            StringBuilder companion = new StringBuilder(
                    "tsunami".equals(event.companionKind)
                            ? "Tsunami" : "Terremoto");
            if (Double.isFinite(event.companionDepthKm)
                    && event.companionDepthKm >= 0) {
                companion.append(" · prof. ")
                        .append(formatDepthKm(
                                event.companionDepthKm));
            }
            rows.add(new SeismicRow("EVENTO ASSOCIADO",
                    companion.toString(), SeismicIcon.COMPANION));
        }
        // Resumos reais da fonte, inteiros e na ordem do
        // ticker da tarja pronta: população exposta, cidades
        // próximas, relatos de percepção. Ausente = linha
        // ausente; presente = texto completo quebrado no
        // card (sem truncar nem resumir o resumo).
        if (!event.populationSummary.isEmpty()) {
            rows.add(new SeismicRow("POPULAÇÃO EXPOSTA",
                    event.populationSummary,
                    SeismicIcon.POPULATION, true));
        }
        if (!event.nearbySummary.isEmpty()) {
            rows.add(new SeismicRow("CIDADES PRÓXIMAS",
                    event.nearbySummary,
                    SeismicIcon.NEARBY, true));
        }
        if (!event.feltSummary.isEmpty()) {
            rows.add(new SeismicRow("RELATOS DE PERCEPÇÃO",
                    event.feltSummary, SeismicIcon.FELT, true));
        }
        if (rows.isEmpty() && !columnSource(event).isEmpty()) {
            rows.add(new SeismicRow("FONTE", columnSource(event),
                    SeismicIcon.SOURCE));
        }
        return Collections.unmodifiableList(rows);
    }

    /**
     * Há conteúdo sísmico próprio para a placa? Checagem por
     * campo, sem montar linhas (o loop vivo pergunta a cada
     * frame; as linhas em si ficam em cache por evento).
     */
    static boolean hasSeismicColumnContent(
            ArgosProtocol.Event event) {
        if (event == null || !isSeismicEvent(event)) return false;
        return Double.isFinite(event.seismicMmi)
                || (Double.isFinite(event.depthKm)
                        && event.depthKm >= 0)
                || (Double.isFinite(event.originLatitude)
                        && Double.isFinite(event.originLongitude))
                || event.eventTimeEpochMs > 0
                || isCountryCodeShape(event.countryCode)
                || !event.targetArea.isEmpty()
                || !event.companionKind.isEmpty()
                || !event.populationSummary.isEmpty()
                || !event.nearbySummary.isEmpty()
                || !event.feltSummary.isEmpty()
                || !columnSource(event).isEmpty();
    }

    /**
     * Páginas da lateral sísmica: tudo numa página quando o
     * conteúdo inteiro cabe legível na altura disponível
     * (sem mapa, ou poucos resumos); quando os resumos reais
     * estouram a coluna acima do mapa, duas páginas vivas —
     * as linhas curtas da beta107 intactas numa, os resumos
     * grandes e inteiros na outra — em vez de espremer tudo
     * até truncar. Grupo vazio nunca vira página.
     */
    static List<List<SeismicRow>> seismicPages(
            List<SeismicRow> rows, float availUnits) {
        List<List<SeismicRow>> pages = new ArrayList<>();
        if (rows.isEmpty()) return pages;
        float needed = 0f;
        List<SeismicRow> shortRows = new ArrayList<>();
        List<SeismicRow> wrappedRows = new ArrayList<>();
        for (SeismicRow row : rows) {
            needed += row.neededHeightUnits() + 3f;
            (row.wrapped ? wrappedRows : shortRows).add(row);
        }
        if (needed - 3f <= availUnits || wrappedRows.isEmpty()) {
            pages.add(rows);
            return pages;
        }
        // Janela de leitura maior (correção do dono: espaço do
        // rolante curto demais): resumos em páginas de no
        // máximo 2 cards — cada um bem mais alto, mais linhas
        // visíveis de uma vez e menos rolagem p/ ler inteiro.
        // Resumo longo sozinho ganha a página inteira.
        if (!shortRows.isEmpty()) pages.add(shortRows);
        List<SeismicRow> page = new ArrayList<>();
        float pageNeeded = 0f;
        for (SeismicRow row : wrappedRows) {
            float rowNeeded = row.neededHeightUnits();
            boolean alone = rowNeeded > availUnits * 0.62f;
            if (!page.isEmpty()
                    && (page.size() >= 2 || alone
                            || pageNeeded + 3f + rowNeeded
                                    > availUnits)) {
                pages.add(page);
                page = new ArrayList<>();
                pageNeeded = 0f;
            }
            page.add(row);
            pageNeeded += (page.size() > 1 ? 3f : 0f) + rowNeeded;
            if (alone) {
                pages.add(page);
                page = new ArrayList<>();
                pageNeeded = 0f;
            }
        }
        if (!page.isEmpty()) pages.add(page);
        return pages;
    }

    /**
     * Alturas dos cards de uma página somando exatamente o
     * disponível (coluna cheia, sem preto morto): repartição
     * pelo peso real de cada linha, com piso legível quando
     * o espaço permite — quem está acima do piso cede para
     * quem está abaixo.
     */
    static float[] seismicRowHeights(List<SeismicRow> rows,
                                     float availUnits) {
        int count = rows.size();
        float[] heights = new float[count];
        if (count == 0 || availUnits <= 0f) return heights;
        float gap = count > 5 ? 2f : 3f;
        float usable = Math.max(0f, availUnits - gap * (count - 1));
        float weightSum = 0f;
        for (SeismicRow row : rows) weightSum += row.heightWeight();
        for (int i = 0; i < count; i++) {
            heights[i] = usable * rows.get(i).heightWeight()
                    / weightSum;
        }
        // Piso legível: levanta quem ficou abaixo tirando de
        // quem está acima do próprio piso, proporcionalmente.
        for (int pass = 0; pass < count; pass++) {
            float deficit = 0f;
            float surplus = 0f;
            for (int i = 0; i < count; i++) {
                float min = rows.get(i).minHeightUnits();
                if (heights[i] < min) deficit += min - heights[i];
                else surplus += heights[i] - min;
            }
            if (deficit <= 0.01f || surplus <= 0.01f) break;
            float take = Math.min(deficit, surplus);
            for (int i = 0; i < count; i++) {
                float min = rows.get(i).minHeightUnits();
                if (heights[i] < min) {
                    heights[i] += take * (min - heights[i]) / deficit;
                } else if (surplus > 0f) {
                    heights[i] -= take * (heights[i] - min) / surplus;
                }
            }
        }
        return heights;
    }

    /** Tempo de leitura de uma página, pelo texto real dela. */
    static long seismicPageMs(List<SeismicRow> page) {
        int chars = 0;
        float overflow = 0f;
        for (SeismicRow row : page) {
            if (row.wrapped) {
                chars += row.value.length();
                // Janela típica do card na página de resumos
                // (~39u com 2 cards): excesso estimado do
                // rolante p/ a página não virar antes de o
                // texto chegar ao fim e pausar lá.
                overflow = Math.max(overflow,
                        row.neededHeightUnits() - 39f);
            }
        }
        if (chars == 0) return 6_000L;
        long reading = Math.max(8_000L,
                Math.min(16_000L, 5_000L + chars * 26L));
        if (overflow > 0f) {
            long scroll = LivingColumn.SCROLL_PAUSE_MS
                    + LivingColumn.scrollTravelMs(overflow)
                    + LivingColumn.SCROLL_PAUSE_MS + 800L;
            reading = Math.max(reading, scroll);
        }
        return Math.min(30_000L, reading);
    }

    /**
     * Página visível no instante dado e o crossfade para a
     * próxima: devolve {página, fração de fade 0..1} — fade
     * só nos últimos 450 ms de cada página. Uma página só:
     * sempre ela, sem fade.
     */
    static float[] seismicPageAt(long elapsedMs,
                                 List<List<SeismicRow>> pages) {
        if (pages.size() <= 1) return new float[]{0f, 0f};
        long cycle = 0L;
        for (List<SeismicRow> page : pages) {
            cycle += seismicPageMs(page);
        }
        long local = Math.floorMod(Math.max(0L, elapsedMs), cycle);
        for (int i = 0; i < pages.size(); i++) {
            long pageMs = seismicPageMs(pages.get(i));
            if (local < pageMs) {
                long fadeMs = 450L;
                float fade = local > pageMs - fadeMs
                        ? (local - (pageMs - fadeMs)) / (float) fadeMs
                        : 0f;
                return new float[]{i, fade};
            }
            local -= pageMs;
        }
        return new float[]{0f, 0f};
    }

    /**
     * Tempo desde que a página atual entrou (ms): o rolante do
     * resumo nasce pausado no topo a cada entrada de página,
     * nunca em fase arbitrária com a primeira linha cortada
     * contra o título.
     */
    static long seismicPageElapsedMs(long elapsedMs,
                                     List<List<SeismicRow>> pages) {
        if (pages.size() <= 1) return Math.max(0L, elapsedMs);
        long cycle = 0L;
        for (List<SeismicRow> page : pages) {
            cycle += seismicPageMs(page);
        }
        long local = Math.floorMod(Math.max(0L, elapsedMs), cycle);
        for (List<SeismicRow> page : pages) {
            long pageMs = seismicPageMs(page);
            if (local < pageMs) return local;
            local -= pageMs;
        }
        return 0L;
    }

    /** MMI estimado em romano (I..XII), arredondado ao inteiro. */
    static String mmiRoman(double mmi) {
        String[] roman = {"I", "II", "III", "IV", "V", "VI", "VII",
                "VIII", "IX", "X", "XI", "XII"};
        int level = (int) Math.round(mmi);
        level = Math.max(1, Math.min(12, level));
        return roman[level - 1];
    }

    /** Profundidade real: inteiro sem casa, senão uma casa pt-BR. */
    static String formatDepthKm(double depthKm) {
        if (Math.abs(depthKm - Math.round(depthKm)) < 0.05) {
            return String.format(Locale.forLanguageTag("pt-BR"),
                    "%.0f km", depthKm);
        }
        return String.format(Locale.forLanguageTag("pt-BR"),
                "%.1f km", depthKm);
    }

    /** Coordenadas reais formatadas: "33,45° S · 70,66° O". */
    static String formatCoordinates(double latitude,
                                    double longitude) {
        return String.format(Locale.forLanguageTag("pt-BR"),
                "%.2f° %s · %.2f° %s",
                Math.abs(latitude), latitude < 0 ? "S" : "N",
                Math.abs(longitude), longitude < 0 ? "O" : "L");
    }

    /** Horário do evento em Brasília: "18/12 · 04:12:33". */
    static String formatEventTimeBrt(long epochMs) {
        SimpleDateFormat format = new SimpleDateFormat(
                "dd/MM '·' HH:mm:ss",
                Locale.forLanguageTag("pt-BR"));
        format.setTimeZone(java.util.TimeZone.getTimeZone(
                "America/Sao_Paulo"));
        return format.format(new Date(epochMs));
    }

    private static boolean isCountryCodeShape(String code) {
        return code != null && code.trim().matches("[A-Za-z]{2}");
    }

    /**
     * Bandeira + nome do país ao lado do lugar, só com código
     * ISO válido de verdade (oceano sem país = linha ausente,
     * nunca bandeira inventada nem chute de costa próxima).
     */
    static String countryRowValue(String countryCode) {
        if (!isCountryCodeShape(countryCode)) return "";
        String code = countryCode.trim()
                .toUpperCase(Locale.ROOT);
        boolean known = false;
        for (String iso : Locale.getISOCountries()) {
            if (iso.equals(code)) {
                known = true;
                break;
            }
        }
        if (!known) return "";
        String name = new Locale("", code).getDisplayCountry(
                Locale.forLanguageTag("pt-BR"));
        if (name == null || name.isEmpty() || name.equals(code)) {
            return "";
        }
        StringBuilder flag = new StringBuilder();
        for (int i = 0; i < 2; i++) {
            flag.append(Character.toChars(
                    0x1F1E6 + (code.charAt(i) - 'A')));
        }
        return flag + " " + name;
    }

    /** "restam 45 s" / "restam 1 min 15 s" do slot real. */
    static String slotRemainingText(long elapsedMs,
                                    long durationMs) {
        long remainingMs = Math.max(0L,
                durationMs - Math.max(0L, elapsedMs));
        long seconds = (remainingMs + 999L) / 1000L;
        if (seconds < 60L) return "restam " + seconds + " s";
        return String.format(Locale.ROOT, "restam %d min %02d s",
                seconds / 60L, seconds % 60L);
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    /** Fontes do card curto reusadas na medição (sem alocar/frame). */
    private static Typeface createTypeface(String family, int style) {
        try { return Typeface.create(family, style); }
        catch (RuntimeException e) { return null; }
    }
    private static final Typeface LABEL_TYPEFACE =
            createTypeface("sans-serif-medium", Typeface.NORMAL);
    private static final Typeface VALUE_TYPEFACE =
            createTypeface("sans-serif", Typeface.BOLD);
    /**
     * Textos da lateral já avisados por elipse de último recurso:
     * o aviso sai uma vez por texto, não a cada frame do loop.
     */
    private final Set<String> ellipsisWarned = new HashSet<>();

    /** "…" na lateral é último recurso E avisado, nunca silencioso. */
    private void warnEllipsis(String what) {
        if (ellipsisWarned.size() > 32) ellipsisWarned.clear();
        if (ellipsisWarned.add(what)) {
            Log.w(TAG, "Texto da lateral elipsado no último "
                    + "recurso (nem encolhendo/quebrando coube): "
                    + what);
        }
    }
    private ArgosProtocol.Event event;
    private ArgosTarjaAdapter.Presentation presentation;
    private View officialTarja;
    private ValueAnimator tarjaRevealAnimator;
    private boolean tarjaExiting;
    /**
     * Start da apresentacao oficial ja disparado neste evento.
     * A peca pronta do core so desenha depois do start
     * (BannerRevealLayout sem sceneStarted e corpo com
     * started==0 ficam pretos): start perdido = faixa e inset
     * pretos com a coluna viva (foto 2026-12-19, civil SC no
     * L). Idempotente e com auto-cura no desenho (onDraw):
     * nenhum caminho deixa a tarja morta com o L aberto.
     */
    private boolean tarjaStarted;
    private boolean tarjaStartPosted;
    private float squeeze;
    private float reveal;
    /** L recolhendo de verdade; falso = tarja sobreposta (inset). */
    private boolean effectiveSqueeze;
    /** Frame de radar exibido (last-good) e o at dele; posse nossa. */
    private Bitmap radarBitmap;
    private long radarAtEpochMs;
    /** Meta do frame exibido (meta honesta do inset de reserva). */
    private ArgosProtocol.FrameMeta radarMeta;
    /**
     * Sequencia animada exibida (beta117): todos os Bitmaps sao
     * posse do painel e reciclam juntos na troca/fim; radarBitmap
     * aponta para o mais novo dela (sem reciclagem dobrada).
     */
    private List<Bitmap> sequenceBitmaps;
    /**
     * true quando quem desenha o inset é o host: sem apresentação
     * oficial (temperatura/sem core) ou frame tardio recusado pelo
     * core sem reserva (mapSpace 0) em chuva/temperatura (beta97).
     * false quando o core aceitou o frame na reserva dele — aí o
     * host nunca desenha por cima nem dobrado.
     */
    private boolean fallbackFrame;
    /** Retângulos reusados do inset de reserva (sem alocação/frame). */
    private final android.graphics.Rect radarSrc =
            new android.graphics.Rect();
    private final RectF radarDst = new RectF();
    /** Recorte do dispatchDraw reusado: zero alocação/frame. */
    private final Path dispatchClip = new Path();
    private final RectF dispatchRect = new RectF();
    /** Vídeos simultâneos (mosaico): taxa viva adaptativa. */
    private int videoLoad = 1;
    /** Teto do aparelho (Fire Stick): menos custo/frame. */
    private final boolean modestDevice;
    /** Caches por identidade do evento (contexto troca o objeto). */
    private ArgosProtocol.Event totalsCacheEvent;
    private List<String> totalsCacheLines;
    private ArgosProtocol.Event sourceMetaCacheEvent;
    private String sourceMetaCacheLine;
    private ArgosProtocol.Event visibleCacheEvent;
    private boolean visibleCacheValue;
    private ArgosProtocol.Event marketFooterCacheEvent;
    private String marketFooterCacheLine;
    private String sourceMetaWrapKey;
    private List<String> sourceMetaWrapLines;
    /** Frame do loop vivo agendado (chuva/status/cotação). */
    private boolean livingFrameScheduled;
    private long livingScheduledAtMs;
    /** Início do evento atual no relógio monotônico (fases). */
    private long livingStartMs;
    /** Reduced motion lido na troca de evento/apresentação. */
    private boolean motionEnabled = true;
    /** TESTE removivel Alberta na TV (chave argos_alberta_teste). */
    private boolean albertaTestEnabled = AlbertaTvTest.DEFAULT_ENABLED;
    /** Peças reusadas do desenho vivo: zero alocação por frame. */
    private final Path shinePath = new Path();
    private final Path sparkPath = new Path();
    private final Path sparkAreaPath = new Path();
    private final RectF pillRect = new RectF();
    private final RectF highlightRect = new RectF();
    private final Path boltPath = new Path();
    private final float[] sparkXs = new float[48];
    private final float[] sparkYs = new float[48];
    /** Gradiente da placa em cache (só muda com a geometria). */
    private LinearGradient plateShader;
    private int plateShaderTop = Integer.MIN_VALUE;
    private int plateShaderBottom = Integer.MIN_VALUE;
    /**
     * Linhas quebradas em cache por evento/largura/modo: quebrar
     * texto aloca, então só acontece quando o evento ou a
     * largura final da coluna muda — nunca por frame do loop.
     */
    private ArgosProtocol.Event wrappedEvent;
    private int wrappedWidthKey = Integer.MIN_VALUE;
    private List<String> municipalityLines;
    private List<String> instructionLines;
    private List<String> detailLines;
    /** Horas da previsão em cache por evento (lateral premium). */
    private ArgosProtocol.Event forecastEvent;
    private List<ArgosTarjaAdapter.ForecastHour> forecastCache =
            Collections.emptyList();
    private int forecastPeakCache = -1;

    private List<ArgosTarjaAdapter.ForecastHour> forecastHours() {
        if (forecastEvent != event) {
            forecastEvent = event;
            forecastCache = ArgosTarjaAdapter.forecastHours(event);
            forecastPeakCache =
                    ArgosTarjaAdapter.forecastPeakHour(event);
        }
        return forecastCache;
    }
    /** Linhas sísmicas em cache por evento (ver seismicRows). */
    private ArgosProtocol.Event seismicRowsEvent;
    private List<SeismicRow> seismicRowsCache =
            Collections.emptyList();
    /** Páginas da lateral em cache por evento/altura livre. */
    private List<List<SeismicRow>> seismicPagesCache;
    private List<float[]> seismicHeightsCache;
    private int seismicPagesKey = Integer.MIN_VALUE;
    /** Linha de validade em cache por minuto (restam X). */
    private long validityCacheMinute = Long.MIN_VALUE;
    private String validityLineCache = "";

    ArgosEventPanel(Context context) {
        super(context);
        modestDevice = PerfTier.detectModest(context);
        setFocusable(false);
        setClickable(false);
        setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        // FrameLayout não desenha por padrão; coluna/reserva são nossas.
        setWillNotDraw(false);
    }

    void setEvent(ArgosProtocol.Event value) {
        // Tudo em L no host: sem decisão do chamador, recolhe.
        setEvent(value, value != null);
    }

    /**
     * effectiveSqueeze = o vídeo vai recolher de verdade (tudo
     * em L no host + ajuste local ligado; displayMode OVERLAY
     * não rebaixa). Decide a geometria do inset (coluna
     * do L x acima da tarja sobreposta) e do recorte; a reserva da
     * área é do adapter/bridge. Trocar de evento limpa o frame de
     * radar do anterior (stopTarja), sem vazar imagem entre eventos.
     */
    void setEvent(ArgosProtocol.Event value, boolean effectiveSqueeze) {
        event = value;
        this.effectiveSqueeze = effectiveSqueeze;
        // Fases do L vivo ancoram na troca de evento: contagem,
        // sparkline, rolante e destaque nascem com o evento e o
        // cache de linhas do anterior não vaza para este.
        livingStartMs = SystemClock.uptimeMillis();
        motionEnabled = animationsEnabled();
        albertaTestEnabled = getContext()
                .getSharedPreferences("mosaico", Context.MODE_PRIVATE)
                .getBoolean(AlbertaTvTest.PREF_KEY,
                        AlbertaTvTest.DEFAULT_ENABLED);
        wrappedEvent = null;
        seismicRowsEvent = null;
        seismicPagesCache = null;
        seismicHeightsCache = null;
        seismicPagesKey = Integer.MIN_VALUE;
        validityCacheMinute = Long.MIN_VALUE;
        // Troca de evento troca a tarja (entrada oficial de novo, como
        // no overlay do Argos) sem mexer nos graus: o L não expande
        // entre eventos da fila.
        stopTarja();
        if (value != null) {
            presentation = ArgosTarjaAdapter.create(
                    getContext(), value, effectiveSqueeze);
            if (presentation != null) {
                officialTarja = presentation.view();
                officialTarja.setFocusable(false);
                officialTarja.setClickable(false);
                addView(officialTarja, new LayoutParams(0, 0));
                // Wipe fechado até o startPresentation do ACK_SHOWING;
                // sem animação, a tarja já nasce revelada.
                presentation.setReveal(presentation.animated() ? 0f : 1f);
            }
        }
        syncTarja();
        requestLayout();
        invalidate();
    }

    /**
     * Update silencioso de contexto do aviso em exibição:
     * troca só os dados da lateral (população/cidades/
     * percepção melhores) no lugar — sem setEvent, sem
     * reentrada da tarja, sem som e sem relógio novo
     * (livingStartMs e a apresentação ficam intactos). A
     * tarja pronta não atualiza o ticker dela: o Handle do
     * core não expõe updateContext (NewsBannerView.updateContext
     * é package-private) — sinalizado para o Argos/core.
     */
    void updateContextEvent(ArgosProtocol.Event value) {
        if (value == null || event == null
                || !value.eventId.equals(event.eventId)) {
            return;
        }
        event = value;
        wrappedEvent = null;
        seismicRowsEvent = null;
        seismicPagesCache = null;
        seismicHeightsCache = null;
        seismicPagesKey = Integer.MIN_VALUE;
        invalidate();
    }

    /** Evento em exibição (testes do update de contexto). */
    ArgosProtocol.Event currentEvent() {
        return event;
    }

    /**
     * Primeiro frame exibido (mesmo frame do ACK_SHOWING): ancora a
     * entrada oficial e anima o wipe setReveal 0->1 em entranceMs.
     */
    void startTarjaPresentation() {
        if (tarjaStarted) return;
        tarjaStarted = true;
        tarjaStartPosted = false;
        motionEnabled = animationsEnabled();
        // Âncora do relógio vivo no frame do ACK_SHOWING (o
        // mesmo do auto-exit na MainActivity): barra do slot,
        // stagger e fases contam da exibição confirmada, não
        // da chegada — latência não come tempo de tela.
        livingStartMs = SystemClock.uptimeMillis();
        if (presentation == null) return;
        tarjaExiting = false;
        presentation.startPresentation(SystemClock.uptimeMillis());
        cancelTarjaRevealAnimator();
        long entranceMs = presentation.animated()
                ? presentation.entranceMs() : 0L;
        if (entranceMs <= 0L) {
            presentation.setReveal(1f);
            return;
        }
        ArgosTarjaAdapter.Presentation current = presentation;
        tarjaRevealAnimator = ValueAnimator.ofFloat(0f, 1f);
        tarjaRevealAnimator.setDuration(entranceMs);
        tarjaRevealAnimator.addUpdateListener(animation -> {
            if (presentation == current && !tarjaExiting) {
                current.setReveal((Float) animation.getAnimatedValue());
            }
        });
        tarjaRevealAnimator.start();
    }

    /**
     * Saída: marca o Handle como exiting e deixa o grau do painel
     * (animateArgos 1->0) dirigir setReveal 1->0 em syncTarja.
     */
    void beginTarjaExit() {
        tarjaExiting = true;
        livingFrameScheduled = false;
        cancelTarjaRevealAnimator();
        if (presentation != null) presentation.setExiting();
    }

    /** Para e remove a tarja oficial atual (troca de evento/fim). */
    void stopTarja() {
        // A próxima tarja é uma View NOVA (LayoutParams 0x0);
        // quem garante measure/layout dela é o onLayout, que
        // confere o tamanho/bounds reais a cada layout (beta115).
        tarjaStarted = false;
        tarjaStartPosted = false;
        livingFrameScheduled = false;
        cancelTarjaRevealAnimator();
        tarjaExiting = false;
        if (presentation != null) {
            presentation.stop();
            presentation = null;
        }
        // Depois do stop do core: ele nunca desenha Bitmap reciclado.
        clearRadarFrame();
        if (officialTarja != null) {
            removeView(officialTarja);
            officialTarja = null;
        }
    }

    private void cancelTarjaRevealAnimator() {
        if (tarjaRevealAnimator != null) {
            tarjaRevealAnimator.cancel();
            tarjaRevealAnimator = null;
        }
    }

    @Override protected void onDetachedFromWindow() {
        stopTarja();
        super.onDetachedFromWindow();
    }

    /** true quando a faixa é a tarja oficial, não a reserva. */
    boolean officialTarjaShowing() {
        return officialTarja != null;
    }

    /** Start da peca oficial ja disparado (testes/watchdog). */
    boolean tarjaStarted() {
        return tarjaStarted;
    }

    /** true quando a coluna carrega o mapa oficial do core. */
    boolean officialMapShowing() {
        return presentation != null && presentation.mapSpace() > 0;
    }

    /** true quando há inset (mapa oficial, radar ou placeholder). */
    boolean insetShowing() {
        return officialMapShowing() || fallbackFrameShowing()
                || hostPlaceholderShowing();
    }

    /**
     * Inset de reserva do host com frame tardio já aceito:
     * chuva/temperatura sem apresentação oficial (build sem
     * core ou falha dele — a tarja de temperatura pronta do
     * core entrou na rota na beta97) e, desde a beta97, também
     * com a tarja oficial presente quando o core recusou o
     * frame por não ter reserva (mapSpace 0 — SHOW_EVENT sem
     * frameMeta/frameExpected). Quando o core aceita na reserva
     * dele, fallbackFrame é false e quem desenha é só ele:
     * nunca desenho dobrado.
     */
    boolean fallbackFrameShowing() {
        return fallbackFrame && radarBitmap != null
                && reservesFrameInset(event);
    }

    /**
     * Decisão pura do placeholder do host (beta97): chuva ou
     * temperatura que espera frame (frameExpected ou meta já
     * presente) mas sem reserva do core e ainda sem frame
     * guardado. Com reserva do core o placeholder é o dele;
     * com frame, o inset é a imagem.
     */
    static boolean hostPlaceholderNeeded(boolean ambient,
                                         boolean frameExpectedOrMeta,
                                         boolean hasFrame,
                                         boolean officialMap) {
        return ambient && frameExpectedOrMeta && !hasFrame
                && !officialMap;
    }

    /**
     * Placeholder honesto do host no retângulo do inset: chuva
     * ou temperatura com frameExpected/meta mas sem reserva do
     * core (mapSpace 0 ou sem apresentação) e sem frame ainda.
     * Sem fonte/hora inventadas — meta real, quando existe, é
     * mostrada; sem meta, só o aviso de espera. O frame tardio
     * substitui o placeholder pelo inset de reserva
     * (fallbackFrameShowing).
     */
    boolean hostPlaceholderShowing() {
        return event != null && hostPlaceholderNeeded(
                reservesFrameInset(event),
                event.frameExpected || event.frameMeta.present,
                radarBitmap != null, officialMapShowing());
    }

    /**
     * true com o loop da chuva ambiente agendado (semântica de
     * sempre: temperatura não tem animação ambiente/"tripas" —
     * o loop vivo dela, quando há painel de status, é o da
     * placa/blocos, ver livingAnimationScheduled).
     */
    boolean ambientAnimationScheduled() {
        return livingFrameScheduled
                && ambientKind(event) == AmbientKind.RAIN;
    }

    /** true com frame do loop vivo do L agendado (~30 fps). */
    boolean livingAnimationScheduled() {
        return livingFrameScheduled;
    }

    /** true quando um frame de radar já substituiu o placeholder. */
    boolean radarFrameShowing() {
        return radarBitmap != null;
    }

    /** at do frame de radar exibido; 0 = placeholder/nenhum. */
    long radarFrameAtEpochMs() {
        return radarAtEpochMs;
    }

    /**
     * Frame de radar tardio do evento atual. Last-good: só entra
     * com at >= o já exibido; velho, de outro evento, sem meta ou
     * reciclado é descartado sem apagar o bom nem disparar
     * re-entrada. Com reserva do core (mapSpace > 0) quem decide
     * e desenha é ele; recusado aí, o frame é descartado (o
     * placeholder/frame bom do core continua, sem desenho
     * dobrado do host por cima). Sem reserva (mapSpace 0 — o
     * SHOW_EVENT inicial não trouxe frameMeta/frameExpected) ou
     * sem apresentação, chuva/temperatura guardam o frame no
     * host e desenham o inset de reserva com a meta honesta
     * (beta97: antes esse frame era reciclado e o L ficava só
     * com as gotas, sem mapa). Demais categorias seguem
     * recusando sem apresentação/reserva. A posse do Bitmap é
     * sempre do painel: descartado é reciclado aqui, aceito
     * recicla o antigo após a troca, e tudo limpa na troca de
     * evento/stop/detach (clearRadarFrame). Toda recusa é
     * logada só com o motivo (Log.w, sem payload: nada de
     * eventId/fonte/bytes). Devolve true se o frame passou a
     * ser o exibido (core ou host).
     */
    boolean setRadarFrame(String eventId, Bitmap bitmap,
                          ArgosProtocol.FrameMeta meta) {
        if (bitmap == null) {
            Log.w(TAG, "frame tardio recusado: bitmap nulo");
            return false;
        }
        boolean current = event != null && eventId != null
                && eventId.equals(event.eventId);
        if (!current) {
            Log.w(TAG, "frame tardio recusado: evento nao atual");
            if (bitmap != radarBitmap) bitmap.recycle();
            return false;
        }
        if (meta == null || !meta.present) {
            Log.w(TAG, "frame tardio recusado: meta ausente");
            if (bitmap != radarBitmap) bitmap.recycle();
            return false;
        }
        if (bitmap.isRecycled()) {
            Log.w(TAG, "frame tardio recusado: bitmap reciclado");
            return false;
        }
        if (radarBitmap != null && meta.atEpochMs < radarAtEpochMs) {
            Log.w(TAG, "frame tardio recusado: frame velho"
                    + " (last-good mantido)");
            if (bitmap != radarBitmap) bitmap.recycle();
            return false;
        }
        boolean ambient = reservesFrameInset(event);
        int mapSpace = presentation != null
                ? presentation.mapSpace() : 0;
        if (presentation != null
                && ArgosTarjaAdapter.setRadarFrame(
                        presentation, bitmap, meta)) {
            // Core aceitou na reserva dele: host não desenha.
            acceptRadarFrame(bitmap, meta, false);
            return true;
        }
        if (ambient && mapSpace <= 0) {
            // Auto-recuperação beta97: sem reserva do core (ou
            // sem apresentação), o host guarda e desenha.
            Log.w(TAG, "frame tardio sem reserva do core"
                    + " (mapSpace=" + mapSpace + "): inset de"
                    + " reserva do host assume");
            acceptRadarFrame(bitmap, meta, true);
            return true;
        }
        Log.w(TAG, "frame tardio recusado pelo core"
                + " (mapSpace=" + mapSpace + ", ambient=" + ambient
                + "): last-good mantido");
        if (bitmap != radarBitmap) bitmap.recycle();
        return false;
    }

    /** Guarda o frame exibido (core ou host) e recicla o antigo. */
    private void acceptRadarFrame(Bitmap bitmap,
                                  ArgosProtocol.FrameMeta meta,
                                  boolean hostFallback) {
        Bitmap previous = radarBitmap;
        radarBitmap = bitmap;
        radarAtEpochMs = meta.atEpochMs;
        radarMeta = meta;
        fallbackFrame = hostFallback;
        // Frame unico novo substitui a sequencia inteira.
        recycleSequenceBitmapsExcept(bitmap);
        if (previous != null && previous != bitmap
                && !previous.isRecycled()) {
            previous.recycle();
        }
        invalidate();
    }

    /**
     * Sequencia animada completa do evento atual (beta117):
     * entrega ao core pelo adapter (Handle.setMapSequence).
     * Last-good pelo at do mais novo;
     * recusada, todos os Bitmaps reciclam aqui e o frame bom
     * continua. Sem reserva do core, chuva/temperatura guardam a
     * sequencia e o inset de reserva desenha o mais novo, como
     * no frame unico beta97. Posse sempre do painel.
     */
    boolean setMapSequence(String eventId,
            List<ArgosMapSequenceAssembler.Frame<Bitmap>> frames) {
        if (frames == null || frames.isEmpty()) return false;
        ArgosMapSequenceAssembler.Frame<Bitmap> newest =
                frames.get(frames.size() - 1);
        boolean current = event != null && eventId != null
                && eventId.equals(event.eventId);
        if (!current || newest.meta == null || !newest.meta.present
                || (radarBitmap != null
                        && newest.meta.atEpochMs < radarAtEpochMs)) {
            Log.w(TAG, "sequencia do mapa recusada: "
                    + (!current ? "evento nao atual"
                            : "velha (last-good mantido)"));
            recycleFrames(frames, null);
            return false;
        }
        boolean ambient = reservesFrameInset(event);
        int mapSpace = presentation != null
                ? presentation.mapSpace() : 0;
        boolean coreAccepted = presentation != null
                && ArgosTarjaAdapter.setMapSequence(
                        presentation, frames);
        if (!coreAccepted && !(ambient && mapSpace <= 0)) {
            Log.w(TAG, "sequencia do mapa recusada pelo core"
                    + " (mapSpace=" + mapSpace + ", ambient="
                    + ambient + "): last-good mantido");
            recycleFrames(frames, null);
            return false;
        }
        Bitmap previous = radarBitmap;
        List<Bitmap> bitmaps = new ArrayList<>();
        for (ArgosMapSequenceAssembler.Frame<Bitmap> frame : frames) {
            bitmaps.add(frame.payload);
        }
        recycleSequenceBitmapsExcept(newest.payload);
        // Aceita pelo core, a posse dos Bitmaps e dele (recicla
        // substituida/liberada; pode ate reescalar o mais novo).
        // Na reserva do host, o painel guarda e recicla todos.
        sequenceBitmaps = coreAccepted ? null : bitmaps;
        radarBitmap = newest.payload;
        radarAtEpochMs = newest.meta.atEpochMs;
        radarMeta = newest.meta;
        fallbackFrame = !coreAccepted;
        if (previous != null && previous != newest.payload
                && !bitmaps.contains(previous)
                && !previous.isRecycled()) {
            previous.recycle();
        }
        invalidate();
        return true;
    }

    private static void recycleFrames(
            List<ArgosMapSequenceAssembler.Frame<Bitmap>> frames,
            Bitmap except) {
        for (ArgosMapSequenceAssembler.Frame<Bitmap> frame : frames) {
            if (frame.payload != null && frame.payload != except
                    && !frame.payload.isRecycled()) {
                frame.payload.recycle();
            }
        }
    }

    private void recycleSequenceBitmapsExcept(Bitmap except) {
        if (sequenceBitmaps == null) return;
        for (Bitmap bitmap : sequenceBitmaps) {
            if (bitmap != null && bitmap != except
                    && !bitmap.isRecycled()) {
                bitmap.recycle();
            }
        }
        sequenceBitmaps = null;
    }

    /** Limpa o frame exibido (troca de evento/stop/detach). */
    private void clearRadarFrame() {
        Bitmap previous = radarBitmap;
        radarBitmap = null;
        radarAtEpochMs = 0L;
        radarMeta = null;
        fallbackFrame = false;
        recycleSequenceBitmapsExcept(null);
        if (previous != null && !previous.isRecycled()) {
            previous.recycle();
        }
    }

    void setSqueeze(float value) {
        float next = clamp(value);
        if (next == squeeze) return;
        squeeze = next;
        if (squeeze <= 0f) livingFrameScheduled = false;
        syncTarja();
        invalidate();
    }

    float squeeze() {
        return squeeze;
    }

    void setReveal(float value) {
        float next = clamp(value);
        if (next == reveal) return;
        reveal = next;
        syncTarja();
        invalidate();
    }

    /**
     * Encaixa a tarja oficial na faixa de baixo em largura total,
     * proporção 960xtotalVirtualHeight sem distorcer, deslizando de
     * baixo conforme o grau. Alpha/visibilidade acompanham o grau
     * para entrar/sair
     * junto com o recolhimento do vídeo; o wipe de entrada é do
     * animador de setReveal, e na saída o grau dirige setReveal 1->0.
     */
    private void syncTarja() {
        if (officialTarja == null) return;
        float degree = Math.max(squeeze, reveal);
        officialTarja.setAlpha(degree);
        officialTarja.setVisibility(degree > 0f ? VISIBLE : INVISIBLE);
        if (tarjaExiting && presentation != null) {
            presentation.setReveal(degree);
        }
        requestLayout();
    }

    @Override protected void onLayout(boolean changed, int left, int top,
                                      int right, int bottom) {
        super.onLayout(changed, left, top, right, bottom);
        if (officialTarja == null) return;
        int width = right - left;
        int height = bottom - top;
        float degree = Math.max(squeeze, reveal);
        float virtualHeight = presentation != null
                ? presentation.totalVirtualHeight()
                : ArgosTarjaAdapter.DESIGN_HEIGHT;
        // Largura TOTAL, proporção oficial 960xvirtualHeight: a
        // tarja atravessa a tela por baixo da coluna, com a aba de
        // status e o logo oficial na ponta direita dela — não
        // centrada e cortada sob o vídeo como na beta90. Com mapa
        // (virtualHeight 380), a área do mapa fica ACIMA da tarja,
        // dentro da coluna: quem desliza conforme o grau é a faixa
        // da tarja (126), e a view inteira acompanha mantendo o
        // mapa encostado nela — nunca a view encolhendo a tarja
        // para baixo da tela nem o mapa solto sobre o vídeo (o
        // recorte em L do dispatchDraw garante o resto).
        int tarjaHeight = Math.round(
                width * virtualHeight / ArgosTarjaAdapter.DESIGN_WIDTH);
        int stripHeight = Math.round(width
                * ArgosTarjaAdapter.DESIGN_HEIGHT
                / ArgosTarjaAdapter.DESIGN_WIDTH);
        int stripTop = Math.round(height - stripHeight * degree);
        int tarjaTop = stripTop - (tarjaHeight - stripHeight);
        // Causa raiz das fotos de 2026-12-19 (beta113/114, civil
        // SC/PR no L: coluna viva, faixa e inset pretos): a tarja
        // entra com LayoutParams(0,0), então TODA travessia de
        // measure/layout da raiz (grade recolhendo, tile, hint,
        // WebView) faz o FrameLayout medir a tarja 0x0 e o
        // super.onLayout acima recolocá-la em 0x0 — inclusive o
        // conteúdo MATCH_PARENT dela. O cache de geometria da
        // beta109/110 pulava measure/layout quando nada mudava,
        // então depois da primeira travessia com o L assentado a
        // peça pronta ficava 0x0 para sempre: start rodava, fila
        // avançava, coluna desenhava, tarja e inset não. Cache
        // nenhum pode presumir que o super não mexeu na filha:
        // conferir o tamanho medido e os bounds REAIS a cada
        // onLayout e restaurar na hora. Com a filha já certa são
        // só comparações; remediar só acontece quando a
        // travessia a zerou, que é exatamente quando precisa.
        if (officialTarja.getMeasuredWidth() != width
                || officialTarja.getMeasuredHeight() != tarjaHeight) {
            officialTarja.measure(
                    MeasureSpec.makeMeasureSpec(
                            width, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(
                            tarjaHeight, MeasureSpec.EXACTLY));
        }
        if (officialTarja.getLeft() != 0
                || officialTarja.getTop() != tarjaTop
                || officialTarja.getRight() != width
                || officialTarja.getBottom() != tarjaTop + tarjaHeight) {
            officialTarja.layout(
                    0, tarjaTop, width, tarjaTop + tarjaHeight);
            officialTarja.invalidate();
        }
    }

    /**
     * Recorte da tarja oficial: a filha tem a largura toda e, com
     * inset, altura maior que a faixa — mas só pode pintar onde o
     * inset mora e na faixa de baixo. No L efetivo é a coluna da
     * direita (acima da tarja) + a faixa: sem o recorte, a área do
     * mapa cobriria o vídeo durante o recolhimento (a coluna ainda
     * abrindo) e na saída. Sobreposta com inset (regional/Brasil
     * em overlay, storm, civil rebaixado com radar) é só o
     * retângulo do inset — quadro do L virtuais ancorado em
     * MAP_RIGHT_EDGE, encostado na tarja — + a faixa: o inset
     * aparece acima da tarja sem cobrir o resto do vídeo.
     */
    @Override protected void dispatchDraw(Canvas canvas) {
        if (officialTarja == null || (squeeze <= 0f && reveal <= 0f)) {
            super.dispatchDraw(canvas);
            return;
        }
        float width = getWidth();
        float height = getHeight();
        float scale = videoScale(getWidth(), getHeight());
        float videoRight = width * (1f - (1f - scale) * squeeze);
        float videoBottom = height * (1f - (1f - scale) * squeeze);
        float stripTop = height - stripHeight(width)
                * Math.max(squeeze, reveal);
        // Sem early-return por dirty só na coluna (beta109):
        // pular o dispatchDraw num frame do loop vivo tira a
        // filha do desenho regravado do painel e a tarja some
        // da faixa até o core invalidar de novo. O recorte
        // abaixo já limita o custo; a filha fora do dirty é
        // rejeitada pelo clip sem repintar.
        Path clip = dispatchClip;
        clip.reset();
        if (effectiveSqueeze) {
            dispatchRect.set(videoRight, 0f, width, videoBottom);
            clip.addRect(dispatchRect, Path.Direction.CW);
        } else if (insetShowing()) {
            float unit = width / ArgosTarjaAdapter.DESIGN_WIDTH;
            int reserved = presentation != null
                    && presentation.mapSpace() > 0
                    ? presentation.mapSpace()
                    : ArgosTarjaAdapter.MAP_SPACE;
            float insetRight = ArgosTarjaAdapter.MAP_RIGHT_EDGE * unit;
            float insetLeft = insetRight
                    - ArgosTarjaAdapter.mapFrameWidth(reserved)
                            * unit;
            float insetTop = stripTop
                    - ArgosTarjaAdapter.mapFrameHeight(reserved)
                            * unit;
            dispatchRect.set(insetLeft, insetTop,
                    insetRight, stripTop);
            clip.addRect(dispatchRect, Path.Direction.CW);
        }
        dispatchRect.set(0f, stripTop, width, height);
        clip.addRect(dispatchRect, Path.Direction.CW);
        int save = canvas.save();
        canvas.clipPath(clip);
        super.dispatchDraw(canvas);
        canvas.restoreToCount(save);
    }

    float reveal() {
        return reveal;
    }

    private static float clamp(float value) {
        return Math.max(0f, Math.min(1f, value));
    }

    @Override protected void onDraw(Canvas canvas) {
        if (event == null || (squeeze <= 0f && reveal <= 0f)) return;
        // Auto-cura do start (foto 2026-12-19): L aberto com a
        // peca oficial presente e start nao disparado (post do
        // ACK perdido/atrasado sob carga) desenhava faixa e
        // inset pretos para sempre. O primeiro desenho com o L
        // aberto agenda o start no proximo frame, como o
        // OnPreDraw do overlay do Argos ancora o dele; o start
        // e idempotente, entao o caminho normal nao muda.
        if (presentation != null && !tarjaStarted
                && !tarjaExiting && !tarjaStartPosted
                && Math.max(squeeze, reveal) > 0.05f) {
            tarjaStartPosted = true;
            postOnAnimation(this::startTarjaPresentation);
        }
        float width = getWidth();
        float height = getHeight();
        float scale = videoScale(getWidth(), getHeight());
        float videoRight = width * (1f - (1f - scale) * squeeze);
        float videoBottom = height * (1f - (1f - scale) * squeeze);
        // A tarja ocupa a faixa de baixo em largura total, tanto no
        // L quanto sobreposta: o topo dela segue o maior dos dois
        // graus e, recolhido de vez, encosta no fim do vídeo e da
        // coluna — a coluna para acima da tarja, nunca sobre ela.
        float tarjaTop = height - stripHeight(width)
                * Math.max(squeeze, reveal);

        if (squeeze > 0f) {
            drawSideColumn(canvas, videoRight, 0f, width, videoBottom,
                    Math.round(255f * squeeze));
            maybeScheduleLiving();
        } else if (fallbackFrameShowing()
                || hostPlaceholderShowing()) {
            // Toggle do L desligado (overlay): o frame de
            // chuva/temperatura (ou o placeholder honesto de
            // chuva/temperatura esperando frame sem reserva
            // do core) mora
            // no inset acima da tarja, como o radar storm/civil
            // rebaixado — sem coluna, sem animação ambiente
            // sobre o vídeo.
            int insetAlpha = Math.round(
                    255f * Math.max(squeeze, reveal));
            if (fallbackFrameShowing()) {
                drawFallbackInset(canvas, insetAlpha, width / 960f);
            } else {
                drawHostPlaceholderInset(canvas, insetAlpha,
                        width / 960f);
            }
        }
        if (reveal > 0f || squeeze > 0f) {
            int alpha = Math.round(255f * Math.max(squeeze, reveal));
            if (officialTarja != null) {
                // Fundo preto OLED da faixa; a tarja oficial (filha)
                // desenha em largura total por cima, com o logo dela.
                paint.setShader(null);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(Color.BLACK);
                paint.setAlpha(alpha);
                canvas.drawRect(0f, tarjaTop, width, height, paint);
            } else {
                drawTarja(canvas, 0f, tarjaTop, width, height, alpha);
            }
        }
    }

    /** Rótulo da aba esquerda da reserva/conteúdo do host. */
    private String headline() {
        // Cotação: a faixa só diz COTAÇÕES; os valores moram nos
        // cards da lateral, nunca na tarja.
        if (isMarketEvent(event)) return "COTAÇÕES";
        if (isWeatherEvent(event)) {
            return "TEMPERATURA";
        }
        switch (ArgosTarjaAdapter.route(event)) {
            case ENTRANCE_CIVIL_EXTREME: return "ALERTA EXTREMO";
            case ENTRANCE_CIVIL_SEVERE: return "ALERTA SEVERO";
            case ENTRANCE_RAIN: return "CHUVA";
            case ENTRANCE_MARKET: return "COTAÇÕES";
            case FORECAST: case SUMMARY:
            case INFO:
                // Aba da reserva fiel: o rótulo da abertura
                // oficial do core (RESUMO DIÁRIO/PREVISÃO/
                // CONSULTA POR VOZ/SATÉLITE/COTAÇÕES).
                String info = ArgosTarjaAdapter.infoHeadline(event);
                if (!info.isEmpty()) return info;
                break;
            default: break;
        }
        if (!event.severity.isEmpty()) return event.severity;
        if (!event.category.isEmpty()) return event.category;
        return "ARGOS ORBIS";
    }

    /** Detalhe da reserva/host: campos oficiais quando vierem. */
    private String tarjaDetail() {
        // Cotação: detalhe nenhum na faixa (o detail antigo podia
        // trazer os valores concatenados; eles vão só à lateral).
        if (isMarketEvent(event)) return "";
        // Info genérica: o detalhe real do fio (infoDetail),
        // inteiro na reserva fiel — sem resumir nem inventar.
        if (ArgosTarjaAdapter.route(event)
                == ArgosTarjaAdapter.Route.INFO) {
            return ArgosTarjaAdapter.infoDetail(event);
        }
        if (!event.message.isEmpty()) {
            // Civil: mensagem oficial + área + emissor (o detail da
            // Fase 0 já traz isso concatenado; com os campos novos,
            // montamos dos campos, sem truncar a mensagem no envio —
            // aqui ela é elipsada numa linha, limitação do conteúdo
            // do host até a fábrica civil entrar no core).
            StringBuilder detail = new StringBuilder(event.message);
            if (!event.area.isEmpty()) detail.append(" · ").append(event.area);
            if (!event.issuer.isEmpty()) {
                detail.append(" · ").append(event.issuer);
            }
            return detail.toString();
        }
        if (!event.detail.isEmpty()) return event.detail;
        if (Double.isFinite(event.rainRateMmH)) {
            StringBuilder detail = new StringBuilder(String.format(
                    Locale.ROOT, "%.0f mm/h", event.rainRateMmH));
            if (Double.isFinite(event.rainAmountMm)) {
                detail.append(String.format(Locale.ROOT,
                        " · %.0f mm acumulados", event.rainAmountMm));
            }
            if (!event.stopText.isEmpty()) {
                detail.append(" · ").append(event.stopText);
            }
            return detail.toString();
        }
        return "";
    }

    /**
     * Coluna à direita (só no L). Direção do Helber (2026-12-16,
     * foto do EXTREMO real na beta95): NADA que repita a tarja de
     * baixo — sem "ARGOS ORBIS", sem selo ALERTA EXTREMO/SEVERO,
     * sem AO VIVO/status e sem título; a tarja oficial já mostra
     * tudo isso inteiro. (O selo com o status ao lado ainda
     * truncava o status — "AO VI…" — porque os dois não cabem
     * lado a lado nos ~188 virtuais úteis da coluna.) A lateral
     * só traz o que NÃO está na tarja (a mensagem completa já
     * está nela, então também não repete aqui): lista completa
     * de municípios afetados (a tarja resume com "+3"),
     * instruções de segurança quando existirem, validade,
     * fonte/emissor e a instrução de dispensa — só campos reais
     * do evento, linha sem campo não aparece, nada é inventado.
     * Sem nada além da tarja, a lateral fica mínima (frame do
     * inset ou só a instrução), sem texto repetido.
     *
     * Topo premium da coluna (painel de status weather/civil):
     * placa escura no gradiente do rodapé oficial sobre o preto
     * OLED, acento vermelho-escuro da borda da tarja, filete
     * dourado e "DETALHES" na tipografia de inscrição do Argos
     * (sans-serif-medium espaçada, dourada) — sem repetir
     * título/selo/status da tarja e sem logo inventado. A fonte
     * não abre mais a coluna como bloco "FONTE" solto no topo:
     * vai integrada discretamente ao rodapé/meta, numa linha
     * mute com hairline acima da instrução e espaço reservado,
     * para a atribuição nunca cair fora quando o conteúdo longo
     * rola na janela dele (beta104: nada é cortado).
     *
     * Com inset (mapa oficial da Fase 3 ou radar da rodada 2), o
     * quadro oficial de quadro do L encosta na tarja e a instrução
     * mora logo acima dele, alinhada com ele; o espaço acima da
     * instrução recebe a placa, os mesmos blocos (municípios,
     * instruções, validade) em linhas compactas vivas e o meta
     * da fonte reservado, sem encostar nela.
     * Quem desenha o inset é a filha oficial por cima deste
     * fundo. Antes do frame de radar, o quadro é o placeholder
     * do core. Exceções da mesma direção (2026-12-16): cotação
     * troca os blocos pelos cards de mercado (a tarja só diz
     * COTAÇÕES) e chuva/temperatura ganham animação ambiente
     * contida nesta coluna, atrás do conteúdo e acima do inset.
     */
    private void drawSideColumn(Canvas canvas, float left, float top, float right,
                                float bottom, int alpha) {
        float unit = getWidth() / 960f;
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.BLACK);
        paint.setAlpha(alpha);
        canvas.drawRect(left, top, right, bottom, paint);
        // Borda esquerda no vermelho-escuro oficial da tarja
        // (3 virtuais, como o filete do corpo dela), para a
        // coluna e a faixa se encontrarem na mesma cor.
        paint.setColor(RED_DARK);
        paint.setAlpha(alpha);
        canvas.drawRect(left, top, left + 3f * unit, bottom, paint);

        // Com inset, o respiro é 12: conteúdo/instrução alinham
        // com o quadro oficial de 200 (748..948 no canvas virtual).
        float pad = (insetShowing() ? 3f : 18f) * unit;
        float x = left + pad;
        float maxWidth = right - x - (insetShowing() ? 12f : 18f) * unit;
        if (maxWidth < 40f * unit) return; // recolhendo: sem texto espremido

        float y = top + 24f * unit;
        float instructionTop;
        float instructionBottom;
        float contentBottom;
        // Chuva ocupa a coluna INTEIRA do L (beta97), atrás do
        // conteúdo e atrás do inset — quem desenha o inset
        // (core, reserva do host ou placeholder) pinta depois e
        // cobre as gotas atrás dele, sem gota sobre o mapa/meta.
        // Temperatura não tem animação ambiente (sem "tripas").
        float ambientBottom = bottom;
        boolean seismic = isSeismicEvent(event);
        if (insetShowing()) {
            // Espaço do frame/mapa reservado e intocado: conteúdo
            // e instrução param acima do quadro (limite =
            // mapInstructionTop - 12), nenhum texto da coluna é
            // desenhado por cima do inset, e a meta honesta da
            // imagem (fonte/hora, desenhada pelo core dentro do
            // quadro) permanece visível — ela não está na tarja.
            float stripTop = getHeight() - stripHeight(getWidth())
                    * Math.max(squeeze, reveal);
            // mapSpace real da apresentação: sísmico no L
            // reserva 264 (quadro maior), o resto 176 — o
            // conteúdo para acima do quadro que o core desenha.
            int reserved = presentation != null
                    && presentation.mapSpace() > 0
                    ? presentation.mapSpace()
                    : ArgosTarjaAdapter.lMapSpaceFor(getWidth(), getHeight());
            float mapTop = stripTop - reserved * unit;
            instructionBottom = mapTop - 10f * unit;
            instructionTop = instructionBottom;
            // Sísmico não tem instrução de dispensa nem meta
            // separado (fonte+barra do slot são o rodapé dele):
            // reclama o respiro legado e encosta no mapa, sem
            // faixa morta entre as linhas e o quadro.
            // Beta163 (foto radar PR 17:56): nao ha instrucao
            // desenhada na lateral; reservar 22u acima do inset
            // estrangulava a area premium e a validade ancorada
            // no pe caia sobre a placa DETALHES/no topo cortada.
            // Conteudo vai ate 8u do quadro, com layout adaptativo
            // abaixo garantindo zero sobreposicao.
            contentBottom = mapTop - 8f * unit;
        } else {
            // Sem instrução de dispensa na lateral (Helber): o
            // conteúdo usa a coluna até o rodapé/meta.
            instructionTop = bottom - 16f * unit;
            instructionBottom = instructionTop;
            contentBottom = instructionTop;
        }

        // Painel de status com conteúdo próprio ganha a placa de
        // topo e, havendo fonte real, o meta reservado no
        // rodapé: o limite do conteúdo encolhe para a atribuição
        // nunca ser o que cai fora no corte (antes ela abria a
        // coluna por isso; agora o rodapé reserva o lugar dela).
        boolean statusPanel = !event.market.present
                && usesVisibleLStatusPanel(event)
                && cachedVisibleColumnContent();
        String sourceMeta = statusPanel && !seismic && !insetShowing()
                ? cachedSourceMetaLine() : "";
        if (!sourceMeta.isEmpty()) {
            // Fonte longa quebra em 2 linhas: reserva o espaço.
            contentBottom -= (sourceMeta.length() > 34
                    ? 40f : 26f) * unit;
        }

        // TESTE Alberta: zona reservada no topo da lateral,
        // acima dos detalhes e acima do mapa (mapa intocado,
        // ela inteira sem tampar). Cotacao fica sem ela (cards).
        float albertaZone = albertaTestEnabled && !event.market.present
                ? AlbertaTvTest.zoneHeightUnits(
                        (contentBottom - top) / unit, insetShowing())
                        * unit
                : 0f;
        // Previsao (ordem 2026-12-29 23:53): tirar tudo da
        // lateral e deixar so a Alberta maior fazendo algo.
        // Sem DETALHES/hora a hora/validade/fonte na lateral;
        // hora a hora pagina na tarja principal e validade+
        // fonte vao no ticker (core 1.0.270), nada cai. Ela
        // ocupa a coluna inteira acima do rodape, inteira,
        // voo/flutuacao/boca do teste. Teste desligado volta
        // a lateral de detalhes de antes.
        boolean forecastAlbertaOnly = albertaZone > 0f
                && !forecastHours().isEmpty() && !insetShowing();
        if (forecastAlbertaOnly) {
            // Devolve a reserva da fonte: ela mora no ticker.
            if (!sourceMeta.isEmpty()) {
                contentBottom += (sourceMeta.length() > 34
                        ? 40f : 26f) * unit;
            }
            albertaZone = contentBottom - top;
        }
        float contentTop = top + albertaZone;
        // Chuva: gotas só dentro da coluna (clip no retângulo
        // dela, coluna inteira), atrás do conteúdo — nunca
        // sobre o vídeo nem em tela toda. Temperatura: nada.
        drawAmbient(canvas, left, top, right, ambientBottom,
                alpha, unit);
        // Fases do L vivo deste frame; reduced motion congela
        // cada peça na pose completa (ver LivingColumn).
        long elapsedMs = livingElapsedMs();
        if (forecastAlbertaOnly) {
            // So a Alberta maior na lateral da previsao.
        } else if (event.market.present) {
            // Cotação: a lateral é o painel estilo CNN Money;
            // os blocos genéricos (fonte/validade) não entram —
            // fonte/horário do mercado vão no rodapé dos cards.
            drawMarketCards(canvas, x, y, maxWidth, unit, alpha,
                    contentBottom, elapsedMs);
        } else if (insetShowing()) {
            if (seismic) {
                drawSeismicSlotFooter(canvas, x, contentBottom - 18f * unit, maxWidth, unit, alpha, elapsedMs, false);
            } else if (statusPanel) {
                // Padrao premium em TODA tarja com inset (CGE,
                // civil, chuva, temperatura, storm, satelite):
                // placa DETALHES + cards do conteudo real acima
                // do mapa, validade honesta no pe da area --
                // nunca lateral vazia so com validade.
                float availUnits = (contentBottom - contentTop) / unit;
                long tightValidUntil = columnValidUntil(event);
                if (availUnits < 90f && tightValidUntil > 0) {
                    // Inset grande (radar): placa unica premium
                    // DETALHES + validade inteira acima do quadro.
                    float plateTop = contentTop + 6f * unit;
                    float plateHeight = Math.max(30f,
                            availUnits - 12f);
                    drawHeaderValidityPlate(canvas, x, plateTop,
                            maxWidth, plateHeight, unit, alpha,
                            elapsedMs, tightValidUntil);
                } else {
                float[] layout = insetColumnLayout(availUnits);
                float headerTop = contentTop + layout[0] * unit;
                float finalMaxWidth = getWidth()
                        * (1f - videoScale(getWidth(), getHeight()))
                        - pad * 2f;
                drawColumnHeader(canvas, x, headerTop, maxWidth,
                        unit, alpha, elapsedMs, layout[1]);
                drawColumnContent(canvas, x,
                        contentTop + layout[2] * unit,
                        maxWidth, finalMaxWidth, unit, alpha,
                        contentBottom, elapsedMs);
                }
            } else {
                long validUntil = columnValidUntil(event);
                if (validUntil > 0) {
                    float avail = (contentBottom - top) / unit;
                    drawValidityBlockFitted(canvas, x,
                            contentTop + 6f * unit, maxWidth, unit, alpha,
                            validUntil, elapsedMs,
                            Math.max(14f, avail - 12f));
                }
            }
        } else if (statusPanel) {
            // Painel de status da lateral (toda categoria não-
            // mercado, sob a placa DETALHES; fonte só no
            // rodapé/meta). A quebra
            // de linhas usa a largura FINAL da coluna (squeeze
            // 1): estável durante o recolhimento, cache válido
            // o evento inteiro, sem realocar por frame.
            // Sísmico encosta a placa no topo (4) para as
            // linhas+barra preencherem até o mapa maior sem
            // preto morto; weather/civil mantêm o respiro de
            // sempre (12).
            float headerTop = contentTop + (seismic ? 4f : 12f) * unit;
            float finalMaxWidth = getWidth()
                    * (1f - videoScale(getWidth(), getHeight()))
                    - pad * 2f;
            drawColumnHeader(canvas, x, headerTop, maxWidth,
                    unit, alpha, elapsedMs);
            if (seismic) {
                drawSeismicColumn(canvas, x,
                        headerTop + 34f * unit, maxWidth, unit,
                        alpha, contentBottom, elapsedMs);
            } else {
                drawColumnContent(canvas, x,
                        headerTop + 42f * unit,
                        maxWidth, finalMaxWidth, unit, alpha,
                        contentBottom, elapsedMs);
            }
            if (!sourceMeta.isEmpty()) {
                drawSourceMeta(canvas, sourceMeta, x,
                        instructionTop, maxWidth, unit, alpha,
                        elapsedMs);
            }
        }
        // Sem conteúdo próprio real (hasVisibleColumnContent
        // falso): sem placa prometendo detalhe que não existe;
        // a coluna fica só com frame/animação, se houver.
        if (albertaZone > 0f) {
            AlbertaTvTestDraw.draw(canvas, left, top, right,
                    top + albertaZone, alpha, elapsedMs,
                    event.durationMs, unit);
        }
        if (fallbackFrameShowing() || hostPlaceholderShowing()) {
            // Frame de chuva/temperatura no inset de reserva do
            // host (sem apresentação ou core sem reserva, beta97)
            // ou placeholder honesto esperando frame:
            // mesmo retângulo de inset, recortado à coluna para
            // não pintar sobre o vídeo durante o recolhimento,
            // por cima das gotas de fundo e sem cobrir a meta.
            int save = canvas.save();
            canvas.clipRect(left, top, right, bottom);
            if (fallbackFrameShowing()) {
                drawFallbackInset(canvas, alpha, unit);
            } else {
                drawHostPlaceholderInset(canvas, alpha, unit);
            }
            canvas.restoreToCount(save);
        }
    }

    /** Linhas sísmicas em cache por evento (zero alocação/frame). */
    private List<SeismicRow> seismicRows() {
        if (seismicRowsEvent != event) {
            seismicRowsEvent = event;
            seismicRowsCache = seismicColumnRows(event);
        }
        return seismicRowsCache;
    }

    /**
     * Lateral sísmica cheia e premium (beta107): placa
     * DETALHES viva + linhas de informação real em cards de
     * vidro azul-noite (o mesmo vidro dos cards de cotação)
     * preenchendo todo o espaço acima do mapa maior — sem
     * preto morto, sem repetir magnitude/título/selo/AO VIVO
     * da tarja pronta. Tudo vivo e contínuo enquanto na tela:
     * entrada com stagger linha a linha, brilho dourado
     * viajando defasado por card, destaque viajando de linha
     * em linha, ícone animado por linha (ondas da intensidade,
     * chevrons descendo na profundidade, mira girando nas
     * coordenadas, relógio andando, bandeira ondulando),
     * profundidade contando até o real e, no rodapé, fonte +
     * tempo restante real + barra do slot esvaziando no
     * durationMs inteiro ancorado no ACK_SHOWING. Sem mapa
     * (sem dado real de epicentro), as linhas esticam e
     * preenchem a coluna inteira. Reduced motion congela na
     * pose completa (linhas inteiras, valor real, ícones
     * parados, barra na fração real sem shimmer).
     */
    private void drawSeismicColumn(Canvas canvas, float x, float y,
                                   float maxWidth, float unit,
                                   int alpha, float limitY,
                                   long elapsedMs) {
        List<SeismicRow> rows = seismicRows();
        float footerHeight = 18f * unit;
        float rowsBottom = limitY - footerHeight;
        if (!rows.isEmpty() && rowsBottom > y) {
            // Resumos reais que não cabem inteiros junto das
            // linhas curtas viram segunda página viva com
            // crossfade (tempo de leitura pelo texto real) —
            // nunca texto espremido/truncado. Reduced motion
            // congela na página dos resumos (o dado novo; o
            // resto mora na tarja pronta).
            float availUnits = (rowsBottom - y) / unit;
            int pagesKey = Math.round(availUnits * 2f);
            if (seismicPagesCache == null
                    || seismicPagesKey != pagesKey) {
                seismicPagesKey = pagesKey;
                seismicPagesCache = seismicPages(rows, availUnits);
                float pageAvail = availUnits;
                if (seismicPagesCache.size() > 1) {
                    // Fileira dos pontos sai da altura das linhas.
                    pageAvail = availUnits - 7f;
                    seismicPagesCache = seismicPages(rows,
                            pageAvail);
                }
                seismicHeightsCache = new ArrayList<>();
                for (List<SeismicRow> page : seismicPagesCache) {
                    seismicHeightsCache.add(
                            seismicRowHeights(page, pageAvail));
                }
            }
            List<List<SeismicRow>> pages = seismicPagesCache;
            boolean paged = pages.size() > 1;
            if (paged) {
                rowsBottom -= 7f * unit;
                availUnits = (rowsBottom - y) / unit;
            }
            int pageIndex = 0;
            float fade = 0f;
            if (paged) {
                if (motionEnabled) {
                    float[] at = seismicPageAt(elapsedMs, pages);
                    pageIndex = (int) at[0];
                    fade = at[1];
                } else {
                    pageIndex = pages.size() - 1;
                }
            }
            long pageElapsed = motionEnabled
                    ? seismicPageElapsedMs(elapsedMs, pages) : 0L;
            drawSeismicPage(canvas, pages.get(pageIndex),
                    seismicHeightsCache.get(pageIndex), x, y,
                    maxWidth, unit,
                    Math.round(alpha * (1f - fade)), elapsedMs,
                    pageElapsed);
            if (paged && fade > 0f) {
                int next = (pageIndex + 1) % pages.size();
                // Página entrando: rolante pausado no topo.
                drawSeismicPage(canvas, pages.get(next),
                        seismicHeightsCache.get(next), x, y,
                        maxWidth, unit,
                        Math.round(alpha * fade), elapsedMs, 0L);
            }
            if (paged) {
                drawSeismicPageDots(canvas, x, rowsBottom,
                        maxWidth, unit, alpha, pages.size(),
                        fade > 0.5f
                                ? (pageIndex + 1) % pages.size()
                                : pageIndex, elapsedMs);
            }
        }
        drawSeismicSlotFooter(canvas, x, limitY - footerHeight,
                maxWidth, unit, alpha, elapsedMs);
    }

    /** Uma página de cards preenchendo a altura disponível. */
    private void drawSeismicPage(Canvas canvas,
                                 List<SeismicRow> page,
                                 float[] heights,
                                 float x, float y, float maxWidth,
                                 float unit,
                                 int alpha, long elapsedMs,
                                 long pageElapsedMs) {
        if (alpha <= 0 || page.isEmpty()) return;
        float gap = (page.size() > 5 ? 2f : 3f) * unit;
        int active = motionEnabled
                ? LivingColumn.instructionHighlight(
                        elapsedMs, page.size()) : -1;
        float rowY = y;
        for (int i = 0; i < page.size(); i++) {
            float rowHeight = heights[i] * unit;
            drawSeismicRow(canvas, page.get(i), i, i == active,
                    x, rowY, maxWidth, rowHeight, unit, alpha,
                    elapsedMs, pageElapsedMs);
            rowY += rowHeight + gap;
        }
    }

    /** Pontos da paginação viva, o ativo dourado pulsando. */
    private void drawSeismicPageDots(Canvas canvas, float x,
                                     float top, float maxWidth,
                                     float unit, int alpha,
                                     int pageCount, int activePage,
                                     long elapsedMs) {
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        float cy = top + 3.5f * unit;
        float startX = x + maxWidth / 2f
                - (pageCount - 1) * 5f * unit;
        for (int i = 0; i < pageCount; i++) {
            boolean active = i == activePage;
            float pulse = motionEnabled && active
                    ? LivingColumn.tipPulse(elapsedMs) : 1f;
            paint.setColor(active ? GOLD : MUTE);
            paint.setAlpha(Math.round(alpha
                    * (active ? 0.95f : 0.45f)));
            canvas.drawCircle(startX + i * 10f * unit, cy,
                    (active ? 2.2f * pulse / 1.45f : 1.6f) * unit,
                    paint);
        }
    }

    /** Uma linha premium da lateral sísmica (card de vidro vivo). */
    private void drawSeismicRow(Canvas canvas, SeismicRow row,
                                int index, boolean active,
                                float x, float y, float width,
                                float height, float unit, int alpha,
                                long elapsedMs, long pageElapsedMs) {
        float progress = motionEnabled
                ? LivingColumn.sparkProgress(elapsedMs, index) : 1f;
        int rowAlpha = Math.round(alpha * progress);
        if (rowAlpha <= 0) return;
        float slide = (1f - progress) * 10f * unit;
        float cardX = x + slide;
        float radius = Math.min(8f * unit, height * 0.32f);
        // Vidro azul-noite em faixas, recortado ao card.
        highlightRect.set(cardX, y, cardX + width, y + height);
        shinePath.reset();
        shinePath.addRoundRect(highlightRect, radius, radius,
                Path.Direction.CW);
        int save = canvas.save();
        canvas.clipPath(shinePath);
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        int bands = PerfTier.glassBands(10, modestDevice);
        for (int band = 0; band < bands; band++) {
            float t = band / (float) (bands - 1);
            paint.setColor(t < 0.5f
                    ? lerpColor(CARD_GLASS_TOP, CARD_GLASS_MID,
                            t * 2f)
                    : lerpColor(CARD_GLASS_MID, CARD_GLASS_BOTTOM,
                            (t - 0.5f) * 2f));
            paint.setAlpha(rowAlpha);
            canvas.drawRect(cardX, y + height * band / bands,
                    cardX + width,
                    y + height * (band + 1) / bands + 1f, paint);
        }
        if (motionEnabled) {
            float phase = LivingColumn.phase(
                    elapsedMs + index * 830L,
                    LivingColumn.SHINE_LOOP_MS);
            drawShineBand(canvas, cardX, y, width, height, unit,
                    rowAlpha, phase, active ? 0.22f : 0.14f);
        }
        canvas.restoreToCount(save);
        // Borda do vidro; a linha em destaque viajando ganha fio
        // dourado respirando e acento vermelho oficial à
        // esquerda — vida contínua sem strobe.
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1f * unit);
        paint.setColor(CARD_BORDER);
        paint.setAlpha(rowAlpha);
        canvas.drawRoundRect(cardX, y, cardX + width, y + height,
                radius, radius, paint);
        float pulse = motionEnabled
                ? LivingColumn.instructionPulse(elapsedMs) : 0.5f;
        paint.setColor(GOLD);
        paint.setAlpha(Math.round(rowAlpha
                * (active ? 0.55f + 0.45f * pulse : 0.30f)));
        float inset = 1.4f * unit;
        canvas.drawRoundRect(cardX + inset, y + inset,
                cardX + width - inset, y + height - inset,
                Math.max(1f, radius - inset),
                Math.max(1f, radius - inset), paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(active ? RED_LIGHT : RED_DARK);
        paint.setAlpha(rowAlpha);
        float accentWidth = (active ? 3.4f : 2.4f) * unit;
        canvas.drawRect(cardX, y + height * 0.22f,
                cardX + accentWidth, y + height * 0.78f, paint);

        if (row.wrapped) {
            drawWrappedSeismicRow(canvas, row, index, cardX, y,
                    width, height, unit, rowAlpha, pageElapsedMs);
            return;
        }
        float heightUnits = height / unit;
        float scale = Math.max(0.82f,
                Math.min(1.65f, heightUnits / 16f));
        // Ícone/respiro não crescem sem teto com a altura: cada
        // unidade a mais aqui é largura roubada do valor (sobra
        // altura, falta largura — o defeito das fotos).
        float iconScale = Math.min(scale, 1.3f);
        float iconCx = cardX + 16f * unit * iconScale;
        float iconR = Math.min(height * 0.34f,
                8.5f * unit * iconScale);
        drawSeismicIcon(canvas, row.icon, iconCx, y + height / 2f,
                iconR, unit, rowAlpha, elapsedMs, index);
        float textX = cardX + 30f * unit * iconScale;
        float textRight = cardX + width - 8f * unit;
        String value = row.value;
        if (motionEnabled && row.icon == SeismicIcon.DEPTH) {
            // Número vivo contando até o real, formato intacto.
            value = LivingColumn.countValue(value,
                    LivingColumn.countProgress(elapsedMs, index));
        }
        int valueColor = row.icon == SeismicIcon.MMI
                ? GOLD_LIGHT : Color.WHITE;
        // Plano de texto medido de verdade (cache por geometria/
        // valor): rótulo pelo tamanho real, valor com o resto da
        // largura, piso de fonte absoluto, quebra no "·" em duas
        // linhas quando aperta — nada de reserva fixa de 48% nem
        // piso que cresce com a altura cortando com "…".
        float availUnits = (textRight - textX) / unit;
        if (row.textPlan == null
                || Math.abs(row.textPlanWidthUnits - availUnits)
                        > 0.5f
                || Math.abs(row.textPlanHeightUnits - heightUnits)
                        > 0.5f
                || !value.equals(row.textPlanValue)) {
            row.textPlanWidthUnits = availUnits;
            row.textPlanHeightUnits = heightUnits;
            row.textPlanValue = value;
            final float measureUnit = unit;
            row.textPlan = planSeismicText(row.label, value,
                    availUnits, heightUnits, 8.8f * scale,
                    (row.icon == SeismicIcon.MMI ? 16f : 13.5f)
                            * scale,
                    (text, sizeUnits, label) -> {
                        paint.setTypeface(label ? LABEL_TYPEFACE
                                : VALUE_TYPEFACE);
                        paint.setLetterSpacing(label ? 0.08f : 0f);
                        paint.setTextSize(sizeUnits * measureUnit);
                        return paint.measureText(text) / measureUnit;
                    });
        }
        SeismicTextPlan plan = row.textPlan;
        if (plan.ellipsized) {
            warnEllipsis(row.label + ": " + value);
        }
        float labelSize = plan.labelSizeUnits * unit;
        float valueSize = plan.valueSizeUnits * unit;
        float centerY = y + height / 2f;
        switch (plan.layout) {
            case SIDE:
                drawSeismicLabelAt(canvas, row.label, textX,
                        centerY + labelSize * 0.35f, labelSize,
                        rowAlpha);
                drawSeismicValueLine(canvas, plan.valueLines[0],
                        textX + (plan.labelWidthUnits + 6f) * unit,
                        textRight,
                        centerY + valueSize * 0.35f, valueSize,
                        valueColor, rowAlpha, true);
                break;
            case SIDE_TWO_LINE: {
                drawSeismicLabelAt(canvas, row.label, textX,
                        centerY + labelSize * 0.35f, labelSize,
                        rowAlpha);
                float lineHeight = valueSize * 1.18f;
                for (int line = 0;
                        line < plan.valueLines.length; line++) {
                    drawSeismicValueLine(canvas,
                            plan.valueLines[line],
                            textX + (plan.labelWidthUnits + 6f)
                                    * unit,
                            textRight, centerY - lineHeight / 2f
                                    + valueSize * 0.35f
                                    + line * lineHeight,
                            valueSize, valueColor, rowAlpha, true);
                }
                break;
            }
            case STACKED:
            case STACKED_TWO_LINE: {
                // Rótulo em cima, valor embaixo com a largura
                // inteira (card alto de sempre; socorro do valor
                // longo sem "·" no card curto).
                float blockHeight = labelSize * 1.05f
                        + plan.valueLines.length * valueSize
                                * 1.18f;
                float labelBaseline = y
                        + Math.max(0f, (height - blockHeight) / 2f)
                        + labelSize * 0.9f;
                drawSeismicLabelAt(canvas, row.label, textX,
                        labelBaseline, labelSize, rowAlpha);
                float lineHeight = valueSize * 1.18f;
                for (int line = 0;
                        line < plan.valueLines.length; line++) {
                    drawSeismicValueLine(canvas,
                            plan.valueLines[line], textX, textRight,
                            labelBaseline + labelSize * 0.55f
                                    + valueSize * 0.95f
                                    + line * lineHeight,
                            valueSize, valueColor, rowAlpha, false);
                }
                break;
            }
        }
    }

    /**
     * Card de resumo real (população/cidades/percepção):
     * rótulo dourado no topo e o texto da fonte INTEIRO
     * quebrado por palavra, fonte ajustada ao card (maior
     * que cabe) — nunca elipse. Se mesmo na fonte mínima o
     * texto passar do card, rola devagar em loop com pausa
     * (o mesmo rolante dos municípios), inteiro alcançável.
     * Quebra em cache por largura/altura do card.
     */
    private void drawWrappedSeismicRow(Canvas canvas,
                                       SeismicRow row, int index,
                                       float cardX, float y,
                                       float width, float height,
                                       float unit, int alpha,
                                       long pageElapsedMs) {
        // Geometria travada em WrappedGeometry: título, respiro
        // e primeira linha inteira abaixo dele em qualquer
        // altura de card (curto ou paginado).
        if (row.wrappedGeo == null
                || Math.abs(row.wrappedGeoHeight - height / unit)
                        > 0.5f) {
            row.wrappedGeoHeight = height / unit;
            row.wrappedGeo = new WrappedGeometry(height / unit);
        }
        WrappedGeometry geo = row.wrappedGeo;
        float scale = geo.scale;
        float iconCx = cardX + 16f * unit * scale;
        float iconR = Math.min(8.5f * unit * scale,
                height * 0.30f);
        drawSeismicIcon(canvas, row.icon, iconCx,
                y + 10f * unit * scale, iconR, unit, alpha,
                pageElapsedMs, index);
        float textX = cardX + 30f * unit * scale;
        float textRight = cardX + width - 8f * unit;
        drawSeismicLabel(canvas, row.label, textX,
                y + geo.labelBaseline * unit, textRight - textX,
                unit, alpha, scale);
        float textTop = y + geo.textTop * unit;
        float textArea = geo.textArea * unit;
        float textWidth = textRight - textX;
        long key = ((long) Math.round(textWidth) << 32)
                | Math.round(textArea);
        if (row.wrappedLines == null || row.wrappedKey != key) {
            row.wrappedKey = key;
            float size = 11.5f * unit;
            List<String> lines = wrapLines(row.value, textWidth,
                    size);
            // Encolhe até caber inteiro (piso 6,8u) antes de
            // rolar: rolante só p/ resumo que nem no piso cabe.
            while (size > 6.8f * unit
                    && WrappedGeometry.blockHeight(
                            size / unit, lines.size()) * unit
                            > textArea) {
                size -= 0.35f * unit;
                lines = wrapLines(row.value, textWidth, size);
            }
            row.wrappedLines = lines;
            row.wrappedTextSize = size;
        }
        float size = row.wrappedTextSize;
        float lineHeight = size * 1.22f;
        float overflow = WrappedGeometry.blockHeight(
                size / unit, row.wrappedLines.size()) * unit
                - textArea;
        float scroll = motionEnabled && overflow > 0f
                ? LivingColumn.scrollOffset(pageElapsedMs,
                        overflow / unit) * unit
                : 0f;
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setTypeface(Typeface.create("sans-serif",
                Typeface.NORMAL));
        paint.setLetterSpacing(0f);
        paint.setTextSize(size);
        paint.setColor(Color.WHITE);
        paint.setAlpha(alpha);
        paint.setTextAlign(Paint.Align.LEFT);
        int save = canvas.save();
        canvas.clipRect(textX, y + geo.clipTop * unit, textRight,
                y + height - 2.5f * unit);
        for (int i = 0; i < row.wrappedLines.size(); i++) {
            float baseline = y
                    + geo.firstBaseline(size / unit) * unit
                    + i * lineHeight - scroll;
            if (baseline < textTop - lineHeight
                    || baseline > y + height + lineHeight) {
                continue;
            }
            canvas.drawText(row.wrappedLines.get(i), textX,
                    baseline, paint);
        }
        canvas.restoreToCount(save);
    }

    /** Rótulo dourado espaçado da linha sísmica. */
    private void drawSeismicLabel(Canvas canvas, String label,
                                  float x, float baseline,
                                  float maxWidth, float unit,
                                  int alpha, float scale) {
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setTypeface(Typeface.create("sans-serif-medium",
                Typeface.NORMAL));
        // Auto-ajuste: rótulo inteiro sempre (nada truncado),
        // fonte encolhe só o necessário para caber na linha.
        float size = 8.8f * unit * scale;
        paint.setLetterSpacing(0.08f);
        paint.setTextSize(size);
        while (size > 6.5f * unit
                && paint.measureText(label) > maxWidth) {
            size -= 0.4f * unit;
            paint.setTextSize(size);
        }
        paint.setColor(GOLD);
        paint.setAlpha(alpha);
        paint.setTextAlign(Paint.Align.LEFT);
        canvas.drawText(label, x, baseline, paint);
        paint.setLetterSpacing(0f);
    }

    /** Rótulo dourado no tamanho já planejado/medido do card. */
    private void drawSeismicLabelAt(Canvas canvas, String label,
                                    float x, float baseline,
                                    float size, int alpha) {
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setTypeface(LABEL_TYPEFACE);
        paint.setLetterSpacing(0.08f);
        paint.setTextSize(size);
        paint.setColor(GOLD);
        paint.setAlpha(alpha);
        paint.setTextAlign(Paint.Align.LEFT);
        canvas.drawText(label, x, baseline, paint);
        paint.setLetterSpacing(0f);
    }

    /**
     * Uma linha do valor no tamanho do plano (já encolhido/
     * quebrado/empilhado para caber inteiro). Elipse aqui só
     * se o plano sinalizou último recurso — e avisada.
     */
    private void drawSeismicValueLine(Canvas canvas, String value,
                                      float left, float right,
                                      float baseline, float size,
                                      int color, int alpha,
                                      boolean alignRight) {
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setTypeface(VALUE_TYPEFACE);
        paint.setLetterSpacing(0f);
        paint.setTextSize(size);
        paint.setColor(color);
        paint.setAlpha(alpha);
        paint.setTextAlign(Paint.Align.LEFT);
        float maxWidth = right - left;
        String shown = value;
        if (paint.measureText(shown) > maxWidth) {
            warnEllipsis(value);
            while (shown.length() > 1
                    && paint.measureText(shown + "…") > maxWidth) {
                shown = shown.substring(0, shown.length() - 1);
            }
            shown = shown + "…";
        }
        float drawX = alignRight
                ? right - paint.measureText(shown) : left;
        canvas.drawText(shown, drawX, baseline, paint);
    }

    /**
     * Ícone vivo da linha sísmica: desenho vetorial dourado/
     * vermelho oficial, animado continuamente (defasado por
     * linha), contido e sem strobe. Reduced motion: pose
     * completa parada. Nunca um logo inventado — são glifos
     * do dado (ondas, profundidade, mira, relógio, bandeira).
     */
    private void drawSeismicIcon(Canvas canvas, SeismicIcon icon,
                                 float cx, float cy, float r,
                                 float unit, int alpha,
                                 long elapsedMs, int index) {
        long t = motionEnabled
                ? elapsedMs + index * 370L : 900L;
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1f, 1.4f * unit));
        paint.setStrokeCap(Paint.Cap.ROUND);
        switch (icon) {
            case MMI: {
                // Ondas sísmicas expandindo do epicentro.
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(RED_LIGHT);
                paint.setAlpha(alpha);
                canvas.drawCircle(cx, cy,
                        r * 0.22f * LivingColumn.tipPulse(t)
                                / 1.45f, paint);
                paint.setStyle(Paint.Style.STROKE);
                for (int wave = 0; wave < 2; wave++) {
                    float phase = LivingColumn.phase(
                            t + wave * 800L, 1_600L);
                    float waveR = r * (0.35f + 0.65f * phase);
                    paint.setColor(GOLD_LIGHT);
                    paint.setAlpha(Math.round(alpha
                            * (1f - phase) * 0.95f));
                    pillRect.set(cx - waveR, cy - waveR,
                            cx + waveR, cy + waveR);
                    canvas.drawArc(pillRect, -55f, 110f, false,
                            paint);
                    canvas.drawArc(pillRect, 125f, 110f, false,
                            paint);
                }
                break;
            }
            case DEPTH: {
                // Chevrons descendo em loop (profundidade).
                paint.setColor(GOLD_LIGHT);
                for (int chevron = 0; chevron < 2; chevron++) {
                    float phase = LivingColumn.phase(
                            t + chevron * 800L, 1_600L);
                    float chevronY = cy - r * 0.75f
                            + phase * r * 1.1f;
                    paint.setAlpha(Math.round(alpha
                            * (0.35f + 0.65f
                                    * LivingColumn.shineAlpha(
                                            phase))));
                    shinePath.reset();
                    shinePath.moveTo(cx - r * 0.62f, chevronY);
                    shinePath.lineTo(cx, chevronY + r * 0.45f);
                    shinePath.lineTo(cx + r * 0.62f, chevronY);
                    canvas.drawPath(shinePath, paint);
                }
                break;
            }
            case COORDS: {
                // Mira girando devagar sobre o epicentro.
                paint.setColor(GOLD);
                paint.setAlpha(alpha);
                canvas.drawCircle(cx, cy, r * 0.62f, paint);
                double angle = Math.toRadians(
                        (t / 24L) % 360L);
                for (int tick = 0; tick < 4; tick++) {
                    double a = angle + tick * Math.PI / 2.0;
                    float cos = (float) Math.cos(a);
                    float sin = (float) Math.sin(a);
                    canvas.drawLine(
                            cx + cos * r * 0.72f,
                            cy + sin * r * 0.72f,
                            cx + cos * r, cy + sin * r, paint);
                }
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(RED_LIGHT);
                canvas.drawCircle(cx, cy, r * 0.18f, paint);
                break;
            }
            case TIME: {
                // Relógio andando (ponteiros em loop contínuo).
                paint.setColor(GOLD);
                paint.setAlpha(alpha);
                canvas.drawCircle(cx, cy, r * 0.85f, paint);
                double minute = Math.toRadians(
                        (t / 33L) % 360L - 90L);
                double hour = Math.toRadians(
                        (t / 396L) % 360L - 90L);
                paint.setColor(GOLD_LIGHT);
                canvas.drawLine(cx, cy,
                        cx + (float) Math.cos(minute) * r * 0.66f,
                        cy + (float) Math.sin(minute) * r * 0.66f,
                        paint);
                canvas.drawLine(cx, cy,
                        cx + (float) Math.cos(hour) * r * 0.42f,
                        cy + (float) Math.sin(hour) * r * 0.42f,
                        paint);
                break;
            }
            case PLACE: {
                // Bandeira ondulando no mastro (glifo genérico;
                // a bandeira do país vai no valor, ao lado do
                // nome — cores de país nenhum são inventadas).
                float wave = (float) Math.sin(
                        LivingColumn.phase(t, 1_800L)
                                * 2.0 * Math.PI) * r * 0.14f;
                paint.setColor(GOLD);
                paint.setAlpha(alpha);
                canvas.drawLine(cx - r * 0.55f, cy - r * 0.85f,
                        cx - r * 0.55f, cy + r * 0.85f, paint);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(RED_DARK);
                shinePath.reset();
                shinePath.moveTo(cx - r * 0.55f, cy - r * 0.85f);
                shinePath.quadTo(cx, cy - r * 0.85f + wave,
                        cx + r * 0.75f, cy - r * 0.62f + wave);
                shinePath.lineTo(cx + r * 0.75f,
                        cy - r * 0.05f + wave);
                shinePath.quadTo(cx, cy - r * 0.28f + wave,
                        cx - r * 0.55f, cy - r * 0.28f);
                shinePath.close();
                canvas.drawPath(shinePath, paint);
                paint.setStyle(Paint.Style.STROKE);
                paint.setColor(GOLD);
                canvas.drawPath(shinePath, paint);
                break;
            }
            case AREA: {
                // Pin da área monitorada pulsando.
                float pinR = r * 0.55f
                        * LivingColumn.tipPulse(t) / 1.45f;
                paint.setColor(GOLD_LIGHT);
                paint.setAlpha(alpha);
                canvas.drawCircle(cx, cy - r * 0.25f, pinR,
                        paint);
                shinePath.reset();
                shinePath.moveTo(cx - pinR * 0.8f,
                        cy + r * 0.05f);
                shinePath.lineTo(cx, cy + r * 0.9f);
                shinePath.lineTo(cx + pinR * 0.8f,
                        cy + r * 0.05f);
                canvas.drawPath(shinePath, paint);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(RED_LIGHT);
                canvas.drawCircle(cx, cy - r * 0.25f,
                        r * 0.16f, paint);
                break;
            }
            case COMPANION: {
                // Onda do evento associado viajando.
                paint.setColor(GOLD_LIGHT);
                paint.setAlpha(alpha);
                shinePath.reset();
                float phase = LivingColumn.phase(t, 1_600L);
                for (int step = 0; step <= 12; step++) {
                    float px = cx - r + step * (2f * r / 12f);
                    float py = cy + (float) Math.sin(
                            (step / 12.0 + phase) * 2.0 * Math.PI)
                            * r * 0.38f;
                    if (step == 0) {
                        shinePath.moveTo(px, py);
                    } else {
                        shinePath.lineTo(px, py);
                    }
                }
                canvas.drawPath(shinePath, paint);
                break;
            }
            case POPULATION: {
                // Três pessoas bobando defasadas (população
                // exposta): cabeças e ombros dourados, a do
                // meio vermelha oficial.
                for (int person = -1; person <= 1; person++) {
                    float bob = motionEnabled
                            ? (float) Math.sin(LivingColumn.phase(
                                    t + (person + 1) * 420L, 1_800L)
                                    * 2.0 * Math.PI) * r * 0.10f
                            : 0f;
                    float px = cx + person * r * 0.62f;
                    float headR = r * (person == 0 ? 0.30f : 0.24f);
                    float headY = cy - r * 0.34f + bob;
                    paint.setStyle(Paint.Style.FILL);
                    paint.setColor(person == 0
                            ? RED_LIGHT : GOLD_LIGHT);
                    paint.setAlpha(alpha);
                    canvas.drawCircle(px, headY, headR, paint);
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setColor(person == 0 ? RED_LIGHT : GOLD);
                    pillRect.set(px - headR * 1.5f,
                            headY + headR * 0.9f,
                            px + headR * 1.5f,
                            headY + headR * 2.6f);
                    canvas.drawArc(pillRect, 180f, 180f, false,
                            paint);
                }
                break;
            }
            case NEARBY: {
                // Dois pins com a distância entre eles: arco
                // tracejado vivo e ponto viajando de um ao
                // outro (cidades próximas).
                float pinY = cy - r * 0.30f;
                for (int side = -1; side <= 1; side += 2) {
                    float px = cx + side * r * 0.66f;
                    paint.setStyle(Paint.Style.STROKE);
                    paint.setColor(GOLD_LIGHT);
                    paint.setAlpha(alpha);
                    canvas.drawCircle(px, pinY, r * 0.30f, paint);
                    shinePath.reset();
                    shinePath.moveTo(px - r * 0.24f,
                            pinY + r * 0.18f);
                    shinePath.lineTo(px, cy + r * 0.62f);
                    shinePath.lineTo(px + r * 0.24f,
                            pinY + r * 0.18f);
                    canvas.drawPath(shinePath, paint);
                    paint.setStyle(Paint.Style.FILL);
                    paint.setColor(RED_LIGHT);
                    canvas.drawCircle(px, pinY, r * 0.11f, paint);
                }
                float travel = motionEnabled
                        ? LivingColumn.phase(t, 2_200L) : 0.5f;
                float dotX = cx - r * 0.66f
                        + travel * r * 1.32f;
                float dotY = pinY - (float) Math.sin(
                        travel * Math.PI) * r * 0.42f;
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(GOLD);
                paint.setAlpha(alpha);
                canvas.drawCircle(dotX, dotY, r * 0.13f, paint);
                break;
            }
            case FELT: {
                // Pessoa sentindo o tremor: silhueta tremendo
                // de leve e arcos de vibração pulsando dos
                // dois lados (relatos de percepção).
                float shake = motionEnabled
                        ? (float) Math.sin(t / 55.0) * r * 0.05f
                        : 0f;
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(GOLD_LIGHT);
                paint.setAlpha(alpha);
                canvas.drawCircle(cx + shake, cy - r * 0.48f,
                        r * 0.27f, paint);
                paint.setStyle(Paint.Style.STROKE);
                paint.setColor(GOLD);
                canvas.drawLine(cx + shake, cy - r * 0.18f,
                        cx + shake, cy + r * 0.38f, paint);
                canvas.drawLine(cx + shake, cy + r * 0.38f,
                        cx - r * 0.34f + shake, cy + r * 0.88f,
                        paint);
                canvas.drawLine(cx + shake, cy + r * 0.38f,
                        cx + r * 0.34f + shake, cy + r * 0.88f,
                        paint);
                canvas.drawLine(cx - r * 0.42f + shake,
                        cy + r * 0.02f,
                        cx + r * 0.42f + shake, cy + r * 0.02f,
                        paint);
                paint.setColor(RED_LIGHT);
                for (int wave = 0; wave < 2; wave++) {
                    float phase = LivingColumn.phase(
                            t + wave * 700L, 1_400L);
                    float waveR = r * (0.45f + 0.55f * phase);
                    paint.setAlpha(Math.round(alpha
                            * (1f - phase) * 0.9f));
                    pillRect.set(cx - waveR, cy - waveR,
                            cx + waveR, cy + waveR);
                    canvas.drawArc(pillRect, -50f, 100f, false,
                            paint);
                    canvas.drawArc(pillRect, 130f, 100f, false,
                            paint);
                }
                break;
            }
            default: {
                // Fonte: ponto com arcos de transmissão.
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(GOLD_LIGHT);
                paint.setAlpha(alpha);
                canvas.drawCircle(cx, cy + r * 0.35f, r * 0.2f,
                        paint);
                paint.setStyle(Paint.Style.STROKE);
                for (int wave = 0; wave < 2; wave++) {
                    float phase = LivingColumn.phase(
                            t + wave * 800L, 1_600L);
                    float waveR = r * (0.4f + 0.6f * phase);
                    paint.setAlpha(Math.round(alpha
                            * (1f - phase) * 0.9f));
                    pillRect.set(cx - waveR,
                            cy + r * 0.35f - waveR,
                            cx + waveR,
                            cy + r * 0.35f + waveR);
                    canvas.drawArc(pillRect, -150f, 120f, false,
                            paint);
                }
                break;
            }
        }
        paint.setStrokeCap(Paint.Cap.BUTT);
        paint.setStyle(Paint.Style.FILL);
    }

    /**
     * Rodapé da lateral sísmica: fonte real à esquerda, tempo
     * restante real do slot à direita e barra dourada
     * esvaziando na fração real do durationMs inteiro (slot +
     * tail), com shimmer viajando e ponta pulsando. É a mesma
     * contagem do auto-exit ancorado no ACK_SHOWING — a barra
     * zera exatamente quando o L sai, sem teto escondido.
     */
    private void drawSeismicSlotFooter(Canvas canvas, float x, float top, float maxWidth, float unit, int alpha, long elapsedMs, boolean showSource) { if (showSource) { drawSeismicSlotFooter(canvas, x, top, maxWidth, unit, alpha, elapsedMs); return; } String remaining = slotRemainingText(elapsedMs, event.durationMs); paint.setShader(null); paint.setStyle(Paint.Style.FILL); paint.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL)); paint.setTextSize(10.5f * unit); paint.setLetterSpacing(0f); paint.setColor(GOLD); paint.setAlpha(alpha); paint.setTextAlign(Paint.Align.LEFT); canvas.drawText(remaining, x + maxWidth - paint.measureText(remaining), top + 10f * unit, paint); float barTop = top + 13f * unit; float barHeight = 4f * unit; paint.setColor(HAIRLINE); paint.setAlpha(alpha); canvas.drawRoundRect(x, barTop, x + maxWidth, barTop + barHeight, barHeight / 2f, barHeight / 2f, paint); float fraction = LivingColumn.slotRemainingFraction(elapsedMs, event.durationMs); if (!Float.isNaN(fraction) && fraction > 0f) { paint.setColor(GOLD); paint.setAlpha(alpha); canvas.drawRoundRect(x, barTop, x + maxWidth * fraction, barTop + barHeight, barHeight / 2f, barHeight / 2f, paint); } } private void drawSeismicSlotFooter(Canvas canvas, float x,
                                       float top, float maxWidth,
                                       float unit, int alpha,
                                       long elapsedMs) {
        String remaining = slotRemainingText(elapsedMs,
                event.durationMs);
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setTypeface(Typeface.create("sans-serif-medium",
                Typeface.NORMAL));
        paint.setTextSize(10.5f * unit);
        paint.setLetterSpacing(0f);
        // Fonte ganha o resto da largura depois do "restam"
        // MEDIDO (nada de reserva fixa de 58% cortando a
        // atribuição), encolhendo antes de elipsar.
        float remainingWidth = paint.measureText(remaining);
        String source = sourceMetaLine(event);
        if (!source.isEmpty()) {
            fittedText(canvas, source, x, top + 10f * unit,
                    10.5f * unit, 8f, unit, MUTE, false, alpha,
                    maxWidth - remainingWidth - 8f * unit);
        }
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setTypeface(Typeface.create("sans-serif-medium",
                Typeface.NORMAL));
        paint.setTextSize(10.5f * unit);
        paint.setLetterSpacing(0f);
        paint.setColor(GOLD);
        paint.setAlpha(alpha);
        paint.setTextAlign(Paint.Align.LEFT);
        canvas.drawText(remaining,
                x + maxWidth - paint.measureText(remaining),
                top + 10f * unit, paint);
        float barTop = top + 13f * unit;
        float barHeight = 4f * unit;
        paint.setColor(HAIRLINE);
        paint.setAlpha(alpha);
        canvas.drawRoundRect(x, barTop, x + maxWidth,
                barTop + barHeight, barHeight / 2f,
                barHeight / 2f, paint);
        float fraction = LivingColumn.slotRemainingFraction(
                elapsedMs, event.durationMs);
        if (Float.isNaN(fraction) || fraction <= 0f) return;
        float fillWidth = maxWidth * fraction;
        int segments = 10;
        for (int i = 0; i < segments; i++) {
            paint.setColor(lerpColor(GOLD, GOLD_LIGHT,
                    i / (float) (segments - 1)));
            paint.setAlpha(alpha);
            canvas.drawRect(x + fillWidth * i / segments, barTop,
                    x + fillWidth * (i + 1) / segments + 1f,
                    barTop + barHeight, paint);
        }
        if (motionEnabled) {
            float phase = LivingColumn.phase(elapsedMs + 400L,
                    LivingColumn.SHINE_LOOP_MS);
            float shimmer = maxWidth * 0.16f;
            float shimmerX = x + fillWidth
                    * LivingColumn.shineCenter(phase)
                    - shimmer / 2f;
            paint.setColor(Color.WHITE);
            paint.setAlpha(Math.round(alpha * 0.35f
                    * LivingColumn.shineAlpha(phase)));
            canvas.drawRect(Math.max(x, shimmerX), barTop,
                    Math.min(x + fillWidth, shimmerX + shimmer),
                    barTop + barHeight, paint);
            paint.setColor(GOLD_LIGHT);
            paint.setAlpha(Math.round(alpha
                    * (LivingColumn.tipHaloAlpha(elapsedMs)
                            + 0.4f)));
            canvas.drawCircle(x + fillWidth,
                    barTop + barHeight / 2f,
                    barHeight * 0.85f
                            * LivingColumn.tipPulse(elapsedMs)
                            / 1.45f, paint);
        }
        paint.setColor(GOLD_LIGHT);
        paint.setAlpha(alpha);
        canvas.drawCircle(x + fillWidth, barTop + barHeight / 2f,
                barHeight / 2f, paint);
    }

    /**
     * Painel de cotações da lateral, estilo CNN Money vivo
     * (beta104): cards premium de vidro azul-noite preenchendo a
     * coluna, um por ativo — nome, pílula percentual balançando
     * na direção real do sinal, valor grande contando até o real
     * (formato preservado) e sparkline da série real desenhando
     * progressivamente com área em gradiente e ponta pulsando
     * sempre. Sem série real (ou 1 ponto) = sem gráfico, nunca
     * linha inventada; demais itens além de Dólar/Brent ganham o
     * mesmo acabamento. Rodapé com fonte/horário quando vierem.
     * Sem repetir "COTAÇÕES", selo ou AO VIVO — isso mora só na
     * tarja de baixo (que agora traz o gráfico do dólar atrás do
     * título via MarketData do core, sem repetir valores).
     */
    private void drawMarketCards(Canvas canvas, float x, float y,
                                 float maxWidth, float unit, int alpha,
                                 float limitY, long elapsedMs) {
        ArgosProtocol.Market market = event.market;
        boolean footer = !market.source.isEmpty()
                || market.asOfEpochMs > 0;
        float footerHeight = footer ? 24f * unit : 0f;
        float gap = 10f * unit;
        int count = market.size();
        float available = limitY - y - footerHeight;
        if (available < 36f * unit) return;
        // Cards preenchem a coluna (máximo premium): 2 ativos
        // viram dois painéis grandes, 6 continuam legíveis. Um
        // ativo só preenche a coluna inteira -- antes o teto de
        // 196 deixava o card único flutuando no meio com espaço
        // morto em cima e embaixo (diagramação, 2026-12-20).
        float cardHeight = count == 1 ? available
                : Math.min(196f * unit,
                        (available - gap * (count - 1)) / count);
        if (cardHeight < 36f * unit) {
            // Espaço curto: só os cards inteiros que cabem, sem
            // espremer nem sobrepor.
            cardHeight = 44f * unit;
            count = Math.max(0, (int) ((available + gap)
                    / (cardHeight + gap)));
        }
        float used = cardHeight * count + gap * Math.max(0, count - 1);
        float cardY = y + Math.max(0f, (available - used) / 2f);
        for (int i = 0; i < count; i++) {
            drawMarketCard(canvas, market, i, x, cardY, maxWidth,
                    cardHeight, unit, alpha, elapsedMs);
            cardY += cardHeight + gap;
        }
        if (footer) {
            // Linha do rodapé em cache por evento: sem
            // StringBuilder/formatTime a cada frame vivo.
            if (marketFooterCacheEvent != event) {
                marketFooterCacheEvent = event;
                StringBuilder line = new StringBuilder();
                if (!market.source.isEmpty()) {
                    line.append(market.source);
                }
                if (market.asOfEpochMs > 0) {
                    if (line.length() > 0) line.append(" · ");
                    line.append(formatTime(market.asOfEpochMs));
                }
                marketFooterCacheLine = line.toString();
            }
            // Ponto dourado respirando junto à fonte/horário: o
            // rodapé também está vivo, sem repetir selo/AO VIVO.
            float dotAlpha = motionEnabled
                    ? LivingColumn.tipHaloAlpha(elapsedMs) + 0.45f
                    : 1f;
            paint.setShader(null);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(GOLD);
            paint.setAlpha(Math.round(alpha
                    * Math.min(1f, dotAlpha)));
            canvas.drawCircle(x + 4f * unit, limitY - 10f * unit,
                    2.6f * unit, paint);
            fittedText(canvas, marketFooterCacheLine, x + 12f * unit,
                    limitY - 6f * unit, 11f * unit, 8f, unit, GOLD,
                    false, alpha, maxWidth - 12f * unit);
        }
    }

    private void drawMarketCard(Canvas canvas,
                                ArgosProtocol.Market market, int index,
                                float x, float y, float width,
                                float height, float unit, int alpha,
                                long elapsedMs) {
        float heightUnits = height / unit;
        float radius = 10f * unit;
        // Vidro azul-noite em faixas (gradiente sem shader novo
        // por frame), recortado ao card arredondado.
        highlightRect.set(x, y, x + width, y + height);
        shinePath.reset();
        shinePath.addRoundRect(highlightRect, radius, radius,
                Path.Direction.CW);
        int save = canvas.save();
        canvas.clipPath(shinePath);
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        int bands = PerfTier.glassBands(16, modestDevice);
        for (int band = 0; band < bands; band++) {
            float t = band / (float) (bands - 1);
            int color = t < 0.5f
                    ? lerpColor(CARD_GLASS_TOP, CARD_GLASS_MID, t * 2f)
                    : lerpColor(CARD_GLASS_MID, CARD_GLASS_BOTTOM,
                            (t - 0.5f) * 2f);
            paint.setColor(color);
            paint.setAlpha(alpha);
            float bandTop = y + height * band / bands;
            canvas.drawRect(x, bandTop, x + width,
                    y + height * (band + 1) / bands + 1f, paint);
        }
        // Reflexo de vidro no terço superior, desvanecendo.
        paint.setColor(Color.WHITE);
        for (int band = 0; band < 5; band++) {
            paint.setAlpha(Math.round(alpha * 0.055f
                    * (1f - band / 5f)));
            float bandTop = y + height * 0.30f * band / 5f;
            canvas.drawRect(x, bandTop, x + width,
                    y + height * 0.30f * (band + 1) / 5f + 1f,
                    paint);
        }

        String change = market.changes.get(index);
        int direction = changeDirection(change);
        int changeColor = direction > 0 ? CHANGE_UP
                : direction < 0 ? CHANGE_DOWN : BODY;
        List<Double> series = market.series.get(index);
        boolean graph = series.size() >= 2;
        float pad = 13f * unit;
        // Sparkline: painel grande ganha a área inteira embaixo
        // do valor; card baixo, o gráfico mora à direita dele.
        boolean graphBelow = graph && heightUnits >= 96f;
        if (graphBelow) {
            drawSparklineProgressive(canvas, series,
                    x + pad, y + height * 0.52f,
                    x + width - pad, y + height - 14f * unit,
                    unit, alpha, direction, elapsedMs, index);
        } else if (graph) {
            drawSparklineProgressive(canvas, series,
                    x + width * 0.58f,
                    y + height - (heightUnits < 64f ? 28f : 36f)
                            * unit,
                    x + width - pad,
                    y + height - (heightUnits < 64f ? 7f : 11f)
                            * unit,
                    unit, alpha, direction, elapsedMs, index);
        }
        // Brilho varrendo o vidro, defasado por card.
        if (motionEnabled) {
            float phase = LivingColumn.phase(
                    elapsedMs + index * 830L,
                    LivingColumn.SHINE_LOOP_MS);
            drawShineBand(canvas, x, y, width, height, unit,
                    alpha, phase, 0.16f);
        }
        canvas.restoreToCount(save);

        // Borda do vidro + fio dourado oficial por dentro, com
        // um trecho mais claro viajando pela borda de cima.
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1f * unit);
        paint.setColor(CARD_BORDER);
        paint.setAlpha(alpha);
        canvas.drawRoundRect(x, y, x + width, y + height,
                radius, radius, paint);
        paint.setColor(GOLD);
        paint.setAlpha(Math.round(alpha * 0.55f));
        float inset = 1.6f * unit;
        canvas.drawRoundRect(x + inset, y + inset,
                x + width - inset, y + height - inset,
                radius - inset, radius - inset, paint);
        if (motionEnabled) {
            float phase = LivingColumn.phase(
                    elapsedMs + index * 830L,
                    LivingColumn.SHINE_LOOP_MS);
            float segment = width * 0.30f;
            float segmentX = x + LivingColumn.shineCenter(phase)
                    * width - segment / 2f;
            paint.setColor(GOLD_LIGHT);
            paint.setStrokeWidth(1.8f * unit);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setAlpha(Math.round(alpha
                    * LivingColumn.shineAlpha(phase)));
            canvas.drawLine(Math.max(x + radius, segmentX),
                    y + inset,
                    Math.min(x + width - radius, segmentX + segment),
                    y + inset, paint);
            paint.setStrokeCap(Paint.Cap.BUTT);
        }
        paint.setStyle(Paint.Style.FILL);

        // Pílula percentual à direita, balançando na direção
        // real do sinal (alta flutua, queda afunda).
        float pillWidth = 0f;
        if (!change.isEmpty()) {
            String shown = changeLabel(change, direction);
            paint.setTypeface(Typeface.create("sans-serif",
                    Typeface.BOLD));
            paint.setTextSize(12.5f * unit);
            paint.setLetterSpacing(0f);
            float textWidth = paint.measureText(shown);
            pillWidth = Math.min(textWidth + 18f * unit,
                    width * 0.52f);
            float sway = motionEnabled
                    ? LivingColumn.pillSway(
                            elapsedMs + index * 420L, direction)
                            * unit
                    : 0f;
            float pillRight = x + width - pad;
            boolean shortCard = heightUnits < 64f;
            float pillTop = y + (shortCard ? 6f : 9f) * unit + sway;
            float pillHeight = (shortCard ? 16f : 20f) * unit;
            pillRect.set(pillRight - pillWidth, pillTop,
                    pillRight, pillTop + pillHeight);
            paint.setShader(null);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(changeColor);
            paint.setAlpha(Math.round(alpha * 0.20f));
            canvas.drawRoundRect(pillRect, pillHeight / 2f,
                    pillHeight / 2f, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1f * unit);
            paint.setAlpha(Math.round(alpha * 0.75f));
            canvas.drawRoundRect(pillRect, pillHeight / 2f,
                    pillHeight / 2f, paint);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(changeColor);
            paint.setAlpha(alpha);
            paint.setTextAlign(Paint.Align.LEFT);
            String pillText = shown;
            // Encolhe a fonte até o piso absoluto antes de
            // truncar (percentual longo na pílula de 52%).
            float pillSize = 12.5f * unit;
            while (pillSize > 9f * unit && paint.measureText(
                    pillText) > pillWidth - 10f * unit) {
                pillSize = Math.max(9f * unit,
                        pillSize - 0.25f * unit);
                paint.setTextSize(pillSize);
            }
            // Só trunca se o texto inteiro não couber nem no
            // piso: sem esta guarda, medir texto+"…" cortava o
            // "%" de um percentual que cabia na pílula
            // dimensionada para ele ("▲ +0,42…" em vez de
            // "▲ +0,42%"). Último recurso avisado.
            if (paint.measureText(pillText)
                    > pillWidth - 10f * unit) {
                warnEllipsis(pillText);
                while (pillText.length() > 1 && paint.measureText(
                        pillText + "…") > pillWidth - 10f * unit) {
                    pillText = pillText.substring(
                            0, pillText.length() - 1);
                }
                pillText = pillText + "…";
            }
            float shownWidth = paint.measureText(pillText);
            canvas.drawText(pillText,
                    pillRight - pillWidth / 2f - shownWidth / 2f,
                    pillTop + pillHeight * 0.70f, paint);
        }
        // Nome do ativo em caixa alta dourada, como veio —
        // encolhendo antes de elipsar no espaço que a pílula
        // medida deixou.
        fittedText(canvas, market.labels.get(index)
                        .toUpperCase(Locale.ROOT),
                x + pad, y + (heightUnits < 64f ? 17f : 23f) * unit,
                11.5f * unit, 8f, unit, GOLD,
                true, alpha, width - pad * 2f - pillWidth
                        - (pillWidth > 0 ? 8f * unit : 0f));
        // Valor contando até o real e parando nele, formato
        // preservado (R$ 5,6733 / US$ 87,34 / 128.450).
        float progress = motionEnabled
                ? LivingColumn.countProgress(elapsedMs, index) : 1f;
        String value = LivingColumn.countValue(
                market.values.get(index), progress);
        // Mesma grade com ou sem gráfico: valor no mesmo tamanho
        // e na mesma linha nos dois cards, senão o card sem série
        // (fechado) desalinha do card vivo ao lado.
        float valueSize = Math.max(19f, Math.min(34f,
                heightUnits * 0.20f)) * unit;
        float valueBaseline;
        float valueWidth;
        if (graphBelow) {
            valueBaseline = y + height * 0.46f;
            valueWidth = width - pad * 2f;
        } else if (graph) {
            valueBaseline = y + height
                    - (heightUnits < 64f ? 8f : 13f) * unit;
            valueWidth = width * 0.52f;
        } else {
            // Sem gráfico, o valor mora na mesma linha do card
            // com gráfico (46%), fio dourado logo abaixo dele.
            valueBaseline = y + (heightUnits >= 96f
                    ? height * 0.46f : height * 0.70f);
            valueWidth = width - pad * 2f;
        }
        // Valor encolhe até o piso absoluto antes de elipsar:
        // com gráfico ao lado ele tem ~52% da largura e a fonte
        // preferida cresce com a altura do card — o mesmo
        // defeito do card sísmico curto, no irmão cotação.
        fittedText(canvas, value, x + pad, valueBaseline, valueSize,
                12f, unit, Color.WHITE, true, alpha, valueWidth);
        if (!graph) {
            // Sem série real, sem gráfico inventado: só o fio
            // dourado sob o valor, com ponto viajando nele.
            float threadY = valueBaseline + 10f * unit;
            paint.setShader(null);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(GOLD);
            paint.setAlpha(Math.round(alpha * 0.45f));
            canvas.drawRect(x + pad, threadY,
                    x + width - pad, threadY + 1f * unit, paint);
            if (motionEnabled) {
                float phase = LivingColumn.phase(
                        elapsedMs + index * 830L,
                        LivingColumn.SHINE_LOOP_MS);
                float dotX = x + pad + (width - pad * 2f)
                        * LivingColumn.shineCenter(phase);
                paint.setColor(GOLD_LIGHT);
                paint.setAlpha(Math.round(alpha
                        * LivingColumn.shineAlpha(phase)));
                canvas.drawCircle(
                        Math.max(x + pad,
                                Math.min(x + width - pad, dotX)),
                        threadY + 0.5f * unit, 2.4f * unit, paint);
            }
        }
    }

    /** Interpolação de cor RGB sem alocação. */
    private static int lerpColor(int from, int to, float t) {
        t = Math.max(0f, Math.min(1f, t));
        int r = Math.round(Color.red(from)
                + (Color.red(to) - Color.red(from)) * t);
        int g = Math.round(Color.green(from)
                + (Color.green(to) - Color.green(from)) * t);
        int b = Math.round(Color.blue(from)
                + (Color.blue(to) - Color.blue(from)) * t);
        return Color.rgb(r, g, b);
    }

    /**
     * Faixa diagonal de brilho viajando dentro do retângulo já
     * recortado pelo chamador: três camadas douradas suaves,
     * sem strobe e sem alocação (Path reusado).
     */
    private void drawShineBand(Canvas canvas, float x, float y,
                               float width, float height, float unit,
                               int alpha, float phase,
                               float strength) {
        float envelope = LivingColumn.shineAlpha(phase);
        if (envelope <= 0f) return;
        float center = x + LivingColumn.shineCenter(phase) * width;
        float slant = height * 0.35f;
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(GOLD_LIGHT);
        for (int layer = 0; layer < PerfTier.shineLayers(
                    modestDevice); layer++) {
            float half = width * (0.10f + layer * 0.09f);
            paint.setAlpha(Math.round(alpha * strength * envelope
                    * (layer == 0 ? 1f : layer == 1 ? 0.45f : 0.20f)));
            shinePath.reset();
            shinePath.moveTo(center - half + slant, y);
            shinePath.lineTo(center + half + slant, y);
            shinePath.lineTo(center + half - slant, y + height);
            shinePath.lineTo(center - half - slant, y + height);
            shinePath.close();
            canvas.drawPath(shinePath, paint);
        }
    }

    /** Direção da variação: sinal/seta do texto, ou o número. */
    static int changeDirection(String change) {
        if (change == null) return 0;
        String trimmed = change.trim();
        if (trimmed.isEmpty()) return 0;
        if (trimmed.startsWith("▼") || trimmed.startsWith("-")
                || trimmed.startsWith("−")) {
            return isZeroChange(trimmed) ? 0 : -1;
        }
        if (trimmed.startsWith("▲") || trimmed.startsWith("+")) {
            return isZeroChange(trimmed) ? 0 : 1;
        }
        try {
            double value = Double.parseDouble(trimmed
                    .replace("%", "").replace(',', '.').trim());
            return value > 0 ? 1 : value < 0 ? -1 : 0;
        } catch (NumberFormatException notNumeric) {
            return 0;
        }
    }

    private static boolean isZeroChange(String change) {
        String digits = change.replaceAll("[^0-9]", "");
        return !digits.isEmpty()
                && digits.replace("0", "").isEmpty();
    }

    /** Variação com ▲/▼, sem duplicar seta que já veio. */
    static String changeLabel(String change, int direction) {
        if (direction == 0 || change.contains("▲")
                || change.contains("▼")) {
            return change;
        }
        return (direction > 0 ? "▲ " : "▼ ") + change;
    }

    /**
     * Pontos do mini gráfico normalizados no retângulo dado;
     * série com menos de 2 pontos devolve lista vazia (sem
     * gráfico). Série plana vira linha no meio, sem inventar
     * subida nem queda.
     */
    static List<float[]> sparklinePoints(List<Double> series,
                                         float left, float top,
                                         float right, float bottom) {
        List<float[]> points = new ArrayList<>();
        if (series == null || series.size() < 2
                || right <= left || bottom <= top) {
            return points;
        }
        double min = Double.POSITIVE_INFINITY;
        double max = Double.NEGATIVE_INFINITY;
        for (double value : series) {
            min = Math.min(min, value);
            max = Math.max(max, value);
        }
        for (int i = 0; i < series.size(); i++) {
            float px = left + (right - left) * i
                    / (series.size() - 1);
            float py = max > min
                    ? (float) (bottom - (bottom - top)
                            * (series.get(i) - min) / (max - min))
                    : (top + bottom) / 2f;
            points.add(new float[]{px, py});
        }
        return points;
    }

    /**
     * Sparkline viva da série real: desenha progressivamente
     * até a ponta real (interpolada entre pontos reais), área
     * em gradiente sob a linha e ponta pulsando sempre depois
     * de completa. Sem alocação por frame: pontos nos arrays
     * pré-alocados (série do protocolo tem no máximo 48) e
     * Paths reusados. Reduced motion: linha inteira, ponta
     * parada na pose completa.
     */
    private void drawSparklineProgressive(Canvas canvas,
                                          List<Double> series,
                                          float left, float top,
                                          float right, float bottom,
                                          float unit, int alpha,
                                          int direction,
                                          long elapsedMs, int index) {
        int count = Math.min(series.size(), sparkXs.length);
        if (count < 2 || right <= left || bottom <= top) return;
        double min = Double.POSITIVE_INFINITY;
        double max = Double.NEGATIVE_INFINITY;
        for (int i = 0; i < count; i++) {
            double value = series.get(i);
            min = Math.min(min, value);
            max = Math.max(max, value);
        }
        float padY = 3f * unit;
        for (int i = 0; i < count; i++) {
            sparkXs[i] = left + (right - left) * i / (count - 1);
            sparkYs[i] = max > min
                    ? (float) (bottom - padY
                            - (bottom - top - padY * 2f)
                                    * (series.get(i) - min)
                                    / (max - min))
                    : (top + bottom) / 2f;
        }
        double trend = series.get(count - 1) - series.get(0);
        int color = direction != 0
                ? (direction > 0 ? CHANGE_UP : CHANGE_DOWN)
                : trend > 0 ? CHANGE_UP
                        : trend < 0 ? CHANGE_DOWN : GOLD;
        float progress = motionEnabled
                ? LivingColumn.sparkProgress(elapsedMs, index) : 1f;
        float position = progress * (count - 1);
        int whole = Math.min(count - 2, (int) position);
        float frac = progress >= 1f ? 1f : position - whole;
        float tipX = sparkXs[whole]
                + (sparkXs[whole + 1] - sparkXs[whole]) * frac;
        float tipY = sparkYs[whole]
                + (sparkYs[whole + 1] - sparkYs[whole]) * frac;
        if (progress >= 1f) {
            tipX = sparkXs[count - 1];
            tipY = sparkYs[count - 1];
            whole = count - 1;
        }
        // Área em gradiente sob a linha já desenhada: faixas
        // horizontais recortadas pela área, alpha caindo para
        // baixo — gradiente sem shader novo por frame.
        sparkAreaPath.reset();
        sparkAreaPath.moveTo(sparkXs[0], bottom);
        sparkAreaPath.lineTo(sparkXs[0], sparkYs[0]);
        for (int i = 1; i <= whole && i < count; i++) {
            sparkAreaPath.lineTo(sparkXs[i], sparkYs[i]);
        }
        sparkAreaPath.lineTo(tipX, tipY);
        sparkAreaPath.lineTo(tipX, bottom);
        sparkAreaPath.close();
        int save = canvas.save();
        canvas.clipPath(sparkAreaPath);
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(color);
        int bands = PerfTier.glassBands(8, modestDevice);
        for (int band = 0; band < bands; band++) {
            paint.setAlpha(Math.round(alpha * 0.34f
                    * (1f - band / (float) bands)));
            float bandTop = top + (bottom - top) * band / bands;
            canvas.drawRect(left, bandTop, right,
                    top + (bottom - top) * (band + 1) / bands + 1f,
                    paint);
        }
        canvas.restoreToCount(save);
        // Linha progressiva com brilho por baixo.
        sparkPath.reset();
        sparkPath.moveTo(sparkXs[0], sparkYs[0]);
        for (int i = 1; i <= whole && i < count; i++) {
            sparkPath.lineTo(sparkXs[i], sparkYs[i]);
        }
        sparkPath.lineTo(tipX, tipY);
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setColor(color);
        paint.setStrokeWidth(4.5f * unit);
        paint.setAlpha(Math.round(alpha * 0.22f));
        canvas.drawPath(sparkPath, paint);
        paint.setStrokeWidth(2.2f * unit);
        paint.setAlpha(alpha);
        canvas.drawPath(sparkPath, paint);
        paint.setStyle(Paint.Style.FILL);
        // Ponta pulsando sempre: halo respirando + núcleo claro.
        if (motionEnabled) {
            paint.setColor(color);
            paint.setAlpha(Math.round(alpha
                    * LivingColumn.tipHaloAlpha(elapsedMs)));
            canvas.drawCircle(tipX, tipY,
                    3.4f * unit * LivingColumn.tipPulse(elapsedMs),
                    paint);
        }
        paint.setColor(color);
        paint.setAlpha(alpha);
        canvas.drawCircle(tipX, tipY, 3f * unit, paint);
        paint.setColor(Color.WHITE);
        paint.setAlpha(alpha);
        canvas.drawCircle(tipX, tipY, 1.4f * unit, paint);
    }

    /**
     * Segmentos das gotas, todos dentro do retângulo da coluna
     * recebido — é o que garante chuva nunca sobre o vídeo.
     * Helper puro p/ teste; o desenho real usa as partículas
     * pré-alocadas, sem esta lista, para não alocar por frame.
     * Temperatura não tem segmentos: sem efeito ambiente.
     */
    static List<float[]> ambientSegments(AmbientKind kind,
                                         float left, float top,
                                         float right, float bottom,
                                         float unit, long nowMs) {
        List<float[]> segments = new ArrayList<>();
        float width = right - left;
        float height = bottom - top;
        if (kind == AmbientKind.NONE || width < 24f * unit
                || height < 40f * unit) {
            return segments;
        }
        if (kind == AmbientKind.RAIN) {
            // Mesma geometria das partículas pré-alocadas do
            // drawRain (corpo de cada gota), confinada ao
            // retângulo: helper puro p/ teste; o desenho real
            // não aloca esta lista.
            for (int i = 0; i < RAIN_PARTICLES; i++) {
                float[] drop = RAIN_DROPS[i];
                float length = drop[3] * unit;
                float slant = length * 0.18f;
                float phase = fraction(nowMs / (double) drop[2]
                        + drop[1]);
                float x = left + drop[0] * (width - slant);
                float y = top - length
                        + phase * (height + length);
                float headY = Math.min(bottom, y + length);
                float headX = x + slant
                        * Math.max(0f, (headY - y) / length);
                segments.add(new float[]{Math.max(left, x),
                        Math.max(top, y), headX, headY});
            }
            return segments;
        }
        return segments;
    }

    private static float fraction(double value) {
        return (float) (value - Math.floor(value));
    }

    /**
     * Gotas atrás do conteúdo da coluna, com clip no retângulo
     * dela. Só chuva chama; temperatura não desenha nada aqui.
     */
    private void drawAmbient(Canvas canvas, float left, float top,
                             float right, float bottom, int alpha,
                             float unit) {
        // Só chuva anima a lateral; temperatura fica limpa.
        if (ambientKind(event) != AmbientKind.RAIN) return;
        drawRain(canvas, left, top, right, bottom, alpha, unit,
                SystemClock.uptimeMillis());
    }

    /**
     * Chuva realista do L (beta97) dentro do retângulo recebido
     * — coluna lateral inteira ou faixa de reserva do host —,
     * sempre atrás do conteúdo que o chamador desenha depois
     * (texto/cards/inset/instrução/logo). 3 camadas de
     * profundidade pré-alocadas (RAIN_DROPS): longe curta, fina,
     * lenta e translúcida; perto longa, grossa, rápida e opaca.
     * Inclinação leve e constante, cabeça brilhante na ponta de
     * baixo de cada gota, respingo sutil das gotas perto ao
     * tocar o fundo e névoa translúcida junto ao fundo. Só lê
     * os arrays pré-alocados e o relógio: nenhuma alocação por
     * frame. O clip garante confinamento ao retângulo (nunca
     * sobre o vídeo).
     */
    private void drawRain(Canvas canvas, float left, float top,
                          float right, float bottom, int alpha,
                          float unit, long nowMs) {
        float width = right - left;
        float height = bottom - top;
        if (width < 24f * unit || height < 24f * unit) return;
        int save = canvas.save();
        canvas.clipRect(left, top, right, bottom);
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        int stride = PerfTier.rainStride(modestDevice);
        for (int i = 0; i < RAIN_PARTICLES; i += stride) {
            float[] drop = RAIN_DROPS[i];
            float length = drop[3] * unit;
            float slant = length * 0.18f;
            float phase = fraction(nowMs / (double) drop[2]
                    + drop[1]);
            float x = left + drop[0] * (width - slant);
            float y = top - length
                    + phase * (height + length);
            float headX = x + slant;
            float headY = y + length;
            // Recorta o segmento ao retângulo (além do clip):
            // nenhuma coordenada desenhada fora dele.
            float startX = x;
            float startY = y;
            if (startY < top) {
                startX = x + slant * (top - y) / length;
                startY = top;
            }
            if (headY > bottom) {
                headX = x + slant * (bottom - y) / length;
                headY = bottom;
            }
            if (headY <= startY) continue;
            // Corpo da gota na opacidade/largura da camada.
            paint.setStrokeWidth(drop[4] * unit);
            paint.setColor(RAIN_BLUE);
            paint.setAlpha(Math.round(alpha * drop[5]));
            canvas.drawLine(startX, startY, headX, headY, paint);
            // Cabeça brilhante: trecho final mais claro.
            paint.setColor(RAIN_HEAD);
            paint.setAlpha(Math.round(alpha
                    * Math.min(0.85f, drop[5] + 0.28f)));
            float headStartY = Math.max(startY,
                    headY - length * 0.22f);
            float headStartX = headX - slant
                    * (headY - headStartY) / length;
            canvas.drawLine(headStartX, headStartY,
                    headX, headY, paint);
            // Respingo sutil: só a camada de perto, ao tocar o
            // fundo, abre dois risquinhos curtos.
            if (i >= RAIN_PER_LAYER * 2 && phase > 0.94f) {
                float splash = (phase - 0.94f) / 0.06f;
                float spread = (2f + 5f * splash) * unit;
                float rise = 3.5f * unit * (1f - splash);
                paint.setStrokeWidth(1.1f * unit);
                paint.setColor(RAIN_BLUE);
                paint.setAlpha(Math.round(alpha * 0.30f
                        * (1f - splash)));
                canvas.drawLine(headX, bottom - 1f * unit,
                        headX - spread, bottom - 1f * unit - rise,
                        paint);
                canvas.drawLine(headX, bottom - 1f * unit,
                        headX + spread, bottom - 1f * unit - rise,
                        paint);
            }
        }
        // Névoa sutil junto ao fundo: faixas translúcidas sem
        // shader nem alocação, atrás do conteúdo seguinte.
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(RAIN_BLUE);
        for (int band = 0; band < 3; band++) {
            float bandHeight = (10f + band * 9f) * unit;
            paint.setAlpha(Math.round(alpha
                    * (0.055f - band * 0.014f)));
            canvas.drawRect(left, bottom - bandHeight, right,
                    bottom, paint);
        }
        canvas.restoreToCount(save);
    }

    /**
     * Há peça viva para animar nesta lateral? Chuva ambiente,
     * cards de cotação ou painel de status (placa/blocos —
     * sísmico incluído: placa, linhas, ícones e barra do slot
     * vivos o tempo inteiro em tela).
     * Temperatura sem conteúdo próprio continua limpa e parada
     * (sem "tripas", sem loop à toa); demais categorias sem
     * painel/cards/chuva idem — custo só onde há vida na tela.
     */
    static boolean hasLivingColumnContent(
            ArgosProtocol.Event event) {
        if (event == null) return false;
        if (ambientKind(event) == AmbientKind.RAIN) return true;
        // Placeholder do mapa esperando frame: radar dourado
        // vivo enquanto espera (nunca preto parado).
        if (reservesFrameInset(event)
                && (event.frameExpected
                        || event.frameMeta.present)) return true;
        if (event.market.present) return true;
        return usesVisibleLStatusPanel(event)
                && hasVisibleColumnContent(event);
    }

    /** Tempo do evento atual no relógio monotônico. */
    private long livingElapsedMs() {
        return Math.max(0L,
                SystemClock.uptimeMillis() - livingStartMs);
    }

    /**
     * Agenda o próximo frame do L vivo (~30 fps) só com o L
     * aberto de verdade (squeeze efetivo), anexado à janela,
     * com peça viva na lateral e sem redução de efeitos.
     * Dispensa/saída (beginTarjaExit), troca de evento, detach
     * (stopTarja) e squeeze 0 desligam a flag e o loop não se
     * reagenda; reduced motion congela na pose completa sem
     * gastar frame nenhum.
     */
    private void maybeScheduleLiving() {
        if ((!hasLivingColumnContent(event) && !albertaTestEnabled)
                || !effectiveSqueeze || squeeze <= 0.05f
                || tarjaExiting || !isAttachedToWindow()
                || !motionEnabled) {
            livingFrameScheduled = false;
            return;
        }
        // Um agendamento por janela: os invalidates do grau do
        // L (600 ms a 60 fps) não viram dezenas de loops.
        long frameMs = PerfTier.frameMs(videoLoad, modestDevice);
        long now = SystemClock.uptimeMillis();
        if (livingFrameScheduled
                && now - livingScheduledAtMs < frameMs) {
            return;
        }
        livingFrameScheduled = true;
        livingScheduledAtMs = now;
        // Dirty só na coluna lateral: faixa da tarja e área do
        // vídeo não repintam pelo loop vivo (a tarja do core tem
        // o loop dela; o vídeo é superfície própria).
        float scale = videoScale(getWidth(), getHeight());
        int columnLeft = Math.round(
                getWidth() * (1f - (1f - scale) * squeeze));
        int columnBottom = Math.round(
                getHeight() * (1f - (1f - scale) * squeeze));
        if (insetShowing()) {
            // Conteúdo vivo mora acima do mapa/inset; o inset é
            // da filha (loop do core) e não entra no dirty —
            // sem repintar mapa nem replayar a tarja por frame.
            float unit = getWidth()
                    / ArgosTarjaAdapter.DESIGN_WIDTH;
            int reserved = presentation != null
                    && presentation.mapSpace() > 0
                    ? presentation.mapSpace()
                    : ArgosTarjaAdapter.lMapSpaceFor(getWidth(), getHeight());
            float stripTop = getHeight()
                    - stripHeight(getWidth())
                            * Math.max(squeeze, reveal);
            columnBottom = Math.min(columnBottom, Math.round(
                    stripTop - reserved * unit));
        }
        if (columnBottom <= 0) columnBottom = getHeight();
        postInvalidateDelayed(frameMs, columnLeft, 0,
                getWidth(), columnBottom);
    }

    /** Redução de efeitos do sistema: escala de animação zerada. */
    private boolean animationsEnabled() {
        try {
            return Settings.Global.getFloat(
                    getContext().getContentResolver(),
                    Settings.Global.ANIMATOR_DURATION_SCALE, 1f)
                    != 0f;
        } catch (RuntimeException unavailable) {
            return true;
        }
    }

    /**
     * Inset de reserva do host (chuva/temperatura sem
     * apresentação oficial ou com o core sem reserva, beta97):
     * frame real no retângulo quadro do L de sempre,
     * encostado na tarja e alinhado em MAP_RIGHT_EDGE, com a
     * meta honesta do protocolo (fonte, área e hora do frame)
     * numa faixa sobre a imagem. Só é chamado com frame aceito
     * — sem frame, sem inset e sem caixa preta.
     */
    private void drawFallbackInset(Canvas canvas, int alpha,
                                   float unit) {
        if (radarBitmap == null || radarBitmap.isRecycled()) return;
        float stripTop = getHeight() - stripHeight(getWidth())
                * Math.max(squeeze, reveal);
        float insetRight = ArgosTarjaAdapter.MAP_RIGHT_EDGE * unit;
        float insetLeft = insetRight
                - ArgosTarjaAdapter.mapFrameWidth(
                        ArgosTarjaAdapter.lMapSpaceFor(getWidth(), getHeight())) * unit;
        float insetBottom = stripTop;
        float insetTop = insetBottom
                - ArgosTarjaAdapter.mapFrameHeight(
                        ArgosTarjaAdapter.lMapSpaceFor(getWidth(), getHeight())) * unit;
        int save = canvas.save();
        canvas.clipRect(insetLeft, insetTop, insetRight, insetBottom);
        // Recorte central do Bitmap para preencher quadro do L sem
        // distorcer o radar/satélite.
        float targetAspect = ArgosTarjaAdapter.mapFrameWidth(
                        ArgosTarjaAdapter.lMapSpaceFor(getWidth(), getHeight()))
                / ArgosTarjaAdapter.mapFrameHeight(
                        ArgosTarjaAdapter.lMapSpaceFor(getWidth(), getHeight()));
        float bitmapAspect = (float) radarBitmap.getWidth()
                / Math.max(1, radarBitmap.getHeight());
        android.graphics.Rect src = radarSrc;
        src.set(0, 0, radarBitmap.getWidth(),
                radarBitmap.getHeight());
        if (bitmapAspect > targetAspect) {
            int srcWidth = Math.round(
                    radarBitmap.getHeight() * targetAspect);
            src.left = (radarBitmap.getWidth() - srcWidth) / 2;
            src.right = src.left + srcWidth;
        } else if (bitmapAspect < targetAspect) {
            int srcHeight = Math.round(
                    radarBitmap.getWidth() / targetAspect);
            src.top = (radarBitmap.getHeight() - srcHeight) / 2;
            src.bottom = src.top + srcHeight;
        }
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setAlpha(alpha);
        radarDst.set(insetLeft, insetTop, insetRight, insetBottom);
        canvas.drawBitmap(radarBitmap, src, radarDst, paint);
        if (radarMeta != null && radarMeta.present) {
            float metaTop = insetBottom - 26f * unit;
            paint.setColor(Color.BLACK);
            paint.setAlpha(Math.round(alpha * 0.72f));
            canvas.drawRect(insetLeft, metaTop, insetRight,
                    insetBottom, paint);
            StringBuilder meta = new StringBuilder(
                    radarMeta.headerLabel());
            if (!radarMeta.scopeName.isEmpty()) {
                meta.append(" · ").append(radarMeta.scopeName);
            }
            meta.append(" · ").append(formatTime(radarMeta.atEpochMs));
            if (radarMeta.partialCoverage) {
                meta.append(" · parcial");
            }
            fittedText(canvas, meta.toString(),
                    insetLeft + 8f * unit, insetBottom - 8f * unit,
                    10.5f * unit, 8f, unit, Color.WHITE, false,
                    alpha, 193f * unit);
        }
        canvas.restoreToCount(save);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1f * unit);
        paint.setColor(CARD_BORDER);
        paint.setAlpha(alpha);
        canvas.drawRect(insetLeft, insetTop, insetRight,
                insetBottom, paint);
        paint.setStyle(Paint.Style.FILL);
    }

    /**
     * Placeholder premium do host (beta97 + foto Helber
     * 2026-12-24 19:17: lateral preta "Aguardando frame do
     * radar…" no começo de quase todo alerta, mapa só depois):
     * esperando o frame tardio sem reserva do core, o quadro
     * nunca é preto vazio — vidro azul-noite em gradiente,
     * grade discreta do escopo, anéis de radar dourados
     * expandindo, varredura girando, pin dourado pulsando,
     * escopo/área real do evento e barra de consulta viva,
     * tudo contido no retângulo do inset e nada atrás das
     * letras do cabeçalho/meta. Só afirma a consulta — fonte/
     * área/hora só aparecem se a meta real já veio no
     * SHOW_EVENT; nenhuma imagem falsa é desenhada. Reduced
     * motion congela na pose completa. O frame tardio troca
     * isto pelo inset de reserva com a imagem e a meta dele.
     */
    private void drawHostPlaceholderInset(Canvas canvas, int alpha,
                                          float unit) {
        float stripTop = getHeight() - stripHeight(getWidth())
                * Math.max(squeeze, reveal);
        float insetRight = ArgosTarjaAdapter.MAP_RIGHT_EDGE * unit;
        float insetLeft = insetRight
                - ArgosTarjaAdapter.mapFrameWidth(
                        ArgosTarjaAdapter.lMapSpaceFor(getWidth(), getHeight())) * unit;
        float insetBottom = stripTop;
        float insetTop = insetBottom
                - ArgosTarjaAdapter.mapFrameHeight(
                        ArgosTarjaAdapter.lMapSpaceFor(getWidth(), getHeight())) * unit;
        long elapsedMs = livingElapsedMs();
        int save = canvas.save();
        canvas.clipRect(insetLeft, insetTop, insetRight, insetBottom);
        // Vidro azul-noite em gradiente: nunca o preto pelado.
        paint.setStyle(Paint.Style.FILL);
        paint.setShader(new LinearGradient(0f, insetTop, 0f,
                insetBottom, 0xFF10202F, 0xFF060B12,
                Shader.TileMode.CLAMP));
        paint.setAlpha(alpha);
        canvas.drawRect(insetLeft, insetTop, insetRight,
                insetBottom, paint);
        paint.setShader(null);
        // Chuva de fundo também no placeholder (só na chuva;
        // temperatura/CGE sem efeito), atrás dos textos e
        // contida no retângulo do inset.
        drawAmbient(canvas, insetLeft, insetTop, insetRight,
                insetBottom, alpha, unit);
        float headerBottom = insetTop + 26f * unit;
        float metaTop = insetBottom - 26f * unit;
        float cx = (insetLeft + insetRight) / 2f;
        float cy = (headerBottom + metaTop) / 2f - 14f * unit;
        float maxR = Math.min(insetRight - insetLeft,
                metaTop - headerBottom) * 0.34f;
        // Grade discreta do escopo (sem fingir mapa).
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1f * unit);
        paint.setColor(0xFF2A4258);
        paint.setAlpha(Math.round(alpha * 0.55f));
        for (int i = 1; i < 4; i++) {
            float gx = insetLeft
                    + (insetRight - insetLeft) * i / 4f;
            canvas.drawLine(gx, headerBottom, gx, metaTop, paint);
            float gy = headerBottom
                    + (metaTop - headerBottom) * i / 4f;
            canvas.drawLine(insetLeft, gy, insetRight, gy, paint);
        }
        // Anéis do radar expandindo e desvanecendo, defasados.
        for (int i = 0; i < 3; i++) {
            float phase = motionEnabled
                    ? ((elapsedMs % 2400L) / 2400f + i / 3f) % 1f
                    : 0.35f + i * 0.3f;
            paint.setStrokeWidth(1.4f * unit);
            paint.setColor(GOLD);
            paint.setAlpha(Math.round(
                    alpha * 0.62f * (1f - phase)));
            canvas.drawCircle(cx, cy,
                    Math.max(2f * unit, maxR * phase), paint);
        }
        // Varredura girando a partir do pin.
        if (motionEnabled) {
            double angle = (elapsedMs % 3600L) / 3600.0
                    * Math.PI * 2 - Math.PI / 2;
            paint.setColor(GOLD_LIGHT);
            paint.setAlpha(Math.round(alpha * 0.7f));
            paint.setStrokeWidth(2f * unit);
            canvas.drawLine(cx, cy,
                    cx + (float) (Math.cos(angle) * maxR),
                    cy + (float) (Math.sin(angle) * maxR), paint);
        }
        // Pin dourado pulsando no centro do escopo.
        float pulse = motionEnabled
                ? 0.5f + 0.5f * (float) Math.sin(elapsedMs / 280.0)
                : 0.5f;
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(GOLD_LIGHT);
        paint.setAlpha(alpha);
        canvas.drawCircle(cx, cy,
                (3.2f + 1.1f * pulse) * unit, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1.6f * unit);
        paint.setColor(GOLD);
        paint.setAlpha(Math.round(alpha * (0.5f + 0.4f * pulse)));
        canvas.drawCircle(cx, cy,
                (7f + 2.5f * pulse) * unit, paint);
        paint.setStyle(Paint.Style.FILL);
        // Cabeçalho do quadro, como no inset do core.
        paint.setColor(Color.BLACK);
        paint.setAlpha(Math.round(alpha * 0.72f));
        canvas.drawRect(insetLeft, insetTop, insetRight,
                headerBottom, paint);
        paint.setColor(RED_DARK);
        paint.setAlpha(alpha);
        canvas.drawRect(insetLeft, insetTop, insetLeft + 4f * unit,
                headerBottom, paint);
        text(canvas, "MAPA METEOROLÓGICO", insetLeft + 10f * unit,
                insetTop + 17f * unit, 11f * unit, Color.WHITE,
                true, alpha, 190f * unit);
        // Escopo/área real + estado da consulta, diagramados
        // abaixo do radar, sem sobrepor a meta do rodapé.
        String scope = event != null && event.frameMeta.present
                && !event.frameMeta.scopeName.isEmpty()
                ? event.frameMeta.scopeName
                : event != null ? event.area : "";
        float textY = cy + maxR + 26f * unit;
        if (!scope.isEmpty()) {
            fittedText(canvas, scope, insetLeft + 10f * unit,
                    textY, 13f * unit, 9f, unit, GOLD_LIGHT,
                    true, alpha, 190f * unit);
            textY += 19f * unit;
        }
        text(canvas, "Consultando satélite + radar…",
                insetLeft + 10f * unit, textY, 12f * unit, BODY,
                false, alpha, 190f * unit);
        // Barra de consulta viva no pé da caixa, acima da meta.
        float barTop = metaTop - 10f * unit;
        float barLeft = insetLeft + 10f * unit;
        float barRight = insetRight - 10f * unit;
        paint.setColor(0xFF22384D);
        paint.setAlpha(alpha);
        canvas.drawRoundRect(barLeft, barTop, barRight,
                barTop + 3f * unit, 1.5f * unit, 1.5f * unit,
                paint);
        float sweep = motionEnabled
                ? (elapsedMs % 1600L) / 1600f : 0.5f;
        float seg = (barRight - barLeft) * 0.34f;
        float segLeft = barLeft + (barRight - barLeft - seg) * sweep;
        paint.setColor(GOLD);
        paint.setAlpha(alpha);
        canvas.drawRoundRect(segLeft, barTop, segLeft + seg,
                barTop + 3f * unit, 1.5f * unit, 1.5f * unit,
                paint);
        if (event != null && event.frameMeta.present) {
            StringBuilder meta = new StringBuilder(
                    event.frameMeta.source);
            if (!event.frameMeta.scopeName.isEmpty()) {
                meta.append(" · ").append(event.frameMeta.scopeName);
            }
            meta.append(" · ").append(
                    formatTime(event.frameMeta.atEpochMs));
            if (event.frameMeta.partialCoverage) {
                meta.append(" · parcial");
            }
            paint.setColor(Color.BLACK);
            paint.setAlpha(Math.round(alpha * 0.72f));
            canvas.drawRect(insetLeft, metaTop, insetRight,
                    insetBottom, paint);
            fittedText(canvas, meta.toString(),
                    insetLeft + 8f * unit, insetBottom - 8f * unit,
                    10.5f * unit, 8f, unit, Color.WHITE, false,
                    alpha, 193f * unit);
        }
        canvas.restoreToCount(save);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1f * unit);
        paint.setColor(CARD_BORDER);
        paint.setAlpha(alpha);
        canvas.drawRect(insetLeft, insetTop, insetRight,
                insetBottom, paint);
        paint.setStyle(Paint.Style.FILL);
    }

    /** Hora de Brasília (HH:mm), como o relógio da tarja. */
    private static String formatTime(long epochMs) {
        SimpleDateFormat format = new SimpleDateFormat(
                "HH:mm", Locale.forLanguageTag("pt-BR"));
        format.setTimeZone(java.util.TimeZone.getTimeZone(
                "America/Sao_Paulo"));
        return format.format(new Date(epochMs));
    }

    /**
     * Placa de topo da coluna (30 virtuais) viva: gradiente
     * escuro do rodapé oficial sobre o preto OLED (shader em
     * cache), borda hairline, acento vermelho-escuro à esquerda
     * (o filete da tarja, sem virar selo), brilho dourado
     * viajando continuamente pela placa (contido, sem strobe),
     * "DETALHES" dourado na tipografia de inscrição do Argos e
     * filete dourado respirando sobre a hairline da base. Sem
     * título/selo/status da tarja repetidos e sem logo — o logo
     * oficial mora só nela. Reduced motion: placa parada na
     * pose completa, sem brilho.
     */
    private void drawColumnHeader(Canvas canvas, float x, float top,
                                  float width, float unit, int alpha,
                                  long elapsedMs) {
        drawColumnHeader(canvas, x, top, width, unit, alpha,
                elapsedMs, 30f);
    }

    private void drawColumnHeader(Canvas canvas, float x, float top,
                                  float width, float unit, int alpha,
                                  long elapsedMs, float heightUnits) {
        float bottom = top + heightUnits * unit;
        boolean compactHeader = heightUnits < 30f;
        // Recortada à própria placa: durante o recolhimento a
        // coluna ainda é estreita e nada da placa vaza dela.
        int save = canvas.save();
        canvas.clipRect(x, top, x + width, bottom);
        int shaderTop = Math.round(top);
        int shaderBottom = Math.round(bottom);
        if (plateShader == null || plateShaderTop != shaderTop
                || plateShaderBottom != shaderBottom) {
            plateShader = new LinearGradient(0f, top, 0f, bottom,
                    PLATE_TOP, PLATE_BOTTOM, Shader.TileMode.CLAMP);
            plateShaderTop = shaderTop;
            plateShaderBottom = shaderBottom;
        }
        paint.setShader(plateShader);
        paint.setStyle(Paint.Style.FILL);
        paint.setAlpha(alpha);
        canvas.drawRoundRect(x, top, x + width, bottom,
                6f * unit, 6f * unit, paint);
        paint.setShader(null);
        // Brilho dourado viajando sob o rótulo.
        float shinePhase = LivingColumn.phase(elapsedMs,
                LivingColumn.SHINE_LOOP_MS);
        if (motionEnabled) {
            drawShineBand(canvas, x, top, width, bottom - top, unit,
                    alpha, shinePhase, 0.22f);
        }
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1f * unit);
        paint.setColor(HAIRLINE);
        paint.setAlpha(alpha);
        canvas.drawRoundRect(x, top, x + width, bottom,
                6f * unit, 6f * unit, paint);
        paint.setStyle(Paint.Style.FILL);
        // Acento vermelho-escuro oficial, recuado das bordas.
        paint.setColor(RED_DARK);
        paint.setAlpha(alpha);
        canvas.drawRect(x, top + 7f * unit, x + 3f * unit,
                bottom - 7f * unit, paint);
        // Hairline da base com o filete dourado respirando.
        paint.setColor(HAIRLINE);
        paint.setAlpha(alpha);
        canvas.drawRect(x + 14f * unit, bottom - 6f * unit,
                x + width - 14f * unit, bottom - 5f * unit, paint);
        float filete = motionEnabled
                ? 36f + 16f * LivingColumn.shineAlpha(shinePhase)
                : 44f;
        paint.setColor(GOLD);
        paint.setAlpha(alpha);
        canvas.drawRect(x + 14f * unit, bottom - 6f * unit,
                x + (14f + filete) * unit, bottom - 4.8f * unit,
                paint);
        // Losango dourado pulsando na ponta direita da placa:
        // detalhe premium, nunca um logo inventado.
        float diamondX = x + width - 16f * unit;
        float diamondY = top + (heightUnits / 2f - 1f) * unit;
        float diamondR = (motionEnabled
                ? 2.6f + 0.9f * LivingColumn.instructionPulse(
                        elapsedMs)
                : 3f) * unit;
        paint.setColor(GOLD_LIGHT);
        paint.setAlpha(Math.round(alpha * 0.9f));
        shinePath.reset();
        shinePath.moveTo(diamondX, diamondY - diamondR);
        shinePath.lineTo(diamondX + diamondR, diamondY);
        shinePath.lineTo(diamondX, diamondY + diamondR);
        shinePath.lineTo(diamondX - diamondR, diamondY);
        shinePath.close();
        canvas.drawPath(shinePath, paint);
        // Rótulo na inscrição do Argos; espaçamento zerado ao
        // sair para não vazar para o resto do desenho.
        paint.setTypeface(Typeface.create("sans-serif-medium",
                Typeface.NORMAL));
        paint.setTextSize((compactHeader ? 13f : 15f) * unit);
        paint.setLetterSpacing(0.18f);
        paint.setColor(GOLD);
        paint.setAlpha(alpha);
        paint.setTextAlign(Paint.Align.LEFT);
        canvas.drawText(COLUMN_HEADER_LABEL, x + 14f * unit,
                top + (compactHeader ? 16.5f : 20.5f) * unit,
                paint);
        paint.setLetterSpacing(0f);
        canvas.restoreToCount(save);
    }

    /**
     * Fonte integrada ao rodapé/meta da coluna: hairline com
     * ponto dourado viajando discretamente e uma linha mute
     * ("Fonte: …") logo acima da instrução, no espaço que
     * drawSideColumn reservou — a atribuição aparece sempre que
     * o painel aparece, sem bloco "FONTE" solto no topo e sem
     * repetir a tarja.
     */
    private void drawSourceMeta(Canvas canvas, String line, float x,
                                float instructionTop, float maxWidth,
                                float unit, int alpha,
                                long elapsedMs) {
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(HAIRLINE);
        paint.setAlpha(alpha);
        canvas.drawRect(x, instructionTop - 22f * unit,
                x + maxWidth, instructionTop - 21f * unit, paint);
        if (motionEnabled) {
            float phase = LivingColumn.phase(elapsedMs + 1200L,
                    LivingColumn.SHINE_LOOP_MS);
            float dotX = x + maxWidth
                    * LivingColumn.shineCenter(phase);
            paint.setColor(GOLD);
            paint.setAlpha(Math.round(alpha * 0.8f
                    * LivingColumn.shineAlpha(phase)));
            canvas.drawCircle(Math.max(x, Math.min(x + maxWidth,
                    dotX)), instructionTop - 21.5f * unit,
                    1.8f * unit, paint);
        }
        // Fonte inteira, quebrada em até 2 linhas — nunca
        // "Defesa Civil Estadual de Minas G..." cortada.
        String wrapKey = line + "@" + Math.round(maxWidth);
        if (!wrapKey.equals(sourceMetaWrapKey)) {
            sourceMetaWrapKey = wrapKey;
            sourceMetaWrapLines = wrapLines(line, maxWidth,
                    10.5f * unit);
        }
        List<String> lines = sourceMetaWrapLines;
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setTypeface(Typeface.create("sans-serif",
                Typeface.NORMAL));
        paint.setLetterSpacing(0f);
        paint.setTextSize(10.5f * unit);
        paint.setColor(MUTE);
        paint.setAlpha(alpha);
        paint.setTextAlign(Paint.Align.LEFT);
        int shown = Math.min(2, lines.size());
        for (int i = 0; i < shown; i++) {
            canvas.drawText(lines.get(i), x,
                    instructionTop - 9f * unit
                            - (shown - 1 - i) * 13f * unit,
                    paint);
        }
    }

    /**
     * Blocos vivos do painel de status da coluna (toda
     * categoria não-mercado/sísmica), sob a placa DETALHES e
     * só com o que a
     * tarja não mostra inteiro: municípios afetados (lista
     * COMPLETA — o que não couber rola em ciclo com pausa nas
     * pontas e fade nas bordas, nunca "+3" nem corte),
     * instruções de segurança com destaque viajando linha a
     * linha (a janela acompanha o destaque quando há excesso)
     * e validade com barra da fração real restante. Sem
     * mensagem (já está na tarja), sem onde/quando resumidos e
     * sem bloco de fonte — a fonte mora no rodapé/meta
     * reservado. Com inset o espaço acima do quadro é curto:
     * os blocos viram linhas compactas rotuladas lado a lado,
     * cada uma rolando/destacando no seu espaço, para nenhum
     * bloco sumir atrás do inset nem da atribuição.
     */
    private void drawColumnContent(Canvas canvas, float x, float y,
                                   float maxWidth, float finalMaxWidth,
                                   float unit, int alpha,
                                   float limitY, long elapsedMs) {
        boolean hasMunicipalities = !event.municipalities.isEmpty();
        List<String> totalsLines = cachedTotalsLines();
        boolean hasTotals = !totalsLines.isEmpty();
        boolean hasInstructions = !event.safetyInstructions.isEmpty();
        long validUntil = columnValidUntil(event);
        boolean hasValidity = validUntil > 0;
        int blocks = (hasMunicipalities ? 1 : 0)
                + (hasTotals ? 1 : 0)
                + (hasInstructions ? 1 : 0);
        if (blocks == 0 && !hasValidity && forecastHours().isEmpty()
                && ArgosTarjaAdapter.infoDetail(event).isEmpty()) return;
        float areaUnits = (limitY - y) / unit;
        // Beta163: area curta acima do inset grande (radar PR).
        // A validade ancorada em limitY-44 caia sobre a placa
        // DETALHES com o rotulo cortado no topo e a barra
        // dourada sobre o texto. Aqui ela nasce em y, encaixada
        // na altura real, recortada a area: rotulo, data e barra
        // inteiros, nessa ordem, sem tocar placa nem quadro.
        if (areaUnits < 68f) {
            if (!hasValidity) return;
            int save = canvas.save();
            canvas.clipRect(x, y, x + maxWidth, limitY);
            drawValidityBlockFitted(canvas, x, y, maxWidth, unit,
                    alpha, validUntil, elapsedMs, areaUnits);
            canvas.restoreToCount(save);
            return;
        }
        // Previsao premium (foto 2026-12-27 11:31, Helber:
        // lateral temperatura hora a hora GRANDE com icone e
        // chance de chuva, sem repetir a tarja): linhas vivas
        // do forecastJson estruturado ocupando a area, validade
        // ancorada no pe como nas outras categorias.
        List<ArgosTarjaAdapter.ForecastHour> forecast =
                forecastHours();
        if (!forecast.isEmpty()) {
            boolean compactForecast = areaUnits < 170f;
            float forecastFooter = hasValidity
                    ? (compactForecast ? 44f : 54f) : 0f;
            drawForecastColumn(canvas, forecast, x, y, maxWidth,
                    unit, alpha, limitY - forecastFooter * unit,
                    elapsedMs);
            if (hasValidity) {
                drawValidityBlock(canvas, x,
                        limitY - forecastFooter * unit, maxWidth,
                        unit, alpha, validUntil, elapsedMs, false,
                        compactForecast);
            }
            return;
        }
        // Lateral cheia (demo aprovada): fonte de leitura de TV,
        // cards repartindo TODA a altura disponivel e validade
        // ancorada no pe (acima do inset quando ha mapa). Com
        // inset a area e curta: fonte menor que sem inset, mas
        // nunca a fileira lado-a-lado minuscula de antes.
        boolean compact = areaUnits < 170f;
        float textUnits = compact ? 14f : 17.5f;
        ensureWrappedLines(finalMaxWidth, unit, textUnits);
        boolean hasDetail = detailLines != null
                && !detailLines.isEmpty();
        if (hasDetail) blocks++;
        float footerUnits = hasValidity ? (compact ? 44f : 54f) : 0f;
        // Nunca ancorar o pe acima do inicio do conteudo.
        if (hasValidity && areaUnits < footerUnits + 24f) {
            int save = canvas.save();
            canvas.clipRect(x, y, x + maxWidth, limitY);
            drawValidityBlockFitted(canvas, x,
                    limitY - Math.min(areaUnits, 44f) * unit,
                    maxWidth, unit, alpha, validUntil, elapsedMs,
                    Math.min(areaUnits, 44f));
            canvas.restoreToCount(save);
            return;
        }
        float blocksArea = Math.max(0f,
                (limitY - y) - footerUnits * unit);
        float gap = 10f * unit;
        float labelH = (compact ? 16f : 21f) * unit;
        float lineHeight = textUnits * 1.28f * unit;
        int[] desired = new int[4];
        desired[0] = hasTotals ? Math.min(totalsLines.size(), 2) : 0;
        desired[1] = hasMunicipalities ? municipalityLines.size() : 0;
        desired[2] = hasInstructions ? instructionLines.size() : 0;
        desired[3] = hasDetail ? detailLines.size() : 0;
        float[] heights = LivingColumn.distributeCardHeights(
                desired, blocks, blocksArea, gap,
                labelH + lineHeight);
        String[] labels = {"TOTAL DO DIA", "MUNICÍPIOS AFETADOS",
                "INSTRUÇÕES DE SEGURANÇA",
                ArgosTarjaAdapter.route(event)
                        == ArgosTarjaAdapter.Route.CGE
                        ? "ÁREAS POR ESTADO"
                        : "DETALHES DO AVISO"};
        @SuppressWarnings("unchecked")
        List<String>[] lines = new List[]{totalsLines,
                municipalityLines, instructionLines, detailLines};
        float blockY = y;
        boolean first = true;
        for (int i = 0; i < 4; i++) {
            if (desired[i] <= 0 || heights[i] <= 0f) continue;
            int viewport = Math.max(1, (int) ((heights[i]
                    - labelH - 10f * unit) / lineHeight));
            viewport = Math.min(viewport, Math.max(1, lines[i].size()));
            float offset = 0f;
            int highlight = -1;
            if (i == 1 && motionEnabled) {
                float overflowUnits = Math.max(0,
                        desired[i] - viewport) * (lineHeight / unit);
                offset = LivingColumn.scrollFitsDuration(
                        overflowUnits, event.durationMs)
                        ? LivingColumn.scrollOffset(elapsedMs,
                                overflowUnits) * unit
                        : LivingColumn.pagedScrollOffset(elapsedMs,
                                desired[i], viewport,
                                lineHeight / unit,
                                event.durationMs) * unit;
            } else if (i == 2 && motionEnabled) {
                highlight = LivingColumn.instructionHighlight(
                        elapsedMs, desired[i]);
                offset = LivingColumn.instructionScrollLines(
                        elapsedMs, desired[i], viewport) * lineHeight;
            }
            drawLivingBlock(canvas, labels[i], lines[i], x, blockY,
                    maxWidth, unit, alpha, viewport, offset,
                    highlight, elapsedMs, first, heights[i],
                    textUnits, labelH, lineHeight);
            blockY += heights[i] + gap;
            first = false;
        }
        if (hasValidity) {
            if (blocks == 0) {
                // Foto 2026-12-19 (aviso só com validade): sem
                // municípios/instruções/fonte, a validade sozinha
                // ancorada no pé deixava a coluna quase vazia com
                // preto morto entre a placa e ela. Lateral cheia:
                // o card da validade estica por toda a área e o
                // conteúdo ancora no pé dele — nada inventado, o
                // mesmo dado real ocupando a coluna.
                paint.setShader(null);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(0xff0e0d0c);
                paint.setAlpha(alpha);
                canvas.drawRoundRect(x, y, x + maxWidth, limitY,
                        7f * unit, 7f * unit, paint);
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(1f * unit);
                paint.setColor(HAIRLINE);
                paint.setAlpha(alpha);
                canvas.drawRoundRect(x, y, x + maxWidth, limitY,
                        7f * unit, 7f * unit, paint);
                paint.setStyle(Paint.Style.FILL);
                drawValidityBlock(canvas, x + 10f * unit,
                        limitY - footerUnits * unit,
                        maxWidth - 20f * unit, unit,
                        alpha, validUntil, elapsedMs, true, compact);
            } else {
                // Pe ancorado: validade + barra sempre no fundo da
                // area (acima do inset/fonte), nunca solta no fluxo
                // com preto morto embaixo.
                drawValidityBlock(canvas, x,
                        limitY - footerUnits * unit, maxWidth, unit,
                        alpha, validUntil, elapsedMs, first, compact);
            }
        }
    }


    /**
     * Lateral da previsão premium: card HORA A HORA com linhas
     * grandes e vivas — hora, ícone animado da condição real,
     * temperatura grande, chance de chuva grande e barra viva
     * da chance — sem repetir título/mín-máx/resumo da tarja
     * central. Pico destacado com fio dourado respirando;
     * granizo só quando o código da fonte diz (96/99).
     */
    /** Linhas hora a hora por pagina na lateral: cada linha
     *  com pelo menos 27u para fonte grande de TV sem
     *  sobrepor (filme 2026-12-29: 8 linhas em ~84u com piso
     *  de fonte maior que a linha = ilegiveis). Area folgada
     *  mostra as 8 de uma vez, como sempre. */
    static int forecastRowsPerPage(float areaUnits) {
        float rowsArea = Math.max(0f, areaUnits - 25f);
        int per = (int) (rowsArea / 27f);
        return Math.max(3, Math.min(8, per));
    }

    /** Pagina vigente da lateral hora a hora: troca a cada
     *  4,5s com movimento; parada, fica na primeira. */
    static int forecastPage(long elapsedMs, int total,
                            int perPage, boolean animated) {
        if (total <= perPage || perPage <= 0) return 0;
        int pages = (total + perPage - 1) / perPage;
        if (!animated) return 0;
        return (int) ((Math.max(0L, elapsedMs) / 4500L) % pages);
    }

    private void drawForecastColumn(Canvas canvas,
            List<ArgosTarjaAdapter.ForecastHour> hours,
            float x, float y, float maxWidth, float unit,
            int alpha, float limitY, long elapsedMs) {
        float areaUnits = (limitY - y) / unit;
        if (areaUnits < 40f || hours.isEmpty()) return;
        // Card de vidro da casa, altura inteira da area.
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xff0e0d0c);
        paint.setAlpha(alpha);
        canvas.drawRoundRect(x, y, x + maxWidth, limitY,
                7f * unit, 7f * unit, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1f * unit);
        paint.setColor(HAIRLINE);
        paint.setAlpha(alpha);
        canvas.drawRoundRect(x, y, x + maxWidth, limitY,
                7f * unit, 7f * unit, paint);
        paint.setStyle(Paint.Style.FILL);
        float labelH = Math.min(21f, areaUnits * 0.12f) * unit;
        int perPage = forecastRowsPerPage(areaUnits);
        int page = forecastPage(elapsedMs, hours.size(),
                perPage, motionEnabled);
        int pages = (hours.size() + perPage - 1) / perPage;
        int firstRow = page * perPage;
        int shownRows = Math.min(perPage,
                hours.size() - firstRow);
        drawBlockLabel(canvas, pages > 1
                        ? "HORA A HORA · " + (page + 1) + "/" + pages
                        : "HORA A HORA",
                x + 10f * unit,
                y + 4f * unit, maxWidth - 20f * unit, unit, alpha,
                elapsedMs, true);
        float rowsTop = y + labelH + 4f * unit;
        float rowH = (limitY - 6f * unit - rowsTop)
                / shownRows;
        float rowUnits = rowH / unit;
        // Fontes grandes proporcionais a linha, com piso de TV.
        // Largura real da coluna (~187u): hora 30 + icone 26 +
        // temperatura ~56 + chance ~48 + respiros -- fonte
        // maior que isso sobrepoe temperatura e chance (render
        // de prova 2026-12-27 pegou 30°C colado no 59%).
        float tempSize = Math.max(14f,
                Math.min(21f, rowUnits * 0.54f)) * unit;
        float chanceSize = Math.max(12.5f,
                Math.min(17.5f, rowUnits * 0.45f)) * unit;
        float hourSize = Math.max(11f,
                Math.min(15f, rowUnits * 0.4f)) * unit;
        float iconSize = Math.max(15f,
                Math.min(26f, rowUnits * 0.66f)) * unit;
        for (int r = 0; r < shownRows; r++) {
            int i = firstRow + r;
            ArgosTarjaAdapter.ForecastHour h = hours.get(i);
            float rowY = rowsTop + r * rowH;
            float progress = motionEnabled
                    ? LivingColumn.sparkProgress(elapsedMs, i)
                    : 1f;
            int rowAlpha = Math.round(alpha * progress);
            if (rowAlpha <= 0) continue;
            float slide = (1f - progress) * 10f * unit;
            float cx = x + 10f * unit + slide;
            float cy = rowY + rowH / 2f;
            boolean peak = h.hour == forecastPeakCache;
            if (peak) {
                float pulse = motionEnabled
                        ? LivingColumn.instructionPulse(elapsedMs)
                        : 0.5f;
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(1.2f * unit);
                paint.setColor(GOLD);
                paint.setAlpha(Math.round(rowAlpha
                        * (0.45f + 0.4f * pulse)));
                canvas.drawRoundRect(x + 4f * unit + slide,
                        rowY + 1.5f * unit,
                        x + maxWidth - 4f * unit,
                        rowY + rowH - 3.5f * unit,
                        6f * unit, 6f * unit, paint);
                paint.setStyle(Paint.Style.FILL);
            }
            // Hora.
            paint.setTypeface(Typeface.create("sans-serif-medium",
                    Typeface.NORMAL));
            paint.setLetterSpacing(0f);
            paint.setTextAlign(Paint.Align.LEFT);
            paint.setTextSize(hourSize);
            paint.setColor(peak ? GOLD_LIGHT : MUTE);
            paint.setAlpha(rowAlpha);
            canvas.drawText(h.hour + "h", cx,
                    cy + hourSize * 0.36f, paint);
            // Icone animado da condicao real.
            drawForecastIcon(canvas, h.code,
                    cx + 32f * unit + iconSize / 2f, cy,
                    iconSize, unit, rowAlpha, elapsedMs, i);
            // Temperatura grande.
            paint.setTypeface(Typeface.create("sans-serif-medium",
                    Typeface.NORMAL));
            paint.setTextSize(tempSize);
            paint.setColor(Color.WHITE);
            paint.setAlpha(rowAlpha);
            String temp = Math.round(h.temp) + "°";
            float tempX = cx + 38f * unit + iconSize;
            canvas.drawText(temp, tempX,
                    cy + tempSize * 0.36f, paint);
            if (h.hail) {
                paint.setTextSize(Math.max(9f,
                        hourSize * 0.72f));
                paint.setColor(0xffffc46b);
                paint.setAlpha(rowAlpha);
                canvas.drawText("granizo possível", cx,
                        rowY + rowH - 8f * unit, paint);
            }
            // Chance grande a direita + barra viva embaixo.
            String chance = h.chance + "%";
            paint.setTextSize(chanceSize);
            paint.setColor(h.hail ? 0xffffc46b : RAIN_HEAD);
            paint.setAlpha(rowAlpha);
            float chanceW = paint.measureText(chance);
            float chanceX = x + maxWidth - 12f * unit - chanceW
                    + slide;
            canvas.drawText(chance, chanceX,
                    cy + chanceSize * 0.36f, paint);
            float barX = cx;
            float barW = maxWidth - 24f * unit;
            float barY = rowY + rowH - 5f * unit;
            float grow = motionEnabled
                    ? Math.min(1f, elapsedMs / 900f) : 1f;
            paint.setColor(0x33ffffff);
            paint.setAlpha(rowAlpha);
            canvas.drawRoundRect(barX, barY, barX + barW,
                    barY + 3f * unit, 1.5f * unit, 1.5f * unit,
                    paint);
            paint.setColor(h.hail ? 0xffffb84d
                    : h.chance >= 70 ? 0xff4db8ff
                    : h.chance >= 30 ? 0xff7fd0ff : 0xff3d7ea6);
            paint.setAlpha(rowAlpha);
            canvas.drawRoundRect(barX, barY,
                    barX + barW * h.chance / 100f * grow,
                    barY + 3f * unit, 1.5f * unit, 1.5f * unit,
                    paint);
            if (motionEnabled && h.chance > 0) {
                float phase = ((elapsedMs + i * 220L) % 1800L)
                        / 1800f;
                paint.setColor(Color.WHITE);
                paint.setAlpha(Math.round(rowAlpha * 0.6f));
                canvas.drawCircle(barX + barW * h.chance / 100f
                        * phase, barY + 1.5f * unit,
                        1.8f * unit, paint);
            }
        }
    }

    /**
     * Ícone vivo da condição (código Open-Meteo): sol com raios
     * girando, nuvem, chuva com gotas caindo, tempestade com
     * raio pulsando, nevoeiro e neve — desenhado, sem emoji,
     * fundo limpo atrás de nenhum número.
     */
    private void drawForecastIcon(Canvas canvas, int code,
            float cx, float cy, float size, float unit,
            int alpha, long elapsedMs, int index) {
        float r = size / 2f;
        boolean storm = code == 95 || code == 96 || code == 99;
        boolean rain = storm || (code >= 51 && code <= 67)
                || (code >= 80 && code <= 82);
        boolean sun = code == 0 || code == 1 || code == 2;
        boolean fog = code == 45 || code == 48;
        boolean snow = (code >= 71 && code <= 77)
                || code == 85 || code == 86;
        paint.setStyle(Paint.Style.FILL);
        if (sun) {
            float sx = code == 2 ? cx - r * 0.35f : cx;
            float sy = code == 2 ? cy - r * 0.3f : cy;
            float sr = code == 2 ? r * 0.55f : r * 0.62f;
            paint.setColor(0xffffd778);
            paint.setAlpha(alpha);
            canvas.drawCircle(sx, sy, sr, paint);
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.8f * unit);
            paint.setStrokeCap(Paint.Cap.ROUND);
            float rot = motionEnabled
                    ? (elapsedMs % 12000L) / 12000f
                            * (float) (Math.PI * 2)
                    : 0f;
            for (int k = 0; k < 8; k++) {
                double a = rot + k * Math.PI / 4;
                canvas.drawLine(
                        sx + (float) Math.cos(a) * sr * 1.25f,
                        sy + (float) Math.sin(a) * sr * 1.25f,
                        sx + (float) Math.cos(a) * sr * 1.6f,
                        sy + (float) Math.sin(a) * sr * 1.6f,
                        paint);
            }
            paint.setStyle(Paint.Style.FILL);
            if (code != 2) return;
        }
        // Nuvem (chuva/tempestade/nublado/parcial/neve/nevoeiro).
        float cloudY = cy - r * 0.18f;
        paint.setColor(storm ? 0xffb8c7d9 : 0xffd6e6f5);
        paint.setAlpha(alpha);
        canvas.drawCircle(cx - r * 0.42f, cloudY + r * 0.12f,
                r * 0.42f, paint);
        canvas.drawCircle(cx, cloudY - r * 0.14f, r * 0.55f,
                paint);
        canvas.drawCircle(cx + r * 0.44f, cloudY + r * 0.12f,
                r * 0.4f, paint);
        canvas.drawRect(cx - r * 0.8f, cloudY + r * 0.1f,
                cx + r * 0.8f, cloudY + r * 0.42f, paint);
        if (fog) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.8f * unit);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setColor(0xff9fd8ff);
            paint.setAlpha(alpha);
            for (int k = 0; k < 2; k++) {
                float fy = cy + r * (0.62f + k * 0.34f);
                float drift = motionEnabled
                        ? (float) Math.sin(elapsedMs / 600.0 + k)
                                * r * 0.12f
                        : 0f;
                canvas.drawLine(cx - r * 0.6f + drift, fy,
                        cx + r * 0.6f + drift, fy, paint);
            }
            paint.setStyle(Paint.Style.FILL);
            return;
        }
        if (snow) {
            paint.setColor(Color.WHITE);
            paint.setAlpha(alpha);
            for (int k = -1; k <= 1; k++) {
                float fall = motionEnabled
                        ? ((elapsedMs + index * 300L + (k + 1) * 400L)
                                % 1400L) / 1400f
                        : 0.5f;
                canvas.drawCircle(cx + k * r * 0.5f,
                        cy + r * 0.55f + fall * r * 0.45f,
                        Math.max(1.2f, r * 0.11f), paint);
            }
            return;
        }
        if (rain) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.9f * unit);
            paint.setStrokeCap(Paint.Cap.ROUND);
            paint.setColor(0xff7fd0ff);
            paint.setAlpha(alpha);
            for (int k = -1; k <= 1; k++) {
                float fall = motionEnabled
                        ? ((elapsedMs + index * 260L + (k + 1) * 330L)
                                % 900L) / 900f
                        : 0.5f;
                float dx = cx + k * r * 0.5f;
                float dy = cy + r * 0.52f + fall * r * 0.4f;
                canvas.drawLine(dx, dy, dx - r * 0.14f,
                        dy + r * 0.34f, paint);
            }
            paint.setStyle(Paint.Style.FILL);
            if (storm) {
                float pulse = motionEnabled
                        ? 0.65f + 0.35f * (float) Math.sin(
                                elapsedMs / 240.0)
                        : 1f;
                paint.setColor(0xffffd778);
                paint.setAlpha(Math.round(alpha * pulse));
                Path bolt = boltPath;
                bolt.reset();
                bolt.moveTo(cx + r * 0.12f, cy + r * 0.34f);
                bolt.lineTo(cx - r * 0.24f, cy + r * 0.86f);
                bolt.lineTo(cx + r * 0.02f, cy + r * 0.86f);
                bolt.lineTo(cx - r * 0.14f, cy + r * 1.18f);
                bolt.lineTo(cx + r * 0.34f, cy + r * 0.66f);
                bolt.lineTo(cx + r * 0.08f, cy + r * 0.66f);
                bolt.close();
                canvas.drawPath(bolt, paint);
            }
        }
    }

    /** Um card rotulado com janela rolante/destacada. */
    private void drawLivingBlock(Canvas canvas, String label,
                                 List<String> lines, float x, float y,
                                 float maxWidth, float unit, int alpha,
                                 int viewportLines, float offsetPx,
                                 int highlight, long elapsedMs,
                                 boolean first, float cardHeight,
                                 float textUnits, float labelH,
                                 float lineHeight) {
        // Card de vidro premium ocupando a altura repartida:
        // a coluna cheia nao tem preto morto entre blocos.
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xff0e0d0c);
        paint.setAlpha(alpha);
        canvas.drawRoundRect(x, y, x + maxWidth, y + cardHeight,
                7f * unit, 7f * unit, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1f * unit);
        paint.setColor(HAIRLINE);
        paint.setAlpha(alpha);
        canvas.drawRoundRect(x, y, x + maxWidth, y + cardHeight,
                7f * unit, 7f * unit, paint);
        paint.setStyle(Paint.Style.FILL);
        drawBlockLabel(canvas, label, x + 10f * unit,
                y + 4f * unit, maxWidth - 20f * unit, unit, alpha,
                elapsedMs, true);
        float top = y + labelH;
        float overflowPx = Math.max(0f,
                (lines.size() - viewportLines) * lineHeight);
        drawScrollingLines(canvas, lines, x + 10f * unit, top,
                maxWidth - 20f * unit,
                viewportLines, lineHeight, textUnits * unit, unit,
                alpha, offsetPx, overflowPx, highlight, elapsedMs);
    }

    /**
     * Rótulo dourado espaçado na inscrição do Argos, com
     * hairline separando os blocos (menos o primeiro, que
     * encosta na placa) e ponto dourado viajando nela.
     */
    private void drawBlockLabel(Canvas canvas, String label, float x,
                                float y, float maxWidth, float unit,
                                int alpha, long elapsedMs,
                                boolean first) {
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        if (!first) {
            paint.setColor(HAIRLINE);
            paint.setAlpha(alpha);
            canvas.drawRect(x, y - 7f * unit, x + maxWidth,
                    y - 6f * unit, paint);
            if (motionEnabled) {
                float phase = LivingColumn.phase(elapsedMs + 600L,
                        LivingColumn.SHINE_LOOP_MS);
                float dotX = x + maxWidth
                        * LivingColumn.shineCenter(phase);
                paint.setColor(GOLD);
                paint.setAlpha(Math.round(alpha * 0.75f
                        * LivingColumn.shineAlpha(phase)));
                canvas.drawCircle(
                        Math.max(x, Math.min(x + maxWidth, dotX)),
                        y - 6.5f * unit, 1.7f * unit, paint);
            }
        }
        // Marcador dourado curto antes do rótulo.
        paint.setColor(GOLD);
        paint.setAlpha(alpha);
        canvas.drawRect(x, y + 3f * unit, x + 3f * unit,
                y + 11f * unit, paint);
        paint.setTypeface(Typeface.create("sans-serif-medium",
                Typeface.NORMAL));
        paint.setLetterSpacing(0.14f);
        paint.setColor(GOLD);
        paint.setAlpha(alpha);
        paint.setTextAlign(Paint.Align.LEFT);
        // Rótulo inteiro encolhendo até o piso absoluto; truncar
        // sem "…" em silêncio (o comportamento antigo) acabou.
        float labelSize = 12.5f * unit;
        paint.setTextSize(labelSize);
        while (labelSize > 8.5f * unit
                && paint.measureText(label)
                        > maxWidth - 8f * unit) {
            labelSize = Math.max(8.5f * unit,
                    labelSize - 0.25f * unit);
            paint.setTextSize(labelSize);
        }
        String shown = label;
        if (paint.measureText(shown) > maxWidth - 8f * unit) {
            warnEllipsis(label);
            while (shown.length() > 1 && paint.measureText(
                    shown + "…") > maxWidth - 8f * unit) {
                shown = shown.substring(0, shown.length() - 1);
            }
            shown = shown + "…";
        }
        canvas.drawText(shown, x + 8f * unit, y + 11f * unit,
                paint);
        paint.setLetterSpacing(0f);
    }

    /**
     * Janela de linhas com rolagem suave, fade nas bordas
     * (quando há conteúdo escondido naquela direção), trilho
     * de progresso dourado e destaque opcional na linha ativa.
     * Só desenha as linhas dentro da janela; clip garante que
     * nada vaza para o bloco vizinho, o inset ou o vídeo.
     */
    private void drawScrollingLines(Canvas canvas, List<String> lines,
                                    float x, float top, float width,
                                    int viewportLines,
                                    float lineHeight, float textSize,
                                    float unit, int alpha,
                                    float offsetPx, float overflowPx,
                                    int highlight, long elapsedMs) {
        float bottom = top + viewportLines * lineHeight;
        int save = canvas.save();
        canvas.clipRect(x - 4f * unit, top, x + width, bottom);
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setTypeface(Typeface.create("sans-serif",
                Typeface.NORMAL));
        paint.setTextSize(textSize);
        paint.setLetterSpacing(0f);
        paint.setTextAlign(Paint.Align.LEFT);
        float pulse = motionEnabled
                ? LivingColumn.instructionPulse(elapsedMs) : 0f;
        for (int i = 0; i < lines.size(); i++) {
            float baseline = top + textSize * 0.92f
                    + i * lineHeight - offsetPx;
            if (baseline < top - lineHeight * 0.4f
                    || baseline > bottom + lineHeight * 0.6f) {
                continue;
            }
            if (i == highlight) {
                // Realce sutil viajando: fundo dourado
                // translúcido respirando + marcador à esquerda;
                // o texto ativo vai em branco, sempre legível.
                highlightRect.set(x - 4f * unit,
                        baseline - textSize * 0.98f,
                        x + width - 6f * unit,
                        baseline + textSize * 0.34f);
                paint.setColor(GOLD);
                paint.setAlpha(Math.round(alpha
                        * (0.14f + 0.16f * pulse)));
                canvas.drawRoundRect(highlightRect, 4f * unit,
                        4f * unit, paint);
                paint.setAlpha(alpha);
                canvas.drawRect(x - 4f * unit,
                        baseline - textSize * 0.98f,
                        x - 1.5f * unit,
                        baseline + textSize * 0.34f, paint);
                paint.setColor(Color.WHITE);
            } else {
                paint.setColor(BODY);
            }
            paint.setAlpha(alpha);
            canvas.drawText(lines.get(i), x, baseline, paint);
        }
        // Fade nas bordas só na direção em que há lista
        // escondida: a borda "respira" o conteúdo rolando.
        if (overflowPx > 0.5f) {
            paint.setColor(Color.BLACK);
            if (offsetPx > 0.5f) {
                for (int band = 0; band < 5; band++) {
                    paint.setAlpha(Math.round(alpha * 0.85f
                            * (1f - band / 5f)));
                    float bandTop = top + 14f * unit * band / 5f;
                    canvas.drawRect(x - 4f * unit, bandTop,
                            x + width,
                            top + 14f * unit * (band + 1) / 5f + 1f,
                            paint);
                }
            }
            if (offsetPx < overflowPx - 0.5f) {
                for (int band = 0; band < 5; band++) {
                    paint.setAlpha(Math.round(alpha * 0.85f
                            * (band / 5f)));
                    float bandTop = bottom - 14f * unit
                            + 14f * unit * band / 5f;
                    canvas.drawRect(x - 4f * unit, bandTop,
                            x + width,
                            bottom - 14f * unit
                                    + 14f * unit * (band + 1) / 5f
                                    + 1f,
                            paint);
                }
            }
        }
        canvas.restoreToCount(save);
        // Trilho de progresso do rolante na borda direita.
        if (overflowPx > 0.5f && lines.size() > viewportLines) {
            float trackX = x + width - 2.5f * unit;
            paint.setShader(null);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(HAIRLINE);
            paint.setAlpha(alpha);
            canvas.drawRoundRect(trackX, top,
                    trackX + 2.5f * unit, bottom, 1.25f * unit,
                    1.25f * unit, paint);
            float thumbHeight = Math.max(10f * unit,
                    (bottom - top) * viewportLines / lines.size());
            float thumbTop = top + (bottom - top - thumbHeight)
                    * Math.max(0f, Math.min(1f,
                            offsetPx / overflowPx));
            paint.setColor(GOLD);
            paint.setAlpha(alpha);
            canvas.drawRoundRect(trackX, thumbTop,
                    trackX + 2.5f * unit, thumbTop + thumbHeight,
                    1.25f * unit, 1.25f * unit, paint);
        }
    }

    /**
     * Placa unica DETALHES + validade para inset grande
     * (beta163, foto radar PR): uma placa premium ocupando a
     * area curta acima do quadro — DETALHES a esquerda e
     * VÁLIDO ATÉ a direita na mesma linha, data/restante
     * abaixo, barra dourada por ultimo, tudo inteiro e sem
     * sobreposicao. Substitui placa+validade empilhadas que
     * nao cabiam e se cruzavam.
     */
    private void drawHeaderValidityPlate(Canvas canvas, float x,
                                         float top, float width,
                                         float heightUnits,
                                         float unit, int alpha,
                                         long elapsedMs,
                                         long validUntil) {
        float bottom = top + heightUnits * unit;
        int save = canvas.save();
        canvas.clipRect(x, top, x + width, bottom);
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(PLATE_BOTTOM);
        paint.setAlpha(alpha);
        canvas.drawRoundRect(x, top, x + width, bottom,
                6f * unit, 6f * unit, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1f * unit);
        paint.setColor(HAIRLINE);
        paint.setAlpha(alpha);
        canvas.drawRoundRect(x, top, x + width, bottom,
                6f * unit, 6f * unit, paint);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(RED_DARK);
        paint.setAlpha(alpha);
        canvas.drawRect(x, top + 7f * unit, x + 3f * unit,
                bottom - 7f * unit, paint);
        float line1 = top + Math.min(20f,
                heightUnits * 0.42f) * unit;
        paint.setTypeface(Typeface.create("sans-serif-medium",
                Typeface.NORMAL));
        paint.setLetterSpacing(0.18f);
        paint.setTextSize(13f * unit);
        paint.setColor(GOLD);
        paint.setAlpha(alpha);
        paint.setTextAlign(Paint.Align.LEFT);
        canvas.drawText(COLUMN_HEADER_LABEL, x + 14f * unit,
                line1, paint);
        paint.setLetterSpacing(0.12f);
        paint.setTextSize(9.5f * unit);
        paint.setTextAlign(Paint.Align.RIGHT);
        canvas.drawText("VÁLIDO ATÉ", x + width - 12f * unit,
                line1, paint);
        paint.setLetterSpacing(0f);
        paint.setTextAlign(Paint.Align.LEFT);
        float dateBaseline = top + Math.min(38f,
                heightUnits * 0.74f) * unit;
        fittedText(canvas, validityLine(validUntil),
                x + 14f * unit, dateBaseline, 13.5f * unit, 9.5f,
                unit, BODY, false, alpha, width - 28f * unit);
        float barTop = bottom - 10f * unit;
        drawValidityBar(canvas, x + 14f * unit, barTop,
                width - 28f * unit, 5f * unit, unit, alpha,
                validUntil, elapsedMs);
        canvas.restoreToCount(save);
    }

    /**
     * Validade encaixada numa altura curta (beta163): rotulo,
     * data/restante e barra escalados para caber INTEIROS em
     * heightUnits, com respiro embaixo. A barra fica sempre
     * abaixo da data e acima do fim da area — nunca sobre
     * DETALHES, nunca cortada no topo, nunca sobre o inset.
     */
    private void drawValidityBlockFitted(Canvas canvas, float x,
                                         float y, float maxWidth,
                                         float unit, int alpha,
                                         long validUntil,
                                         long elapsedMs,
                                         float heightUnits) {
        float h = Math.max(14f, heightUnits);
        float labelBaseline = Math.min(11f, h * 0.34f);
        float dateBaseline = Math.min(27f, h * 0.72f);
        float barTop = Math.min(35f, h - 7f);
        float barHeight = Math.min(5f, Math.max(3f, h * 0.14f));
        if (barTop + barHeight > h - 1f) {
            barTop = h - 1f - barHeight;
        }
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(GOLD);
        paint.setAlpha(alpha);
        canvas.drawRect(x, y + (labelBaseline - 8f) * unit,
                x + 3f * unit, y + labelBaseline * unit, paint);
        paint.setTypeface(Typeface.create("sans-serif-medium",
                Typeface.NORMAL));
        paint.setLetterSpacing(0.14f);
        paint.setTextSize(Math.min(12.5f,
                Math.max(9f, h * 0.34f)) * unit);
        paint.setTextAlign(Paint.Align.LEFT);
        canvas.drawText("VÁLIDO ATÉ", x + 8f * unit,
                y + labelBaseline * unit, paint);
        paint.setLetterSpacing(0f);
        fittedText(canvas, validityLine(validUntil), x,
                y + dateBaseline * unit,
                Math.min(13.5f, Math.max(10f, h * 0.42f)) * unit,
                9.5f, unit, BODY, false, alpha, maxWidth);
        drawValidityBar(canvas, x, y + barTop * unit, maxWidth,
                barHeight * unit, unit, alpha, validUntil,
                elapsedMs);
    }

    /** Bloco de validade: data, tempo restante real e barra. */
    private void drawValidityBlock(Canvas canvas, float x, float y,
                                   float maxWidth, float unit,
                                   int alpha, long validUntil,
                                   long elapsedMs, boolean first,
                                   boolean compact) {
        drawBlockLabel(canvas, "VÁLIDO ATÉ", x, y, maxWidth, unit,
                alpha, elapsedMs, first);
        // Data + tempo restante real numa linha só, legível na
        // largura da coluna ("17/12 às 21:40 · restam 59 min")
        // encolhendo antes de elipsar o "restam".
        fittedText(canvas, validityLine(validUntil), x,
                y + (compact ? 27f : 32f) * unit,
                (compact ? 13.5f : 15f) * unit, 9.5f, unit, BODY,
                false, alpha, maxWidth);
        drawValidityBar(canvas, x,
                y + (compact ? 35f : 42f) * unit, maxWidth,
                (compact ? 5f : 6f) * unit, unit, alpha,
                validUntil, elapsedMs);
    }

    /**
     * Barra do tempo restante: preenchimento na fração REAL
     * entre o início (issuedAt, ou geração do boletim) e o
     * vencimento, com shimmer viajando dentro do preenchido e
     * ponto pulsando na ponta. Sem início real no protocolo, a
     * fração NÃO é inventada: só a trilha com shimmer contido
     * viajando — a data e o "restam" continuam dizendo o fato.
     */
    private void drawValidityBar(Canvas canvas, float x, float top,
                                 float width, float barHeight,
                                 float unit, int alpha,
                                 long validUntil, long elapsedMs) {
        long start = event.issuedAtEpochMs > 0
                ? event.issuedAtEpochMs
                : event.weatherGeneratedAtEpochMs;
        float fraction = LivingColumn.validityFraction(
                start, validUntil, System.currentTimeMillis());
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(HAIRLINE);
        paint.setAlpha(alpha);
        canvas.drawRoundRect(x, top, x + width, top + barHeight,
                barHeight / 2f, barHeight / 2f, paint);
        float phase = LivingColumn.phase(elapsedMs + 400L,
                LivingColumn.SHINE_LOOP_MS);
        if (Float.isNaN(fraction)) {
            if (motionEnabled) {
                float segment = width * 0.22f;
                float segmentX = x + width
                        * LivingColumn.shineCenter(phase)
                        - segment / 2f;
                paint.setColor(GOLD);
                paint.setAlpha(Math.round(alpha * 0.55f
                        * LivingColumn.shineAlpha(phase)));
                canvas.drawRoundRect(
                        Math.max(x, segmentX), top,
                        Math.min(x + width, segmentX + segment),
                        top + barHeight, barHeight / 2f,
                        barHeight / 2f, paint);
            }
            return;
        }
        float fillWidth = width * fraction;
        if (fillWidth <= 0f) return;
        int segments = 10;
        for (int i = 0; i < segments; i++) {
            float segmentLeft = x + fillWidth * i / segments;
            float segmentRight = x + fillWidth * (i + 1) / segments;
            paint.setColor(lerpColor(GOLD, GOLD_LIGHT,
                    i / (float) (segments - 1)));
            paint.setAlpha(alpha);
            canvas.drawRect(segmentLeft, top, segmentRight + 1f,
                    top + barHeight, paint);
        }
        // Pontas arredondadas do preenchimento.
        paint.setColor(GOLD);
        paint.setAlpha(alpha);
        canvas.drawCircle(x + barHeight / 2f, top + barHeight / 2f,
                barHeight / 2f, paint);
        if (motionEnabled) {
            float shimmer = width * 0.16f;
            float shimmerX = x + fillWidth
                    * LivingColumn.shineCenter(phase)
                    - shimmer / 2f;
            paint.setColor(Color.WHITE);
            paint.setAlpha(Math.round(alpha * 0.35f
                    * LivingColumn.shineAlpha(phase)));
            canvas.drawRect(Math.max(x, shimmerX), top,
                    Math.min(x + fillWidth, shimmerX + shimmer),
                    top + barHeight, paint);
            paint.setColor(GOLD_LIGHT);
            paint.setAlpha(Math.round(alpha
                    * (LivingColumn.tipHaloAlpha(elapsedMs)
                            + 0.4f)));
            canvas.drawCircle(x + fillWidth, top + barHeight / 2f,
                    barHeight * 0.85f
                            * LivingColumn.tipPulse(elapsedMs)
                            / 1.45f,
                    paint);
        }
        paint.setColor(GOLD_LIGHT);
        paint.setAlpha(alpha);
        canvas.drawCircle(x + fillWidth, top + barHeight / 2f,
                barHeight / 2f, paint);
    }

    /** "17/12 às 21:40 · restam 3 h 05 min" (cache por minuto). */
    private String validityLine(long validUntil) {
        long minute = System.currentTimeMillis() / 60_000L;
        if (minute != validityCacheMinute) {
            validityCacheMinute = minute;
            String remaining = remainingText(validUntil);
            validityLineCache = formatWhen(validUntil)
                    + (remaining.isEmpty() ? "" : " · " + remaining);
        }
        return validityLineCache;
    }

    /** Tempo restante real até o vencimento; vazio se vencido. */
    private static String remainingText(long validUntil) {
        long remainingMs = validUntil - System.currentTimeMillis();
        if (remainingMs <= 0) return "";
        long minutes = remainingMs / 60_000L;
        if (minutes < 1) return "restam menos de 1 min";
        if (minutes < 60) return "restam " + minutes + " min";
        long hours = minutes / 60;
        if (hours < 48) {
            return "restam " + hours + " h "
                    + String.format(Locale.ROOT, "%02d min",
                            minutes % 60);
        }
        return "restam " + (hours / 24) + " d " + (hours % 24)
                + " h";
    }

    /**
     * Quebra municípios/instruções em linhas na largura final da
     * coluna, em cache por evento/largura/modo — o loop vivo
     * redesenha a ~30 fps sem realocar texto.
     */
    private void ensureWrappedLines(float finalMaxWidth, float unit,
                                    float textUnits) {
        int widthKey = Math.round(finalMaxWidth)
                * 100 + Math.round(textUnits * 10f);
        if (wrappedEvent == event && wrappedWidthKey == widthKey) {
            return;
        }
        wrappedEvent = event;
        wrappedWidthKey = widthKey;
        float textSize = textUnits * unit;
        float wrapWidth = finalMaxWidth - 24f * unit;
        municipalityLines = event.municipalities.isEmpty()
                ? java.util.Collections.emptyList()
                : wrapLines(String.join(", ", event.municipalities),
                        wrapWidth, textSize);
        instructionLines = event.safetyInstructions.isEmpty()
                ? java.util.Collections.emptyList()
                : wrapLines(event.safetyInstructions, wrapWidth,
                        textSize);
        // Detalhe estruturado do fio (areas do CGE por estado,
        // infoDetail das infos): vira card da lateral, nunca
        // some atras do inset. Sem duplicar municipios.
        // Previsao premium: a lateral nasce do forecastJson
        // estruturado (linhas grandes hora a hora), nunca do
        // texto fio -- foto 2026-12-27 11:31 repetindo o resumo
        // antigo em blocao achatado.
        String detail = event.municipalities.isEmpty()
                && forecastHours().isEmpty()
                ? ArgosTarjaAdapter.infoDetail(event) : "";
        if (detail == null || detail.trim().isEmpty()) {
            detailLines = java.util.Collections.emptyList();
        } else {
            // Paragrafos do fio preservados: cada linha real
            // quebra na sua, nunca achatada num blocao so.
            detailLines = new ArrayList<>();
            for (String paragraph : detail.split("\n")) {
                if (!paragraph.trim().isEmpty()) {
                    detailLines.addAll(wrapLines(paragraph.trim(),
                            wrapWidth, textSize));
                }
            }
        }
    }

    /** Quebra por palavra (palavra maior que a linha é fatiada). */
    private List<String> wrapLines(String value, float maxWidth,
                                   float textSize) {
        paint.setTypeface(Typeface.create("sans-serif",
                Typeface.NORMAL));
        paint.setTextSize(textSize);
        paint.setLetterSpacing(0f);
        List<String> lines = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : value.split("\\s+")) {
            if (word.isEmpty()) continue;
            String candidate = line.length() == 0
                    ? word : line + " " + word;
            if (line.length() > 0
                    && paint.measureText(candidate) > maxWidth) {
                lines.add(line.toString());
                line = new StringBuilder();
                candidate = word;
            }
            while (paint.measureText(candidate) > maxWidth
                    && candidate.length() > 1) {
                int cut = candidate.length() - 1;
                while (cut > 1 && paint.measureText(
                        candidate.substring(0, cut)) > maxWidth) {
                    cut--;
                }
                lines.add(candidate.substring(0, cut));
                candidate = candidate.substring(cut);
            }
            line = new StringBuilder(candidate);
        }
        if (line.length() > 0) lines.add(line.toString());
        if (lines.isEmpty()) lines.add(value);
        return lines;
    }

    /** Horário de Brasília, como o relógio da tarja. */
    private static String formatWhen(long epochMs) {
        SimpleDateFormat format = new SimpleDateFormat(
                "dd/MM 'às' HH:mm", Locale.forLanguageTag("pt-BR"));
        format.setTimeZone(java.util.TimeZone.getTimeZone(
                "America/Sao_Paulo"));
        return format.format(new Date(epochMs));
    }

    /**
     * Reserva da Fase 0 (sem core/rota oficial) e conteúdo do host sob
     * a entrada oficial: chrome fiel ao real, escalado pela largura
     * do retângulo recebido (faixa inteira na reserva, 960x126 do
     * Handle no host).
     */
    private void drawTarja(Canvas canvas, float left, float top, float right,
                           float bottom, int alpha) {
        int clipSave = canvas.save();
        canvas.clipRect(left, top, right, bottom);
        float unit = (right - left) / 960f;
        float height = bottom - top;
        // Corpo preto OLED com filete vermelho-escuro à esquerda.
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.BLACK);
        paint.setAlpha(alpha);
        canvas.drawRect(left, top, right, bottom, paint);
        paint.setColor(RED_DARK);
        paint.setAlpha(alpha);
        canvas.drawRect(left, top, left + 3f * unit, bottom, paint);
        // Chuva do L inteiro também na faixa de baixo, atrás de
        // abas/texto/logo — só nesta tarja de reserva do host.
        // Na tarja oficial o fundo OLED opaco do core cobre o
        // fundo do host (verificado no pin: OledNewsChrome.base
        // preenche a faixa), então chuva atrás do texto/logo
        // dela exigiria flag/efeito no android-core; desenhar
        // por cima cobriria texto/logo e não é feito.
        if (ambientKind(event) == AmbientKind.RAIN) {
            drawRain(canvas, left, top, right, bottom, alpha, unit,
                    SystemClock.uptimeMillis());
        }

        // Duas abas vermelhas separadas no topo, como na tarja real:
        // severidade/categoria à esquerda e categoria à direita.
        float tabHeight = Math.min(26f * unit, height * 0.22f);
        tab(canvas, left + 8f * unit, top,
                headline().toUpperCase(Locale.ROOT), tabHeight, alpha, unit);
        String status = isMarketEvent(event) ? ""
                : isWeatherEvent(event) ? "AO VIVO"
                : ArgosTarjaAdapter.route(event).isInfoContent()
                        ? ArgosTarjaAdapter.entranceStatus(event)
                        : event.category.isEmpty() ? "ARGOS ORBIS"
                                : event.category
                                        .toUpperCase(Locale.ROOT);
        if (!status.isEmpty()
                && !status.equals(
                        headline().toUpperCase(Locale.ROOT))) {
            paint.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
            paint.setTextSize(13f * unit);
            float statusWidth = paint.measureText(status) + 28f * unit;
            tab(canvas, right - 8f * unit - statusWidth, top, status,
                    tabHeight, alpha, unit);
        }

        float pad = 18f * unit;
        float textWidth = right - left - pad * 2f - 150f * unit;
        float headlineY = top + tabHeight + height * 0.30f;
        text(canvas, isMarketEvent(event) ? "COTAÇÕES"
                        : ArgosTarjaAdapter.route(event)
                                        == ArgosTarjaAdapter.Route.INFO
                                ? ArgosTarjaAdapter.infoTitle(event)
                                : event.title,
                left + pad, headlineY, 24f * unit,
                Color.WHITE, true, alpha, textWidth);
        String detail = tarjaDetail();
        if (!detail.isEmpty()) {
            text(canvas, detail, left + pad, headlineY + 26f * unit,
                    14f * unit, BODY, false, alpha, textWidth);
        }

        // Rodapé: placa do relógio vermelho-escura + ticker, como o real.
        float footerTop = bottom - Math.min(32f * unit, height * 0.26f);
        paint.setColor(RED_DARK);
        paint.setAlpha(alpha);
        canvas.drawRect(left + 8f * unit, footerTop, left + 106f * unit, bottom, paint);
        String clock = new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date());
        paint.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        paint.setTextSize(18f * unit);
        paint.setColor(Color.WHITE);
        paint.setAlpha(alpha);
        paint.setTextAlign(Paint.Align.CENTER);
        canvas.drawText(clock, left + 57f * unit,
                footerTop + (bottom - footerTop) * 0.72f, paint);
        paint.setTextAlign(Paint.Align.LEFT);
        text(canvas, isMarketEvent(event) || event.ticker.isEmpty()
                        ? "Argos Orbis · argosorbis.com.br" : event.ticker,
                left + 118f * unit, footerTop + (bottom - footerTop) * 0.68f,
                14f * unit, Color.WHITE, false, alpha, right - left - 280f * unit);

        // Logo OFICIAL animado do core na ponta direita, no lugar e
        // tamanho dele na tarja (x=830..925, y=31..93 do canvas
        // virtual): olho dourado piscando e ponteiro girando, igual
        // ao overlay. Sem core/asset, nada é desenhado — nunca um
        // redesenho nosso da marca.
        int save = canvas.save();
        canvas.translate(left, top);
        canvas.scale(unit, unit);
        // Mesmo relógio da abertura e do corpo sísmico do core
        // (uptimeMillis): a fase da piscada e do ponteiro continua
        // sem salto quando a entrada termina e o corpo assume —
        // era exatamente aí que o logo trocava na beta90.
        ArgosTarjaAdapter.drawOfficialBrand(getContext(), canvas,
                SystemClock.uptimeMillis(), true, alpha);
        canvas.restoreToCount(save);
        canvas.restoreToCount(clipSave);
    }

    private void tab(Canvas canvas, float left, float top, String label,
                     float height, int alpha, float unit) {
        paint.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        paint.setTextSize(13f * unit);
        float width = paint.measureText(label) + 28f * unit;
        paint.setShader(new LinearGradient(left, top, left, top + height,
                RED_LIGHT, RED_DARK, Shader.TileMode.CLAMP));
        paint.setStyle(Paint.Style.FILL);
        paint.setAlpha(alpha);
        Path path = new Path();
        float radius = 6f * unit;
        path.moveTo(left, top + height);
        path.lineTo(left, top + radius);
        path.quadTo(left, top, left + radius, top);
        path.lineTo(left + width - radius, top);
        path.quadTo(left + width, top, left + width, top + radius);
        path.lineTo(left + width, top + height);
        path.close();
        canvas.drawPath(path, paint);
        paint.setShader(null);
        paint.setColor(Color.WHITE);
        paint.setAlpha(alpha);
        canvas.drawText(label, left + 14f * unit, top + height * 0.72f, paint);
    }

    /**
     * Texto da lateral que encolhe a fonte até o piso absoluto
     * (em unidades) antes de pensar em elipsar — o padrão dos
     * cards curtos aplicado aos irmãos de todas as categorias
     * (cotação, validade, fonte/meta, rodapés). "…" só no
     * último recurso e avisado no log, nunca em silêncio.
     * A tarja (pronta do core ou reserva do host) não usa isto:
     * ela é intocada.
     */
    private void fittedText(Canvas canvas, String value, float x,
                            float y, float size, float minSizeUnits,
                            float unit, int color, boolean bold,
                            int alpha, float maxWidth) {
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setTypeface(Typeface.create("sans-serif",
                bold ? Typeface.BOLD : Typeface.NORMAL));
        paint.setLetterSpacing(0f);
        float fitted = size;
        paint.setTextSize(fitted);
        while (fitted > minSizeUnits * unit && maxWidth > 0
                && paint.measureText(value) > maxWidth) {
            fitted = Math.max(minSizeUnits * unit,
                    fitted - 0.25f * unit);
            paint.setTextSize(fitted);
        }
        paint.setColor(color);
        paint.setAlpha(alpha);
        paint.setTextAlign(Paint.Align.LEFT);
        String shown = value;
        if (maxWidth > 0 && paint.measureText(shown) > maxWidth) {
            warnEllipsis(value);
            while (shown.length() > 1
                    && paint.measureText(shown + "…") > maxWidth) {
                shown = shown.substring(0, shown.length() - 1);
            }
            shown = shown + "…";
        }
        canvas.drawText(shown, x, y, paint);
    }

    private void text(Canvas canvas, String value, float x, float y, float size,
                      int color, boolean bold, int alpha, float maxWidth) {
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setTypeface(Typeface.create("sans-serif",
                bold ? Typeface.BOLD : Typeface.NORMAL));
        paint.setTextSize(size);
        paint.setLetterSpacing(0f);
        paint.setColor(color);
        paint.setAlpha(alpha);
        paint.setTextAlign(Paint.Align.LEFT);
        String shown = value;
        if (maxWidth > 0 && paint.measureText(shown) > maxWidth) {
            while (shown.length() > 1 && paint.measureText(shown + "…") > maxWidth) {
                shown = shown.substring(0, shown.length() - 1);
            }
            shown = shown + "…";
        }
        canvas.drawText(shown, x, y, paint);
    }
}
