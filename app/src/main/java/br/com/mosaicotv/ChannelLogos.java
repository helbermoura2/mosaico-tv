package br.com.mosaicotv;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.TextView;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.util.Locale;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

final class ChannelLogos {
    private static final int MAX_BYTES = 1024 * 1024;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final LruCache<String, Bitmap> cache = new LruCache<String, Bitmap>(4 * MAX_BYTES) {
        @Override protected int sizeOf(String url, Bitmap bitmap) { return bitmap.getByteCount(); }
    };
    private final LruCache<String, Boolean> failures = new LruCache<>(128);
    private final ThreadPoolExecutor executor = new ThreadPoolExecutor(2, 2, 20, TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(24), new ThreadPoolExecutor.DiscardOldestPolicy());

    final class Badge extends FrameLayout {
        private final TextView initials;
        private final ImageView image;
        private String boundUrl = "";
        private volatile int generation;

        Badge(android.content.Context context, TvPanels panels) {
            super(context);
            setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            setBackground(panels.glass(DesignSystem.SURFACE_RAISED, DesignSystem.SURFACE_SOFT,
                    DesignSystem.RADIUS_SMALL, DesignSystem.BORDER));
            initials = panels.text("", 12, DesignSystem.TEXT, true);
            initials.setGravity(Gravity.CENTER);
            addView(initials, new FrameLayout.LayoutParams(-1, -1));
            image = new ImageView(context);
            image.setPadding(panels.dp(4), panels.dp(4), panels.dp(4), panels.dp(4));
            image.setScaleType(ImageView.ScaleType.FIT_CENTER);
            addView(image, new FrameLayout.LayoutParams(-1, -1));
        }

        void setInitialsSize(int size) {
            initials.setTextSize(size);
        }

        /** Breathing room around a FIT_CENTER logo, for the large
         * logo fallback filling a home card. */
        void setImagePadding(int dp) {
            int padding = Math.round(dp * getResources().getDisplayMetrics().density);
            image.setPadding(padding, padding, padding, padding);
        }

        /** Fill-the-picture mode for a real channel image (a live
         * thumbnail): no badge plate, no padding, cropped to fill,
         * and no initials -- when the image is missing or fails, this
         * layer stays transparent and the large logo underneath it
         * is what shows. */
        void setBackdrop() {
            setBackground(null);
            image.setPadding(0, 0, 0, 0);
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            initials.setVisibility(View.GONE);
        }

        void setFill() {
            image.setPadding(0, 0, 0, 0);
            image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        }

        void bind(PlaylistParser.Channel channel) {
            String name = channel.name;
            int end = name.offsetByCodePoints(0, Math.min(2, name.codePointCount(0, name.length())));
            initials.setText(name.substring(0, end).toUpperCase(Locale.ROOT));
            boundUrl = channel.logoUrl;
            generation++;
            render(cache.get(boundUrl));
            if (isAttachedToWindow()) requestLogo();
        }

        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            requestLogo();
        }

        @Override protected void onDetachedFromWindow() {
            generation++;
            super.onDetachedFromWindow();
        }

        private void render(Bitmap logo) {
            image.setImageBitmap(logo);
            if (initials.getVisibility() != View.GONE)
                initials.setVisibility(logo == null ? VISIBLE : INVISIBLE);
        }

        private void requestLogo() {
            String address = boundUrl;
            if (address.isEmpty() || failures.get(address) != null) return;
            Bitmap saved = cache.get(address);
            if (saved != null) {
                render(saved);
                return;
            }
            int request = generation;
            executor.execute(() -> {
                if (generation != request) return;
                try {
                    Bitmap logo = cache.get(address);
                    if (logo == null) {
                        logo = download(address);
                        cache.put(address, logo);
                    }
                    Bitmap loaded = logo;
                    main.post(() -> {
                        if (generation == request && isAttachedToWindow()) render(loaded);
                    });
                } catch (IOException | IllegalArgumentException error) {
                    failures.put(address, true);
                }
            });
        }
    }

    private static Bitmap download(String address) throws IOException {
        URI url = URI.create(address);
        if (url.getHost() == null || (!"http".equalsIgnoreCase(url.getScheme())
                && !"https".equalsIgnoreCase(url.getScheme()))) throw new IOException("URL inválida");
        HttpURLConnection connection = (HttpURLConnection) url.toURL().openConnection();
        connection.setConnectTimeout(4500);
        connection.setReadTimeout(4500);
        try (InputStream stream = connection.getInputStream();
             ByteArrayOutputStream data = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = stream.read(buffer)) != -1) {
                if (data.size() + count > MAX_BYTES || Thread.currentThread().isInterrupted()) {
                    throw new IOException("Logo indisponível");
                }
                data.write(buffer, 0, count);
            }
            byte[] bytes = data.toByteArray();
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
            int size = Math.max(options.outWidth, options.outHeight);
            if (size <= 0 || size > 8192) throw new IOException("Formato de logo incompatível");
            options.inSampleSize = 1;
            while (size / options.inSampleSize > 256) options.inSampleSize *= 2;
            options.inJustDecodeBounds = false;
            Bitmap logo = BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
            if (logo == null) throw new IOException("Logo inválido");
            return logo;
        } finally {
            connection.disconnect();
        }
    }

    void close() {
        executor.shutdownNow();
        main.removeCallbacksAndMessages(null);
    }
}
