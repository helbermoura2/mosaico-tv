package br.com.mosaicotv;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Shader;
import android.graphics.Typeface;
import android.os.SystemClock;
import android.provider.Settings;
import android.text.StaticLayout;
import android.text.TextPaint;
import android.text.TextUtils;
import android.view.View;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Conteúdo fiel do host para a info genérica do conjunto
 * Curilas (previsão do dia/voz/cotação pendente) sob a entrada
 * oficial do core (ArgosTarja.entrance): o core pinado não
 * expõe fachada para TvBroadcastInfoView.dailyWeather/
 * voiceStatus/marketPending (package-private), então quem
 * desenha o corpo é o host — só com o que veio no fio
 * (infoTitle/infoDetail/ticker), na geometria da tarja real
 * (canvas virtual 960x126, abas vermelhas, corpo preto OLED,
 * placa do relógio, ticker e o logo OFICIAL animado do core
 * no lugar dele). Nada inventado: sem fonte no fio, sem fonte
 * na tarja. Satélite não passa por aqui (reserva + inset do
 * frame real na lateral). Quando o core expuser a fachada
 * info, esta view sai e a tarja pronta entra inteira.
 *
 * Vivo enquanto na tela: brilho dourado viajando no filete,
 * ponto pulsando na aba e logo oficial animado; reduced
 * motion congela na pose completa sem gastar frame.
 */
final class ArgosInfoTarjaView extends View {
    private static final int RED_LIGHT = 0xFFED1231;
    private static final int RED_DARK = 0xFF850008;
    private static final int BODY = 0xFFBDCFDD;
    private static final int GOLD = 0xFFFFD778;

    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final ArgosProtocol.Event event;
    private final String headline;
    private final String status;
    private final String title;
    private final StaticLayout detailLayout;
    private final boolean motionEnabled;

    ArgosInfoTarjaView(Context context, ArgosProtocol.Event event) {
        super(context);
        this.event = event;
        headline = ArgosTarjaAdapter.infoHeadline(event);
        status = ArgosTarjaAdapter.entranceStatus(event);
        title = ArgosTarjaAdapter.infoTitle(event);
        String detail = ArgosTarjaAdapter.infoDetail(event);
        TextPaint text = new TextPaint(Paint.ANTI_ALIAS_FLAG);
        text.setColor(BODY);
        text.setTypeface(Typeface.create("sans-serif",
                Typeface.NORMAL));
        text.setTextSize(15f);
        // Mesmo limite do corpo de previsão do core: 2 linhas,
        // elipse só no fim da segunda.
        detailLayout = detail.isEmpty() ? null
                : StaticLayout.Builder.obtain(
                                detail, 0, detail.length(), text, 720)
                        .setIncludePad(false)
                        .setMaxLines(2)
                        .setEllipsize(TextUtils.TruncateAt.END)
                        .build();
        motionEnabled = animationsEnabled(context);
        setFocusable(false);
        setClickable(false);
        setImportantForAccessibility(
                View.IMPORTANT_FOR_ACCESSIBILITY_NO);
    }

