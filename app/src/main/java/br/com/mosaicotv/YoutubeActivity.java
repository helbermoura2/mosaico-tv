package br.com.mosaicotv;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.text.InputType;
import android.text.TextUtils;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.ScrollView;

import org.schabi.newpipe.extractor.stream.StreamInfoItem;
import org.schabi.newpipe.extractor.stream.StreamType;

import java.util.List;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.VideoSize;
import androidx.media3.exoplayer.ExoPlayer;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

@androidx.annotation.OptIn(markerClass = androidx.media3.common.util.UnstableApi.class)
public final class YoutubeActivity extends Activity {
    private static final long REQUEST_TIMEOUT_MS = 20_000;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService loader = Executors.newSingleThreadExecutor();
    private final ChannelLogos thumbnails = new ChannelLogos();
    private final TvPanels ui = new TvPanels(this);
    private FrameLayout screen;
    private LinearLayout form;
    private EditText queryInput;
    private ScrollView resultScroll;
    private LinearLayout results;
    private TextView browseTitle;
    private View playbackOrigin;
    private TextView open;
    private TextView status;
    private MainActivity.VideoSurface surface;
    private ExoPlayer player;
    private Future<?> loading;
    private int requestId;
    private Runnable requestTimeout;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        screen = new FrameLayout(this);
        screen.setBackgroundColor(Color.BLACK);
        form = ui.column();
        form.setPadding(ui.dp(36), ui.dp(24), ui.dp(36), ui.dp(18));
        ui.heading(form, "YouTube", null);

        LinearLayout searchBar = new LinearLayout(this);
        queryInput = new EditText(this);
        queryInput.setSingleLine(true);
        queryInput.setHint("Buscar vídeos, canais e lives");
        queryInput.setInputType(InputType.TYPE_CLASS_TEXT);
        queryInput.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        queryInput.setSelectAllOnFocus(true);
        queryInput.setOnEditorActionListener((view, action, event) -> {
            if (action != EditorInfo.IME_ACTION_SEARCH) return false;
            searchFromInput();
            return true;
        });
        searchBar.addView(queryInput, new LinearLayout.LayoutParams(0, -2, 1));
        open = ui.button("Buscar", this::searchFromInput);
        searchBar.addView(open);
        form.addView(searchBar);

