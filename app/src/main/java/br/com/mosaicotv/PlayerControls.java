package br.com.mosaicotv;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.animation.ValueAnimator;
import android.graphics.Color;
import android.graphics.RadialGradient;
import android.graphics.Shader;
import android.graphics.RectF;
import android.os.Build;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.accessibility.AccessibilityManager;
import android.view.animation.PathInterpolator;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.HorizontalScrollView;
import android.widget.TextView;

import java.util.List;

final class PlayerControls extends FrameLayout {
    enum Icon { PLAY, PREVIOUS, NEXT, CHANNELS, STAR, GRID, HOME, FAVORITE, EXPAND, REMOVE, RECONNECT, SETTINGS, AUDIO, QUALITY, CODECS, FORMAT }

    static final class Action {
        final String title;
        final Icon icon;
        final Runnable run;

        Action(String title, Icon icon, Runnable run) {
            this.title = title;
            this.icon = icon;
            this.run = run;
        }
    }

    private static final int TIMEOUT_MS = 5000;
    private static final PathInterpolator ENTER = new PathInterpolator(.22f, 1f, .36f, 1f);
    private static final PathInterpolator EXIT = new PathInterpolator(.4f, 0f, 1f, 1f);
    private static final int IVORY = DesignSystem.TEXT;

    private final TvPanels ui;
    private final Runnable onClose;
    private final Runnable idle = () -> close(true);
    private final AccessibilityManager accessibility;
    private View first;
    private boolean closing;
    private ValueAnimator shimmer;
    private ValueAnimator living;

    /** Button cell width (dp): every action fits the panel when it can,
     *  never below a legible floor (the rail scrolls only past that). */
    static int cellWidthDp(int screenDp, int count) {
        if (count <= 0) return 96;
        int available = screenDp - 66 - 24 - (count - 1) * 6;
        int fit = available / count;
        return Math.max(80, Math.min(108, fit));
    }

    static boolean fitsWithoutScroll(int screenDp, int count) {
        int available = screenDp - 66 - 24 - (count - 1) * 6;
        return count > 0 && available / count >= 80;
    }
    private TextView streamDetails;

