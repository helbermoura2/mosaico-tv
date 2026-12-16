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
import java.util.Date;
import java.util.List;
import java.util.Locale;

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
 * 200x250 acima da tarja + a faixa — o resto do vídeo intacto.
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
 * Chuva/temperatura no L (2026-12-16): animação ambiente (gotas
 * na chuva, ondas de calor na temperatura) desenhada SOMENTE
 * dentro do retângulo da coluna lateral — nunca sobre o vídeo
 * nem em tela toda — e acima do inset quando há frame de
 * radar/satélite, que continua reservado e intocado com a meta
 * honesta do core. A tarja de temperatura é a pronta do core
 * (ArgosTarja.weather, restaurada na beta97: a fábrica já
 * existia no pin e o remetente já enviava os weather*; faltavam
 * parse/rota aqui). Sem apresentação oficial (build sem core
 * ou falha dele), o frame tardio aceito desenha no mesmo
 * retângulo de inset da lateral com fonte/área/hora reais do
 * meta; sem frame, sem inset e sem caixa preta. Animação
 * leve (~15 fps, poucos segmentos), para ao dispensar/terminar/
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
 * brilhante, respingo/névoa sutis, ~18 fps, sem alocação por
 * frame) na coluna inteira, atrás do conteúdo/inset/instrução, e
 * atrás do texto/logo na tarja de reserva do host. Limitação
 * verificada no pin do core: a tarja oficial pinta fundo OLED
 * opaco (OledNewsChrome.base) por cima do fundo do host, então
 * chuva atrás do texto/logo dela exigiria flag/efeito no
 * android-core (Monitor-Global) — fora desta PR; sobre a tarja
 * oficial não desenhamos, para nunca cobrir texto/logo.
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
    private static final int CARD_BG = 0xFF10161D;
    private static final int CARD_BORDER = 0xFF2A3542;
    private static final int CHANGE_UP = 0xFF2ECC71;
    private static final int CHANGE_DOWN = 0xFFFF526B;
    private static final int RAIN_BLUE = 0xFF7FB2E5;
    private static final int HEAT_AMBER = 0xFFFF9E45;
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

    /** Animação ambiente da lateral: gotas (chuva) ou calor. */
    enum AmbientKind { NONE, RAIN, HEAT }

    /**
     * Categoria -> animação da lateral. Chuva é "rain" (a rota de
     * sempre); temperatura/clima chega como "weather" (e aliases
     * defensivos). Qualquer outra categoria não anima a lateral.
     */
    static AmbientKind ambientKind(ArgosProtocol.Event event) {
        if (event == null || event.category == null) {
            return AmbientKind.NONE;
        }
        switch (event.category.trim().toLowerCase(Locale.ROOT)) {
            case "rain":
                return AmbientKind.RAIN;
            case "weather":
            case "temperature":
            case "temperatura":
            case "heat":
                return AmbientKind.HEAT;
            default:
                return AmbientKind.NONE;
        }
    }

    /** Cotação: dado de mercado presente ou categoria market. */
    static boolean isMarketEvent(ArgosProtocol.Event event) {
        return event != null && (event.market.present
                || "market".equalsIgnoreCase(
                        event.category == null ? ""
                                : event.category.trim()));
    }

    /**
     * Painel de status visível da lateral (placa de topo, blocos
     * municípios/instruções/validade e fonte no rodapé/meta):
     * só weather (temperatura) e
     * civil usam. As demais categorias já carregam fonte/status
     * na tarja pronta e/ou na meta honesta do inset (sísmico no
     * mapa, chuva/storm no frame, cotação no rodapé dos cards) —
     * repetir os blocos na coluna seria repetir a tarja, contra
     * a direção da lateral nova. Sem painel, a lateral fica com
     * frame/animação/cards e a instrução de dispensa.
     */
    static boolean usesVisibleLStatusPanel(
            ArgosProtocol.Event event) {
        if (event == null || isMarketEvent(event)) return false;
        if (ambientKind(event) == AmbientKind.HEAT) return true;
        ArgosTarjaAdapter.Route route =
                ArgosTarjaAdapter.route(event);
        return route == ArgosTarjaAdapter.Route.ENTRANCE_CIVIL_SEVERE
                || route
                        == ArgosTarjaAdapter.Route.ENTRANCE_CIVIL_EXTREME;
    }

    /** Fonte/emissor do evento, como veio; vazio sem atribuição. */
    static String columnSource(ArgosProtocol.Event event) {
        if (event == null) return "";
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
        long validUntil = event.civilExpiresEpochMs > 0
                ? event.civilExpiresEpochMs : event.expiresAtEpochMs;
        return !event.municipalities.isEmpty()
                || !event.safetyInstructions.isEmpty()
                || validUntil > 0
                || !columnSource(event).isEmpty();
    }

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private ArgosProtocol.Event event;
    private ArgosTarjaAdapter.Presentation presentation;
    private View officialTarja;
    private ValueAnimator tarjaRevealAnimator;
    private boolean tarjaExiting;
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
    /** Frame de animação ambiente agendado (chuva/temperatura). */
    private boolean ambientFrameScheduled;
    private long ambientScheduledAtMs;

    ArgosEventPanel(Context context) {
        super(context);
        setFocusable(false);
        setClickable(false);
        setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        // FrameLayout não desenha por padrão; coluna/reserva são nossas.
        setWillNotDraw(false);
    }

    void setEvent(ArgosProtocol.Event value) {
        setEvent(value, value != null && value.squeezes());
    }

    /**
     * effectiveSqueeze = o vídeo vai recolher de verdade (L do Argos
     * + ajuste local ligado). Decide a geometria do inset (coluna
     * do L x acima da tarja sobreposta) e do recorte; a reserva da
     * área é do adapter/bridge. Trocar de evento limpa o frame de
     * radar do anterior (stopTarja), sem vazar imagem entre eventos.
     */
    void setEvent(ArgosProtocol.Event value, boolean effectiveSqueeze) {
        event = value;
        this.effectiveSqueeze = effectiveSqueeze;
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
     * Primeiro frame exibido (mesmo frame do ACK_SHOWING): ancora a
     * entrada oficial e anima o wipe setReveal 0->1 em entranceMs.
     */
    void startTarjaPresentation() {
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
        ambientFrameScheduled = false;
        cancelTarjaRevealAnimator();
        if (presentation != null) presentation.setExiting();
    }

    /** Para e remove a tarja oficial atual (troca de evento/fim). */
    void stopTarja() {
        ambientFrameScheduled = false;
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
                && ambientKind(event) != AmbientKind.NONE;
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
                ambientKind(event) != AmbientKind.NONE,
                event.frameExpected || event.frameMeta.present,
                radarBitmap != null, officialMapShowing());
    }

    /** true com frame de animação ambiente agendado. */
    boolean ambientAnimationScheduled() {
        return ambientFrameScheduled;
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
        boolean ambient = ambientKind(event) != AmbientKind.NONE;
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
        if (previous != null && previous != bitmap) {
            previous.recycle();
        }
        invalidate();
    }

    /** Limpa o frame exibido (troca de evento/stop/detach). */
    private void clearRadarFrame() {
        Bitmap previous = radarBitmap;
        radarBitmap = null;
        radarAtEpochMs = 0L;
        radarMeta = null;
        fallbackFrame = false;
        if (previous != null) previous.recycle();
    }

    void setSqueeze(float value) {
        squeeze = clamp(value);
        if (squeeze <= 0f) ambientFrameScheduled = false;
        syncTarja();
        invalidate();
    }

    float squeeze() {
        return squeeze;
    }

    void setReveal(float value) {
        reveal = clamp(value);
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
        // Medir ANTES do layout manual: a tarja entra com
        // LayoutParams(0,0), então sem measure ela e o conteúdo dela
        // (filha MATCH_PARENT do BannerRevealLayout) ficam medidos
        // 0x0. A abertura oficial é desenhada pelo próprio layout a
        // partir dos bounds e aparecia; ao fim dela (seam aos
        // 3350 ms) quem desenha é o conteúdo 0x0 — a faixa ficava
        // preta vazia pelo resto da exibição (beta89 na TV).
        officialTarja.measure(
                MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(
                        tarjaHeight, MeasureSpec.EXACTLY));
        officialTarja.layout(0, tarjaTop, width, tarjaTop + tarjaHeight);
    }

    /**
     * Recorte da tarja oficial: a filha tem a largura toda e, com
     * inset, altura maior que a faixa — mas só pode pintar onde o
     * inset mora e na faixa de baixo. No L efetivo é a coluna da
     * direita (acima da tarja) + a faixa: sem o recorte, a área do
     * mapa cobriria o vídeo durante o recolhimento (a coluna ainda
     * abrindo) e na saída. Sobreposta com inset (regional/Brasil
     * em overlay, storm, civil rebaixado com radar) é só o
     * retângulo do inset — 200x250 virtuais ancorado em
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
        Path clip = new Path();
        if (effectiveSqueeze) {
            clip.addRect(new RectF(videoRight, 0f, width, videoBottom),
                    Path.Direction.CW);
        } else if (insetShowing()) {
            float unit = width / ArgosTarjaAdapter.DESIGN_WIDTH;
            float insetRight = ArgosTarjaAdapter.MAP_RIGHT_EDGE * unit;
            float insetLeft = insetRight - 200f * unit;
            float insetTop = stripTop - 250f * unit;
            clip.addRect(new RectF(insetLeft, insetTop,
                    insetRight, stripTop), Path.Direction.CW);
        }
        clip.addRect(new RectF(0f, stripTop, width, height),
                Path.Direction.CW);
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
            maybeScheduleAmbient();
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
        if (ambientKind(event) == AmbientKind.HEAT) {
            return "TEMPERATURA";
        }
        switch (ArgosTarjaAdapter.route(event)) {
            case ENTRANCE_CIVIL_EXTREME: return "ALERTA EXTREMO";
            case ENTRANCE_CIVIL_SEVERE: return "ALERTA SEVERO";
            case ENTRANCE_RAIN: return "CHUVA";
            case ENTRANCE_MARKET: return "COTAÇÕES";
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
     * é cortado no limite.
     *
     * Com inset (mapa oficial da Fase 3 ou radar da rodada 2), o
     * quadro oficial de 200x250 encosta na tarja e a instrução
     * mora logo acima dele, alinhada com ele; o espaço acima da
     * instrução recebe a placa, os mesmos blocos (municípios,
     * instruções, validade) cortados no limite e o meta da
     * fonte reservado, sem encostar nela.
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
        float pad = (insetShowing() ? 12f : 18f) * unit;
        float x = left + pad;
        float maxWidth = right - x - pad;
        if (maxWidth < 40f * unit) return; // recolhendo: sem texto espremido

        float y = top + 24f * unit;
        float instructionTop;
        float instructionBottom;
        float contentBottom;
        // Teto da animação ambiente: calor para acima do inset
        // (nunca por cima dele); chuva ocupa a coluna INTEIRA do
        // L (beta97), atrás do conteúdo/instrução e atrás do
        // inset — quem desenha o inset (core, reserva do host ou
        // placeholder) pinta depois e cobre as gotas atrás dele,
        // sem gota sobre o mapa/meta.
        float ambientBottom = bottom;
        if (insetShowing()) {
            // Espaço do frame/mapa reservado e intocado: conteúdo
            // e instrução param acima do quadro (limite =
            // mapInstructionTop - 12), nenhum texto da coluna é
            // desenhado por cima do inset, e a meta honesta da
            // imagem (fonte/hora, desenhada pelo core dentro do
            // quadro) permanece visível — ela não está na tarja.
            float stripTop = getHeight() - stripHeight(getWidth())
                    * Math.max(squeeze, reveal);
            float mapTop = stripTop
                    - ArgosTarjaAdapter.MAP_SPACE * unit;
            if (ambientKind(event) != AmbientKind.RAIN) {
                ambientBottom = mapTop;
            }
            instructionBottom = mapTop - 10f * unit;
            instructionTop = instructionBottom - 38f * unit;
            contentBottom = instructionTop - 12f * unit;
        } else {
            // Bloco da instrução reservado no rodapé; o conteúdo
            // para antes dele, nunca por cima.
            instructionTop = bottom - 54f * unit;
            instructionBottom = bottom - 16f * unit;
            contentBottom = instructionTop - 18f * unit;
        }

        // Painel de status com conteúdo próprio ganha a placa de
        // topo e, havendo fonte real, o meta reservado no
        // rodapé: o limite do conteúdo encolhe para a atribuição
        // nunca ser o que cai fora no corte (antes ela abria a
        // coluna por isso; agora o rodapé reserva o lugar dela).
        boolean statusPanel = !event.market.present
                && usesVisibleLStatusPanel(event)
                && hasVisibleColumnContent(event);
        String sourceMeta = statusPanel ? sourceMetaLine(event) : "";
        if (!sourceMeta.isEmpty()) {
            contentBottom -= 26f * unit;
        }

        // Chuva/temperatura: gotas/calor só dentro da coluna
        // (clip no retângulo dela; chuva na coluna inteira,
        // calor acima do inset), atrás do conteúdo — nunca
        // sobre o vídeo nem em tela toda.
        drawAmbient(canvas, left, top, right, ambientBottom,
                alpha, unit);
        if (event.market.present) {
            // Cotação: a lateral é o painel estilo CNN Money;
            // os blocos genéricos (fonte/validade) não entram —
            // fonte/horário do mercado vão no rodapé dos cards.
            drawMarketCards(canvas, x, y, maxWidth, unit, alpha,
                    contentBottom);
        } else if (statusPanel) {
            // Painel de status da lateral: só weather/civil, sob
            // a placa de topo; fonte só no rodapé/meta.
            float headerTop = top + 12f * unit;
            drawColumnHeader(canvas, x, headerTop, maxWidth,
                    unit, alpha);
            drawColumnContent(canvas, x, headerTop + 42f * unit,
                    maxWidth, unit, alpha, contentBottom);
            if (!sourceMeta.isEmpty()) {
                drawSourceMeta(canvas, sourceMeta, x,
                        instructionTop, maxWidth, unit, alpha);
            }
        }
        // Demais categorias: sem painel de status na lateral —
        // fonte/status já estão na tarja pronta e/ou na meta do
        // inset; a coluna fica com frame/animação e a instrução.
        if (!insetShowing() || instructionTop > top + 10f * unit) {
            drawInstruction(canvas, x, instructionTop, maxWidth,
                    instructionBottom, alpha, unit);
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

    /**
     * Painel de cotações da lateral, estilo CNN Money: coluna
     * escura, um card por ativo com nome, valor grande, variação
     * colorida com ▲/▼ e mini gráfico de linha quando a série
     * real veio (sem série ou série de 1 ponto = sem gráfico,
     * nunca linha inventada). Rodapé com fonte/horário do
     * mercado quando vierem. Sem repetir "COTAÇÕES", selo ou
     * AO VIVO — isso mora só na tarja de baixo. Card que não
     * cabe antes do limite (instrução/inset) não é desenhado.
     */
    private void drawMarketCards(Canvas canvas, float x, float y,
                                 float maxWidth, float unit, int alpha,
                                 float limitY) {
        ArgosProtocol.Market market = event.market;
        boolean footer = !market.source.isEmpty()
                || market.asOfEpochMs > 0;
        float footerHeight = footer ? 24f * unit : 0f;
        float gap = 8f * unit;
        int count = market.size();
        float available = limitY - y - footerHeight;
        if (available < 36f * unit) return;
        float cardHeight = Math.min(92f * unit,
                (available - gap * (count - 1)) / count);
        if (cardHeight < 36f * unit) {
            // Espaço curto (ex.: inset reservado): só os cards
            // inteiros que cabem, sem espremer nem sobrepor.
            cardHeight = 44f * unit;
            count = Math.max(0, (int) ((available + gap)
                    / (cardHeight + gap)));
        }
        float cardY = y;
        for (int i = 0; i < count; i++) {
            drawMarketCard(canvas, market, i, x, cardY, maxWidth,
                    cardHeight, unit, alpha);
            cardY += cardHeight + gap;
        }
        if (footer) {
            StringBuilder line = new StringBuilder();
            if (!market.source.isEmpty()) line.append(market.source);
            if (market.asOfEpochMs > 0) {
                if (line.length() > 0) line.append(" · ");
                line.append(formatTime(market.asOfEpochMs));
            }
            text(canvas, line.toString(), x,
                    limitY - 6f * unit, 11f * unit, GOLD,
                    false, alpha, maxWidth);
        }
    }

    private void drawMarketCard(Canvas canvas,
                                ArgosProtocol.Market market, int index,
                                float x, float y, float width,
                                float height, float unit, int alpha) {
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(CARD_BG);
        paint.setAlpha(alpha);
        canvas.drawRoundRect(x, y, x + width, y + height,
                8f * unit, 8f * unit, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(1f * unit);
        paint.setColor(CARD_BORDER);
        paint.setAlpha(alpha);
        canvas.drawRoundRect(x, y, x + width, y + height,
                8f * unit, 8f * unit, paint);
        paint.setStyle(Paint.Style.FILL);

        float pad = 12f * unit;
        String change = market.changes.get(index);
        int direction = changeDirection(change);
        int changeColor = direction > 0 ? CHANGE_UP
                : direction < 0 ? CHANGE_DOWN : BODY;
        // Nome do ativo (como veio, em caixa alta de painel) e
        // variação colorida à direita, na mesma linha.
        float changeWidth = 0f;
        if (!change.isEmpty()) {
            String shown = changeLabel(change, direction);
            paint.setTypeface(Typeface.create("sans-serif",
                    Typeface.BOLD));
            paint.setTextSize(13f * unit);
            changeWidth = Math.min(paint.measureText(shown),
                    width * 0.48f);
            text(canvas, shown, x + width - pad - changeWidth,
                    y + 20f * unit, 13f * unit, changeColor,
                    true, alpha, width * 0.48f);
        }
        text(canvas, market.labels.get(index)
                        .toUpperCase(Locale.ROOT),
                x + pad, y + 20f * unit, 11.5f * unit, GOLD,
                true, alpha, width - pad * 2f - changeWidth
                        - (changeWidth > 0 ? 8f * unit : 0f));
        // Valor grande embaixo, à esquerda; mini gráfico à
        // direita dele quando há série real com 2+ pontos.
        List<Double> series = market.series.get(index);
        boolean graph = series.size() >= 2;
        float valueWidth = graph ? width * 0.52f : width - pad * 2f;
        text(canvas, market.values.get(index), x + pad,
                y + height - 12f * unit, 21f * unit, Color.WHITE,
                true, alpha, valueWidth);
        if (graph) {
            drawSparkline(canvas, series,
                    x + width * 0.58f, y + height - 34f * unit,
                    x + width - pad, y + height - 10f * unit,
                    unit, alpha, direction);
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

    private void drawSparkline(Canvas canvas, List<Double> series,
                               float left, float top, float right,
                               float bottom, float unit, int alpha,
                               int direction) {
        List<float[]> points = sparklinePoints(
                series, left, top, right, bottom);
        if (points.size() < 2) return;
        double trend = series.get(series.size() - 1) - series.get(0);
        int color = direction != 0
                ? (direction > 0 ? CHANGE_UP : CHANGE_DOWN)
                : trend > 0 ? CHANGE_UP
                        : trend < 0 ? CHANGE_DOWN : BODY;
        Path path = new Path();
        path.moveTo(points.get(0)[0], points.get(0)[1]);
        for (int i = 1; i < points.size(); i++) {
            path.lineTo(points.get(i)[0], points.get(i)[1]);
        }
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2f * unit);
        paint.setStrokeJoin(Paint.Join.ROUND);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setColor(color);
        paint.setAlpha(alpha);
        canvas.drawPath(path, paint);
        paint.setStyle(Paint.Style.FILL);
        float[] last = points.get(points.size() - 1);
        canvas.drawCircle(last[0], last[1], 2.5f * unit, paint);
    }

    /**
     * Segmentos da animação ambiente, todos dentro do retângulo
     * da coluna recebido — é o que garante gotas/calor nunca
     * sobre o vídeo. Determinístico por índice+relógio, sem
     * estado entre frames. Helper puro (calor desenha daqui;
     * chuva desenha das partículas pré-alocadas, sem esta
     * lista, para não alocar por frame).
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
        // Calor: ondas verticais subindo, amplitude contida.
        int columns = 5;
        int steps = 8;
        float amplitude = 4f * unit;
        for (int i = 0; i < columns; i++) {
            float cx = left + width * (i + 0.5f) / columns;
            float previousX = 0f;
            float previousY = 0f;
            for (int step = 0; step <= steps; step++) {
                float y = bottom - height * step / steps;
                float x = cx + (float) Math.sin(
                        (bottom - y) / (28f * unit)
                                + nowMs / 450.0 + i * 1.7)
                        * amplitude;
                x = Math.max(left + 1f * unit,
                        Math.min(right - 1f * unit, x));
                if (step > 0) {
                    segments.add(new float[]{previousX, previousY,
                            x, y});
                }
                previousX = x;
                previousY = y;
            }
        }
        return segments;
    }

    private static float fraction(double value) {
        return (float) (value - Math.floor(value));
    }

    /**
     * Gotas/calor atrás do conteúdo da coluna, com clip no
     * retângulo dela: mesmo se um segmento encostar na borda,
     * nada pinta fora da lateral. Chuva usa as partículas
     * pré-alocadas (drawRain, sem alocação por frame); calor
     * segue nos segmentos determinísticos de sempre.
     */
    private void drawAmbient(Canvas canvas, float left, float top,
                             float right, float bottom, int alpha,
                             float unit) {
        AmbientKind kind = ambientKind(event);
        if (kind == AmbientKind.NONE) return;
        if (kind == AmbientKind.RAIN) {
            drawRain(canvas, left, top, right, bottom, alpha, unit,
                    SystemClock.uptimeMillis());
            return;
        }
        List<float[]> segments = ambientSegments(kind, left, top,
                right, bottom, unit, SystemClock.uptimeMillis());
        if (segments.isEmpty()) return;
        int save = canvas.save();
        canvas.clipRect(left, top, right, bottom);
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeCap(Paint.Cap.ROUND);
        paint.setStrokeWidth(2.5f * unit);
        paint.setColor(HEAT_AMBER);
        paint.setAlpha(Math.round(alpha * 0.32f));
        for (float[] segment : segments) {
            canvas.drawLine(segment[0], segment[1],
                    segment[2], segment[3], paint);
        }
        paint.setStyle(Paint.Style.FILL);
        canvas.restoreToCount(save);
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
        for (int i = 0; i < RAIN_PARTICLES; i++) {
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
     * Agenda o próximo frame da animação ambiente (~18 fps) só
     * com o L aberto em chuva/temperatura, anexado à janela e
     * sem redução de efeitos do sistema. Dispensa/saída
     * (beginTarjaExit), troca de evento, detach e squeeze 0
     * desligam a flag e o loop não se reagenda.
     */
    private void maybeScheduleAmbient() {
        if (ambientKind(event) == AmbientKind.NONE
                || !effectiveSqueeze || squeeze <= 0.05f
                || tarjaExiting || !isAttachedToWindow()
                || !animationsEnabled()) {
            ambientFrameScheduled = false;
            return;
        }
        // Um agendamento por janela: os invalidates do grau do
        // L (600 ms a 60 fps) não viram dezenas de loops.
        long now = SystemClock.uptimeMillis();
        if (ambientFrameScheduled
                && now - ambientScheduledAtMs < 55L) {
            return;
        }
        ambientFrameScheduled = true;
        ambientScheduledAtMs = now;
        postInvalidateDelayed(55L);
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
     * frame real no retângulo 200x250 de sempre,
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
        float insetLeft = insetRight - 200f * unit;
        float insetBottom = stripTop;
        float insetTop = insetBottom - 250f * unit;
        int save = canvas.save();
        canvas.clipRect(insetLeft, insetTop, insetRight, insetBottom);
        // Recorte central do Bitmap para preencher 200x250 sem
        // distorcer o radar/satélite.
        float targetAspect = 200f / 250f;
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
            StringBuilder meta = new StringBuilder(radarMeta.source);
            if (!radarMeta.scopeName.isEmpty()) {
                meta.append(" · ").append(radarMeta.scopeName);
            }
            meta.append(" · ").append(formatTime(radarMeta.atEpochMs));
            if (radarMeta.partialCoverage) {
                meta.append(" · parcial");
            }
            text(canvas, meta.toString(), insetLeft + 8f * unit,
                    insetBottom - 8f * unit, 10.5f * unit,
                    Color.WHITE, false, alpha, 184f * unit);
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
     * Placeholder honesto do host (beta97): chuva esperando o
     * frame tardio (frameExpected/meta) sem reserva do core, no
     * mesmo retângulo 200x250 do inset. Só afirma a espera —
     * fonte/área/hora só aparecem se a meta real já veio no
     * SHOW_EVENT; nada é inventado e nenhuma imagem falsa é
     * desenhada. O frame tardio troca isto pelo inset de
     * reserva com a imagem e a meta dele.
     */
    private void drawHostPlaceholderInset(Canvas canvas, int alpha,
                                          float unit) {
        float stripTop = getHeight() - stripHeight(getWidth())
                * Math.max(squeeze, reveal);
        float insetRight = ArgosTarjaAdapter.MAP_RIGHT_EDGE * unit;
        float insetLeft = insetRight - 200f * unit;
        float insetBottom = stripTop;
        float insetTop = insetBottom - 250f * unit;
        int save = canvas.save();
        canvas.clipRect(insetLeft, insetTop, insetRight, insetBottom);
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFF0B1118);
        paint.setAlpha(alpha);
        canvas.drawRect(insetLeft, insetTop, insetRight,
                insetBottom, paint);
        // Animação ambiente de fundo também no placeholder
        // (gotas na chuva, calor na temperatura), atrás dos
        // textos e contida no retângulo do inset.
        drawAmbient(canvas, insetLeft, insetTop, insetRight,
                insetBottom, alpha, unit);
        paint.setColor(Color.BLACK);
        paint.setAlpha(Math.round(alpha * 0.72f));
        canvas.drawRect(insetLeft, insetTop, insetRight,
                insetTop + 26f * unit, paint);
        text(canvas, "MAPA METEOROLÓGICO", insetLeft + 8f * unit,
                insetTop + 17f * unit, 11f * unit, Color.WHITE,
                true, alpha, 184f * unit);
        text(canvas, "Aguardando frame do radar…",
                insetLeft + 8f * unit,
                insetTop + 132f * unit, 13f * unit, BODY,
                false, alpha, 184f * unit);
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
            float metaTop = insetBottom - 26f * unit;
            paint.setColor(Color.BLACK);
            paint.setAlpha(Math.round(alpha * 0.72f));
            canvas.drawRect(insetLeft, metaTop, insetRight,
                    insetBottom, paint);
            text(canvas, meta.toString(), insetLeft + 8f * unit,
                    insetBottom - 8f * unit, 10.5f * unit,
                    Color.WHITE, false, alpha, 184f * unit);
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
     * Placa de topo da coluna (30 virtuais): gradiente escuro do
     * rodapé oficial sobre o preto OLED, borda hairline, acento
     * vermelho-escuro à esquerda (o filete da tarja, sem virar
     * selo), "DETALHES" dourado na tipografia de inscrição do
     * Argos (sans-serif-medium espaçada) e filete dourado curto
     * sobre a hairline da base. Sem título/selo/status da tarja
     * repetidos e sem logo — o logo oficial mora só nela.
     */
    private void drawColumnHeader(Canvas canvas, float x, float top,
                                  float width, float unit, int alpha) {
        float bottom = top + 30f * unit;
        // Recortada à própria placa: durante o recolhimento a
        // coluna ainda é estreita e nada da placa vaza dela.
        int save = canvas.save();
        canvas.clipRect(x, top, x + width, bottom);
        paint.setShader(new LinearGradient(x, top, x, bottom,
                PLATE_TOP, PLATE_BOTTOM, Shader.TileMode.CLAMP));
        paint.setStyle(Paint.Style.FILL);
        paint.setAlpha(alpha);
        canvas.drawRoundRect(x, top, x + width, bottom,
                6f * unit, 6f * unit, paint);
        paint.setShader(null);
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
        // Hairline da base com o filete dourado curto à esquerda.
        paint.setColor(HAIRLINE);
        paint.setAlpha(alpha);
        canvas.drawRect(x + 14f * unit, bottom - 6f * unit,
                x + width - 14f * unit, bottom - 5f * unit, paint);
        paint.setColor(GOLD);
        paint.setAlpha(alpha);
        canvas.drawRect(x + 14f * unit, bottom - 6f * unit,
                x + 50f * unit, bottom - 4.8f * unit, paint);
        // Rótulo na inscrição do Argos; espaçamento zerado ao
        // sair para não vazar para o resto do desenho.
        paint.setTypeface(Typeface.create("sans-serif-medium",
                Typeface.NORMAL));
        paint.setTextSize(12.5f * unit);
        paint.setLetterSpacing(0.22f);
        paint.setColor(GOLD);
        paint.setAlpha(alpha);
        paint.setTextAlign(Paint.Align.LEFT);
        canvas.drawText(COLUMN_HEADER_LABEL, x + 14f * unit,
                top + 19.5f * unit, paint);
        paint.setLetterSpacing(0f);
        canvas.restoreToCount(save);
    }

    /**
     * Fonte integrada ao rodapé/meta da coluna: hairline e uma
     * linha mute discreta ("Fonte: …") logo acima da instrução
     * de dispensa, no espaço que drawSideColumn reservou — a
     * atribuição aparece sempre que o painel aparece, sem
     * bloco "FONTE" solto no topo e sem repetir a tarja.
     */
    private void drawSourceMeta(Canvas canvas, String line, float x,
                                float instructionTop, float maxWidth,
                                float unit, int alpha) {
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(HAIRLINE);
        paint.setAlpha(alpha);
        canvas.drawRect(x, instructionTop - 22f * unit,
                x + maxWidth, instructionTop - 21f * unit, paint);
        text(canvas, line, x, instructionTop - 9f * unit,
                11f * unit, MUTE, false, alpha, maxWidth);
    }

    /**
     * Blocos rotulados do painel de status da coluna (só
     * weather/civil), sob a placa de topo e só com o que a
     * tarja não mostra inteiro: municípios afetados (lista
     * completa, sem o "+3" da tarja), instruções de segurança
     * e validade, separados por hairline. Sem mensagem (já
     * está na tarja), sem onde/quando resumidos e sem bloco de
     * fonte — a fonte mora no rodapé/meta reservado acima da
     * instrução (drawSourceMeta), então com inset o espaço
     * curto acima do quadro corta o conteúdo longo no limite,
     * nunca a atribuição. Devolve o y após o último bloco;
     * bloco que não cabe antes do limite não é desenhado
     * (labeledBlock corta as linhas no limite).
     */
    private float drawColumnContent(Canvas canvas, float x, float y,
                                    float maxWidth, float unit, int alpha,
                                    float limitY) {
        boolean first = true;
        if (!event.municipalities.isEmpty()) {
            y = labeledBlock(canvas, "MUNICÍPIOS AFETADOS",
                    String.join(", ", event.municipalities), x, y,
                    maxWidth, unit, alpha, limitY, 12, first);
            first = false;
        }
        if (!event.safetyInstructions.isEmpty()) {
            y = labeledBlock(canvas, "INSTRUÇÕES DE SEGURANÇA",
                    event.safetyInstructions, x, y,
                    maxWidth, unit, alpha, limitY, 8, first);
            first = false;
        }
        // Validade civil vem em civilExpiresEpochMs (é a que a
        // tarja pronta recebe); expiresAtEpochMs é a genérica.
        long validUntil = event.civilExpiresEpochMs > 0
                ? event.civilExpiresEpochMs : event.expiresAtEpochMs;
        if (validUntil > 0) {
            y = labeledBlock(canvas, "VÁLIDO ATÉ",
                    formatWhen(validUntil), x, y,
                    maxWidth, unit, alpha, limitY, 2, first);
        }
        return y;
    }

    /** Bloco da instrução de dispensa, o mesmo com e sem mapa. */
    private void drawInstruction(Canvas canvas, float x, float top,
                                 float width, float bottom, int alpha,
                                 float unit) {
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFF160C0E);
        paint.setAlpha(alpha);
        canvas.drawRoundRect(x, top, x + width, bottom,
                6f * unit, 6f * unit, paint);
        paint.setColor(GOLD);
        paint.setAlpha(alpha);
        canvas.drawRect(x, top + 8f * unit,
                x + 2.5f * unit, bottom - 8f * unit, paint);
        text(canvas, "Voltar ou OK dispensa", x + 14f * unit,
                top + 24f * unit, 12.5f * unit, GOLD,
                false, alpha, width - 20f * unit);
    }

    /**
     * Rótulo dourado espaçado na inscrição do Argos + valor na
     * regular oficial, com hairline separando os blocos (menos
     * o primeiro, que encosta na placa de topo); devolve o y do
     * próximo bloco, ou além do limite se não couber (o chamador
     * para de empilhar em vez de desenhar por cima do meta da
     * fonte/instrução).
     */
    private float labeledBlock(Canvas canvas, String label, String value,
                               float x, float y, float maxWidth, float unit,
                               int alpha, float limitY, int maxLines,
                               boolean first) {
        // Linhas que cabem antes do limite (baseline da primeira
        // em y+30, passo de 14.5*1.35): bloco sem nenhuma linha
        // inteira não desenha nem o rótulo nem a hairline.
        float lineHeight = 14.5f * unit * 1.35f;
        int fitLines = 1 + (int) ((limitY - 4f * unit
                - (y + 30f * unit)) / lineHeight);
        if (fitLines < 1) return limitY + 1f;
        if (!first) {
            paint.setShader(null);
            paint.setStyle(Paint.Style.FILL);
            paint.setColor(HAIRLINE);
            paint.setAlpha(alpha);
            canvas.drawRect(x, y - 13f * unit, x + maxWidth,
                    y - 12f * unit, paint);
        }
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setTypeface(Typeface.create("sans-serif-medium",
                Typeface.NORMAL));
        paint.setTextSize(10.5f * unit);
        paint.setLetterSpacing(0.14f);
        paint.setColor(GOLD);
        paint.setAlpha(alpha);
        paint.setTextAlign(Paint.Align.LEFT);
        String shown = label;
        while (shown.length() > 1
                && paint.measureText(shown) > maxWidth) {
            shown = shown.substring(0, shown.length() - 1);
        }
        canvas.drawText(shown, x, y + 11f * unit, paint);
        paint.setLetterSpacing(0f);
        float valueY = wrappedText(canvas, value, x, y + 30f * unit,
                14.5f * unit, BODY, false, alpha, maxWidth,
                Math.min(maxLines, fitLines));
        return valueY + 14f * unit;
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
                : ambientKind(event) == AmbientKind.HEAT ? "AO VIVO"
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
        text(canvas, isMarketEvent(event) ? "COTAÇÕES" : event.title,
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

    /** Quebra em linhas por palavra; devolve o y abaixo da última linha. */
    private float wrappedText(Canvas canvas, String value, float x, float y,
                              float size, int color, boolean bold, int alpha,
                              float maxWidth, int maxLines) {
        paint.setTypeface(Typeface.create("sans-serif",
                bold ? Typeface.BOLD : Typeface.NORMAL));
        paint.setTextSize(size);
        List<String> lines = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : value.split("\\s+")) {
            String candidate = line.length() == 0 ? word : line + " " + word;
            if (line.length() > 0 && paint.measureText(candidate) > maxWidth) {
                lines.add(line.toString());
                line = new StringBuilder(word);
                if (lines.size() == maxLines) break;
            } else {
                line = new StringBuilder(candidate);
            }
        }
        if (lines.size() < maxLines && line.length() > 0) {
            lines.add(line.toString());
        }
        float lineHeight = size * 1.35f;
        for (String shown : lines) {
            text(canvas, shown, x, y, size, color, bold, alpha, maxWidth);
            y += lineHeight;
        }
        return y;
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