        LinearLayout categories = new LinearLayout(this);
        addCategory(categories, "Notícias ao vivo", "notícias ao vivo", true);
        addCategory(categories, "Brasil", "notícias Brasil ao vivo", true);
        addCategory(categories, "Chile", "noticias Chile en vivo", true);
        addCategory(categories, "Argentina", "noticias Argentina en vivo", true);
        form.addView(categories);
        browseTitle = ui.text("", 20, TvPanels.TEXT, true);
        browseTitle.setPadding(0, ui.dp(14), 0, ui.dp(4));
        form.addView(browseTitle);
        status = ui.text("", 14, TvPanels.SECONDARY, false);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        form.addView(status);
        resultScroll = new ScrollView(this);
        resultScroll.setFocusable(false);
        results = ui.column();
        resultScroll.addView(results);
        form.addView(resultScroll, new LinearLayout.LayoutParams(-1, 0, 1));
        screen.addView(form, new FrameLayout.LayoutParams(-1, -1));
        setContentView(screen);
        categories.getChildAt(0).requestFocus();
        search("Notícias ao vivo", "notícias ao vivo", true);
    }

    private void addCategory(LinearLayout bar, String name, String query, boolean liveOnly) {
        TextView button = ui.button(name, () -> search(name, query, liveOnly));
        LinearLayout.LayoutParams position = new LinearLayout.LayoutParams(0, -2, 1);
        position.setMarginEnd(ui.dp(8));
        bar.addView(button, position);
    }

    private void searchFromInput() {
        String query = queryInput.getText().toString().trim();
        if (query.isEmpty()) {
            queryInput.requestFocus();
            return;
        }
        getSystemService(InputMethodManager.class).hideSoftInputFromWindow(queryInput.getWindowToken(), 0);
        open.requestFocus();
        search("Resultados para “" + query + "”", query, false);
    }

    private void search(String title, String query, boolean liveOnly) {
        cancelLoading();
        results.removeAllViews();
        resultScroll.scrollTo(0, 0);
        browseTitle.setText(title);
        int request = ++requestId;
        status.setText("Carregando vídeos…");
        startTimeout(request);
        loading = loader.submit(() -> {
            try {
                List<StreamInfoItem> videos = YoutubeSource.search(query, liveOnly);
                runOnUiThread(() -> {
                    if (!finishLoading(request)) return;
                    status.setText(videos.isEmpty() ? "Nenhum vídeo encontrado." : "");
                    for (StreamInfoItem video : videos) addVideo(video);
                });
            } catch (Exception | LinkageError error) {
                Log.w("MosaicoYouTube", "Falha ao consultar o YouTube", error);
                runOnUiThread(() -> {
                    if (finishLoading(request)) status.setText("A busca falhou. Selecione a categoria ou busque novamente.");
                });
            }
        });
    }

    private void addVideo(StreamInfoItem video) {
        LinearLayout card = new LinearLayout(this);
        card.setGravity(Gravity.CENTER_VERTICAL);
        card.setPadding(ui.dp(8), ui.dp(6), ui.dp(12), ui.dp(6));
        card.setBackground(ui.focusFill(false));
        card.setFocusable(true);
        card.setOnClickListener(view -> load(video, view));
        ChannelLogos.Badge image = thumbnails.new Badge(this, ui);
        image.bind(video.getName(), video.getThumbnails().isEmpty() ? "" : video.getThumbnails().get(0).getUrl());
        card.addView(image, new LinearLayout.LayoutParams(ui.dp(112), ui.dp(64)));
        LinearLayout copy = ui.column();
        copy.setPadding(ui.dp(12), 0, 0, 0);
        TextView title = ui.text(video.getName(), 17, TvPanels.TEXT, true);
        title.setMaxLines(2);
        title.setEllipsize(TextUtils.TruncateAt.END);
        copy.addView(title);
        String channel = video.getUploaderName() == null ? "" : video.getUploaderName();
        if (video.getStreamType() == StreamType.LIVE_STREAM) channel = "AO VIVO  ·  " + channel;
        copy.addView(ui.text(channel, 13, TvPanels.SECONDARY, false));
        card.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));
        LinearLayout.LayoutParams row = new LinearLayout.LayoutParams(-1, -2);
        row.bottomMargin = ui.dp(6);
        results.addView(card, row);
    }

    private void load(StreamInfoItem video, View origin) {
        if (loading != null) return;
        int request = ++requestId;
        playbackOrigin = origin;
        status.setText("Abrindo “" + video.getName() + "”…");
        startTimeout(request);
        loading = loader.submit(() -> {
            try {
                MediaItem media = YoutubeSource.resolve(video.getUrl());
                runOnUiThread(() -> {
                    if (!finishLoading(request)) return;
                    status.setText("");
                    play(media);
                });
            } catch (Exception | LinkageError error) {
                Log.w("MosaicoYouTube", "Falha ao consultar o YouTube", error);
                runOnUiThread(() -> {
                    if (finishLoading(request)) status.setText("Não foi possível abrir este vídeo.");
                });
            }
        });
    }

    private void startTimeout(int request) {
        requestTimeout = () -> {
            if (request != requestId) return;
            cancelLoading();
            status.setText("O YouTube demorou a responder. Pressione OK em uma categoria ou tente buscar novamente.");
        };
        main.postDelayed(requestTimeout, REQUEST_TIMEOUT_MS);
    }

    private void clearTimeout() {
        if (requestTimeout == null) return;
        main.removeCallbacks(requestTimeout);
        requestTimeout = null;
    }

    private void cancelLoading() {
        clearTimeout();
        requestId++;
        if (loading != null) {
            loading.cancel(true);
            loading = null;
        }
    }

    private boolean finishLoading(int request) {
        if (request != requestId || isFinishing()) return false;
        clearTimeout();
        loading = null;
        return true;
    }

    private void play(MediaItem media) {
        player = MainActivity.createChannelPlayer(this);
        surface = new MainActivity.VideoSurface(this);
        surface.setKeepScreenOn(true);
        surface.setFocusable(true);
        surface.setOnClickListener(view -> {
            if (player == null) return;
            if (player.getPlayWhenReady()) player.pause();
            else player.play();
        });
        screen.addView(surface, 0, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        form.setVisibility(View.GONE);
        surface.requestFocus();
        player.setVideoSurfaceView(surface);
        player.addListener(new Player.Listener() {
            @Override public void onVideoSizeChanged(VideoSize size) {
                if (surface != null) surface.setVideoSize(size);
            }

            @Override public void onPlayerError(PlaybackException error) {
                closePlayer();
                status.setText("Falha de reprodução (" + error.getErrorCodeName() + ").");
            }
        });
        player.setMediaItem(media);
        player.prepare();
        player.play();
    }

    private void closePlayer() {
        if (player == null) return;
        player.release();
        player = null;
        screen.removeView(surface);
        surface = null;
        form.setVisibility(View.VISIBLE);
        if (playbackOrigin != null) playbackOrigin.requestFocus();
    }

    @Override public void onBackPressed() {
        if (player != null) closePlayer();
        else super.onBackPressed();
    }

    @Override protected void onStop() {
        if (loading != null) status.setText("");
        cancelLoading();
        closePlayer();
        super.onStop();
    }

    @Override protected void onDestroy() {
        thumbnails.close();
        loader.shutdownNow();
        super.onDestroy();
    }
}
