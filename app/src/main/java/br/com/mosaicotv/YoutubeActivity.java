package br.com.mosaicotv;

import android.app.Activity;
import android.graphics.Color;
import android.os.Bundle;
import android.text.InputType;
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
    private final ExecutorService loader = Executors.newSingleThreadExecutor();
    private FrameLayout screen;
    private LinearLayout form;
    private EditText address;
    private TextView open;
    private TextView status;
    private MainActivity.VideoSurface surface;
    private ExoPlayer player;
    private Future<?> loading;
    private int requestId;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
        TvPanels ui = new TvPanels(this);
        screen = new FrameLayout(this);
        screen.setBackgroundColor(Color.BLACK);
        form = ui.surface();
        ui.heading(form, "YouTube · Experimental", "Cole o link de um vídeo público ou de uma live.");
        address = new EditText(this);
        address.setSingleLine(true);
        address.setHint("https://www.youtube.com/watch?v=…");
        address.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
        form.addView(address);
        status = ui.text("", 14, TvPanels.TEXT, false);
        form.addView(status);
        open = ui.button("Assistir", this::load);
        form.addView(open);
        FrameLayout.LayoutParams position = new FrameLayout.LayoutParams(ui.dp(540), -2, Gravity.CENTER);
        screen.addView(form, position);
        setContentView(screen);
        address.requestFocus();
    }

    private void load() {
        if (loading != null) return;
        String link = address.getText().toString();
        int request = ++requestId;
        open.setEnabled(false);
        status.setText("Abrindo vídeo…");
        loading = loader.submit(() -> {
            try {
                MediaItem media = YoutubeSource.resolve(link);
                runOnUiThread(() -> {
                    if (!finishLoading(request)) return;
                    status.setText("");
                    play(media);
                });
            } catch (Exception error) {
                String message = error instanceof IllegalArgumentException ? error.getMessage()
                        : "O vídeo não está disponível para reprodução. Tente outro link.";
                runOnUiThread(() -> {
                    if (finishLoading(request)) status.setText(message);
                });
            }
        });
    }

    private boolean finishLoading(int request) {
        if (request != requestId || isFinishing()) return false;
        loading = null;
        open.setEnabled(true);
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
        open.requestFocus();
    }

    @Override public void onBackPressed() {
        if (player != null) closePlayer();
        else super.onBackPressed();
    }

    @Override protected void onStop() {
        requestId++;
        if (loading != null) {
            loading.cancel(true);
            loading = null;
            open.setEnabled(true);
            status.setText("");
        }
        closePlayer();
        super.onStop();
    }

    @Override protected void onDestroy() {
        loader.shutdownNow();
        super.onDestroy();
    }
}
