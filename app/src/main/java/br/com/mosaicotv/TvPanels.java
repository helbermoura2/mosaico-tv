package br.com.mosaicotv;

import android.app.Activity;
import android.app.Dialog;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.TextView;

final class TvPanels {
    static final int TEXT = 0xFFF8F4EA;
    static final int SECONDARY = 0xFFC6BDAD;
    static final int ACCENT = 0xFFEFC989;

    private final Activity activity;

    TvPanels(Activity activity) {
        this.activity = activity;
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
        GradientDrawable drawable = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{upper, lower});
        drawable.setCornerRadius(dp(radius));
        if (border != 0) drawable.setStroke(dp(1), border);
        return drawable;
    }

    StateListDrawable focusFill(boolean selected) {
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_focused},
                glass(0xFF504331, 0xFF332A25, 12, ACCENT));
        states.addState(new int[]{android.R.attr.state_pressed},
                glass(0xFF504331, 0xFF332A25, 12, ACCENT));
        states.addState(new int[]{}, selected ? glass(0xD5443B2F, 0xD4282728, 12, 0x74D2AE77)
                : glass(0x70474442, 0x503A3738, 12, 0x438A8175));
        return states;
    }

    TextView button(CharSequence title, Runnable click) {
        TextView view = text(title, 14, TEXT, true);
        view.setGravity(Gravity.CENTER);
        view.setMinHeight(dp(42));
        view.setPadding(dp(12), dp(8), dp(12), dp(8));
        view.setBackground(focusFill(false));
        view.setFocusable(true);
        view.setOnClickListener(v -> click.run());
        return view;
    }

    LinearLayout surface() {
        LinearLayout surface = column();
        surface.setPadding(dp(24), dp(19), dp(24), dp(19));
        surface.setBackground(glass(0xF32B2B2D, 0xF5111216, 20, 0x659C8F7E));
        return surface;
    }

    void heading(LinearLayout panel, String title, String description) {
        TextView heading = text(title, 25, TEXT, true);
        heading.setSingleLine(true);
        heading.setEllipsize(TextUtils.TruncateAt.END);
        panel.addView(heading, new LinearLayout.LayoutParams(-1, -2));
        if (description != null) {
            TextView detail = text(description, 13, SECONDARY, false);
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
        window.setDimAmount(gravity == Gravity.CENTER ? 0.50f : 0.15f);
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
