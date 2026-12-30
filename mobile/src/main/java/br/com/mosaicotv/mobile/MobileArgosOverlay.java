package br.com.mosaicotv.mobile;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

/**
 * Overlay de alertas do Mosaico Mobile:
 * - Em pé (retrato): exibe apenas a TARJA inferior limpa e legível.
 * - Deitado (paisagem): exibe o MODO L COMPLETO (coluna lateral DETALHES à direita + tarja inferior),
 *   enquanto o palco de vídeo recolhe suavemente para o retângulo livre à esquerda/topo.
 */
final class MobileArgosOverlay extends FrameLayout {

    static final class Alert {
        final String severity;   // ex: "ALERTA SEVERO", "SISMO M6.1"
        final String source;     // ex: "USGS · OFICIAL", "DEFESA CIVIL"
        final String title;      // ex: "Terremoto M6.1 · Costa do Chile"
        final String detail;     // texto completo para o ticker e coluna lateral
        final String meta;       // profundidade, coords, horário
        final int accentColor;   // vermelho severo ou âmbar

        Alert(String severity, String source, String title, String detail, String meta, int accentColor) {
            this.severity = severity;
            this.source = source;
            this.title = title;
            this.detail = detail;
            this.meta = meta;
            this.accentColor = accentColor;
        }
    }

    static final float LANDSCAPE_VIDEO_WIDTH_FRACTION = 0.74f;
    static final float LANDSCAPE_VIDEO_HEIGHT_FRACTION = 0.80f;

    private final LinearLayout rightColumn;
    private final LinearLayout bottomTarja;
    private final TextView colHeader;
    private final TextView colSource;
    private final TextView colTitle;
    private final TextView colMeta;
    private final TextView colBody;
    private final TextView tarjaBadge;
    private final TextView tarjaTitle;
    private final TextView tarjaTicker;
    private final TextView tarjaClock;
    private final View rightBorder;
    private final View topBorder;

    private Alert current;
    private boolean landscapeMode;

    MobileArgosOverlay(Context ctx, Runnable onDismiss) {
        super(ctx);
        setVisibility(GONE);

        // Coluna lateral direita (visível apenas no Modo L em paisagem)
        rightColumn = new LinearLayout(ctx);
        rightColumn.setOrientation(LinearLayout.VERTICAL);
        rightColumn.setBackgroundColor(0xF2080B12);
        rightColumn.setPadding(dp(12), dp(10), dp(12), dp(10));

        rightBorder = new View(ctx);
        rightBorder.setBackgroundColor(0xFFE5243B);

        colHeader = new TextView(ctx);
        colHeader.setText("DETALHES");
        colHeader.setTextColor(0xFFF2F5FA);
        colHeader.setTextSize(11);
        colHeader.setLetterSpacing(0.10f);
        colHeader.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        rightColumn.addView(colHeader);

        colSource = new TextView(ctx);
        colSource.setTextColor(0xFFFF6B7A);
        colSource.setTextSize(10);
        colSource.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        colSource.setPadding(0, dp(4), 0, dp(6));
        rightColumn.addView(colSource);

        colTitle = new TextView(ctx);
        colTitle.setTextColor(Color.WHITE);
        colTitle.setTextSize(13);
        colTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        colTitle.setMaxLines(3);
        colTitle.setEllipsize(TextUtils.TruncateAt.END);
        rightColumn.addView(colTitle);

        colMeta = new TextView(ctx);
        colMeta.setTextColor(0xFFB8C2D4);
        colMeta.setTextSize(11);
        colMeta.setPadding(0, dp(6), 0, dp(6));
        rightColumn.addView(colMeta);

        colBody = new TextView(ctx);
        colBody.setTextColor(0xFFE2E8F2);
        colBody.setTextSize(11);
        colBody.setMaxLines(5);
        colBody.setEllipsize(TextUtils.TruncateAt.END);
        rightColumn.addView(colBody);

        // Tarja inferior (visível em retrato e em paisagem)
        bottomTarja = new LinearLayout(ctx);
        bottomTarja.setOrientation(LinearLayout.VERTICAL);
        bottomTarja.setBackgroundColor(0xF5090C14);

        topBorder = new View(ctx);
        topBorder.setBackgroundColor(0xFFE5243B);
        bottomTarja.addView(topBorder, new LinearLayout.LayoutParams(-1, dp(2)));

        LinearLayout tarjaRow = new LinearLayout(ctx);
        tarjaRow.setOrientation(LinearLayout.HORIZONTAL);
        tarjaRow.setGravity(Gravity.CENTER_VERTICAL);
        tarjaRow.setPadding(dp(10), dp(6), dp(10), dp(6));

        tarjaBadge = new TextView(ctx);
        tarjaBadge.setTextColor(Color.WHITE);
        tarjaBadge.setTextSize(10);
        tarjaBadge.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tarjaBadge.setPadding(dp(8), dp(4), dp(8), dp(4));
        tarjaRow.addView(tarjaBadge);

        LinearLayout textCol = new LinearLayout(ctx);
        textCol.setOrientation(LinearLayout.VERTICAL);
        textCol.setPadding(dp(8), 0, dp(8), 0);

        tarjaTitle = new TextView(ctx);
        tarjaTitle.setTextColor(Color.WHITE);
        tarjaTitle.setTextSize(12);
        tarjaTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tarjaTitle.setSingleLine(true);
        tarjaTitle.setEllipsize(TextUtils.TruncateAt.END);
        textCol.addView(tarjaTitle);

        tarjaTicker = new TextView(ctx);
        tarjaTicker.setTextColor(0xFFD6DEE9);
        tarjaTicker.setTextSize(11);
        tarjaTicker.setSingleLine(true);
        tarjaTicker.setEllipsize(TextUtils.TruncateAt.MARQUEE);
        tarjaTicker.setMarqueeRepeatLimit(-1);
        tarjaTicker.setSelected(true);
        textCol.addView(tarjaTicker);

        tarjaRow.addView(textCol, new LinearLayout.LayoutParams(0, -2, 1f));

        tarjaClock = new TextView(ctx);
        tarjaClock.setTextColor(0xFFFF6B7A);
        tarjaClock.setTextSize(11);
        tarjaClock.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tarjaClock.setPadding(dp(6), dp(2), dp(6), dp(2));
        tarjaRow.addView(tarjaClock);

        TextView closeBtn = new TextView(ctx);
        closeBtn.setText("✕");
        closeBtn.setTextColor(0xFFA6B0C2);
        closeBtn.setTextSize(14);
        closeBtn.setPadding(dp(8), dp(4), dp(4), dp(4));
        closeBtn.setOnClickListener(v -> onDismiss.run());
        tarjaRow.addView(closeBtn);

        bottomTarja.addView(tarjaRow, new LinearLayout.LayoutParams(-1, -2));

        addView(rightColumn);
        addView(rightBorder);
        addView(bottomTarja);
    }

