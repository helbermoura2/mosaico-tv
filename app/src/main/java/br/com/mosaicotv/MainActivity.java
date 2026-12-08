package br.com.mosaicotv;

import android.app.Activity;
import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.ClipData;
import android.content.pm.PackageInfo;
import android.net.Uri;
import android.os.Build;
import android.provider.Settings;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.Log;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewTreeObserver;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ScrollView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.view.ViewGroup;
import androidx.core.content.FileProvider;
import android.widget.TextView;

import androidx.media3.common.C;
import androidx.media3.common.VideoSize;
import androidx.media3.exoplayer.ExoPlayer;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.io.File;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends Activity {
    private static final String TAG = "MosaicoPlayback";
    private static final int ACCENT = TvPanels.ACCENT;
    private static final int INK = 0xFF091323;
    private static final int WHITE = TvPanels.TEXT;
    private static final int MUTED = TvPanels.SECONDARY;
    private static final int BORDER = 0x527F7668;

    private static final int INSTALL_PERMISSION = 42;
    private static final int RECENT_LIMIT = 12;
    private final ChannelLogos logos = new ChannelLogos();
    private final TvPanels panels = new TvPanels(this);
    private File pendingUpdate;
    private boolean updateBusy;

    private final Tile[] tiles = new Tile[4];
    private final List<Source> sources = new ArrayList<>();
    private final List<ChannelEntry> favorites = new ArrayList<>();
    /** Raw stored "favorites" entries whose playlist source is no longer
     * known (list removed or renamed). They are kept verbatim and written back
     * on every save, so a missing list never silently deletes a favorite: the
     * user is told about them in the favorites menu instead. */
    private final List<String> orphanFavoriteRaw = new ArrayList<>();
    private final List<ChannelEntry> recent = new ArrayList<>();
    private MosaicGrid mosaicGrid;
    private MosaicLayout mosaicLayout = MosaicLayout.FULL;
    private final ExecutorService loader = Executors.newSingleThreadExecutor();
    private SharedPreferences storage;
    private FrameLayout screen;
    private ScrollView home;
    private LinearLayout root;
    private PlayerControls playerControls;
    private ChannelBrowser browser;
    private LinearLayout header;
    private TextView hint;
    private TextView subtitle;
    private TextView addButton;
    private TextView modeButton;
    private int audioSlot = -1;
    private int visibleTiles = 1;
    private int expandedTile = -1;

    private static final class Source {
        final String name;
        final String url;
        List<PlaylistParser.Channel> channels;

        Source(String name, String url) {
            this.name = name;
            this.url = url;
        }
    }

    private static final class ChannelEntry {
        final Source source;
        final PlaylistParser.Channel channel;

        ChannelEntry(Source source, PlaylistParser.Channel channel) {
            this.source = source;
            this.channel = channel;
        }

        boolean matches(Source otherSource, PlaylistParser.Channel otherChannel) {
            return otherChannel != null && source == otherSource && channel.url.equals(otherChannel.url);
        }
    }

    private static final class VideoSurface extends SurfaceView {
        private float aspectRatio;

        VideoSurface(Activity activity) {
            super(activity);
        }

        void setVideoSize(VideoSize size) {
            aspectRatio = size.height > 0 ? size.width * size.pixelWidthHeightRatio / size.height : 0;
            requestLayout();
        }

        @Override protected void onMeasure(int widthSpec, int heightSpec) {
            int width = MeasureSpec.getSize(widthSpec);
            int height = MeasureSpec.getSize(heightSpec);
            if (aspectRatio > 0 && width > 0 && height > 0) {
                if (width > height * aspectRatio) width = Math.round(height * aspectRatio);
                else height = Math.round(width / aspectRatio);
            }
            setMeasuredDimension(width, height);
        }
    }

    private final class Tile {
        final int index;
        final FrameLayout frame;
        final FrameLayout videoArea;
        final VideoSurface surface;
        final TextView center;
        final TextView caption;
        final TextView audio;
        Source source;
        PlaylistParser.Channel channel;
        ExoPlayer player;
        LivePlayback playback;
        YouTubeTilePlayer youtubePlayer;
        boolean browsingFavorites;

        Tile(int index) {
            this.index = index;
            frame = new FrameLayout(MainActivity.this);
            frame.setBackground(gradient(0xE12D2D33, 0xEB14151C, 16, BORDER));
            frame.setClipToOutline(true);
            frame.setFocusable(true);
            frame.setOnClickListener(view -> {
                if ((playback != null && playback.failed())
                        || (youtubePlayer != null && youtubePlayer.failed())) startPlayer(this);
                else if (isMosaic() && channel != null) expandTile(this);
                else showTileMenu(this);
            });
            frame.setOnLongClickListener(view -> {
                if (!isMosaic() || channel == null) return false;
                showTileMenu(this);
                return true;
            });
            frame.setOnFocusChangeListener((view, focused) -> {
                if (focused && isMosaic() && index < visibleTiles && channel != null
                        && audioSlot != index) {
                    audioSlot = index;
                    updateAudio();
                    saveTiles();
                }
            });

            surface = new VideoSurface(MainActivity.this);
            surface.setVisibility(View.INVISIBLE);
            videoArea = new FrameLayout(MainActivity.this);
            videoArea.addView(surface, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
            frame.addView(videoArea, new FrameLayout.LayoutParams(-1, -1));

            center = label("", 17, WHITE, true);
            center.setGravity(Gravity.CENTER);
            frame.addView(center, new FrameLayout.LayoutParams(-1, -1));

            caption = label("", 13, WHITE, true);
            caption.setSingleLine(true);
            caption.setEllipsize(TextUtils.TruncateAt.END);
            caption.setGravity(Gravity.CENTER_VERTICAL);
            caption.setPadding(dp(12), 0, dp(12), 0);
            caption.setBackgroundColor(0xFF181920);
            FrameLayout.LayoutParams bottom = new FrameLayout.LayoutParams(-1, dp(28), Gravity.BOTTOM);
            frame.addView(caption, bottom);

            audio = label("ÁUDIO", 11, INK, true);
            audio.setPadding(dp(9), dp(4), dp(9), dp(4));
            audio.setBackground(gradient(ACCENT, 0xFFD8A867, 9, 0));
            FrameLayout.LayoutParams top = new FrameLayout.LayoutParams(-2, -2,
                    Gravity.TOP | Gravity.END);
            top.setMargins(0, dp(10), dp(12), 0);
            frame.addView(audio, top);
            refresh();
        }

        void refresh() {
            boolean fullscreen = !isMosaic() && index == fullscreenIndex() && channel != null;
            boolean showCaption = isMosaic();
            caption.setVisibility(showCaption ? View.VISIBLE : View.GONE);
            int captionHeight = showCaption ? dp(28) : 0;
            reserveCaptionSpace(videoArea, captionHeight);
            reserveCaptionSpace(center, captionHeight);
            caption.setText(channel == null ? "Quadro " + (index + 1)
                    : source.name + "  ·  " + channelLabel(source, channel));
            frame.setContentDescription(channel == null
                    ? "Quadro " + (index + 1) + ", escolher canal"
                    : caption.getText() + (audioSlot == index ? ", áudio ativo" : ""));
            audio.setVisibility(!fullscreen && audioSlot == index && channel != null
                    ? View.VISIBLE : View.GONE);
            frame.setForeground(fullscreen ? null : focusBorder(16));
            if (channel == null) {
                center.setTextColor(ACCENT);
                center.setText("＋  Escolher canal");
            }
        }

        private void reserveCaptionSpace(View view, int bottomMargin) {
            FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) view.getLayoutParams();
            if (params.bottomMargin == bottomMargin) return;
            params.bottomMargin = bottomMargin;
            view.setLayoutParams(params);
        }
    }

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        storage = getSharedPreferences("mosaico", MODE_PRIVATE);
        int savedMode = storage.getInt("resumeMode", 1);
        visibleTiles = Math.max(1, Math.min(tiles.length,
                state == null ? savedMode : state.getInt("visibleTiles", savedMode)));
        String savedLayout = storage.getString("resumeLayout", "");
        mosaicLayout = MosaicLayout.saved(state == null ? savedLayout
                : state.getString("mosaicLayout", savedLayout), visibleTiles);
        readSources();
        readEntries("favorites", favorites, Integer.MAX_VALUE);
        readEntries("recent", recent, RECENT_LIMIT);
        buildScreen();
        restoreTiles();
        // Fetch the reviewed live snapshot at startup so restored news tiles
        // can play a verified YouTube live without opening the news list.
        refreshReviewedNewsLives();
        int savedExpanded = state == null ? -1 : state.getInt("expandedTile", -1);
        if (visibleTiles > 1 && savedExpanded >= 0 && savedExpanded < visibleTiles
                && tiles[savedExpanded].channel != null) {
            expandedTile = savedExpanded;
            audioSlot = savedExpanded;
        }
        if (visibleTiles == 1 && tiles[0].channel == null) {
            for (int index = 1; index < tiles.length; index++) {
                if (tiles[index].channel != null) {
                    makePrimary(tiles[index]);
                    break;
                }
            }
        }
        applyLayout();
        if (recent.isEmpty() && tiles[0].channel != null) {
            recent.add(new ChannelEntry(tiles[0].source, tiles[0].channel));
        }
        if (state == null || state.getBoolean("showHome")) {
            showHome();
            if (state == null) showOpening();
        }
        else tiles[isMosaic() && audioSlot >= 0 ? audioSlot : fullscreenIndex()].frame.requestFocus();
    }

    private void buildScreen() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);

        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(34), dp(22), dp(34), dp(16));
        root.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF24272B, 0xFF1D1F25, 0xFF1D1B21, 0xFF0D0E12}));

        header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout titleGroup = new LinearLayout(this);
        titleGroup.setOrientation(LinearLayout.VERTICAL);
        titleGroup.addView(label("Mosaico TV", 27, WHITE, true));
        subtitle = label("", 13, MUTED, false);
        titleGroup.addView(subtitle);
        header.addView(titleGroup, new LinearLayout.LayoutParams(0, -2, 1));

        addButton = action("＋  Adicionar lista", this::addSource);
        header.addView(addButton);
        addHeaderAction("Favoritos", () -> chooseFavorites(tiles[0]));
        addHeaderAction("Configurações", this::showSettings);
        modeButton = addHeaderAction("Exibição", this::chooseMode);
        root.addView(header);

        mosaicGrid = new MosaicGrid();
        root.addView(mosaicGrid, new LinearLayout.LayoutParams(-1, 0, 1));
        for (int index = 0; index < tiles.length; index++) {
            tiles[index] = new Tile(index);
            mosaicGrid.addView(tiles[index].frame, new FrameLayout.LayoutParams(-1, -1));
        }

        hint = label("", 13, WHITE, false);
        hint.setPadding(0, dp(9), 0, 0);
        root.addView(hint);
        screen = new FrameLayout(this);
        screen.addView(root, new FrameLayout.LayoutParams(-1, -1));
        setContentView(screen);
    }

    private void showHome() {
        if (playerControls != null) playerControls.close(false);
        expandedTile = -1;
        root.setVisibility(View.GONE);
        for (Tile tile : tiles) {
            releasePlayer(tile);
            tile.surface.setVisibility(View.INVISIBLE);
        }
        if (home != null) screen.removeView(home);
        home = new ScrollView(this);
        home.setFillViewport(true);
        home.setVerticalScrollBarEnabled(false);
        home.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{0xFF292622, 0xFF1A1B22, 0xFF0E1015}));
        LinearLayout content = panels.column();
        content.setPadding(dp(38), dp(25), dp(38), dp(26));
        home.addView(content, new ScrollView.LayoutParams(-1, -2));

        LinearLayout homeHeader = new LinearLayout(this);
        homeHeader.setGravity(Gravity.CENTER_VERTICAL);
        homeHeader.addView(new MosaicLogo(this, true, null), new LinearLayout.LayoutParams(dp(176), dp(99)));
        homeHeader.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));
        homeHeader.addView(panels.button("Atualizar", this::showUpdates));
        content.addView(homeHeader);
        LinearLayout destinations = new LinearLayout(this);
        addHomeAction(destinations, "Canais", () -> chooseSource(tiles[0]));
        addHomeAction(destinations, "Favoritos", () -> chooseFavorites(tiles[0]));
        addHomeAction(destinations, "Notícias internacionais", this::showInternationalNews);
        if (!sources.isEmpty()) addHomeAction(destinations, "Mosaico", this::chooseMode);
        addHomeAction(destinations, "Minhas listas", this::manageSources);
        addHomeAction(destinations, "Configurações", this::showSettings);
        addHomeSection(content, destinations, 10);

        Tile resume = isMosaic() && audioSlot >= 0 ? tiles[audioSlot] : tiles[0];
        boolean hasResume = resume.channel != null;
        LinearLayout feature = panels.surface();
        feature.setPadding(dp(22), dp(21), dp(21), dp(21));
        feature.setBackground(panels.glass(0xFF42382F, 0xFF202128, 18, 0x86BA956D));
        LinearLayout featureLine = new LinearLayout(this);
        featureLine.setGravity(Gravity.CENTER_VERTICAL);
        if (hasResume) {
            ChannelLogos.Badge badge = channelBadge(resume.channel);
            LinearLayout.LayoutParams badgePosition = new LinearLayout.LayoutParams(dp(68), dp(55));
            badgePosition.setMarginEnd(dp(14));
            featureLine.addView(badge, badgePosition);
        }
        LinearLayout featureText = panels.column();
        panels.heading(featureText, hasResume ? (isMosaic() ? "Mosaico de " + visibleTiles + " quadros" : channelLabel(resume.source, resume.channel))
                        : "Escolha o que assistir",
                hasResume ? (isMosaic() ? "Áudio  ·  " + channelLabel(resume.source, resume.channel) : resume.source.name)
                        : sources.isEmpty() ? "Adicione uma lista para começar." : "Abra uma lista para encontrar um canal.");
        featureLine.addView(featureText, new LinearLayout.LayoutParams(0, -2, 1));
        String action = hasResume ? "Continuar assistindo" : sources.isEmpty() ? "Adicionar lista" : "Abrir canais";
        TextView primary = panels.button(action, hasResume ? () -> setMode(mosaicLayout)
                : () -> chooseSource(tiles[0]));
        primary.setBackground(featureButton());
        primary.setTextColor(0xFF271C11);
        LinearLayout.LayoutParams primaryPosition = new LinearLayout.LayoutParams(-2, -2);
        primaryPosition.setMarginStart(dp(12));
        featureLine.addView(primary, primaryPosition);
        feature.addView(featureLine);
        addHomeSection(content, feature, 16);

        if (!favorites.isEmpty()) addChannelShelf(content, "Favoritos", favorites, true);
        if (!recent.isEmpty()) addChannelShelf(content, "Assistidos recentemente", recent, false);

        screen.addView(home, new FrameLayout.LayoutParams(-1, -1));
        primary.requestFocus();
        feature.setAlpha(0.65f);
        feature.setTranslationY(dp(5));
        feature.animate().alpha(1f).translationY(0f).setDuration(190).start();
    }

    private void showOpening() {
        FrameLayout opening = new FrameLayout(this);
        opening.setBackgroundColor(0xFF0F0F11);
        opening.setClickable(true);
        opening.setFocusable(true);
        LinearLayout mark = panels.column();
        mark.setGravity(Gravity.CENTER);
        View previousFocus = getCurrentFocus();
        View homeBehindOpening = home;
        Runnable close = () -> {
            if (opening.getParent() != screen || isFinishing() || isDestroyed()) return;
            screen.removeView(opening);
            if (homeBehindOpening != null) homeBehindOpening.setVisibility(View.VISIBLE);
            if (previousFocus != null && previousFocus.isShown()) previousFocus.requestFocus();
        };
        mark.addView(new MosaicLogo(this, false, close), new LinearLayout.LayoutParams(dp(480), dp(270)));
        opening.addView(mark, new FrameLayout.LayoutParams(-1, -1));
        screen.addView(opening, new FrameLayout.LayoutParams(-1, -1));
        if (homeBehindOpening != null) homeBehindOpening.setVisibility(View.INVISIBLE);
        opening.requestFocus();
        opening.postDelayed(close, 12000);
    }

    private void addHomeSection(LinearLayout column, View view, int margin) {
        LinearLayout.LayoutParams position = new LinearLayout.LayoutParams(-1, -2);
        position.topMargin = dp(margin);
        column.addView(view, position);
    }

    private void addChannelShelf(LinearLayout content, String title, List<ChannelEntry> entries,
                                 boolean fromFavorites) {
        LinearLayout heading = new LinearLayout(this);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        heading.addView(panels.text(title, 19, WHITE, true), new LinearLayout.LayoutParams(0, -2, 1));
        if (fromFavorites && favorites.size() > 1) {
            heading.addView(panels.button("Editar ordem", this::editFavorites));
        }
        addHomeSection(content, heading, 14);
        HorizontalScrollView shelf = new HorizontalScrollView(this);
        shelf.setHorizontalScrollBarEnabled(false);
        LinearLayout cards = new LinearLayout(this);
        shelf.addView(cards, new HorizontalScrollView.LayoutParams(-2, -2));
        for (int index = 0; index < Math.min(entries.size(), RECENT_LIMIT); index++) {
            ChannelEntry entry = entries.get(index);
            LinearLayout card = new LinearLayout(this);
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setPadding(dp(10), dp(8), dp(10), dp(8));
            card.setBackground(homeCardBackground());
            card.setFocusable(true);
            card.setContentDescription(channelLabel(entry.source, entry.channel) + ", " + entry.source.name);
            card.setOnClickListener(view -> tune(tiles[0], entry, fromFavorites));
            card.setOnLongClickListener(view -> {
                editChannel(entry, this::showHome);
                return true;
            });
            card.addView(channelBadge(entry.channel), new LinearLayout.LayoutParams(dp(42), dp(37)));

            LinearLayout copy = panels.column();
            copy.setPadding(dp(9), 0, 0, 0);
            TextView name = panels.text(channelLabel(entry.source, entry.channel), 14, WHITE, true);
            name.setSingleLine();
            name.setEllipsize(TextUtils.TruncateAt.END);
            copy.addView(name);
            String country = storage.getString("channelCountry:" + channelKey(entry.source, entry.channel), "");
            TextView list = panels.text(country.isEmpty() ? entry.source.name : country, 11, MUTED, false);
            list.setSingleLine();
            list.setEllipsize(TextUtils.TruncateAt.END);
            copy.addView(list);
            card.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));
            LinearLayout.LayoutParams position = new LinearLayout.LayoutParams(dp(188), dp(66));
            if (index > 0) position.setMarginStart(dp(8));
            cards.addView(card, position);
        }
        addHomeSection(content, shelf, 6);
    }

    private StateListDrawable featureButton() {
        StateListDrawable drawable = new StateListDrawable();
        drawable.addState(new int[]{android.R.attr.state_focused},
                panels.glass(0xFFFFE8B8, 0xFFF0C789, 12, 0xFFFFF3DA));
        drawable.addState(new int[]{}, panels.glass(0xFFEACA99, 0xFFCEAA77, 12, 0));
        return drawable;
    }

    private StateListDrawable homeCardBackground() {
        StateListDrawable drawable = new StateListDrawable();
        drawable.addState(new int[]{android.R.attr.state_focused},
                panels.glass(0xFF665039, 0xFF352E29, 12, 0xFFFFDFAB));
        drawable.addState(new int[]{}, panels.glass(0xFF282830, 0xFF1A1B22, 12, BORDER));
        return drawable;
    }

    private void editFavorites() {
        if (favorites.size() < 2) return;
        List<String> names = favoritePositions();
        showMenu("Editar ordem dos favoritos", "Escolha o canal que quer mover.", names, from -> {
            ChannelEntry channel = favorites.get(from);
            showMenu("Mover " + channel.channel.name, "Escolha a nova posição.", favoritePositions(), to -> {
                if (from != to) {
                    favorites.add(to, favorites.remove(from));
                    saveEntries("favorites", favorites);
                }
                if (browser != null && browser.collection == 1) browser.selectCollection(1);
                else if (home != null) showHome();
                android.widget.Toast.makeText(this, "Posição " + (to + 1),
                        android.widget.Toast.LENGTH_SHORT).show();
            });
        });
    }

    private List<String> favoritePositions() {
        List<String> names = new ArrayList<>();
        for (int index = 0; index < favorites.size(); index++) {
            ChannelEntry entry = favorites.get(index);
            names.add((index + 1) + ".  " + channelLabel(entry.source, entry.channel) + "  ·  " + entry.source.name);
        }
        return names;
    }

    private void addHomeAction(LinearLayout row, String title, Runnable action) {
        TextView button = panels.button(title, action);
        button.setMinHeight(dp(58));
        LinearLayout.LayoutParams cell = new LinearLayout.LayoutParams(0, -2, 1);
        if (row.getChildCount() > 0) cell.setMarginStart(dp(8));
        row.addView(button, cell);
    }

    private void leaveHome() {
        if (home == null) return;
        screen.removeView(home);
        home = null;
        root.setVisibility(View.VISIBLE);
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putBoolean("showHome", home != null);
        state.putInt("visibleTiles", visibleTiles);
        state.putInt("expandedTile", expandedTile);
        state.putString("mosaicLayout", mosaicLayout.name());
    }

    private TextView addHeaderAction(String text, Runnable click) {
        LinearLayout.LayoutParams position = new LinearLayout.LayoutParams(-2, -2);
        position.setMarginStart(dp(10));
        TextView button = action(text, click);
        header.addView(button, position);
        return button;
    }

    private boolean isMosaic() {
        return visibleTiles > 1 && expandedTile < 0;
    }

    private int fullscreenIndex() {
        return expandedTile < 0 ? 0 : expandedTile;
    }

    private boolean isDisplayed(int index) {
        return expandedTile >= 0 ? index == expandedTile : index < visibleTiles;
    }

    private void expandTile(Tile tile) {
        if (!isMosaic() || tile.channel == null) return;
        expandedTile = tile.index;
        audioSlot = tile.index;
        for (Tile other : tiles) {
            if (other != tile) {
                releasePlayer(other);
                other.surface.setVisibility(View.INVISIBLE);
            }
        }
        applyLayout();
        resumePlayers();
        tile.frame.requestFocus();
        saveTiles();
    }

    private void restoreMosaic() {
        Tile focused = tiles[expandedTile];
        expandedTile = -1;
        applyLayout();
        resumePlayers();
        focused.frame.requestFocus();
    }

    private void applyLayout() {
        boolean fullscreen = !isMosaic() && tiles[fullscreenIndex()].channel != null;
        root.setPadding(dp(fullscreen ? 0 : 34), dp(fullscreen ? 0 : 22),
                dp(fullscreen ? 0 : 34), dp(fullscreen ? 0 : 16));
        header.setVisibility(fullscreen ? View.GONE : View.VISIBLE);
        modeButton.setVisibility(isMosaic() ? View.VISIBLE : View.GONE);
        hint.setVisibility(fullscreen ? View.GONE : View.VISIBLE);
        hint.setText(isMosaic()
                ? "Setas  Destaque e áudio    ·    OK  Tela cheia    ·    Segure OK  Opções    ·    Voltar  Início"
                : "OK para escolher um canal");

        LinearLayout.LayoutParams gridPosition = (LinearLayout.LayoutParams) mosaicGrid.getLayoutParams();
        gridPosition.topMargin = fullscreen ? 0 : dp(16);
        mosaicGrid.setLayoutParams(gridPosition);
        for (Tile tile : tiles) {
            tile.frame.setVisibility(isDisplayed(tile.index) ? View.VISIBLE : View.GONE);
            tile.frame.setBackground(fullscreen && tile.index == fullscreenIndex()
                    ? new android.graphics.drawable.ColorDrawable(Color.BLACK)
                    : gradient(0xE12D2D33, 0xEB14151C, 16, BORDER));
            tile.frame.setClipToOutline(!fullscreen);
        }
        updateAudio();
    }

    private void setMode(int count) {
        setMode(MosaicLayout.saved(mosaicLayout.name(), count));
    }

    private void setMode(MosaicLayout layout) {
        int count = layout.count;
        int previousExpansion = expandedTile;
        expandedTile = -1;
        if (count == 1 && previousExpansion > 0) makePrimary(tiles[previousExpansion]);
        boolean returningFromHome = home != null;
        int previousAudio = audioSlot;
        leaveHome();
        if (returningFromHome) audioSlot = previousAudio;
        if (count == 1 && tiles[0].channel == null) {
            for (int index = 1; index < visibleTiles; index++) {
                if (tiles[index].channel != null) {
                    makePrimary(tiles[index]);
                    break;
                }
            }
        }
        visibleTiles = count;
        mosaicLayout = layout;
        for (Tile tile : tiles) {
            if (tile.index >= count) {
                releasePlayer(tile);
                tile.surface.setVisibility(View.INVISIBLE);
            }
        }
        applyLayout();
        for (int index = 0; index < count; index++) {
            Tile tile = tiles[index];
            if (tile.channel != null && !hasPlayer(tile)) startPlayer(tile);
        }
        if (returningFromHome || getCurrentFocus() == null || !getCurrentFocus().isShown()) {
            tiles[isMosaic() && audioSlot >= 0 ? audioSlot : 0].frame.requestFocus();
        }
        saveTiles();
    }

    private final class MosaicGrid extends FrameLayout {
        MosaicGrid() { super(MainActivity.this); }

        @Override protected void onMeasure(int widthSpec, int heightSpec) {
            int width = MeasureSpec.getSize(widthSpec);
            int height = MeasureSpec.getSize(heightSpec);
            setMeasuredDimension(width, height);
            for (int index = 0; index < visibleTiles; index++) {
                if (!isDisplayed(index)) continue;
                getChildAt(index).measure(MeasureSpec.makeMeasureSpec(
                                edge(index, 2, width) - edge(index, 0, width), MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(edge(index, 3, height) - edge(index, 1, height),
                                MeasureSpec.EXACTLY));
            }
        }

        @Override protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
            for (int index = 0; index < visibleTiles; index++) {
                if (!isDisplayed(index)) continue;
                getChildAt(index).layout(edge(index, 0, getWidth()), edge(index, 1, getHeight()),
                        edge(index, 2, getWidth()), edge(index, 3, getHeight()));
            }
        }

        private int edge(int index, int side, int size) {
            int units = expandedTile >= 0 ? MosaicLayout.FULL.edge(0, side)
                    : mosaicLayout.edge(mosaicLayout.positionFor(index, audioSlot), side);
            int pixels = Math.round(size * units / (float) MosaicLayout.UNITS);
            if (units == 0 || units == MosaicLayout.UNITS) return pixels;
            int halfGap = Math.min(dp(5), size / 48);
            return pixels + (side < 2 ? halfGap : -halfGap);
        }
    }

    private void chooseMode() {
        LinearLayout panel = panels.surface();
        Dialog dialog = panels.dialog(panel);
        panels.heading(panel, "Modo de exibição", null);
        LinearLayout choices = null;
        LinearLayout active = null;
        int layoutIndex = 0;
        for (MosaicLayout layout : MosaicLayout.values()) {
            if (layoutIndex % 3 == 0) {
                choices = new LinearLayout(this);
                addHomeSection(panel, choices, 8);
            }
            LinearLayout choice = panels.column();
            choice.setGravity(Gravity.CENTER);
            choice.setPadding(dp(6), dp(6), dp(6), dp(6));
            choice.setBackground(panels.focusFill(layout == mosaicLayout));
            choice.setFocusable(true);
            choice.setOnClickListener(view -> {
                dialog.dismiss();
                setMode(layout);
            });
            choice.addView(new LayoutPreview(layout), new LinearLayout.LayoutParams(dp(55), dp(31)));
            String title = layout.count == 1 ? layout.title : layout.count + " · " + layout.title;
            TextView choiceLabel = panels.text(title, 13, WHITE, true);
            choiceLabel.setGravity(Gravity.CENTER);
            choiceLabel.setPadding(0, dp(4), 0, 0);
            choice.addView(choiceLabel);
            choice.setContentDescription(title + (layout == mosaicLayout ? ", selecionado" : ""));
            LinearLayout.LayoutParams cell = new LinearLayout.LayoutParams(0, -1, 1);
            if (layoutIndex % 3 != 0) cell.setMarginStart(dp(8));
            choices.addView(choice, cell);
            if (layout == mosaicLayout) active = choice;
            layoutIndex++;
        }
        panels.show(dialog, 710, -2, Gravity.CENTER);
        if (active != null) active.requestFocus();
    }

    private final class LayoutPreview extends View {
        private final MosaicLayout layout;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        LayoutPreview(MosaicLayout layout) {
            super(MainActivity.this);
            this.layout = layout;
            setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        @Override protected void onDraw(Canvas canvas) {
            for (int index = 0; index < layout.count; index++) {
                paint.setColor(index == 0 ? TvPanels.ACCENT : 0xFF786F65);
                canvas.drawRoundRect(previewEdge(index, 0, getWidth()), previewEdge(index, 1, getHeight()),
                        previewEdge(index, 2, getWidth()), previewEdge(index, 3, getHeight()),
                        dp(2), dp(2), paint);
            }
        }

        private float previewEdge(int index, int side, int size) {
            int units = layout.edge(index, side);
            float pixels = size * units / (float) MosaicLayout.UNITS;
            if (units == 0 || units == MosaicLayout.UNITS) return pixels;
            return pixels + (side < 2 ? dp(1) : -dp(1));
        }
    }

    private TextView action(String text, Runnable click) {
        return panels.button(text, click);
    }

    private StateListDrawable focusBorder(int radius) {
        StateListDrawable drawable = new StateListDrawable();
        GradientDrawable focused = gradient(Color.TRANSPARENT, Color.TRANSPARENT, radius, ACCENT);
        focused.setStroke(dp(3), ACCENT);
        drawable.addState(new int[]{android.R.attr.state_focused}, focused);
        drawable.addState(new int[]{}, gradient(Color.TRANSPARENT, Color.TRANSPARENT, radius, 0));
        return drawable;
    }

    private GradientDrawable gradient(int start, int end, int radius, int stroke) {
        GradientDrawable drawable = new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                new int[]{start, end});
        drawable.setCornerRadius(dp(radius));
        if (stroke != 0) drawable.setStroke(dp(1), stroke);
        return drawable;
    }

    private TextView label(String text, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(size);
        view.setTextColor(color);
        if (bold) view.setTypeface(Typeface.create("sans-serif-medium", Typeface.NORMAL));
        return view;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void showTileMenu(Tile tile) {
        if (tile.channel == null) {
            chooseSource(tile);
            return;
        }
        if (playerControls != null) playerControls.close(false);
        List<PlayerControls.Action> actions = new ArrayList<>();
        actions.add(new PlayerControls.Action("Anterior", PlayerControls.Icon.PREVIOUS, () -> changeChannel(tile, -1)));
        actions.add(new PlayerControls.Action("Próximo", PlayerControls.Icon.NEXT, () -> changeChannel(tile, 1)));
        actions.add(new PlayerControls.Action("Canais", PlayerControls.Icon.CHANNELS, () -> chooseSource(tile)));
        actions.add(new PlayerControls.Action("Favoritos", PlayerControls.Icon.STAR, () -> chooseFavorites(tile)));
        actions.add(new PlayerControls.Action("Mosaico", PlayerControls.Icon.GRID, this::chooseMode));
        actions.add(new PlayerControls.Action("Início", PlayerControls.Icon.HOME, this::showHome));
        boolean favorite = favoriteIndex(tile.source, tile.channel) >= 0;
        actions.add(new PlayerControls.Action(favorite ? "Desfavoritar" : "Favoritar",
                PlayerControls.Icon.FAVORITE, () -> toggleFavorite(new ChannelEntry(tile.source, tile.channel))));
        if (isMosaic()) {
            actions.add(new PlayerControls.Action("Tela cheia", PlayerControls.Icon.EXPAND, () -> expandTile(tile)));
            actions.add(new PlayerControls.Action("Remover quadro", PlayerControls.Icon.REMOVE, () -> clearTile(tile)));
        }
        actions.add(new PlayerControls.Action("Reconectar", PlayerControls.Icon.RECONNECT, () -> startPlayer(tile)));
        actions.add(new PlayerControls.Action("Configurações", PlayerControls.Icon.SETTINGS, this::showSettings));
        String detail = tile.source.name;
        if (isMosaic()) detail += "  ·  Quadro " + (tile.index + 1)
                + (audioSlot == tile.index ? "  ·  Com áudio" : "");
        playerControls = new PlayerControls(this, panels, channelBadge(tile.channel), channelLabel(tile.source, tile.channel), detail, actions,
                () -> {
                    screen.removeView(playerControls);
                    playerControls = null;
                    root.setDescendantFocusability(ViewGroup.FOCUS_BEFORE_DESCENDANTS);
                    root.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
                    if (tile.frame.isShown()) tile.frame.requestFocus();
                });
        root.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        root.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        screen.addView(playerControls, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        playerControls.open();
    }

    private void makePrimary(Tile tile) {
        Tile primary = tiles[0];
        if (tile == primary) return;
        releasePlayer(tile);
        releasePlayer(primary);
        Source previousSource = primary.source;
        PlaylistParser.Channel previousChannel = primary.channel;
        boolean previousCollection = primary.browsingFavorites;
        primary.source = tile.source;
        primary.channel = tile.channel;
        primary.browsingFavorites = tile.browsingFavorites;
        tile.source = previousSource;
        tile.channel = previousChannel;
        tile.browsingFavorites = previousCollection;
    }

    private void chooseSource(Tile tile) {
        if (sources.isEmpty()) addSource();
        else chooseFavorites(tile);
    }

    private void chooseChannel(Tile tile, Source source) {
        showChannelBrowser(tile, source, false);
    }

    // Verified snapshot is deliberately ephemeral: never replay expired YouTube IDs.
    private volatile java.util.Map<String, NewsLiveSnapshot.Live> reviewedNewsLives =
            java.util.Collections.emptyMap();
    private volatile long reviewedNewsLivesFetchedAtMs;
    private volatile long reviewedNewsLivesAttemptAtMs;
    // Last snapshot failure, kept so the user sees *why* the list is stale
    // instead of silently watching every channel go to "aguardando live".
    private volatile String reviewedNewsLivesError;
    private static final long LIVE_SNAPSHOT_FRESH_MS = 30 * 60 * 1000L;
    private static final long LIVE_SNAPSHOT_RETRY_MS = 5 * 60 * 1000L;

    private void refreshReviewedNewsLives() {
        loader.execute(() -> {
            reviewedNewsLivesAttemptAtMs = System.currentTimeMillis();
            try {
                java.util.Map<String, NewsLiveSnapshot.Live> latest =
                        NewsLiveRepository.refresh(System.currentTimeMillis() / 1000L);
                reviewedNewsLives = latest;
                reviewedNewsLivesFetchedAtMs = System.currentTimeMillis();
                reviewedNewsLivesError = null;
            } catch (Exception e) {
                // Keep the last good snapshot: a stale pipeline (expired
                // snapshot, no network, API quota) must degrade the list,
                // not blank every YouTube channel at once. Trade-off: the
                // kept video ids can be older than the 1h validity window,
                // so an ended live may be retried once — the player still
                // detects a finished live and reports it, instead of the
                // whole list silently going to "aguardando live".
                String reason = e.getMessage() == null ? e.toString() : e.getMessage();
                Log.w(TAG, "Live snapshot refresh failed, keeping last good snapshot ("
                        + reviewedNewsLives.size() + " lives): " + reason, e);
                boolean firstFailure = !reason.equals(reviewedNewsLivesError);
                reviewedNewsLivesError = reason;
                if (firstFailure) {
                    runOnUiThread(() -> {
                        if (isFinishing() || isDestroyed()) return;
                        android.widget.Toast.makeText(this,
                                "Lista de lives indisponível (" + reason
                                        + "). Mantendo a última lista válida.",
                                android.widget.Toast.LENGTH_LONG).show();
                    });
                }
            }
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed() || home != null || browser != null) return;
                // A fresh snapshot can unlock a restored news tile that was
                // waiting for its verified live.
                resumePlayers();
            });
        });
    }

    /** Refresh the reviewed snapshot when its 1h validity window is about to
     * lapse. Fetches at most every 30 minutes, and retries a failed fetch
     * after 5 minutes, so tuning a channel never blocks on the network. */
    private void refreshReviewedNewsLivesIfStale() {
        long now = System.currentTimeMillis();
        if (now - reviewedNewsLivesFetchedAtMs < LIVE_SNAPSHOT_FRESH_MS
                || now - reviewedNewsLivesAttemptAtMs < LIVE_SNAPSHOT_RETRY_MS) return;
        refreshReviewedNewsLives();
    }

    private void showInternationalNews() {
        refreshReviewedNewsLives();
        List<NewsCatalog.Entry> cached = NewsCatalogRepository.cached(this);
        if (!cached.isEmpty()) {
            showInternationalNewsList(cached);
            // Refresh for the next visit, without interrupting the current dialog.
            loader.execute(() -> {
                try { NewsCatalogRepository.refresh(this); }
                catch (Exception ignored) { /* Last valid cache remains available. */ }
            });
            return;
        }
        loader.execute(() -> {
            try {
                List<NewsCatalog.Entry> fresh = NewsCatalogRepository.refresh(this);
                runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed()) showInternationalNewsList(fresh);
                });
            } catch (Exception ignored) {
                runOnUiThread(() -> {
                    if (!isFinishing() && !isDestroyed())
                        message("Notícias internacionais", "Catálogo indisponível. Tente novamente mais tarde.");
                });
            }
        });
    }

    private void showInternationalNewsList(List<NewsCatalog.Entry> catalog) {
        if (catalog.isEmpty()) {
            message("Notícias internacionais", "Ainda não há emissoras disponíveis no catálogo.");
            return;
        }
        List<NewsCatalog.Entry> ordered = new ArrayList<>(NewsFavorites.resolve(this, catalog));
        for (NewsCatalog.Entry entry : catalog) {
            if (!NewsFavorites.contains(this, entry.id)) ordered.add(entry);
        }
        List<String> labels = new ArrayList<>();
        for (NewsCatalog.Entry entry : ordered) {
            NewsPlaybackPolicy.Decision decision =
                    NewsPlaybackPolicy.select(entry, reviewedNewsLives);
            String reviewedVideo = NewsLiveSelection.verifiedVideoId(entry, reviewedNewsLives);
            labels.add((NewsFavorites.contains(this, entry.id) ? "★ " : "☆ ")
                    + entry.name + " · " + entry.country
                    + (!reviewedVideo.isEmpty()
                            ? " · Live oficial no YouTube"
                            : decision.playable() ? " · HLS/DASH cadastrado"
                            : decision.kind == NewsPlaybackPolicy.Kind.YOUTUBE_PENDING
                                    ? " · YouTube: aguardando live verificada"
                                    : " · Aguardando fonte"));
        }
        showMenu("Notícias internacionais",
                reviewedNewsLivesError == null
                        ? "Lives oficiais verificadas e transmissões autorizadas."
                        : "Lives oficiais verificadas e transmissões autorizadas. "
                        + "Lista desatualizada: " + reviewedNewsLivesError,
                labels, index -> {
                    NewsCatalog.Entry selected = ordered.get(index);
                    boolean saved = NewsFavorites.contains(this, selected.id);
                    List<String> options = new ArrayList<>();
                    if (NewsPlaybackPolicy.select(selected, reviewedNewsLives).playable()) {
                        options.add("Assistir no mosaico");
                        if (home == null && visibleTiles > 1)
                            options.add("Escolher quadro do mosaico");
                    }
                    options.add(saved ? "Remover dos favoritos" : "Adicionar aos favoritos");
                    int position = NewsFavorites.load(this).indexOf(selected.id);
                    if (saved && position > 0) options.add("Mover para cima");
                    if (saved && position >= 0 && position < NewsFavorites.load(this).size() - 1)
                        options.add("Mover para baixo");
                    showMenu(selected.name, "Organizar favoritos internacionais", options, action -> {
                        String choice = options.get(action);
                        if ("Assistir no mosaico".equals(choice)) {
                            tuneInternationalNews(tiles[0], selected);
                            return;
                        }
                        if ("Escolher quadro do mosaico".equals(choice)) {
                            List<String> panes = new ArrayList<>();
                            for (int i = 0; i < visibleTiles; i++)
                                panes.add("Quadro " + (i + 1));
                            showMenu(selected.name, "Escolha o quadro para a transmissão.", panes,
                                    pane -> tuneInternationalNews(tiles[pane], selected));
                            return;
                        }
                        if ("Adicionar aos favoritos".equals(choice)
                                || "Remover dos favoritos".equals(choice))
                            NewsFavorites.set(this, selected.id, !saved);
                        else if ("Mover para cima".equals(choice))
                            NewsFavorites.move(this, selected.id, position - 1);
                        else if ("Mover para baixo".equals(choice))
                            NewsFavorites.move(this, selected.id, position + 1);
                        showInternationalNewsList(catalog);
                    });
                });
    }

    private void chooseFavorites(Tile tile) {
        List<NewsCatalog.Entry> cachedCatalog = NewsCatalogRepository.cached(this);
        List<NewsCatalog.Entry> news = NewsFavorites.resolve(this, cachedCatalog);
        List<String> newsOrphans = NewsFavorites.orphanIds(this, cachedCatalog);
        boolean hasNewsFavorites = !NewsFavorites.load(this).isEmpty();
        if (news.isEmpty() && !hasNewsFavorites && orphanFavoriteRaw.isEmpty()) {
            showChannelBrowser(tile, null, true);
            return;
        }
        List<String> available = new ArrayList<>();
        java.util.Map<String, ChannelEntry> iptv = new java.util.LinkedHashMap<>();
        java.util.Map<String, NewsCatalog.Entry> international = new java.util.LinkedHashMap<>();
        for (ChannelEntry entry : favorites) {
            String id = "iptv:" + channelKey(entry.source, entry.channel);
            available.add(id);
            iptv.put(id, entry);
        }
        for (NewsCatalog.Entry entry : news) {
            String id = entry.stableKey();
            available.add(id);
            international.put(id, entry);
        }
        List<String> ordered = UnifiedFavoriteOrder.reconcile(this, available);
        List<String> labels = new ArrayList<>();
        for (String id : ordered) {
            ChannelEntry channel = iptv.get(id);
            NewsCatalog.Entry entry = international.get(id);
            if (channel != null) labels.add("IPTV · " + channelLabel(channel.source, channel.channel));
            else if (entry != null) labels.add("Notícias · " + entry.name + " · " + entry.country);
        }
        int orphanCount = newsOrphans.size() + orphanFavoriteRaw.size();
        boolean catalogEmpty = cachedCatalog.isEmpty();
        if (orphanCount > 0) labels.add("Favoritos indisponíveis (" + orphanCount + ")");
        else if (catalogEmpty && hasNewsFavorites) labels.add("Atualizar catálogo de notícias");
        if (ordered.size() >= 2) labels.add("Organizar ordem dos favoritos");
        showMenu("Favoritos", "Canais IPTV e notícias na ordem escolhida.", labels, selected -> {
            if (selected < ordered.size()) {
                String id = ordered.get(selected);
                tuneFavoriteFromMenu(tile, iptv.get(id), international.get(id));
                return;
            }
            int extra = selected - ordered.size();
            if (orphanCount > 0 && extra == 0) {
                showOrphanFavorites(tile, newsOrphans);
            } else if (orphanCount == 0 && catalogEmpty && hasNewsFavorites && extra == 0) {
                showInternationalNews();
            } else {
                showUnifiedFavoriteOrder(tile, ordered, labels.subList(0, ordered.size()));
            }
        });
    }

    /** Tunes a favorite from the unified menu. In mosaic mode the user picks
     * the pane (IPTV, YouTube or news); the tuned pane owns the audio, exactly
     * as tune/tuneInternationalNews already do. Single-pane and home tune
     * straight into the given tile. */
    private void tuneFavoriteFromMenu(Tile tile, ChannelEntry channel, NewsCatalog.Entry news) {
        if (home != null || visibleTiles <= 1) {
            tuneFavoriteInto(tile, channel, news);
            return;
        }
        showMenu("Assistir em", "Escolha o quadro do mosaico.", java.util.Arrays.asList(
                "Quadro atual (Quadro " + (tile.index + 1) + ")", "Escolher outro quadro"), picked -> {
            if (picked == 0) {
                tuneFavoriteInto(tile, channel, news);
                return;
            }
            List<String> panes = new ArrayList<>();
            List<Integer> targets = new ArrayList<>();
            for (int i = 0; i < visibleTiles; i++) {
                if (i == tile.index) continue;
                panes.add("Quadro " + (i + 1));
                targets.add(i);
            }
            showMenu("Escolher quadro", "Escolha o quadro para a transmissão.", panes,
                    pane -> tuneFavoriteInto(tiles[targets.get(pane)], channel, news));
        });
    }

    private void tuneFavoriteInto(Tile tile, ChannelEntry channel, NewsCatalog.Entry news) {
        if (channel != null) tune(tile, channel, true);
        else if (news != null) tuneInternationalNews(tile, news);
    }

    /** Explains favorites that no longer resolve, without deleting anything.
     * News orphans left the catalog; IPTV orphans lost their list. Removal
     * only happens through the explicit button below. */
    private void showOrphanFavorites(Tile tile, List<String> newsOrphans) {
        List<String> lines = new ArrayList<>();
        for (String id : newsOrphans)
            lines.add("Notícias · " + id + " — saiu do catálogo");
        for (String raw : orphanFavoriteRaw)
            lines.add("IPTV · " + orphanFavoriteName(raw) + " — lista indisponível");
        String detail = "Estes favoritos foram mantidos e não serão apagados sozinhos:\n"
                + TextUtils.join("\n", lines)
                + "\n\nSe a emissora voltar ao catálogo ou a lista for adicionada de novo, "
                + "o favorito volta a funcionar.";
        LinearLayout panel = panels.surface();
        Dialog dialog = panels.dialog(panel);
        panels.heading(panel, "Favoritos indisponíveis", detail);
        if (!newsOrphans.isEmpty()) {
            TextView refresh = panels.button("Atualizar catálogo de notícias", () -> {
                dialog.dismiss();
                showInternationalNews();
            });
            LinearLayout.LayoutParams position = new LinearLayout.LayoutParams(-1, -2);
            position.topMargin = dp(15);
            panel.addView(refresh, position);
        }
        TextView remove = panels.button("Remover os favoritos indisponíveis", () -> {
            dialog.dismiss();
            removeOrphanFavorites(newsOrphans);
            android.widget.Toast.makeText(this, "Favoritos indisponíveis removidos",
                    android.widget.Toast.LENGTH_SHORT).show();
            chooseFavorites(tile);
        });
        LinearLayout.LayoutParams removePosition = new LinearLayout.LayoutParams(-1, -2);
        removePosition.topMargin = dp(10);
        panel.addView(remove, removePosition);
        TextView close = panels.button("Fechar", dialog::dismiss);
        LinearLayout.LayoutParams closePosition = new LinearLayout.LayoutParams(-1, -2);
        closePosition.topMargin = dp(10);
        panel.addView(close, closePosition);
        panels.show(dialog, 450, -2, Gravity.CENTER);
        close.requestFocus();
    }

    /** Explicit, user-confirmed removal of orphan favorites only. */
    private void removeOrphanFavorites(List<String> newsOrphans) {
        for (String id : newsOrphans) NewsFavorites.set(this, id, false);
        orphanFavoriteRaw.clear();
        saveEntries("favorites", favorites);
    }

    private void tuneInternationalNews(Tile tile, NewsCatalog.Entry entry) {
        refreshReviewedNewsLivesIfStale();
        NewsPlaybackPolicy.Decision decision =
                NewsPlaybackPolicy.select(entry, reviewedNewsLives);
        if (!decision.playable()) {
            message(entry.name, "Ainda não há transmissão oficial validada e compatível para esta emissora.");
            return;
        }
        // A transient source allows the existing Media3 player to handle approved
        // HLS/DASH on the selected tile without importing an M3U playlist.
        // Do not persist an expiring stream URL as the favorite identity.
        Source transientSource = new Source("Notícias internacionais", "news:" + entry.id);
        PlaylistParser.Channel channel = new PlaylistParser.Channel(
                entry.name, decision.url, entry.logo);
        transientSource.channels = java.util.Collections.singletonList(channel);
        boolean fromHome = home != null;
        if (fromHome) {
            visibleTiles = 1;
            mosaicLayout = MosaicLayout.FULL;
            leaveHome();
        }
        tile.source = transientSource;
        tile.channel = channel;
        tile.browsingFavorites = false;
        // The newly selected news pane owns audio in both single and mosaic modes.
        // Otherwise a previously selected, now hidden pane can leave the live muted.
        audioSlot = tile.index;
        applyLayout();
        startPlayer(tile);
        tile.frame.requestFocus();
        // Save the stable channel ID, never a potentially expiring manifest URL.
        saveTiles();
    }

    /** Mirrors a unified order move into the underlying collections, so the
     * unified list is not display-only: IPTV favorites are reordered to match
     * their relative order in the unified list, and so are the news favorites.
     * Same keys and formats as before; nothing is added or removed. */
    private void applyUnifiedOrderToCollections(List<String> ordered) {
        List<String> iptvIds = new ArrayList<>();
        java.util.Map<String, ChannelEntry> byId = new java.util.LinkedHashMap<>();
        for (ChannelEntry entry : favorites) {
            String id = "iptv:" + channelKey(entry.source, entry.channel);
            iptvIds.add(id);
            byId.putIfAbsent(id, entry);
        }
        List<String> reorderedIds = UnifiedFavoriteOrder.reorderByUnified(ordered, iptvIds);
        List<ChannelEntry> next = new ArrayList<>();
        java.util.Set<String> used = new java.util.HashSet<>();
        for (String id : reorderedIds) {
            ChannelEntry entry = byId.get(id);
            if (entry != null && used.add(id)) next.add(entry);
        }
        // Keep any duplicate favorite entries that share an id, in place.
        for (ChannelEntry entry : favorites) if (!next.contains(entry)) next.add(entry);
        if (!next.equals(favorites)) {
            favorites.clear();
            favorites.addAll(next);
            saveEntries("favorites", favorites);
        }
        NewsFavorites.reorder(this, ordered);
    }

    private void showUnifiedFavoriteOrder(Tile tile, List<String> ordered, List<String> names) {
        if (ordered.size() < 2) {
            chooseFavorites(tile);
            return;
        }
        showMenu("Organizar favoritos", "Escolha o canal para mover.", names, from -> {
            List<String> actions = new ArrayList<>();
            if (from > 0) actions.add("Mover para cima");
            if (from < ordered.size() - 1) actions.add("Mover para baixo");
            showMenu(names.get(from), "Escolha a nova posição.", actions, action -> {
                int destination = "Mover para cima".equals(actions.get(action)) ? from - 1 : from + 1;
                UnifiedFavoriteOrder.move(this, ordered, from, destination);
                List<String> moved = new ArrayList<>(ordered);
                moved.add(destination, moved.remove(from));
                applyUnifiedOrderToCollections(moved);
                chooseFavorites(tile);
            });
        });
    }

    private int favoriteIndex(Source source, PlaylistParser.Channel channel) {
        for (int index = 0; index < favorites.size(); index++) {
            if (favorites.get(index).matches(source, channel)) return index;
        }
        return -1;
    }

    private String channelKey(Source source, PlaylistParser.Channel channel) {
        return source.url.length() + ":" + source.url + channel.url;
    }

    private String channelLabel(Source source, PlaylistParser.Channel channel) {
        String key = channelKey(source, channel);
        String name = storage.getString("channelName:" + key, channel.name);
        String country = storage.getString("channelCountry:" + key, "");
        return country.isEmpty() ? name : name + " · " + country;
    }

    private void editChannel(ChannelEntry entry, Runnable refresh) {
        String key = channelKey(entry.source, entry.channel);
        LinearLayout fields = panels.surface();
        Dialog dialog = panels.dialog(fields);
        panels.heading(fields, "Editar canal", entry.channel.name);
        EditText name = input("Nome do canal", InputType.TYPE_CLASS_TEXT);
        name.setText(storage.getString("channelName:" + key, entry.channel.name));
        EditText country = input("País do canal (opcional)", InputType.TYPE_CLASS_TEXT);
        country.setText(storage.getString("channelCountry:" + key, ""));
        addField(fields, name);
        addField(fields, country);
        addField(fields, panels.button("Salvar", () -> {
            String title = name.getText().toString().trim();
            String place = country.getText().toString().trim();
            SharedPreferences.Editor editor = storage.edit();
            if (title.isEmpty() || title.equals(entry.channel.name)) editor.remove("channelName:" + key);
            else editor.putString("channelName:" + key, title);
            if (place.isEmpty()) editor.remove("channelCountry:" + key);
            else editor.putString("channelCountry:" + key, place);
            editor.apply();
            dialog.dismiss();
            for (Tile tile : tiles) tile.refresh();
            refresh.run();
        }));
        panels.show(dialog, 500, -2, Gravity.CENTER);
        name.requestFocus();
    }

    private void toggleFavorite(ChannelEntry entry) {
        int index = favoriteIndex(entry.source, entry.channel);
        if (index < 0) favorites.add(entry);
        else favorites.remove(index);
        saveEntries("favorites", favorites);
        android.widget.Toast.makeText(this, index < 0 ? "Adicionado aos favoritos"
                : "Removido dos favoritos", android.widget.Toast.LENGTH_SHORT).show();
    }

    private void tune(Tile tile, ChannelEntry entry, boolean fromFavorites) {
        boolean fromHome = home != null;
        if (fromHome) {
            visibleTiles = 1;
            mosaicLayout = MosaicLayout.FULL;
            leaveHome();
        }
        boolean firstChannel = tile.index == 0 && tile.channel == null && visibleTiles == 1;
        tile.source = entry.source;
        tile.channel = entry.channel;
        tile.browsingFavorites = fromFavorites;
        if (visibleTiles > 1) audioSlot = tile.index;
        if (firstChannel || fromHome) applyLayout();
        else updateAudio();
        startPlayer(tile);
        tile.frame.requestFocus();
        recent.removeIf(item -> item.matches(entry.source, entry.channel));
        recent.add(0, entry);
        if (recent.size() > RECENT_LIMIT) recent.remove(recent.size() - 1);
        saveEntries("recent", recent);
        saveTiles();
    }

    private void changeChannel(Tile tile, int step) {
        if (tile.channel == null) return;
        if (tile.browsingFavorites && !favorites.isEmpty()) {
            int index = favoriteIndex(tile.source, tile.channel);
            int next = index < 0 ? (step > 0 ? 0 : favorites.size() - 1)
                    : Math.floorMod(index + step, favorites.size());
            ChannelEntry entry = favorites.get(next);
            if (!entry.matches(tile.source, tile.channel)) tune(tile, entry, true);
            return;
        }
        if (tile.source.channels == null) {
            loadSource(tile.source, () -> changeChannel(tile, step));
            return;
        }
        List<PlaylistParser.Channel> channels = tile.source.channels;
        int index = 0;
        while (index < channels.size() && !channels.get(index).url.equals(tile.channel.url)) index++;
        int next = index == channels.size() ? (step > 0 ? 0 : channels.size() - 1)
                : Math.floorMod(index + step, channels.size());
        if (next != index) tune(tile, new ChannelEntry(tile.source, channels.get(next)), false);
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        int key = event.getKeyCode();
        if (browser != null) {
            if (event.getAction() == KeyEvent.ACTION_DOWN && browser.moveAcross(key)) return true;
            return super.dispatchKeyEvent(event);
        }
        if (playerControls != null) {
            if (event.getAction() == KeyEvent.ACTION_DOWN) playerControls.registerInteraction();
            if (key == KeyEvent.KEYCODE_MENU) {
                if (event.getAction() == KeyEvent.ACTION_UP) playerControls.close(true);
                return true;
            }
            return super.dispatchKeyEvent(event);
        }
        boolean channelKey = key == KeyEvent.KEYCODE_CHANNEL_UP || key == KeyEvent.KEYCODE_CHANNEL_DOWN;
        boolean horizontalKey = key == KeyEvent.KEYCODE_DPAD_LEFT || key == KeyEvent.KEYCODE_DPAD_RIGHT;
        if (home == null && (channelKey || (!isMosaic() && horizontalKey))) {
            Tile active = tiles[fullscreenIndex()];
            if (isMosaic()) {
                active = audioSlot >= 0 ? tiles[audioSlot] : null;
                View focus = getCurrentFocus();
                for (Tile tile : tiles) if (tile.frame == focus) active = tile;
            }
            if (active != null && active.channel != null) {
                if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                    changeChannel(active, key == KeyEvent.KEYCODE_CHANNEL_UP || key == KeyEvent.KEYCODE_DPAD_RIGHT ? 1 : -1);
                }
                return true;
            }
        }
        if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0
                && key == KeyEvent.KEYCODE_MENU) {
            View focused = getCurrentFocus();
            for (Tile tile : tiles) {
                if (tile.frame == focused) {
                    showTileMenu(tile);
                    return true;
                }
            }
        }
        return super.dispatchKeyEvent(event);
    }

    @Override public boolean dispatchTouchEvent(android.view.MotionEvent event) {
        if (playerControls != null) playerControls.registerInteraction();
        return super.dispatchTouchEvent(event);
    }

    @Override public void onBackPressed() {
        if (browser != null) backFromChannels();
        else if (playerControls != null) playerControls.close(true);
        else if (home == null && expandedTile >= 0) restoreMosaic();
        else if (home == null && visibleTiles == 1 && tiles[0].channel != null) {
            Tile tile = tiles[0];
            chooseFavorites(tile);
        } else if (home == null) showHome();
        else super.onBackPressed();
    }

    private void backFromChannels() {
        if (home == null && visibleTiles > 1) {
            closeChannelBrowser();
            resumePlayers();
            return;
        }
        boolean alreadyHome = home != null;
        closeChannelBrowser();
        if (!alreadyHome) showHome();
    }

    private ListView menuList() {
        ListView list = new ListView(this);
        list.setDivider(null);
        list.setDividerHeight(dp(5));
        list.setSelector(panels.glass(0xFF504331, 0xFF332A25, 10, ACCENT));
        list.setDrawSelectorOnTop(false);
        list.setPadding(dp(2), dp(3), dp(2), dp(3));
        return list;
    }

    private void showMenu(String title, String detail, List<String> items, java.util.function.IntConsumer action) {
        LinearLayout panel = panels.surface();
        panels.heading(panel, title, detail);
        ListView list = menuList();
        ArrayAdapter<String> adapter = new ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, items) {
            @Override public View getView(int position, View recycled, ViewGroup parent) {
                TextView row = recycled == null ? panels.text("", 17, WHITE, true) : (TextView) recycled;
                row.setText(getItem(position));
                row.setMinHeight(dp(47));
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(15), 0, dp(15), 0);
                return row;
            }
        };
        list.setAdapter(adapter);
        LinearLayout.LayoutParams area = new LinearLayout.LayoutParams(-1, dp(Math.min(items.size() * 52 + 6, 285)));
        area.topMargin = dp(13);
        panel.addView(list, area);
        Dialog dialog = panels.dialog(panel);
        list.setOnItemClickListener((parent, row, position, id) -> {
            dialog.dismiss();
            action.accept(position);
        });
        panels.show(dialog, 430, -2, Gravity.CENTER);
        list.requestFocus();
    }

    private void showChannelBrowser(Tile tile, Source source, boolean fromFavorites) {
        if (browser != null) closeChannelBrowser();
        if (playerControls != null) playerControls.close(false);
        for (Tile pane : tiles) {
            releasePlayer(pane);
            pane.surface.setVisibility(View.INVISIBLE);
        }
        root.setVisibility(View.GONE);
        if (home != null) home.setVisibility(View.GONE);
        browser = new ChannelBrowser(tile);
        screen.addView(browser.layout, new FrameLayout.LayoutParams(-1, -1));
        browser.layout.getViewTreeObserver().addOnGlobalFocusChangeListener(browser.focusListener);
        int initial = fromFavorites ? 1 : source == null ? 0 : sources.indexOf(source) + 2;
        browser.selectCollection(initial);
        browser.collections.setSelection(initial);
        if (fromFavorites || browser.listsCollapsed) browser.focusChannels();
        else browser.collections.requestFocus();
        if (tile.channel != null) browser.preview(new ChannelEntry(tile.source, tile.channel),
                tile.browsingFavorites);
    }

    private void closeChannelBrowser() {
        ChannelBrowser previous = browser;
        if (previous == null) return;
        browser = null;
        previous.releasePreview();
        previous.layout.getViewTreeObserver().removeOnGlobalFocusChangeListener(previous.focusListener);
        screen.removeView(previous.layout);
        if (home != null) {
            home.setVisibility(View.VISIBLE);
            showHome();
        } else {
            Tile focused = isMosaic() && audioSlot >= 0 ? tiles[audioSlot] : previous.tile;
            root.setVisibility(View.VISIBLE);
            focused.frame.requestFocus();
        }
    }

    private void resumePlayers() {
        for (int index = 0; index < visibleTiles; index++) {
            Tile tile = tiles[index];
            if (isDisplayed(index) && tile.channel != null && !hasPlayer(tile)) startPlayer(tile);
        }
    }

    /** A tile is playing when either the native player or the YouTube
     * WebView player is active. */
    private static boolean hasPlayer(Tile tile) {
        return tile.player != null || tile.youtubePlayer != null;
    }

    private final class ChannelBrowser {
        final Tile tile;
        final LinearLayout layout = panels.column();
        final ListView collections = menuList();
        final ListView channels = menuList();
        final EditText search = input("Buscar nesta lista", InputType.TYPE_CLASS_TEXT);
        final TextView listTitle = panels.text("", 21, WHITE, true);
        final TextView listHeading = panels.text("Listas", 19, WHITE, true);
        final TextView editOrder = panels.button("Editar ordem", MainActivity.this::editFavorites);
        final ViewTreeObserver.OnGlobalFocusChangeListener focusListener = (before, after) -> updateFocus(after);
        final LinearLayout left;
        final LinearLayout middle;
        final LinearLayout right;
        final TextView listStatus = panels.text("", 12, MUTED, false);
        final TextView videoStatus = panels.text("Escolha um canal", 15, MUTED, true);
        final TextView channelName = panels.text("Prévia ao vivo", 24, WHITE, true);
        final TextView channelSource = panels.text("", 13, MUTED, false);
        final VideoSurface surface = new VideoSurface(MainActivity.this);
        final List<ChannelEntry> results = new ArrayList<>();
        final ArrayAdapter<ChannelEntry> channelAdapter;
        final ArrayAdapter<String> collectionAdapter;
        final TextView openVideo;
        final TextView toggleLists;
        boolean listsCollapsed;
        List<ChannelEntry> all = java.util.Collections.emptyList();
        LivePlayback playback;
        ChannelEntry playing;
        boolean playingFavorite;
        boolean loading;
        String error;
        int collection;

        ChannelBrowser(Tile tile) {
            this.tile = tile;
            layout.setPadding(dp(28), dp(16), dp(28), dp(14));
            layout.setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
                    new int[]{0xFF272622, 0xFF1B1C23, 0xFF101116}));
            LinearLayout header = new LinearLayout(MainActivity.this);
            header.setGravity(Gravity.CENTER_VERTICAL);
            TextView title = panels.text(isMosaic() && home == null
                    ? "Canais · quadro " + (tile.index + 1) : "Canais", 25, WHITE, true);
            header.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
            toggleLists = panels.button("Recolher listas", this::toggleLists);
            LinearLayout.LayoutParams togglePosition = new LinearLayout.LayoutParams(-2, -2);
            togglePosition.setMarginEnd(dp(8));
            header.addView(toggleLists, togglePosition);
            header.addView(panels.button("Voltar", MainActivity.this::backFromChannels));
            layout.addView(header, new LinearLayout.LayoutParams(-1, -2));

            LinearLayout columns = new LinearLayout(MainActivity.this);
            LinearLayout.LayoutParams area = new LinearLayout.LayoutParams(-1, 0, 1);
            area.topMargin = dp(12);
            layout.addView(columns, area);

            left = addColumn(columns, 1f);
            left.addView(listHeading);
            List<String> names = new ArrayList<>();
            names.add("Recentes");
            names.add("Favoritos");
            for (Source source : sources) names.add(source.name);
            collectionAdapter = new ArrayAdapter<String>(MainActivity.this,
                    android.R.layout.simple_list_item_1, names) {
                @Override public View getView(int position, View recycled, ViewGroup parent) {
                    TextView row = recycled == null ? panels.text("", 15, WHITE, true) : (TextView) recycled;
                    row.setText(position == collection ? "›  " + getItem(position) : getItem(position));
                    row.setSingleLine();
                    row.setEllipsize(TextUtils.TruncateAt.END);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setMinHeight(dp(43));
                    row.setPadding(dp(11), 0, dp(9), 0);
                    row.setTextColor(position == collection ? ACCENT : WHITE);
                    return row;
                }
            };
            collections.setAdapter(collectionAdapter);
            left.addView(collections, new LinearLayout.LayoutParams(-1, 0, 1));
            collections.setOnItemClickListener((parent, view, position, id) -> selectCollection(position));

            middle = addColumn(columns, 1.55f);
            listTitle.setSingleLine();
            listTitle.setEllipsize(TextUtils.TruncateAt.END);
            middle.addView(listTitle);
            editOrder.setVisibility(View.GONE);
            addField(middle, editOrder);
            addField(middle, search);
            listStatus.setPadding(0, dp(5), 0, dp(3));
            middle.addView(listStatus);
            middle.addView(channels, new LinearLayout.LayoutParams(-1, 0, 1));
            channelAdapter = new ArrayAdapter<ChannelEntry>(MainActivity.this,
                    android.R.layout.simple_list_item_1, results) {
                @Override public View getView(int position, View recycled, ViewGroup parent) {
                    ChannelRow row = recycled == null ? new ChannelRow() : (ChannelRow) recycled;
                    ChannelEntry entry = getItem(position);
                    row.bind(entry, playing != null && entry.matches(playing.source, playing.channel));
                    return row;
                }
            };
            channels.setAdapter(channelAdapter);
            search.addTextChangedListener(new TextWatcher() {
                @Override public void beforeTextChanged(CharSequence value, int start, int count, int after) {}
                @Override public void onTextChanged(CharSequence value, int start, int before, int count) { filter(); }
                @Override public void afterTextChanged(Editable value) {}
            });
            channels.setOnItemClickListener((parent, view, position, id) -> {
                ChannelEntry entry = results.get(position);
                if (playing != null && entry.matches(playing.source, playing.channel)
                        && playback != null && !playback.failed()) {
                    openChannel();
                } else preview(entry, collection == 1);
            });
            channels.setOnItemLongClickListener((parent, view, position, id) -> {
                ChannelEntry entry = results.get(position);
                boolean saved = favoriteIndex(entry.source, entry.channel) >= 0;
                showMenu(channelLabel(entry.source, entry.channel), null, java.util.Arrays.asList(
                        "Editar nome e país", saved ? "Remover dos favoritos" : "Adicionar aos favoritos"), action -> {
                    if (action == 0) {
                        editChannel(entry, () -> {
                            filter();
                            if (playing != null) channelName.setText(channelLabel(playing.source, playing.channel));
                        });
                        return;
                    }
                    toggleFavorite(entry);
                    if (collection == 1) {
                        all = new ArrayList<>(favorites);
                        editOrder.setVisibility(favorites.size() > 1 ? View.VISIBLE : View.GONE);
                        filter();
                    } else {
                        channelAdapter.notifyDataSetChanged();
                    }
                });
                return true;
            });

            right = addColumn(columns, 2.05f);
            FrameLayout video = new FrameLayout(MainActivity.this) {
                @Override protected void onMeasure(int width, int height) {
                    int size = Math.min(dp(244), Math.round(MeasureSpec.getSize(width) * 9f / 16));
                    super.onMeasure(width, MeasureSpec.makeMeasureSpec(size, MeasureSpec.EXACTLY));
                }
            };
            video.setBackground(panels.glass(0xFF101115, 0xFF090A0D, 11, BORDER));
            video.setClipToOutline(true);
            surface.setVisibility(View.INVISIBLE);
            video.addView(surface, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
            videoStatus.setGravity(Gravity.CENTER);
            video.addView(videoStatus, new FrameLayout.LayoutParams(-1, -1));
            right.addView(video, new LinearLayout.LayoutParams(-1, -2));
            channelName.setSingleLine();
            channelName.setEllipsize(TextUtils.TruncateAt.END);
            addHomeSection(right, channelName, 12);
            channelSource.setSingleLine();
            channelSource.setEllipsize(TextUtils.TruncateAt.END);
            right.addView(channelSource);
            openVideo = panels.button(isMosaic() && home == null
                    ? "Usar neste quadro" : "Assistir em tela cheia", this::openChannel);
            openVideo.setEnabled(false);
            openVideo.setAlpha(.45f);
            addHomeSection(right, openVideo, 9);
            listsCollapsed = storage.getBoolean("channelListsCollapsed", false);
            applyListsLayout();
        }

        void focusChannels() {
            if (results.isEmpty()) search.requestFocus();
            else channels.requestFocus();
        }

        private void toggleLists() {
            listsCollapsed = !listsCollapsed;
            storage.edit().putBoolean("channelListsCollapsed", listsCollapsed).apply();
            applyListsLayout();
            if (listsCollapsed) focusChannels();
            else collections.requestFocus();
        }

        private void applyListsLayout() {
            left.setVisibility(listsCollapsed ? View.GONE : View.VISIBLE);
            LinearLayout.LayoutParams position = (LinearLayout.LayoutParams) middle.getLayoutParams();
            position.weight = listsCollapsed ? 2.55f : 1.55f;
            position.setMarginStart(listsCollapsed ? 0 : dp(9));
            middle.setLayoutParams(position);
            toggleLists.setText(listsCollapsed ? "Mostrar listas" : "Recolher listas");
        }

        private void updateFocus(View focus) {
            boolean inLists = belongsTo(focus, left);
            boolean inChannels = belongsTo(focus, middle);
            boolean inPreview = belongsTo(focus, right);
            styleColumn(left, inLists);
            styleColumn(middle, inChannels);
            styleColumn(right, inPreview);
            listHeading.setTextColor(inLists ? ACCENT : WHITE);
            listTitle.setTextColor(inChannels ? ACCENT : WHITE);
            collections.setSelector(browserSelector(belongsTo(focus, collections)));
            channels.setSelector(browserSelector(belongsTo(focus, channels)));
        }

        private boolean belongsTo(View current, View parent) {
            while (current != null) {
                if (current == parent) return true;
                current = current.getParent() instanceof View ? (View) current.getParent() : null;
            }
            return false;
        }

        private void styleColumn(LinearLayout column, boolean focused) {
            GradientDrawable background = panels.glass(focused ? 0xFF302B28 : 0xFF23242B,
                    0xFF14151B, 16, 0);
            background.setStroke(dp(focused ? 2 : 1), focused ? ACCENT : BORDER);
            column.setBackground(background);
        }

        private android.graphics.drawable.Drawable browserSelector(boolean focused) {
            return focused ? panels.glass(0xFF6C5238, 0xFF45352B, 9, 0)
                    : new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT);
        }

        private LinearLayout addColumn(LinearLayout columns, float weight) {
            LinearLayout column = panels.surface();
            column.setPadding(dp(11), dp(12), dp(11), dp(10));
            LinearLayout.LayoutParams cell = new LinearLayout.LayoutParams(0, -1, weight);
            if (columns.getChildCount() > 0) cell.setMarginStart(dp(9));
            columns.addView(column, cell);
            return column;
        }

        void selectCollection(int position) {
            if (loading && collection == position) return;
            collection = position;
            editOrder.setVisibility(position == 1 && favorites.size() > 1 ? View.VISIBLE : View.GONE);
            collectionAdapter.notifyDataSetChanged();
            listTitle.setText(collectionAdapter.getItem(position));
            all = java.util.Collections.emptyList();
            loading = false;
            error = null;
            if (position < 2) {
                all = new ArrayList<>(position == 0 ? recent : favorites);
            } else {
                Source source = sources.get(position - 2);
                if (source.channels != null) {
                    all = entriesFor(source);
                } else {
                    loading = true;
                    loader.execute(() -> loadCollection(source, position));
                }
            }
            search.setText("");
            filter();
            selectPlayingRow();
        }

        private List<ChannelEntry> entriesFor(Source source) {
            List<ChannelEntry> entries = new ArrayList<>();
            for (PlaylistParser.Channel channel : source.channels) entries.add(new ChannelEntry(source, channel));
            return entries;
        }

        private void loadCollection(Source source, int position) {
            try {
                List<PlaylistParser.Channel> items = downloadChannels(source.url);
                runOnUiThread(() -> {
                    if (browser != this) return;
                    source.channels = items;
                    refreshChannelMetadata(source);
                    if (collection != position) return;
                    loading = false;
                    error = null;
                    all = entriesFor(source);
                    filter();
                    selectPlayingRow();
                });
            } catch (IOException | IllegalArgumentException failure) {
                runOnUiThread(() -> {
                    if (browser != this || collection != position || !loading) return;
                    loading = false;
                    error = "Lista indisponível. Selecione-a para tentar de novo.";
                    filter();
                });
            }
        }

        private void filter() {
            String query = search.getText().toString().trim().toLowerCase(Locale.ROOT);
            results.clear();
            for (ChannelEntry entry : all) {
                if ((channelLabel(entry.source, entry.channel) + " " + entry.channel.name).toLowerCase(Locale.ROOT).contains(query)) results.add(entry);
            }
            int count = results.size();
            listStatus.setText(loading ? "Carregando canais…" : error != null ? error
                    : count == 0 ? "Nenhum canal" : count == 1 ? "1 canal" : count + " canais");
            channelAdapter.notifyDataSetChanged();
        }

        void preview(ChannelEntry entry, boolean fromFavorites) {
            releasePreview();
            playing = entry;
            playingFavorite = fromFavorites;
            channelName.setText(channelLabel(entry.source, entry.channel));
            channelSource.setText(entry.source.name);
            openVideo.setEnabled(true);
            openVideo.setAlpha(1f);
            channelAdapter.notifyDataSetChanged();
            selectPlayingRow();
            surface.setVideoSize(VideoSize.UNKNOWN);
            surface.setVisibility(View.VISIBLE);
            surface.setKeepScreenOn(true);
            ExoPlayer player = new ExoPlayer.Builder(MainActivity.this).build();
            player.setVideoSurfaceView(surface);
            playback = new LivePlayback(player, entry.channel.url, videoStatus::setText,
                    surface::setVideoSize);
            playback.start();
        }

        private void selectPlayingRow() {
            if (results.isEmpty()) return;
            for (int index = 0; playing != null && index < results.size(); index++) {
                if (results.get(index).matches(playing.source, playing.channel)) {
                    channels.setSelection(index);
                    return;
                }
            }
            channels.setSelection(0);
        }

        void openChannel() {
            if (playing == null) return;
            closeChannelBrowser();
            tune(tile, playing, playingFavorite);
            resumePlayers();
        }

        void releasePreview() {
            if (playback != null) playback.close();
            playback = null;
            surface.setKeepScreenOn(false);
            surface.setVisibility(View.INVISIBLE);
        }

        boolean moveAcross(int key) {
            View focus = getCurrentFocus();
            if (key == KeyEvent.KEYCODE_DPAD_RIGHT && focus == collections) {
                int selected = collections.getSelectedItemPosition();
                if (selected >= 0 && selected != collection) selectCollection(selected);
                focusChannels();
                return true;
            }
            if (key == KeyEvent.KEYCODE_DPAD_LEFT && (focus == channels || focus == search || focus == editOrder)) {
                if (listsCollapsed) toggleLists();
                else collections.requestFocus();
                return true;
            }
            if (key == KeyEvent.KEYCODE_DPAD_RIGHT && focus == channels && openVideo.isEnabled()) {
                openVideo.requestFocus();
                return true;
            }
            if (key == KeyEvent.KEYCODE_DPAD_LEFT && focus == openVideo && !results.isEmpty()) {
                channels.requestFocus();
                return true;
            }
            return false;
        }
    }

    private final class ChannelRow extends LinearLayout {
        private final ChannelLogos.Badge mark;
        private final TextView name;
        private final TextView detail;
        private final TextView star;

        ChannelRow() {
            super(MainActivity.this);
            setGravity(Gravity.CENTER_VERTICAL);
            setMinimumHeight(dp(54));
            setPadding(dp(9), dp(4), dp(12), dp(4));
            mark = logos.new Badge(MainActivity.this, panels);
            addView(mark, new LinearLayout.LayoutParams(dp(42), dp(38)));
            LinearLayout labels = panels.column();
            labels.setPadding(dp(10), 0, dp(8), 0);
            name = panels.text("", 16, WHITE, true);
            name.setSingleLine();
            name.setEllipsize(TextUtils.TruncateAt.END);
            labels.addView(name);
            detail = panels.text("", 12, MUTED, false);
            detail.setSingleLine();
            detail.setEllipsize(TextUtils.TruncateAt.END);
            labels.addView(detail);
            addView(labels, new LinearLayout.LayoutParams(0, -2, 1));
            star = panels.text("★", 15, ACCENT, true);
            addView(star);
        }

        void bind(ChannelEntry entry, boolean playing) {
            mark.bind(entry.channel);
            name.setText(channelLabel(entry.source, entry.channel));
            detail.setText(playing ? entry.source.name + "  ·  Em reprodução" : entry.source.name);
            detail.setTextColor(playing ? ACCENT : MUTED);
            star.setVisibility(favoriteIndex(entry.source, entry.channel) >= 0 ? View.VISIBLE : View.INVISIBLE);
        }
    }

    private EditText input(String hint, int type) {
        EditText input = new EditText(this);
        input.setSingleLine(true);
        input.setInputType(type);
        input.setTextSize(16);
        input.setTextColor(WHITE);
        input.setHintTextColor(MUTED);
        input.setMinHeight(dp(46));
        input.setPadding(dp(12), dp(9), dp(12), dp(9));
        input.setHint(hint);
        input.setBackground(panels.focusFill(false));
        return input;
    }

    private Dialog message(String title, String detail) {
        return prompt(title, detail, "Fechar", null);
    }

    private Dialog prompt(String title, String detail, String action, Runnable callback) {
        LinearLayout panel = panels.surface();
        Dialog dialog = panels.dialog(panel);
        panels.heading(panel, title, detail);
        TextView button = panels.button(action, () -> {
            dialog.dismiss();
            if (callback != null) callback.run();
        });
        LinearLayout.LayoutParams position = new LinearLayout.LayoutParams(-1, -2);
        position.topMargin = dp(15);
        panel.addView(button, position);
        panels.show(dialog, 450, -2, Gravity.CENTER);
        button.requestFocus();
        return dialog;
    }

    private void showSettings() {
        showMenu("Configurações", null, java.util.Arrays.asList("Minhas listas", "Atualizar aplicativo"),
                position -> {
                    if (position == 0) manageSources();
                    else showUpdates();
                });
    }

    private void showUpdates() {
        String endpoint = BuildConfig.UPDATE_FEED_URL;
        if (endpoint.isEmpty()) endpoint = storage.getString("updateFeed", "");
        if (!AppUpdate.validUrl(endpoint)) {
            message("Canal de atualização indisponível", "Esta edição ainda não tem um canal de publicação.");
            return;
        }
        checkForUpdates(endpoint);
    }

    private void checkForUpdates(String endpoint) {
        runUpdateTask("Buscando atualização", () -> AppUpdate.check(endpoint), release -> {
            try {
                if (release.code <= AppUpdate.installed(this).versionCode) {
                    message("Aplicativo atualizado", "Você já tem a versão mais recente disponível.");
                    return;
                }
                runUpdateTask("Baixando versão " + release.name,
                        () -> AppUpdate.download(getApplicationContext(), release), this::installUpdate);
            } catch (android.content.pm.PackageManager.NameNotFoundException error) {
                message("Versão indisponível", "A TV não informou a versão instalada.");
            }
        });
    }

    private <T> void runUpdateTask(String title, java.util.concurrent.Callable<T> task,
                                   java.util.function.Consumer<T> complete) {
        if (updateBusy) return;
        updateBusy = true;
        Dialog progress = message(title, "Isso pode levar alguns segundos.");
        loader.execute(() -> {
            try {
                T result = task.call();
                runOnUiThread(() -> {
                    updateBusy = false;
                    if (isFinishing() || isDestroyed() || !progress.isShowing()) return;
                    progress.dismiss();
                    complete.accept(result);
                });
            } catch (Exception error) {
                runOnUiThread(() -> {
                    updateBusy = false;
                    if (isFinishing() || isDestroyed() || !progress.isShowing()) return;
                    progress.dismiss();
                    message("Atualização indisponível", "Confira a rede, o endereço e a assinatura da versão publicada.");
                });
            }
        });
    }

    private void installUpdate(File apk) {
        try {
            if (Build.VERSION.SDK_INT >= 26 && !getPackageManager().canRequestPackageInstalls()) {
                pendingUpdate = apk;
                prompt("Permissão para instalar", "Autorize o Mosaico TV nas configurações da TV e volte ao aplicativo.",
                        "Abrir configurações", () -> {
                            try {
                                startActivityForResult(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                                        Uri.parse("package:" + getPackageName())), INSTALL_PERMISSION);
                            } catch (ActivityNotFoundException error) {
                                message("Permissão necessária", "Libere a instalação por fontes externas nas configurações da TV.");
                            }
                        });
                return;
            }
            Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".updates", apk);
            Intent install = new Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            install.setClipData(ClipData.newRawUri("Atualização do Mosaico TV", uri));
            startActivity(install);
        } catch (ActivityNotFoundException | SecurityException error) {
            message("Instalador indisponível", "Confira se a TV permite instalar aplicativos de fontes externas.");
        }
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request == INSTALL_PERMISSION && pendingUpdate != null) {
            File apk = pendingUpdate;
            pendingUpdate = null;
            if (Build.VERSION.SDK_INT >= 26 && getPackageManager().canRequestPackageInstalls()) installUpdate(apk);
        }
    }

    private void addField(LinearLayout panel, View view) {
        LinearLayout.LayoutParams position = new LinearLayout.LayoutParams(-1, -2);
        position.topMargin = dp(10);
        panel.addView(view, position);
    }

    private void addSource() {
        LinearLayout fields = panels.surface();
        Dialog dialog = panels.dialog(fields);
        panels.heading(fields, "Adicionar lista", "Importe canais por um endereço M3U ou M3U8.");
        EditText name = input("Nome da lista", InputType.TYPE_CLASS_TEXT);
        EditText url = input("URL da lista M3U ou M3U8", InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_URI);
        addField(fields, name);
        addField(fields, url);
        addField(fields, panels.button("Importar canais", () -> {
            String title = name.getText().toString().trim();
            String address = url.getText().toString().trim();
            if (title.isEmpty()) {
                name.setError("Informe um nome.");
                return;
            }
            if (!isHttpUrl(address)) {
                url.setError("Use uma URL http:// ou https:// válida.");
                return;
            }
            if (sources.stream().anyMatch(source -> source.url.equals(address))) {
                url.setError("Esta lista já foi adicionada.");
                return;
            }
            Source source = new Source(title, address);
            dialog.dismiss();
            loadSource(source, () -> {
                sources.add(source);
                saveSources();
                updateSubtitle();
                if (home != null) showHome();
                if ((home != null || visibleTiles == 1) && tiles[0].channel == null) {
                    chooseChannel(tiles[0], source);
                }
            });
        }));
        panels.show(dialog, 535, -2, Gravity.CENTER);
        name.requestFocus();
    }

    private void manageSources() {
        if (sources.isEmpty()) {
            addSource();
            return;
        }
        List<String> names = new ArrayList<>();
        names.add("＋  Adicionar lista");
        for (Source source : sources) names.add(source.name);
        showMenu("Minhas listas", null, names, position -> {
            if (position == 0) {
                addSource();
                return;
            }
            Source source = sources.get(position - 1);
            showMenu(source.name, null, java.util.Arrays.asList("Atualizar canais", "Remover lista"), action -> {
                if (action == 0) loadSource(source, this::manageSources);
                else confirmRemoveSource(source);
            });
        });
    }

    private void confirmRemoveSource(Source source) {
        prompt("Remover " + source.name + "?",
                "Os canais desta lista serão retirados da reprodução e dos favoritos.", "Remover lista", () -> {
                    for (Tile tile : tiles) {
                        if (tile.source == source) clearTile(tile);
                    }
                    sources.remove(source);
                    favorites.removeIf(entry -> entry.source == source);
                    recent.removeIf(entry -> entry.source == source);
                    // The user confirmed removing this list's favorites, so
                    // its orphan entries go away too instead of lingering.
                    orphanFavoriteRaw.removeIf(raw -> orphanFavoriteSource(raw).equals(source.url));
                    saveEntries("favorites", favorites);
                    saveEntries("recent", recent);
                    saveSources();
                    updateSubtitle();
                    if (home != null || (visibleTiles == 1 && tiles[0].channel == null)) showHome();
                });
    }

    private static boolean isHttpUrl(String value) {
        try {
            URI uri = URI.create(value);
            return uri.getHost() != null && ("https".equalsIgnoreCase(uri.getScheme())
                    || "http".equalsIgnoreCase(uri.getScheme()));
        } catch (IllegalArgumentException invalid) {
            return false;
        }
    }

    private void loadSource(Source source, Runnable complete) {
        Dialog progress = prompt("Carregando " + source.name, "Buscando canais…", "Cancelar", null);
        loader.execute(() -> {
            try {
                List<PlaylistParser.Channel> channels = downloadChannels(source.url);
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed() || !progress.isShowing()) return;
                    progress.dismiss();
                    source.channels = channels;
                    refreshChannelMetadata(source);
                    if (home != null) showHome();
                    complete.run();
                });
            } catch (IOException | IllegalArgumentException error) {
                runOnUiThread(() -> {
                    if (isFinishing() || isDestroyed() || !progress.isShowing()) return;
                    progress.dismiss();
                    message("Lista indisponível", "Confira a URL, o acesso à lista e a conexão de rede.");
                });
            }
        });
    }

    private void refreshChannelMetadata(Source source) {
        java.util.Map<String, PlaylistParser.Channel> current = new java.util.HashMap<>();
        for (PlaylistParser.Channel channel : source.channels) current.putIfAbsent(channel.url, channel);
        for (Tile tile : tiles) {
            if (tile.source == source && tile.channel != null) {
                tile.channel = current.getOrDefault(tile.channel.url, tile.channel);
            }
        }
        refreshEntries(favorites, source, current);
        refreshEntries(recent, source, current);
        saveTiles();
        saveEntries("favorites", favorites);
        saveEntries("recent", recent);
    }

    private void refreshEntries(List<ChannelEntry> entries, Source source,
                                java.util.Map<String, PlaylistParser.Channel> channels) {
        for (int index = 0; index < entries.size(); index++) {
            ChannelEntry entry = entries.get(index);
            if (entry.source != source) continue;
            PlaylistParser.Channel channel = channels.get(entry.channel.url);
            if (channel != null) entries.set(index, new ChannelEntry(source, channel));
        }
    }

    private ChannelLogos.Badge channelBadge(PlaylistParser.Channel channel) {
        ChannelLogos.Badge badge = logos.new Badge(this, panels);
        badge.bind(channel);
        return badge;
    }

    private static List<PlaylistParser.Channel> downloadChannels(String address) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) URI.create(address).toURL().openConnection();
        connection.setConnectTimeout(12000);
        connection.setReadTimeout(15000);
        try {
            try (InputStreamReader input = new InputStreamReader(connection.getInputStream(),
                    StandardCharsets.UTF_8)) {
                List<PlaylistParser.Channel> channels = PlaylistParser.parse(input,
                        URI.create(connection.getURL().toExternalForm()));
                if (channels.isEmpty()) throw new IOException("Lista sem canais");
                return channels;
            }
        } finally {
            connection.disconnect();
        }
    }

    private void startPlayer(Tile tile) {
        releasePlayer(tile);
        if (tile.source != null && tile.source.url.startsWith("news:")) {
            refreshReviewedNewsLivesIfStale();
            String newsId = tile.source.url.substring("news:".length());
            NewsCatalog.Entry current = null;
            for (NewsCatalog.Entry candidate : NewsCatalogRepository.cached(this)) {
                if (candidate.id.equals(newsId)) {
                    current = candidate;
                    break;
                }
            }
            NewsPlaybackPolicy.Decision decision =
                    current == null ? null : NewsPlaybackPolicy.select(current, reviewedNewsLives);
            if (decision == null || !decision.playable()) {
                tile.surface.setVisibility(View.INVISIBLE);
                tile.center.setText("Transmissão internacional indisponível ou não validada");
                return;
            }
            if (decision.kind == NewsPlaybackPolicy.Kind.YOUTUBE) {
                startYouTubePlayer(tile, current, decision.videoId);
                return;
            }
            // Re-resolve from the approved catalog on each player start,
            // including activity resume. Never reuse an expired saved URL.
            tile.channel = new PlaylistParser.Channel(current.name, decision.url, current.logo);
            tile.source.channels = java.util.Collections.singletonList(tile.channel);
            startExoPlayer(tile);
            return;
        }
        startExoPlayer(tile);
    }

    /** Official YouTube live for a news tile, in its own WebView. The stable
     * catalog id stays the tile identity; the video id is resolved on every
     * start, so a new live for the same channel is picked up automatically. */
    private void startYouTubePlayer(Tile tile, NewsCatalog.Entry entry, String videoId) {
        tile.surface.setVisibility(View.INVISIBLE);
        tile.center.setTextColor(WHITE);
        tile.surface.setKeepScreenOn(true);
        tile.channel = new PlaylistParser.Channel(entry.name, "", entry.logo);
        tile.source.channels = java.util.Collections.singletonList(tile.channel);
        try {
            tile.youtubePlayer = new YouTubeTilePlayer(tile.videoArea, videoId, tile.center::setText,
                    new YouTubeTilePlayer.Listener() {
                        @Override public boolean onLiveEnded() {
                            return restartYouTubeWithNewVideo(tile, entry, videoId);
                        }

                        @Override public boolean onEmbedBlocked() {
                            return startNewsFallbackPlayer(tile, entry);
                        }
                    });
            setTileAudio(tile);
            tile.youtubePlayer.start();
        } catch (Exception e) {
            // Creating the WebView player can throw (invalid video id, missing
            // or broken System WebView). An uncaught throw here runs on the UI
            // thread, kills the process and drops the user back to the TV
            // launcher — exactly the symptom in the reported video. Never let
            // a single tile take the whole app down.
            Log.w(TAG, "YouTube tile player failed for " + entry.name + " (" + videoId + ")", e);
            tile.youtubePlayer = null;
            if (!startNewsFallbackPlayerAfterYouTubeFailure(tile, entry)) {
                tile.center.setText("Incorporação do YouTube indisponível");
            }
        }
    }

    /** Same approved HLS/DASH fallback as {@link #startNewsFallbackPlayer},
     * usable when the YouTube player never got created (so its null guard
     * would refuse the normal fallback path). */
    private boolean startNewsFallbackPlayerAfterYouTubeFailure(Tile tile, NewsCatalog.Entry entry) {
        NewsPlaybackPolicy.Decision fallback = NewsPlaybackPolicy.select(entry);
        if (!fallback.playable() || fallback.kind == NewsPlaybackPolicy.Kind.YOUTUBE) return false;
        releasePlayer(tile);
        tile.channel = new PlaylistParser.Channel(entry.name, fallback.url, entry.logo);
        tile.source.channels = java.util.Collections.singletonList(tile.channel);
        startExoPlayer(tile);
        return true;
    }

    /** After a live ends, switch to a newer verified video for the same
     * catalog channel when the snapshot already has one. */
    private boolean restartYouTubeWithNewVideo(Tile tile, NewsCatalog.Entry entry, String endedVideoId) {
        if (tile.youtubePlayer == null) return false;
        refreshReviewedNewsLivesIfStale();
        String next = NewsLiveSelection.verifiedVideoId(entry, reviewedNewsLives);
        if (next.isEmpty() || next.equals(endedVideoId)) return false;
        startPlayer(tile);
        return true;
    }

    /** Embedding is not allowed for this video: fall back to an approved
     * HLS/DASH manifest for the same channel when one exists. */
    private boolean startNewsFallbackPlayer(Tile tile, NewsCatalog.Entry entry) {
        if (tile.youtubePlayer == null) return false;
        NewsPlaybackPolicy.Decision fallback = NewsPlaybackPolicy.select(entry);
        if (!fallback.playable() || fallback.kind == NewsPlaybackPolicy.Kind.YOUTUBE) return false;
        releasePlayer(tile);
        tile.channel = new PlaylistParser.Channel(entry.name, fallback.url, entry.logo);
        tile.source.channels = java.util.Collections.singletonList(tile.channel);
        startExoPlayer(tile);
        return true;
    }

    private void startExoPlayer(Tile tile) {
        tile.surface.setVideoSize(VideoSize.UNKNOWN);
        tile.surface.setVisibility(View.VISIBLE);
        tile.center.setTextColor(WHITE);
        tile.surface.setKeepScreenOn(true);
        tile.player = new ExoPlayer.Builder(this).build();
        tile.player.setVideoSurfaceView(tile.surface);
        setTileAudio(tile);
        tile.playback = new LivePlayback(tile.player, tile.channel.url, tile.center::setText,
                tile.surface::setVideoSize);
        tile.playback.start();
    }

    private void setTileAudio(Tile tile) {
        if (tile.youtubePlayer != null) {
            tile.youtubePlayer.setAudible(tile.index == audioSlot);
            return;
        }
        if (tile.player == null) return;
        boolean audible = tile.index == audioSlot;
        tile.player.setVolume(audible ? 1f : 0f);
        tile.player.setTrackSelectionParameters(tile.player.getTrackSelectionParameters()
                .buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, !audible).build());
    }

    private void updateAudio() {
        if (audioSlot < 0 || audioSlot >= visibleTiles || tiles[audioSlot].channel == null) {
            audioSlot = -1;
            for (int index = 0; index < visibleTiles; index++) {
                if (tiles[index].channel != null) {
                    audioSlot = index;
                    break;
                }
            }
        }
        for (Tile tile : tiles) {
            if (tile.index != audioSlot) setTileAudio(tile);
            tile.refresh();
        }
        if (audioSlot >= 0) setTileAudio(tiles[audioSlot]);
        updateSubtitle();
        if (mosaicGrid != null) mosaicGrid.requestLayout();
    }

    private void clearTile(Tile tile) {
        releasePlayer(tile);
        tile.channel = null;
        tile.source = null;
        tile.surface.setVisibility(View.INVISIBLE);
        tile.browsingFavorites = false;
        if (tile.index == expandedTile) restoreMosaic();
        else applyLayout();
        saveTiles();
    }

    private void releasePlayer(Tile tile) {
        if (tile.youtubePlayer != null) tile.youtubePlayer.close();
        tile.youtubePlayer = null;
        if (tile.playback != null) tile.playback.close();
        tile.playback = null;
        tile.player = null;
        tile.surface.setKeepScreenOn(false);
    }

    private void updateSubtitle() {
        int count = 0;
        for (int index = 0; index < visibleTiles; index++) if (tiles[index].channel != null) count++;
        String listCount = sources.size() == 1 ? "1 lista" : sources.size() + " listas";
        subtitle.setText(visibleTiles > 1 ? count + " de " + visibleTiles + " quadros ocupados"
                : sources.isEmpty() ? "Adicione uma lista para começar" : listCount + "  ·  Escolha um canal");
    }

    private void readSources() {
        try {
            JSONArray saved = new JSONArray(storage.getString("sources", "[]"));
            for (int i = 0; i < saved.length(); i++) {
                JSONObject item = saved.getJSONObject(i);
                sources.add(new Source(item.getString("name"), item.getString("url")));
            }
        } catch (JSONException ignored) {
            // Keep entries parsed before a malformed saved entry.
        }
    }

    private void saveSources() {
        JSONArray saved = new JSONArray();
        for (Source source : sources) {
            JSONObject item = new JSONObject();
            put(item, "name", source.name);
            put(item, "url", source.url);
            saved.put(item);
        }
        storage.edit().putString("sources", saved.toString()).apply();
    }

    private void restoreTiles() {
        try {
            JSONArray saved = new JSONArray(storage.getString("tiles", "[]"));
            for (Tile tile : tiles) {
                JSONObject item = saved.optJSONObject(tile.index);
                if (item == null) continue;
                String savedSource = item.optString("source");
                if (savedSource.startsWith("news:")) {
                    String id = savedSource.substring("news:".length());
                    for (NewsCatalog.Entry news : NewsCatalogRepository.cached(this)) {
                        if (!news.id.equals(id)) continue;
                        NewsPlaybackPolicy.Decision decision =
                                NewsPlaybackPolicy.select(news, reviewedNewsLives);
                        // Restore the tile when the channel can play now or
                        // may play once its YouTube live is verified. Never
                        // restore a channel with no YouTube identity and no
                        // approved fallback: its source was withdrawn.
                        if (decision.playable()
                                || decision.kind == NewsPlaybackPolicy.Kind.YOUTUBE_PENDING) {
                            Source transientSource = new Source("Notícias internacionais", savedSource);
                            PlaylistParser.Channel channel = new PlaylistParser.Channel(
                                    news.name, decision.url, news.logo);
                            transientSource.channels = java.util.Collections.singletonList(channel);
                            tile.source = transientSource;
                            tile.channel = channel;
                            tile.browsingFavorites = false;
                            if (audioSlot < 0 || item.optBoolean("audio")) audioSlot = tile.index;
                        }
                        break;
                    }
                    continue;
                }
                for (Source source : sources) {
                    if (source.url.equals(item.optString("source"))) {
                        tile.source = source;
                        tile.channel = new PlaylistParser.Channel(item.getString("name"),
                                item.getString("url"), item.optString("logo"));
                        tile.browsingFavorites = item.optBoolean("favorites");
                        if (audioSlot < 0 || item.optBoolean("audio")) audioSlot = tile.index;
                        break;
                    }
                }
            }
        } catch (JSONException ignored) {
            // Keep panes restored before a malformed saved entry.
        }
        updateAudio();
    }

    private void saveTiles() {
        JSONArray saved = new JSONArray();
        for (Tile tile : tiles) {
            JSONObject item = new JSONObject();
            if (tile.channel != null) {
                put(item, "source", tile.source.url);
                put(item, "name", tile.channel.name);
                // News sources are restored from the current approved catalog.
                // Never persist a temporary news stream URL.
                if (!tile.source.url.startsWith("news:"))
                    put(item, "url", tile.channel.url);
                put(item, "logo", tile.channel.logoUrl);
                if (tile.index == audioSlot) put(item, "audio", true);
                if (tile.browsingFavorites) put(item, "favorites", true);
            }
            saved.put(item);
        }
        storage.edit().putString("tiles", saved.toString()).putInt("resumeMode", visibleTiles)
                .putString("resumeLayout", mosaicLayout.name()).apply();
    }

    private void readEntries(String key, List<ChannelEntry> entries, int limit) {
        try {
            JSONArray saved = new JSONArray(storage.getString(key, "[]"));
            for (int index = 0; index < saved.length() && entries.size() < limit; index++) {
                JSONObject item = saved.getJSONObject(index);
                boolean knownSource = false;
                for (Source source : sources) {
                    if (source.url.equals(item.optString("source"))) {
                        PlaylistParser.Channel channel = new PlaylistParser.Channel(
                                item.getString("name"), item.getString("url"), item.optString("logo"));
                        entries.add(new ChannelEntry(source, channel));
                        knownSource = true;
                        break;
                    }
                }
                // A favorite whose list is gone is kept as raw JSON instead of
                // being dropped: the next save would otherwise erase it
                // silently. The user sees it in the favorites menu and only an
                // explicit action removes it.
                if (!knownSource && "favorites".equals(key))
                    orphanFavoriteRaw.add(item.toString());
            }
        } catch (JSONException ignored) {
            // Keep entries parsed before a malformed saved entry.
        }
    }

    private void saveEntries(String key, List<ChannelEntry> entries) {
        if ("favorites".equals(key)) restoreKnownOrphans(entries);
        JSONArray saved = new JSONArray();
        for (ChannelEntry entry : entries) {
            JSONObject item = new JSONObject();
            put(item, "source", entry.source.url);
            put(item, "name", entry.channel.name);
            put(item, "url", entry.channel.url);
            put(item, "logo", entry.channel.logoUrl);
            saved.put(item);
        }
        if ("favorites".equals(key)) {
            // Write orphan favorites back verbatim, so saving (reordering,
            // toggling, reloading a list) never deletes a favorite whose list
            // is missing. Skip an orphan whose list is known again (it was
            // restored above) or whose channel is already saved, to avoid
            // duplicates.
            for (String raw : orphanFavoriteRaw) {
                try {
                    JSONObject item = new JSONObject(raw);
                    String sourceUrl = item.optString("source");
                    boolean knownAgain = false;
                    for (Source source : sources)
                        if (source.url.equals(sourceUrl)) knownAgain = true;
                    boolean alreadySaved = false;
                    for (ChannelEntry entry : entries) {
                        if (entry.source.url.equals(sourceUrl)
                                && entry.channel.url.equals(item.optString("url")))
                            alreadySaved = true;
                    }
                    if (!knownAgain && !alreadySaved) saved.put(item);
                } catch (JSONException ignored) {
                    // A malformed orphan is not resurrected.
                }
            }
        }
        storage.edit().putString(key, saved.toString()).apply();
    }

    /** An orphan favorite whose list was added again in this session comes back
     * to the live favorites instead of being dropped on the next save. */
    private void restoreKnownOrphans(List<ChannelEntry> entries) {
        java.util.Iterator<String> orphans = orphanFavoriteRaw.iterator();
        while (orphans.hasNext()) {
            String raw = orphans.next();
            try {
                JSONObject item = new JSONObject(raw);
                Source known = null;
                for (Source source : sources)
                    if (source.url.equals(item.optString("source"))) known = source;
                if (known == null) continue;
                boolean alreadySaved = false;
                for (ChannelEntry entry : entries) {
                    if (entry.source == known
                            && entry.channel.url.equals(item.optString("url"))) alreadySaved = true;
                }
                if (alreadySaved) {
                    orphans.remove();
                    continue;
                }
                entries.add(new ChannelEntry(known, new PlaylistParser.Channel(
                        item.getString("name"), item.getString("url"), item.optString("logo"))));
                orphans.remove();
            } catch (JSONException ignored) {
                // A malformed orphan is not resurrected.
            }
        }
    }

    /** Display name of a raw orphan favorite entry, for the favorites menu. */
    private static String orphanFavoriteName(String raw) {
        try {
            String name = new JSONObject(raw).optString("name", "").trim();
            if (!name.isEmpty()) return name;
        } catch (JSONException ignored) {
            // Fall through to the generic label.
        }
        return "Canal sem nome";
    }

    /** Playlist URL of a raw orphan favorite entry, or "" when unreadable. */
    private static String orphanFavoriteSource(String raw) {
        try {
            return new JSONObject(raw).optString("source", "");
        } catch (JSONException ignored) {
            return "";
        }
    }

    private static void put(JSONObject item, String key, Object value) {
        try {
            item.put(key, value);
        } catch (JSONException impossible) {
            throw new IllegalArgumentException(impossible);
        }
    }

    @Override protected void onStart() {
        super.onStart();
        if (browser != null) {
            if (browser.playing != null) browser.preview(browser.playing, browser.playingFavorite);
        } else if (home == null) {
            resumePlayers();
        }
    }

    @Override protected void onStop() {
        if (browser != null) browser.releasePreview();
        if (playerControls != null) playerControls.close(false);
        for (Tile tile : tiles) releasePlayer(tile);
        super.onStop();
    }

    @Override protected void onDestroy() {
        logos.close();
        loader.shutdownNow();
        super.onDestroy();
    }
}
