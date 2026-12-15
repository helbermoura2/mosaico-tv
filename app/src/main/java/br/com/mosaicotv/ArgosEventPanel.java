package br.com.mosaicotv;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.graphics.Typeface;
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
 * (ArgosTarjaAdapter), com logo olho-radar dourado e entradas por
 * evento, encaixada na faixa mantendo o desenho 960x126 (centrada,
 * laterais pretas OLED). Sem a fachada do core no APK — ou categoria
 * que ela não cobre — desenha a reserva da Fase 0 (chrome fiel ao
 * NewsBannerView/OledNewsChrome), nunca faixa em branco.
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
    private View officialTarja;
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
        if (officialTarja != null) {
            removeView(officialTarja);
            officialTarja = null;
        }
        if (value != null) {
            officialTarja = ArgosTarjaAdapter.create(getContext(), value);
            if (officialTarja != null) {
                officialTarja.setFocusable(false);
                officialTarja.setClickable(false);
                addView(officialTarja, new LayoutParams(0, 0));
            }
        }
        requestLayout();
        invalidate();
    }

    /** Primeiro frame exibido: dispara a entrada oficial da tarja. */
    void startTarjaPresentation() {
        ArgosTarjaAdapter.startPresentation(officialTarja);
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
     * o maior grau (como a reserva), largura mantém 960x126 sem
     * distorcer, centrada com laterais pretas. Alpha acompanha o
     * grau para entrar/sair junto com o recolhimento do vídeo; a
     * entrada por evento dentro da tarja é da fachada do core.
     */
    private void syncTarja() {
        if (officialTarja == null) return;
        float degree = Math.max(squeeze, reveal);
        officialTarja.setAlpha(degree);
        officialTarja.setVisibility(degree > 0f ? VISIBLE : INVISIBLE);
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
        float tarjaWidth = Math.min(width,
                stripHeight * ArgosTarjaAdapter.DESIGN_WIDTH
                        / ArgosTarjaAdapter.DESIGN_HEIGHT);
        float tarjaHeight = tarjaWidth * ArgosTarjaAdapter.DESIGN_HEIGHT
                / ArgosTarjaAdapter.DESIGN_WIDTH;
        int tarjaLeft = Math.round((width - tarjaWidth) / 2f);
        int tarjaTop = Math.round(height - tarjaHeight);
        officialTarja.layout(tarjaLeft, tarjaTop,
                tarjaLeft + Math.round(tarjaWidth), height);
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

    /** Rótulo da aba: severidade quando houver, senão a categoria. */
    private String headline() {
        if (!event.severity.isEmpty()) return event.severity;
        if (!event.category.isEmpty()) return event.category;
        return "ARGOS ORBIS";
    }

    /** Coluna à direita (só no L): severidade, título e detalhe reais. */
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

        float pad = 16f * unit;
        float x = left + pad;
        float maxWidth = right - x - pad;
        float y = top + 34f * unit;
        text(canvas, "ARGOS ORBIS", x, y, 17f * unit, GOLD, true, alpha, maxWidth);
        if (!event.category.isEmpty()) {
            y += 22f * unit;
            text(canvas, event.category.toUpperCase(Locale.ROOT), x, y,
                    12f * unit, SEVERE, true, alpha, maxWidth);
        }

        y += 36f * unit;
        y = wrappedText(canvas, headline(), x, y, 16f * unit, Color.WHITE,
                true, alpha, maxWidth, 3);
        y += 8f * unit;
        y = wrappedText(canvas, event.title, x, y, 14f * unit, BODY,
                false, alpha, maxWidth, 5);
        if (!event.detail.isEmpty()) {
            y += 8f * unit;
            wrappedText(canvas, event.detail, x, y, 13f * unit, BODY,
                    false, alpha, maxWidth, 8);
        }
        text(canvas, "Voltar ou OK dispensa", x, bottom - 18f * unit,
                12f * unit, GOLD, false, alpha, maxWidth);
    }

    /** Reserva da Fase 0, só sem a fachada do core: chrome fiel ao real. */
    private void drawTarja(Canvas canvas, float left, float top, float right,
                           float bottom, int alpha) {
        float unit = getWidth() / 960f;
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
                headline().toUpperCase(Locale.ROOT), tabHeight, alpha);
        String status = event.category.isEmpty()
                ? "ARGOS ORBIS" : event.category.toUpperCase(Locale.ROOT);
        if (!status.equals(headline().toUpperCase(Locale.ROOT))) {
            paint.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
            paint.setTextSize(13f * unit);
            float statusWidth = paint.measureText(status) + 28f * unit;
            tab(canvas, right - 8f * unit - statusWidth, top, status,
                    tabHeight, alpha);
        }

        float pad = 18f * unit;
        float textWidth = right - left - pad * 2f - 150f * unit;
        float headlineY = top + tabHeight + height * 0.30f;
        text(canvas, event.title, left + pad, headlineY, 24f * unit,
                Color.WHITE, true, alpha, textWidth);
        if (!event.detail.isEmpty()) {
            text(canvas, event.detail, left + pad, headlineY + 26f * unit,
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
        text(canvas, "Argos Orbis · argosorbis.com.br",
                left + 118f * unit, footerTop + (bottom - footerTop) * 0.68f,
                14f * unit, Color.WHITE, false, alpha, right - left - 280f * unit);

        drawGoldenLogo(canvas, right - 128f * unit, top + tabHeight + 8f * unit, unit, alpha);
    }

    private void tab(Canvas canvas, float left, float top, String label,
                     float height, int alpha) {
        float unit = getWidth() / 960f;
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
