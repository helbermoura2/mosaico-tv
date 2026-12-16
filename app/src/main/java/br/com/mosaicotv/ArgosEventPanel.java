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
 * Coluna com inset: selo no topo, instrução no rodapé do bloco do
 * selo (o quadro encosta na tarja, sem espaço embaixo dele) e o
 * inset oficial embaixo; sem inset, a coluna de texto diagramada
 * de sempre. Sem ducking: volume intacto.
 *
 * Rodada 2: o frame de radar chega tarde por setRadarFrame, fora
 * de banda. Antes dele, com meta presente, o inset reservado é o
 * placeholder do core; sem meta, nada muda. Last-good por evento:
 * só entra frame com at >= o exibido, troca sem re-entrada, o
 * Bitmap antigo é reciclado após a troca e tudo limpa na troca de
 * evento, no stop e no detach. Frame velho, de outro evento ou
 * recusado pelo core é descartado (reciclado) sem apagar o bom.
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
    private static final int SEVERE = 0xFFFF526B;
    private static final int BODY = 0xFFDBE5ED;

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
        cancelTarjaRevealAnimator();
        if (presentation != null) presentation.setExiting();
    }

    /** Para e remove a tarja oficial atual (troca de evento/fim). */
    void stopTarja() {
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

    /** true quando há inset reservado (mapa oficial ou radar). */
    boolean insetShowing() {
        return officialMapShowing();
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
     * com at >= o já exibido e se o core aceitar no inset; velho,
     * de outro evento, sem meta ou recusado é descartado sem apagar
     * o bom nem disparar re-entrada. A posse do Bitmap é sempre do
     * painel: descartado é reciclado aqui, aceito recicla o antigo
     * após a troca. Devolve true se o frame passou a ser o exibido.
     */
    boolean setRadarFrame(String eventId, Bitmap bitmap,
                          ArgosProtocol.FrameMeta meta) {
        if (bitmap == null) return false;
        boolean current = event != null && eventId != null
                && eventId.equals(event.eventId);
        if (!current || meta == null || !meta.present
                || bitmap.isRecycled()
                || (radarBitmap != null
                        && meta.atEpochMs < radarAtEpochMs)) {
            if (bitmap != radarBitmap) bitmap.recycle();
            return false;
        }
        if (!ArgosTarjaAdapter.setRadarFrame(presentation, bitmap, meta)) {
            if (bitmap != radarBitmap) bitmap.recycle();
            return false;
        }
        Bitmap previous = radarBitmap;
        radarBitmap = bitmap;
        radarAtEpochMs = meta.atEpochMs;
        if (previous != null && previous != bitmap) {
            previous.recycle();
        }
        invalidate();
        return true;
    }

    /** Limpa o frame exibido (troca de evento/stop/detach). */
    private void clearRadarFrame() {
        Bitmap previous = radarBitmap;
        radarBitmap = null;
        radarAtEpochMs = 0L;
        if (previous != null) previous.recycle();
    }

    void setSqueeze(float value) {
        squeeze = clamp(value);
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
        switch (ArgosTarjaAdapter.route(event)) {
            case ENTRANCE_CIVIL_EXTREME: return "ALERTA EXTREMO";
            case ENTRANCE_CIVIL_SEVERE: return "ALERTA SEVERO";
            case ENTRANCE_RAIN: return "CHUVA";
            default: break;
        }
        if (!event.severity.isEmpty()) return event.severity;
        if (!event.category.isEmpty()) return event.category;
        return "ARGOS ORBIS";
    }

    /** Detalhe da reserva/host: campos oficiais quando vierem. */
    private String tarjaDetail() {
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
     * Coluna à direita (só no L), diagramação pedida pelo Helber
     * (2026-12-15): selo do evento no topo, sem repetir o título
     * que a tarja já mostra, linhas rotuladas com respiro e
     * instrução em bloco
     * próprio no rodapé. Só campos reais do evento — linha sem
     * campo não aparece, nada é inventado — e sem repetir o que a
     * tarja de baixo já mostra (a mensagem civil entra inteira
     * aqui porque na tarja ela é elipsada numa linha).
     *
     * Com inset (mapa oficial da Fase 3 ou radar da rodada 2), a
     * coluna é selo no topo + instrução + inset: o quadro oficial
     * de 200x250 encosta na tarja, então a instrução mora no rodapé
     * do bloco do selo, logo acima do quadro, alinhada com ele.
     * Quem desenha o inset é a filha oficial por cima deste fundo;
     * aqui só o bloco do topo. Antes do frame de radar, o quadro é
     * o placeholder do core — a coluna não volta ao texto.
     */
    private void drawSideColumn(Canvas canvas, float left, float top, float right,
                                float bottom, int alpha) {
        float unit = getWidth() / 960f;
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.BLACK);
        paint.setAlpha(alpha);
        canvas.drawRect(left, top, right, bottom, paint);
        paint.setColor(0xFF80313B);
        paint.setAlpha(alpha);
        canvas.drawRect(left, top, left + 2f * unit, bottom, paint);

        // Com mapa, o respiro é 12: selo/instrução alinham com o
        // quadro oficial de 200 (748..948 no canvas virtual).
        float pad = (insetShowing() ? 12f : 18f) * unit;
        float x = left + pad;
        float maxWidth = right - x - pad;
        if (maxWidth < 40f * unit) return; // recolhendo: sem texto espremido

        // Bloco da instrução reservado no rodapé; o conteúdo para
        // antes dele, nunca por cima.
        float instructionTop = bottom - 54f * unit;
        float contentBottom = instructionTop - 18f * unit;

        float y = top + 30f * unit;
        text(canvas, "ARGOS ORBIS", x, y, 11f * unit, GOLD, true,
                alpha, maxWidth);

        // Selo do evento: mesma gramática das abas da tarja
        // (gradiente vermelho no civil), em LARGURA TOTAL da
        // coluna, com o status em linha própria abaixo dele.
        // Antes o status ia ao lado do selo e truncava ("AO VI…"
        // na TV, 2026-12-16): a coluna tem ~188 virtuais úteis
        // (224 da coluna menos os respiros) e selo "ALERTA
        // EXTREMO" + respiro + "AO VIVO" não cabem lado a lado —
        // sobravam ~35 virtuais para o status e o text() elipsava.
        // A tarja de baixo já mostra o status inteiro; a coluna
        // não repete truncado: selo cheio e status abaixo, com a
        // largura toda para cada um.
        y += 14f * unit;
        float sealHeight = 26f * unit;
        String seal = headline().toUpperCase(Locale.ROOT);
        float sealWidth = maxWidth;
        boolean civil = ArgosTarjaAdapter.route(event).isInfoContent()
                && (ArgosTarjaAdapter.route(event)
                        == ArgosTarjaAdapter.Route.ENTRANCE_CIVIL_EXTREME
                    || ArgosTarjaAdapter.route(event)
                        == ArgosTarjaAdapter.Route.ENTRANCE_CIVIL_SEVERE);
        if (civil) {
            paint.setShader(new LinearGradient(x, y, x, y + sealHeight,
                    RED_LIGHT, RED_DARK, Shader.TileMode.CLAMP));
        } else {
            paint.setShader(null);
            paint.setColor(0xFF14181D);
        }
        paint.setStyle(Paint.Style.FILL);
        paint.setAlpha(alpha);
        canvas.drawRoundRect(x, y, x + sealWidth, y + sealHeight,
                6f * unit, 6f * unit, paint);
        paint.setShader(null);
        if (!civil) {
            paint.setStyle(Paint.Style.STROKE);
            paint.setStrokeWidth(1.2f * unit);
            paint.setColor(accentColor());
            paint.setAlpha(alpha);
            canvas.drawRoundRect(x, y, x + sealWidth, y + sealHeight,
                    6f * unit, 6f * unit, paint);
            paint.setStyle(Paint.Style.FILL);
        }
        text(canvas, seal, x + 14f * unit, y + sealHeight * 0.70f,
                13f * unit, Color.WHITE, true, alpha,
                sealWidth - 20f * unit);
        y += sealHeight;
        // Status (AO VIVO/TESTE FICTÍCIO/REPLAY/CELULAR) em linha
        // própria abaixo do selo, com a largura toda da coluna:
        // inteiro, nunca elipsado ao lado do selo.
        String status = ArgosTarjaAdapter.entranceStatus(event);
        if (!status.isEmpty()) {
            y += 20f * unit;
            text(canvas, status, x, y, 10.5f * unit, GOLD, true,
                    alpha, maxWidth);
        }

        if (insetShowing()) {
            // Instrução no rodapé do bloco do selo, logo acima do
            // quadro do mapa (que encosta na tarja): selo topo +
            // instrução + mapa oficial, sem texto competindo com ele.
            float stripTop = getHeight() - stripHeight(getWidth())
                    * Math.max(squeeze, reveal);
            float mapTop = stripTop
                    - ArgosTarjaAdapter.MAP_SPACE * unit;
            float instructionBottom = mapTop - 10f * unit;
            float mapInstructionTop = instructionBottom - 38f * unit;
            if (mapInstructionTop > y + 10f * unit) {
                drawInstruction(canvas, x, mapInstructionTop, maxWidth,
                        instructionBottom, alpha, unit);
            }
            return;
        }

        // Sem título aqui: a tarja de baixo já mostra título e
        // local; a coluna complementa (mensagem inteira e campos
        // rotulados), não repete — correção do vídeo da beta90,
        // onde "TESTE · Alerta extremo · Defesa Civil" aparecia
        // nas duas peças.
        // Filete de separação (respiro menor: a linha do status
        // abaixo do selo já deu o afastamento).
        y += 14f * unit;
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFF3A2E1E);
        paint.setAlpha(alpha);
        canvas.drawRect(x, y, x + maxWidth, y + 1.2f * unit, paint);
        y += 16f * unit;

        // Mensagem oficial inteira (civil): na tarja ela é uma
        // linha elipsada; aqui cabe o texto completo.
        if (!event.message.isEmpty() && y < contentBottom) {
            y = labeledBlock(canvas, "MENSAGEM", event.message, x, y,
                    maxWidth, unit, alpha, contentBottom, 9);
        }

        // Linhas rotuladas, só com campo real presente.
        long when = event.eventTimeEpochMs > 0
                ? event.eventTimeEpochMs : event.issuedAtEpochMs;
        if (when > 0 && y < contentBottom) {
            y = labeledBlock(canvas, "QUANDO", formatWhen(when), x, y,
                    maxWidth, unit, alpha, contentBottom, 2);
        }
        String where = !event.area.isEmpty()
                ? event.area : event.targetArea;
        if (!where.isEmpty() && y < contentBottom) {
            y = labeledBlock(canvas, "ONDE", where, x, y,
                    maxWidth, unit, alpha, contentBottom, 3);
        }
        String source = !event.issuer.isEmpty()
                ? event.issuer : event.source;
        if (!source.isEmpty() && y < contentBottom) {
            y = labeledBlock(canvas, "FONTE", source, x, y,
                    maxWidth, unit, alpha, contentBottom, 3);
        }
        if (event.expiresAtEpochMs > 0 && y < contentBottom) {
            labeledBlock(canvas, "VÁLIDO ATÉ",
                    formatWhen(event.expiresAtEpochMs), x, y,
                    maxWidth, unit, alpha, contentBottom, 2);
        }

        // Instrução em bloco próprio, separada do conteúdo.
        drawInstruction(canvas, x, instructionTop, maxWidth,
                bottom - 16f * unit, alpha, unit);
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
     * Rótulo pequeno dourado + valor com respiro; devolve o y do
     * próximo bloco, ou além do limite se não couber (o chamador
     * para de empilhar em vez de desenhar por cima da instrução).
     */
    private float labeledBlock(Canvas canvas, String label, String value,
                               float x, float y, float maxWidth, float unit,
                               int alpha, float limitY, int maxLines) {
        if (y + 30f * unit > limitY) return limitY + 1f;
        text(canvas, label, x, y + 11f * unit, 10.5f * unit, GOLD,
                true, alpha, maxWidth);
        float valueY = wrappedText(canvas, value, x, y + 32f * unit,
                14.5f * unit, BODY, false, alpha, maxWidth, maxLines);
        return valueY + 14f * unit;
    }

    /** Cor de destaque do selo por categoria (a da entrada oficial). */
    private int accentColor() {
        switch (ArgosTarjaAdapter.route(event)) {
            case ENTRANCE_CIVIL_EXTREME: return 0xFFFF1E2D;
            case ENTRANCE_CIVIL_SEVERE: return SEVERE;
            case ENTRANCE_RAIN: return 0xFF58DCE5;
            case REGIONAL: return 0xFFF47A89;
            case SEISMIC:
            case BRAZIL: return 0xFF58DCE5;
            default: return GOLD;
        }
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
        paint.setColor(0xFF80313B);
        paint.setAlpha(alpha);
        canvas.drawRect(left, top, left + 3f * unit, bottom, paint);

        // Duas abas vermelhas separadas no topo, como na tarja real:
        // severidade/categoria à esquerda e categoria à direita.
        float tabHeight = Math.min(26f * unit, height * 0.22f);
        tab(canvas, left + 8f * unit, top,
                headline().toUpperCase(Locale.ROOT), tabHeight, alpha, unit);
        String status = ArgosTarjaAdapter.route(event).isInfoContent()
                ? ArgosTarjaAdapter.entranceStatus(event)
                : event.category.isEmpty() ? "ARGOS ORBIS"
                        : event.category.toUpperCase(Locale.ROOT);
        if (!status.equals(headline().toUpperCase(Locale.ROOT))) {
            paint.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
            paint.setTextSize(13f * unit);
            float statusWidth = paint.measureText(status) + 28f * unit;
            tab(canvas, right - 8f * unit - statusWidth, top, status,
                    tabHeight, alpha, unit);
        }

        float pad = 18f * unit;
        float textWidth = right - left - pad * 2f - 150f * unit;
        float headlineY = top + tabHeight + height * 0.30f;
        text(canvas, event.title, left + pad, headlineY, 24f * unit,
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
        text(canvas, event.ticker.isEmpty()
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
