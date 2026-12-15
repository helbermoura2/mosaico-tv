package br.com.mosaicotv;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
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
 * Painel do evento do Argos dentro do Mosaico. Geometria aprovada no
 * teste da beta87 e mantida na Fase 0/1: vídeo recolhido para
 * 78% x 80% no canto superior esquerdo, coluna de dados mínima à
 * direita (mapa rico é fase seguinte) e a tarja na faixa de baixo —
 * no L e também sobreposta, sem recolher.
 *
 * Fase 1: a faixa de baixo é a tarja OFICIAL do android-core
 * (ArgosTarjaAdapter -> ArgosTarja.seismic/regional/entrance), com
 * logo olho-radar dourado e entradas por evento, encaixada na faixa
 * mantendo o canvas virtual 960x126 (centrada, laterais pretas
 * OLED). Civil severo/extremo, chuva e storm entram pela entrada
 * oficial sobre o conteúdo do host (HostTarjaView, a reserva com os
 * campos do evento), porque o conteúdo dessas categorias ainda não
 * foi promovido ao core. Sem o core no APK — ou categoria sem rota
 * oficial — desenha a reserva da Fase 0, nunca faixa em branco.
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
    /** Fração final do vídeo recolhido (largura x altura da tela). */
    static final float VIDEO_WIDTH_FRACTION = 0.78f;
    static final float VIDEO_HEIGHT_FRACTION = 0.80f;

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

    ArgosEventPanel(Context context) {
        super(context);
        setFocusable(false);
        setClickable(false);
        setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        // FrameLayout não desenha por padrão; coluna/reserva são nossas.
        setWillNotDraw(false);
    }

    void setEvent(ArgosProtocol.Event value) {
        event = value;
        // Troca de evento troca a tarja (entrada oficial de novo, como
        // no overlay do Argos) sem mexer nos graus: o L não expande
        // entre eventos da fila.
        stopTarja();
        if (value != null) {
            View hostContent = ArgosTarjaAdapter.route(value)
                    .needsHostContent() ? new HostTarjaView(getContext())
                    : null;
            presentation = ArgosTarjaAdapter.create(
                    getContext(), value, hostContent);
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
     * Encaixa a tarja oficial na faixa de baixo: altura da faixa segue
     * o maior grau (como a reserva), largura mantém o canvas virtual
     * 960xtotalVirtualHeight sem distorcer, centrada com laterais
     * pretas. Alpha/visibilidade acompanham o grau para entrar/sair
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
        float stripHeight = height * (1f - VIDEO_HEIGHT_FRACTION) * degree;
        float virtualHeight = presentation != null
                ? presentation.totalVirtualHeight()
                : ArgosTarjaAdapter.DESIGN_HEIGHT;
        float tarjaWidth = Math.min(width,
                stripHeight * ArgosTarjaAdapter.DESIGN_WIDTH / virtualHeight);
        float tarjaHeight = tarjaWidth * virtualHeight
                / ArgosTarjaAdapter.DESIGN_WIDTH;
        int tarjaLeft = Math.round((width - tarjaWidth) / 2f);
        int tarjaTop = Math.round(height - tarjaHeight);
        int tarjaRight = tarjaLeft + Math.round(tarjaWidth);
        // Medir ANTES do layout manual: a tarja entra com
        // LayoutParams(0,0), então sem measure ela e o conteúdo dela
        // (filha MATCH_PARENT do BannerRevealLayout) ficam medidos
        // 0x0. A abertura oficial é desenhada pelo próprio layout a
        // partir dos bounds e aparecia; ao fim dela (seam aos
        // 3350 ms) quem desenha é o conteúdo 0x0 — a faixa ficava
        // preta vazia pelo resto da exibição (beta89 na TV).
        officialTarja.measure(
                MeasureSpec.makeMeasureSpec(
                        Math.max(0, tarjaRight - tarjaLeft),
                        MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(
                        Math.max(0, height - tarjaTop),
                        MeasureSpec.EXACTLY));
        officialTarja.layout(tarjaLeft, tarjaTop, tarjaRight, height);
    }

    float reveal() {
        return reveal;
    }

    /**
     * Conteúdo do host sob a entrada oficial (civil/chuva/storm): a
     * mesma tarja reserva, dimensionada pelo Handle do core
     * (960x126 virtual escalado para a faixa). É conteúdo nosso,
     * documentado como tal — o conteúdo oficial dessas categorias
     * ainda não foi promovido ao core; a entrada, o chrome da
     * abertura e o logo da abertura são os oficiais.
     */
    private final class HostTarjaView extends View {
        HostTarjaView(Context context) {
            super(context);
            setFocusable(false);
            setClickable(false);
        }

        @Override protected void onDraw(Canvas canvas) {
            if (event == null) return;
            drawTarja(canvas, 0f, 0f, getWidth(), getHeight(), 255);
        }
    }

    private static float clamp(float value) {
        return Math.max(0f, Math.min(1f, value));
    }

    @Override protected void onDraw(Canvas canvas) {
        if (event == null || (squeeze <= 0f && reveal <= 0f)) return;
        float width = getWidth();
        float height = getHeight();
        float videoRight = width * (1f - (1f - VIDEO_WIDTH_FRACTION) * squeeze);
        float videoBottom = height * (1f - (1f - VIDEO_HEIGHT_FRACTION) * squeeze);
        // A tarja ocupa a faixa de baixo tanto no L quanto sobreposta:
        // a altura dela segue o maior dos dois graus, então trocar de
        // modo não faz a faixa pular.
        float tarjaTop = height * (1f - (1f - VIDEO_HEIGHT_FRACTION)
                * Math.max(squeeze, reveal));

        if (squeeze > 0f) {
            drawSideColumn(canvas, videoRight, 0f, width, videoBottom,
                    Math.round(255f * squeeze));
        }
        if (reveal > 0f || squeeze > 0f) {
            int alpha = Math.round(255f * Math.max(squeeze, reveal));
            if (officialTarja != null) {
                // Fundo preto OLED da faixa; a tarja oficial (filha)
                // desenha centrada por cima, com o logo dela.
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
     * (2026-12-15): selo do evento no topo, título/local em
     * destaque, linhas rotuladas com respiro e instrução em bloco
     * próprio no rodapé. Só campos reais do evento — linha sem
     * campo não aparece, nada é inventado — e sem repetir o que a
     * tarja de baixo já mostra (a mensagem civil entra inteira
     * aqui porque na tarja ela é elipsada numa linha). O mapa rico
     * continua sendo fase seguinte; esta é a coluna de texto.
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

        float pad = 18f * unit;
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
        // (gradiente vermelho no civil), com o status ao lado.
        y += 14f * unit;
        float sealHeight = 26f * unit;
        String seal = headline().toUpperCase(Locale.ROOT);
        paint.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        paint.setTextSize(13f * unit);
        float sealWidth = Math.min(maxWidth,
                paint.measureText(seal) + 28f * unit);
        boolean civil = ArgosTarjaAdapter.route(event).needsHostContent()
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
        String status = ArgosTarjaAdapter.entranceStatus(event);
        float statusX = x + sealWidth + 10f * unit;
        if (statusX < x + maxWidth - 30f * unit) {
            text(canvas, status, statusX, y + sealHeight * 0.70f,
                    10.5f * unit, GOLD, true, alpha,
                    x + maxWidth - statusX);
        }
        y += sealHeight;

        // Título/local em destaque.
        y += 34f * unit;
        y = wrappedText(canvas,
                ArgosTarjaAdapter.stripDemoReplayPrefix(event),
                x, y, 20f * unit, Color.WHITE, true, alpha, maxWidth, 4);

        // Filete de separação.
        y += 10f * unit;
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
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFF160C0E);
        paint.setAlpha(alpha);
        canvas.drawRoundRect(x, instructionTop, x + maxWidth,
                bottom - 16f * unit, 6f * unit, 6f * unit, paint);
        paint.setColor(GOLD);
        paint.setAlpha(alpha);
        canvas.drawRect(x, instructionTop + 8f * unit,
                x + 2.5f * unit, bottom - 24f * unit, paint);
        text(canvas, "Voltar ou OK dispensa", x + 14f * unit,
                instructionTop + 24f * unit, 12.5f * unit, GOLD,
                false, alpha, maxWidth - 20f * unit);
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
            case SEISMIC: return 0xFF58DCE5;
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
        String status = ArgosTarjaAdapter.route(event).needsHostContent()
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

        drawGoldenLogo(canvas, right - 128f * unit, top + tabHeight + 8f * unit, unit, alpha);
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

    /** Olho-radar dourado simplificado + assinatura, como o logo real. */
    private void drawGoldenLogo(Canvas canvas, float left, float top, float unit, int alpha) {
        float cx = left + 34f * unit;
        float cy = top + 26f * unit;
        paint.setShader(null);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(2.4f * unit);
        paint.setColor(GOLD);
        paint.setAlpha(alpha);
        canvas.drawCircle(cx, cy, 22f * unit, paint);
        canvas.drawCircle(cx, cy, 13f * unit, paint);
        paint.setStyle(Paint.Style.FILL);
        canvas.drawCircle(cx, cy, 4.5f * unit, paint);
        text(canvas, "ΠΑΝΟΠΤΗΣ", left + 64f * unit, cy - 2f * unit,
                13f * unit, GOLD, true, alpha, 90f * unit);
        text(canvas, "CUSTOS ORBIS", left + 64f * unit, cy + 15f * unit,
                9f * unit, GOLD, false, alpha, 90f * unit);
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
