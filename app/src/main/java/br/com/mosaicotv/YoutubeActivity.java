package br.com.mosaicotv;

import android.app.Activity;
import android.app.AlertDialog;
import android.os.Bundle;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.liskovsoft.mediaserviceinterfaces.data.MediaGroup;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItem;
import com.liskovsoft.sharedutils.prefs.GlobalPreferences;
import com.liskovsoft.youtubeapi.service.YouTubeServiceManager;
import com.liskovsoft.youtubeapi.service.YouTubeSignInService;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import io.reactivex.disposables.Disposable;
import io.reactivex.schedulers.Schedulers;

public final class YoutubeActivity extends Activity {
    private final ExecutorService worker = Executors.newCachedThreadPool();
    private FrameLayout root;
    private LinearLayout catalog, results;
    private EditText query;
    private TextView status;
    private TvPanels panels;
    private YoutubeSabrPlayback playback;
    private FrameLayout stage;
    private View selected;
    private Future<?> request;
    private Disposable login;
    private int generation;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        GlobalPreferences.instance(getApplicationContext());
        panels = new TvPanels(this);
        root = new FrameLayout(this);
        root.setBackgroundColor(android.graphics.Color.BLACK);
        setContentView(root);
        catalog = panels.column();
        int pad = panels.dp(24);
        catalog.setPadding(pad, pad, pad, pad);
        root.addView(catalog);
        LinearLayout controls = new LinearLayout(this);
        catalog.addView(controls);
        query = new EditText(this);
        query.setSingleLine(true);
        query.setHint("Pesquisar no YouTube");
        query.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        controls.addView(query, new LinearLayout.LayoutParams(0, -2, 1));
        controls.addView(panels.button("Buscar", this::search));
        controls.addView(panels.button("Início", () -> load("")));
        controls.addView(panels.button("Conta", this::account));
        query.setOnEditorActionListener((v, action, event) -> {
            if (action != EditorInfo.IME_ACTION_SEARCH) return false;
            search();
            return true;
        });
        LinearLayout shortcuts = new LinearLayout(this);
        catalog.addView(shortcuts);
        for (String[] channel : new String[][]{{"Gaules", "Gaules"}, {"TN", "todonoticias"}}) {
            shortcuts.addView(panels.button(channel[0] + " ao vivo",
                    () -> play("https://www.youtube.com/@" + channel[1] + "/live")));
        }
        status = panels.text("", 16, TvPanels.SECONDARY, false);
        catalog.addView(status);
        ScrollView scroll = new ScrollView(this);
        results = panels.column();
        scroll.addView(results);
        catalog.addView(scroll);
        load("");
    }

    private void search() {
        ((android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE))
                .hideSoftInputFromWindow(query.getWindowToken(), 0);
        load(query.getText().toString().trim());
    }

    private void load(String term) {
        int ticket = ++generation;
        if (request != null) request.cancel(true);
        results.removeAllViews();
        status.setText("Carregando vídeos…");
        request = worker.submit(() -> {
            List<MediaItem> videos = new ArrayList<>();
            HashSet<String> seen = new HashSet<>();
            try {
                List<MediaGroup> groups = term.isEmpty() ? YouTubeServiceManager.instance().getContentService().getHome()
                        : YouTubeServiceManager.instance().getContentService().getSearch(term);
                if (groups != null) for (MediaGroup group : groups) {
                    if (group == null || group.getMediaItems() == null) continue;
                    for (MediaItem item : group.getMediaItems()) {
                        if (item != null && item.getVideoId() != null && seen.add(item.getVideoId())) videos.add(item);
                    }
                }
            } catch (RuntimeException | LinkageError error) {
                android.util.Log.w("MosaicoYouTube", "Consulta ao catálogo falhou", error);
                runOnUiThread(() -> {
                    if (ticket == generation) status.setText("Falha ao consultar o YouTube. Selecione Buscar ou Início para tentar novamente.");
                });
                return;
            }
            runOnUiThread(() -> {
                if (ticket != generation) return;
                status.setText(videos.isEmpty() ? "Nenhum vídeo disponível." : term.isEmpty() ? "Recomendados" : "Resultados");
                for (MediaItem item : videos) {
                    results.addView(panels.button(item.getTitle(), () -> play(item.getVideoId())));
                }
            });
        });
    }

    private void account() {
        AlertDialog dialog = new AlertDialog.Builder(this).setTitle("Conta do YouTube")
                .setMessage("Solicitando código de acesso…").setNegativeButton("Fechar", null).create();
        dialog.setOnDismissListener(ignored -> { if (login != null) login.dispose(); });
        dialog.show();
        login = YouTubeSignInService.instance().signInObserve().subscribeOn(Schedulers.io()).subscribe(
                code -> runOnUiThread(() -> dialog.setMessage("No celular, abra yt.be/activate e informe " + code)),
                error -> runOnUiThread(() -> dialog.setMessage("O YouTube não concluiu o login.")),
                () -> runOnUiThread(() -> { if (dialog.isShowing()) { dialog.dismiss(); load(""); } }));
    }

    private void play(String address) {
        selected = getCurrentFocus();
        catalog.setVisibility(View.GONE);
        stage = new FrameLayout(this);
        root.addView(stage);
        playback = new YoutubeSabrPlayback(this, stage, address, reason ->
                new AlertDialog.Builder(this).setMessage(reason).setPositiveButton("Voltar", null)
                        .setOnDismissListener(dialog -> closePlayer()).show());
    }

    private void closePlayer() {
        if (playback == null) return;
        playback.close();
        playback = null;
        root.removeView(stage);
        catalog.setVisibility(View.VISIBLE);
        if (selected != null) selected.requestFocus();
    }

    @Override public void onBackPressed() {
        if (playback != null) closePlayer();
        else super.onBackPressed();
    }

    @Override protected void onStop() {
        closePlayer();
        super.onStop();
    }

    @Override protected void onDestroy() {
        generation++;
        worker.shutdownNow();
        if (login != null) login.dispose();
        super.onDestroy();
    }
}
