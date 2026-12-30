package br.com.mosaicotv.mobile;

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
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * Imagem oficial do canal nos cards da home (beta11), no mesmo
 * desenho da TV (ChannelLogos): thumbnail oficial da live
 * preenchendo o card por cima, logo oficial do catálogo embaixo
 * como reserva e iniciais só quando não há imagem nenhuma. Nada
 * inventado: a URL vem do snapshot/catálogo da TV.
 *
 * Download contido igual ao da TV: teto de 1 MB, decode reduzido,
 * cache em memória, 2 fios e geração por view para card reciclado
 * ou reconstruído nunca mostrar a imagem do canal errado.
 */
final class MobileChannelArtwork {

    private static final int MAX_BYTES = 1024 * 1024;
    private static final int MAX_EDGE_PX = 640;

    private final Handler main = new Handler(Looper.getMainLooper());
    private final LruCache<String, Bitmap> cache =
            new LruCache<String, Bitmap>(6 * MAX_BYTES) {
                @Override protected int sizeOf(String url, Bitmap bitmap) {
                    return bitmap.getByteCount();
                }
            };
    private final LruCache<String, Boolean> failures = new LruCache<>(128);
    private final ThreadPoolExecutor executor = new ThreadPoolExecutor(
            2, 2, 20, TimeUnit.SECONDS, new ArrayBlockingQueue<>(32),
            new ThreadPoolExecutor.DiscardOldestPolicy());

    /** Camadas do card: iniciais, logo (reserva) e thumbnail. */
    final class Art extends FrameLayout {
        private final TextView initials;
        private final ImageView logo;
        private final ImageView thumb;
        private String boundThumb = "";
        private String boundLogo = "";
        private volatile int generation;

        Art(android.content.Context context) {
            super(context);
            setImportantForAccessibility(
                    View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            initials = new TextView(context);
            initials.setTextColor(MobileDesign.TEXT_SECONDARY);
            initials.setTextSize(22);
            initials.setTypeface(android.graphics.Typeface.create(
                    "sans-serif-medium", android.graphics.Typeface.BOLD));
            initials.setGravity(Gravity.CENTER);
            addView(initials, new FrameLayout.LayoutParams(-1, -1));
            logo = new ImageView(context);
            int pad = MobileDesign.dp(context, 18);
            logo.setPadding(pad, pad, pad, pad);
            logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
            addView(logo, new FrameLayout.LayoutParams(-1, -1));
            thumb = new ImageView(context);
            thumb.setScaleType(ImageView.ScaleType.CENTER_CROP);
            addView(thumb, new FrameLayout.LayoutParams(-1, -1));
        }

        /**
         * Liga o card ao canal: thumbnail oficial por cima (se
         * houver), logo oficial embaixo; se a thumbnail falhar, a
         * camada fica transparente e o logo aparece, igual à TV.
         */
        void bind(MobileCatalog.Channel channel, String artworkUrl) {
            generation++;
            initials.setText(MobileHomeLogic.initials(
                    channel == null ? "" : channel.name));
            String logoUrl = channel == null ? "" : channel.logoUrl;
            boundLogo = MobileHomeLogic.isWebUrl(logoUrl) ? logoUrl : "";
            boundThumb = MobileHomeLogic.isThumbnail(artworkUrl, boundLogo)
                    && MobileHomeLogic.isWebUrl(artworkUrl)
                    ? artworkUrl : "";
            render();
            if (isAttachedToWindow()) request();
        }

        @Override protected void onAttachedToWindow() {
            super.onAttachedToWindow();
            request();
        }

        @Override protected void onDetachedFromWindow() {
            generation++;
            super.onDetachedFromWindow();
        }

        private void render() {
            Bitmap thumbBitmap = boundThumb.isEmpty()
                    ? null : cache.get(boundThumb);
            Bitmap logoBitmap = boundLogo.isEmpty()
                    ? null : cache.get(boundLogo);
            thumb.setImageBitmap(thumbBitmap);
            logo.setImageBitmap(logoBitmap);
            initials.setVisibility(
                    thumbBitmap == null && logoBitmap == null
                            ? VISIBLE : INVISIBLE);
        }

        private void request() {
            requestOne(boundThumb);
            requestOne(boundLogo);
        }

        private void requestOne(String address) {
            if (address == null || address.isEmpty()
                    || failures.get(address) != null
                    || cache.get(address) != null) {
                return;
            }
            int request = generation;
            executor.execute(() -> {
                if (generation != request) return;
                try {
                    Bitmap bitmap = cache.get(address);
                    if (bitmap == null) {
                        bitmap = download(address);
                        cache.put(address, bitmap);
                    }
                    main.post(() -> {
                        if (generation == request && isAttachedToWindow()) {
                            render();
                        }
                    });
                } catch (IOException | IllegalArgumentException error) {
                    failures.put(address, true);
                }
            });
        }
    }

    private static Bitmap download(String address) throws IOException {
        URI url = URI.create(address);
        if (url.getHost() == null
                || (!"http".equalsIgnoreCase(url.getScheme())
                        && !"https".equalsIgnoreCase(url.getScheme()))) {
            throw new IOException("URL inválida");
        }
        HttpURLConnection connection =
                (HttpURLConnection) url.toURL().openConnection();
        connection.setConnectTimeout(4500);
        connection.setReadTimeout(4500);
        connection.setRequestProperty("User-Agent", "MosaicoMobile");
        try (InputStream stream = connection.getInputStream();
             ByteArrayOutputStream data = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int count;
            while ((count = stream.read(buffer)) != -1) {
                if (data.size() + count > MAX_BYTES
                        || Thread.currentThread().isInterrupted()) {
                    throw new IOException("Imagem indisponível");
                }
                data.write(buffer, 0, count);
            }
            byte[] bytes = data.toByteArray();
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            BitmapFactory.decodeByteArray(bytes, 0, bytes.length, options);
            int size = Math.max(options.outWidth, options.outHeight);
            if (size <= 0 || size > 8192) {
                throw new IOException("Formato de imagem incompatível");
            }
            options.inSampleSize = 1;
            while (size / options.inSampleSize > MAX_EDGE_PX) {
                options.inSampleSize *= 2;
            }
            options.inJustDecodeBounds = false;
            Bitmap bitmap = BitmapFactory.decodeByteArray(
                    bytes, 0, bytes.length, options);
            if (bitmap == null) throw new IOException("Imagem inválida");
            return bitmap;
        } finally {
            connection.disconnect();
        }
    }

    void close() {
        executor.shutdownNow();
        main.removeCallbacksAndMessages(null);
    }
}
