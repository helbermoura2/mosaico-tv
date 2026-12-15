package br.com.mosaicotv;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.view.View;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * TESTE do "L" (squeeze-back) do Argos Orbis dentro do Mosaico.
 *
 * Desenha apenas o painel em L que sobra quando o vídeo recolhe para o
 * canto superior esquerdo: coluna de dados à direita e, embaixo, uma
 * faixa imitando a tarja real do Argos TV (NewsBannerView/OledNewsChrome
 * do Monitor-Global: abas vermelhas no topo com gradiente
 * #ed1231 -> #850008, corpo preto OLED, relógio em placa vermelho-escura,
 * ticker no rodapé e logo dourado #c4a16a à direita). Todo o conteúdo é
 * fictício e marcado como teste. Arquivo isolado de propósito: remover o
 * teste é apagar esta classe e os ganchos marcados "TESTE DO L" na
 * MainActivity, sem tocar no caminho de reprodução.
 */
final class ArgosLTestPanel extends View {
    /** Fração final do vídeo recolhido (largura x altura da tela). */
    static final float VIDEO_WIDTH_FRACTION = 0.78f;
    static final float VIDEO_HEIGHT_FRACTION = 0.80f;

    private static final int RED_LIGHT = 0xFFED1231;
    private static final int RED_DARK = 0xFF850008;
    private static final int GOLD = 0xFFC4A16A;
    private static final int SEVERE = 0xFFFF526B;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    /** 0 = tela cheia, 1 = L completo. Animado pela MainActivity. */
    private float fraction;

    ArgosLTestPanel(Context context) {
        super(context);
        setFocusable(false);
        setClickable(false);
        setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    void setFraction(float value) {
        fraction = Math.max(0f, Math.min(1f, value));
        invalidate();
    }

    float fraction() {
        return fraction;
    }

    @Override protected void onDraw(Canvas canvas) {
        if (fraction <= 0f) return;
        float width = getWidth();
        float height = getHeight();
        float videoRight = width * (1f - (1f - VIDEO_WIDTH_FRACTION) * fraction);
        float videoBottom = height * (1f - (1f - VIDEO_HEIGHT_FRACTION) * fraction);
        int alpha = Math.round(255f * fraction);

        drawSideColumn(canvas, videoRight, 0f, width, videoBottom, alpha);
        drawTarja(canvas, 0f, videoBottom, width, height, alpha);
    }

    /** Coluna à direita: mapa fictício simples + dados do evento de teste. */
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
        y += 22f * unit;
        text(canvas, "TESTE DO L · FICTÍCIO", x, y, 12f * unit, SEVERE, true, alpha, maxWidth);

        // Mapa placeholder: grade, "costa" e epicentro com ondas concêntricas,
        // no espírito do mapa sísmico do Argos, sem dado real nenhum.
        float mapTop = y + 14f * unit;
        float mapBottom = mapTop + (bottom - mapTop) * 0.52f;
        RectF map = new RectF(x, mapTop, right - pad, mapBottom);
        paint.setColor(0xFF0A141C);
        paint.setAlpha(alpha);
        canvas.drawRect(map, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setStrokeWidth(Math.max(1f, unit));
        paint.setColor(0xFF315169);
        paint.setAlpha(alpha);
        for (int i = 1; i < 4; i++) {
            float gx = map.left + map.width() * i / 4f;
            float gy = map.top + map.height() * i / 4f;
            canvas.drawLine(gx, map.top, gx, map.bottom, paint);
            canvas.drawLine(map.left, gy, map.right, gy, paint);
        }
        Path coast = new Path();
        coast.moveTo(map.left + map.width() * 0.08f, map.top + map.height() * 0.15f);
        coast.lineTo(map.left + map.width() * 0.38f, map.top + map.height() * 0.30f);
        coast.lineTo(map.left + map.width() * 0.55f, map.top + map.height() * 0.55f);
        coast.lineTo(map.left + map.width() * 0.82f, map.top + map.height() * 0.72f);
        coast.lineTo(map.left + map.width() * 0.95f, map.top + map.height() * 0.95f);
        paint.setColor(0xFF58DCE5);
        paint.setAlpha(alpha);
        canvas.drawPath(coast, paint);
        float cx = map.left + map.width() * 0.55f;
        float cy = map.top + map.height() * 0.55f;
        int[] rings = {0xFFFF526B, 0xFFFFA04B, 0xFFFFDA54};
        for (int i = rings.length - 1; i >= 0; i--) {
            paint.setColor(rings[i]);
            paint.setAlpha(alpha);
            paint.setStrokeWidth(2f * unit);
            canvas.drawCircle(cx, cy, (10f + i * 11f) * unit, paint);
        }
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(0xFFFF526B);
        paint.setAlpha(alpha);
        canvas.drawCircle(cx, cy, 4f * unit, paint);
        paint.setStyle(Paint.Style.STROKE);
        paint.setColor(0xFF80313B);
        paint.setAlpha(alpha);
        canvas.drawRect(map, paint);
        paint.setStyle(Paint.Style.FILL);

        y = mapBottom + 30f * unit;
        text(canvas, "ALERTA SEVERO", x, y, 16f * unit, Color.WHITE, true, alpha, maxWidth);
        y += 24f * unit;
        text(canvas, "Evento fictício de teste", x, y, 13f * unit, 0xFFDBE5ED, false, alpha, maxWidth);
        y += 22f * unit;
        text(canvas, "Sem dado real · só o formato", x, y, 13f * unit, 0xFFDBE5ED, false, alpha, maxWidth);
        y += 30f * unit;
        text(canvas, "Voltar ou OK dispensa", x, y, 12f * unit, GOLD, false, alpha, maxWidth);
    }

    /** Faixa embaixo: a tarja do Argos, fiel ao chrome real, texto de teste. */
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

        // Duas abas vermelhas separadas no topo, como na tarja real: título
        // do evento à esquerda e status à direita, vídeo/painel entre elas.
        float tabHeight = Math.min(26f * unit, height * 0.22f);
        tab(canvas, left + 8f * unit, top, "ALERTA SEVERO — TESTE DO L", tabHeight, alpha);
        String status = "TESTE FICTÍCIO";
        paint.setTypeface(Typeface.create("sans-serif", Typeface.BOLD));
        paint.setTextSize(13f * unit);
        float statusWidth = paint.measureText(status) + 28f * unit;
        tab(canvas, right - 8f * unit - statusWidth, top, status, tabHeight, alpha);

        float pad = 18f * unit;
        float headlineY = top + tabHeight + height * 0.30f;
        text(canvas, "Alerta fictício: o vídeo recolheu para o L",
                left + pad, headlineY, 24f * unit, Color.WHITE, true, alpha,
                right - left - pad * 2f - 150f * unit);
        text(canvas, "No produto final isto entra sozinho quando o Argos disparar o alerta.",
                left + pad, headlineY + 26f * unit, 14f * unit, 0xFFDBE5ED, false, alpha,
                right - left - pad * 2f - 150f * unit);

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
        text(canvas, "TESTE DO L · squeeze-back do Argos no Mosaico · argosorbis.com.br",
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
