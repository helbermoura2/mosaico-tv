package br.com.mosaicotv;

import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.provider.Settings;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.LinearInterpolator;
import android.widget.LinearLayout;
import android.widget.TextView;

final class TvPanels {
    static final int TEXT = DesignSystem.TEXT;
    static final int SECONDARY = DesignSystem.SECONDARY;
    static final int ACCENT = DesignSystem.FOCUS;

    private final Activity activity;
    private ValueAnimator buttonBreath;
    private View breathingButton;

    TvPanels(Activity activity) {
        this.activity = activity;
    }

    Activity activity() {
        return activity;
    }

    int dp(int value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }

    TextView text(CharSequence value, int size, int color, boolean strong) {
        TextView text = new TextView(activity);
        text.setText(value);
        text.setTextSize(size);
        text.setTextColor(color);
        text.setTypeface(Typeface.create(strong ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
        return text;
    }

    LinearLayout column() {
        LinearLayout layout = new LinearLayout(activity);
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    GradientDrawable glass(int upper, int lower, int radius, int border) {
        return glass(upper, lower, radius, border, 1);
    }

    GradientDrawable glass(int upper, int lower, int radius, int border, int borderWidth) {
        GradientDrawable drawable = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[] { upper, lower });
        drawable.setCornerRadius(dp(radius));
        if (border != 0) drawable.setStroke(dp(borderWidth), border);
        return drawable;
    }

    /** Smoked obsidian liquid glass panel with subtle prismatic top highlight. */
    Drawable liquidGlass(int upper, int lower, int radius, int border, int borderWidth) {
        return LiquidGlass.panel(activity, upper, lower, radius, border, borderWidth,
                DesignSystem.SPECULAR_TOP);
    }

    StateListDrawable focusFill(boolean selected) {
        StateListDrawable states = new StateListDrawable();
        Drawable focused = LiquidGlass.panel(activity,
                DesignSystem.SURFACE_FOCUSED, DesignSystem.SURFACE_RAISED,
                DesignSystem.RADIUS_CONTROL, ACCENT, 2, 0x7AFFFFFF);
        states.addState(new int[] { android.R.attr.state_focused }, focused);
        states.addState(new int[] { android.R.attr.state_pressed }, focused);
        states.addState(new int[0], selected
                ? LiquidGlass.panel(activity, DesignSystem.SURFACE_RAISED, DesignSystem.SURFACE_SOFT,
                        DesignSystem.RADIUS_CONTROL, DesignSystem.BORDER_STRONG, 1, 0x38FFFFFF)
                : LiquidGlass.panel(activity, DesignSystem.SURFACE, DesignSystem.SURFACE_SOFT,
                        DesignSystem.RADIUS_CONTROL, DesignSystem.BORDER, 1, 0x24FFFFFF));
        return states;
    }

    TextView button(CharSequence title, Runnable click) {
        TextView view = text(title, 14, TEXT, true);
        view.setGravity(Gravity.CENTER);
        view.setMinHeight(dp(44));
        view.setPadding(dp(14), dp(8), dp(14), dp(8));
        view.setBackground(focusFill(false));
        view.setFocusable(true);
        view.setOnClickListener(v -> click.run());
        view.setOnFocusChangeListener((target, focused) -> {
            target.animate().cancel();
            target.animate().scaleX(focused ? 1.03f : 1f).scaleY(focused ? 1.03f : 1f)
                    .setDuration(130).setInterpolator(new DecelerateInterpolator()).start();
            target.setElevation(focused ? dp(6) : 0);
            if (focused && Build.VERSION.SDK_INT >= 28) {
                target.setOutlineSpotShadowColor(DesignSystem.FOCUS_GLOW);
                target.setOutlineAmbientShadowColor(DesignSystem.FOCUS_GLOW);
            }
            if (focused) startButtonBreath(target);
            else stopButtonBreath(target);
        });
        return view;
    }

    /** Flagship Pure Pearl-White primary CTA button with crisp obsidian text. */
    TextView pearlButton(CharSequence title, Runnable click) {
        TextView view = text(title, 15, DesignSystem.ON_PEARL, true);
        view.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        view.setGravity(Gravity.CENTER);
        view.setMinHeight(dp(46));
        view.setPadding(dp(18), dp(10), dp(18), dp(10));
        view.setBackground(LiquidGlass.pearlPill(activity, DesignSystem.RADIUS_CONTROL));
        view.setFocusable(true);
        view.setOnClickListener(v -> click.run());
        view.setOnFocusChangeListener((target, focused) -> {
            target.animate().cancel();
            target.animate().scaleX(focused ? 1.035f : 1f).scaleY(focused ? 1.035f : 1f)
                    .setDuration(135).setInterpolator(new DecelerateInterpolator()).start();
            target.setElevation(focused ? dp(10) : dp(2));
            if (Build.VERSION.SDK_INT >= 28) {
                int shadow = focused ? 0xAAFFFFFF : 0x33000000;
                target.setOutlineSpotShadowColor(shadow);
                target.setOutlineAmbientShadowColor(shadow);
            }
            if (focused) startButtonBreath(target);
            else stopButtonBreath(target);
        });
        return view;
    }

    private void startButtonBreath(View target) {
        stopButtonBreath(null);
        if (Settings.Global.getFloat(activity.getContentResolver(),
                Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f) return;
        breathingButton = target;
        buttonBreath = ValueAnimator.ofFloat(0f, 1f);
        buttonBreath.setDuration(PremiumIcons.LOOP_MS);
        buttonBreath.setRepeatCount(ValueAnimator.INFINITE);
        buttonBreath.setInterpolator(new LinearInterpolator());
        buttonBreath.addUpdateListener(animation -> {
            if (breathingButton != target || !target.isShown()) {
                stopButtonBreath(target);
                return;
            }
            float value = 1.028f + 0.008f * PremiumIcons.loopBreath(
                    (float) animation.getAnimatedValue());
            target.setScaleX(value);
            target.setScaleY(value);
        });
        target.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View view) {}
            @Override public void onViewDetachedFromWindow(View view) {
                view.removeOnAttachStateChangeListener(this);
                if (breathingButton == view) stopButtonBreath(view);
            }
        });
        buttonBreath.start();
    }