    private static boolean animationsEnabled(Context context) {
        try {
            return Settings.Global.getFloat(
                    context.getContentResolver(),
                    Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f;
        } catch (RuntimeException unavailable) {
            return true;
        }
    }

    @Override protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (getWidth() <= 0 || getHeight() <= 0) return;
        long elapsed = SystemClock.uptimeMillis();
        canvas.save();
        // Canvas virtual oficial da tarja (960x126).
        canvas.scale(getWidth() / 960f, getHeight() / 126f);
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(Color.BLACK);
        canvas.drawRect(0f, 0f, 960f, 126f, paint);
        paint.setColor(RED_DARK);
        canvas.drawRect(0f, 0f, 3f, 126f, paint);
        // Filete dourado vivo sob as abas (contido na tarja).
        paint.setColor(GOLD);
        paint.setAlpha(90);
        canvas.drawRect(8f, 27f, 952f, 28f, paint);
        if (motionEnabled) {
            float phase = (elapsed % 3600L) / 3600f;
            float shineX = 8f + phase * 944f;
            paint.setAlpha(Math.round(200f
                    * (float) Math.sin(phase * Math.PI)));
            canvas.drawCircle(shineX, 27.5f, 2.2f, paint);
        }
        paint.setAlpha(255);
        tab(canvas, 8f, headline, elapsed);
        if (!status.isEmpty() && !status.equals(headline)) {
            paint.setTypeface(Typeface.create("sans-serif",
                    Typeface.BOLD));
            paint.setTextSize(13f);
            float statusWidth = paint.measureText(status) + 28f;
            tab(canvas, 952f - statusWidth, status, elapsed);
        }
        // Título encolhendo antes de elipsar (nunca atrás do logo).
        float titleSize = 24f;
        paint.setTypeface(Typeface.create("sans-serif",
                Typeface.BOLD));
        paint.setTextAlign(Paint.Align.LEFT);
        paint.setTextSize(titleSize);
        while (titleSize > 14f
                && paint.measureText(title) > 774f) {
            titleSize -= 0.5f;
            paint.setTextSize(titleSize);
        }
        paint.setColor(Color.WHITE);
        canvas.drawText(ellipsize(title, 774f), 18f, 58f, paint);
        if (detailLayout != null) {
            canvas.save();
            canvas.translate(18f, 64f);
            detailLayout.draw(canvas);
            canvas.restore();
        }
        // Rodapé: placa do relógio + ticker do fio.
        paint.setShader(null);
        paint.setStyle(Paint.Style.FILL);
        paint.setColor(RED_DARK);
        canvas.drawRect(8f, 94f, 106f, 126f, paint);
        String clock = new SimpleDateFormat("HH:mm",
                Locale.getDefault()).format(new Date());
        paint.setTypeface(Typeface.create("sans-serif",
                Typeface.BOLD));
        paint.setTextSize(18f);
        paint.setColor(Color.WHITE);
        paint.setTextAlign(Paint.Align.CENTER);
        canvas.drawText(clock, 57f, 117f, paint);
        paint.setTextAlign(Paint.Align.LEFT);
        paint.setTypeface(Typeface.create("sans-serif",
                Typeface.NORMAL));
        paint.setTextSize(14f);
        String ticker = event.ticker.isEmpty()
                ? "Argos Orbis · argosorbis.com.br" : event.ticker;
        canvas.drawText(ellipsize(ticker, 680f), 118f, 116f, paint);
        // Logo OFICIAL animado do core, no lugar/tamanho dele.
        ArgosTarjaAdapter.drawOfficialBrand(getContext(), canvas,
                elapsed, motionEnabled, 255);
        canvas.restore();
        if (motionEnabled && isAttachedToWindow()) {
            postInvalidateDelayed(33L); // ~30 fps: ticker/logo vivos sem disputar 60 fps com 4 decodes
        }
    }

    private void tab(Canvas canvas, float left, String label,
                     long elapsed) {
        paint.setTypeface(Typeface.create("sans-serif",
                Typeface.BOLD));
        paint.setTextSize(13f);
        float width = paint.measureText(label) + 28f;
        paint.setShader(new LinearGradient(left, 0f, left, 26f,
                RED_LIGHT, RED_DARK, Shader.TileMode.CLAMP));
        paint.setStyle(Paint.Style.FILL);
        Path path = new Path();
        float radius = 6f;
        path.moveTo(left, 26f);
        path.lineTo(left, radius);
        path.quadTo(left, 0f, left + radius, 0f);
        path.lineTo(left + width - radius, 0f);
        path.quadTo(left + width, 0f, left + width, radius);
        path.lineTo(left + width, 26f);
        path.close();
        canvas.drawPath(path, paint);
        paint.setShader(null);
        paint.setColor(Color.WHITE);
        paint.setTextAlign(Paint.Align.LEFT);
        canvas.drawText(label, left + 14f, 18f, paint);
        if (motionEnabled) {
            float pulse = 0.5f + 0.5f * (float) Math.sin(
                    elapsed / 420.0);
            paint.setColor(GOLD);
            paint.setAlpha(Math.round(120f + 120f * pulse));
            canvas.drawCircle(left + width - 9f, 13f,
                    2f + pulse, paint);
            paint.setAlpha(255);
        }
    }

    private String ellipsize(String value, float maxWidth) {
        String shown = value;
        while (shown.length() > 1
                && paint.measureText(shown + "…") > maxWidth) {
            shown = shown.substring(0, shown.length() - 1);
        }
        return shown.equals(value) ? shown : shown + "…";
    }
}