    PlayerControls(Context context, TvPanels ui, View logo, String channel, String detail,
                   List<Action> actions, Runnable onClose) {
        super(context);
        this.ui = ui;
        this.onClose = onClose;
        accessibility = context.getSystemService(AccessibilityManager.class);
        setClipChildren(false);
        setClipToPadding(false);
        boolean compact = actions.isEmpty();
        // The compact banner sits at the top-left now, so its breathing
        // room flips: generous on top, slim underneath.
        setPadding(ui.dp(compact ? 28 : 36), ui.dp(compact ? 22 : 2), ui.dp(compact ? 0 : 36),
                ui.dp(compact ? 5 : 18));
        if (!compact) {
            setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                    new int[]{0x00000000, 0x66000000, 0xCC000000}));
        }

        int width = compact ? LayoutParams.WRAP_CONTENT : LayoutParams.MATCH_PARENT;
        LinearLayout panel = ui.column();
        panel.setPadding(ui.dp(16), ui.dp(7), ui.dp(16), ui.dp(9));
        // Premium VIP: near-OLED dark glass, official-gold hairline
        // border and a living gold shimmer along the top edge.
        // Beta190 redesign total: dock flutuante vidro
        // azul-noite profundo, borda dourada viva, aurora
        // animada no topo e botoes altos legiveis.
        panel.setBackground(ui.glass(0xE61A1E33, 0xF205060D,
                compact ? 20 : 26, 0xB3F4CD8B, 1));
        panel.setElevation(ui.dp(18));
        if (!compact) {
            AuroraStrip aurora = new AuroraStrip(context);
            panel.addView(aurora, new LinearLayout.LayoutParams(-1, ui.dp(4)));
            View hairline = new View(context);
            hairline.setBackground(new GradientDrawable(
                    GradientDrawable.Orientation.LEFT_RIGHT,
                    new int[]{0x00F4CD8B, 0xFFF4CD8B, 0x00F4CD8B}));
            LinearLayout.LayoutParams lineParams =
                    new LinearLayout.LayoutParams(ui.dp(220), ui.dp(2));
            lineParams.topMargin = ui.dp(3);
            lineParams.bottomMargin = ui.dp(5);
            panel.addView(hairline, lineParams);
            shimmer = ValueAnimator.ofFloat(0f, 1f);
            shimmer.setDuration(2600);
            shimmer.setRepeatCount(ValueAnimator.INFINITE);
            shimmer.addUpdateListener(a -> {
                float t = (float) a.getAnimatedValue();
                int travel = Math.max(0, panel.getWidth() - ui.dp(220) - ui.dp(28));
                hairline.setTranslationX(travel * t);
                hairline.setAlpha(.35f + .65f * (float) Math.sin(Math.PI * t));
            });
            shimmer.start();
        }
        addView(panel, new FrameLayout.LayoutParams(width, -2,
                (compact ? Gravity.TOP : Gravity.BOTTOM) | Gravity.START));

        LinearLayout bar = new LinearLayout(context);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBaselineAligned(false);
        bar.setPadding(ui.dp(3), 0, ui.dp(3), compact ? 0 : ui.dp(4));
        panel.addView(bar, new LinearLayout.LayoutParams(width, -2));

        int logoSize = ui.dp(compact ? 44 : 42);
        FrameLayout logoPlate = new FrameLayout(context);
        logoPlate.setPadding(ui.dp(6), ui.dp(6), ui.dp(6), ui.dp(6));
        logoPlate.setElevation(ui.dp(8));
        GradientDrawable plate = new GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF232A3D, 0xFF0A0C12});
        plate.setCornerRadius(ui.dp(compact ? 12 : 14));
        plate.setStroke(ui.dp(2), 0xCCF4CD8B);
        logoPlate.setBackground(plate);
        logoPlate.addView(logo, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        bar.addView(logoPlate, new LinearLayout.LayoutParams(logoSize, logoSize));
        LinearLayout identity = ui.column();
        identity.setPadding(ui.dp(14), 0, ui.dp(5), 0);
        TextView title = ui.text(channel, compact ? 21 : 20, IVORY, true);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        title.setLetterSpacing(-.015f);
        title.setSingleLine();
        title.setEllipsize(TextUtils.TruncateAt.END);
        identity.addView(title);
        TextView subtitle = ui.text(detail, compact ? 12 : 12, 0xFFB9C4D6, false);
        subtitle.setSingleLine();
        subtitle.setEllipsize(TextUtils.TruncateAt.END);
        if (compact) {
            // Wide enough for "Lista · Full HD 1920×1080 · H.264 · AAC 2.0"
            // without ellipsising the identification away.
            int textWidth = Math.min(ui.dp(460),
                    context.getResources().getDisplayMetrics().widthPixels * 3 / 5);
            title.setMaxWidth(textWidth);
            subtitle.setMaxWidth(textWidth);
        }
        identity.addView(subtitle);
        streamDetails = ui.text("", compact ? 12 : 12, DesignSystem.GOLD, true);
        streamDetails.setPadding(ui.dp(10), ui.dp(3), ui.dp(10), ui.dp(3));
        GradientDrawable pill = new GradientDrawable();
        pill.setColor(0x332A2415); pill.setCornerRadius(ui.dp(999));
        pill.setStroke(ui.dp(1), 0x66F4CD8B);
        streamDetails.setBackground(pill);
        streamDetails.setMaxLines(2);
        if (compact) streamDetails.setMaxWidth(Math.min(ui.dp(460),
                context.getResources().getDisplayMetrics().widthPixels * 3 / 5));
        streamDetails.setVisibility(GONE);
        LinearLayout.LayoutParams pillPos = new LinearLayout.LayoutParams(-2, -2);
        pillPos.topMargin = ui.dp(2);
        identity.addView(streamDetails, pillPos);
        bar.addView(identity, compact ? new LinearLayout.LayoutParams(-2, -2)
                : new LinearLayout.LayoutParams(0, -2, 1f));
        EqualizerBars bars = new EqualizerBars(context);
        LinearLayout.LayoutParams barsPos = new LinearLayout.LayoutParams(ui.dp(34), ui.dp(22));
        barsPos.setMarginStart(ui.dp(12)); barsPos.setMarginEnd(ui.dp(8));
        bar.addView(bars, barsPos);
        View live = new HomeDesign(ui).liveBadge();
        live.setScaleX(1.1f); live.setScaleY(1.1f);
        LinearLayout.LayoutParams livePosition = new LinearLayout.LayoutParams(-2, -2);
        livePosition.setMarginStart(ui.dp(10));
        livePosition.setMarginEnd(ui.dp(8));
        bar.addView(live, livePosition);
        living = ValueAnimator.ofFloat(0f, 1f);
        living.setDuration(900); living.setRepeatCount(ValueAnimator.INFINITE);
        living.setRepeatMode(ValueAnimator.REVERSE);
        living.addUpdateListener(a -> {
            bars.setPhase((float) a.getAnimatedValue());
            logoPlate.setScaleX(1f + .02f * (float) a.getAnimatedValue());
            logoPlate.setScaleY(1f + .02f * (float) a.getAnimatedValue());
        });
        living.start();
        if (compact) return;

        HorizontalScrollView rail = new HorizontalScrollView(context);
        rail.setFillViewport(true);
        rail.setHorizontalScrollBarEnabled(false);
        panel.addView(rail, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout actionRow = new LinearLayout(context);
        rail.addView(actionRow, new HorizontalScrollView.LayoutParams(-2, -2));
        View[] buttons = new View[actions.size()];
        for (int index = 0; index < actions.size(); index++) {
            Action action = actions.get(index);
            LinearLayout button = ui.column();
            button.setId(View.generateViewId());
            button.setGravity(Gravity.CENTER);
            button.setMinimumHeight(ui.dp(58));
            button.setBackground(ui.glass(0xB32A3350, 0xCC0D1018,
                    16, 0x55F4CD8B));
            button.setPadding(ui.dp(4), ui.dp(5), ui.dp(4), ui.dp(4));
            button.setAlpha(0f);
            button.setTranslationY(ui.dp(14));
            button.animate().alpha(1f).translationY(0)
                    .setStartDelay(40L + index * 45L).setDuration(260)
                    .setInterpolator(ENTER).start();
            button.setFocusable(true);
            button.setContentDescription(action.title);
            PremiumIcons.Animated glyph = new PremiumIcons.Animated(context, kindFor(action.icon));
            glyph.setActive(action.icon == Icon.FAVORITE);
            FrameLayout disc = new FrameLayout(context);
            GradientDrawable discBg = new GradientDrawable();
            discBg.setShape(GradientDrawable.OVAL);
            discBg.setColor(0xFF141A28);
            discBg.setStroke(ui.dp(1), 0x55F4CD8B);
            disc.setBackground(discBg);
            disc.setPadding(ui.dp(6), ui.dp(6), ui.dp(6), ui.dp(6));
            disc.addView(glyph, new FrameLayout.LayoutParams(-1, -1));
            button.addView(disc, new LinearLayout.LayoutParams(ui.dp(31), ui.dp(31)));
            TextView caption = ui.text(action.title, 13, IVORY, true);
            caption.setTextSize(action.title.length() > 10 ? 10.5f : 11.5f);
            caption.setGravity(Gravity.CENTER);
            // Full label always: wraps to a second line instead of
            // ellipsising "Formato da imagem" / "Codecs" away.
            caption.setMaxLines(2);
            caption.setEllipsize(null);
            caption.setPadding(0, ui.dp(3), 0, 0);
            button.addView(caption, new LinearLayout.LayoutParams(-1, -2));
            button.setOnFocusChangeListener((view, focused) -> {
                view.setBackground(focused
                        ? ui.glass(0xFFFFF3D6, 0xFFE8BE72,
                                16, 0xFFFFFFFF, 2)
                        : ui.glass(0xB32A3350, 0xCC0D1018,
                                16, 0x55F4CD8B));
                caption.setTextColor(focused ? 0xFF241A08 : IVORY);
                discBg.setColor(focused ? 0xFF241A08 : 0xFF141A28);
                view.animate().scaleX(focused ? 1.12f : 1f)
                        .scaleY(focused ? 1.12f : 1f).setDuration(190)
                        .setInterpolator(ENTER).start();
                view.setElevation(focused ? ui.dp(14) : ui.dp(2));
                glyph.setHighlighted(focused);
                // Premium selected loop while this menu item is
                // focused; stops on focus loss and when the menu
                // closes (selection UI only, never over plain video).
                glyph.setLooping(focused);
            });
            button.setOnClickListener(view -> {
                if (closing) return;
                close(false);
                action.run.run();
            });
            int screenDp = Math.round(context.getResources()
                    .getDisplayMetrics().widthPixels
                    / context.getResources().getDisplayMetrics().density);
            LinearLayout.LayoutParams cell = new LinearLayout.LayoutParams(
                    ui.dp(cellWidthDp(screenDp, actions.size())), -2);
            if (index > 0) cell.setMarginStart(ui.dp(6));
            actionRow.addView(button, cell);
            buttons[index] = button;
        }
        first = buttons.length == 0 ? null : buttons[0];
        for (int index = 0; index < buttons.length; index++) {
            View button = buttons[index];
            button.setNextFocusLeftId(buttons[Math.max(0, index - 1)].getId());
            button.setNextFocusRightId(buttons[Math.min(buttons.length - 1, index + 1)].getId());
            button.setNextFocusUpId(button.getId());
            button.setNextFocusDownId(button.getId());
        }
    }

    void setStreamInfo(String info) {
        streamDetails.setText(info);
        streamDetails.setVisibility(info == null || info.isEmpty() ? GONE : VISIBLE);
    }

    void open() {
        boolean compact = first == null;
        if (compact) {
            // Channel-change display: slides in from the top with the
            // channel name legible on the first frame (no fade), and
            // never descends over the Argos tarja below.
            setAlpha(1f);
            setTranslationY(-ui.dp(18));
            animate().translationY(0).setDuration(240).setInterpolator(ENTER).start();
        } else {
            setAlpha(0f);
            setTranslationY(ui.dp(10));
            animate().alpha(1f).translationY(0).setDuration(210).setInterpolator(ENTER).start();
        }
        if (first != null) first.requestFocus();
        registerInteraction();
    }

    void registerInteraction() {
        removeCallbacks(idle);
        if (closing || (accessibility != null && accessibility.isTouchExplorationEnabled())) return;
        int delay = TIMEOUT_MS;
        if (Build.VERSION.SDK_INT >= 29 && accessibility != null) {
            delay = accessibility.getRecommendedTimeoutMillis(delay,
                    AccessibilityManager.FLAG_CONTENT_CONTROLS | AccessibilityManager.FLAG_CONTENT_TEXT);
        }
        postDelayed(idle, delay);
    }

    void close(boolean animate) {
        if (closing && animate) return;
        closing = true;
        removeCallbacks(idle);
        animate().cancel();
        if (animate) {
            animate().alpha(0f).translationY(ui.dp(8)).setDuration(130)
                    .setInterpolator(EXIT).withEndAction(onClose).start();
        } else {
            onClose.run();
        }
    }

    @Override protected void onDetachedFromWindow() {
        if (shimmer != null) shimmer.cancel();
        if (living != null) living.cancel();
        removeCallbacks(idle);
        animate().cancel();
        super.onDetachedFromWindow();
    }

    /** Aurora viva no topo do dock: brilhos dourado/vermelho
     * viajando, sempre animada enquanto o display esta na tela. */
    private static final class AuroraStrip extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float phase;
        private final ValueAnimator anim;
        AuroraStrip(Context c) {
            super(c);
            anim = ValueAnimator.ofFloat(0f, 1f);
            anim.setDuration(3400); anim.setRepeatCount(ValueAnimator.INFINITE);
            anim.addUpdateListener(a -> { phase = (float) a.getAnimatedValue(); invalidate(); });
            anim.start();
        }
        @Override protected void onDetachedFromWindow() { anim.cancel(); super.onDetachedFromWindow(); }
        @Override protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight();
            if (w <= 0) return;
            float cx = w * phase;
            paint.setShader(new RadialGradient(cx, h / 2f, w * .28f,
                    new int[]{0xFFF4CD8B, 0xAA35D3E8, 0x66E63329, 0x00000000},
                    new float[]{0f, .38f, .68f, 1f}, Shader.TileMode.CLAMP));
            canvas.drawRoundRect(new RectF(0, 0, w, h), h / 2f, h / 2f, paint);
            paint.setShader(null);
        }
    }

    /** Equalizador vivo ao lado do AO VIVO. */
    private static final class EqualizerBars extends View {
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        private float phase;
        EqualizerBars(Context c) { super(c); }
        void setPhase(float p) { phase = p; invalidate(); }
        @Override protected void onDraw(Canvas canvas) {
            float w = getWidth(), h = getHeight();
            if (w <= 0) return;
            float bw = w / 7f;
            for (int i = 0; i < 4; i++) {
                double t = phase * Math.PI * 2 + i * 1.35;
                float bh = h * (.3f + .65f * (float) Math.abs(Math.sin(t)));
                paint.setColor(i % 2 == 0 ? 0xFFF4CD8B : 0xFFE63329);
                float x = bw * (i * 1.7f + .4f);
                canvas.drawRoundRect(new RectF(x, h - bh, x + bw, h), bw / 2f, bw / 2f, paint);
            }
        }
    }

    private static PremiumIcons.Kind kindFor(Icon icon) {
        switch (icon) {
            case PLAY: return PremiumIcons.Kind.PLAY; case PREVIOUS: return PremiumIcons.Kind.PREVIOUS;
            case NEXT: return PremiumIcons.Kind.NEXT;
            case CHANNELS: return PremiumIcons.Kind.CHANNELS;
            case STAR: return PremiumIcons.Kind.STAR;
            case GRID: return PremiumIcons.Kind.MOSAIC;
            case HOME: return PremiumIcons.Kind.HOME;
            case FAVORITE: return PremiumIcons.Kind.HEART;
            case EXPAND: return PremiumIcons.Kind.EXPAND;
            case FORMAT: return PremiumIcons.Kind.FORMAT;
            case REMOVE: return PremiumIcons.Kind.REMOVE;
            case RECONNECT: return PremiumIcons.Kind.RECONNECT;
            case SETTINGS: return PremiumIcons.Kind.SETTINGS;
            case AUDIO: return PremiumIcons.Kind.AUDIO;
            case QUALITY: return PremiumIcons.Kind.QUALITY;
            case CODECS: return PremiumIcons.Kind.CODECS;
            default: return PremiumIcons.Kind.CHANNELS;
        }
    }
}