    private void stopButtonBreath(View target) {
        if (buttonBreath != null
                && (target == null || breathingButton == target)) {
            buttonBreath.cancel();
            buttonBreath = null;
            if (breathingButton != null) {
                breathingButton.setScaleX(1f);
                breathingButton.setScaleY(1f);
            }
            breathingButton = null;
        }
    }

    LinearLayout surface() {
        LinearLayout surface = column();
        surface.setPadding(dp(24), dp(19), dp(24), dp(19));
        surface.setBackground(liquidGlass(DesignSystem.SURFACE_RAISED, DesignSystem.SURFACE,
                DesignSystem.RADIUS_CARD, DesignSystem.BORDER_STRONG, 1));
        return surface;
    }

    void heading(LinearLayout panel, String title, String description) {
        TextView heading = text(title, DesignSystem.TEXT_TITLE, TEXT, true);
        heading.setSingleLine(true);
        heading.setEllipsize(TextUtils.TruncateAt.END);
        panel.addView(heading, new LinearLayout.LayoutParams(-1, -2));
        if (description != null) {
            TextView detail = text(description, DesignSystem.TEXT_LABEL, SECONDARY, false);
            detail.setPadding(0, dp(4), 0, 0);
            panel.addView(detail, new LinearLayout.LayoutParams(-1, -2));
        }
    }

    Dialog dialog(LinearLayout content) {
        Dialog dialog = new Dialog(activity);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(content);
        dialog.setCanceledOnTouchOutside(true);
        return dialog;
    }

    void show(Dialog dialog, int width, int height, int gravity) {
        Window window = dialog.getWindow();
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        window.setDimAmount(gravity == Gravity.CENTER ? 0.68f : 0.24f);
        window.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_HIDDEN
                | WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);
        View decor = window.getDecorView();
        decor.setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        dialog.show();
        int availableWidth = activity.getResources().getDisplayMetrics().widthPixels;
        int availableHeight = activity.getResources().getDisplayMetrics().heightPixels;
        window.setLayout(Math.min(dp(width), availableWidth - dp(36)),
                height < 0 ? height : Math.min(dp(height), availableHeight - dp(32)));
        WindowManager.LayoutParams attributes = window.getAttributes();
        attributes.gravity = gravity;
        if ((gravity & Gravity.VERTICAL_GRAVITY_MASK) == Gravity.BOTTOM) attributes.y = dp(24);
        if ((gravity & Gravity.HORIZONTAL_GRAVITY_MASK) == Gravity.LEFT) attributes.x = dp(24);
        window.setAttributes(attributes);
    }
}