    void show(Alert alert, boolean landscape) {
        this.current = alert;
        this.landscapeMode = landscape;
        bindAlert(alert);
        setVisibility(VISIBLE);
        requestLayout();
    }

    void setLandscape(boolean landscape) {
        if (this.landscapeMode == landscape) return;
        this.landscapeMode = landscape;
        if (current != null) requestLayout();
    }

    void dismiss() {
        current = null;
        setVisibility(GONE);
    }

    boolean isShowing() {
        return current != null && getVisibility() == VISIBLE;
    }

    private void bindAlert(Alert a) {
        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setColor(a.accentColor);
        badgeBg.setCornerRadius(dp(6));
        tarjaBadge.setBackground(badgeBg);
        tarjaBadge.setText(a.severity);

        topBorder.setBackgroundColor(a.accentColor);
        rightBorder.setBackgroundColor(a.accentColor);
        colSource.setTextColor(a.accentColor == 0xFFE5243B ? 0xFFFF6B7A : 0xFFFFC14D);

        tarjaTitle.setText(a.title);
        tarjaTicker.setText(a.detail + "   •   " + a.meta + "   •   " + a.source);
        tarjaTicker.setSelected(true);
        tarjaClock.setText(new SimpleDateFormat("HH:mm", Locale.getDefault()).format(new Date()));

        colSource.setText(a.source);
        colTitle.setText(a.title);
        colMeta.setText(a.meta);
        colBody.setText(a.detail);
    }

    @Override protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        int w = right - left;
        int h = bottom - top;
        if (w <= 0 || h <= 0) return;

        int tarjaH = landscapeMode
                ? Math.max(dp(56), Math.round(h * (1f - LANDSCAPE_VIDEO_HEIGHT_FRACTION)))
                : dp(54);
        int tarjaTop = h - tarjaH;

        bottomTarja.measure(
                MeasureSpec.makeMeasureSpec(w, MeasureSpec.EXACTLY),
                MeasureSpec.makeMeasureSpec(tarjaH, MeasureSpec.EXACTLY));
        bottomTarja.layout(0, tarjaTop, w, h);

        if (landscapeMode) {
            int colLeft = Math.round(w * LANDSCAPE_VIDEO_WIDTH_FRACTION);
            int colW = w - colLeft;
            rightColumn.setVisibility(VISIBLE);
            rightBorder.setVisibility(VISIBLE);
            rightColumn.measure(
                    MeasureSpec.makeMeasureSpec(colW, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(tarjaTop, MeasureSpec.EXACTLY));
            rightColumn.layout(colLeft, 0, w, tarjaTop);
            rightBorder.layout(colLeft, 0, colLeft + dp(2), tarjaTop);
        } else {
            rightColumn.setVisibility(GONE);
            rightBorder.setVisibility(GONE);
        }
    }

    private int dp(int v) {
        return MobileDesign.dp(getContext(), v);
    }
}
