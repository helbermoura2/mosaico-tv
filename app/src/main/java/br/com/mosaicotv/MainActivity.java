package br.com.mosaicotv;

import android.animation.ValueAnimator;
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
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.Messenger;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.Log;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.inputmethod.InputMethodManager;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewTreeObserver;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.ScrollView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.view.ViewGroup;
import androidx.core.content.FileProvider;
import android.widget.TextView;

import androidx.annotation.OptIn;
import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.common.TrackSelectionOverride;
import androidx.media3.common.Tracks;
import androidx.media3.common.VideoSize;
import androidx.media3.common.util.UnstableApi;
import androidx.media3.exoplayer.ExoPlayer;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;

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
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class MainActivity extends Activity implements ArgosEventBridge.Host {
    private static final String TAG = "MosaicoPlayback";
    private static final int ACCENT = DesignSystem.FOCUS;
    private static final int WHITE = DesignSystem.TEXT;
    private static final int MUTED = DesignSystem.SECONDARY;
    private static final int BORDER = DesignSystem.BORDER;

    private static final int INSTALL_PERMISSION = 42;
    private static final int RECENT_LIMIT = 12;
    private final ChannelLogos logos = new ChannelLogos();
    private final TvPanels panels = new TvPanels(this);
    private File pendingUpdate;
    private boolean updateBusy;

    private final Tile[] tiles = new Tile[4];
    private final List<Source> sources = new ArrayList<>();
    // Os 3 Gaules (beta109): Kick + BR:Gaules + BR:Gaules 1,
    // ordem/nomes/ciclo em GaulesChannels (puro, testado).
    private final Source kickDirectory = kickDirectory();
    private final Source worldDirectory = new Source("IPTV-org", CountryChannels.WORLD_URL);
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
    private FrameLayout root;
    private PlayerControls playerControls;
    private PlayerControls channelBanner;
    private Tile controlsTile;
    /** Tile whose live player is borrowed by the home feature tile. */
    private Tile homePreviewTile;
    /** Abertura em exibição: nenhum canal/home toca nem aparece. */
    private boolean openingActive;
    private Tile bannerTile;
    private ChannelBrowser browser;
    /** Long-press Back in Canais jumps to the search box (see
     * dispatchKeyEvent); these track the press in flight. */
    private final Handler backHandler = new Handler(Looper.getMainLooper());
    private ChannelBrowser backPressBrowser;
    private boolean backLongFired;
    private final Runnable backLongPress = () -> {
        if (browser == null || browser != backPressBrowser) return;
        backLongFired = true;
        browser.search.requestFocus();
        browser.search.setSelection(browser.search.length());
        InputMethodManager keyboard = getSystemService(InputMethodManager.class);
        if (keyboard != null) keyboard.showSoftInput(browser.search, 0);
    };
    // ARGOS NO MOSAICO (Fase 0): evento vindo do Argos TV pelo
    // ArgosEventSinkService. O Argos decide o que mostrar e por quanto
    // tempo; aqui desenhamos tudo em L (toggle local desligado =
    // sobreposta, escolha do usuário) e devolvemos os acks. O
    // controle não dispensa o evento (Helber, 2026-12-16): ele
    // fica o tempo dele. Fila serial do host (2026-12-18): um de
    // cada vez, tempo inteiro, nada atropela, nenhum aviso
    // perdido — SHOW com aviso na tela enfileira FIFO sem teto
    // (ArgosSerialQueue) e exibe na vez dele; argosEvent/
    // argosReplyTo são o espelho do atual da fila.
    private final Handler argosHandler = new Handler(Looper.getMainLooper());
    private ArgosEventPanel argosPanel;
    private ValueAnimator argosAnimator;
    private final ArgosSerialQueue<Messenger> argosQueue =
            new ArgosSerialQueue<>();
    private ArgosProtocol.Event argosEvent;
    private Messenger argosReplyTo;
    // Beta211 (defeito "Nuvio na frente, ouve alerta, nenhuma
    // tarja"): primeiro plano do host, ligado em onStart e
    // desligado em onStop (Activity visivel). Sem ele o host
    // registrado onCreate->onDestroy continuava "assistindo"
    // em background: heartbeat 1, SHOW aceito, L invisivel e
    // watchdog mandando ACK_SHOWING sem frame, com o Argos
    // narrando pelo ack e sem desenhar o overlay. A flag entra
    // em argosWatching (ArgosWatchingGate) e no startOnce:
    // fora de primeiro plano, watching=false, heartbeat 0,
    // SHOW volta not_watching e nenhum ACK_SHOWING sai.
    private boolean argosForeground;
    /** Frame de radar de aviso enfileirado, aplicado ao exibir. */
    private static final class PendingArgosFrame {
        final android.graphics.Bitmap bitmap;
        final ArgosProtocol.FrameMeta meta;

        PendingArgosFrame(android.graphics.Bitmap bitmap,
                          ArgosProtocol.FrameMeta meta) {
            this.bitmap = bitmap;
            this.meta = meta;
        }
    }

    private final Map<String, PendingArgosFrame> argosPendingFrames =
            new HashMap<>();
    /** Montagem da sequencia animada por evento (beta117). */
    private final Map<String,
            ArgosMapSequenceAssembler<android.graphics.Bitmap>>
            argosSequenceAssemblers = new HashMap<>();
    /** Sequencia completa de aviso enfileirado, aplicada ao exibir. */
    private final Map<String, java.util.List<
            ArgosMapSequenceAssembler.Frame<android.graphics.Bitmap>>>
            argosPendingSequences = new HashMap<>();
    private int argosAnimationGeneration;
    private final Runnable argosAutoExit = () ->
            finishArgosEvent(ArgosProtocol.REASON_FINISHED, true);

    private LinearLayout header;
    private TextView hint;
    private TextView subtitle;
    private TextView addButton;
    private TextView modeButton;
    private int audioSlot = -1;
    private Tile youtubeControlsTile;
    private Tile officialControlsTile;
    // MEETUBE EMBUTIDO: o botão YouTube da home abre direto aqui,
    // sem anúncio e sem app separado. Ele é filho extra da grade,
    // para o L recolher a grade sem recarregar a página.
    // visibleTiles/expandedTile de antes da abertura ficam guardados
    // e voltam no fechamento, sem saveTiles: abrir o MeeTube não
    // reescreve a composição salva do mosaico.
    private InternalYouTubePlayer meetubePlayer;
    private int meetubeSavedVisibleTiles = -1;
    private int meetubeSavedExpandedTile = -1;
    private boolean meetubeBackLongFired;
    private boolean meetubeReturnHomeOnStart;
    // Canal do YouTube no MeeTube (beta129): o MeeTube aberto como
    // canal em tela cheia, não pelo botão da home. O controle é do
    // Mosaico como em qualquer canal (MeeTubeChannelKeys): OK abre
    // o menu/display do canal, laterais trocam de canal e Voltar
    // sai direto para a lista de Canais (ou ao mosaico, se veio de
    // quadra expandida), sem passar pela home do MeeTube.
    private boolean meetubeChannelMode;
    private int meetubeChannelTile = -1;
    private String meetubeChannelVideoId = "";
    private boolean meetubeChannelFromMosaic;
    // Prévia grande da home (beta129): MeeTube mudo e sem
    // foco no "Continuar assistindo", reaproveitado ao Retomar.
    // Motor sem página na rota normal; página em modo prévia
    // só na emergência anti-robô/login sem HLS (beta139).
    private InternalYouTubePlayer homeMeeTubePreview;
    private int homeMeeTubePreviewTile = -1;
    private String homeMeeTubePreviewVideoId = "";
    private String homeMeeTubePreviewFailedVideoId = "";
    private boolean preserveHomeMeeTubePreview;
    /** Prévia de página de Canais adotada ao abrir o canal
     * (beta140): sem isto ela era destruída e a tela cheia
     * recriava a página, mostrando a home dela de novo. */
    private MeeTubeEmbeddedPlayer pendingBrowserPage;
    private String pendingBrowserPageVideoId = "";
    private FrameLayout homeFeature;
    // Mini player da página aberto (beta128): Voltar volta ao vídeo.
    private boolean meetubeMiniPlayerActive;
    // Filme em tela cheia na página (beta130): Voltar sai do
    // MeeTube, sem cair no loop mini<->vídeo.
    private boolean meetubeWatchingFullscreen;
    private final Runnable meetubeBackLongPress = () -> {
        if (meetubePlayer == null) return;
        meetubeBackLongFired = true;
        exitMeeTube();
    };
    private int visibleTiles = 1;
    private List<NewsCatalog.Entry> newsCatalogCache;
    private long newsCatalogCacheAtMs;
    private int expandedTile = -1;
    /** Mosaic chrome (header + hint) floats over the edge-to-edge grid
     * and hides after a few idle seconds; any key brings it back.
     * Beta152: a legenda é pequena, translúcida, encostada na
     * borda inferior e some com fade — depois de sumir, só uma
     * tecla a traz de volta (relayout sem tecla, não). */
    private boolean mosaicHintAutoHidden;
    private final Handler chromeHandler = new Handler(Looper.getMainLooper());
    private final Runnable hideMosaicChrome = () -> {
        if (meetubePlayer != null) return;
        if (!isMosaic() || home != null || root.getVisibility() != View.VISIBLE) return;
        if (header.hasFocus()) {
            // Never hide the header from under the user's focus.
            chromeHandler.postDelayed(this.hideMosaicChrome,
                    MosaicHintChrome.VISIBLE_MS);
            return;
        }
        header.setVisibility(View.GONE);
        mosaicHintAutoHidden = true;
        hint.animate().cancel();
        hint.animate().alpha(0f)
                .setDuration(MosaicHintChrome.FADE_MS)
                .withEndAction(() -> {
                    hint.setVisibility(View.GONE);
                    hint.setAlpha(1f);
                })
                .start();
    };

    private static final class Source {
        final String name;
        final String url;
        List<PlaylistParser.Channel> channels;

        Source(String name, String url) {
            this.name = name;
            this.url = url;
        }

        // Identidade pela URL: fonte restaurada do estado salvo
        // é outro objeto com a mesma URL — sem isto, contains/
        // indexOf falhavam e a tela Canais caía na primeira
        // lista (Portugal) em vez da lista do canal tocando.
        @Override public boolean equals(Object other) {
            return other instanceof Source
                    && url.equals(((Source) other).url);
        }

        @Override public int hashCode() {
            return url.hashCode();
        }
    }

    private static Source kickDirectory() {
        Source source = new Source("Kick", KickLive.GAULES);
        source.channels = Collections.singletonList(
                new PlaylistParser.Channel("Gaules · Kick", KickLive.GAULES, KickLive.LOGO, "BR"));
        return source;
    }

    private static final class ChannelEntry {
        final Source source;
        final PlaylistParser.Channel channel;

        ChannelEntry(Source source, PlaylistParser.Channel channel) {
            this.source = source;
            this.channel = channel;
        }

        boolean matches(Source otherSource, PlaylistParser.Channel otherChannel) {
            return otherChannel != null && source.equals(otherSource) && channel.url.equals(otherChannel.url);
        }
    }

    enum PictureFormat {
        ORIGINAL("Original", 0), FOUR_THREE("4:3", 4f / 3), WIDE("16:9", 16f / 9),
        STRETCH("Estender", 0), FILL("Preencher tela", 0);

        final String label;
        final float ratio;

        PictureFormat(String label, float ratio) {
            this.label = label;
            this.ratio = ratio;
        }
    }

    private PictureFormat pictureFormat = PictureFormat.ORIGINAL;

    /**
     * Superfície de vídeo de um tile (e dos previews). Duas defesas
     * contra o bug visto na TV em 2026-12-15 (mosaico 2x2 com o L do
     * Argos ativo: o quadrante da CNN Brasil, com áudio, duplicava a
     * imagem lado a lado dentro do quadrante, os outros normais):
     *
     * 1. O buffer da superfície fica FIXO no tamanho de exibição do
     *    stream (setFixedSize), desacoplado do tamanho da view. Sem
     *    isso, recolher para o L redimensiona a superfície junto com
     *    o quadrante a cada frame da animação, e o compositor/HWC da
     *    TV pode ficar com o crop/transform do buffer velho — a
     *    imagem repetida em duas metades. Com o buffer fixo, quem
     *    muda é só o retângulo de exibição, que o compositor escala.
     * 2. A medida da view é sempre PAR (evenPixels): quadrante
     *    recolhido caía em largura ímpar (743 px na beta90, 725 px
     *    na geometria da beta91 em 1080p), e plano de hardware com
     *    largura ímpar é outro caminho de tiling/duplicação em SoC
     *    de TV. Um pixel a menos não aparece; a duplicação, sim.
     */
    static final class VideoSurface extends SurfaceView {
        private float aspectRatio;
        private PictureFormat format = PictureFormat.ORIGINAL;
        private int fixedWidth;
        private int fixedHeight;
        private int streamWidth;
        private int streamHeight;
        private int measuredWidth;
        private int measuredHeight;

        VideoSurface(Activity activity) {
            super(activity);
        }

        void setVideoSize(VideoSize size) {
            aspectRatio = size.height > 0 ? size.width * size.pixelWidthHeightRatio / size.height : 0;
            if (size.width > 0 && size.height > 0) {
                // Tamanho de exibição (pixel anamórfico e rotação
                // aplicados), limitado ao painel: stream 4K num
                // quadrante não precisa de buffer 4K, e em tela cheia
                // o limite é a própria tela, sem perder resolução.
                int displayWidth = Math.round(size.width * size.pixelWidthHeightRatio);
                int displayHeight = size.height;
                if (size.unappliedRotationDegrees == 90
                        || size.unappliedRotationDegrees == 270) {
                    int swap = displayWidth;
                    displayWidth = displayHeight;
                    displayHeight = swap;
                }
                android.util.DisplayMetrics metrics =
                        getResources().getDisplayMetrics();
                int cap = Math.max(metrics.widthPixels, metrics.heightPixels);
                if (cap > 0 && Math.max(displayWidth, displayHeight) > cap) {
                    float scale = cap / (float) Math.max(displayWidth, displayHeight);
                    displayWidth = Math.round(displayWidth * scale);
                    displayHeight = Math.round(displayHeight * scale);
                }
                streamWidth = evenPixels(displayWidth);
                streamHeight = evenPixels(displayHeight);
                applyFixedSize();
            }
            requestLayout();
        }

        void setPictureFormat(PictureFormat format) {
            this.format = format;
            applyFixedSize();
            requestLayout();
        }

        /**
         * Buffer da superfície. Fora do Preencher, fixo no tamanho
         * do stream (defesa do quadrante duplicado, acima). No
         * Preencher, fixo na proporção do TILE medido: é o codec,
         * com VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING, que
         * corta o centro do frame para a proporção do quadro.
         * Antes a view media maior que o tile para "preencher" e a
         * superfície vazava sobre os vizinhos — mosaico de 2, 3 e
         * variantes lascados na TV (Helber, 2026-12-16: no de 3,
         * a divisória caía em ~60% em vez dos 66% do layout,
         * porque a superfície do quadro pequeno invadia o grande).
         * Só redimensiona quando a proporção muda de verdade: no
         * recolhimento do L a grade escala uniforme, a proporção
         * do tile não muda e o buffer fica quieto.
         */
        private void applyFixedSize() {
            int width = streamWidth;
            int height = streamHeight;
            if (format == PictureFormat.FILL
                    && measuredWidth > 0 && measuredHeight > 0) {
                width = measuredWidth;
                height = measuredHeight;
                if (fixedWidth > 0 && fixedHeight > 0
                        && Math.abs(width / (float) height
                                - fixedWidth / (float) fixedHeight) < 0.01f) {
                    return;
                }
            }
            if (width <= 0 || height <= 0) return;
            if (width == fixedWidth && height == fixedHeight) return;
            fixedWidth = width;
            fixedHeight = height;
            getHolder().setFixedSize(fixedWidth, fixedHeight);
        }

        @Override protected void onMeasure(int widthSpec, int heightSpec) {
            int width = MeasureSpec.getSize(widthSpec);
            int height = MeasureSpec.getSize(heightSpec);
            float ratio = format.ratio > 0 ? format.ratio : aspectRatio;
            // Preencher e Estender ocupam o quadro inteiro, nunca
            // além dele: quem corta (Preencher) ou estica
            // (Estender) é o codec/display, dentro do tile. Medir
            // maior que o pai vazava a superfície sobre os tiles
            // vizinhos em todos os layouts de 2/3/4 cujos quadros
            // não são 16:9, com e sem L.
            if (format != PictureFormat.STRETCH
                    && format != PictureFormat.FILL
                    && ratio > 0 && width > 0 && height > 0) {
                if (width > height * ratio) width = Math.round(height * ratio);
                else height = Math.round(width / ratio);
            }
            measuredWidth = evenPixels(width);
            measuredHeight = evenPixels(height);
            setMeasuredDimension(measuredWidth, measuredHeight);
            applyFixedSize();
        }
    }

    /** Maior par <= value (mínimo 2 se value > 0): geometria de
     * superfície sempre par, ver VideoSurface. */
    static int evenPixels(int value) {
        if (value <= 0) return value;
        return Math.max(2, value & ~1);
    }

    /**
     * Borda de quadra do mosaico em pixels (beta217, pedido do
     * Helber ao ver o Mosaico Mobile: "Na tv nao pode ser assim,
     * um grudado no outro?"): quadras grudadas, sem respiro entre
     * elas e sem margem externa, preenchendo a tela inteira (ou o
     * retângulo recolhido do L). A borda compartilhada é o mesmo
     * cálculo dos dois lados, então vizinhas encostam exatamente;
     * bordas pares mantêm a geometria de superfície da beta91.
     */
    static int mosaicEdgePixels(int units, int size) {
        return evenPixels(Math.round(size * units
                / (float) MosaicLayout.UNITS));
    }

    /**
     * Grau de recolhimento da GRADE no mosaico, em passos de 1/4.
     * A animação do L interpola 600 ms; aplicar cada frame
     * redimensiona as 4 superfícies ~36 vezes seguidas, e foi nesse
     * churn que o quadrante com áudio duplicou a imagem na TV
     * (2026-12-15). Em passos, a grade muda de tamanho no máximo 4
     * vezes por entrada/saída — a coluna e a tarja continuam suaves
     * (grau cru no painel), só o retângulo do vídeo anda em degraus
     * curtos. Em tela cheia (uma superfície, recolhimento aprovado
     * liso na beta87) o grau continua contínuo.
     */
    static float mosaicSqueezeStep(float squeeze) {
        return Math.round(Math.max(0f, Math.min(1f, squeeze)) * 4f) / 4f;
    }

    /**
     * Progresso da SAÍDA do L no mosaico, nos mesmos passos de 1/4
     * da geometria. Na entrada o painel (coluna/tarja) anima suave
     * e só a grade anda em degraus; na saída, aplicar cada frame dos
     * 600 ms redesenhava o painel inteiro (invalidate +
     * requestLayout da tarja) ~36 vezes competindo com os 4
     * decodificadores expandindo — os lags ao voltar ao normal que
     * o Helber viu no mosaico de 4 (2026-12-16). Em passos, a saída
     * aplica no máximo 5 frações: grade, coluna e tarja andam
     * juntas em degraus curtos e nenhum frame intermediário
     * redimensiona superfície nem redesenha o painel.
     */
    static float argosExitStep(float progress) {
        return Math.round(Math.max(0f, Math.min(1f, progress)) * 4f) / 4f;
    }

    /**
     * Fração da tela que continua sendo a área do vídeo/superfície
     * enquanto o L recolhe: 1 sem L, {@code scale} com o L inteiro.
     * Controles, home e Canais usam a mesma fração para caber ao
     * lado da coluna/tarja. O Argos não consome tecla nenhuma:
     * OK/Voltar comandam a tela de baixo e o aviso fica o tempo
     * inteiro dele (Helber, 2026-12-20).
     */
    static float argosSurfaceFraction(float degree, float scale) {
        float clampedDegree = Math.max(0f, Math.min(1f, degree));
        float clampedScale = Math.max(0f, Math.min(1f, scale));
        return 1f - (1f - clampedScale) * clampedDegree;
    }

    /** Modo de escala do codec conforme o formato da imagem:
     * Preencher corta o centro do frame para a proporção do
     * quadro (buffer na proporção do tile, ver VideoSurface);
     * os demais encaixam sem cortar. */
    @OptIn(markerClass = UnstableApi.class)
    private void applyPictureScaling(ExoPlayer player) {
        if (player == null) return;
        player.setVideoScalingMode(pictureFormat == PictureFormat.FILL
                ? C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING
                : C.VIDEO_SCALING_MODE_SCALE_TO_FIT);
    }

    private final class Tile {
        final int index;
        final FrameLayout frame;
        final FrameLayout videoArea;
        final VideoSurface surface;
        final TextView center;
        final ChannelLogos.Badge officialBadge;
        boolean officialPlaceholder;
        /** Espera anti-robô viva (beta179): thumbnail/logo,
         * contagem e pulso premium, nunca quadra preta. */
        boolean botWaiting;
        long botWaitingUntilMs;
        String botWaitingVideoId = "";
        int botWaitingToken;
        final TextView caption;
        final LinearLayout audio;
        Source source;
        PlaylistParser.Channel channel;
        ExoPlayer player;
        LivePlayback playback;
        YouTubeTilePlayer youtubePlayer;
        /** Motor do MeeTube sem página na quadra (beta129). */
        MeeTubeEnginePlayer enginePlayer;
        /** Única página de emergência da quadra (beta140). */
        MeeTubeEmbeddedPlayer pagePlayer;
        /** Página oficial da emissora (TV Aberta trial). */
        OfficialPagePlayer officialPagePlayer;
        String pageVideoId = "";
        /** Queda do motor nesta live (proteção/encerrada): a
         * reserva é o HLS/DASH aprovado ou nova tentativa do
         * motor — o oficial foi arrancado (beta135). */
        String engineFailedVideoId = "";
        int engineFailures;
        long engineFailedAtMs;
        /** Agendamento de nova tentativa do motor (beta150):
         * só o último vale — falha da página, do motor e
         * espera do freio agendavam sondagens duplicadas para
         * a mesma quadra, todas disparando juntas no fim do
         * freio contra o visitante. */
        int engineRetryToken;
        /** Live que terminou nesta quadra (beta218): nunca
         * resintonizar o mesmo vídeo; espera o snapshot
         * nomear o próximo jornal. */
        String endedVideoId = "";
        /** Stream identification for the banner/menu subtitle
         * ("Full HD 1920×1080 · H.264 · AAC 2.0", or "YouTube"). */
        String streamInfo = "";
        boolean browsingFavorites;
        List<ChannelEntry> countryOrder = Collections.emptyList();

        Tile(int index) {
            this.index = index;
            frame = new FrameLayout(MainActivity.this);
            frame.setId(View.generateViewId());
            frame.setBackground(gradient(DesignSystem.BACKGROUND, DesignSystem.SURFACE_SOFT, DesignSystem.RADIUS_CARD, BORDER));
            frame.setClipToOutline(true);
            frame.setFocusable(true);
            frame.setOnClickListener(view -> {
                if (isMosaic() && channel != null) expandTile(this);
                else if ((playback != null && playback.failed())
                        || (youtubePlayer != null && youtubePlayer.failed())
                        || (enginePlayer != null && enginePlayer.failed())
                        || (officialPagePlayer != null && officialPagePlayer.failed())) startPlayer(this);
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
                    if (botWaiting) transferMosaicPageTo(this, false);
                }
            });

            surface = new VideoSurface(MainActivity.this);
            surface.setPictureFormat(pictureFormat);
            surface.setVisibility(View.INVISIBLE);
            videoArea = new FrameLayout(MainActivity.this);
            videoArea.setClipChildren(true);
            frame.setClipChildren(true);
            videoArea.addView(surface, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
            frame.addView(videoArea, new FrameLayout.LayoutParams(-1, -1));

            center = label("", 17, WHITE, true);
            center.setGravity(Gravity.CENTER);
            frame.addView(center, new FrameLayout.LayoutParams(-1, -1));
            // Prévia da página oficial (quadra/home): logo da
            // emissora + status, WebView nunca carregando fora
            // da tela cheia.
            officialBadge = logos.new Badge(MainActivity.this, panels);
            officialBadge.setBackground(null);
            officialBadge.setInitialsSize(30);
            officialBadge.setImagePadding(8);
            officialBadge.setVisibility(View.GONE);
            FrameLayout.LayoutParams badgePosition =
                    new FrameLayout.LayoutParams(dp(150), dp(84),
                            Gravity.CENTER);
            badgePosition.bottomMargin = dp(76);
            frame.addView(officialBadge, badgePosition);

            // Beta153 (pedido do Helber: nome do canal "em cima
            // no canto e nao embaixo"): pílula pequena e
            // translúcida no canto superior esquerdo da quadra.
            // O selo Áudio mora no canto direito; a margem final
            // reservada faz o nome longo encolher com reticências
            // antes de encostar nele.
            caption = label("", MosaicTileLabel.TEXT_SIZE_SP,
                    MosaicTileLabel.TEXT_COLOR, true);
            caption.setClickable(false);
            caption.setFocusable(false);
            caption.setSingleLine(true);
            caption.setEllipsize(TextUtils.TruncateAt.END);
            caption.setGravity(Gravity.CENTER_VERTICAL);
            caption.setPadding(dp(MosaicTileLabel.HORIZONTAL_PADDING_DP),
                    dp(MosaicTileLabel.VERTICAL_PADDING_DP),
                    dp(MosaicTileLabel.HORIZONTAL_PADDING_DP),
                    dp(MosaicTileLabel.VERTICAL_PADDING_DP));
            GradientDrawable captionPill = new GradientDrawable();
            captionPill.setColor(MosaicTileLabel.BACKGROUND_COLOR);
            captionPill.setCornerRadius(dp(999));
            captionPill.setStroke(1, MosaicTileLabel.STROKE_COLOR);
            caption.setBackground(captionPill);
            FrameLayout.LayoutParams topStart = new FrameLayout.LayoutParams(
                    -2, -2, Gravity.TOP | Gravity.START);
            topStart.setMargins(dp(MosaicTileLabel.START_MARGIN_DP),
                    dp(MosaicTileLabel.TOP_MARGIN_DP),
                    dp(MosaicTileLabel.END_RESERVE_DP), 0);
            frame.addView(caption, topStart);

            audio = new LinearLayout(MainActivity.this);
            audio.setOrientation(LinearLayout.HORIZONTAL);
            audio.setGravity(Gravity.CENTER_VERTICAL);
            audio.setPadding(dp(9), dp(4), dp(10), dp(4));
            audio.setBackground(LiquidGlass.panel(MainActivity.this,
                    0xD9141822, 0xD90A0C12, DesignSystem.RADIUS_PILL,
                    0x4DFFFFFF, 1, 0x66FFFFFF));
            LiquidGlass.AudioEqualizerView eq =
                    new LiquidGlass.AudioEqualizerView(MainActivity.this, DesignSystem.LIVE);
            LinearLayout.LayoutParams eqSize = new LinearLayout.LayoutParams(dp(12), dp(10));
            eqSize.setMarginEnd(dp(6));
            audio.addView(eq, eqSize);
            audio.addView(label("Áudio", 11, DesignSystem.TEXT, true));
            FrameLayout.LayoutParams top = new FrameLayout.LayoutParams(-2, -2,
                    Gravity.TOP | Gravity.END);
            top.setMargins(0, dp(10), dp(12), 0);
            frame.addView(audio, top);
            refresh();
        }

        void refresh() {
            boolean fullscreen = !isMosaic() && index == fullscreenIndex() && channel != null;
            boolean homePreview = this == homePreviewTile;
            boolean showCaption = MosaicTileLabel.shouldShow(
                    isMosaic(), homePreview);
            // No television frame anywhere (owner's decision,
            // 2026-12-14): the picture takes the whole tile in every
            // state -- mosaic quadrant, expanded, fullscreen and
            // home preview alike. Caption (canto superior
            // esquerdo, beta153) and audio badge (canto direito)
            // float discreetly over it; only the stream's own
            // letterbox remains.
            caption.setVisibility(showCaption ? View.VISIBLE : View.GONE);
            officialBadge.setVisibility(officialPlaceholder
                    && channel != null ? View.VISIBLE : View.GONE);
            inset(videoArea, 0, 0, 0, 0);
            inset(center, 0, 0, 0, 0);
            // caption mantém as margens do canto superior
            // (beta153): inset zeraria a pílula no canto seco.
            FrameLayout.LayoutParams audioPosition =
                    (FrameLayout.LayoutParams) audio.getLayoutParams();
            audioPosition.topMargin = dp(10);
            audioPosition.setMarginEnd(dp(12));
            audio.setLayoutParams(audioPosition);
            frame.setBackground(isMosaic() || homePreview
                    ? new android.graphics.drawable.ColorDrawable(DesignSystem.BACKGROUND)
                    : gradient(DesignSystem.BACKGROUND, DesignSystem.SURFACE_SOFT,
                            DesignSystem.RADIUS_CARD, BORDER));
            caption.setText(channel == null ? "Quadro " + (index + 1)
                    : channelLabel(source, channel));
            frame.setContentDescription(channel == null
                    ? "Quadro " + (index + 1) + ", escolher canal"
                    : caption.getText() + (audioSlot == index ? ", áudio ativo" : ""));
            // Selo Áudio só com imagem tocando: quadra ainda
            // carregando/esperando não promete som (beta140).
            audio.setVisibility(!fullscreen && !homePreview
                    && audioSlot == index && channel != null
                    && center.getText().length() == 0
                    ? View.VISIBLE : View.GONE);
            frame.setForeground(fullscreen || homePreview ? null
                    : focusBorder(0)); // beta217: foco quadrado, quadra grudada
            if (channel == null) {
                center.setTextColor(ACCENT);
                center.setText("＋  Escolher canal");
            }
        }

        private void inset(View view, int left, int top, int right, int bottom) {
            FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) view.getLayoutParams();
            if (params.leftMargin == left && params.topMargin == top
                    && params.rightMargin == right && params.bottomMargin == bottom) return;
            params.setMargins(left, top, right, bottom);
            view.setLayoutParams(params);
        }
    }

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        ArgosEventBridge.register(this);
        storage = getSharedPreferences("mosaico", MODE_PRIVATE);
        String savedFormat = storage.getString("picture_format", PictureFormat.ORIGINAL.name());
        for (PictureFormat format : PictureFormat.values()) {
            if (format.name().equals(savedFormat)) pictureFormat = format;
        }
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
        // Restore the last good snapshot from disk while it is still fresh.
        reviewedNewsLives = NewsLiveRepository.cached(this, System.currentTimeMillis() / 1000L);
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
            openingActive = state == null;
            showHome();
            if (state == null) showOpening();
        }
        else tiles[isMosaic() && audioSlot >= 0 ? audioSlot : fullscreenIndex()].frame.requestFocus();
    }

    private void buildScreen() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);

        // Edge-to-edge: the mosaic grid fills the whole screen and the
        // header/hint float over it as auto-hiding chrome (beta85).
        root = new FrameLayout(this);
        root.setBackgroundColor(DesignSystem.BACKGROUND);

        mosaicGrid = new MosaicGrid();
        root.addView(mosaicGrid, new FrameLayout.LayoutParams(-1, -1));
        for (int index = 0; index < tiles.length; index++) {
            tiles[index] = new Tile(index);
            mosaicGrid.addView(tiles[index].frame, new FrameLayout.LayoutParams(-1, -1));
        }

        header = new LinearLayout(this);
        header.setPadding(dp(20), dp(10), dp(20), dp(16));
        header.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[] {0xD9000000, 0x00000000}));
        header.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams markSize = new LinearLayout.LayoutParams(dp(90), dp(66));
        markSize.setMarginEnd(dp(12));
        header.addView(new HomeDesign(panels).logoMark(this), markSize);
        LinearLayout titleGroup = new LinearLayout(this);
        titleGroup.setOrientation(LinearLayout.VERTICAL);
        subtitle = label("", 13, MUTED, false);
        titleGroup.addView(subtitle);
        header.addView(titleGroup, new LinearLayout.LayoutParams(0, -2, 1));

        addButton = action("＋  Adicionar lista", this::addSource);
        header.addView(addButton);
        addHeaderAction("Favoritos", () -> chooseFavorites(tiles[0]));
        addHeaderAction("Configurações", this::showSettings);
        modeButton = addHeaderAction("Exibição", this::chooseMode);
        FrameLayout.LayoutParams headerPosition = new FrameLayout.LayoutParams(-1, -2);
        headerPosition.gravity = Gravity.TOP;
        root.addView(header, headerPosition);

        hint = label("", MosaicHintChrome.TEXT_SIZE_SP,
                MosaicHintChrome.TEXT_COLOR, false);
        hint.setClickable(false);
        hint.setFocusable(false);
        hint.setPadding(dp(MosaicHintChrome.HORIZONTAL_PADDING_DP),
                dp(MosaicHintChrome.VERTICAL_PADDING_DP),
                dp(MosaicHintChrome.HORIZONTAL_PADDING_DP),
                dp(MosaicHintChrome.VERTICAL_PADDING_DP));
        GradientDrawable hintPill = new GradientDrawable();
        hintPill.setColor(MosaicHintChrome.BACKGROUND_COLOR);
        hintPill.setCornerRadius(dp(999));
        hintPill.setStroke(1, MosaicHintChrome.STROKE_COLOR);
        hint.setBackground(hintPill);
        // Beta152 (foto do Helber na beta151): pílula pequena e
        // translúcida encostada na borda inferior, sem competir
        // com as quadras de baixo nem com o nome do canal.
        FrameLayout.LayoutParams hintPosition =
                new FrameLayout.LayoutParams(-2, -2);
        hintPosition.gravity = Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL;
        hintPosition.bottomMargin = dp(MosaicHintChrome.BOTTOM_MARGIN_DP);
        root.addView(hint, hintPosition);
        screen = new FrameLayout(this);
        screen.addView(root, new FrameLayout.LayoutParams(-1, -1));
        setContentView(screen);
    }

    /** Beta209: previa de Canais nao adotada fecha na hora,
     * em qualquer rota -- pagina pendente viva tocava audivel
     * atras da tela seguinte. */
    private void closePendingBrowserPage() {
        if (pendingBrowserPage == null) return;
        pendingBrowserPage.close();
        pendingBrowserPage = null;
        pendingBrowserPageVideoId = "";
    }

    private void showHome() {
        // Voltar para a home não dispensa o L: o painel do Argos
        // mora na screen, acima da home, e continua até o fim do
        // tempo dele com a fila serial intacta. Só sair do app
        // (onStop/onDestroy) ou o BYE do Argos drena a fila.
        closePendingBrowserPage();
        destroyMeeTube();
        destroyHomeMeeTubePreview();
        dismissChannelBanner();
        if (playerControls != null) playerControls.close(false);
        expandedTile = -1;
        root.setVisibility(View.GONE);
        detachHomePreview();
        Tile resume = isMosaic() && audioSlot >= 0 ? tiles[audioSlot] : tiles[0];
        boolean hasResume = resume.channel != null;
        // Player oficial nunca carrega na prévia da home: logo
        // + status, Retomar volta ao mosaico tocando.
        boolean resumeOfficialPage = hasResume
                && isOfficialPageTile(resume);
        if (resumeOfficialPage) showOfficialPagePlaceholder(resume);
        for (Tile tile : tiles) {
            if (tile == resume && hasResume) continue;
            releasePlayer(tile);
            tile.surface.setVisibility(View.GONE);
        }
        if (home != null) screen.removeView(home);
        home = new ScrollView(this);
        home.setFillViewport(true);
        home.setVerticalScrollBarEnabled(false);
        home.setBackground(LiquidGlass.ambientBackdrop(
                DesignSystem.AMBIENT_SAPPHIRE, DesignSystem.AMBIENT_CRIMSON));
        HomeDesign design = new HomeDesign(panels);
        int screenWidth = getResources().getConfiguration().screenWidthDp;
        int screenHeight = getResources().getConfiguration().screenHeightDp;
        int side = screenWidth >= 900 ? 38 : 24;
        LinearLayout content = panels.column();
        content.setClipChildren(false);
        content.setPadding(dp(side), dp(14), dp(side), dp(18));
        home.addView(content, new ScrollView.LayoutParams(-1, -2));

        LinearLayout homeHeader = new LinearLayout(this);
        homeHeader.setGravity(Gravity.CENTER_VERTICAL);
        homeHeader.setClipChildren(false);
        homeHeader.addView(design.logoMark(this), new LinearLayout.LayoutParams(dp(84), dp(52)));
        homeHeader.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1));

        // Unified Apple tvOS smoked glass status capsule (clock + version)
        LinearLayout statusCapsule = new LinearLayout(this);
        statusCapsule.setGravity(Gravity.CENTER_VERTICAL);
        statusCapsule.setPadding(dp(14), dp(6), dp(14), dp(6));
        statusCapsule.setBackground(LiquidGlass.panel(this, 0xCC10141E, 0xDC080B11,
                DesignSystem.RADIUS_PILL, 0x2AFFFFFF, 1, 0x1EFFFFFF));
        TextView clock = panels.text("", 17, WHITE, true);
        clock.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        clock.setLetterSpacing(0.02f);
        clock.setSingleLine(true);
        statusCapsule.addView(clock);
        TextView versionSep = panels.text("  ·  ", 11, 0x66FFFFFF, false);
        versionSep.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        statusCapsule.addView(versionSep);
        TextView version = panels.text("v" + BuildConfig.VERSION_NAME,
                11, DesignSystem.SECONDARY, false);
        version.setSingleLine(true);
        version.setContentDescription(installedVersionLabel());
        statusCapsule.addView(version);
        LinearLayout.LayoutParams capsulePos = new LinearLayout.LayoutParams(-2, -2);
        capsulePos.setMarginEnd(dp(10));
        homeHeader.addView(statusCapsule, capsulePos);

        View homeView = home;
        Runnable tick = new Runnable() {
            @Override public void run() {
                if (home != homeView) return;
                java.util.Calendar now = java.util.Calendar.getInstance();
                clock.setText(DesignSystem.clock(now.get(java.util.Calendar.HOUR_OF_DAY),
                        now.get(java.util.Calendar.MINUTE)));
                clock.postDelayed(this, 20000);
            }
        };
        clock.post(tick);
        TextView update = design.action("Atualizar", this::showUpdates, false);
        update.setId(View.generateViewId());
        homeHeader.addView(update, new LinearLayout.LayoutParams(-2, dp(36)));
        content.addView(homeHeader);

        // Main Apple TV+ widescreen cinema stage: dominant 16:9 live hero + 2x2 quick-access grid.
        String resumeName = hasResume ? channelLabel(resume.source, resume.channel) : "";
        String title = !hasResume ? "Escolha o que assistir" : resumeName;
        String detail = !hasResume
                ? sources.isEmpty() ? "Adicione uma lista para começar."
                        : "Abra uma lista para encontrar um canal."
                : resumeOfficialPage ? TvAbertaChannels.LIST_NAME
                        + "  ·  " + TvAbertaChannels.PREVIEW_STATUS
                : isMosaic() ? "Mosaico de " + visibleTiles + " quadros  ·  Áudio neste canal"
                        : resume.source.name;
        int mainHeight = Math.max(268, Math.min(416, screenHeight - 178));
        LinearLayout mosaic = new LinearLayout(this);
        mosaic.setClipChildren(false);
        LinearLayout.LayoutParams mosaicSize = new LinearLayout.LayoutParams(-1, dp(mainHeight));
        mosaicSize.topMargin = dp(12);
        content.addView(mosaic, mosaicSize);

        FrameLayout feature = new FrameLayout(this);
        homeFeature = feature;
        GradientDrawable heroBackdrop = new GradientDrawable();
        heroBackdrop.setColor(DesignSystem.BACKGROUND);
        heroBackdrop.setCornerRadius(dp(24));
        feature.setBackground(heroBackdrop);
        feature.setClipToOutline(true);
        feature.setForeground(LiquidGlass.panel(this, 0x00000000, 0x00000000,
                24, 0x2EFFFFFF, 1, 0x1EFFFFFF));
        mosaic.addView(feature, new LinearLayout.LayoutParams(0, -1, 1.45f));
        String homePreviewVideoId = hasResume
                ? homeMeeTubePreviewVideoId(resume) : "";
        if (!openingActive && hasResume
                && !homePreviewVideoId.isEmpty()) {
            // Canal do YouTube na home também é MeeTube: prévia muda e
            // sem foco no lugar do player oficial; Retomar promove
            // o mesmo player a tela cheia sem recarregar a live.
            // Com o freio ligado nasce no motor mesmo assim
            // (beta202): ele não pergunta ao visitante, cai na
            // ponte SABR autenticada única, e só se a ponte
            // falhar a prévia troca para a página/HLS de sempre.
            homePreviewTile = resume;
            startHomeMeeTubePreview(resume, homePreviewVideoId,
                    false);
        } else if (hasResume) {
            // Borrow the resume tile itself: its one live player (native
            // or YouTube) becomes the home preview, muted by
            // setTileAudio while it is homePreviewTile. Retomar returns
            // the same tile to the grid without restarting playback.
            // Canal do YouTube ainda sem live resolvida fica
            // emprestado sem player oficial: o snapshot novo
            // chama maybeStartHomePreview.
            homePreviewTile = resume;
            ViewGroup parent = (ViewGroup) resume.frame.getParent();
            if (parent != null) parent.removeView(resume.frame);
            resume.frame.setFocusable(false);
            resume.frame.setClickable(false);
            resume.frame.setLongClickable(false);
            feature.addView(resume.frame, new FrameLayout.LayoutParams(-1, -1));
            if (openingActive) {
                resume.frame.setVisibility(View.INVISIBLE);
                resume.surface.setVisibility(View.INVISIBLE);
            }
            resume.refresh();
        } else {
            LinearLayout placeholder = panels.column();
            placeholder.setGravity(Gravity.CENTER);
            placeholder.setBackground(design.cardBackdrop());
            placeholder.addView(design.logoMark(this), new LinearLayout.LayoutParams(dp(72), dp(72)));
            feature.addView(placeholder, new FrameLayout.LayoutParams(-1, -1));
        }
        TextView caption = panels.text("CONTINUAR ASSISTINDO", 10,
                0xE6F2F5FA, true);
        caption.setLetterSpacing(0.10f);
        caption.setPadding(dp(12), dp(5), dp(12), dp(5));
        caption.setBackground(LiquidGlass.panel(this, 0x990A0D14, 0xB806080E,
                DesignSystem.RADIUS_PILL, 0x2AFFFFFF, 1, 0x1CFFFFFF));
        FrameLayout.LayoutParams captionPosition = new FrameLayout.LayoutParams(-2, -2,
                Gravity.TOP | Gravity.START);
        captionPosition.setMargins(dp(18), dp(16), 0, 0);
        feature.addView(caption, captionPosition);
        if (hasResume) {
            FrameLayout.LayoutParams livePosition = new FrameLayout.LayoutParams(-2, -2,
                    Gravity.TOP | Gravity.END);
            livePosition.setMargins(0, dp(16), dp(18), 0);
            feature.addView(design.homeLiveBadge(), livePosition);
        }
        LinearLayout featureBar = new LinearLayout(this);
        featureBar.setGravity(Gravity.CENTER_VERTICAL);
        featureBar.setPadding(dp(22), dp(46), dp(22), dp(18));
        featureBar.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[] { 0x00000000, 0x2E000000, 0xB8000000, 0xF4000000 }));
        LinearLayout copy = panels.column();
        TextView headline = panels.text(title, 30, WHITE, true);
        headline.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        headline.setLetterSpacing(-.03f);
        headline.setSingleLine(true);
        headline.setEllipsize(TextUtils.TruncateAt.END);
        copy.addView(headline);
        if (!title.equalsIgnoreCase(detail)) {
            TextView subtitle = panels.text(detail, 13, DesignSystem.SECONDARY, false);
            subtitle.setSingleLine(true);
            subtitle.setEllipsize(TextUtils.TruncateAt.END);
            subtitle.setPadding(0, dp(2), 0, 0);
            copy.addView(subtitle);
        }
        featureBar.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));
        View primary = design.resumeAction(hasResume ? "Retomar" : "Abrir canais",
                hasResume ? () -> resumeFromHome(resume)
                        : () -> chooseSource(tiles[0]));
        primary.setId(View.generateViewId());
        LinearLayout.LayoutParams cta = new LinearLayout.LayoutParams(-2, dp(44));
        cta.setMarginStart(dp(18));
        featureBar.addView(primary, cta);
        FrameLayout.LayoutParams barPosition = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        feature.addView(featureBar, barPosition);

        // Four cards: favorites first, then recents, without repeating
        // the channel already live in the large tile.
        List<ChannelEntry> favoriteEntries = favoriteEntries();
        List<ChannelEntry> cardEntries = new ArrayList<>();
        java.util.Set<String> seen = new java.util.HashSet<>();
        for (ChannelEntry entry : favoriteEntries) addHomeCardEntry(cardEntries, seen, entry, resume);
        for (ChannelEntry entry : recent) addHomeCardEntry(cardEntries, seen, entry, resume);
        LinearLayout cardGrid = panels.column();
        cardGrid.setClipChildren(false);
        LinearLayout.LayoutParams gridSize = new LinearLayout.LayoutParams(0, -1, 1f);
        gridSize.setMarginStart(dp(14));
        mosaic.addView(cardGrid, gridSize);
        View[] cardSlots = new View[4];
        for (int row = 0; row < 2; row++) {
            LinearLayout line = new LinearLayout(this);
            line.setClipChildren(false);
            LinearLayout.LayoutParams lineSize = new LinearLayout.LayoutParams(-1, 0, 1);
            if (row > 0) lineSize.topMargin = dp(12);
            cardGrid.addView(line, lineSize);
            for (int column = 0; column < 2; column++) {
                int index = row * 2 + column;
                ChannelEntry entry = index < cardEntries.size() ? cardEntries.get(index) : null;
                View card = homeCard(design, entry, entry != null && favoriteEntries.contains(entry),
                        index == 0);
                card.setId(View.generateViewId());
                cardSlots[index] = card;
                LinearLayout.LayoutParams cell = new LinearLayout.LayoutParams(0, -1, 1);
                if (column > 0) cell.setMarginStart(dp(12));
                line.addView(card, cell);
            }
        }

        // Bottom navigation: compact centered visionOS smoked glass capsule dock.
        LinearLayout destinations = new LinearLayout(this);
        destinations.setClipChildren(false);
        destinations.setClipToPadding(false);
        destinations.setGravity(Gravity.CENTER_VERTICAL);
        destinations.setPadding(dp(18), dp(9), dp(18), dp(9));
        destinations.setBackground(LiquidGlass.dock(this, 34));
        addHomeAction(design, destinations, "Canais", "Canais", HomeDesign.Symbol.CHANNELS, () -> chooseSource(tiles[0]));
        addHomeAction(design, destinations, "Favoritos", "Favoritos", HomeDesign.Symbol.FAVORITES, () -> chooseFavorites(tiles[0]));
        addHomeAction(design, destinations, "Mosaico", "Mosaico", HomeDesign.Symbol.MOSAIC, this::openMosaic);
        addHomeAction(design, destinations, "YouTube", "YouTube", HomeDesign.Symbol.PLAY, this::openMeeTubeEmbedded);
        addHomeAction(design, destinations, "Mundo", "Notícias internacionais", HomeDesign.Symbol.NEWS, this::showInternationalNews);
        addHomeAction(design, destinations, "Listas", "Minhas listas", HomeDesign.Symbol.LISTS, this::manageSources);
        addHomeAction(design, destinations, "Ajustes", "Configurações", HomeDesign.Symbol.SETTINGS, this::showSettings);
        LinearLayout.LayoutParams dockPos = new LinearLayout.LayoutParams(-2, -2);
        dockPos.topMargin = dp(14);
        dockPos.gravity = Gravity.CENTER_HORIZONTAL;
        content.addView(destinations, dockPos);

        int shelfStart = content.getChildCount();
        int cardsPerRow = screenWidth >= 1060 ? 5 : screenWidth >= 700 ? 4 : 3;
        int cardWidth = Math.max(120, (screenWidth - side * 2 - 6 - (cardsPerRow - 1) * 10) / cardsPerRow);
        View shelfFirst = null;
        if (!favoriteEntries.isEmpty()) {
            View first = addChannelShelf(design, content, "Favoritos", favoriteEntries, true, cardWidth);
            if (shelfFirst == null) shelfFirst = first;
        }
        if (!recent.isEmpty()) {
            View first = addChannelShelf(design, content, "Assistidos recentemente", recent, false, cardWidth);
            if (shelfFirst == null) shelfFirst = first;
        }

        // Predictable D-pad travel: top bar, feature, cards, navigation,
        // then the shelves below.
        update.setNextFocusDownId(primary.getId());
        primary.setNextFocusUpId(update.getId());
        primary.setNextFocusDownId(destinations.getChildAt(0).getId());
        View firstCard = firstFocusable(cardSlots, 0, 1, 2, 3);
        primary.setNextFocusRightId(firstCard != null ? firstCard.getId()
                : destinations.getChildAt(0).getId());
        for (int index = 0; index < cardSlots.length; index++) {
            View card = cardSlots[index];
            if (!card.isFocusable()) continue;
            int row = index / 2;
            int column = index % 2;
            View left = column == 1 && cardSlots[index - 1].isFocusable()
                    ? cardSlots[index - 1] : primary;
            View right = column == 0 && cardSlots[index + 1].isFocusable()
                    ? cardSlots[index + 1] : card;
            View up = row == 1 && cardSlots[index - 2].isFocusable()
                    ? cardSlots[index - 2] : update;
            View down = row == 0 && cardSlots[index + 2].isFocusable()
                    ? cardSlots[index + 2]
                    : destinations.getChildAt(column == 0 ? 1 : 4);
            card.setNextFocusLeftId(left.getId());
            card.setNextFocusRightId(right.getId());
            card.setNextFocusUpId(up.getId());
            card.setNextFocusDownId(down.getId());
        }
        for (int i = 0; i < destinations.getChildCount(); i++) {
            View item = destinations.getChildAt(i);
            View above = i < 3 ? primary
                    : firstFocusable(cardSlots, 2, 3, 0, 1);
            item.setNextFocusUpId(above != null ? above.getId() : primary.getId());
            item.setNextFocusDownId(shelfFirst != null ? shelfFirst.getId() : item.getId());
            item.setNextFocusLeftId(destinations.getChildAt(Math.max(0, i - 1)).getId());
            item.setNextFocusRightId(destinations.getChildAt(
                    Math.min(destinations.getChildCount() - 1, i + 1)).getId());
        }

        screen.addView(home, new FrameLayout.LayoutParams(-1, -1));
        applyArgosSurfaceInsets();
        bringArgosPanelToFront();
        if (hasResume && !openingActive) {
            maybeStartHomePreview(resume);
            setTileAudio(resume);
        }
        primary.requestFocus();
        // Entrance cascade (approved home demo): header, live tile,
        // cards, destinations and shelves rise in one after another.
        // Reduced motion leaves the home exactly as laid out.
        List<View> cascade = new ArrayList<>();
        cascade.add(homeHeader);
        cascade.add(feature);
        for (View card : cardSlots) cascade.add(card);
        for (int i = 0; i < destinations.getChildCount(); i++) {
            cascade.add(destinations.getChildAt(i));
        }
        for (int i = shelfStart; i < content.getChildCount(); i++) {
            cascade.add(content.getChildAt(i));
        }
        PremiumLive.cascade(cascade);
    }

    private static View firstFocusable(View[] views, int... order) {
        for (int index : order) if (views[index].isFocusable()) return views[index];
        return null;
    }

    private void addHomeCardEntry(List<ChannelEntry> cards, java.util.Set<String> seen,
                                  ChannelEntry entry, Tile resume) {
        if (cards.size() >= 4) return;
        if (resume.channel != null && entry.source.url.equals(resume.source.url)
                && (entry.source.url.startsWith("news:")
                        || entry.channel.url.equals(resume.channel.url))) return;
        if (seen.add(entry.source.url + "|" + entry.channel.url)) cards.add(entry);
    }

    /** One of the four home cards: the channel's own image filling
     * the whole card, no television frame. Cards never run a preview of their
     * own (the owner's decision: one live tile, the rest are cards);
     * OK tunes the channel like any shelf card.
     *
     * Image sources, in order, all already provided by the app or
     * its catalogs -- nothing invented: the official YouTube live
     * thumbnail for a verified international live (video id from the
     * reviewed snapshot) or for a list entry that is itself a
     * YouTube watch/live URL; under it, the channel logo the list or
     * catalog supplies (tvg-logo / logo_url), large and centred on a
     * dark neutral backdrop; initials only
     * when the channel has no image at all. Name, source and the
     * AO VIVO badge sit inside the picture, over a bottom scrim. */
    private View homeCard(HomeDesign design, ChannelEntry entry, boolean fromFavorites,
                          boolean invite) {
        FrameLayout card = new FrameLayout(this);
        card.setClipToOutline(true);
        if (entry == null) {
            card.setBackgroundColor(DesignSystem.BACKGROUND);
            if (!invite) {
                LinearLayout mark = panels.column();
                mark.setGravity(Gravity.CENTER);
                mark.setAlpha(.35f);
                mark.setBackground(design.cardBackdrop());
                mark.addView(design.logoMark(this), new LinearLayout.LayoutParams(dp(40), dp(40)));
                card.addView(mark, pictureParams());
                card.setFocusable(false);
                return card;
            }
            design.focus(card, false);
            card.setContentDescription("Abrir canais");
            card.setOnClickListener(view -> chooseSource(tiles[0]));
            LinearLayout copy = panels.column();
            copy.setGravity(Gravity.CENTER);
            copy.setPadding(dp(18), dp(15), dp(18), dp(15));
            copy.setBackground(design.cardBackdrop());
            TextView heading = panels.text("Favoritos e recentes", 17, WHITE, true);
            heading.setGravity(Gravity.CENTER);
            copy.addView(heading);
            TextView detail = panels.text("aparecem aqui. Abra Canais para assistir.",
                    13, HomeDesign.MUTED, false);
            detail.setGravity(Gravity.CENTER);
            copy.addView(detail);
            card.addView(copy, pictureParams());
            card.setForeground(focusBorder(18));
            return card;
        }
        design.focus(card, false);
        card.setContentDescription(channelLabel(entry.source, entry.channel) + ", " + entry.source.name);
        card.setOnClickListener(view -> {
            NewsCatalog.Entry news = newsEntryFor(entry);
            if (news != null) tuneInternationalNews(tiles[0], news, fromFavorites);
            else tune(tiles[0], entry, fromFavorites);
        });
        card.setOnLongClickListener(view -> {
            showChannelOptions(entry, this::showHome);
            return true;
        });
        card.setOnKeyListener((view, key, event) ->
                handleRemoteOk(event, view::performClick, view::performLongClick));
        // Picture filling the card: backdrop, large logo fallback,
        // channel image over it when a real one exists.
        FrameLayout picture = new FrameLayout(this);
        picture.setBackground(design.cardBackdrop());
        picture.setClipToOutline(true);
        ChannelLogos.Badge logo = channelBadge(entry.channel);
        logo.setBackground(null);
        logo.setInitialsSize(38);
        logo.setImagePadding(12);
        FrameLayout.LayoutParams logoPosition = new FrameLayout.LayoutParams(-1, -1);
        logoPosition.setMargins(dp(9), dp(7), dp(9), dp(42));
        picture.addView(logo, logoPosition);
        NewsCatalog.Entry news = newsEntryFor(entry);
        NewsPlaybackPolicy.Decision decision = news == null ? null
                : NewsPlaybackPolicy.select(news, reviewedNewsLives);
        String thumbnail = channelThumbnail(entry, decision);
        if (!thumbnail.isEmpty()) {
            ChannelLogos.Badge image = logos.new Badge(this, panels);
            image.setBackdrop();
            image.bind(new PlaylistParser.Channel(entry.channel.name, entry.channel.url, thumbnail));
            picture.addView(image, new FrameLayout.LayoutParams(-1, -1));
        }
        // Name and source over a smooth 3-stop bottom scrim, inside the picture.
        LinearLayout copy = panels.column();
        copy.setPadding(dp(13), dp(30), dp(13), dp(10));
        copy.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[] { 0x00000000, 0x62000000, 0xEB000000 }));
        TextView name = panels.text(channelLabel(entry.source, entry.channel), 15, WHITE, true);
        name.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        name.setLetterSpacing(-0.015f);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        copy.addView(name);
        TextView detail = panels.text(decision != null && decision.officialPage()
                ? entry.source.name + "  ·  " + decision.pageStatus()
                : entry.source.name, 11, DesignSystem.SECONDARY, false);
        detail.setSingleLine(true);
        detail.setEllipsize(TextUtils.TruncateAt.END);
        copy.addView(detail);
        picture.addView(copy, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
        if (decision != null) {
            View badge = decision.officialPage()
                    ? panels.text("Página oficial", 10,
                            DesignSystem.SECONDARY, true)
                    : decision.playable() ? design.homeLiveBadge()
                    : panels.text("Aguardando live", 10, DesignSystem.SECONDARY, true);
            if (!decision.playable() || decision.officialPage()) {
                badge.setPadding(dp(8), dp(3), dp(8), dp(3));
                badge.setBackground(LiquidGlass.panel(this, 0xD9161B26,
                        0xD90C0F16, DesignSystem.RADIUS_PILL, DesignSystem.BORDER_STRONG, 1, 0x38FFFFFF));
            }
            FrameLayout.LayoutParams badgePosition = new FrameLayout.LayoutParams(-2, -2,
                    Gravity.TOP | Gravity.END);
            badgePosition.setMargins(0, dp(10), dp(10), 0);
            picture.addView(badge, badgePosition);
        }
        card.addView(picture, pictureParams());
        card.setForeground(focusBorder(18));
        return card;
    }

    /** Layout of a home card's picture: the whole card, edge to
     * edge -- no frame, mat or feet eating into the image. */
    private FrameLayout.LayoutParams pictureParams() {
        return new FrameLayout.LayoutParams(-1, -1);
    }

    /** The channel's real image, when the app already knows one:
     * the official YouTube thumbnail of a verified live (video id
     * from the reviewed snapshot), or of a list entry that is itself
     * a YouTube watch/live URL. Empty when there is none -- the
     * caller then shows the large logo the list/catalog supplies. */
    private String channelThumbnail(ChannelEntry entry, NewsPlaybackPolicy.Decision decision) {
        String videoId = decision != null ? decision.videoId : youtubeVideoId(entry.channel.url);
        return videoId.isEmpty() ? ""
                : "https://i.ytimg.com/vi/" + videoId + "/hqdefault.jpg";
    }

    private static String youtubeVideoId(String url) {
        try {
            URI uri = URI.create(url);
            String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(java.util.Locale.ROOT);
            String path = uri.getPath() == null ? "" : uri.getPath();
            String candidate = "";
            if (host.equals("youtu.be")) candidate = path.replaceFirst("^/", "");
            else if (host.endsWith("youtube.com")) {
                if (path.startsWith("/live/") || path.startsWith("/shorts/"))
                    candidate = path.substring(path.indexOf('/', 1) + 1);
                else if (path.equals("/watch") && uri.getQuery() != null) {
                    for (String pair : uri.getQuery().split("&"))
                        if (pair.startsWith("v=")) candidate = pair.substring(2);
                }
            }
            candidate = candidate.split("[/?#]")[0];
            return candidate.matches("[A-Za-z0-9_-]{11}") ? candidate : "";
        } catch (IllegalArgumentException error) {
            return "";
        }
    }

    /** Return the borrowed preview tile to its slot in the mosaic grid,
     * restoring focus/click behaviour. Playback is left untouched:
     * Retomar and tune decide whether it keeps playing or restarts. */
    private void detachHomePreview() {
        Tile tile = homePreviewTile;
        if (tile == null) return;
        homePreviewTile = null;
        // Prévia MeeTube: a quadra já está na grade; quem sai é o
        // player da prévia (destroy/adoção), não a quadra emprestada.
        if (homeMeeTubePreview != null) return;
        ViewGroup parent = (ViewGroup) tile.frame.getParent();
        if (parent != null) parent.removeView(tile.frame);
        mosaicGrid.addView(tile.frame,
                Math.min(tile.index, mosaicGrid.getChildCount()),
                new FrameLayout.LayoutParams(-1, -1));
        tile.frame.setFocusable(true);
        tile.frame.setClickable(true);
        tile.frame.setLongClickable(true);
        tile.refresh();
    }

    private void showOpening() {
        FrameLayout opening = new FrameLayout(this);
        opening.setBackgroundColor(Color.BLACK);
        opening.setClickable(true);
        opening.setFocusable(true);
        LinearLayout mark = panels.column();
        mark.setGravity(Gravity.CENTER);
        View previousFocus = getCurrentFocus();
        View homeBehindOpening = home;
        Runnable close = () -> {
            if (opening.getParent() != screen || isFinishing() || isDestroyed()) return;
            screen.removeView(opening);
            openingActive = false;
            // A prévia da home só nasce agora: durante a abertura
            // nenhum canal tocava nem vazava por trás do logo.
            showHome();
        };
        mark.addView(new MosaicLogo(this, false, close), new LinearLayout.LayoutParams(dp(480), dp(270)));
        opening.addView(mark, new FrameLayout.LayoutParams(-1, -1));
        screen.addView(opening, new FrameLayout.LayoutParams(-1, -1));
        if (homeBehindOpening != null) homeBehindOpening.setVisibility(View.INVISIBLE);
        opening.requestFocus();
        opening.postDelayed(close, 4000);
    }

    private void addHomeSection(LinearLayout column, View view, int margin) {
        LinearLayout.LayoutParams position = new LinearLayout.LayoutParams(-1, -2);
        position.topMargin = dp(margin);
        column.addView(view, position);
    }

    private View addChannelShelf(HomeDesign design, LinearLayout content, String title,
                                 List<ChannelEntry> entries, boolean fromFavorites, int cardWidth) {
        LinearLayout heading = new LinearLayout(this);
        heading.setGravity(Gravity.CENTER_VERTICAL);
        heading.setMinimumHeight(dp(34));
        heading.setClipChildren(false);
        TextView sectionTitle = panels.text(title, 17, WHITE, true);
        sectionTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        sectionTitle.setLetterSpacing(-0.015f);
        heading.addView(sectionTitle, new LinearLayout.LayoutParams(0, -2, 1));
        if (fromFavorites && entries.size() > 1) {
            TextView edit = design.action("Editar ordem", this::editFavorites, false);
            edit.setTextSize(12);
            edit.setMinHeight(0);
            heading.addView(edit, new LinearLayout.LayoutParams(-2, dp(31)));
        }
        addHomeSection(content, heading, 16);
        HorizontalScrollView shelf = new HorizontalScrollView(this);
        shelf.setHorizontalScrollBarEnabled(false);
        shelf.setClipToPadding(false);
        LinearLayout cards = new LinearLayout(this);
        cards.setClipChildren(false);
        cards.setPadding(dp(3), dp(3), dp(3), dp(3));
        shelf.addView(cards, new HorizontalScrollView.LayoutParams(-2, -2));
        for (int index = 0; index < Math.min(entries.size(), RECENT_LIMIT); index++) {
            ChannelEntry entry = entries.get(index);
            LinearLayout card = new LinearLayout(this);
            card.setId(View.generateViewId());
            card.setGravity(Gravity.CENTER_VERTICAL);
            card.setPadding(dp(11), dp(7), dp(10), dp(7));
            design.focus(card, false);
            card.setContentDescription(channelLabel(entry.source, entry.channel) + ", " + entry.source.name);
            card.setOnClickListener(view -> {
                NewsCatalog.Entry news = newsEntryFor(entry);
                if (news != null) tuneInternationalNews(tiles[0], news, fromFavorites);
                else tune(tiles[0], entry, fromFavorites);
            });
            card.setOnLongClickListener(view -> {
                showChannelOptions(entry, this::showHome);
                return true;
            });
            card.setOnKeyListener((view, key, event) ->
                    handleRemoteOk(event, view::performClick, view::performLongClick));
            card.addView(channelBadge(entry.channel), new LinearLayout.LayoutParams(dp(47), dp(42)));

            LinearLayout copy = panels.column();
            copy.setPadding(dp(9), 0, 0, 0);
            String channelName = channelLabel(entry.source, entry.channel);
            TextView name = panels.text(channelName, 14, WHITE, true);
            name.setSingleLine();
            name.setEllipsize(TextUtils.TruncateAt.END);
            copy.addView(name);
            NewsCatalog.Entry shelfNews = newsEntryFor(entry);
            String detail = shelfNews != null
                    && NewsPlaybackPolicy.select(shelfNews,
                            reviewedNewsLives).officialPage()
                    ? entry.source.name + "  ·  "
                            + NewsPlaybackPolicy.select(shelfNews, reviewedNewsLives).pageStatus()
                    : entry.source.name;
            if (!channelName.equalsIgnoreCase(detail)) {
                TextView list = panels.text(detail, 11, HomeDesign.MUTED, false);
                list.setSingleLine();
                list.setEllipsize(TextUtils.TruncateAt.END);
                copy.addView(list);
            }
            card.addView(copy, new LinearLayout.LayoutParams(0, -2, 1));
            LinearLayout.LayoutParams position = new LinearLayout.LayoutParams(dp(cardWidth), dp(64));
            if (index > 0) position.setMarginStart(dp(10));
            cards.addView(card, position);
        }
        addHomeSection(content, shelf, 6);
        return cards.getChildCount() > 0 ? cards.getChildAt(0) : null;
    }

    private void editFavorites() {
        editFavorites(this::refreshFavoritesView);
    }

    private void refreshFavoritesView() {
        if (browser != null && browser.collection == 1) browser.selectCollection(1);
        else if (home != null) showHome();
    }

    private String favoriteId(ChannelEntry entry) {
        return entry.source.url.startsWith("news:") ? entry.source.url
                : "iptv:" + channelKey(entry.source, entry.channel);
    }

    private void organizeFavoritesByCountry() {
        List<ChannelEntry> entries = favoriteEntries();
        java.text.Collator collator = java.text.Collator.getInstance(Locale.forLanguageTag("pt-BR"));
        collator.setStrength(java.text.Collator.PRIMARY);
        java.util.Map<String, List<String>> countries = new java.util.TreeMap<>(collator);
        List<String> unidentified = new ArrayList<>();
        for (ChannelEntry entry : entries) {
            String country = channelCountry(entry.source, entry.channel, true);
            if (country.isEmpty()) unidentified.add(favoriteId(entry));
            else countries.computeIfAbsent(country, unused -> new ArrayList<>()).add(favoriteId(entry));
        }
        List<String> ordered = new ArrayList<>(entries.size());
        for (List<String> group : countries.values()) ordered.addAll(group);
        ordered.addAll(unidentified);
        UnifiedFavoriteOrder.save(this, ordered);
        applyUnifiedOrderToCollections(ordered);
        String status = unidentified.isEmpty() ? "Favoritos organizados por país"
                : "Favoritos organizados · sem país no fim: " + unidentified.size();
        android.widget.Toast.makeText(this, status, android.widget.Toast.LENGTH_SHORT).show();
    }

    private void editFavorites(Runnable done) {
        List<String> ordered = new ArrayList<>();
        List<String> labels = new ArrayList<>();
        for (ChannelEntry entry : favoriteEntries()) {
            ordered.add(favoriteId(entry));
            labels.add(channelLabel(entry.source, entry.channel) + "  ·  " + entry.source.name);
        }
        if (ordered.size() < 2) return;
        showUnifiedFavoriteOrder(ordered, labels, done);
    }

    private void addHomeAction(HomeDesign design, LinearLayout row, String title,
                               String description, HomeDesign.Symbol symbol, Runnable action) {
        LinearLayout button = panels.column();
        button.setId(View.generateViewId());
        button.setGravity(Gravity.CENTER_HORIZONTAL);
        button.setClipChildren(false);
        button.setClipToPadding(false);
        button.setPadding(dp(4), dp(2), dp(4), dp(2));
        button.setContentDescription(description);
        button.setOnClickListener(view -> action.run());
        PremiumIcons.Kind kind = HomeDesign.kindFor(symbol);
        LiquidGlass.GlassLensContainer lens = new LiquidGlass.GlassLensContainer(
                this, 23, LiquidGlass.tintFor(kind));
        PremiumIcons.Animated icon = (PremiumIcons.Animated) design.icon(this, symbol);
        lens.addView(icon, new FrameLayout.LayoutParams(dp(22), dp(22), Gravity.CENTER));
        button.addView(lens, new LinearLayout.LayoutParams(dp(46), dp(46)));
        TextView label = panels.text(title, 11, DesignSystem.SECONDARY, true);
        label.setSingleLine(true);
        label.setEllipsize(TextUtils.TruncateAt.END);
        label.setLetterSpacing(0.01f);
        label.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams caption = new LinearLayout.LayoutParams(-2, -2);
        caption.topMargin = dp(5);
        button.addView(label, caption);
        design.dockItem(button, label, lens, icon);
        LinearLayout.LayoutParams cell = new LinearLayout.LayoutParams(dp(78), -2);
        if (row.getChildCount() > 0) cell.setMarginStart(dp(6));
        row.addView(button, cell);
    }

    private void leaveHome() {
        if (home == null) return;
        detachHomePreview();
        if (!preserveHomeMeeTubePreview) destroyHomeMeeTubePreview();
        screen.removeView(home);
        home = null;
        homeFeature = null;
        root.setVisibility(View.VISIBLE);
    }

    /** Live resolvida do canal para a prévia da home, "" sem rota. */
    private String homeMeeTubePreviewVideoId(Tile tile) {
        NewsCatalog.Entry entry = newsEntryFor(tile);
        if (entry == null) return "";
        refreshReviewedNewsLivesIfStale();
        NewsPlaybackPolicy.Decision decision =
                NewsPlaybackPolicy.select(entry, reviewedNewsLives);
        return MeeTubeChannelRoute.shouldRouteHomePreview(
                decision.videoId, decision.embedded())
                ? decision.videoId : "";
    }

    /** Começa a prévia da home se ainda não começou: canal do
     * YouTube no motor do MeeTube, os demais no player de
     * sempre. Snapshot novo, onStart e fechamento do MeeTube
     * chamam aqui. */
    private void maybeStartHomePreview(Tile tile) {
        if (home == null || tile == null || tile.channel == null
                || homeMeeTubePreview != null) return;
        if (isNewsTile(tile)) {
            if (isOfficialPageTile(tile)) {
                showOfficialPagePlaceholder(tile);
                return;
            }
            String videoId = homeMeeTubePreviewVideoId(tile);
            if (videoId.isEmpty()) return;
            // Freio ligado não barra o motor (beta202): sem
            // perguntar ao visitante, ele pede à ponte SABR
            // única; página em modo prévia/HLS aprovado só
            // entram se a ponte falhar (onHomeMeeTubePreviewFailed).
            if (videoId.equals(homeMeeTubePreviewFailedVideoId)) {
                // Sem oficial para emprestar (beta135): a quadra
                // emprestada roda no motor/HLS aprovado, com
                // respiro entre tentativas da mesma live.
                if (!hasPlayer(tile)
                        && System.currentTimeMillis()
                                - tile.engineFailedAtMs >= 60_000L)
                    startPlayer(tile);
                return;
            }
            homePreviewTile = tile;
            startHomeMeeTubePreview(tile, videoId);
            return;
        }
        if (!hasPlayer(tile)) startPlayer(tile);
    }

    private void startHomeMeeTubePreview(Tile tile, String videoId) {
        startHomeMeeTubePreview(tile, videoId, false);
    }

    private void startHomeMeeTubePreview(Tile tile, String videoId,
                                         boolean pageFallback) {
        if (homeFeature == null || videoId == null
                || videoId.isEmpty()) return;
        destroyHomeMeeTubePreview();
        releasePlayer(tile);
        homePreviewTile = tile;
        homeMeeTubePreviewTile = tile.index;
        homeMeeTubePreviewVideoId = videoId;
        tile.streamInfo = "MeeTube";
        // Rota normal: motor sem página, prévia muda em até
        // 1080p. Emergência anti-robô/login sem HLS (beta139):
        // página em modo prévia, muda e sem foco. Retomar
        // promove o mesmo player a tela cheia nos dois casos.
        InternalYouTubePlayer player = pageFallback
                ? new MeeTubeEmbeddedPlayer(this, videoId, true,
                        meeTubeListener())
                : new MeeTubeEnginePlayer(this, videoId, 1080,
                        true, meeTubeEngineListener());
        homeMeeTubePreview = player;
        if (tile.frame.getParent() == homeFeature) {
            homeFeature.removeView(tile.frame);
            mosaicGrid.addView(tile.frame,
                    Math.min(tile.index, mosaicGrid.getChildCount()),
                    new FrameLayout.LayoutParams(-1, -1));
            tile.frame.setFocusable(true);
            tile.frame.setClickable(true);
            tile.frame.setLongClickable(true);
            tile.refresh();
        }
        homeFeature.addView(player.view(), 0,
                new FrameLayout.LayoutParams(-1, -1));
        player.start();
    }

    private void destroyHomeMeeTubePreview() {
        if (homeMeeTubePreview == null) return;
        InternalYouTubePlayer player = homeMeeTubePreview;
        homeMeeTubePreview = null;
        homeMeeTubePreviewTile = -1;
        homeMeeTubePreviewVideoId = "";
        View view = player.view();
        // Beta209: GONE antes de remover.
        view.setVisibility(View.GONE);
        ViewGroup parent = (ViewGroup) view.getParent();
        if (parent != null) parent.removeView(view);
        player.close();
    }

    /** Falha da prévia MeeTube (proteção/live encerrada/
     * anti-robô/login; o resto tenta de novo no próprio motor):
     * anti-robô/login do motor sem HLS aprovado troca para a
     * página em modo prévia (beta139, rota da conta/SABR que a
     * tela cheia provou); página que também falha volta para a
     * quadra emprestada com HLS aprovado ou espera honesta e
     * nova tentativa agendada — oficial nunca, sem tela morta
     * e sem loop de página. */
    private void onHomeMeeTubePreviewFailed(String reason) {
        Tile tile = homeMeeTubePreviewTile >= 0
                ? tiles[homeMeeTubePreviewTile] : homePreviewTile;
        String videoId = homeMeeTubePreviewVideoId;
        boolean wasPage = homeMeeTubePreview
                instanceof MeeTubeEmbeddedPlayer;
        boolean botOrLogin = "bot-check".equals(reason)
                || "login-required".equals(reason);
        if (!wasPage && botOrLogin && home != null
                && homeFeature != null && tile != null
                && tile.channel != null
                && MeeTubeChannelRoute
                        .shouldOpenPagePreviewFallback(
                                hasApprovedHls(tile), true)) {
            startHomeMeeTubePreview(tile, videoId, true);
            return;
        }
        homeMeeTubePreviewFailedVideoId = videoId;
        if (tile != null)
            recordEngineFailure(tile, homeMeeTubePreviewFailedVideoId);
        destroyHomeMeeTubePreview();
        if (home == null || homeFeature == null || tile == null
                || tile.channel == null) return;
        homePreviewTile = tile;
        if (tile.frame.getParent() != homeFeature) {
            ViewGroup parent = (ViewGroup) tile.frame.getParent();
            if (parent != null) parent.removeView(tile.frame);
            tile.frame.setFocusable(false);
            tile.frame.setClickable(false);
            tile.frame.setLongClickable(false);
            homeFeature.addView(tile.frame, 0,
                    new FrameLayout.LayoutParams(-1, -1));
            tile.refresh();
        }
        startPlayer(tile);
        if (wasPage) {
            // Página de emergência também falhou: uma nova
            // tentativa só ao fim do freio (ou em 60 s no login
            // sem freio), se a home continua no mesmo canal —
            // nunca loop imediato de página.
            long delay = Math.max(60_000L,
                    botCheckRemainingMs() + 5_000L);
            backHandler.postDelayed(() -> {
                if (home != null && homeFeature != null
                        && homeMeeTubePreview == null
                        && homePreviewTile == tile
                        && videoId.equals(
                                homeMeeTubePreviewVideoId(tile)))
                    maybeStartHomePreview(tile);
            }, delay);
        }
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putBoolean("showHome", home != null || meetubePlayer != null);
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

    /** Rota da página oficial (TV Aberta) para esta entrada. */
    private boolean isOfficialPage(NewsCatalog.Entry entry) {
        return entry != null && NewsPlaybackPolicy
                .select(entry, reviewedNewsLives).officialPage();
    }

    private boolean isOfficialPageTile(Tile tile) {
        return tile != null && tile.channel != null
                && isOfficialPage(newsEntryFor(tile));
    }

    /** Player oficial da emissora nesta superfície: quadra do
     * mosaico 2/3/4 ou tela cheia (pedido do Helber em
     * 2026-12-25: "quero que você pegue as transmissões e
     * coloque no mosaico", "pode pegar players o que for
     * preciso"). Fora da home, de Canais e do MeeTube: prévia
     * continua logo + status, sem WebView carregando. */
    private boolean officialPageSurface(Tile tile) {
        return home == null && browser == null && meetubePlayer == null
                && isDisplayed(tile.index);
    }

    /** Na prévia (home/Canais) o player oficial é só logo +
     * status: nenhuma WebView carregando fora da quadra. */
    private void showOfficialPagePlaceholder(Tile tile) {
        NewsCatalog.Entry entry = newsEntryFor(tile);
        releasePlayer(tile);
        tile.surface.setVisibility(View.INVISIBLE);
        tile.center.setTextColor(WHITE);
        if (entry != null) {
            tile.channel = new PlaylistParser.Channel(entry.name, "",
                    entry.logo, entry.country);
            if (tile.source != null)
                tile.source.channels =
                        Collections.singletonList(tile.channel);
        }
        tile.streamInfo = entry == null ? "" : NewsPlaybackPolicy.select(entry, reviewedNewsLives).pageStatus();
        tile.officialPlaceholder = true;
        FrameLayout.LayoutParams badgeSize =
                (FrameLayout.LayoutParams)
                        tile.officialBadge.getLayoutParams();
        badgeSize.width = dp(150);
        badgeSize.height = dp(84);
        badgeSize.bottomMargin = dp(76);
        tile.officialBadge.setLayoutParams(badgeSize);
        if (tile.channel != null)
            tile.officialBadge.bind(tile.channel);
        tile.center.setText(TvAbertaChannels.PREVIEW_STATUS);
        tile.refresh();
    }

    /** Retomar da home: volta à composição do mosaico como
     * qualquer canal — o player oficial da emissora toca na
     * quadra dele (2026-12-25), sem promover a tela cheia. */
    private void resumeFromHome(Tile resume) {
        resume.officialPlaceholder = false;
        setMode(mosaicLayout);
    }

    private boolean isMosaic() {
        return visibleTiles > 1 && expandedTile < 0;
    }

    static boolean mosaicHeaderVisible(boolean mosaic, boolean fullscreen) {
        return !mosaic && !fullscreen;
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
        if (tile.pagePlayer != null) {
            // Página de emergência da quadra vira tela cheia
            // no mesmo player/live, sem recriar nem mostrar a
            // home da página (beta140).
            for (Tile other : tiles) {
                if (other != tile) {
                    releasePlayer(other);
                    other.surface.setVisibility(View.GONE);
                }
            }
            openMeeTubeEmbedded(tile.pageVideoId, tile.index,
                    true, true);
            saveTiles();
            return;
        }
        for (Tile other : tiles) {
            if (other != tile) {
                releasePlayer(other);
                other.surface.setVisibility(View.GONE);
            }
        }
        if ((tile.playback != null && tile.playback.failed())
                || (tile.youtubePlayer != null && tile.youtubePlayer.failed())
                || (tile.enginePlayer != null && tile.enginePlayer.failed())
                || (tile.officialPagePlayer != null
                        && tile.officialPagePlayer.failed()))
            releasePlayer(tile);
        tile.officialPlaceholder = false;
        // A quadra já é o motor do MeeTube
        // sem página (beta128); expandir só sobe o teto de
        // qualidade no mesmo motor/live, sem abrir página.
        if (tile.enginePlayer != null) tile.enginePlayer.upgrade(2160);
        applyLayout();
        resumePlayers();
        tile.frame.requestFocus();
        saveTiles();
    }

    private void restoreMosaic() {
        Tile focused = tiles[expandedTile];
        expandedTile = -1;
        // Voltar ao mosaico mantém o player oficial tocando na
        // quadra (2026-12-25): sem fechar nem recarregar.
        if (focused.enginePlayer != null)
            focused.enginePlayer.upgrade(720);
        applyLayout();
        resumePlayers();
        focused.frame.requestFocus();
    }

    private void applyLayout() {
        if (meetubePlayer != null) {
            // MeeTube tela cheia: sem header/hint por cima e sem
            // mexer nos tiles liberados atrás dele. A fração do L
            // é reaplicada para a grade nunca ficar com geometria
            // velha ao entrar/sair dele com aviso na tela.
            header.setVisibility(View.GONE);
            hint.setVisibility(View.GONE);
            if (argosPanel != null)
                applyArgosFraction(argosPanel.squeeze(), argosPanel.reveal());
            return;
        }
        boolean fullscreen = !isMosaic() && tiles[fullscreenIndex()].channel != null;
        // Beta217: grade grudada na tela inteira, sem margem de
        // overscan nem respiro entre quadras (pedido do Helber);
        // o chrome flutua sobre o vídeo como desde a beta85.
        int edge = 0;
        if (argosPanel == null) {
            FrameLayout.LayoutParams gridPosition =
                    (FrameLayout.LayoutParams) mosaicGrid.getLayoutParams();
            gridPosition.setMargins(edge, edge, edge, edge);
            mosaicGrid.setLayoutParams(gridPosition);
        }
        chromeHandler.removeCallbacks(hideMosaicChrome);
        // No mosaico não há logo nem botões no topo (pedido do Helber);
        // Favoritos/Configurações/Exibição seguem na home e nas opções
        // do canal (segurar OK).
        header.setVisibility(mosaicHeaderVisible(isMosaic(), fullscreen)
                ? View.VISIBLE : View.GONE);
        modeButton.setVisibility(isMosaic() ? View.VISIBLE : View.GONE);
        boolean showHint = fullscreen ? false
                : !isMosaic() || MosaicHintChrome.shouldShow(
                        true, home != null,
                        root.getVisibility() == View.VISIBLE,
                        meetubePlayer != null, false,
                        mosaicHintAutoHidden);
        hint.animate().cancel();
        hint.setAlpha(1f);
        hint.setVisibility(showHint ? View.VISIBLE : View.GONE);
        if (isMosaic() && home == null && !mosaicHintAutoHidden) {
            chromeHandler.postDelayed(hideMosaicChrome,
                    MosaicHintChrome.VISIBLE_MS);
        }
        hint.setText(isMosaic()
                ? "Setas Quadro e áudio  ·  OK Tela cheia  ·  Segure OK Opções"
                : "← →  Trocar canal    ·    OK  Opções");
        if (argosPanel != null)
            applyArgosFraction(argosPanel.squeeze(), argosPanel.reveal());

        for (Tile tile : tiles) {
            applyDecodeCap(tile);
            tile.frame.setVisibility(isDisplayed(tile.index) ? View.VISIBLE : View.GONE);
            // Beta209: restauracao do mosaico (voltar de tela
            // cheia/expandida, fim do L) recalcula a geometria
            // de cada superficie pela caixa real da quadra --
            // nenhum retangulo velho sobrevive a restauracao.
            if (isDisplayed(tile.index)) {
                tile.videoArea.requestLayout();
                for (int i = 0;
                        i < tile.videoArea.getChildCount(); i++)
                    tile.videoArea.getChildAt(i).requestLayout();
            }
            tile.frame.setBackground(fullscreen && tile.index == fullscreenIndex() || isMosaic()
                    ? new android.graphics.drawable.ColorDrawable(DesignSystem.BACKGROUND)
                    : gradient(DesignSystem.SURFACE_RAISED, DesignSystem.SURFACE_SOFT, DesignSystem.RADIUS_CARD, BORDER));
            tile.frame.setClipToOutline(!fullscreen);
        }
        updateAudio();
    }

    private int mosaicNeighborId(int tile, boolean vertical, boolean forward) {
        int position = mosaicLayout.positionFor(tile, audioSlot);
        int neighbor = mosaicLayout.neighbor(position, vertical, forward);
        if (neighbor < 0) return View.NO_ID;
        return tiles[mosaicLayout.positionFor(neighbor, audioSlot)].frame.getId();
    }

    private void setMode(int count) {
        setMode(MosaicLayout.saved(mosaicLayout.name(), count));
    }

    private void setMode(MosaicLayout layout) {
        // Trocar o modo pelo menu do canal sai da rota
        // MeeTube antes: o mosaico volta com os players dos tiles
        // (motor nas quadras) e a tela cheia reabre a rota
        // pelo startPlayer, sem dois vídeos ao mesmo tempo.
        if (meetubePlayer != null) destroyMeeTube();
        int count = layout.count;
        int previousExpansion = expandedTile;
        expandedTile = -1;
        if (count == 1 && previousExpansion > 0) makePrimary(tiles[previousExpansion]);
        boolean returningFromHome = home != null;
        int previousAudio = audioSlot;
        // Retomar em tela cheia promove a prévia do motor;
        // mosaico 2/3/4 mantém a quadra no motor em 720p.
        preserveHomeMeeTubePreview = returningFromHome && count == 1
                && homeMeeTubePreview != null;
        if (preserveHomeMeeTubePreview
                && homeMeeTubePreviewTile > 0) {
            makePrimary(tiles[homeMeeTubePreviewTile]);
            homeMeeTubePreviewTile = 0;
        }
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
                tile.surface.setVisibility(View.GONE);
            }
            // Mosaico 2/3/4 segura o player oficial na quadra
            // (2026-12-25); quem não tem player nasce pelo
            // startPlayer abaixo, irmãs intactas.
        }
        applyLayout();
        for (int index = 0; index < count; index++) {
            Tile tile = tiles[index];
            // Tela cheia sobe o teto do motor;
            // mosaico volta ao teto de 720p da quadra.
            if (tile.enginePlayer != null)
                tile.enginePlayer.upgrade(count == 1 ? 2160 : 720);
            if (tile.channel != null && (!hasPlayer(tile)
                    || (tile.officialPagePlayer != null
                            && tile.officialPagePlayer.failed())))
                startPlayer(tile);
        }
        if (preserveHomeMeeTubePreview) {
            preserveHomeMeeTubePreview = false;
            destroyHomeMeeTubePreview();
        }
        if (returningFromHome || getCurrentFocus() == null || !getCurrentFocus().isShown()) {
            tiles[isMosaic() && audioSlot >= 0 ? audioSlot : 0].frame.requestFocus();
        }
        saveTiles();
    }

    private final class MosaicGrid extends FrameLayout {
        MosaicGrid() {
            super(MainActivity.this);
            setClipChildren(true);
        }

        @Override protected void onMeasure(int widthSpec, int heightSpec) {
            int width = MeasureSpec.getSize(widthSpec);
            int height = MeasureSpec.getSize(heightSpec);
            setMeasuredDimension(width, height);
            if (meetubePlayer != null) {
                // Filho extra tela cheia da grade: mede só ele e
                // ignora os tiles (destacados enquanto o MeeTube
                // está aberto). É a grade que o L redimensiona,
                // então o MeeTube recolhe junto, sem recarregar.
                View meetube = meetubePlayer.view();
                if (meetube.getParent() == this) {
                    meetube.measure(
                            MeasureSpec.makeMeasureSpec(width, MeasureSpec.EXACTLY),
                            MeasureSpec.makeMeasureSpec(height, MeasureSpec.EXACTLY));
                }
                // Beta209: qualquer outro filho mede zero.
                for (int i = 0; i < getChildCount(); i++) {
                    View child = getChildAt(i);
                    if (child != meetube) {
                        child.measure(MeasureSpec.makeMeasureSpec(
                                        0, MeasureSpec.EXACTLY),
                                MeasureSpec.makeMeasureSpec(
                                        0, MeasureSpec.EXACTLY));
                    }
                }
                return;
            }
            for (int index = 0; index < visibleTiles; index++) {
                if (!isDisplayed(index)) continue;
                View child = tiles[index].frame;
                if (child.getParent() != this) continue;
                child.measure(MeasureSpec.makeMeasureSpec(
                                edge(index, 2, width) - edge(index, 0, width), MeasureSpec.EXACTLY),
                        MeasureSpec.makeMeasureSpec(edge(index, 3, height) - edge(index, 1, height),
                                MeasureSpec.EXACTLY));
            }
            // Beta209: filho que nao e quadra exibida nem a
            // tela cheia vigente do MeeTube nao guarda medida
            // velha (era o residuo em tela cheia atras do
            // mosaico): mede zero, escondido.
            for (int i = 0; i < getChildCount(); i++) {
                View child = getChildAt(i);
                if (!isGridTileChild(child)) {
                    child.measure(MeasureSpec.makeMeasureSpec(
                                    0, MeasureSpec.EXACTLY),
                            MeasureSpec.makeMeasureSpec(
                                    0, MeasureSpec.EXACTLY));
                }
            }
        }

        private boolean isGridTileChild(View child) {
            for (int index = 0; index < visibleTiles; index++)
                if (isDisplayed(index)
                        && tiles[index].frame == child)
                    return true;
            return false;
        }

        @Override protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
            if (meetubePlayer != null) {
                View meetube = meetubePlayer.view();
                if (meetube.getParent() == this) {
                    meetube.layout(0, 0, getWidth(), getHeight());
                }
                // Beta209: residuo atras da tela cheia, zerado.
                for (int i = 0; i < getChildCount(); i++) {
                    View child = getChildAt(i);
                    if (child != meetube) {
                        if (child.getVisibility() != View.GONE)
                            child.setVisibility(View.GONE);
                        child.layout(0, 0, 0, 0);
                    }
                }
                return;
            }
            for (int index = 0; index < visibleTiles; index++) {
                if (!isDisplayed(index)) continue;
                View child = tiles[index].frame;
                if (child.getParent() != this) continue;
                child.layout(edge(index, 0, getWidth()), edge(index, 1, getHeight()),
                        edge(index, 2, getWidth()), edge(index, 3, getHeight()));
            }
            // Beta209: idem no layout -- residuo de tela cheia
            // (quadra nao exibida ou view estranha) fica
            // escondido e zerado, nunca desenhando atras das
            // quadras. A ordem de composicao das quadras e a
            // ordem declarada dos filhos (indice da quadra,
            // restoreTilesToMosaicGrid insere no indice).
            for (int i = 0; i < getChildCount(); i++) {
                View child = getChildAt(i);
                if (!isGridTileChild(child)) {
                    if (child.getVisibility() != View.GONE)
                        child.setVisibility(View.GONE);
                    child.layout(0, 0, 0, 0);
                }
            }
        }

        private int edge(int index, int side, int size) {
            int units = expandedTile >= 0 ? MosaicLayout.FULL.edge(0, side)
                    : mosaicLayout.edge(mosaicLayout.positionFor(index, audioSlot), side);
            // Beta217: sem halfGap — quadras grudadas uma na
            // outra, borda compartilhada idêntica dos dois lados.
            return mosaicEdgePixels(units, size);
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
                if (visibleTiles <= 1 && layout.count > 1) restoreMosaicSnapshot();
                setMode(layout);
            });
            LayoutPreview preview = new LayoutPreview(layout);
            choice.addView(preview, new LinearLayout.LayoutParams(dp(72), dp(41)));
            choice.setOnFocusChangeListener((view, focused) -> {
                // Premium selected loop on the layout diagram while
                // this choice stays focused; still on focus loss.
                preview.setLooping(focused);
            });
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
        addField(panel, panels.button("Formato da imagem · " + pictureFormat.label, () -> {
            dialog.dismiss();
            choosePictureFormat();
        }));
        panels.show(dialog, 710, -2, Gravity.CENTER);
        if (active != null) active.requestFocus();
    }

    private void choosePictureFormat() {
        List<String> options = new ArrayList<>();
        for (PictureFormat format : PictureFormat.values()) {
            options.add(format == pictureFormat ? "✓  " + format.label : format.label);
        }
        showMenu("Formato da imagem", "Canais com player nativo", options, selected -> {
            pictureFormat = PictureFormat.values()[selected];
            storage.edit().putString("picture_format", pictureFormat.name()).apply();
            for (Tile tile : tiles) {
                tile.surface.setPictureFormat(pictureFormat);
                applyPictureScaling(tile.player);
            }
            // O preview de Canais recria o player a cada seleção e
            // o scaling é aplicado na criação.
            if (browser != null) browser.surface.setPictureFormat(pictureFormat);
        });
    }

    private final class LayoutPreview extends View {
        private final MosaicLayout layout;
        private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

        LayoutPreview(MosaicLayout layout) {
            super(MainActivity.this);
            this.layout = layout;
            setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        }

        private float assembly = 1f;
        private float loopPhase;
        private boolean looping;
        private ValueAnimator assemblyAnimator;

        /** Premium diagram loop (Modo de exibicao): while this layout
         *  choice stays focused the tiles keep assembling with a
         *  stagger in a smooth ping-pong, the main tile in official
         *  gold breathing over the warm-ivory rest, with a gold
         *  shimmer travelling across the diagram. Stops on focus
         *  loss/detach/hide; reduced motion stays in the final state.
         *  Selection UI only -- never over playing video. */
        void setLooping(boolean value) {
            looping = value;
            if (!value) {
                if (assemblyAnimator != null) assemblyAnimator.cancel();
                assemblyAnimator = null;
                assembly = 1f;
                loopPhase = 0f;
                invalidate();
                return;
            }
            float scale = android.provider.Settings.Global.getFloat(
                    getContext().getContentResolver(),
                    android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f);
            if (scale == 0f || !isAttachedToWindow() || !isShown()) {
                assembly = 1f;
                invalidate();
                return;
            }
            if (assemblyAnimator != null) return;
            assemblyAnimator = ValueAnimator.ofFloat(0f, 1f);
            assemblyAnimator.setDuration(PremiumIcons.LOOP_MS);
            assemblyAnimator.setRepeatCount(ValueAnimator.INFINITE);
            assemblyAnimator.setInterpolator(
                    new android.view.animation.LinearInterpolator());
            assemblyAnimator.addUpdateListener(animation -> {
                if (!looping || !isShown()) {
                    setLooping(false);
                    return;
                }
                loopPhase = (float) animation.getAnimatedValue();
                // Tiles assemble/disassemble as a ping-pong, never
                // fully vanishing: 0.35..1 keeps the diagram legible.
                assembly = 0.35f + 0.65f * PremiumIcons.loopPulse(loopPhase);
                invalidate();
            });
            assemblyAnimator.start();
        }

        @Override protected void onDetachedFromWindow() {
            looping = false;
            if (assemblyAnimator != null) assemblyAnimator.cancel();
            assemblyAnimator = null;
            assembly = 1f;
            loopPhase = 0f;
            super.onDetachedFromWindow();
        }

        @Override protected void onVisibilityChanged(View changedView, int visibility) {
            super.onVisibilityChanged(changedView, visibility);
            if (visibility != View.VISIBLE && assemblyAnimator != null) {
                assemblyAnimator.cancel();
                assemblyAnimator = null;
                assembly = 1f;
                invalidate();
            } else if (visibility == View.VISIBLE && looping) {
                setLooping(true);
            }
        }

        @Override protected void onDraw(Canvas canvas) {
            for (int index = 0; index < layout.count; index++) {
                float stagger = layout.count <= 1 ? 1f
                        : Math.max(0f, Math.min(1f,
                                assembly * 1.35f - index * 0.16f));
                float eased = PremiumIcons.ease(stagger);
                float left = previewEdge(index, 0, getWidth());
                float top = previewEdge(index, 1, getHeight());
                float right = previewEdge(index, 2, getWidth());
                float bottom = previewEdge(index, 3, getHeight());
                float cx = (left + right) / 2f;
                float cy = (top + bottom) / 2f;
                float grow = 0.72f + 0.28f * eased;
                float l = cx - (right - left) / 2f * grow;
                float r = cx + (right - left) / 2f * grow;
                float t = cy - (bottom - top) / 2f * grow
                        + (1f - eased) * dp(3);
                float b = cy + (bottom - top) / 2f * grow
                        + (1f - eased) * dp(3);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(index == 0 ? DesignSystem.GOLD : DesignSystem.IVORY);
                paint.setAlpha(index == 0 ? 255 : 150);
                canvas.drawRect(l, t, r, b, paint); // beta217: diagrama grudado igual à grade
                paint.setStyle(Paint.Style.STROKE);
                paint.setStrokeWidth(Math.max(1f, dp(1) * 0.6f));
                paint.setColor(index == 0 ? DesignSystem.GOLD_DEEP
                        : DesignSystem.BORDER_STRONG);
                paint.setAlpha(255);
                canvas.drawRect(l, t, r, b, paint); // beta217: diagrama grudado igual à grade
            }
            if (looping && assemblyAnimator != null) {
                // Gold shimmer travelling across the focused diagram.
                float sweep = PremiumIcons.loopTurn(loopPhase);
                float x = getWidth() * (sweep * 1.3f - 0.15f);
                paint.setStyle(Paint.Style.FILL);
                paint.setColor(DesignSystem.GOLD);
                paint.setAlpha(36 + Math.round(30f
                        * PremiumIcons.loopPulse(loopPhase)));
                canvas.drawRect(x, 0, x + dp(10), getHeight(), paint);
            }
            paint.setAlpha(255);
        }

        private float previewEdge(int index, int side, int size) {
            // Beta217: diagrama sem respiro, igual à grade real.
            return size * layout.edge(index, side)
                    / (float) MosaicLayout.UNITS;
        }
    }

    private TextView action(String text, Runnable click) {
        return panels.button(text, click);
    }

    private StateListDrawable focusBorder(int radius) {
        return LiquidGlass.focusRing(this, radius);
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
        dismissChannelBanner();
        if (playerControls != null) playerControls.close(false);
        // Canal do YouTube no MeeTube: o OK abre este menu, o
        // display do Mosaico, igual a qualquer canal (beta127; na
        // beta126 o OK ia para a página e o display não aparecia).
        // As ações que trocam de tela saem da rota antes (nunca
        // vídeo/áudio do MeeTube atrás de Canais/mosaico/outro
        // canal); Favoritos abre a coleção nas 3 colunas, porque o
        // diálogo de favoritos pode sintonizar outro quadro e
        // deixaria a quadra expandida sem player.
        boolean meetubeChannel = meetubePlayer != null
                && meetubeChannelMode && tile.index == meetubeChannelTile;
        List<PlayerControls.Action> actions = new ArrayList<>();
        actions.add(new PlayerControls.Action("Anterior", PlayerControls.Icon.PREVIOUS,
                () -> { if (meetubeChannel) changeChannelFromMeeTube(-1);
                        else changeChannel(tile, -1); }));
        actions.add(new PlayerControls.Action("Próximo", PlayerControls.Icon.NEXT,
                () -> { if (meetubeChannel) changeChannelFromMeeTube(1);
                        else changeChannel(tile, 1); }));
        actions.add(new PlayerControls.Action("Canais", PlayerControls.Icon.CHANNELS, () -> chooseSource(tile)));
        actions.add(new PlayerControls.Action("Favoritos", PlayerControls.Icon.STAR,
                () -> { if (meetubeChannel) showChannelBrowser(tile, null, true);
                        else chooseFavorites(tile); }));
        actions.add(new PlayerControls.Action("Mosaico", PlayerControls.Icon.GRID, this::chooseMode));
        if (tile.player != null) {
            actions.add(new PlayerControls.Action("Formato da imagem", PlayerControls.Icon.FORMAT,
                    this::choosePictureFormat));
        }
        actions.add(new PlayerControls.Action("Início", PlayerControls.Icon.HOME, this::showHome));
        NewsCatalog.Entry tileNews = newsEntryFor(new ChannelEntry(tile.source, tile.channel));
        boolean favorite = tileNews != null ? NewsFavorites.contains(this, tileNews.id)
                : favoriteIndex(tile.source, tile.channel) >= 0;
        actions.add(new PlayerControls.Action(favorite ? "Desfavoritar" : "Favoritar",
                PlayerControls.Icon.FAVORITE, () -> {
                    if (tileNews != null) {
                        NewsFavorites.set(this, tileNews.id, !favorite);
                        toastFavorite(!favorite);
                    } else toggleFavorite(new ChannelEntry(tile.source, tile.channel));
                }));
        if (tile.officialPagePlayer != null) {
            actions.add(new PlayerControls.Action(
                    "Controlar player oficial",
                    PlayerControls.Icon.PLAY, () -> {
                        officialControlsTile = tile;
                        if (!tile.officialPagePlayer.focusControls())
                            officialControlsTile = null;
                    }));
            actions.add(new PlayerControls.Action(
                    "Recarregar player oficial",
                    PlayerControls.Icon.RECONNECT,
                    () -> {
                        if (tile.officialPagePlayer != null
                                && tile.officialPagePlayer.failed()) {
                            releaseOfficialPagePlayer(tile);
                            startPlayer(tile);
                        } else if (tile.officialPagePlayer != null)
                            tile.officialPagePlayer.retry();
                    }));
        }
        if (tile.youtubePlayer != null || tile.player != null
                || tile.enginePlayer != null || meetubeChannel) {
            actions.add(new PlayerControls.Action("Qualidade", PlayerControls.Icon.QUALITY,
                    () -> { if (meetubeChannel || tile.enginePlayer != null) message("Qualidade",
                                    tile.streamInfo + "\nA qualidade "
                                    + "é a máxima real que o "
                                    + "MeeTube entrega para esta live neste "
                                    + "aparelho, sem anúncio e sem teto do "
                                    + "Mosaico em tela cheia.");
                            else chooseVideoQuality(tile); }));
            actions.add(new PlayerControls.Action("Codecs", PlayerControls.Icon.CODECS,
                    () -> message("Codecs e resolução", meetubeChannel
                            || tile.enginePlayer != null
                            ? tile.streamInfo + "\nO MeeTube não informa os codecs ao Mosaico."
                            : tile.youtubePlayer != null
                            ? tile.streamInfo + "\nO player embutido não informa os codecs ao Mosaico."
                            : (tile.streamInfo.isEmpty() ? "Aguardando informações do sinal." : tile.streamInfo))));
        }
        if (audioTrackCount(tile) > 1) {
            actions.add(new PlayerControls.Action("Áudio", PlayerControls.Icon.AUDIO,
                    () -> chooseAudioTrack(tile)));
        }
        if (isMosaic()) {
            actions.add(new PlayerControls.Action("Tela cheia", PlayerControls.Icon.EXPAND, () -> expandTile(tile)));
            actions.add(new PlayerControls.Action("Remover quadro", PlayerControls.Icon.REMOVE, () -> clearTile(tile)));
        }
        actions.add(new PlayerControls.Action("Reconectar", PlayerControls.Icon.RECONNECT,
                () -> { if (meetubeChannel) restartMeeTubeChannel(tile);
                        else { releaseEnginePlayer(tile);
                                releaseOfficialPagePlayer(tile);
                                startPlayer(tile); } }));
        actions.add(new PlayerControls.Action("Configurações", PlayerControls.Icon.SETTINGS, this::showSettings));
        String detail = tile.source.name;
        if (isMosaic()) detail += "  ·  Quadro " + (tile.index + 1)
                + (audioSlot == tile.index ? "  ·  Com áudio" : "");
        controlsTile = tile;
        playerControls = new PlayerControls(this, panels, channelBadge(tile.channel), channelLabel(tile.source, tile.channel), detail, actions,
                () -> {
                    screen.removeView(playerControls);
                    playerControls = null;
                    controlsTile = null;
                    root.setDescendantFocusability(ViewGroup.FOCUS_BEFORE_DESCENDANTS);
                    root.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_AUTO);
                    if (tile.frame.isShown()) tile.frame.requestFocus();
                });
        root.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        root.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
        screen.addView(playerControls, playerControlsLayoutParams());
        bringArgosPanelToFront();
        playerControls.setStreamInfo(streamInfoFor(tile));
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
        List<ChannelEntry> previousCountryOrder = primary.countryOrder;
        primary.source = tile.source;
        primary.channel = tile.channel;
        primary.browsingFavorites = tile.browsingFavorites;
        primary.countryOrder = tile.countryOrder;
        tile.source = previousSource;
        tile.channel = previousChannel;
        tile.browsingFavorites = previousCollection;
        tile.countryOrder = previousCountryOrder;
    }

    /** "Canais" always opens the 3-column browser directly: lists on the
     * left, channels in the middle, live preview on the right. */
    private void chooseSource(Tile tile) {
        // Nunca trocar a fonte do canal tocando pela primeira
        // lista: fonte fixa (Kick Gaules, mundial por país)
        // não está em sources e era substituída por
        // sources.get(0) — Canais pelo display/home caía em
        // Portugal com o Gaules Kick tocando (foto
        // 2026-12-18), embora Voltar abrisse certo. Fonte
        // desconhecida/apagada vira null e a decisão abre
        // Recentes, não um padrão fixo.
        Source initial = tile.source;
        if (initial == null || !BrowserOpenTarget.keepsPlayingSource(
                initial.url, sources.contains(initial)))
            initial = null;
        showChannelBrowser(tile, initial, tile.browsingFavorites);
    }

    /**
     * Botão YouTube da home: abre direto o MeeTube embutido, sem
     * anúncio, sem app separado e sem escolha em Configurações.
     * O oficial saiu dessa rota (Helber, 2026-12-20); desde a
     * beta129 todos os canais live do YouTube tocam pelo motor
     * do MeeTube sem página — tela cheia, quadra do mosaico,
     * prévia grande da home e prévia de Canais.
     * O MeeTube ocupa o slot interno da grade, então o L recolhe
     * sem recarregar. Os players dos tiles são liberados — um vídeo
     * por vez no Fire Stick — e a composição fica guardada para o
     * fechamento, sem saveTiles.
     */
    private void openMeeTubeEmbedded() {
        openMeeTubeEmbedded(null, -1, false, false);
    }

    /** Freio anti-robô compartilhado (beta138): estado persistido
     * lido antes de qualquer sintonia, para nenhuma superfície
     * perguntar ao visitante com o freio ligado. */
    private long botCheckRemainingMs() {
        if (storage != null)
            MeeTubeStreamResolver.initState(
                    storage.getString(
                            MeeTubeStreamResolver.PREF_VISITOR, ""),
                    storage.getLong(
                            MeeTubeStreamResolver.PREF_VISITOR_AT, 0),
                    storage.getLong(
                            MeeTubeStreamResolver.PREF_BOT_AT, 0),
                    storage.getLong(
                            MeeTubeStreamResolver.PREF_BOT_WAIT, 0),
                    storage.getInt(
                            MeeTubeStreamResolver.PREF_BOT_PASSED, 0));
        if (storage != null)
            MeeTubeStreamResolver.initCache(storage.getString(
                    MeeTubeStreamResolver.PREF_CACHE, ""));
        return MeeTubeStreamResolver.botRemainingMs(
                System.currentTimeMillis());
    }

    private boolean hasApprovedHls(Tile tile) {
        NewsCatalog.Entry entry = newsEntryFor(tile);
        return entry != null
                && NewsPlaybackPolicy.selectNative(entry).playable();
    }

    private static String botWaitingText(long remainingMs) {
        return "YouTube pediu login (verificação anti-robô) · "
                + "nova tentativa do motor em "
                + MeeTubeChannelRoute.botCountdownLabel(remainingMs);
    }

    /** Quadra esperando o freio, viva (beta179): thumbnail
     * oficial da live (ou logo do canal) pulsando premium,
     * motivo e contagem mm:ss atualizando a cada segundo.
     * A sondagem ao fim do freio continua única, pelo
     * scheduleEngineRetry de quem chama. */
    private void showTileArtwork(Tile tile, NewsCatalog.Entry entry,
                                 String videoId) {
        tile.officialPlaceholder = true;
        tile.officialBadge.setFill();
        FrameLayout.LayoutParams badgeSize =
                (FrameLayout.LayoutParams)
                        tile.officialBadge.getLayoutParams();
        badgeSize.width = FrameLayout.LayoutParams.MATCH_PARENT;
        badgeSize.height = FrameLayout.LayoutParams.MATCH_PARENT;
        badgeSize.bottomMargin = 0;
        tile.officialBadge.setLayoutParams(badgeSize);
        tile.officialBadge.bind(new PlaylistParser.Channel(
                entry.name, "",
                MeeTubeChannelRoute.artworkUrl(videoId, entry.logo),
                entry.country));
        tile.officialBadge.setVisibility(View.VISIBLE);
    }

    private void showBotWaiting(Tile tile, NewsCatalog.Entry entry,
                                String videoId, long remainingMs) {
        releasePlayer(tile);
        tile.surface.setVisibility(View.INVISIBLE);
        tile.surface.setKeepScreenOn(true);
        tile.channel = new PlaylistParser.Channel(entry.name, "",
                entry.logo, entry.country);
        if (tile.source != null)
            tile.source.channels =
                    Collections.singletonList(tile.channel);
        tile.streamInfo = "MeeTube";
        tile.botWaiting = true;
        tile.botWaitingVideoId = videoId == null ? "" : videoId;
        tile.botWaitingUntilMs =
                System.currentTimeMillis() + Math.max(0L, remainingMs);
        showTileArtwork(tile, entry, tile.botWaitingVideoId);
        tile.center.setTextColor(WHITE);
        tile.center.setGravity(Gravity.BOTTOM
                | Gravity.CENTER_HORIZONTAL);
        tile.center.setPadding(dp(24), 0, dp(24), dp(28));
        int token = ++tile.botWaitingToken;
        Runnable[] tick = new Runnable[1];
        tick[0] = () -> {
            if (token != tile.botWaitingToken || !tile.botWaiting
                    || isFinishing() || isDestroyed()) return;
            long left = tile.botWaitingUntilMs
                    - System.currentTimeMillis();
            tile.center.setText(botWaitingText(left));
            boolean pulse = (System.currentTimeMillis() / 1000L) % 2L == 0L;
            tile.officialBadge.animate()
                    .scaleX(pulse ? 1.07f : 1f)
                    .scaleY(pulse ? 1.07f : 1f)
                    .alpha(pulse ? 1f : .82f)
                    .setDuration(900L).start();
            if (left > 0) backHandler.postDelayed(tick[0], 1000L);
        };
        tick[0].run();
        tile.refresh();
    }

    /** A única página de emergência segue a quadra focada ou
     * recém-sintonizada (beta179): a quadra que a perde volta
     * para a espera viva com contagem e sondagem única. */
    private boolean transferMosaicPageTo(Tile tile,
                                         boolean recentRequest) {
        if (!isMosaic() || !tile.botWaiting
                || tile.botWaitingVideoId.isEmpty()) return false;
        Tile holder = null;
        for (int index = 0; index < visibleTiles; index++)
            if (tiles[index] != tile
                    && tiles[index].pagePlayer != null)
                holder = tiles[index];
        if (!MeeTubeChannelRoute.shouldTransferMosaicPage(
                audioSlot == tile.index || tile.frame.hasFocus(),
                recentRequest, holder != null)) return false;
        NewsCatalog.Entry waitingEntry = newsEntryFor(tile);
        NewsCatalog.Entry holderEntry = newsEntryFor(holder);
        String holderVideoId = holder.pageVideoId;
        if (waitingEntry == null) return false;
        long remaining = Math.max(0L, botCheckRemainingMs());
        if (holderEntry != null)
            showBotWaiting(holder, holderEntry, holderVideoId,
                    remaining);
        else
            releasePlayer(holder);
        if (holderEntry != null)
            scheduleEngineRetry(holder, holderEntry,
                    remaining + 5_000L);
        startPageTile(tile, waitingEntry, tile.botWaitingVideoId);
        return true;
    }

    /** Canal do YouTube em tela cheia abre direto na live dele. */
    private void openMeeTubeChannel(Tile tile, String videoId) {
        openMeeTubeChannel(tile, videoId, visibleTiles > 1);
    }

    private void openMeeTubeChannel(Tile tile, String videoId,
                                    boolean fromMosaic) {
        // Motor primeiro mesmo com o freio ligado (beta202):
        // sem reperguntar o visitante, ele pede à ponte SABR
        // autenticada única; página de emergência/HLS aprovado
        // só entram se a ponte falhar
        // (onMeeTubeEngineChannelFailed, o fail exato de antes).
        openMeeTubeChannel(tile, videoId, fromMosaic, false);
    }

    private void openMeeTubeChannel(Tile tile, String videoId,
                                    boolean fromMosaic,
                                    boolean pageFallback) {
        tile.streamInfo = "MeeTube";
        openMeeTubeEmbedded(videoId, tile.index, fromMosaic,
                pageFallback);
    }

    /** true quando o tile está num canal do catálogo (news:). */
    private static boolean isNewsTile(Tile tile) {
        return tile != null && tile.source != null
                && tile.source.url.startsWith("news:");
    }

    /** A rota MeeTube vale para esta sintonia neste tile agora? */
    private boolean meetubeRouteFor(Tile tile, String videoId,
                                    boolean embedded) {
        return MeeTubeChannelRoute.shouldRoute(videoId, embedded,
                !isMosaic() && isDisplayed(tile.index),
                home != null || browser != null
                        || tile == homePreviewTile);
    }

    /** Listener do motor sem página: o mesmo player pode nascer
     * prévia da home e virar tela cheia ao Retomar, então cada
     * callback decide pelo papel atual, não pelo de nascimento.
     * Falha transitória tenta de novo no motor, nascendo na
     * cabeça da live; proteção/live encerrada/anti-robô/login
     * cai para o HLS/DASH aprovado ou, só em tela cheia sem
     * essa reserva, para a página de emergência (beta138) —
     * oficial nunca (beta135), tela morta nunca. */
    private MeeTubeEnginePlayer.Listener meeTubeEngineListener() {
        return new MeeTubeEnginePlayer.Listener() {
            @Override public void onFailed(String reason) {
                if (meetubePlayer != null && meetubeChannelMode)
                    onMeeTubeEngineChannelFailed(reason);
                else if (homeMeeTubePreview != null)
                    onHomeMeeTubePreviewFailed(reason);
            }
            @Override public void onVideoSize(int width, int height) {
                Tile tile = null;
                if (meetubePlayer != null && meetubeChannelMode)
                    tile = meetubeChannelTile();
                else if (homeMeeTubePreview != null
                        && homeMeeTubePreviewTile >= 0)
                    tile = tiles[homeMeeTubePreviewTile];
                if (tile == null) return;
                tile.streamInfo = MeeTubeChannelRoute
                        .streamInfoLabel(width, height);
                refreshStreamInfo(tile);
            }
        };
    }

    /** Listener da página do MeeTube (botão YouTube da home, com
     * mini player e volta para a tela do vídeo; e a emergência
     * anti-robô/login do canal em tela cheia, beta138). */
    private MeeTubeEmbeddedPlayer.Listener meeTubeListener() {
        return new MeeTubeEmbeddedPlayer.Listener() {
            @Override public void onExit() {
                if (meetubePlayer != null) exitMeeTube();
                else if (homeMeeTubePreview != null)
                    onHomeMeeTubePreviewFailed("page-exit");
            }
            @Override public void onFailed(String reason) {
                if (meetubePlayer != null)
                    onMeeTubeEmbeddedFailed(reason);
                else onHomeMeeTubePreviewFailed(reason);
            }
            @Override public void onVideoSize(int width, int height) {
                // Selo honesto: resolução real decodificada, sem
                // teto do Mosaico em tela cheia (4K quando a live
                // e o aparelho entregam 4K).
                Tile tile = null;
                if (meetubePlayer != null && meetubeChannelMode)
                    tile = meetubeChannelTile();
                else if (homeMeeTubePreview != null
                        && homeMeeTubePreviewTile >= 0)
                    tile = tiles[homeMeeTubePreviewTile];
                if (tile == null) return;
                tile.streamInfo = MeeTubeChannelRoute
                        .streamInfoLabel(width, height);
                refreshStreamInfo(tile);
            }
            @Override public void onMiniPlayerChanged(boolean active) {
                meetubeMiniPlayerActive = active
                        && meetubePlayer != null;
            }
            @Override public void onWatchingFullscreenChanged(
                    boolean active) {
                meetubeWatchingFullscreen = active
                        && meetubePlayer != null
                        && !meetubeChannelMode;
            }
        };
    }

    private void openMeeTubeEmbedded(String channelVideoId,
                                     int channelTileIndex,
                                     boolean channelFromMosaic,
                                     boolean pageFallback) {
        if (meetubePlayer != null) {
            // Beta209: tela cheia vigente nao adota a pendente.
            if (pendingBrowserPage != meetubePlayer)
                closePendingBrowserPage();
            return;
        }
        meetubeChannelMode = channelTileIndex >= 0;
        meetubeChannelTile = channelTileIndex;
        meetubeChannelVideoId = channelVideoId == null
                ? "" : channelVideoId;
        meetubeChannelFromMosaic = channelFromMosaic;
        // Retomar da home promove a prévia a tela cheia no
        // mesmo player/live, sem recarregar (beta128): motor
        // na rota normal, página em modo prévia na emergência
        // anti-robô/login (beta139). Prévia do motor com o
        // freio ligado não é promovida — a emergência é a
        // página, e o motor não fica vivo atrás dela.
        InternalYouTubePlayer adopted = null;
        if (meetubeChannelMode && pageFallback
                && channelTileIndex >= 0
                && tiles[channelTileIndex].pagePlayer != null
                && meetubeChannelVideoId.equals(
                        tiles[channelTileIndex].pageVideoId)) {
            adopted = tiles[channelTileIndex].pagePlayer;
            tiles[channelTileIndex].pagePlayer = null;
            tiles[channelTileIndex].pageVideoId = "";
            View view = adopted.view();
            ViewGroup parent = (ViewGroup) view.getParent();
            if (parent != null) parent.removeView(view);
        } else if (meetubeChannelMode && pageFallback
                && pendingBrowserPage != null
                && meetubeChannelVideoId.equals(
                        pendingBrowserPageVideoId)) {
            adopted = pendingBrowserPage;
            pendingBrowserPage = null;
            pendingBrowserPageVideoId = "";
            View view = adopted.view();
            ViewGroup parent = (ViewGroup) view.getParent();
            if (parent != null) parent.removeView(view);
        } else if (pendingBrowserPage != null) {
            pendingBrowserPage.close();
            pendingBrowserPage = null;
            pendingBrowserPageVideoId = "";
        }
        if (adopted == null && meetubeChannelMode
                && homeMeeTubePreview != null
                && homeMeeTubePreviewTile == channelTileIndex
                && meetubeChannelVideoId.equals(
                        homeMeeTubePreviewVideoId)
                && (homeMeeTubePreview
                                instanceof MeeTubeEmbeddedPlayer
                        || !pageFallback)) {
            adopted = homeMeeTubePreview;
            homeMeeTubePreview = null;
            homeMeeTubePreviewTile = -1;
            homeMeeTubePreviewVideoId = "";
            View view = adopted.view();
            ViewGroup parent = (ViewGroup) view.getParent();
            if (parent != null) parent.removeView(view);
        } else if (homeMeeTubePreview != null
                && (pageFallback || !preserveHomeMeeTubePreview)) {
            destroyHomeMeeTubePreview();
        }
        dismissChannelBanner();
        if (playerControls != null) playerControls.close(false);
        if (youtubeControlsTile != null) {
            if (youtubeControlsTile.youtubePlayer != null)
                youtubeControlsTile.youtubePlayer.leaveControls();
            youtubeControlsTile = null;
        }
        detachHomePreview();
        detachTilesForMeeTube();
        meetubeSavedVisibleTiles = visibleTiles;
        meetubeSavedExpandedTile = expandedTile;
        leaveHome();
        chromeHandler.removeCallbacks(hideMosaicChrome);
        header.setVisibility(View.GONE);
        hint.setVisibility(View.GONE);
        if (argosPanel == null) {
            FrameLayout.LayoutParams gridPosition =
                    (FrameLayout.LayoutParams) mosaicGrid.getLayoutParams();
            gridPosition.width = FrameLayout.LayoutParams.MATCH_PARENT;
            gridPosition.height = FrameLayout.LayoutParams.MATCH_PARENT;
            gridPosition.gravity = Gravity.TOP | Gravity.START;
            gridPosition.setMargins(0, 0, 0, 0);
            mosaicGrid.setLayoutParams(gridPosition);
        }
        // Canal: motor sem página. Botão YouTube da home: página
        // do MeeTube (cliente inteiro, mini player). Emergência
        // anti-robô/login em tela cheia sem HLS aprovado
        // (beta138): a mesma página, direto na live do canal,
        // com o controle do Mosaico e o L — é a rota com conta/
        // SABR quando ele estiver logado nela.
        meetubePlayer = adopted != null ? adopted
                : meetubeChannelMode && !pageFallback
                        ? new MeeTubeEnginePlayer(this,
                                meetubeChannelVideoId, 2160, false,
                                meeTubeEngineListener())
                        : new MeeTubeEmbeddedPlayer(this,
                                meetubeChannelVideoId,
                                meeTubeListener());
        mosaicGrid.addView(meetubePlayer.view(),
                new FrameLayout.LayoutParams(-1, -1));
        if (adopted instanceof MeeTubeEnginePlayer) {
            ((MeeTubeEnginePlayer) adopted).setPreviewMode(false);
            ((MeeTubeEnginePlayer) adopted).upgrade(2160);
        } else if (adopted instanceof MeeTubeEmbeddedPlayer) {
            ((MeeTubeEmbeddedPlayer) adopted)
                    .setListener(meeTubeListener());
            ((MeeTubeEmbeddedPlayer) adopted)
                    .setPreviewMode(false);
        }
        meetubePlayer.start();
        if (argosPanel != null)
            applyArgosFraction(argosPanel.squeeze(), argosPanel.reveal());
        bringArgosPanelToFront();
    }

    /** Beta206 (fotos do Helber na beta205: quadros 3 e 4 do mosaico
     * congelados sobre o MeeTube com Argos L e no mini player):
     * destacar os tiles da mosaicGrid e ocultar o VideoSurface com GONE
     * garante que o SurfaceFlinger destrua os SurfaceControls dos
     * quadros antes de o MeeTube abrir o buraco transparente do vídeo. */
    private void detachTilesForMeeTube() {
        for (Tile tile : tiles) {
            releasePlayer(tile);
            tile.surface.setVisibility(View.GONE);
            tile.frame.setVisibility(View.GONE);
            ViewGroup parent = (ViewGroup) tile.frame.getParent();
            if (parent != null) parent.removeView(tile.frame);
        }
    }

    private void restoreTilesToMosaicGrid() {
        if (mosaicGrid == null) return;
        for (Tile tile : tiles) {
            tile.surface.setVisibility(View.GONE);
            if (tile.frame.getParent() == null) {
                // Ordem de composicao declarada: filho no
                // indice da quadra, sempre.
                mosaicGrid.addView(tile.frame,
                        Math.min(tile.index, mosaicGrid.getChildCount()),
                        new FrameLayout.LayoutParams(-1, -1));
            }
        }
        // Beta209: restauracao forca medida/layout novos --
        // nenhuma geometria da tela cheia sobrevive a volta.
        mosaicGrid.requestLayout();
    }

    /** Destrói o MeeTube e devolve a composição guardada. Quem
     * chama decide a tela seguinte (home, onStop, falha). */
    private void destroyMeeTube() {
        if (meetubePlayer == null) return;
        InternalYouTubePlayer player = meetubePlayer;
        meetubePlayer = null;
        meetubeMiniPlayerActive = false;
        meetubeWatchingFullscreen = false;
        backHandler.removeCallbacks(meetubeBackLongPress);
        View view = player.view();
        // Beta209: GONE antes de remover a tela cheia.
        view.setVisibility(View.GONE);
        ViewGroup parent = (ViewGroup) view.getParent();
        if (parent != null) parent.removeView(view);
        player.close();
        restoreTilesToMosaicGrid();
        if (meetubeSavedVisibleTiles > 0)
            visibleTiles = meetubeSavedVisibleTiles;
        expandedTile = meetubeSavedExpandedTile;
        meetubeSavedVisibleTiles = -1;
        meetubeSavedExpandedTile = -1;
        meetubeChannelMode = false;
        meetubeChannelTile = -1;
        meetubeChannelVideoId = "";
        meetubeChannelFromMosaic = false;
    }

    /** Sair do MeeTube: botão da home volta para a home; canal de
     * canal volta como qualquer canal — lista de Canais nas 3
     * colunas, ou o mosaico de onde a quadra foi expandida. */
    private void exitMeeTube() {
        if (meetubePlayer == null) return;
        if (meetubeChannelMode) closeMeeTubeChannel();
        else closeMeeTubeToHome();
    }

    private void closeMeeTubeChannel() {
        if (meetubePlayer == null) return;
        Tile tile = tiles[meetubeChannelTile >= 0
                ? meetubeChannelTile : fullscreenIndex()];
        boolean fromMosaic = meetubeChannelFromMosaic;
        destroyMeeTube();
        if (fromMosaic) {
            expandedTile = -1;
            applyLayout();
            resumePlayers();
            tile.frame.requestFocus();
        } else {
            applyLayout();
            showChannelBrowser(tile, tile.source,
                    tile.browsingFavorites);
        }
    }

    /** Tile do canal aberto no MeeTube. */
    private Tile meetubeChannelTile() {
        return tiles[meetubeChannelTile >= 0
                ? meetubeChannelTile : fullscreenIndex()];
    }

    /** Reconectar no menu do canal: fecha e reabre a rota
     * na mesma live e com a mesma volta (Canais ou mosaico).
     * startPlayer sozinho não fazia nada, porque o MeeTube já
     * estava aberto e openMeeTubeEmbedded retorna cedo. */
    private void restartMeeTubeChannel(Tile tile) {
        if (meetubePlayer == null || !meetubeChannelMode) return;
        String videoId = meetubeChannelVideoId;
        boolean fromMosaic = meetubeChannelFromMosaic;
        destroyMeeTube();
        applyLayout();
        // Reconectar não martela o visitante (beta202): motor
        // com ponte SABR primeiro, HLS/página só no fail dele.
        openMeeTubeChannel(tile, videoId, fromMosaic);
    }

    /** Setas laterais no canal trocam de canal, como em
     * qualquer canal em tela cheia. Sem vizinho jogável, volta
     * para o canal em vez de deixar tela morta. */
    private void changeChannelFromMeeTube(int step) {
        Tile tile = tiles[meetubeChannelTile >= 0
                ? meetubeChannelTile : fullscreenIndex()];
        destroyMeeTube();
        applyLayout();
        changeChannel(tile, step);
        if (meetubePlayer == null && !hasPlayer(tile)
                && isNewsTile(tile)) startPlayer(tile);
    }

    /** Voltar na raiz (ou Voltar longo): fecha o MeeTube e volta
     * para a home. Com L na tela, o painel continua acima da home
     * até o tempo dele acabar — Voltar não dispensa o aviso. */
    private void closeMeeTubeToHome() {
        if (meetubePlayer == null) return;
        destroyMeeTube();
        applyLayout();
        showHome();
        if (homePreviewTile != null) maybeStartHomePreview(homePreviewTile);
    }

    /** Falha honesta do MeeTube embutido: fecha, volta para a home
     * (ou para a lista/mosaico, no canal) e oferece tentar
     * de novo — sem voltar ao oficial/externo e sem tela morta. */
    private void onMeeTubeEmbeddedFailed(String reason) {
        if (meetubePlayer == null || isFinishing() || isDestroyed()) return;
        if (!meetubeChannelMode) {
            closeMeeTubeToHome();
            prompt("MeeTube não abriu",
                    "Não consegui carregar o MeeTube dentro do Mosaico. "
                            + "Você pode tentar de novo agora, ou pressionar "
                            + "Voltar para ficar na home.",
                    "Tentar de novo", this::openMeeTubeEmbedded);
            return;
        }
        Tile tile = tiles[meetubeChannelTile >= 0
                ? meetubeChannelTile : fullscreenIndex()];
        String videoId = meetubeChannelVideoId;
        boolean fromMosaic = meetubeChannelFromMosaic;
        closeMeeTubeChannel();
        prompt("MeeTube não abriu",
                "Não consegui carregar o canal no MeeTube. "
                        + "Você pode tentar de novo agora, ou pressionar "
                        + "Voltar para ficar onde está.",
                "Tentar de novo", () -> {
                    if (browser != null) closeChannelBrowser();
                    openMeeTubeChannel(tile, videoId, fromMosaic);
                });
    }

    /** Falha do motor no canal em tela cheia (proteção/live
     * encerrada/anti-robô/login; o resto tenta de novo no
     * próprio motor): reserva é o sinal HLS/DASH aprovado do
     * canal; anti-robô/login sem essa reserva abre a página
     * embutida do MeeTube direto na live (beta138, emergência
     * com o controle do Mosaico e o L); o resto agenda nova
     * tentativa do motor com a live nova do snapshot — o
     * player oficial foi arrancado (beta135), sem tela morta. */
    private void onMeeTubeEngineChannelFailed(String reason) {
        if (meetubePlayer == null || isFinishing() || isDestroyed())
            return;
        Tile tile = meetubeChannelTile();
        String videoId = meetubeChannelVideoId;
        recordEngineFailure(tile, videoId);
        NewsCatalog.Entry entry = newsEntryFor(tile);
        boolean botOrLogin = "bot-check".equals(reason)
                || "login-required".equals(reason);
        boolean hasHls = entry != null
                && NewsPlaybackPolicy.selectNative(entry).playable();
        if (MeeTubeChannelRoute.shouldOpenPageFallback(
                        true, hasHls, botOrLogin)
                && MeeTubeChannelRoute.isYouTubeVideoId(videoId)) {
            swapMeeTubeChannelToPage(videoId);
            return;
        }
        destroyMeeTube();
        applyLayout();
        if (entry != null && !videoId.isEmpty()) {
            tile.frame.setVisibility(View.VISIBLE);
            if (!startNativeFallbackPlayer(tile, entry)) {
                long remaining = botCheckRemainingMs();
                if ("bot-check".equals(reason) && remaining > 0) {
                    showBotWaiting(tile, entry, videoId, remaining);
                    scheduleEngineRetry(tile, entry,
                            remaining + 5_000L);
                } else if (botOrLogin
                        || "UNPLAYABLE".equals(reason)) {
                    tile.center.setText(
                            "Live indisponível para visitante · "
                                    + "nova tentativa em 10 min");
                    scheduleEngineRetry(tile, entry, 600_000L);
                } else if ("live encerrada".equals(reason)) {
                    tile.center.setText("Jornal terminou · "
                            + "buscando a próxima live…");
                    scheduleNextLive(tile, entry, videoId);
                } else {
                    tile.center.setText("Reconectando no motor…");
                    scheduleEngineRetry(tile, entry);
                }
            }
            tile.frame.requestFocus();
        } else {
            showHome();
        }
    }

    /** Troca o motor recusado pela página embutida direto na
     * live, no mesmo slot: modo canal, tile, volta e L ficam
     * como estavam; OK/Voltar/setas seguem do Mosaico
     * (MeeTubeChannelKeys). */
    private void swapMeeTubeChannelToPage(String videoId) {
        InternalYouTubePlayer old = meetubePlayer;
        if (old == null) return;
        View oldView = old.view();
        ViewGroup parent = (ViewGroup) oldView.getParent();
        int index = parent == null ? -1
                : parent.indexOfChild(oldView);
        // Beta209: GONE antes de remover o motor recusado.
        oldView.setVisibility(View.GONE);
        if (parent != null) parent.removeView(oldView);
        old.close();
        MeeTubeEmbeddedPlayer page = new MeeTubeEmbeddedPlayer(
                this, videoId, meeTubeListener());
        meetubePlayer = page;
        FrameLayout.LayoutParams slot =
                new FrameLayout.LayoutParams(-1, -1);
        if (parent != null)
            parent.addView(page.view(),
                    index < 0 ? parent.getChildCount() : index,
                    slot);
        else
            mosaicGrid.addView(page.view(), slot);
        page.start();
        if (argosPanel != null)
            applyArgosFraction(argosPanel.squeeze(),
                    argosPanel.reveal());
        bringArgosPanelToFront();
    }

    /**
     * Nova tentativa do motor depois de proteção/live
     * encerrada sem reserva nativa: relê a live do snapshot
     * (live nova entra sozinha) e sintoniza de novo na mesma
     * superfície, nascendo na cabeça da live — nada de
     * atraso. Só age se a quadra continua no mesmo canal e
     * sem player; trocar de canal cancela na prática.
     */
    private void scheduleEngineRetry(Tile tile,
                                     NewsCatalog.Entry entry) {
        scheduleEngineRetry(tile, entry, 60_000L);
    }

    private void scheduleEngineRetry(Tile tile,
                                     NewsCatalog.Entry entry,
                                     long delayMs) {
        int token = ++tile.engineRetryToken;
        backHandler.postDelayed(() -> {
            if (token != tile.engineRetryToken) return;
            if (isFinishing() || isDestroyed()
                    || meetubePlayer != null || hasPlayer(tile))
                return;
            NewsCatalog.Entry current = newsEntryFor(tile);
            if (current == null || !current.id.equals(entry.id))
                return;
            if (!isDisplayed(tile.index)
                    && tile != homePreviewTile) return;
            if (home != null && tile != homePreviewTile) return;
            if (browser != null) return;
            startPlayer(tile);
        }, delayMs);
    }

    /** Jornal terminou (beta218, Helber: CNN Brasil parava
     * e não continuava para o próximo): força a releitura
     * do snapshot ignorando a janela de frescor de 10 min e
     * só sintoniza quando ele nomear outro vídeo; enquanto
     * nomear o encerrado, reconfere a cada minuto sem
     * reperguntar o visitante nem esperar freio. O coletor
     * publica a cada ~5 min, então a troca leva no máximo
     * um ciclo dele mais esta reconferência. */
    private void scheduleNextLive(Tile tile,
                                  NewsCatalog.Entry entry,
                                  String endedVideoId) {
        tile.endedVideoId = endedVideoId == null
                ? "" : endedVideoId;
        refreshReviewedNewsLives();
        int token = ++tile.engineRetryToken;
        backHandler.postDelayed(() -> {
            if (token != tile.engineRetryToken) return;
            if (isFinishing() || isDestroyed()
                    || meetubePlayer != null || hasPlayer(tile))
                return;
            NewsCatalog.Entry current = newsEntryFor(tile);
            if (current == null || !current.id.equals(entry.id))
                return;
            if (!isDisplayed(tile.index)
                    && tile != homePreviewTile) return;
            if (home != null && tile != homePreviewTile) return;
            if (browser != null) return;
            String snapshotId = NewsPlaybackPolicy
                    .select(current, reviewedNewsLives).videoId;
            if (MeeTubeChannelRoute.nextLiveReady(
                    tile.endedVideoId, snapshotId)) {
                tile.endedVideoId = "";
                startPlayer(tile);
            } else {
                scheduleNextLive(tile, entry, tile.endedVideoId);
            }
        }, 30_000L);
    }

    private NewsCatalog.Entry newsEntryFor(Tile tile) {
        if (tile == null || tile.source == null
                || !tile.source.url.startsWith("news:"))
            return null;
        String id = tile.source.url.substring("news:".length());
        for (NewsCatalog.Entry entry : newsCatalog())
            if (entry.id.equals(id)) return entry;
        return null;
    }

    /** Open the mosaic with the composition the user left in it: the saved
     * mosaic snapshot (count, layout, channel per pane) is restored even
     * after watching something fullscreen in between. */
    private void openMosaic() {
        if (restoreMosaicSnapshot()) setMode(mosaicLayout);
        else chooseMode();
    }

    private void toastFavorite(boolean added) {
        android.widget.Toast.makeText(this, added ? "Adicionado aos favoritos"
                : "Removido dos favoritos", android.widget.Toast.LENGTH_SHORT).show();
    }

    /** Catalog with a short in-memory cache: row binding and entry lookup
     * used to re-read and re-parse the catalog file for every row. */
    private List<NewsCatalog.Entry> newsCatalog() {
        long now = System.currentTimeMillis();
        if (newsCatalogCache == null || now - newsCatalogCacheAtMs > 60_000L) {
            newsCatalogCache = Mundo2Channels.curate(
                    TvAbertaChannels.mergeSpChannels(
                            NewsCatalogRepository.cached(this)));
            newsCatalogCacheAtMs = now;
        }
        return newsCatalogCache;
    }

    private void invalidateNewsCatalog() {
        newsCatalogCache = null;
        newsCatalogCacheAtMs = 0;
    }

    /** Every favorite as a regular channel entry, IPTV and international
     * news together in the unified order, so a favorited international
     * channel shows up in Favoritos (home shelf and browser collection)
     * exactly like an IPTV favorite. News entries keep their stable
     * "news:<id>" source; the live itself is resolved on tune. */
    private List<ChannelEntry> favoriteEntries() {
        List<NewsCatalog.Entry> catalog = newsCatalog();
        List<String> available = new ArrayList<>();
        java.util.Map<String, ChannelEntry> byId = new java.util.LinkedHashMap<>();
        for (ChannelEntry entry : favorites) {
            String id = "iptv:" + channelKey(entry.source, entry.channel);
            available.add(id);
            byId.put(id, entry);
        }
        for (NewsCatalog.Entry entry : NewsFavorites.resolve(this, catalog)) {
            available.add(entry.stableKey());
            byId.put(entry.stableKey(), newsFavoriteEntry(entry));
        }
        // Keep favorited internationals visible even before the catalog is
        // cached: a placeholder with the stable id still tunes by id.
        for (String id : NewsFavorites.load(this)) {
            String key = "news:" + id;
            if (byId.containsKey(key)) continue;
            available.add(key);
            String name = id.contains(":") ? id.substring(id.indexOf(':') + 1) : id;
            String gaulesName = GaulesChannels.displayName(id);
            byId.put(key, new ChannelEntry(
                    new Source(gaulesName != null ? "YouTube"
                            : TvAbertaChannels.sourceNameFor(id,
                                    "Notícias internacionais"), key),
                    new PlaylistParser.Channel(
                            gaulesName != null ? gaulesName : name,
                            "", gaulesName != null ? KickLive.LOGO : "")));
        }
        List<ChannelEntry> entries = new ArrayList<>();
        for (String id : UnifiedFavoriteOrder.reconcile(this, available)) {
            ChannelEntry entry = byId.get(id);
            if (entry != null) entries.add(entry);
        }
        return entries;
    }

    private void chooseChannel(Tile tile, Source source) {
        showChannelBrowser(tile, source, false);
    }

    // Never replay expired YouTube IDs.
    private volatile java.util.Map<String, NewsLiveSnapshot.Live> reviewedNewsLives =
            Collections.emptyMap();
    private volatile long reviewedNewsLivesFetchedAtMs;
    private volatile long reviewedNewsLivesAttemptAtMs;
    // Last snapshot failure, kept so the user sees *why* the list is stale.
    private volatile String reviewedNewsLivesError;
    private android.app.Dialog newsListDialog;
    private List<NewsCatalog.Entry> newsListCatalog;
    // Snapshot publica a cada ~5 min (2026-12-19); fresco de
    // 30 min atrasava a troca de jornal da CNN Brasil no
    // aparelho. 10 min acompanha o ciclo sem martelar a rede.
    private static final long LIVE_SNAPSHOT_FRESH_MS = 10 * 60 * 1000L;
    private static final long LIVE_SNAPSHOT_RETRY_MS = 5 * 60 * 1000L;

    private void refreshReviewedNewsLives() {
        loader.execute(() -> {
            reviewedNewsLivesAttemptAtMs = System.currentTimeMillis();
            try {
                java.util.Map<String, NewsLiveSnapshot.Live> latest =
                        NewsLiveRepository.refresh(this, System.currentTimeMillis() / 1000L);
                reviewedNewsLives = latest;
                reviewedNewsLivesFetchedAtMs = System.currentTimeMillis();
                reviewedNewsLivesError = null;
            } catch (Exception e) {
                // Keep the last good snapshot: a stale pipeline must degrade
                // the list, not blank every YouTube channel at once. Kept ids
                // can be older than the 1h window; the player still detects
                // a finished live and reports it.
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
                if (isFinishing() || isDestroyed()) return;
                // Re-render the open news list with the fresh snapshot even
                // when it was opened from home: the dialog is an overlay on
                // home, so gating the re-render on home == null meant it
                // never happened in that flow.
                if (newsListDialog != null && newsListDialog.isShowing() && newsListCatalog != null) {
                    showInternationalNewsList(newsListCatalog);
                }
                if (browser != null) browser.refreshNewsRows();
                if (home != null && homePreviewTile != null)
                    maybeStartHomePreview(homePreviewTile);
                if (home != null || browser != null) return;
                // A fresh snapshot can unlock a restored news tile.
                resumePlayers();
            });
        });
    }

    /** Refresh the snapshot when its 1h window is about to lapse (at most
     * every 10 minutes; retry a failed fetch after 5 minutes). */
    private void refreshReviewedNewsLivesIfStale() {
        long now = System.currentTimeMillis();
        if (now - reviewedNewsLivesFetchedAtMs < LIVE_SNAPSHOT_FRESH_MS
                || now - reviewedNewsLivesAttemptAtMs < LIVE_SNAPSHOT_RETRY_MS) return;
        refreshReviewedNewsLives();
    }

    private void showInternationalNews() {
        refreshReviewedNewsLives();
        List<NewsCatalog.Entry> cached = newsCatalog();
        if (!cached.isEmpty()) {
            showInternationalNewsList(cached);
            // Refresh for the next visit, without interrupting the current dialog.
            loader.execute(() -> {
                try { NewsCatalogRepository.refresh(this); invalidateNewsCatalog(); }
                catch (Exception ignored) { /* Last valid cache remains available. */ }
            });
            return;
        }
        loader.execute(() -> {
            try {
                List<NewsCatalog.Entry> fresh = NewsCatalogRepository.refresh(this);
                invalidateNewsCatalog();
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

    private void showInternationalNewsList(List<NewsCatalog.Entry> input) {
        List<NewsCatalog.Entry> catalog = new ArrayList<>(input);
        // TV Aberta não mistura: fora de Internacionais (e das
        // listas por país), só na lista dela e nos Favoritos.
        catalog.removeIf(entry -> GaulesChannels.isGaulesId(entry.id)
                || entry.mundo2
                || TvAbertaChannels.isTvAbertaId(entry.id));
        if (catalog.isEmpty()) {
            message("Notícias internacionais", "Ainda não há emissoras disponíveis no catálogo.");
            return;
        }
        if (newsListDialog != null && newsListDialog.isShowing()) newsListDialog.dismiss();
        newsListCatalog = catalog;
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
                    + (decision.kind == NewsPlaybackPolicy.Kind.YOUTUBE && !reviewedVideo.isEmpty()
                            ? " · Live oficial no YouTube"
                            : decision.officialPage()
                                    ? " · " + decision.pageStatus()
                            : decision.playable() ? " · HLS/DASH cadastrado"
                            : decision.kind == NewsPlaybackPolicy.Kind.YOUTUBE_PENDING
                                    ? " · YouTube: aguardando live verificada"
                                    : " · Aguardando fonte"));
        }
        newsListDialog = showMenu("Notícias internacionais",
                reviewedNewsLivesError == null
                        ? "Lives oficiais verificadas e transmissões autorizadas."
                        : "Lives oficiais verificadas e transmissões autorizadas. "
                        + "Lista desatualizada: " + reviewedNewsLivesError,
                labels, ordered, index -> {
                    NewsCatalog.Entry selected = ordered.get(index);
                    boolean saved = NewsFavorites.contains(this, selected.id);
                    List<String> options = new ArrayList<>();
                    // "Assistir" is always offered; tune time enforces the gate.
                    options.add("Assistir no mosaico");
                    if (home == null && visibleTiles > 1)
                        options.add("Escolher quadro do mosaico");
                    options.add(saved ? "Remover dos favoritos" : "Adicionar aos favoritos");
                    if (saved && favoriteEntries().size() > 1) options.add("Editar ordem dos favoritos");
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
                                || "Remover dos favoritos".equals(choice)) {
                            NewsFavorites.set(this, selected.id, !saved);
                            toastFavorite(!saved);
                        }
                        else if ("Editar ordem dos favoritos".equals(choice)) {
                            editFavorites();
                            return;
                        }
                        showInternationalNewsList(catalog);
                    });
                });
        newsListDialog.setOnDismissListener(dismissed -> {
            if (newsListDialog == dismissed) {
                newsListDialog = null;
                newsListCatalog = null;
            }
        });
    }

    /** The catalog entry behind a news ChannelEntry, or null for IPTV entries.
     * News entries carry a transient source whose url is "news:" + catalog id. */
    private NewsCatalog.Entry newsEntryFor(ChannelEntry entry) {
        if (entry == null || !entry.source.url.startsWith("news:")) return null;
        String id = entry.source.url.substring("news:".length());
        for (NewsCatalog.Entry candidate : newsCatalog()) {
            if (candidate.id.equals(id)) return candidate;
        }
        return null;
    }

    /** Live status text for one international news channel. */
    private String newsStatusText(NewsCatalog.Entry news) {
        NewsPlaybackPolicy.Decision decision = NewsPlaybackPolicy.select(news, reviewedNewsLives);
        if (decision.embedded()) return "Live oficial · " + embeddedProvider(decision.videoId);
        if (decision.officialPage()) return decision.pageStatus();
        if (decision.playable()) return "HLS/DASH cadastrado";
        if (decision.kind == NewsPlaybackPolicy.Kind.YOUTUBE_PENDING) return "YouTube: aguardando live verificada";
        return "Aguardando fonte";
    }

    /** Detail line for a channel row: live status for news, source name for IPTV. */
    private String newsRowDetail(ChannelEntry entry) {
        if (!entry.source.url.startsWith("news:")) return entry.source.name;
        NewsCatalog.Entry news = newsEntryFor(entry);
        String sourceName = TvAbertaChannels.sourceNameFor(
                entry.source.url.substring("news:".length()),
                entry.source.name);
        if (news == null) return sourceName;
        return sourceName + "  ·  " + newsStatusText(news);
    }

    private void chooseFavorites(Tile tile) {
        List<NewsCatalog.Entry> cachedCatalog = newsCatalog();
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
        int editOffset = favoriteEntries().size() > 1 ? 2 : 0;
        if (editOffset > 0) {
            labels.add("Organizar por país");
            labels.add("Editar ordem dos favoritos");
        }
        for (String id : ordered) {
            ChannelEntry channel = iptv.get(id);
            NewsCatalog.Entry entry = international.get(id);
            if (channel != null) labels.add("IPTV · " + channelLabel(channel.source, channel.channel));
            else if (entry != null) {
                ChannelEntry item = newsFavoriteEntry(entry);
                labels.add(item.source.name + " · "
                        + channelLabel(item.source, item.channel)
                        + (isOfficialPage(entry) ? " · "
                                + NewsPlaybackPolicy.select(entry, reviewedNewsLives).pageStatus() : ""));
            }
        }
        int orphanCount = newsOrphans.size() + orphanFavoriteRaw.size();
        boolean catalogEmpty = cachedCatalog.isEmpty();
        if (orphanCount > 0) labels.add("Favoritos indisponíveis (" + orphanCount + ")");
        else if (catalogEmpty && hasNewsFavorites) labels.add("Atualizar catálogo de notícias");
        showMenu("Favoritos", "OK abre o canal. Segure OK para ver opções.", labels, Collections.emptyList(), selected -> {
            if (selected < editOffset) {
                if (selected == 0) {
                    organizeFavoritesByCountry();
                    chooseFavorites(tile);
                } else editFavorites(() -> chooseFavorites(tile));
                return;
            }
            selected -= editOffset;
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
            }
        }, (dialog, position) -> {
            int index = position - editOffset;
            if (index < 0 || index >= ordered.size()) return;
            String id = ordered.get(index);
            ChannelEntry entry = iptv.get(id);
            if (entry == null) entry = newsFavoriteEntry(international.get(id));
            showChannelOptions(entry, () -> {
                dialog.dismiss();
                chooseFavorites(tile);
            });
        });
    }

    private ChannelEntry newsFavoriteEntry(NewsCatalog.Entry entry) {
        boolean gaules = GaulesChannels.isGaulesId(entry.id);
        return new ChannelEntry(
                new Source(gaules ? "YouTube"
                        : TvAbertaChannels.isTvAbertaId(entry.id)
                                ? TvAbertaChannels.LIST_NAME
                        : entry.mundo2 ? "Mundo 2"
                        : "Notícias internacionais", entry.stableKey()),
                new PlaylistParser.Channel(
                        GaulesChannels.displayName(entry), "",
                        gaules ? KickLive.LOGO : entry.logo,
                        entry.country));
    }

    /** Tune a favorite from the unified menu (mosaic: pick the pane). */
    private void tuneFavoriteFromMenu(Tile tile, ChannelEntry channel, NewsCatalog.Entry news) {
        // Player oficial entra na quadra escolhida, como
        // qualquer canal (2026-12-25).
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
        else if (news != null) tuneInternationalNews(tile, news, true);
    }

    /** Explain favorites that no longer resolve, without deleting them. */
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
        tuneInternationalNews(tile, entry, false, null);
    }

    private void tuneInternationalNews(Tile tile, NewsCatalog.Entry entry, boolean fromFavorites) {
        tuneInternationalNews(tile, entry, fromFavorites, null);
    }

    /** Tune an international channel like a regular channel. A reusable
     * player (the browser preview, already loading this live) is adopted
     * instead of destroyed and recreated, so opening the channel does not
     * restart the YouTube player from zero. */
    private void tuneInternationalNews(Tile tile, NewsCatalog.Entry entry, boolean fromFavorites,
                                       YouTubeTilePlayer reusable) {
        refreshReviewedNewsLivesIfStale();
        NewsPlaybackPolicy.Decision decision =
                NewsPlaybackPolicy.select(entry, reviewedNewsLives);
        if (!decision.playable()) {
            if (reusable != null) reusable.close();
            if (pendingBrowserPage != null) {
                pendingBrowserPage.close();
                pendingBrowserPage = null;
                pendingBrowserPageVideoId = "";
            }
            message(entry.name, "Ainda não há transmissão oficial validada e compatível para esta emissora.");
            return;
        }
        // Idem tune(): só depois de confirmar que o canal novo é
        // jogável — canal indisponível não derruba o canal tocando.
        if (meetubePlayer != null && meetubeChannelMode) {
            destroyMeeTube();
            applyLayout();
        }
        // A transient source lets Media3 handle approved HLS/DASH here.
        boolean gaules = GaulesChannels.isGaulesId(entry.id);
        Source transientSource = new Source(gaules ? "YouTube"
                : TvAbertaChannels.isTvAbertaId(entry.id)
                        ? TvAbertaChannels.LIST_NAME
                : entry.mundo2 ? "Mundo 2" : "Notícias internacionais", entry.stableKey());
        PlaylistParser.Channel channel = new PlaylistParser.Channel(
                GaulesChannels.displayName(entry), decision.url,
                gaules ? KickLive.LOGO : entry.logo, entry.country);
        transientSource.channels = Collections.singletonList(channel);
        boolean fromHome = home != null;
        // Player oficial sintoniza na quadra do mosaico sem
        // expandir nem derrubar as irmãs (2026-12-25).
        if (fromHome) {
            visibleTiles = 1;
            mosaicLayout = MosaicLayout.FULL;
            // Canal sintonizado da home promove a prévia MeeTube.
            preserveHomeMeeTubePreview =
                    homeMeeTubePreview != null
                            && homeMeeTubePreviewTile == tile.index;
            leaveHome();
            // The borrowed home preview must not keep playing muted
            // behind the fullscreen channel.
            for (Tile other : tiles) if (other != tile) releasePlayer(other);
        }
        tile.source = transientSource;
        tile.channel = channel;
        tile.browsingFavorites = fromFavorites;
        tile.countryOrder = Collections.emptyList();
        // The newly selected news pane owns audio.
        audioSlot = tile.index;
        applyLayout();
        if (pendingBrowserPage != null
                && decision.embedded()
                && decision.videoId.equals(
                        pendingBrowserPageVideoId)) {
            // Prévia de Canais já tocando vira tela cheia no
            // mesmo player/live (beta140), sem recriar a página.
            if (reusable != null) reusable.close();
            openMeeTubeEmbedded(decision.videoId, tile.index,
                    visibleTiles > 1, true);
        } else if (pendingBrowserPage != null
                && !(decision.embedded()
                        && decision.videoId.equals(
                                pendingBrowserPageVideoId))) {
            // Beta209: previa de Canais nao adotada fecha ja --
            // pagina pendente viva era residuo que so fechava
            // numa abertura futura do MeeTube.
            pendingBrowserPage.close();
            pendingBrowserPage = null;
            pendingBrowserPageVideoId = "";
            if (reusable != null) reusable.close();
            startPlayer(tile);
        } else if (reusable != null && !reusable.failed()
                && decision.embedded()
                && MeeTubeChannelRoute.officialEmbedAllowed(
                        decision.videoId)
                && !meetubeRouteFor(tile, decision.videoId, decision.embedded())
                && !MeeTubeChannelRoute.shouldRouteTile(
                        decision.videoId, decision.embedded())
                && decision.videoId.equals(reusable.videoId())) {
            if (pendingBrowserPage != null) {
                pendingBrowserPage.close();
                pendingBrowserPage = null;
                pendingBrowserPageVideoId = "";
            }
            releasePlayer(tile);
            tile.youtubePlayer = reusable;
            tile.streamInfo = embeddedProvider(decision.videoId);
            reusable.transferTo(tile.videoArea, tile.center::setText,
                    youtubeListener(tile, entry, decision.videoId));
            setTileAudio(tile);
        } else {
            if (reusable != null) reusable.close();
            if (pendingBrowserPage != null) {
                // Beta209: idem -- nao adotada, fecha agora.
                pendingBrowserPage.close();
                pendingBrowserPage = null;
                pendingBrowserPageVideoId = "";
            }
            startPlayer(tile);
        }
        if (preserveHomeMeeTubePreview) {
            preserveHomeMeeTubePreview = false;
            destroyHomeMeeTubePreview();
        }
        tile.frame.requestFocus();
        // Internationals are regular channels: they join Recentes too. The
        // stable id is stored, never an expiring manifest URL.
        ChannelEntry recentEntry = new ChannelEntry(transientSource,
                new PlaylistParser.Channel(
                        GaulesChannels.displayName(entry), "",
                        gaules ? KickLive.LOGO : entry.logo,
                        entry.country));
        recent.removeIf(item -> item.source.url.equals(transientSource.url));
        recent.add(0, recentEntry);
        if (recent.size() > RECENT_LIMIT) recent.remove(recent.size() - 1);
        saveEntries("recent", recent);
        saveTiles();
    }

    /** Mirror a unified order move into the underlying collections. */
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

    private void showUnifiedFavoriteOrder(List<String> ordered, List<String> names, Runnable done) {
        if (ordered.size() < 2) {
            done.run();
            return;
        }
        LinearLayout panel = panels.surface();
        panels.heading(panel, "Editar ordem dos favoritos", null);
        TextView hint = panels.text("OK seleciona um canal. Voltar fecha a edição.", 14, MUTED, false);
        addField(panel, hint);
        ListView list = menuList();
        List<String> ids = new ArrayList<>(ordered);
        List<String> labels = new ArrayList<>(names);
        Dialog dialog = panels.dialog(panel);
        addField(panel, panels.button("Organizar por país", () -> {
            organizeFavoritesByCountry();
            dialog.dismiss();
        }));
        class FavoriteOrderAdapter extends ArrayAdapter<String> {
            int from = -1;
            int moving = -1;

            FavoriteOrderAdapter() {
                super(MainActivity.this, android.R.layout.simple_list_item_1, labels);
            }

            @Override public View getView(int position, View recycled, ViewGroup parent) {
                LinearLayout row;
                if (recycled == null) {
                    row = new LinearLayout(MainActivity.this);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setMinimumHeight(dp(47));
                    row.setPadding(dp(12), 0, dp(12), 0);
                    row.addView(new PremiumIcons.Animated(MainActivity.this,
                                    PremiumIcons.Kind.EDIT_ORDER),
                            new LinearLayout.LayoutParams(dp(20), dp(20)));
                    TextView label = panels.text("", 16, WHITE, true);
                    label.setSingleLine();
                    label.setEllipsize(TextUtils.TruncateAt.END);
                    LinearLayout.LayoutParams labelSize =
                            new LinearLayout.LayoutParams(0, -2, 1);
                    labelSize.setMarginStart(dp(10));
                    row.addView(label, labelSize);
                } else {
                    row = (LinearLayout) recycled;
                }
                boolean picked = position == moving;
                ((PremiumIcons.Animated) row.getChildAt(0)).setLooping(false);
                TextView label = (TextView) row.getChildAt(1);
                label.setText((position + 1) + ".  " + getItem(position));
                label.setTextColor(picked ? ACCENT : WHITE);
                row.setContentDescription(picked
                        ? "Selecionado para mover. " + label.getText()
                        : label.getText());
                row.setBackground(picked ? panels.glass(DesignSystem.SURFACE_FOCUSED, DesignSystem.SURFACE_RAISED, DesignSystem.RADIUS_SMALL, ACCENT, 2) : null);
                return row;
            }

            void select(int position) {
                if (moving < 0) {
                    from = moving = position;
                    hint.setText("↑ ↓ Movem o canal. OK confirma. Voltar cancela o movimento.");
                    notifyDataSetChanged();
                } else {
                    if (from != moving) {
                        UnifiedFavoriteOrder.move(MainActivity.this, ids, from, moving);
                        ids.add(moving, ids.remove(from));
                        applyUnifiedOrderToCollections(ids);
                    }
                    finishMove(moving);
                }
            }

            void finishMove(int focus) {
                from = moving = -1;
                hint.setText("OK seleciona um canal. Voltar fecha a edição.");
                notifyDataSetChanged();
                list.setSelection(focus);
            }

            void shift(int direction) {
                int next = moving + direction;
                if (next < 0 || next >= labels.size()) return;
                Collections.swap(labels, moving, next);
                moving = next;
                notifyDataSetChanged();
                list.setSelection(moving);
            }

            void cancelMove() {
                int original = from;
                labels.add(original, labels.remove(moving));
                finishMove(original);
            }
        }
        FavoriteOrderAdapter adapter = new FavoriteOrderAdapter();
        list.setAdapter(adapter);
        list.setOnItemClickListener((parent, row, position, id) -> adapter.select(position));
        list.setOnKeyListener((view, key, event) -> {
            if (adapter.moving < 0) return false;
            if (key != KeyEvent.KEYCODE_DPAD_UP && key != KeyEvent.KEYCODE_DPAD_DOWN) return false;
            if (event.getAction() == KeyEvent.ACTION_DOWN) {
                adapter.shift(key == KeyEvent.KEYCODE_DPAD_UP ? -1 : 1);
            }
            return true;
        });
        dialog.setOnKeyListener((window, key, event) -> {
            if (key != KeyEvent.KEYCODE_BACK || adapter.moving < 0) return false;
            if (event.getAction() == KeyEvent.ACTION_UP) adapter.cancelMove();
            return true;
        });
        dialog.setOnDismissListener(window -> done.run());
        LinearLayout.LayoutParams area = new LinearLayout.LayoutParams(-1,
                dp(Math.min(names.size() * 49 + 6, 340)));
        area.topMargin = dp(10);
        panel.addView(list, area);
        panels.show(dialog, 560, -2, Gravity.CENTER);
        list.requestFocus();
        list.setSelection(0);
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
        String key = channelCustomizationKey(source, channel);
        String name = storage.getString("channelName:" + key, channel.name);
        String country = channelCountry(source, channel, false);
        return country.isEmpty() || name.endsWith(" · " + country) ? name : name + " · " + country;
    }

    private String channelCountry(Source source, PlaylistParser.Channel channel, boolean consultList) {
        String country = storage.getString("channelCountry:" + channelCustomizationKey(source, channel), "").trim();
        String code = PlaylistParser.countryCode(country);
        if (country.isEmpty()) {
            code = channel.country;
            if (code.isEmpty() && source.url.startsWith("news:") && source.url.length() > 7
                    && source.url.charAt(7) == ':') {
                code = PlaylistParser.countryCode(source.url.substring(5, 7));
            }
            if (code.isEmpty() && consultList && source.channels != null) {
                for (PlaylistParser.Channel listed : source.channels) {
                    if (listed.url.equals(channel.url) && !listed.country.isEmpty()) {
                        code = listed.country;
                        break;
                    }
                }
            }
        }
        return code.isEmpty() ? country : new Locale("", code).getDisplayCountry(Locale.forLanguageTag("pt-BR"));
    }

    private String channelCustomizationKey(Source source, PlaylistParser.Channel channel) {
        return source.url.startsWith("news:") ? source.url : channelKey(source, channel);
    }

    private void showChannelOptions(ChannelEntry entry, Runnable refresh) {
        String sourceId = entry.source.url;
        String newsId = sourceId.startsWith("news:") ? sourceId.substring(5) : null;
        boolean saved = newsId != null ? NewsFavorites.contains(this, newsId)
                : favoriteIndex(entry.source, entry.channel) >= 0;
        showMenu(channelLabel(entry.source, entry.channel), null, java.util.Arrays.asList(
                "Editar nome e país", saved ? "Remover dos favoritos" : "Adicionar aos favoritos"), action -> {
            if (action == 0) {
                editChannel(entry, refresh);
                return;
            }
            if (newsId != null) {
                NewsFavorites.set(this, newsId, !saved);
                toastFavorite(!saved);
            } else toggleFavorite(entry);
            refresh.run();
        });
    }

    private void editChannel(ChannelEntry entry, Runnable refresh) {
        String key = channelCustomizationKey(entry.source, entry.channel);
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
        // Beta209: sintonia comum nunca adota a previa pendente.
        closePendingBrowserPage();
        dismissChannelBanner();
        // Sintonizar outro canal (canais rápidos/favoritos) com a
        // rota do canal aberta fecha o MeeTube antes.
        if (meetubePlayer != null && meetubeChannelMode) {
            destroyMeeTube();
            applyLayout();
        }
        boolean fromHome = home != null;
        if (fromHome) {
            visibleTiles = 1;
            mosaicLayout = MosaicLayout.FULL;
            leaveHome();
            for (Tile other : tiles) if (other != tile) releasePlayer(other);
        }
        boolean firstChannel = tile.index == 0 && tile.channel == null && visibleTiles == 1;
        tile.source = entry.source;
        tile.channel = entry.channel;
        tile.browsingFavorites = fromFavorites;
        tile.countryOrder = Collections.emptyList();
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

    private void showChannelBanner(Tile tile) {
        dismissChannelBanner();
        String detail = tile.source.name;
        if (isMosaic()) detail += "  ·  Quadro " + (tile.index + 1);
        bannerTile = tile;
        channelBanner = new PlayerControls(this, panels, channelBadge(tile.channel),
                channelLabel(tile.source, tile.channel), detail, Collections.emptyList(),
                () -> {
                    screen.removeView(channelBanner);
                    channelBanner = null;
                    bannerTile = null;
                });
        // Top-left, only while switching channels: the Argos alert tarja
        // lives at the bottom, and the banner must not hide behind it.
        screen.addView(channelBanner, new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.START));
        channelBanner.setStreamInfo(streamInfoFor(tile));
        channelBanner.open();
    }

    private String streamInfoFor(Tile tile) {
        if ("YouTube".equals(tile.source.name) && tile.youtubePlayer != null) {
            return tile.streamInfo.startsWith("YouTube · ") ? tile.streamInfo.substring(10) : "";
        }
        return tile.streamInfo;
    }

    @OptIn(markerClass = UnstableApi.class)
    private void chooseVideoQuality(Tile tile) {
        if (tile.youtubePlayer != null) {
            // Só o embed Dailymotion chega aqui (beta135).
            if (tile.youtubePlayer.focusControls()) {
                youtubeControlsTile = tile;
                android.widget.Toast.makeText(this,
                        "Use os controles do player. Voltar retorna ao controle do Mosaico.",
                        android.widget.Toast.LENGTH_LONG).show();
            } else {
                message("Qualidade", "Abra os controles quando a transmissão começar.");
            }
            return;
        }
        ExoPlayer player = tile.player;
        if (player == null) return;
        List<String> labels = new ArrayList<>();
        List<TrackSelectionOverride> choices = new ArrayList<>();
        labels.add("Automática");
        choices.add(null);
        for (Tracks.Group group : player.getCurrentTracks().getGroups()) {
            if (group.getType() != C.TRACK_TYPE_VIDEO) continue;
            for (int index = 0; index < group.length; index++) {
                Format format = group.getTrackFormat(index);
                if (!group.isTrackSupported(index) || format.height <= 0) continue;
                String name = format.width + " × " + format.height + " · "
                        + StreamInfo.codecName(format.sampleMimeType);
                if (labels.contains(name)) continue;
                labels.add(name);
                choices.add(new TrackSelectionOverride(group.getMediaTrackGroup(),
                        Collections.singletonList(index)));
            }
        }
        if (choices.size() < 2) {
            message("Qualidade", "O sinal ainda não informou as resoluções disponíveis.");
            return;
        }
        showMenu("Qualidade", channelLabel(tile.source, tile.channel), labels, picked -> {
            if (tile.player != player) return;
            androidx.media3.common.TrackSelectionParameters.Builder settings =
                    player.getTrackSelectionParameters().buildUpon().clearOverridesOfType(C.TRACK_TYPE_VIDEO);
            if (choices.get(picked) != null) settings.setOverrideForType(choices.get(picked));
            player.setTrackSelectionParameters(settings.build());
        });
    }

    private void refreshStreamInfo(Tile tile) {
        if (channelBanner != null && bannerTile == tile)
            channelBanner.setStreamInfo(streamInfoFor(tile));
        if (playerControls != null && controlsTile == tile)
            playerControls.setStreamInfo(streamInfoFor(tile));
    }

    @OptIn(markerClass = UnstableApi.class)
    private int audioTrackCount(Tile tile) {
        if (tile.player == null || tile.youtubePlayer != null) return 0;
        int count = 0;
        for (Tracks.Group group : tile.player.getCurrentTracks().getGroups())
            if (group.getType() == C.TRACK_TYPE_AUDIO) count += group.length;
        return count;
    }

    /** Manual audio track choice: language, codec and channels per
     * track, unsupported ones marked instead of silently muting the
     * channel. The mosaic audio invariant is reapplied afterwards,
     * so choosing a track never makes a muted tile audible. */
    @OptIn(markerClass = UnstableApi.class)
    private void chooseAudioTrack(Tile tile) {
        if (tile.player == null) return;
        List<Tracks.Group> groups = new ArrayList<>();
        List<Integer> indices = new ArrayList<>();
        List<String> items = new ArrayList<>();
        for (Tracks.Group group : tile.player.getCurrentTracks().getGroups()) {
            if (group.getType() != C.TRACK_TYPE_AUDIO) continue;
            for (int i = 0; i < group.length; i++) {
                Format format = group.getTrackFormat(i);
                String label = StreamInfo.codecName(format.sampleMimeType);
                String channels = StreamInfo.channelsLabel(format.channelCount);
                if (!channels.isEmpty()) label += " " + channels;
                String language = StreamInfo.languageLabel(format.language);
                if (!language.isEmpty()) label = language + " · " + label;
                if (format.label != null && !format.label.isEmpty())
                    label += " · " + format.label;
                if (!group.isTrackSupported(i)) label += " (sem suporte nesta TV)";
                items.add((group.isTrackSelected(i) ? "● " : "○ ") + label);
                groups.add(group);
                indices.add(i);
            }
        }
        if (items.isEmpty()) return;
        showMenu("Áudio", channelLabel(tile.source, tile.channel), items, picked -> {
            Tracks.Group group = groups.get(picked);
            int index = indices.get(picked);
            if (!group.isTrackSupported(index)) {
                message("Áudio", "Esta faixa não tem suporte nesta TV.");
                return;
            }
            if (tile.player == null) return;
            tile.player.setTrackSelectionParameters(
                    tile.player.getTrackSelectionParameters().buildUpon()
                            .setOverrideForType(new TrackSelectionOverride(
                                    group.getMediaTrackGroup(),
                                    Collections.singletonList(index)))
                            .build());
            setTileAudio(tile);
        });
    }

    private void dismissChannelBanner() {
        if (channelBanner != null) channelBanner.close(false);
    }

    /** Channel up/down for every channel the same way: left/right (and
     * CH+/CH-) move to the previous/next channel of the list the tile is
     * browsing — unified favorites, the international catalog, or the IPTV
     * list — and the banner shows the new channel. */
    private static boolean matchesPlayback(ChannelEntry entry, Source source, PlaylistParser.Channel channel) {
        return source != null && channel != null && entry.source.url.equals(source.url)
                && (source.url.startsWith("news:") || entry.channel.url.equals(channel.url));
    }

    private void changeCountryChannel(Tile tile, int step) {
        List<ChannelEntry> order = tile.countryOrder;
        int index = 0;
        while (index < order.size() && !matchesPlayback(order.get(index), tile.source, tile.channel)) index++;
        if (index == order.size()) return;
        for (int distance = 1; distance < order.size(); distance++) {
            ChannelEntry entry = order.get(Math.floorMod(index + step * distance, order.size()));
            if (matchesPlayback(entry, tile.source, tile.channel)) continue;
            if (entry.source.url.startsWith("news:")) {
                NewsCatalog.Entry news = newsEntryFor(entry);
                if (news == null || !NewsPlaybackPolicy.select(news, reviewedNewsLives).playable()) continue;
                tuneInternationalNews(tile, news, false);
            } else {
                tune(tile, entry, false);
            }
            tile.countryOrder = order;
            showChannelBanner(tile);
            return;
        }
    }

    private void changeChannel(Tile tile, int step) {
        if (tile.channel == null) return;
        if (tile.source == kickDirectory
                || (tile.source.url.startsWith("news:")
                        && GaulesChannels.isGaulesId(
                                tile.source.url.substring(5)))) {
            // Ciclo dos 3 Gaules: Kick -> Gaules YouTube ->
            // Gaules 1 YouTube, na direção da seta e com volta
            // completa. YouTube sem live jogável no snapshot é
            // pulado (como favoritos/país); se nenhum outro
            // estiver jogável, fica onde está.
            refreshReviewedNewsLivesIfStale();
            List<ChannelEntry> order = gaulesChannels();
            int index = -1;
            for (int i = 0; i < order.size(); i++) {
                if (matchesPlayback(order.get(i),
                        tile.source, tile.channel)) {
                    index = i;
                    break;
                }
            }
            if (index < 0) return;
            int next = index;
            for (int distance = 1; distance < order.size();
                    distance++) {
                next = GaulesChannels.nextIndex(
                        next, step, order.size());
                if (next < 0) return;
                ChannelEntry entry = order.get(next);
                NewsCatalog.Entry news = newsEntryFor(entry);
                if (news != null && !NewsPlaybackPolicy.select(
                        news, reviewedNewsLives).playable()) {
                    continue;
                }
                if (news == null) tune(tile, entry, false);
                else tuneInternationalNews(tile, news, false);
                showChannelBanner(tile);
                return;
            }
            return;
        }
        if (!tile.countryOrder.isEmpty()) {
            changeCountryChannel(tile, step);
            return;
        }
        if (tile.browsingFavorites) {
            List<ChannelEntry> entries = favoriteEntries();
            if (entries.size() == 1) return;
            if (entries.size() > 1) {
                int index = -1;
                for (int i = 0; i < entries.size(); i++) {
                    ChannelEntry candidate = entries.get(i);
                    boolean same = candidate.source.url.startsWith("news:")
                            ? candidate.source.url.equals(tile.source.url)
                            : candidate.matches(tile.source, tile.channel);
                    if (same) { index = i; break; }
                }
                for (int tries = 0; tries < entries.size(); tries++) {
                    int next = index < 0
                            ? (step > 0 ? tries % entries.size()
                                    : entries.size() - 1 - (tries % entries.size()))
                            : Math.floorMod(index + step * (tries + 1), entries.size());
                    ChannelEntry entry = entries.get(next);
                    if (entry.source.url.equals(tile.source.url)
                            && entry.channel.url.equals(tile.channel.url)) continue;
                    NewsCatalog.Entry news = newsEntryFor(entry);
                    if (news != null) {
                        if (!NewsPlaybackPolicy.select(news, reviewedNewsLives).playable()) continue;
                        tuneInternationalNews(tile, news, true);
                    } else {
                        tune(tile, entry, true);
                    }
                    showChannelBanner(tile);
                    return;
                }
                return;
            }
        }
        if (tile.source.url.startsWith("news:")) {
            List<NewsCatalog.Entry> catalog = newsCatalog();
            if (catalog.size() <= 1) return;
            String currentId = tile.source.url.substring("news:".length());
            NewsCatalog.Entry currentEntry = newsEntryFor(
                    new ChannelEntry(tile.source, tile.channel));
            boolean currentMundo2 = currentEntry != null && currentEntry.mundo2;
            boolean currentTvAberta = TvAbertaChannels.isTvAbertaId(currentId);
            if (currentTvAberta) {
                // TV Aberta não mistura: seta fica na lista dela,
                // na ordem da TV aberta, pulando sem rota jogável.
                refreshReviewedNewsLivesIfStale();
                java.util.Map<String, NewsCatalog.Entry> byId =
                        new java.util.HashMap<>();
                for (NewsCatalog.Entry e : catalog) byId.put(e.id, e);
                int at = TvAbertaChannels.orderOf(currentId);
                for (int tries = 1; tries <= TvAbertaChannels.IDS.size(); tries++) {
                    String nextId = TvAbertaChannels.IDS.get(Math.floorMod(
                            at + step * tries, TvAbertaChannels.IDS.size()));
                    NewsCatalog.Entry next = byId.get(nextId);
                    if (next == null || nextId.equals(currentId)) continue;
                    if (!NewsPlaybackPolicy.select(next, reviewedNewsLives).playable()) continue;
                    tuneInternationalNews(tile, next, false);
                    showChannelBanner(tile);
                    return;
                }
                return;
            }
            int index = -1;
            for (int i = 0; i < catalog.size(); i++)
                if (catalog.get(i).id.equals(currentId)) { index = i; break; }
            refreshReviewedNewsLivesIfStale();
            for (int tries = 1; tries <= catalog.size(); tries++) {
                NewsCatalog.Entry next = catalog.get(
                        Math.floorMod((index < 0 ? 0 : index) + step * tries, catalog.size()));
                if (next.id.equals(currentId) || GaulesChannels.isGaulesId(next.id)) continue;
                // Mundo 2 não mistura: seta lateral fica na
                // mesma lista (Mundo 2 só com Mundo 2, o resto
                // sem Mundo 2); favoritos têm o ciclo próprio.
                if (next.mundo2 != currentMundo2) continue;
                if (TvAbertaChannels.isTvAbertaId(next.id)) continue;
                if (!NewsPlaybackPolicy.select(next, reviewedNewsLives).playable()) continue;
                tuneInternationalNews(tile, next, false);
                showChannelBanner(tile);
                return;
            }
            return;
        }
        if (tile.source.channels == null) {
            loadSource(tile.source, () -> changeChannel(tile, step));
            return;
        }
        List<PlaylistParser.Channel> channels = tile.source.channels;
        if (channels.isEmpty()) return;
        int index = 0;
        while (index < channels.size() && !channels.get(index).url.equals(tile.channel.url)) index++;
        int next = index == channels.size() ? (step > 0 ? 0 : channels.size() - 1)
                : Math.floorMod(index + step, channels.size());
        if (next != index) {
            tune(tile, new ChannelEntry(tile.source, channels.get(next)), false);
            showChannelBanner(tile);
        }
    }

    /** Bring the floating mosaic chrome back and restart its idle
     * countdown. Called on every key press while the mosaic is up. */
    private void showMosaicChrome() {
        if (meetubePlayer != null) return;
        if (home != null || root.getVisibility() != View.VISIBLE) return;
        // Tecla é a única coisa que desfaz o auto-sumir; se a
        // tecla ainda vai entrar no mosaico, o applyLayout
        // seguinte já mostra a legenda.
        mosaicHintAutoHidden = false;
        if (!isMosaic()) return;
        // Só a dica inferior volta; o topo do mosaico fica sem logo/botões.
        hint.animate().cancel();
        if (hint.getVisibility() != View.VISIBLE) {
            hint.setAlpha(0f);
            hint.setVisibility(View.VISIBLE);
            hint.animate().alpha(1f)
                    .setDuration(MosaicHintChrome.FADE_MS)
                    .start();
        } else {
            hint.setAlpha(1f);
        }
        chromeHandler.removeCallbacks(hideMosaicChrome);
        chromeHandler.postDelayed(hideMosaicChrome,
                MosaicHintChrome.VISIBLE_MS);
    }

    // ARGOS: assistindo é fullscreen, mosaico com canal ou MeeTube
    // E a Activity em primeiro plano (beta211: outro app na frente
    // = nao assistindo, mesmo com canal em tela cheia ou fila
    // hospedada -- heartbeat 0, SHOW volta not_watching e o Argos
    // desenha o overlay dele sobre o app aberto). Com um L já
    // aceito em primeiro plano, navegar para home/Canais não o
    // dispensa: o painel continua hospedado aqui e os próximos da
    // fila entram na vez deles. Sem fila hospedada, home/Canais
    // respondem not_watching e o Argos desenha o overlay dele
    // (anti-dupla-tarja). Decisao pura em ArgosWatchingGate.
    @Override public boolean argosWatching() {
        boolean mosaic = isMosaic();
        boolean anyVisibleTileChannel = false;
        if (mosaic) {
            for (int index = 0; index < visibleTiles; index++) {
                if (tiles[index] != null
                        && tiles[index].channel != null) {
                    anyVisibleTileChannel = true;
                    break;
                }
            }
        }
        Tile fullscreen = tiles[fullscreenIndex()];
        return ArgosWatchingGate.watching(
                argosForeground,
                argosQueue.current() != null
                        || argosQueue.waitingCount() > 0,
                home != null || browser != null,
                root != null
                        && root.getVisibility() == View.VISIBLE,
                meetubePlayer != null,
                mosaic,
                anyVisibleTileChannel,
                fullscreen != null && fullscreen.channel != null);
    }

    @Override public void argosShow(ArgosProtocol.Event event, Messenger replyTo) {
        if (!argosWatching()) {
            ArgosEventSinkService.sendDone(replyTo, event.eventId,
                    ArgosProtocol.REASON_NOT_WATCHING);
            return;
        }
        // Fila serial do host: com aviso na tela, este espera a
        // vez (FIFO, sem teto, crítico inclusive) e só exibe
        // quando o atual terminar o tempo inteiro dele — nada
        // substitui em silêncio, nenhum "replaced" por
        // ocupação. O ACK_RECEIVED já saiu no serviço e
        // significa aceito/enfileirado; SHOWING/DONE deste
        // aviso só vêm na exibição/fim dele. Duplicata exata do
        // atual/enfileirado não entra de novo: os acks do
        // original valem por ela.
        // Update silencioso de contexto: SHOW do mesmo eventId
        // só com população/cidades/percepção melhores atualiza
        // a lateral no lugar — sem reentrada, sem som, sem
        // relógio novo, sem fila nova. O ACK_RECEIVED já saiu
        // no serviço; SHOWING/DONE continuam os do original.
        // Revisão de magnitude não é contexto: enfileira abaixo.
        ArgosSerialQueue.Entry<Messenger> contextUpdated =
                argosQueue.applyContextUpdate(event);
        if (contextUpdated != null) {
            if (contextUpdated == argosQueue.current()
                    && argosPanel != null) {
                argosEvent = contextUpdated.event;
                argosPanel.updateContextEvent(contextUpdated.event);
            }
            return;
        }
        ArgosSerialQueue.Offer offer = argosQueue.offer(event, replyTo);
        if (offer != ArgosSerialQueue.Offer.SHOW_NOW) return;
        displayArgosEvent(argosQueue.current());
    }

    /** Exibe o atual da fila serial (primeiro ou promovido). */
    private void displayArgosEvent(
            ArgosSerialQueue.Entry<Messenger> entry) {
        // Beta211: promocao fora de primeiro plano (ex.: HIDE do
        // atual com outro app na frente) nao desenha L invisivel
        // nem espera o watchdog: atual + enfileirados voltam
        // hidden na hora e o Argos cobre pelo overlay dele.
        // Em primeiro plano nada muda -- home/Canais com fila
        // hospedada continuam exibindo o proximo na vez dele.
        if (!argosForeground) {
            drainArgosEvents(ArgosProtocol.REASON_HIDDEN, false);
            return;
        }
        ArgosProtocol.Event event = entry.event;
        Messenger replyTo = entry.payload;
        // O L não tem contato com os controles: se o menu do canal
        // estiver aberto, ele continua aberto e focado, só encolhe
        // para dentro do retângulo do vídeo recolhido.
        argosHandler.removeCallbacks(argosAutoExit);
        argosEvent = event;
        argosReplyTo = replyTo;
        if (argosPanel == null) {
            argosPanel = new ArgosEventPanel(this);
            // Filho da screen, não da root: home e Canais escondem a
            // root, mas não podem esconder nem encerrar o L. O painel
            // não é focável nem clicável; as teclas são da tela de baixo.
            screen.addView(argosPanel, new FrameLayout.LayoutParams(-1, -1));
        }
        // Tudo em L no host, sempre ligado (Helber, 2026-12-20):
        // toda categoria recolhe com lateral DETALHES, displayMode
        // OVERLAY não rebaixa nada e não há toggle para desligar.
        // Mesmos acks/fila/narração, sem mudança de protocolo. O
        // volume do canal nunca abaixa (sem ducking).
        boolean effectiveSqueeze = ArgosSettings.effectiveSqueeze(event);
        argosPanel.setEvent(event, effectiveSqueeze);
        // Frame de radar que chegou enquanto este aviso
        // esperava na fila: entra agora, no painel dele.
        PendingArgosFrame pending =
                argosPendingFrames.remove(event.eventId);
        if (pending != null) {
            argosPanel.setRadarFrame(event.eventId,
                    pending.bitmap, pending.meta);
        }
        java.util.List<ArgosMapSequenceAssembler.Frame<
                android.graphics.Bitmap>> pendingSequence =
                argosPendingSequences.remove(event.eventId);
        if (pendingSequence != null) {
            argosPanel.setMapSequence(event.eventId,
                    pendingSequence);
        }
        animateArgos(effectiveSqueeze ? 1f : 0f, 1f);
        bringArgosPanelToFront();
        // ACK_SHOWING no primeiro frame desenhado: é o sinal que o
        // Argos usa para sincronizar a narração. A entrada oficial da
        // tarja (Fase 1) dispara no mesmo frame. O auto-exit ancora
        // NESTE frame, não na chegada: o L fica o tempo inteiro de
        // presença do overlay (durationMs = slot + tail, ex. M6
        // 45 s) contado da exibição confirmada — latência de
        // chegada/fila e a validade (expiresAt, com folga) não
        // comem tempo de tela, e nenhum teto do host corta o
        // tempo que era. Aviso escondido antes do frame não
        // agenda saída nem manda SHOWING (o próximo agenda a
        // dele no frame dele).
        ArgosEventPanel panel = argosPanel;
        // Start/ACK/auto-exit nao dependem de um unico post nem
        // da identidade do objeto Event (foto 2026-12-19: civil
        // SC no L com faixa e inset pretos e coluna viva -- a
        // peca pronta do core so desenha depois do start, e o
        // merge de contexto troca o objeto Event no lugar).
        // Mesma ancora do overlay do Argos (Banner.showView):
        // OnPreDraw da propria peca, mais post imediato e
        // watchdog -- quem chegar primeiro dispara uma vez so,
        // conferindo a ENTRADA da fila (identidade estavel no
        // merge de contexto), nunca o objeto trocavel.
        boolean[] started = {false};
        Runnable startOnce = () -> {
            if (started[0]) return;
            // Beta211: mesmo gate de primeiro plano no post, no
            // OnPreDraw e no watchdog de 1,5 s. Saiu de primeiro
            // plano antes do primeiro frame: nunca ACK_SHOWING
            // sem frame (era o watchdog que confirmava exibicao
            // invisivel e o Argos narrava sem tarja nenhuma);
            // atual + enfileirados encerram hidden para o Argos
            // reenfileirar e cobrir pelo overlay. O watchdog
            // continua valendo em primeiro plano (tarja preta
            // sem pre-draw nao fica sem start). Entrada ja
            // drenada no onStop e IGNORE: o ACK_DONE hidden
            // dela ja saiu.
            ArgosWatchingGate.StartAction action =
                    ArgosWatchingGate.startAction(
                            argosForeground,
                            argosQueue.current() == entry,
                            argosPanel == panel);
            if (action == ArgosWatchingGate.StartAction.IGNORE) {
                return;
            }
            started[0] = true;
            if (action
                    == ArgosWatchingGate.StartAction.DRAIN_HIDDEN) {
                drainArgosEvents(
                        ArgosProtocol.REASON_HIDDEN, false);
                return;
            }
            panel.startTarjaPresentation();
            ArgosEventSinkService.sendShowing(
                    replyTo, entry.event.eventId);
            long visibleMs = entry.event.visibleMs();
            if (visibleMs <= 0) {
                finishArgosEvent(
                        ArgosProtocol.REASON_FINISHED, true);
            } else {
                argosHandler.removeCallbacks(argosAutoExit);
                argosHandler.postDelayed(argosAutoExit, visibleMs);
            }
        };
        panel.getViewTreeObserver().addOnPreDrawListener(
                new ViewTreeObserver.OnPreDrawListener() {
                    @Override public boolean onPreDraw() {
                        if (panel.getViewTreeObserver().isAlive()) {
                            panel.getViewTreeObserver()
                                    .removeOnPreDrawListener(this);
                        }
                        startOnce.run();
                        return true;
                    }
                });
        panel.post(startOnce);
        argosHandler.postDelayed(startOnce, 1_500L);
    }

    /**
     * Frame de radar tardio (rodada 2): o do evento atual entra
     * no painel dele; o de aviso enfileirado na fila serial é
     * guardado (last-good por eventId) e aplicado quando ele
     * exibir — frame não se perde porque o aviso esperou a
     * vez. Atrasado de evento já encerrado/desconhecido é
     * reciclado aqui e some em silêncio (fire-and-forget, sem
     * ack). O painel cuida do last-good e da posse do Bitmap
     * do atual; a do guardado é nossa até exibir/descartar.
     */
    @Override public void argosEventFrame(String eventId,
            android.graphics.Bitmap bitmap,
            ArgosProtocol.FrameMeta meta) {
        if (eventId != null && argosEvent != null
                && eventId.equals(argosEvent.eventId)
                && argosPanel != null) {
            argosPanel.setRadarFrame(eventId, bitmap, meta);
            return;
        }
        if (eventId == null || bitmap == null || meta == null
                || !argosQueue.contains(eventId)) {
            if (bitmap != null) bitmap.recycle();
            return;
        }
        PendingArgosFrame previous = argosPendingFrames.get(eventId);
        if (previous != null
                && previous.meta.atEpochMs >= meta.atEpochMs) {
            bitmap.recycle();
            return;
        }
        if (previous != null) previous.bitmap.recycle();
        argosPendingFrames.put(eventId,
                new PendingArgosFrame(bitmap, meta));
    }

    /**
     * Frame de sequencia animada (beta117): monta por
     * (sequenceId, frameIndex) no assembler do evento atual ou
     * enfileirado; evento trocado/desconhecido recicla e some.
     * Completa, entra no painel do atual ou fica guardada para
     * o enfileirado exibir. Incompleta nunca bloqueia exibicao
     * nem relogio -- critico nao espera sequencia.
     */
    @Override public void argosEventSequenceFrame(String eventId,
            android.graphics.Bitmap bitmap,
            ArgosProtocol.FrameMeta meta, int frameIndex,
            int frameCount, String sequenceId) {
        boolean current = eventId != null && argosEvent != null
                && eventId.equals(argosEvent.eventId);
        if (eventId == null || bitmap == null || meta == null
                || (!current && !argosQueue.contains(eventId))) {
            if (bitmap != null) bitmap.recycle();
            return;
        }
        ArgosMapSequenceAssembler<android.graphics.Bitmap> assembler =
                argosSequenceAssemblers.computeIfAbsent(eventId,
                        key -> new ArgosMapSequenceAssembler<>());
        ArgosMapSequenceAssembler.Result<android.graphics.Bitmap>
                result = assembler.offer(sequenceId, frameIndex,
                        frameCount, meta, bitmap,
                        System.currentTimeMillis());
        for (android.graphics.Bitmap discarded : result.discarded) {
            if (discarded != null && !discarded.isRecycled()) {
                discarded.recycle();
            }
        }
        if (result.complete.isEmpty()) return;
        if (current && argosPanel != null) {
            argosPanel.setMapSequence(eventId, result.complete);
            return;
        }
        java.util.List<ArgosMapSequenceAssembler.Frame<
                android.graphics.Bitmap>> previous =
                argosPendingSequences.put(eventId, result.complete);
        if (previous != null) {
            for (ArgosMapSequenceAssembler.Frame<
                    android.graphics.Bitmap> frame : previous) {
                if (frame.payload != null
                        && !frame.payload.isRecycled()) {
                    frame.payload.recycle();
                }
            }
        }
    }

    @Override public boolean argosHide(String eventId) {
        if (eventId == null) {
            // BYE: esvazia atual + fila, ACK_DONE hidden de
            // cada um — nenhum aviso aceito some sem ack.
            boolean had = argosQueue.current() != null
                    || argosQueue.waitingCount() > 0;
            drainArgosEvents(ArgosProtocol.REASON_HIDDEN, true);
            return had;
        }
        // Enfileirados com este id saem da fila sem tocar no
        // atual; cada um fecha com ACK_DONE hidden.
        boolean handled = false;
        for (ArgosSerialQueue.Entry<Messenger> removed
                : argosQueue.removeWaiting(eventId)) {
            ArgosEventSinkService.sendDone(removed.payload,
                    removed.event.eventId,
                    ArgosProtocol.REASON_HIDDEN);
            handled = true;
        }
        if (!argosQueue.contains(eventId)) {
            discardPendingArgosFrame(eventId);
        }
        if (argosEvent != null && eventId.equals(argosEvent.eventId)) {
            // Atual escondido: o próximo da fila entra na vez
            // dele, sem expandir o L entre eventos.
            finishArgosEvent(ArgosProtocol.REASON_HIDDEN, true);
            handled = true;
        }
        return handled;
    }

    /**
     * Encerra o aviso atual mandando ACK_DONE com o motivo e
     * promove o próximo da fila serial a exibição imediata
     * (ACK_DONE do que terminou antes do ACK_SHOWING do
     * próximo; L não expande entre eventos). Fila vazia:
     * expande de volta ou remove na hora. Sem aviso atual,
     * não faz nada.
     */
    private void finishArgosEvent(String reason, boolean animate) {
        argosHandler.removeCallbacks(argosAutoExit);
        ArgosSerialQueue.Entry<Messenger> finished =
                argosQueue.current();
        if (finished == null) return;
        ArgosEventSinkService.sendDone(finished.payload,
                finished.event.eventId, reason);
        ArgosSerialQueue.Entry<Messenger> next = argosQueue.advance();
        if (!argosQueue.contains(finished.event.eventId)) {
            discardPendingArgosFrame(finished.event.eventId);
        }
        argosEvent = null;
        argosReplyTo = null;
        if (next != null) {
            displayArgosEvent(next);
        } else if (animate && argosPanel != null) {
            // Tarja oficial: setExiting + setReveal 1->0 junto do grau.
            argosPanel.beginTarjaExit();
            animateArgos(0f, 0f);
        } else {
            removeArgosPanel();
        }
    }

    /**
     * Esvazia a fila serial inteira (BYE, sair de assistindo):
     * ACK_DONE com o motivo para o atual E para cada
     * enfileirado, na ordem — nenhum aviso aceito some sem
     * ack, para o Argos cobrir pelo overlay dele o que não
     * foi exibido aqui. Frames guardados são reciclados.
     */
    private void drainArgosEvents(String reason, boolean animate) {
        argosHandler.removeCallbacks(argosAutoExit);
        java.util.List<ArgosSerialQueue.Entry<Messenger>> drained =
                argosQueue.drainAll();
        for (ArgosSerialQueue.Entry<Messenger> entry : drained) {
            ArgosEventSinkService.sendDone(entry.payload,
                    entry.event.eventId, reason);
        }
        for (PendingArgosFrame pending
                : argosPendingFrames.values()) {
            pending.bitmap.recycle();
        }
        argosPendingFrames.clear();
        for (ArgosMapSequenceAssembler<android.graphics.Bitmap>
                assembler : argosSequenceAssemblers.values()) {
            for (android.graphics.Bitmap discarded
                    : assembler.discardIncomplete()) {
                if (discarded != null && !discarded.isRecycled()) {
                    discarded.recycle();
                }
            }
        }
        argosSequenceAssemblers.clear();
        for (java.util.List<ArgosMapSequenceAssembler.Frame<
                android.graphics.Bitmap>> sequence
                : argosPendingSequences.values()) {
            for (ArgosMapSequenceAssembler.Frame<
                    android.graphics.Bitmap> frame : sequence) {
                if (frame.payload != null
                        && !frame.payload.isRecycled()) {
                    frame.payload.recycle();
                }
            }
        }
        argosPendingSequences.clear();
        argosEvent = null;
        argosReplyTo = null;
        if (animate && argosPanel != null && !drained.isEmpty()) {
            argosPanel.beginTarjaExit();
            animateArgos(0f, 0f);
        } else if (argosPanel != null) {
            removeArgosPanel();
        }
    }

    private void discardPendingArgosFrame(String eventId) {
        PendingArgosFrame pending =
                argosPendingFrames.remove(eventId);
        if (pending != null) pending.bitmap.recycle();
        ArgosMapSequenceAssembler<android.graphics.Bitmap> assembler =
                argosSequenceAssemblers.remove(eventId);
        if (assembler != null) {
            for (android.graphics.Bitmap discarded
                    : assembler.discardIncomplete()) {
                if (discarded != null && !discarded.isRecycled()) {
                    discarded.recycle();
                }
            }
        }
        java.util.List<ArgosMapSequenceAssembler.Frame<
                android.graphics.Bitmap>> sequence =
                argosPendingSequences.remove(eventId);
        if (sequence != null) {
            for (ArgosMapSequenceAssembler.Frame<
                    android.graphics.Bitmap> frame : sequence) {
                if (frame.payload != null
                        && !frame.payload.isRecycled()) {
                    frame.payload.recycle();
                }
            }
        }
    }

    private void removeArgosPanel() {
        argosAnimationGeneration++;
        if (argosAnimator != null) argosAnimator.cancel();
        argosAnimator = null;
        if (argosPanel != null) {
            argosPanel.stopTarja();
            screen.removeView(argosPanel);
        }
        argosPanel = null;
        applyArgosSurfaceInsets();
        if (playerControls != null)
            playerControls.setLayoutParams(playerControlsLayoutParams());
        if (mosaicGrid != null) {
            // Restauração leve, sem applyLayout(): o applyLayout
            // completo recriava os backgrounds dos 4 tiles, mexia em
            // header/hint/áudio e disparava um relayout geral bem no
            // fim da saída do L — um quinto redimensionamento das
            // superfícies depois dos passos, com os 4 vídeos
            // expandindo. Aqui só volta o parâmetro da grade para
            // tela cheia grudada que o applyLayout usa; como applyArgosFraction já mira essa geometria
            // final, a grade medida não muda e nenhuma superfície
            // redimensiona de novo.
            int edge = 0; // beta217: grade grudada, sem overscan
            FrameLayout.LayoutParams restored =
                    new FrameLayout.LayoutParams(-1, -1);
            restored.setMargins(edge, edge, edge, edge);
            mosaicGrid.setLayoutParams(restored);
        }
    }

    private void animateArgos(float squeezeTarget, float revealTarget) {
        if (argosPanel == null) return;
        int generation = ++argosAnimationGeneration;
        if (argosAnimator != null) argosAnimator.cancel();
        float squeezeFrom = argosPanel.squeeze();
        float revealFrom = argosPanel.reveal();
        if (squeezeFrom == squeezeTarget && revealFrom == revealTarget) {
            applyArgosFraction(squeezeTarget, revealTarget);
            if (argosEvent == null && squeezeTarget == 0f && revealTarget == 0f) {
                removeArgosPanel();
            }
            return;
        }
        argosAnimator = ValueAnimator.ofFloat(0f, 1f);
        // ~600ms interpolando o retângulo da grade, como no teste da
        // beta87 aprovado na TV: a superfície só muda de tamanho (o
        // compositor escala, o decoder não reinicia) e o VideoSurface
        // preserva a proporção.
        argosAnimator.setDuration(600);
        // Saída no mosaico em passos (argosExitStep): no máximo 5
        // aplicações de fração, sem redesenhar o painel a cada
        // frame com os 4 vídeos expandindo. Entrada e tela cheia
        // continuam suaves, como aprovado na TV.
        boolean steppedExit = (isMosaic() || meetubePlayer != null)
                && squeezeTarget == 0f && revealTarget == 0f;
        float[] lastStep = {-1f};
        argosAnimator.addUpdateListener(animation -> {
            float step = (Float) animation.getAnimatedValue();
            if (steppedExit) {
                step = argosExitStep(step);
                if (step == lastStep[0]) return;
                lastStep[0] = step;
            }
            applyArgosFraction(
                    squeezeFrom + (squeezeTarget - squeezeFrom) * step,
                    revealFrom + (revealTarget - revealFrom) * step);
        });
        argosAnimator.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator animation) {
                if (generation != argosAnimationGeneration) return;
                if (argosEvent == null && squeezeTarget == 0f && revealTarget == 0f) {
                    removeArgosPanel();
                }
            }
        });
        argosAnimator.start();
    }

    private void bringArgosPanelToFront() {
        if (argosPanel == null || screen == null) return;
        if (argosPanel.getParent() == screen
                && screen.indexOfChild(argosPanel)
                        != screen.getChildCount() - 1) {
            argosPanel.bringToFront();
        }
    }

    /**
     * Home e Canais cabem ao lado do L enquanto ele está na tela:
     * padding à direita/embaixo no tamanho da coluna/tarja, em
     * passos de 1/4 para não relayoutar listas a cada frame. Sem
     * painel, volta a zero. O painel em si mora na screen e nunca
     * some porque a root foi escondida.
     */
    private void applyArgosSurfaceInsets() {
        int width = screen == null ? 0 : screen.getWidth();
        int height = screen == null ? 0 : screen.getHeight();
        int right = 0;
        int bottom = 0;
        if (argosPanel != null && width > 0 && height > 0) {
            float scale = ArgosEventPanel.videoScale(width, height);
            float squeeze = mosaicSqueezeStep(argosPanel.squeeze());
            float degree = mosaicSqueezeStep(Math.max(
                    argosPanel.squeeze(), argosPanel.reveal()));
            right = Math.round(width * (1f
                    - argosSurfaceFraction(degree, scale)));
            bottom = Math.round(height * (1f
                    - argosSurfaceFraction(degree, scale)));
        }
        if (home != null && (home.getPaddingRight() != right
                || home.getPaddingBottom() != bottom)) {
            home.setPadding(0, 0, right, bottom);
        }
        // Canais já nasce com respiro próprio (28/16/28/14 dp):
        // o inset do L soma nele, nunca apaga o respiro da tela.
        int browserRight = dp(28) + right;
        int browserBottom = dp(14) + bottom;
        if (browser != null
                && (browser.layout.getPaddingRight() != browserRight
                || browser.layout.getPaddingBottom() != browserBottom)) {
            browser.layout.setPadding(dp(28), dp(16),
                    browserRight, browserBottom);
        }
    }

    /**
     * Menu do canal dentro do retângulo do vídeo: com L, largura e
     * altura recolhidas para nunca cobrir coluna nem tarja; sem L,
     * o menu de sempre embaixo, largura total.
     */
    private FrameLayout.LayoutParams playerControlsLayoutParams() {
        int width = screen == null ? 0 : screen.getWidth();
        int height = screen == null ? 0 : screen.getHeight();
        if (argosPanel == null || width <= 0 || height <= 0
                || Math.max(argosPanel.squeeze(), argosPanel.reveal()) <= 0f) {
            return new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        }
        float scale = ArgosEventPanel.videoScale(width, height);
        float gridSqueeze = (isMosaic() || meetubePlayer != null)
                ? mosaicSqueezeStep(argosPanel.squeeze())
                : argosPanel.squeeze();
        float degree = (isMosaic() || meetubePlayer != null)
                ? mosaicSqueezeStep(Math.max(argosPanel.squeeze(),
                        argosPanel.reveal()))
                : Math.max(argosPanel.squeeze(), argosPanel.reveal());
        int controlsWidth = evenPixels(Math.round(width
                * argosSurfaceFraction(gridSqueeze, scale)));
        int controlsHeight = evenPixels(Math.round(height
                * argosSurfaceFraction(degree, scale)));
        return new FrameLayout.LayoutParams(controlsWidth, controlsHeight,
                Gravity.TOP | Gravity.START);
    }

    private void applyArgosFraction(float squeeze, float reveal) {
        if (argosPanel == null) return;
        // Taxa viva do L conforme vídeos simultâneos: mosaico
        // cheio (4 decodes) anima a lateral a 20 fps contínuos
        // em vez de disputar a thread principal a 30.
        argosPanel.setVideoLoad(
                isMosaic() && meetubePlayer == null ? visibleTiles : 1);
        argosPanel.setSqueeze(squeeze);
        argosPanel.setReveal(reveal);
        int width = screen.getWidth();
        int height = screen.getHeight();
        if (width <= 0 || height <= 0) {
            width = root.getWidth();
            height = root.getHeight();
        }
        if (width <= 0 || height <= 0) return;
        // Mesma escala em largura e altura (proporção preservada):
        // o vídeo recolhe até encostar na faixa da tarja em largura
        // total (960x126 oficial) e na coluna da direita. No mosaico
        // e no MeeTube o retângulo da grade anda em passos
        // (mosaicSqueezeStep) para não redimensionar WebView +
        // SurfaceView a cada frame; o painel (coluna/tarja) usa o
        // grau cru e continua suave.
        // Grade recolhe pelo MAIOR grau (squeeze/reveal): a tarja
        // sobe pelo reveal e, usando só squeeze, ela sobrepunha/
        // cortava o quadrante 4 durante a entrada (2026-12-25).
        float gridSqueeze = (isMosaic() || meetubePlayer != null)
                ? mosaicSqueezeStep(Math.max(squeeze, reveal))
                : Math.max(squeeze, reveal);
        float scale = ArgosEventPanel.videoScale(width, height);
        float fraction = argosSurfaceFraction(gridSqueeze, scale);
        // Geometria final = a restaurada por removeArgosPanel
        // (tela cheia grudada, sem margem): o
        // último passo da saída já cai nela e tirar o painel não
        // redimensiona as superfícies uma quinta vez.
        int edge = 0; // beta217: grade grudada, sem overscan
        int gridWidth = evenPixels(Math.round((width - 2 * edge) * fraction));
        int gridHeight = evenPixels(Math.round((height - 2 * edge) * fraction));
        FrameLayout.LayoutParams current =
                (FrameLayout.LayoutParams) mosaicGrid.getLayoutParams();
        if (current.width != gridWidth || current.height != gridHeight
                || current.gravity != (Gravity.TOP | Gravity.START)
                || current.leftMargin != 0 || current.topMargin != 0
                || current.rightMargin != 0 || current.bottomMargin != 0) {
            mosaicGrid.setLayoutParams(new FrameLayout.LayoutParams(
                    gridWidth, gridHeight, Gravity.TOP | Gravity.START));
        }
        // Superfícies incorporadas ao L: menu do canal dentro do
        // vídeo recolhido; home/Canais com padding da coluna/tarja.
        if (playerControls != null) {
            FrameLayout.LayoutParams wanted = playerControlsLayoutParams();
            FrameLayout.LayoutParams actual = (FrameLayout.LayoutParams)
                    playerControls.getLayoutParams();
            if (actual.width != wanted.width || actual.height != wanted.height
                    || actual.gravity != wanted.gravity) {
                playerControls.setLayoutParams(wanted);
            }
        }
        applyArgosSurfaceInsets();
        bringArgosPanelToFront();
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        int key = event.getKeyCode();
        if (event.getAction() == KeyEvent.ACTION_DOWN) showMosaicChrome();
        if (meetubeBackLongFired && key == KeyEvent.KEYCODE_BACK) {
            // Soltar o Voltar longo que já fechou o MeeTube não pode
            // cair no onBackPressed da home (fecharia o aplicativo).
            if (event.getAction() == KeyEvent.ACTION_UP)
                meetubeBackLongFired = false;
            return true;
        }
        if (youtubeControlsTile != null) {
            if (key == KeyEvent.KEYCODE_BACK) {
                if (event.getAction() == KeyEvent.ACTION_UP) {
                    Tile tile = youtubeControlsTile;
                    youtubeControlsTile = null;
                    if (tile.youtubePlayer != null) tile.youtubePlayer.leaveControls();
                    tile.frame.requestFocus();
                }
                return true;
            }
            return super.dispatchKeyEvent(event);
        }
        if (officialControlsTile != null) {
            if (key == KeyEvent.KEYCODE_BACK) {
                if (event.getAction() == KeyEvent.ACTION_UP) {
                    Tile tile = officialControlsTile;
                    if (tile.officialPagePlayer != null
                            && tile.officialPagePlayer.canGoBack()) {
                        tile.officialPagePlayer.goBack();
                    } else {
                        officialControlsTile = null;
                        if (tile.officialPagePlayer != null)
                            tile.officialPagePlayer.leaveControls();
                        tile.frame.requestFocus();
                    }
                }
                return true;
            }
            return super.dispatchKeyEvent(event);
        }
        if (browser != null) {
            if (key == KeyEvent.KEYCODE_BACK) {
                // Short Back keeps today's behavior (leave Canais). Holding
                // it for over a second jumps straight to the search box,
                // ready to type, instead of scrolling a long list to the
                // top. The long press is consumed so it never also fires
                // the short Back on release.
                if (event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0) {
                    backPressBrowser = browser;
                    backLongFired = false;
                    backHandler.removeCallbacks(backLongPress);
                    backHandler.postDelayed(backLongPress, 1000);
                } else if (event.getAction() == KeyEvent.ACTION_UP) {
                    backHandler.removeCallbacks(backLongPress);
                    boolean longPress = backLongFired;
                    backPressBrowser = null;
                    backLongFired = false;
                    if (!longPress && !event.isCanceled()) onBackPressed();
                }
                return true;
            }
            if (event.getAction() == KeyEvent.ACTION_DOWN && browser.moveAcross(key)) return true;
            return super.dispatchKeyEvent(event);
        }
        // ARGOS: o L é incorporado e não tem contato com o
        // controle (Helber, 2026-12-20). Nenhuma tecla é consumida
        // por causa do aviso: OK/Voltar/setas comandam a tela de
        // baixo normalmente, e o evento fica o tempo inteiro dele
        // na fila serial, mesmo navegando para home/Canais.
        if (meetubePlayer != null) {
            // Mini player da página (beta128, como no Cobalt):
            // Play/Pause volta para a tela do vídeo; Voltar curto
            // idem (abaixo), Voltar longo sai do MeeTube.
            if (meetubeMiniPlayerActive && !meetubeChannelMode
                    && (key == KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
                            || key == KeyEvent.KEYCODE_MEDIA_PLAY
                            || key == KeyEvent.KEYCODE_MEDIA_PAUSE)) {
                if (event.getAction() == KeyEvent.ACTION_UP
                        && !event.isCanceled()
                        && meetubePlayer
                                instanceof MeeTubeEmbeddedPlayer)
                    ((MeeTubeEmbeddedPlayer) meetubePlayer)
                            .returnFromMiniPlayer();
                return true;
            }
            // Botão YouTube da home: o controle é do MeeTube —
            // setas/OK vão para a página, Voltar navega no
            // histórico dele e, na raiz, fecha e volta para a
            // home; Voltar longo fecha sempre.
            // Canal do YouTube em tela cheia: o controle é do
            // Mosaico, igual a qualquer canal (beta127, prova do
            // Helber na beta126: OK não mostrava o display do
            // Mosaico e Voltar caía na home do MeeTube e depois
            // tela preta só com áudio). OK/Menu/baixo abrem o menu
            // do canal, cima os canais rápidos, laterais/CH trocam
            // de canal e Voltar sai direto para Canais/mosaico,
            // sem navegar na página. Com L na tela é o mesmo
            // caminho — o painel continua acima até o tempo dele
            // acabar, sem dispensar o aviso.
            if (meetubeChannelMode && playerControls != null) {
                // Menu do canal aberto sobre o canal: as teclas são do
                // menu (laterais/OK nos botões), nunca da página nem
                // troca de canal por baixo do menu.
                if (event.getAction() == KeyEvent.ACTION_DOWN)
                    playerControls.registerInteraction();
                if (key == KeyEvent.KEYCODE_BACK
                        || key == KeyEvent.KEYCODE_MENU
                        || key == KeyEvent.KEYCODE_DPAD_DOWN) {
                    if (event.getAction() == KeyEvent.ACTION_UP
                            && !event.isCanceled())
                        playerControls.close(true);
                    return true;
                }
                if (key == KeyEvent.KEYCODE_DPAD_UP) {
                    if (event.getAction() == KeyEvent.ACTION_UP
                            && !event.isCanceled())
                        showQuickChannels(meetubeChannelTile());
                    return true;
                }
                return super.dispatchKeyEvent(event);
            }
            if (meetubeChannelMode) {
                MeeTubeChannelKeys.Action action =
                        MeeTubeChannelKeys.forKey(key);
                if (action == MeeTubeChannelKeys.Action.CHANNEL_PREVIOUS
                        || action
                        == MeeTubeChannelKeys.Action.CHANNEL_NEXT) {
                    if (event.getAction() == KeyEvent.ACTION_DOWN
                            && event.getRepeatCount() == 0) {
                        changeChannelFromMeeTube(action
                                == MeeTubeChannelKeys.Action.CHANNEL_NEXT
                                ? 1 : -1);
                    }
                    return true;
                }
                if (action == MeeTubeChannelKeys.Action.OPEN_MENU) {
                    if (event.getAction() == KeyEvent.ACTION_UP
                            && !event.isCanceled())
                        showTileMenu(meetubeChannelTile());
                    return true;
                }
                if (action
                        == MeeTubeChannelKeys.Action.QUICK_CHANNELS) {
                    if (event.getAction() == KeyEvent.ACTION_UP
                            && !event.isCanceled())
                        showQuickChannels(meetubeChannelTile());
                    return true;
                }
                // EXIT_CHANNEL cai no Voltar abaixo, que no modo
                // canal sai da rota sem entregar a tecla à página;
                // PAGE segue para a página/sistema.
            }
            if (key == KeyEvent.KEYCODE_BACK) {
                if (event.getAction() == KeyEvent.ACTION_DOWN
                        && event.getRepeatCount() == 0) {
                    meetubeBackLongFired = false;
                    backHandler.removeCallbacks(meetubeBackLongPress);
                    backHandler.postDelayed(meetubeBackLongPress, 1000);
                } else if (event.getAction() == KeyEvent.ACTION_UP) {
                    backHandler.removeCallbacks(meetubeBackLongPress);
                    if (!event.isCanceled()) {
                        // beta130: filme em tela cheia, Voltar
                        // sai do MeeTube; mini, volta ao vídeo;
                        // navegando, a página navega.
                        MeeTubeChannelKeys.BackAction back =
                                MeeTubeChannelKeys.backAction(
                                        meetubeMiniPlayerActive,
                                        meetubeWatchingFullscreen,
                                        meetubeChannelMode);
                        if (back == MeeTubeChannelKeys.BackAction
                                        .RETURN_TO_VIDEO
                                && meetubePlayer
                                        instanceof MeeTubeEmbeddedPlayer)
                            ((MeeTubeEmbeddedPlayer) meetubePlayer)
                                    .returnFromMiniPlayer();
                        else if (back == MeeTubeChannelKeys.BackAction
                                        .EXIT)
                            exitMeeTube();
                        else if (meetubePlayer.canGoBack())
                            meetubePlayer.goBack();
                        else exitMeeTube();
                    }
                }
                return true;
            }
            if (meetubePlayer.dispatchKey(event)) return true;
            return super.dispatchKeyEvent(event);
        }
        if (home == null && !isMosaic()
                && (key == KeyEvent.KEYCODE_DPAD_UP || key == KeyEvent.KEYCODE_DPAD_DOWN)) {
            Tile tile = tiles[fullscreenIndex()];
            if (tile.channel != null) {
                if (event.getAction() == KeyEvent.ACTION_UP && !event.isCanceled()) {
                    if (key == KeyEvent.KEYCODE_DPAD_UP) {
                        showQuickChannels(tile);
                    } else if (playerControls != null) {
                        playerControls.close(true);
                    } else {
                        showTileMenu(tile);
                    }
                }
                return true;
            }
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
        // In the mosaic, directional focus selects the audible pane.
        // Dedicated channel keys still retune that pane.
        if (home == null && (channelKey || (horizontalKey && !isMosaic()))) {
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
        if (meetubePlayer != null) {
            // Mini player: Voltar volta para a tela do vídeo.
            // Filme em tela cheia (beta130): Voltar sai do
            // MeeTube. Canal: Voltar é do Mosaico (Canais/
            // mosaico), nunca navegação na página.
            MeeTubeChannelKeys.BackAction back =
                    MeeTubeChannelKeys.backAction(
                            meetubeMiniPlayerActive,
                            meetubeWatchingFullscreen,
                            meetubeChannelMode);
            if (back == MeeTubeChannelKeys.BackAction
                            .RETURN_TO_VIDEO
                    && meetubePlayer instanceof MeeTubeEmbeddedPlayer)
                ((MeeTubeEmbeddedPlayer) meetubePlayer)
                        .returnFromMiniPlayer();
            else if (back == MeeTubeChannelKeys.BackAction.EXIT)
                exitMeeTube();
            else if (meetubePlayer.canGoBack()) meetubePlayer.goBack();
            else exitMeeTube();
        }
        else if (browser != null) backFromChannels();
        else if (playerControls != null) playerControls.close(true);
        else if (home == null && expandedTile >= 0) restoreMosaic();
        else if (home == null && visibleTiles == 1 && tiles[0].channel != null) {
            Tile tile = tiles[0];
            showChannelBrowser(tile, tile.source, tile.browsingFavorites);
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

    private boolean handleRemoteOk(KeyEvent event, Runnable click, Runnable longClick) {
        int key = event.getKeyCode();
        if (key != KeyEvent.KEYCODE_DPAD_CENTER && key != KeyEvent.KEYCODE_ENTER
                && key != KeyEvent.KEYCODE_NUMPAD_ENTER) return false;
        if (event.getAction() == KeyEvent.ACTION_UP && !event.isCanceled()) {
            if (event.getEventTime() - event.getDownTime() >= android.view.ViewConfiguration.getLongPressTimeout()) {
                longClick.run();
            } else click.run();
        }
        return true;
    }

    private void enableListRemoteOk(ListView list) {
        list.setOnKeyListener((view, key, event) -> handleRemoteOk(event, () -> {
            int position = list.getSelectedItemPosition();
            if (position >= 0) list.performItemClick(list.getSelectedView(), position, list.getSelectedItemId());
        }, () -> {
            int position = list.getSelectedItemPosition();
            if (position >= 0) list.getOnItemLongClickListener().onItemLongClick(
                    list, list.getSelectedView(), position, list.getSelectedItemId());
        }));
    }

    private ListView menuList() {
        ListView list = new ListView(this);
        list.setDivider(null);
        list.setDividerHeight(dp(5));
        list.setSelector(panels.glass(DesignSystem.SURFACE_FOCUSED, DesignSystem.SURFACE_RAISED,
                DesignSystem.RADIUS_SMALL, ACCENT, 2));
        list.setDrawSelectorOnTop(false);
        list.setPadding(dp(2), dp(3), dp(2), dp(3));
        // Premium selected loop in every list (Canais 3 colunas,
        // menus, quick channels, favorite order): the icon of the
        // selected row loops while the list holds focus, and stops
        // when selection moves or focus leaves the list. The blue
        // focus selector is unchanged.
        list.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> parent, View view,
                                                 int position, long id) {
                refreshListIconLoop(list);
            }
            @Override public void onNothingSelected(AdapterView<?> parent) {
                refreshListIconLoop(list);
            }
        });
        list.setOnFocusChangeListener((view, focused) -> refreshListIconLoop(list));
        return list;
    }

    /** Starts the loop on the selected row's premium icons and stops
     *  every other visible row's. Posted so row recycling/layout for
     *  the new selection has settled before reading positions. */
    private void refreshListIconLoop(ListView list) {
        list.post(() -> {
            int selected = list.getSelectedItemPosition();
            boolean active = list.hasFocus() && list.isShown();
            for (int i = 0; i < list.getChildCount(); i++) {
                boolean rowSelected = active
                        && list.getFirstVisiblePosition() + i == selected;
                setRowIconsLooping(list.getChildAt(i), rowSelected);
            }
        });
    }

    private static void setRowIconsLooping(View view, boolean looping) {
        if (view instanceof PremiumIcons.Animated) {
            PremiumIcons.Animated icon = (PremiumIcons.Animated) view;
            icon.setHighlighted(looping);
            icon.setLooping(looping);
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                setRowIconsLooping(group.getChildAt(i), looping);
            }
        }
    }

    /** Premium icon for a menu row, by what the row does. */
    private static PremiumIcons.Kind menuIconKind(String label) {
        String text = label == null ? "" : label.toLowerCase(Locale.ROOT);
        if (text.contains("\u2713")) return PremiumIcons.Kind.CHECK;
        if (text.contains("favorit")) return PremiumIcons.Kind.HEART;
        if (text.contains("recente")) return PremiumIcons.Kind.RECENT;
        if (text.contains("argos")) return PremiumIcons.Kind.RADAR;
        if (text.contains("configura")) return PremiumIcons.Kind.SETTINGS;
        if (text.contains("qualidade")) return PremiumIcons.Kind.QUALITY;
        if (text.contains("codec")) return PremiumIcons.Kind.CODECS;
        if (text.contains("\u00e1udio") || text.contains("audio"))
            return PremiumIcons.Kind.AUDIO;
        if (text.contains("formato")) return PremiumIcons.Kind.FORMAT;
        if (text.contains("mosaico") || text.contains("quadro"))
            return PremiumIcons.Kind.MOSAIC;
        if (text.contains("youtube")) return PremiumIcons.Kind.YOUTUBE;
        if (text.contains("internacion") || text.contains("pa\u00eds")
                || text.contains("pais")) return PremiumIcons.Kind.GLOBE;
        if (text.contains("remover") || text.contains("excluir"))
            return PremiumIcons.Kind.REMOVE;
        if (text.contains("adicionar")) return PremiumIcons.Kind.ADD;
        if (text.contains("endere\u00e7o")) return PremiumIcons.Kind.ADDRESS;
        if (text.contains("qr")) return PremiumIcons.Kind.QR;
        if (text.contains("atualizar") || text.contains("reconectar"))
            return PremiumIcons.Kind.UPDATE;
        if (text.contains("organizar")) return PremiumIcons.Kind.ORGANIZE;
        if (text.contains("editar")) return PremiumIcons.Kind.EDIT;
        if (text.contains("verificado")) return PremiumIcons.Kind.VERIFIED;
        if (text.contains("teste")) return PremiumIcons.Kind.TESTING;
        if (text.contains("sem sinal") || text.contains("indispon"))
            return PremiumIcons.Kind.NO_SIGNAL;
        if (text.contains("erro")) return PremiumIcons.Kind.ERROR;
        if (text.contains("buscar") || text.contains("busca"))
            return PremiumIcons.Kind.SEARCH;
        if (text.contains("assistir")) return PremiumIcons.Kind.PLAY;
        if (text.contains("voltar") || text.contains("fechar"))
            return PremiumIcons.Kind.KEY_LEFT;
        if (text.contains("lista")) return PremiumIcons.Kind.LISTS;
        if (text.contains("canal") || text.contains("canais"))
            return PremiumIcons.Kind.CHANNELS;
        return PremiumIcons.Kind.CHEVRON;
    }

    private Dialog showMenu(String title, String detail, List<String> items, java.util.function.IntConsumer action) {
        return showMenu(title, detail, items, Collections.emptyList(), action);
    }

    private Dialog showMenu(String title, String detail, List<String> items,
                            List<NewsCatalog.Entry> news, java.util.function.IntConsumer action) {
        return showMenu(title, detail, items, news, action, null);
    }

    private Dialog showMenu(String title, String detail, List<String> items,
                            List<NewsCatalog.Entry> news, java.util.function.IntConsumer action,
                            java.util.function.BiConsumer<Dialog, Integer> longAction) {
        LinearLayout panel = panels.surface();
        panels.heading(panel, title, detail);
        ListView list = menuList();
        ArrayAdapter<String> adapter = new ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, items) {
            @Override public View getView(int position, View recycled, ViewGroup parent) {
                if (!news.isEmpty()) {
                    LinearLayout row;
                    if (recycled == null) {
                        row = new LinearLayout(MainActivity.this);
                        row.setGravity(Gravity.CENTER_VERTICAL);
                        row.setMinimumHeight(dp(47));
                        row.setPadding(dp(10), 0, dp(10), 0);
                        row.addView(logos.new Badge(MainActivity.this, panels),
                                new LinearLayout.LayoutParams(dp(34), dp(34)));
                        TextView label = panels.text("", 15, WHITE, true);
                        label.setMaxLines(2);
                        label.setEllipsize(TextUtils.TruncateAt.END);
                        LinearLayout.LayoutParams labelSize = new LinearLayout.LayoutParams(0, -2, 1);
                        labelSize.setMarginStart(dp(10));
                        row.addView(label, labelSize);
                        // The channel logo itself never animates; the
                        // chevron carries the selected loop.
                        row.addView(new PremiumIcons.Animated(MainActivity.this,
                                        PremiumIcons.Kind.CHEVRON),
                                new LinearLayout.LayoutParams(dp(20), dp(20)));
                    } else {
                        row = (LinearLayout) recycled;
                    }
                    NewsCatalog.Entry entry = news.get(position);
                    ((ChannelLogos.Badge) row.getChildAt(0)).bind(
                            new PlaylistParser.Channel(entry.name, "", entry.logo));
                    ((TextView) row.getChildAt(1)).setText(getItem(position));
                    ((PremiumIcons.Animated) row.getChildAt(2)).setLooping(false);
                    return row;
                }
                LinearLayout row;
                if (recycled == null) {
                    row = new LinearLayout(MainActivity.this);
                    row.setGravity(Gravity.CENTER_VERTICAL);
                    row.setMinimumHeight(dp(47));
                    row.setPadding(dp(13), 0, dp(13), 0);
                    row.addView(new PremiumIcons.Animated(MainActivity.this,
                                    PremiumIcons.Kind.CHEVRON),
                            new LinearLayout.LayoutParams(dp(22), dp(22)));
                    TextView label = panels.text("", 17, WHITE, true);
                    label.setSingleLine();
                    label.setEllipsize(TextUtils.TruncateAt.END);
                    LinearLayout.LayoutParams labelSize =
                            new LinearLayout.LayoutParams(0, -2, 1);
                    labelSize.setMarginStart(dp(11));
                    row.addView(label, labelSize);
                } else {
                    row = (LinearLayout) recycled;
                }
                PremiumIcons.Animated icon =
                        (PremiumIcons.Animated) row.getChildAt(0);
                icon.setLooping(false);
                icon.setKind(menuIconKind(getItem(position)));
                ((TextView) row.getChildAt(1)).setText(getItem(position));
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
        if (longAction != null) {
            list.setOnItemLongClickListener((parent, row, position, id) -> {
                longAction.accept(dialog, position);
                return true;
            });
            enableListRemoteOk(list);
        }
        panels.show(dialog, 430, -2, Gravity.CENTER);
        list.requestFocus();
        return dialog;
    }

    /**
     * Os 3 Gaules na ordem do ciclo: Kick + Gaules YouTube +
     * Gaules 1 YouTube (os que o catálogo tiver — sem entrada
     * no catálogo, sem canal inventado). Lista rápida, coleção
     * Gaules e setas laterais usam esta mesma lista.
     */
    private List<ChannelEntry> gaulesChannels() {
        List<ChannelEntry> entries = new ArrayList<>();
        entries.add(new ChannelEntry(kickDirectory, kickDirectory.channels.get(0)));
        for (String id : GaulesChannels.YOUTUBE_IDS) {
            for (NewsCatalog.Entry item : newsCatalog()) {
                if (!id.equals(item.id)) continue;
                entries.add(new ChannelEntry(
                        new Source("YouTube", item.stableKey()),
                        new PlaylistParser.Channel(
                                GaulesChannels.displayName(item),
                                "", KickLive.LOGO, "BR")));
                break;
            }
        }
        return entries;
    }

    private void showQuickChannels(Tile tile) {
        dismissChannelBanner();
        if (playerControls != null) playerControls.close(false);
        Source source = tile.source;
        PlaylistParser.Channel current = tile.channel;
        NewsCatalog.Entry currentNews = newsEntryFor(new ChannelEntry(source, current));
        List<ChannelEntry> currentList = new ArrayList<>();
        String listName = source.name;
        if (source == kickDirectory || (currentNews != null
                && GaulesChannels.isGaulesId(currentNews.id))) {
            currentList.addAll(gaulesChannels());
            listName = "Gaules";
            refreshReviewedNewsLivesIfStale();
        } else if (currentNews != null
                && TvAbertaChannels.isTvAbertaId(currentNews.id)) {
            listName = TvAbertaChannels.LIST_NAME;
            java.util.Map<String, NewsCatalog.Entry> byId =
                    new java.util.HashMap<>();
            for (NewsCatalog.Entry item : newsCatalog())
                byId.put(item.id, item);
            for (String id : TvAbertaChannels.IDS) {
                NewsCatalog.Entry item = byId.get(id);
                if (item == null) continue;
                currentList.add(new ChannelEntry(
                        new Source(TvAbertaChannels.LIST_NAME,
                                item.stableKey()),
                        new PlaylistParser.Channel(item.name, "",
                                item.logo, item.country)));
            }
            refreshReviewedNewsLivesIfStale();
        } else if (currentNews != null) {
            listName = currentNews.mundo2 ? "Mundo 2"
                    : new Locale("", currentNews.country).getDisplayCountry(Locale.forLanguageTag("pt-BR"));
            for (NewsCatalog.Entry item : newsCatalog()) {
                if ((currentNews.mundo2 ? item.mundo2
                        : item.country.equals(currentNews.country) && !item.mundo2
                                && !TvAbertaChannels.isTvAbertaId(item.id))
                        && !GaulesChannels.isGaulesId(item.id)) {
                    currentList.add(new ChannelEntry(new Source(source.name, item.stableKey()),
                            new PlaylistParser.Channel(item.name, "", item.logo)));
                }
            }
            refreshReviewedNewsLivesIfStale();
        } else if (source.channels != null) {
            for (PlaylistParser.Channel channel : source.channels) {
                currentList.add(new ChannelEntry(source, channel));
            }
        }
        if (currentList.isEmpty()) currentList.add(new ChannelEntry(source, current));

        List<ChannelEntry> favorites = favoriteEntries();
        LinearLayout panel = panels.surface();
        panels.heading(panel, "Canais", null);
        EditText search = input("Buscar canal", InputType.TYPE_CLASS_TEXT);
        panel.addView(search, new LinearLayout.LayoutParams(-1, -2));
        LinearLayout filters = new LinearLayout(this);
        addHomeSection(panel, filters, 6);
        ListView list = menuList();
        panel.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
        Dialog dialog = panels.dialog(panel);
        List<ChannelEntry> results = new ArrayList<>();
        ArrayAdapter<ChannelEntry> adapter = new ArrayAdapter<ChannelEntry>(this,
                android.R.layout.simple_list_item_1, results) {
            @Override public View getView(int position, View recycled, ViewGroup parent) {
                ChannelRow row = recycled == null ? new ChannelRow() : (ChannelRow) recycled;
                ChannelEntry entry = getItem(position);
                row.bind(entry, entry.matches(source, current)
                        || (currentNews != null && currentNews.stableKey().equals(entry.source.url)));
                return row;
            }
        };
        list.setAdapter(adapter);
        TextView empty = panels.text("Nenhum canal", 14, MUTED, false);
        empty.setGravity(Gravity.CENTER);
        panel.addView(empty, new LinearLayout.LayoutParams(-1, -2));
        list.setEmptyView(empty);
        final boolean[] usingFavorites = {tile.browsingFavorites && !favorites.isEmpty()};
        Runnable refresh = () -> {
            String query = search.getText().toString().trim().toLowerCase(Locale.ROOT);
            results.clear();
            int selected = 0;
            for (ChannelEntry entry : usingFavorites[0] ? favoriteEntries() : currentList) {
                if (!channelLabel(entry.source, entry.channel).toLowerCase(Locale.ROOT).contains(query)) continue;
                if (entry.matches(source, current)
                        || (currentNews != null && currentNews.stableKey().equals(entry.source.url))) {
                    selected = results.size();
                }
                results.add(entry);
            }
            adapter.notifyDataSetChanged();
            if (!results.isEmpty()) list.setSelection(selected);
        };
        TextView all = panels.button(listName, () -> {
            usingFavorites[0] = false;
            refresh.run();
            if (!results.isEmpty()) list.requestFocus();
        });
        all.setSingleLine(true);
        all.setEllipsize(TextUtils.TruncateAt.END);
        filters.addView(all, new LinearLayout.LayoutParams(0, -2, 1));
        TextView saved = panels.button("Favoritos", () -> {
            usingFavorites[0] = true;
            refresh.run();
            if (!results.isEmpty()) list.requestFocus();
        });
        filters.addView(saved, new LinearLayout.LayoutParams(-2, -2));
        search.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence text, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence text, int start, int before, int count) { refresh.run(); }
            @Override public void afterTextChanged(Editable text) {}
        });
        list.setOnItemClickListener((parent, row, position, id) -> {
            ChannelEntry entry = results.get(position);
            dialog.dismiss();
            if (entry.matches(source, current)
                    || (currentNews != null && currentNews.stableKey().equals(entry.source.url))) return;
            NewsCatalog.Entry news = newsEntryFor(entry);
            if (entry.source.url.startsWith("news:")) {
                if (news == null) {
                    message("Canal indisponível", "Atualize a lista de notícias internacionais.");
                    return;
                }
                tuneInternationalNews(tile, news, usingFavorites[0]);
            } else {
                tune(tile, entry, usingFavorites[0]);
            }
            if (tile.channel != current) showChannelBanner(tile);
        });
        list.setOnItemLongClickListener((parent, row, position, id) -> {
            showChannelOptions(results.get(position), refresh);
            return true;
        });
        enableListRemoteOk(list);
        refresh.run();
        int screenHeight = getResources().getConfiguration().screenHeightDp;
        panels.show(dialog, 320, Math.max(220, screenHeight - 32), Gravity.START | Gravity.CENTER_VERTICAL);
        if (results.isEmpty()) all.requestFocus();
        else list.requestFocus();
    }

    private void showChannelBrowser(Tile tile, Source source, boolean fromFavorites) {
        // Canais pelo menu do canal: o MeeTube fecha antes
        // das 3 colunas, senão o áudio dele tocava atrás da prévia.
        if (meetubePlayer != null) destroyMeeTube();
        if (browser != null) closeChannelBrowser();
        dismissChannelBanner();
        if (playerControls != null) playerControls.close(false);
        for (Tile pane : tiles) {
            releasePlayer(pane);
            pane.surface.setVisibility(View.GONE);
        }
        root.setVisibility(View.GONE);
        if (home != null) home.setVisibility(View.GONE);
        browser = new ChannelBrowser(tile);
        screen.addView(browser.layout, new FrameLayout.LayoutParams(-1, -1));
        applyArgosSurfaceInsets();
        bringArgosPanelToFront();
        browser.layout.getViewTreeObserver().addOnGlobalFocusChangeListener(browser.focusListener);
        // Lista do canal tocando (nunca padrão fixo): fonte
        // resolvida por URL, país do canal internacional/
        // agrupado, favoritos quando veio deles.
        String country = tile.channel != null
                ? tile.channel.country : "";
        int countryIndex = country.isEmpty() ? -1
                : browser.collectionForCountry(country);
        boolean playingCountry = !tile.countryOrder.isEmpty()
                || (source != null
                        && source.equals(worldDirectory));
        NewsCatalog.Entry playingNews = tile.channel == null ? null
                : newsEntryFor(new ChannelEntry(tile.source, tile.channel));
        int initial = BrowserOpenTarget.initialCollection(
                fromFavorites,
                source == null ? "" : source.url,
                source == null ? -1 : sources.indexOf(source),
                countryIndex,
                browser.gaulesCollection(),
                playingCountry,
                browser.mundo2Collection(),
                playingNews != null && playingNews.mundo2,
                browser.tvAbertaCollection(),
                playingNews != null && TvAbertaChannels.isTvAbertaId(playingNews.id));
        browser.selectCollection(initial);
        if (playingCountry && !country.isEmpty()
                && initial < browser.firstNewsCollection) {
            browser.pendingCountry = country;
        }
        browser.loadCountries();
        browser.collections.setSelection(initial);
        // Canal tocando em foco na lista dele; sem canal, listas.
        if (fromFavorites || browser.listsCollapsed
                || tile.channel != null) browser.focusChannels();
        else browser.collections.requestFocus();
        if (tile.channel != null) {
            browser.playingFromCountry = !tile.countryOrder.isEmpty();
            browser.preview(new ChannelEntry(tile.source, tile.channel), tile.browsingFavorites);
        }
    }

    private void closeChannelBrowser() {
        ChannelBrowser previous = browser;
        if (previous == null) return;
        browser = null;
        previous.releasePreview();
        ViewGroup surfaceParent = (ViewGroup) previous.surface.getParent();
        if (surfaceParent != null) surfaceParent.removeView(previous.surface);
        previous.layout.getViewTreeObserver().removeOnGlobalFocusChangeListener(previous.focusListener);
        screen.removeView(previous.layout);
        if (pendingBrowserPage != null) {
            // Abrindo o canal com a prévia adotada: nada
            // ressuscita atrás dela antes da sintonia.
            if (home == null) root.setVisibility(View.VISIBLE);
        } else if (home != null) {
            home.setVisibility(View.VISIBLE);
            showHome();
        } else {
            Tile focused = isMosaic() && audioSlot >= 0 ? tiles[audioSlot] : previous.tile;
            root.setVisibility(View.VISIBLE);
            applyLayout();
            resumePlayers();
            focused.frame.requestFocus();
        }
        applyArgosSurfaceInsets();
        bringArgosPanelToFront();
    }

    private void recordEngineFailure(Tile tile, String videoId) {
        if (videoId == null || videoId.isEmpty()) return;
        if (!videoId.equals(tile.engineFailedVideoId)) {
            tile.engineFailedVideoId = videoId;
            tile.engineFailures = 0;
        }
        tile.engineFailures++;
        tile.engineFailedAtMs = System.currentTimeMillis();
    }

    private void resumePlayers() {
        // Atrás do MeeTube nenhum tile ressuscita (snapshot novo,
        // onStart): um vídeo por vez, o do MeeTube.
        if (meetubePlayer != null || openingActive) return;
        for (int index = 0; index < visibleTiles; index++) {
            Tile tile = tiles[index];
            if (!isDisplayed(index) || tile.channel == null) continue;
            // Beta209: quadra com dois players vivos (estado ja
            // vazado) renasce limpa em vez de preservar o vazamento.
            int live = (tile.player != null ? 1 : 0)
                    + (tile.youtubePlayer != null ? 1 : 0)
                    + (tile.enginePlayer != null ? 1 : 0)
                    + (tile.pagePlayer != null ? 1 : 0)
                    + (tile.officialPagePlayer != null ? 1 : 0);
            if (live > 1) releasePlayer(tile);
            if (!hasPlayer(tile)) startPlayer(tile);
        }
    }

    /** A tile is playing when the native, embed or engine
     * player is active. */
    private static boolean hasPlayer(Tile tile) {
        return tile.player != null || tile.youtubePlayer != null
                || tile.enginePlayer != null
                || tile.pagePlayer != null
                || tile.officialPagePlayer != null;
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
        final FrameLayout videoFrame;
        final int firstNewsCollection;
        final List<String> newsCountries = new ArrayList<>();
        java.util.Map<String, List<ChannelEntry>> countryEntries;
        boolean countryLoading;
        String pendingCountry = "";
        final List<String> collectionNames = new ArrayList<>();
        YouTubeTilePlayer youtubePreview;
        MeeTubeEnginePlayer enginePreview;
        MeeTubeEmbeddedPlayer pagePreview;
        boolean officialPreviewOnly;
        final ChannelLogos.Badge officialBadge =
                logos.new Badge(MainActivity.this, panels);
        String pagePreviewVideoId = "";
        boolean listsCollapsed;
        List<ChannelEntry> all = Collections.emptyList();
        LivePlayback playback;
        ChannelEntry playing;
        boolean playingFavorite;
        boolean playingFromCountry;
        boolean loading;
        String error;
        int collection;

        ChannelBrowser(Tile tile) {
            this.tile = tile;
            layout.setPadding(dp(28), dp(16), dp(28), dp(14));
            layout.setBackground(LiquidGlass.ambientBackdrop(
                    DesignSystem.AMBIENT_SAPPHIRE, DesignSystem.AMBIENT_VIOLET));
            LinearLayout header = new LinearLayout(MainActivity.this);
            header.setGravity(Gravity.CENTER_VERTICAL);
            LinearLayout.LayoutParams brandSize = new LinearLayout.LayoutParams(dp(58), dp(42));
            brandSize.setMarginEnd(dp(12));
            header.addView(new HomeDesign(panels).logoMark(MainActivity.this), brandSize);
            View sep = new View(MainActivity.this);
            sep.setBackgroundColor(0x2BFFFFFF);
            LinearLayout.LayoutParams sepSize = new LinearLayout.LayoutParams(Math.max(1, dp(1)), dp(22));
            sepSize.setMarginEnd(dp(12));
            header.addView(sep, sepSize);
            TextView title = panels.text(isMosaic() && home == null
                    ? "Canais · quadro " + (tile.index + 1) : "Canais", 24, WHITE, true);
            title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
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
            collectionNames.add("Recentes");
            collectionNames.add("Favoritos");
            for (Source source : sources) collectionNames.add(source.name);
            collectionNames.add("Gaules");
            collectionNames.add(TvAbertaChannels.LIST_NAME);
            collectionNames.add("Mundo 2");
            firstNewsCollection = collectionNames.size();
            updateNewsCountries(newsCatalog());
            collectionAdapter = new ArrayAdapter<String>(MainActivity.this,
                    android.R.layout.simple_list_item_1, collectionNames) {
                @Override public View getView(int position, View recycled, ViewGroup parent) {
                    LinearLayout row;
                    if (recycled == null) {
                        row = new LinearLayout(MainActivity.this);
                        row.setGravity(Gravity.CENTER_VERTICAL);
                        row.setMinimumHeight(dp(44));
                        row.setPadding(dp(11), dp(4), dp(11), dp(4));
                        row.addView(new PremiumIcons.Animated(MainActivity.this,
                                        PremiumIcons.Kind.LISTS),
                                new LinearLayout.LayoutParams(dp(20), dp(20)));
                        TextView label = panels.text("", 15, WHITE, true);
                        label.setSingleLine();
                        label.setEllipsize(TextUtils.TruncateAt.END);
                        LinearLayout.LayoutParams labelSize =
                                new LinearLayout.LayoutParams(0, -2, 1);
                        labelSize.setMarginStart(dp(10));
                        row.addView(label, labelSize);
                    } else {
                        row = (LinearLayout) recycled;
                    }
                    boolean selected = position == collection;
                    PremiumIcons.Animated icon =
                            (PremiumIcons.Animated) row.getChildAt(0);
                    icon.setLooping(false);
                    icon.setHighlighted(selected);
                    icon.setKind(position == 0 ? PremiumIcons.Kind.RECENT
                            : position == 1 ? PremiumIcons.Kind.HEART
                            : position == gaulesCollection()
                                    ? PremiumIcons.Kind.PLAY
                            : position == tvAbertaCollection()
                                    ? PremiumIcons.Kind.CHANNELS
                            : position >= mundo2Collection()
                                    ? PremiumIcons.Kind.GLOBE
                            : PremiumIcons.Kind.LISTS);
                    icon.setActive(position == 1);
                    TextView label = (TextView) row.getChildAt(1);
                    label.setText(getItem(position));
                    label.setTextColor(selected ? DesignSystem.TEXT : DesignSystem.SECONDARY);
                    row.setBackground(selected
                            ? LiquidGlass.panel(MainActivity.this, 0x33FFFFFF, 0x1AFFFFFF,
                                    DesignSystem.RADIUS_SMALL, 0x4DFFFFFF, 1, 0x66FFFFFF)
                            : null);
                    return row;
                }
            };
            collections.setAdapter(collectionAdapter);
            left.addView(collections, new LinearLayout.LayoutParams(-1, 0, 1));
            collections.setOnItemClickListener((parent, view, position, id) -> {
                selectCollection(position);
                if (!listsCollapsed) toggleLists();
            });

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
                playingFromCountry = collection >= tvAbertaCollection();
                if (playing != null && entry.matches(playing.source, playing.channel)
                        && ((playback != null && !playback.failed())
                                || (youtubePreview != null && !youtubePreview.failed())
                                || (enginePreview != null && !enginePreview.failed())
                                || pagePreview != null
                                || officialPreviewOnly)) {
                    openChannel();
                } else preview(entry, collection == 1);
            });
            channels.setOnItemLongClickListener((parent, view, position, id) -> {
                showChannelOptions(results.get(position), () -> {
                    if (collection == 1) all = new ArrayList<>(favoriteEntries());
                    editOrder.setVisibility(collection == 1 && all.size() > 1 ? View.VISIBLE : View.GONE);
                    filter();
                    if (playing != null) channelName.setText(channelLabel(playing.source, playing.channel));
                });
                return true;
            });
            enableListRemoteOk(channels);

            right = addColumn(columns, 2.05f);
            videoFrame = new FrameLayout(MainActivity.this) {
                @Override protected void onMeasure(int width, int height) {
                    int size = Math.min(dp(248), Math.round(MeasureSpec.getSize(width) * 9f / 16));
                    super.onMeasure(width, MeasureSpec.makeMeasureSpec(size, MeasureSpec.EXACTLY));
                }
            };
            videoFrame.setBackground(LiquidGlass.panel(MainActivity.this,
                    DesignSystem.SURFACE_SOFT, DesignSystem.BACKGROUND,
                    18, DesignSystem.BORDER_STRONG, 1, DesignSystem.SPECULAR_TOP));
            videoFrame.setClipToOutline(true);
            surface.setVisibility(View.INVISIBLE);
            surface.setPictureFormat(pictureFormat);
            videoFrame.addView(surface, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
            videoStatus.setGravity(Gravity.CENTER);
            videoFrame.addView(videoStatus, new FrameLayout.LayoutParams(-1, -1));
            officialBadge.setBackground(null);
            officialBadge.setInitialsSize(26);
            officialBadge.setImagePadding(8);
            officialBadge.setVisibility(View.GONE);
            FrameLayout.LayoutParams officialBadgePosition =
                    new FrameLayout.LayoutParams(dp(130), dp(72),
                            Gravity.CENTER);
            officialBadgePosition.bottomMargin = dp(64);
            videoFrame.addView(officialBadge, officialBadgePosition);
            right.addView(videoFrame, new LinearLayout.LayoutParams(-1, -2));
            channelName.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            channelName.setSingleLine();
            channelName.setEllipsize(TextUtils.TruncateAt.END);
            addHomeSection(right, channelName, 14);
            channelSource.setSingleLine();
            channelSource.setEllipsize(TextUtils.TruncateAt.END);
            right.addView(channelSource);
            openVideo = panels.pearlButton(isMosaic() && home == null
                    ? "Usar neste quadro" : "Assistir em tela cheia", this::openChannel);
            openVideo.setEnabled(false);
            openVideo.setAlpha(.45f);
            addHomeSection(right, openVideo, 12);
            listsCollapsed = true;
            applyListsLayout();
        }

        void focusChannels() {
            if (results.isEmpty()) search.requestFocus();
            else channels.requestFocus();
        }

        private void toggleLists() {
            listsCollapsed = !listsCollapsed;
            applyListsLayout();
            if (listsCollapsed) focusChannels();
            else collections.requestFocus();
        }

        private void applyListsLayout() {
            left.setVisibility(listsCollapsed ? View.GONE : View.VISIBLE);
            LinearLayout.LayoutParams position = (LinearLayout.LayoutParams) middle.getLayoutParams();
            position.weight = listsCollapsed ? 1.18f : 1.55f;
            position.setMarginStart(listsCollapsed ? 0 : dp(10));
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
            listHeading.setTextColor(inLists ? DesignSystem.TEXT : DesignSystem.SECONDARY);
            listTitle.setTextColor(inChannels ? DesignSystem.TEXT : DesignSystem.SECONDARY);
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
            column.setBackground(LiquidGlass.panel(MainActivity.this,
                    focused ? DesignSystem.SURFACE_RAISED : DesignSystem.SURFACE,
                    DesignSystem.SURFACE_SOFT, DesignSystem.RADIUS_CARD,
                    focused ? DesignSystem.BORDER_STRONG : DesignSystem.BORDER, 1,
                    focused ? DesignSystem.SPECULAR_TOP : 0x24FFFFFF));
        }

        private android.graphics.drawable.Drawable browserSelector(boolean focused) {
            return focused
                    ? LiquidGlass.panel(MainActivity.this, 0x38FFFFFF, 0x1AFFFFFF,
                            DesignSystem.RADIUS_SMALL, DesignSystem.FOCUS, 2, 0x80FFFFFF)
                    : new android.graphics.drawable.ColorDrawable(Color.TRANSPARENT);
        }

        private LinearLayout addColumn(LinearLayout columns, float weight) {
            LinearLayout column = panels.surface();
            column.setPadding(dp(12), dp(13), dp(12), dp(11));
            LinearLayout.LayoutParams cell = new LinearLayout.LayoutParams(0, -1, weight);
            if (columns.getChildCount() > 0) cell.setMarginStart(dp(10));
            columns.addView(column, cell);
            return column;
        }

        int gaulesCollection() { return firstNewsCollection - 3; }

        int tvAbertaCollection() { return firstNewsCollection - 2; }

        int mundo2Collection() { return firstNewsCollection - 1; }

        void selectCollection(int position) {
            pendingCountry = "";
            if (loading && collection == position) return;
            collection = position;
            editOrder.setVisibility(position == 1 && favoriteEntries().size() > 1 ? View.VISIBLE : View.GONE);
            collectionAdapter.notifyDataSetChanged();
            listTitle.setText(collectionAdapter.getItem(position));
            all = Collections.emptyList();
            loading = false;
            error = null;
            if (position < 2) {
                all = new ArrayList<>(position == 0 ? recent : favoriteEntries());
            } else if (position == gaulesCollection()) {
                all = gaulesChannels();
                refreshReviewedNewsLivesIfStale();
            } else if (position == tvAbertaCollection()) {
                refreshReviewedNewsLivesIfStale();
                all = tvAbertaEntries(newsCatalog());
            } else if (position == mundo2Collection()) {
                refreshReviewedNewsLivesIfStale();
                all = mundo2Entries(newsCatalog());
            } else if (position >= firstNewsCollection) {
                selectNewsCollection(position);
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
                    if (listsCollapsed && search.hasFocus() && search.length() == 0 && !results.isEmpty()) {
                        focusChannels();
                    }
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

        private String countryName(String code) {
            if ("BR".equals(code)) return "Brasil · Notícias";
            Locale portuguese = Locale.forLanguageTag("pt-BR");
            return new Locale("", code).getDisplayCountry(portuguese);
        }

        private void updateNewsCountries(List<NewsCatalog.Entry> catalog) {
            String selected = collection >= firstNewsCollection
                    ? newsCountries.get(collection - firstNewsCollection) : null;
            newsCountries.clear();
            if (countryEntries != null) newsCountries.addAll(countryEntries.keySet());
            for (NewsCatalog.Entry entry : catalog) {
                if (!entry.mundo2 && !TvAbertaChannels.isTvAbertaId(entry.id)
                        && CountryChannels.includes(entry.country)
                        && hasNewsSource(entry)
                        && !newsCountries.contains(entry.country)) {
                    newsCountries.add(entry.country);
                }
            }
            java.text.Collator order = java.text.Collator.getInstance(Locale.forLanguageTag("pt-BR"));
            newsCountries.sort((left, right) -> order.compare(countryName(left), countryName(right)));
            collectionNames.subList(firstNewsCollection, collectionNames.size()).clear();
            for (String country : newsCountries) collectionNames.add(countryName(country));
            if (selected != null) {
                int restored = collectionForCountry(selected);
                if (restored >= 0) collection = restored;
            }
        }

        private boolean hasNewsSource(NewsCatalog.Entry entry) {
            return !GaulesChannels.isGaulesId(entry.id)
                    && (!entry.youtubeChannelId.isEmpty() || !entry.fallbacks.isEmpty()
                            || !entry.officialPageUrl.isEmpty());
        }

        int collectionForCountry(String country) {
            int index = newsCountries.indexOf(country);
            return index < 0 ? -1 : firstNewsCollection + index;
        }

        int collectionForNews(Source source) {
            String id = source.url.substring("news:".length());
            if (GaulesChannels.isGaulesId(id)) return gaulesCollection();
            if (TvAbertaChannels.isTvAbertaId(id)) return tvAbertaCollection();
            for (NewsCatalog.Entry entry : newsCatalog()) {
                if (entry.id.equals(id) && entry.mundo2)
                    return mundo2Collection();
            }
            int separator = id.indexOf(':');
            return separator < 0 ? -1 : collectionForCountry(id.substring(0, separator));
        }

        private void selectNewsCollection(int position) {
            refreshReviewedNewsLivesIfStale();
            all = newsEntries(newsCatalog(), position);
            if (countryEntries == null) {
                loading = true;
                loadCountries();
            }
        }

        private void loadCountries() {
            if (countryEntries != null || countryLoading) return;

            countryLoading = true;
            List<Source> inputs = new ArrayList<>(sources);
            Source world = worldDirectory;
            for (Source source : inputs) {
                if (CountryChannels.WORLD_URL.equals(source.url)) {
                    world = source;
                    break;
                }
            }
            inputs.remove(world);
            inputs.add(world);
            Source worldSource = world;
            loader.execute(() -> loadCountryEntries(inputs, worldSource));
        }

        private void loadCountryEntries(List<Source> inputs, Source world) {
            java.util.Map<Source, List<PlaylistParser.Channel>> playlists = new java.util.LinkedHashMap<>();
            boolean incomplete = false;
            for (Source source : inputs) {
                try {
                    playlists.put(source, source.channels == null
                            ? downloadChannels(source.url) : source.channels);
                } catch (IOException | IllegalArgumentException failure) {
                    incomplete = true;
                }
            }
            CountryChannels classifier = new CountryChannels(
                    playlists.getOrDefault(world, Collections.emptyList()));
            java.util.Map<String, List<ChannelEntry>> grouped = new java.util.HashMap<>();
            for (java.util.Map.Entry<Source, List<PlaylistParser.Channel>> playlist : playlists.entrySet()) {
                for (PlaylistParser.Channel channel : playlist.getValue()) {
                    String country = classifier.country(channel);
                    if (!CountryChannels.includes(country)) continue;
                    PlaylistParser.Channel classified = country.equals(channel.country) ? channel
                            : new PlaylistParser.Channel(channel.name, channel.url, channel.logoUrl, country, channel.group);
                    grouped.computeIfAbsent(country, ignored -> new ArrayList<>())
                            .add(new ChannelEntry(playlist.getKey(), classified));
                }
            }
            try {
                NewsCatalogRepository.refresh(MainActivity.this);
                invalidateNewsCatalog();
            } catch (Exception ignored) {
                // Keep the last catalog alongside the playlists.
            }
            boolean partial = incomplete;
            runOnUiThread(() -> {
                if (browser != this) return;
                for (java.util.Map.Entry<Source, List<PlaylistParser.Channel>> playlist : playlists.entrySet()) {
                    playlist.getKey().channels = playlist.getValue();
                }
                countryEntries = grouped;
                countryLoading = false;
                boolean wasCountry = collection >= firstNewsCollection;
                updateNewsCountries(newsCatalog());
                collectionAdapter.notifyDataSetChanged();
                if (!pendingCountry.isEmpty()) {
                    int target = collectionForCountry(pendingCountry);
                    pendingCountry = "";
                    if (target >= firstNewsCollection) {
                        selectCollection(target);
                        collections.setSelection(target);
                        if (listsCollapsed) focusChannels();
                        return;
                    }
                }
                if (collection == gaulesCollection()) {
                    all = gaulesChannels();
                    filter();
                }
                if (collection == tvAbertaCollection()) {
                    all = tvAbertaEntries(newsCatalog());
                    filter();
                }
                if (collection == mundo2Collection()) {
                    all = mundo2Entries(newsCatalog());
                    filter();
                }
                if (!wasCountry) return;
                if (collection < firstNewsCollection) {
                    selectCollection(collection);
                    return;
                }
                listTitle.setText(collectionAdapter.getItem(collection));
                collections.setSelection(collection);
                loading = false;
                all = newsEntries(newsCatalog(), collection);
                error = partial && all.isEmpty() ? "Algumas listas estão indisponíveis." : null;
                filter();
                selectPlayingRow();
            });
        }

        private List<ChannelEntry> newsEntries(List<NewsCatalog.Entry> catalog, int position) {
            List<ChannelEntry> entries = new ArrayList<>();
            String country = newsCountries.get(position - firstNewsCollection);
            java.util.Set<String> names = new java.util.HashSet<>();
            java.util.Set<String> urls = new java.util.HashSet<>();
            for (NewsCatalog.Entry item : catalog) {
                if (item.mundo2 || TvAbertaChannels.isTvAbertaId(item.id)
                        || !item.country.equals(country)
                        || !hasNewsSource(item)) continue;
                if (!NewsPlaybackPolicy.select(item, reviewedNewsLives).playable()) continue;
                Source newsSource = new Source("Notícias internacionais", "news:" + item.id);
                entries.add(new ChannelEntry(newsSource,
                        new PlaylistParser.Channel(item.name, "", item.logo, country)));
                names.add(CountryChannels.key(item.name));
            }
            if (countryEntries != null) {
                for (ChannelEntry entry : countryEntries.getOrDefault(country, Collections.emptyList())) {
                    String name = CountryChannels.key(entry.channel.name);
                    if (names.contains(name) || !urls.add(entry.channel.url)) continue;
                    names.add(name);
                    entries.add(entry);
                }
            }
            for (NewsCatalog.Entry item : catalog) {
                if (item.mundo2 || TvAbertaChannels.isTvAbertaId(item.id)
                        || !item.country.equals(country)
                        || !hasNewsSource(item)
                        || !names.add(CountryChannels.key(item.name))) continue;
                Source newsSource = new Source("Notícias internacionais", "news:" + item.id);
                entries.add(new ChannelEntry(newsSource,
                        new PlaylistParser.Channel(item.name, "", item.logo, country)));
            }
            java.text.Collator order = java.text.Collator.getInstance(Locale.forLanguageTag("pt-BR"));
            entries.sort((left, right) -> order.compare(left.channel.name, right.channel.name));
            return entries;
        }

        /** Lista "TV Aberta" (trial 2026-12-24): ordem da TV
         * aberta, só sinal/página oficial, sem misturar com as
         * outras listas — Favoritos mistura se ele favoritar.
         * Cultura/TV Brasil continuam também nas listas deles. */
        private List<ChannelEntry> tvAbertaEntries(List<NewsCatalog.Entry> catalog) {
            java.util.Map<String, NewsCatalog.Entry> byId =
                    new java.util.HashMap<>();
            for (NewsCatalog.Entry item : catalog) byId.put(item.id, item);
            List<ChannelEntry> entries = new ArrayList<>();
            for (String id : TvAbertaChannels.IDS) {
                NewsCatalog.Entry item = byId.get(id);
                // Sem rota ainda aparece com status honesto
                // ("Aguardando fonte"); fora do catálogo, não
                // inventa canal.
                if (item == null) continue;
                entries.add(new ChannelEntry(
                        new Source(TvAbertaChannels.LIST_NAME, "news:" + item.id),
                        new PlaylistParser.Channel(
                                item.name, "", item.logo, item.country)));
            }
            return entries;
        }

        /** Lista "Mundo 2": só os canais da expansão marcados
         * no catálogo, jogáveis primeiro e o resto depois (como
         * nas listas por país), ordenados por país e nome para
         * ele testar na TV sem misturar com as outras listas. */
        private List<ChannelEntry> mundo2Entries(List<NewsCatalog.Entry> catalog) {
            List<ChannelEntry> entries = new ArrayList<>();
            for (int pass = 0; pass < 2; pass++) {
                for (NewsCatalog.Entry item : catalog) {
                    if (!item.mundo2 || !hasNewsSource(item)) continue;
                    boolean playable = NewsPlaybackPolicy
                            .select(item, reviewedNewsLives).playable();
                    if (playable != (pass == 0)) continue;
                    entries.add(new ChannelEntry(
                            new Source("Mundo 2", "news:" + item.id),
                            new PlaylistParser.Channel(
                                    item.name, "", item.logo, item.country)));
                }
            }
            java.text.Collator order = java.text.Collator.getInstance(Locale.forLanguageTag("pt-BR"));
            entries.sort((left, right) -> {
                int byCountry = order.compare(
                        countryName(left.channel.country),
                        countryName(right.channel.country));
                return byCountry != 0 ? byCountry
                        : order.compare(left.channel.name, right.channel.name);
            });
            return entries;
        }

        /** Re-bind the news collection rows after a snapshot refresh, so the
         * live status follows the fresh snapshot without reopening the browser. */
        void refreshNewsRows() {
            if (collection < gaulesCollection()) return;
            all = collection == gaulesCollection()
                    ? gaulesChannels()
                    : collection == tvAbertaCollection()
                            ? tvAbertaEntries(newsCatalog())
                            : collection == mundo2Collection()
                                    ? mundo2Entries(newsCatalog())
                                    : newsEntries(newsCatalog(), collection);
            filter();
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
            officialPreviewOnly = false;
            officialBadge.setVisibility(View.GONE);
            openVideo.setText(isMosaic() && home == null
                    ? "Usar neste quadro" : "Assistir em tela cheia");
            playing = entry;
            playingFavorite = fromFavorites;
            channelName.setText(channelLabel(entry.source, entry.channel));
            channelSource.setText(entry.source.name);
            openVideo.setEnabled(true);
            openVideo.setAlpha(1f);
            NewsCatalog.Entry news = newsEntryFor(entry);
            if (news != null) {
                // Prefer the canonical entry from the current list so the
                // playing row matches (matches() compares sources by identity).
                for (ChannelEntry candidate : all) {
                    if (candidate.source.url.equals(entry.source.url)) { playing = candidate; break; }
                }
            }
            channelAdapter.notifyDataSetChanged();
            selectPlayingRow();
            if (news != null) {
                previewNews(news);
                return;
            }
            if (entry.source.url.startsWith("news:")) {
                // Favorited international before the catalog is cached:
                // keep the preview honest; opening it fetches the catalog.
                surface.setVisibility(View.INVISIBLE);
                videoStatus.setText("YouTube: aguardando live verificada");
                return;
            }
            surface.setVideoSize(VideoSize.UNKNOWN);
            surface.setVisibility(View.VISIBLE);
            surface.setKeepScreenOn(true);
            ExoPlayer player = LivePlayback.buildPlayer(MainActivity.this);
            applyPictureScaling(player);
            player.setVideoSurfaceView(surface);
            playback = new LivePlayback(player, entry.channel.url, videoStatus::setText,
                    surface::setVideoSize);
            playback.start();
        }

        /** Live preview of an international news channel in the
         * right column. YouTube lives play on the MeeTube engine
         * without its page (beta129, 720p cap, com o áudio do
         * canal focado como qualquer prévia — beta141, vídeo
         * dele na beta140: YouTube sem áudio em Canais e com
         * áudio em tela cheia; a prévia da home continua muda,
         * ela é retrato, não sintonia); an embed
         * that is not YouTube keeps the embedded tile player.
         * Engine failure retries on the engine or falls back to
         * the approved HLS/DASH signal — the official YouTube
         * player was removed (beta135), never a dead screen.
         * Beta139 (foto/vídeo do Helber na beta138: Canais preso
         * no freio de 8 min, tela cheia na página com a CHV ao
         * vivo): anti-robô/login sem HLS aprovado usa a página
         * em modo prévia (muda, sem foco, sem interface), a rota
         * da conta/SABR que a tela cheia provou — esperar o
         * freio acabar não é reserva. */
        private void previewNews(NewsCatalog.Entry news) {
            refreshReviewedNewsLivesIfStale();
            NewsPlaybackPolicy.Decision decision = NewsPlaybackPolicy.select(news, reviewedNewsLives);
            surface.setVisibility(View.INVISIBLE);
            videoStatus.setText(newsStatusText(news));
            if (MeeTubeChannelRoute.shouldRouteBrowserPreview(
                    decision.videoId, decision.embedded())) {
                // Freio ligado não barra o motor (beta202):
                // sem perguntar ao visitante, a prévia pede à
                // ponte SABR única; HLS aprovado/página em modo
                // prévia só entram se a ponte falhar (onFailed).
                // Estado é do motor (superfície dele); o host não
                // escreve por cima — dois textos no mesmo lugar
                // viravam o embaralhado do vídeo da beta140.
                videoStatus.setText("");
                final MeeTubeEnginePlayer[] playerRef =
                        new MeeTubeEnginePlayer[1];
                MeeTubeEnginePlayer player = new MeeTubeEnginePlayer(
                        MainActivity.this, decision.videoId, 720, false,
                        new MeeTubeEnginePlayer.Listener() {
                            @Override public void onFailed(String reason) {
                                if (enginePreview != playerRef[0]) return;
                                releaseEnginePreview();
                                if (browser != ChannelBrowser.this)
                                    return;
                                // Sem oficial (beta135): reserva
                                // é o HLS/DASH aprovado; anti-robô/
                                // login sem ele troca para a página
                                // em modo prévia (beta139), nunca
                                // espera muda do freio.
                                NewsPlaybackPolicy.Decision nativeDecision =
                                        NewsPlaybackPolicy
                                                .selectNative(news);
                                boolean botOrLogin =
                                        "bot-check".equals(reason)
                                        || "login-required"
                                                .equals(reason);
                                if (nativeDecision.playable())
                                    startNativePreview(nativeDecision);
                                else if (MeeTubeChannelRoute
                                        .shouldOpenPagePreviewFallback(
                                                false, botOrLogin))
                                    startPagePreview(news,
                                            decision.videoId);
                                else videoStatus.setText(
                                        "Prévia indisponível no motor");
                            }
                            @Override public void onPlaying() {
                                if (enginePreview == playerRef[0])
                                    videoStatus.setText("");
                            }
                        });
                playerRef[0] = player;
                enginePreview = player;
                videoFrame.addView(player.view(), 0,
                        new FrameLayout.LayoutParams(-1, -1));
                videoStatus.bringToFront();
                player.start();
                return;
            }
            if (decision.embedded()) {
                // Só embed que não é do YouTube (Dailymotion):
                // o oficial do YouTube foi arrancado (beta135).
                startDailymotionPreview(news, decision);
                return;
            }
            if (decision.officialPage()) {
                // Prévia nunca carrega a WebView: logo + status;
                // abrir sintoniza o player oficial na quadra.
                officialPreviewOnly = true;
                officialBadge.bind(new PlaylistParser.Channel(
                        news.name, "", news.logo, news.country));
                officialBadge.setVisibility(View.VISIBLE);
                videoStatus.setText(TvAbertaChannels.PREVIEW_STATUS);
                openVideo.setText("Abrir transmissão oficial");
                return;
            }
            if (decision.playable()) startNativePreview(decision);
        }

        /** Sinal HLS/DASH aprovado na prévia, como qualquer
         * canal IPTV — a reserva do motor (beta135). */
        private void startNativePreview(
                NewsPlaybackPolicy.Decision decision) {
            surface.setVideoSize(VideoSize.UNKNOWN);
            surface.setVisibility(View.VISIBLE);
            surface.setKeepScreenOn(true);
            ExoPlayer player = LivePlayback.buildPlayer(MainActivity.this);
            applyPictureScaling(player);
            player.setVideoSurfaceView(surface);
            playback = new LivePlayback(player, decision.url, videoStatus::setText,
                    surface::setVideoSize);
            playback.start();
        }

        private void startDailymotionPreview(NewsCatalog.Entry news,
                                          NewsPlaybackPolicy.Decision decision) {
            videoStatus.setText("Carregando…");
            try {
                youtubePreview = new YouTubeTilePlayer(videoFrame, decision.videoId, status -> {
                    videoStatus.setText(status);
                    videoStatus.bringToFront();
                }, new YouTubeTilePlayer.Listener() {
                    @Override public boolean onLiveEnded() { return false; }
                    @Override public boolean onEmbedBlocked() { return false; }
                });
                videoStatus.bringToFront();
                youtubePreview.start();
            } catch (Exception e) {
                Log.w(TAG, "Embed preview failed for " + news.name, e);
                youtubePreview = null;
                videoStatus.setText("Player indisponível · " + embeddedProvider(decision.videoId));
            }
        }

        private void releaseEnginePreview() {
            if (enginePreview == null) return;
            MeeTubeEnginePlayer player = enginePreview;
            enginePreview = null;
            View view = player.view();
            // Beta209: GONE antes de remover.
            view.setVisibility(View.GONE);
            ViewGroup parent = (ViewGroup) view.getParent();
            if (parent != null) parent.removeView(view);
            player.close();
        }

        /** Página em modo prévia (beta139): sem foco e sem a
         * interface dela, direto na live — a rota da conta/SABR
         * da emergência, sem perguntar ao visitante com o freio
         * ligado e sem player oficial. Com o áudio do canal
         * focado (beta141), como a prévia do motor; a cobertura
         * "Carregando…" é dela, o host não escreve por cima. */
        private void startPagePreview(NewsCatalog.Entry news,
                                      String videoId) {
            releasePagePreview();
            videoStatus.setText("");
            final MeeTubeEmbeddedPlayer[] playerRef =
                    new MeeTubeEmbeddedPlayer[1];
            MeeTubeEmbeddedPlayer player = new MeeTubeEmbeddedPlayer(
                    MainActivity.this, videoId, true,
                    new MeeTubeEmbeddedPlayer.Listener() {
                        @Override public void onExit() {
                            onPagePreviewFailed(news, playerRef[0]);
                        }
                        @Override public void onFailed(
                                String reason) {
                            onPagePreviewFailed(news, playerRef[0]);
                        }
                        @Override public void onVideoSize(
                                int width, int height) {
                            if (pagePreview == playerRef[0]
                                    && width > 0 && height > 0)
                                videoStatus.setText("");
                        }
                    });
            playerRef[0] = player;
            pagePreview = player;
            pagePreviewVideoId = videoId;
            player.setAudible(true);
            videoFrame.addView(player.view(), 0,
                    new FrameLayout.LayoutParams(-1, -1));
            videoStatus.bringToFront();
            player.start();
        }

        /** Página de emergência também falhou: HLS aprovado se
         * existe; senão motivo honesto e uma nova tentativa ao
         * fim do freio (ou em 60 s), só se Canais continua no
         * mesmo canal — nunca loop imediato de página. */
        private void onPagePreviewFailed(NewsCatalog.Entry news,
                                         MeeTubeEmbeddedPlayer player) {
            if (pagePreview != player) return;
            releasePagePreview();
            if (browser != ChannelBrowser.this) return;
            NewsPlaybackPolicy.Decision nativeDecision =
                    NewsPlaybackPolicy.selectNative(news);
            if (nativeDecision.playable()) {
                startNativePreview(nativeDecision);
                return;
            }
            long remaining = botCheckRemainingMs();
            videoStatus.setText(remaining > 0
                    ? botWaitingText(remaining)
                    : "Prévia indisponível no motor");
            ChannelEntry selected = playing;
            long delay = Math.max(60_000L, remaining + 5_000L);
            backHandler.postDelayed(() -> {
                if (browser != ChannelBrowser.this
                        || playing != selected
                        || pagePreview != null
                        || enginePreview != null
                        || youtubePreview != null
                        || playback != null) return;
                previewNews(news);
            }, delay);
        }

        private void releasePagePreview() {
            if (pagePreview == null) return;
            MeeTubeEmbeddedPlayer player = pagePreview;
            pagePreview = null;
            pagePreviewVideoId = "";
            View view = player.view();
            // Beta209: GONE antes de remover.
            view.setVisibility(View.GONE);
            ViewGroup parent = (ViewGroup) view.getParent();
            if (parent != null) parent.removeView(view);
            player.close();
        }

        private void selectPlayingRow() {
            if (results.isEmpty()) return;
            for (int index = 0; playing != null && index < results.size(); index++) {
                if (matchesPlayback(results.get(index), playing.source, playing.channel)) {
                    channels.setSelection(index);
                    return;
                }
            }
            channels.setSelection(0);
        }

        void openChannel() {
            if (playing == null) return;
            NewsCatalog.Entry news = newsEntryFor(playing);
            boolean fromFavorites = playingFavorite && !playingFromCountry;
            List<ChannelEntry> order = Collections.emptyList();
            if (playingFromCountry) {
                List<NewsCatalog.Entry> catalog = newsCatalog();
                List<ChannelEntry> entries = new ArrayList<>();
                if (news != null && TvAbertaChannels.isTvAbertaId(news.id)) {
                    entries.addAll(tvAbertaEntries(catalog));
                } else if (news != null && news.mundo2) {
                    entries.addAll(mundo2Entries(catalog));
                } else {
                    for (int position = firstNewsCollection; position < collectionNames.size(); position++) {
                        entries.addAll(newsEntries(catalog, position));
                    }
                }
                if (entries.stream().anyMatch(entry -> matchesPlayback(entry, playing.source, playing.channel))) {
                    order = entries;
                } else if (!tile.countryOrder.isEmpty()) {
                    order = tile.countryOrder;
                }
            }
            // Adopt the preview player instead of destroying it here and
            // recreating it in the tile: the live keeps loading/playing.
            YouTubeTilePlayer preview = youtubePreview;
            youtubePreview = null;
            // Página de emergência da prévia é adotada pela
            // tela cheia no mesmo player/live (beta140); o
            // motor fecha e reabre na mesma live (cache).
            if (pagePreview != null && news != null) {
                pendingBrowserPage = pagePreview;
                pendingBrowserPageVideoId = pagePreviewVideoId;
                pagePreview = null;
                pagePreviewVideoId = "";
            }
            releaseEnginePreview();
            closeChannelBrowser();
            if (news != null) {
                // Same tune path as the news dialog: the tile keeps the
                // stable catalog id and resolves the live on every start.
                tuneInternationalNews(tile, news, fromFavorites, preview);
                tile.countryOrder = order;
                resumePlayers();
                return;
            }
            if (preview != null) preview.close();
            tune(tile, playing, fromFavorites);
            tile.countryOrder = order;
            resumePlayers();
        }

        void releasePreview() {
            if (youtubePreview != null) youtubePreview.close();
            youtubePreview = null;
            releaseEnginePreview();
            releasePagePreview();
            officialPreviewOnly = false;
            officialBadge.setVisibility(View.GONE);
            if (playback != null) playback.close();
            playback = null;
            surface.setKeepScreenOn(false);
            surface.setVisibility(View.GONE);
        }

        boolean moveAcross(int key) {
            View focus = getCurrentFocus();
            if (key == KeyEvent.KEYCODE_DPAD_RIGHT && focus == collections) {
                int selected = collections.getSelectedItemPosition();
                if (selected >= 0 && selected != collection) selectCollection(selected);
                toggleLists();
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
        private final LiquidGlass.AudioEqualizerView playingEq;
        private final PremiumIcons.Animated star;

        ChannelRow() {
            super(MainActivity.this);
            setGravity(Gravity.CENTER_VERTICAL);
            setMinimumHeight(dp(56));
            setPadding(dp(10), dp(5), dp(12), dp(5));
            mark = logos.new Badge(MainActivity.this, panels);
            addView(mark, new LinearLayout.LayoutParams(dp(42), dp(38)));
            LinearLayout labels = panels.column();
            labels.setPadding(dp(11), 0, dp(8), 0);
            name = panels.text("", 16, WHITE, true);
            name.setSingleLine();
            name.setEllipsize(TextUtils.TruncateAt.END);
            labels.addView(name);
            detail = panels.text("", 12, MUTED, false);
            detail.setSingleLine();
            detail.setEllipsize(TextUtils.TruncateAt.END);
            labels.addView(detail);
            addView(labels, new LinearLayout.LayoutParams(0, -2, 1));
            playingEq = new LiquidGlass.AudioEqualizerView(MainActivity.this, DesignSystem.LIVE);
            LinearLayout.LayoutParams eqPos = new LinearLayout.LayoutParams(dp(14), dp(12));
            eqPos.setMarginEnd(dp(10));
            playingEq.setVisibility(View.GONE);
            addView(playingEq, eqPos);
            star = new PremiumIcons.Animated(MainActivity.this,
                    PremiumIcons.Kind.HEART);
            addView(star, new LinearLayout.LayoutParams(dp(20), dp(20)));
        }

        void bind(ChannelEntry entry, boolean playing) {
            mark.bind(entry.channel);
            name.setText(channelLabel(entry.source, entry.channel));
            detail.setText(playing ? newsRowDetail(entry)
                    + "  ·  Ao vivo agora" : newsRowDetail(entry));
            detail.setTextColor(playing ? DesignSystem.LIVE : MUTED);
            playingEq.setVisibility(playing ? View.VISIBLE : View.GONE);
            NewsCatalog.Entry news = newsEntryFor(entry);
            boolean saved = news != null
                    ? NewsFavorites.contains(MainActivity.this, news.id)
                    : favoriteIndex(entry.source, entry.channel) >= 0;
            // Heart always present so the selected row can loop it:
            // filled gold = favorite, outline = not saved.
            star.setLooping(false);
            star.setActive(saved);
            star.setVisibility(View.VISIBLE);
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

    private String installedVersionLabel() {
        return "Versão instalada: " + BuildConfig.VERSION_NAME + " (" + BuildConfig.VERSION_CODE + ")";
    }

    private void showSettings() {
        showMenu("Configurações", null, java.util.Arrays.asList(
                        "Minhas listas", "Argos Orbis",
                        "Conta Google do YouTube",
                        "Atualizar aplicativo"),
                position -> {
                    if (position == 0) manageSources();
                    else if (position == 1) showArgosSettings();
                    else if (position == 2) showYouTubeAccount();
                    else showUpdates();
                });
    }

    /** Beta182 (Helber aprovou login Google contra anti-robo):
     * entrada visivel para a conta do YouTube no MeeTube
     * embutido. O login e o do proprio MeeTube: codigo na tela
     * para confirmar em yt.be/activate no celular, nenhuma
     * senha digitada no Mosaico nem no chat. A sessao fica
     * guardada no aparelho (cookies + armazenamento da pagina,
     * gravados com flush) e a pagina de emergencia anti-robo
     * passa a tocar com a conta. Sair/trocar de conta e nas
     * configuracoes da propria pagina do MeeTube. */
    private void showYouTubeAccount() {
        message("Conta Google do YouTube",
                "Vou abrir o YouTube embutido. Nas configuracoes "
                + "dele, escolha entrar com sua conta: aparece um "
                + "codigo na tela para confirmar no celular em "
                + "yt.be/activate. Nenhuma senha e digitada aqui. "
                + "Depois de entrar, a sessao fica guardada neste "
                + "aparelho e os canais param de cair na espera "
                + "anti-robo.");
        openMeeTubeEmbedded();
    }

    /**
     * Configurações → Argos Orbis: status do último contato e o L
     * sempre ligado. Não há toggle nem escolha do botão YouTube:
     * o botão da home abre o MeeTube embutido direto e todo alerta
     * recolhe em L (Helber, 2026-12-20).
     */
    private void showArgosSettings() {
        long lastContact = Math.max(ArgosEventBridge.lastContactMs(),
                storage.getLong(ArgosSettings.PREF_LAST_CONTACT_MS, 0L));
        showMenu("Argos Orbis",
                ArgosSettings.lastContactLabel(lastContact),
                java.util.Collections.singletonList(
                        ArgosSettings.squeezeLabel()),
                position -> showArgosSettings());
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
            showMenu(source.name, null,
                    java.util.Arrays.asList("Ver endereço da lista", "Atualizar canais", "Remover lista"), action -> {
                if (action == 0) showSourceAddress(source);
                else if (action == 1) loadSource(source, this::manageSources);
                else confirmRemoveSource(source);
            });
        });
    }

    private void showSourceAddress(Source source) {
        LinearLayout panel = panels.surface();
        Dialog dialog = panels.dialog(panel);
        panels.heading(panel, source.name, null);

        LinearLayout content = new LinearLayout(this);
        content.setGravity(Gravity.CENTER_VERTICAL);
        addHomeSection(panel, content, 10);
        try {
            BitMatrix matrix = new QRCodeWriter().encode(source.url, BarcodeFormat.QR_CODE,
                    512, 512, Collections.singletonMap(EncodeHintType.CHARACTER_SET, "UTF-8"));
            int width = matrix.getWidth();
            int height = matrix.getHeight();
            int[] pixels = new int[width * height];
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    pixels[y * width + x] = matrix.get(x, y) ? Color.BLACK : Color.WHITE;
                }
            }
            ImageView qr = new ImageView(this);
            qr.setContentDescription("QR Code do endereço da lista");
            qr.setImageBitmap(Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888));
            qr.setScaleType(ImageView.ScaleType.FIT_CENTER);
            LinearLayout.LayoutParams imageSize = new LinearLayout.LayoutParams(dp(200), dp(200));
            imageSize.setMarginEnd(dp(14));
            content.addView(qr, imageSize);
        } catch (WriterException | IllegalArgumentException error) {
            // The address stays available as text if it cannot fit in a QR code.
        }

        LinearLayout addressPanel = panels.column();
        content.addView(addressPanel, new LinearLayout.LayoutParams(0, -2, 1));
        TextView label = panels.text("Endereço da lista", 15, WHITE, true);
        addressPanel.addView(label);
        ScrollView addressScroll = new ScrollView(this);
        addressScroll.setFillViewport(false);
        TextView address = panels.text(source.url, 14, MUTED, false);
        addressScroll.addView(address, new ScrollView.LayoutParams(-1, -2));
        addHomeSection(addressPanel, addressScroll, 6);
        addressScroll.getLayoutParams().height = dp(115);

        TextView close = panels.button("Fechar", dialog::dismiss);
        addHomeSection(panel, close, 12);
        panels.show(dialog, 560, -2, Gravity.CENTER);
        close.requestFocus();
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
            try (java.io.InputStream stream = connection.getInputStream();
                 java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream()) {
                byte[] buffer = new byte[8192];
                int length;
                while ((length = stream.read(buffer)) != -1) {
                    if (bytes.size() + length > 32 * 1024 * 1024) {
                        throw new IOException("Lista grande demais");
                    }
                    bytes.write(buffer, 0, length);
                }
                byte[] body = bytes.toByteArray();
                String playlist = new String(body, StandardCharsets.UTF_8);
                if (playlist.indexOf('\uFFFD') >= 0) {
                    playlist = new String(body, java.nio.charset.Charset.forName("windows-1252"));
                }
                List<PlaylistParser.Channel> channels = PlaylistParser.parse(new java.io.StringReader(playlist),
                        URI.create(connection.getURL().toExternalForm()));
                if (channels.isEmpty()) throw new IOException("Lista sem canais");
                return channels;
            }
        } finally {
            connection.disconnect();
        }
    }

    private void startPlayer(Tile tile) {
        if (meetubePlayer != null) return;
        if (tile.source != null && tile.source.url.startsWith("news:")) {
            refreshReviewedNewsLivesIfStale();
            String newsId = tile.source.url.substring("news:".length());
            NewsCatalog.Entry current = null;
            for (NewsCatalog.Entry candidate : newsCatalog()) {
                if (candidate.id.equals(newsId)) {
                    current = candidate;
                    break;
                }
            }
            if (current == null) {
                // Restored composition before the catalog is cached: keep
                // the pane, fetch the catalog, then start it.
                releasePlayer(tile);
                tile.surface.setVisibility(View.GONE);
                tile.center.setText("Carregando…");
                loader.execute(() -> {
                    try { NewsCatalogRepository.refresh(this); invalidateNewsCatalog(); }
                    catch (Exception ignored) { /* Placeholder stays visible. */ }
                    runOnUiThread(() -> {
                        if (!isFinishing() && !isDestroyed() && browser == null
                                && meetubePlayer == null
                                && (home == null || tile == homePreviewTile)
                                && tile.source != null && tile.source.url.equals("news:" + newsId)
                                && (isDisplayed(tile.index) || tile == homePreviewTile))
                            startPlayer(tile);
                    });
                });
                return;
            }
            NewsPlaybackPolicy.Decision decision =
                    NewsPlaybackPolicy.select(current, reviewedNewsLives);
            if (!decision.playable()) {
                releasePlayer(tile);
                tile.surface.setVisibility(View.INVISIBLE);
                tile.center.setText("Transmissão internacional indisponível ou não validada");
                return;
            }
            if (decision.embedded()) {
                // Todos os canais do YouTube: motor do MeeTube
                // sem abrir o aplicativo/página dele — tela
                // cheia, quadra do mosaico 2/3/4, prévia da home
                // e qualquer outra superfície (beta129). O
                // player oficial do YouTube foi arrancado
                // (beta135): falha do motor tenta de novo
                // nascendo na cabeça da live ou cai para o
                // HLS/DASH aprovado, sem atraso. Com o freio
                // anti-robô ligado (beta138) nenhuma superfície
                // pergunta ao visitante: HLS aprovado toca já;
                // tela cheia sem essa reserva abre a página de
                // emergência direto na live; quadra do mosaico
                // espera o freio acabar com o motivo na tela e
                // uma única sondagem agendada (prévia única de
                // Canais/home usa a página em modo prévia,
                // beta139). Embed que não é
                // do YouTube (Dailymotion) segue no player
                // embutido de sempre.
                if (MeeTubeChannelRoute.isYouTubeVideoId(
                        decision.videoId)) {
                    boolean fullscreen = meetubeRouteFor(tile,
                            decision.videoId, decision.embedded());
                    // Freio ligado não barra o motor (beta202):
                    // quadra e tela cheia nascem no NativeVideo
                    // e, no BotCheck sem reperguntar o visitante,
                    // pedem à ponte SABR autenticada única. HLS
                    // aprovado, página de emergência e espera do
                    // freio só entram se a ponte falhar — o fail
                    // bot-check/login-required de sempre, nos
                    // handlers que já existiam.
                    if (fullscreen) {
                        openMeeTubeChannel(tile, decision.videoId);
                    } else {
                        startEngineTile(tile, current,
                                decision.videoId);
                    }
                } else {
                    startDailymotionPlayer(tile, current,
                            decision.videoId);
                }
                return;
            }
            if (decision.officialPage()) {
                // Gate central: player oficial na quadra do
                // mosaico ou em tela cheia; prévia da
                // home/Canais ou tile fora de exibição viram
                // logo + status, sem WebView carregando.
                if (!officialPageSurface(tile))
                    showOfficialPagePlaceholder(tile);
                else
                    startOfficialPageTile(tile, current, decision.url);
                return;
            }
            // Re-resolve from the approved catalog on each player start,
            // including activity resume. Never reuse an expired saved URL.
            releasePlayer(tile);
            tile.channel = new PlaylistParser.Channel(current.name, decision.url, current.logo);
            tile.source.channels = Collections.singletonList(tile.channel);
            startExoPlayer(tile);
            return;
        }
        releasePlayer(tile);
        startExoPlayer(tile);
    }

    /** Official YouTube live for a news tile, in its own WebView. The stable
     * catalog id stays the tile identity; the video id is resolved on every
     * start, so a new live for the same channel is picked up automatically. */
    private static String embeddedProvider(String videoId) {
        return videoId != null && videoId.startsWith("dailymotion:") ? "Dailymotion" : "YouTube";
    }

    private YouTubeTilePlayer.Listener youtubeListener(Tile tile, NewsCatalog.Entry entry,
                                                       String videoId) {
        return new YouTubeTilePlayer.Listener() {
            @Override public void onQuality(String quality) {
                String provider = embeddedProvider(videoId);
                tile.streamInfo = quality.isEmpty() ? provider : provider + " · " + quality;
                refreshStreamInfo(tile);
            }

            @Override public boolean onLiveEnded() {
                return restartYouTubeWithNewVideo(tile, entry, videoId);
            }

            @Override public boolean onEmbedBlocked() {
                return startNewsFallbackPlayer(tile, entry);
            }
        };
    }

    /** Quadra no motor sem página, teto 720p do mosaico. */
    private void startEngineTile(Tile tile, NewsCatalog.Entry entry,
                                 String videoId) {
        // Beta209: sintonia nova libera a quadra INTEIRA antes
        // de nascer -- pagina de emergencia ou player oficial
        // vivos sob o motor novo eram a segunda superficie do
        // vazamento na troca de canal. Reuso do mesmo motor
        // libera so os outros tipos.
        if (tile.enginePlayer != null
                && videoId.equals(tile.enginePlayer.videoId())
                && !tile.enginePlayer.failed()) {
            releaseNativePlayer(tile);
            releaseYouTubePlayer(tile);
            releasePagePlayer(tile);
            releaseOfficialPagePlayer(tile);
        } else {
            releasePlayer(tile);
        }
        tile.surface.setVisibility(View.INVISIBLE);
        tile.center.setTextColor(WHITE);
        tile.surface.setKeepScreenOn(true);
        tile.channel = new PlaylistParser.Channel(entry.name, "",
                entry.logo, entry.country);
        tile.source.channels = Collections.singletonList(tile.channel);
        tile.streamInfo = "MeeTube";
        if (tile.enginePlayer != null
                && videoId.equals(tile.enginePlayer.videoId())
                && !tile.enginePlayer.failed()) {
            tile.center.setText("");
            setTileAudio(tile);
            return;
        }
        releaseEnginePlayer(tile);
        // Estado é do motor; tile.center por cima duplicava
        // o texto (beta141, mesmo embaralhado de Canais).
        tile.center.setText("");
        // O listener precisa reconhecer o próprio player, mas ele
        // ainda está sendo construído: a referência nasce num
        // suporte final e é preenchida logo após o construtor.
        // Callback durante a construção compara com null e é
        // ignorado, sem derrubar a quadra nem trocar o player.
        final MeeTubeEnginePlayer[] playerRef =
                new MeeTubeEnginePlayer[1];
        MeeTubeEnginePlayer player = new MeeTubeEnginePlayer(
                this, videoId, 720, false,
                new MeeTubeEnginePlayer.Listener() {
                    @Override public void onFailed(String reason) {
                        if (tile.enginePlayer != playerRef[0]) return;
                        recordEngineFailure(tile, videoId);
                        releaseEnginePlayer(tile);
                        // Proteção/live encerrada/anti-robô/login
                        // (o resto tenta de novo no motor):
                        // reserva é o HLS/DASH aprovado; quadra
                        // nunca abre página — anti-robô espera o
                        // freio com o motivo na tela e uma única
                        // sondagem agendada, oficial nunca
                        // (beta135/138).
                        if ((isDisplayed(tile.index)
                                || tile == homePreviewTile)
                                && browser == null
                                && !startNativeFallbackPlayer(
                                        tile, entry)) {
                            long remaining = botCheckRemainingMs();
                            boolean botOrLogin =
                                    "bot-check".equals(reason)
                                    || "login-required".equals(reason);
                            if (botOrLogin && isMosaic()
                                    && MeeTubeChannelRoute
                                            .shouldOpenMosaicPageFallback(
                                                    false, true,
                                                    mosaicPageCount(tile))) {
                                startPageTile(tile, entry, videoId);
                            } else if ("bot-check".equals(reason)
                                    && remaining > 0) {
                                showBotWaiting(tile, entry, videoId,
                                        remaining);
                                if (!transferMosaicPageTo(tile,
                                        audioSlot == tile.index))
                                    scheduleEngineRetry(tile, entry,
                                            remaining + 5_000L);
                            } else if ("login-required"
                                            .equals(reason)
                                    || "UNPLAYABLE".equals(reason)) {
                                tile.center.setText(
                                        "Live indisponível para "
                                                + "visitante · nova "
                                                + "tentativa em 10 min");
                                scheduleEngineRetry(tile, entry,
                                        600_000L);
                            } else if ("live encerrada"
                                    .equals(reason)) {
                                tile.center.setText(
                                        "Jornal terminou · "
                                        + "buscando a próxima "
                                        + "live…");
                                scheduleNextLive(tile, entry,
                                        videoId);
                            } else {
                                tile.center.setText(
                                        "Reconectando no motor…");
                                scheduleEngineRetry(tile, entry);
                            }
                        }
                    }
                    @Override public void onVideoSize(
                            int width, int height) {
                        if (tile.enginePlayer != playerRef[0]) return;
                        tile.streamInfo = MeeTubeChannelRoute
                                .streamInfoLabel(width, height);
                        refreshStreamInfo(tile);
                    }
                    @Override public void onPlaying() {
                        if (tile.enginePlayer == playerRef[0]) {
                            tile.center.setText("");
                            tile.engineFailures = 0;
                            tile.engineFailedVideoId = "";
                            tile.endedVideoId = "";
                            tile.refresh();
                        }
                    }
                });
        playerRef[0] = player;
        tile.enginePlayer = player;
        tile.videoArea.addView(player.view(),
                new FrameLayout.LayoutParams(-1, -1));
        player.start();
        setTileAudio(tile);
    }

    /** Paginas de emergencia abertas nas outras quadras. */
    private int mosaicPageCount(Tile tile) {
        int count = 0;
        for (int index = 0; index < visibleTiles; index++)
            if (tiles[index] != tile
                    && tiles[index].pagePlayer != null)
                count++;
        return count;
    }

    /** Única página de emergência na quadra do mosaico
     * (beta140): modo prévia (interface da página escondida e
     * coberta até o quadro), áudio da quadra focada, expandir
     * adota o mesmo player. Falha dela agenda nova tentativa
     * ao fim do freio, sem loop de página. */
    private void startPageTile(Tile tile, NewsCatalog.Entry entry,
                               String videoId) {
        if (tile.pagePlayer != null
                && videoId.equals(tile.pageVideoId)) {
            // Beta209: reuso libera os outros tipos da quadra.
            releaseNativePlayer(tile);
            releaseYouTubePlayer(tile);
            releaseEnginePlayer(tile);
            releaseOfficialPagePlayer(tile);
            setTileAudio(tile);
            return;
        }
        releasePlayer(tile);
        tile.surface.setVisibility(View.INVISIBLE);
        tile.center.setTextColor(WHITE);
        showTileArtwork(tile, entry, videoId);
        tile.center.setGravity(Gravity.BOTTOM
                | Gravity.CENTER_HORIZONTAL);
        tile.center.setPadding(dp(24), 0, dp(24), dp(28));
        long remaining = botCheckRemainingMs();
        tile.center.setText(remaining > 0
                ? "Carregando página de emergência · "
                        + botWaitingText(remaining)
                : "Carregando página de emergência…");
        tile.surface.setKeepScreenOn(true);
        tile.channel = new PlaylistParser.Channel(entry.name, "",
                entry.logo, entry.country);
        tile.source.channels = Collections.singletonList(tile.channel);
        tile.streamInfo = "MeeTube";
        final MeeTubeEmbeddedPlayer[] playerRef =
                new MeeTubeEmbeddedPlayer[1];
        MeeTubeEmbeddedPlayer player = new MeeTubeEmbeddedPlayer(
                this, videoId, true,
                new MeeTubeEmbeddedPlayer.Listener() {
                    @Override public void onExit() {
                        onPageTileFailed(tile, entry, playerRef[0]);
                    }
                    @Override public void onFailed(String reason) {
                        onPageTileFailed(tile, entry, playerRef[0]);
                    }
                    @Override public void onVideoSize(
                            int width, int height) {
                        if (tile.pagePlayer != playerRef[0]) return;
                        tile.streamInfo = MeeTubeChannelRoute
                                .streamInfoLabel(width, height);
                        tile.center.setText("");
                        tile.officialPlaceholder = false;
                        tile.refresh();
                        refreshStreamInfo(tile);
                    }
                });
        playerRef[0] = player;
        tile.pagePlayer = player;
        tile.pageVideoId = videoId;
        tile.videoArea.addView(player.view(),
                new FrameLayout.LayoutParams(-1, -1));
        player.start();
        setTileAudio(tile);
        tile.refresh();
    }

    private void onPageTileFailed(Tile tile,
                                  NewsCatalog.Entry entry,
                                  MeeTubeEmbeddedPlayer player) {
        if (tile.pagePlayer != player) return;
        String failedVideoId = tile.pageVideoId;
        releasePagePlayer(tile);
        if (!isDisplayed(tile.index) || browser != null
                || meetubePlayer != null) return;
        if (startNativeFallbackPlayer(tile, entry)) return;
        long remaining = botCheckRemainingMs();
        if (remaining > 0)
            showBotWaiting(tile, entry, failedVideoId, remaining);
        else {
            tile.center.setText("Reconectando no motor…");
            tile.refresh();
        }
        scheduleEngineRetry(tile, entry,
                Math.max(60_000L, remaining + 5_000L));
    }

    /** Player oficial da emissora (TV Aberta): toca na quadra
     * do mosaico 2/3/4 e em tela cheia, um por quadra —
     * sintonizar outra emissora não fecha a irmã. Login/DRM
     * são da própria emissora, dentro do player dela; o vídeo
     * pronto enche a quadra sem vitrine em volta. O L desenha
     * por cima como em toda superfície; controle da página só
     * pelo menu do canal, Voltar devolve ao Mosaico. */
    private void startOfficialPageTile(Tile tile,
                                       NewsCatalog.Entry entry,
                                       String url) {
        if (!officialPageSurface(tile)) {
            showOfficialPagePlaceholder(tile);
            return;
        }
        if (tile.officialPagePlayer != null
                && url.equals(tile.officialPagePlayer.url())
                && !tile.officialPagePlayer.failed()) {
            // Beta209: reuso libera os outros tipos da quadra.
            releaseNativePlayer(tile);
            releaseYouTubePlayer(tile);
            releaseEnginePlayer(tile);
            releasePagePlayer(tile);
            tile.officialPlaceholder = false;
            setTileAudio(tile);
            tile.refresh();
            return;
        }
        releasePlayer(tile);
        tile.surface.setVisibility(View.INVISIBLE);
        tile.center.setTextColor(WHITE);
        tile.surface.setKeepScreenOn(true);
        tile.channel = new PlaylistParser.Channel(entry.name, "",
                entry.logo, entry.country);
        tile.source.channels = Collections.singletonList(tile.channel);
        // Honesto: página oficial, sem prometer resolução/codec.
        tile.streamInfo = TvAbertaChannels.BAND_EMBED.equals(url) ? "Band · VidKS"
                : TvAbertaChannels.PAGE_STATUS;
        String backup = NewsPlaybackPolicy.pageAfterFailure(entry, url);
        try {
            OfficialPagePlayer player = new OfficialPagePlayer(
                    this, url, tile.center::setText,
                    new OfficialPagePlayer.Listener() {
                        @Override public void onFailed(String reason) {
                            if (!backup.isEmpty()) {
                                OfficialPagePlayer previous = tile.officialPagePlayer;
                                tile.videoArea.post(() -> {
                                    if (previous != null && tile.officialPagePlayer == previous)
                                        startOfficialPageTile(tile, entry, backup);
                                });
                            }
                            tile.refresh();
                        }
                    });
            tile.officialPagePlayer = player;
            tile.videoArea.addView(player.view(),
                    new FrameLayout.LayoutParams(-1, -1));
            player.start();
        } catch (Exception e) {
            Log.w(TAG, "Official page failed for " + entry.name, e);
            releaseOfficialPagePlayer(tile);
            if (!backup.isEmpty()) {
                startOfficialPageTile(tile, entry, backup);
                return;
            }
            tile.center.setText(
                    "Player oficial indisponível · OK tenta de novo");
        }
        setTileAudio(tile);
        tile.refresh();
    }

    private void startDailymotionPlayer(Tile tile, NewsCatalog.Entry entry, String videoId) {
        // Só o embed Dailymotion entra aqui: id do YouTube é
        // motor do MeeTube, nunca player oficial (beta135).
        // Id que não é nem YouTube nem Dailymotion não vira
        // motor com id inválido: cai para o HLS/DASH aprovado
        // ou estado honesto, como na falha de criação abaixo.
        if (MeeTubeChannelRoute.isYouTubeVideoId(videoId)) {
            startEngineTile(tile, entry, videoId);
            return;
        }
        if (!MeeTubeChannelRoute.officialEmbedAllowed(videoId)) {
            // Beta209: ramo sem nascimento tambem libera a
            // quadra inteira (a reserva nativa libera de novo,
            // idempotente).
            if (!startNativeFallbackPlayer(tile, entry)) {
                releasePlayer(tile);
                tile.center.setText("Player indisponível · "
                        + embeddedProvider(videoId));
            }
            return;
        }
        // A tile has exactly one live player. Switching IPTV -> embed
        // (favorites, browser, mosaic, lateral channel change) must stop
        // and release the native player first; hiding its surface alone
        // left the IPTV audio playing over the embed picture.
        // Beta209: quadra inteira liberada (pagina de
        // emergencia e player oficial incluidos), nao so
        // nativo+motor.
        releaseNativePlayer(tile);
        releaseEnginePlayer(tile);
        releasePagePlayer(tile);
        releaseOfficialPagePlayer(tile);
        tile.streamInfo = embeddedProvider(videoId);
        tile.surface.setVisibility(View.INVISIBLE);
        tile.center.setTextColor(WHITE);
        tile.surface.setKeepScreenOn(true);
        boolean gaules = GaulesChannels.isGaulesId(entry.id);
        tile.channel = new PlaylistParser.Channel(
                GaulesChannels.displayName(entry), "",
                gaules ? KickLive.LOGO : entry.logo, entry.country);
        tile.source.channels = Collections.singletonList(tile.channel);
        try {
            if (tile.youtubePlayer != null) {
                // Channel change reuses the WebView and the loaded IFrame
                // API: only the video changes, so switching internationals
                // does not restart the player from zero.
                tile.youtubePlayer.reuse(videoId, tile.center::setText,
                        youtubeListener(tile, entry, videoId));
            } else {
                tile.youtubePlayer = new YouTubeTilePlayer(tile.videoArea, videoId, tile.center::setText,
                        youtubeListener(tile, entry, videoId));
                tile.youtubePlayer.start();
            }
            setTileAudio(tile);
        } catch (Exception e) {
            // Creating the WebView player can throw (missing
            // or broken System WebView). An uncaught throw here runs on the UI
            // thread, kills the process and drops the user back to the TV
            // launcher. Never let a single tile take the whole app down.
            Log.w(TAG, "Embed tile player failed for " + entry.name + " (" + videoId + ")", e);
            // Never drop the reference without closing: a reused player
            // that threw mid-switch could otherwise keep its audio alive.
            releaseYouTubePlayer(tile);
            if (!startNativeFallbackPlayer(tile, entry)) {
                tile.center.setText("Player indisponível · " + embeddedProvider(videoId));
            }
        }
    }

    /** Reserva do motor/embed: sinal HLS/DASH aprovado do
     * próprio canal no player nativo, na borda da live. */
    private boolean startNativeFallbackPlayer(Tile tile, NewsCatalog.Entry entry) {
        NewsPlaybackPolicy.Decision fallback = NewsPlaybackPolicy.selectNative(entry);
        if (!fallback.playable()) return false;
        releasePlayer(tile);
        tile.channel = new PlaylistParser.Channel(
                GaulesChannels.displayName(entry), fallback.url,
                GaulesChannels.isGaulesId(entry.id)
                        ? KickLive.LOGO : entry.logo,
                entry.country);
        tile.source.channels = Collections.singletonList(tile.channel);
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
        if (tile.youtubePlayer == null)
            return startNativeFallbackPlayer(tile, entry);
        NewsPlaybackPolicy.Decision fallback = NewsPlaybackPolicy.selectNative(entry);
        if (!fallback.playable()) return false;
        releasePlayer(tile);
        tile.channel = new PlaylistParser.Channel(
                GaulesChannels.displayName(entry), fallback.url,
                GaulesChannels.isGaulesId(entry.id)
                        ? KickLive.LOGO : entry.logo,
                entry.country);
        tile.source.channels = Collections.singletonList(tile.channel);
        startExoPlayer(tile);
        return true;
    }

    private void startExoPlayer(Tile tile) {
        // Same one-live-player invariant in the other direction:
        // YouTube -> IPTV (and IPTV -> IPTV restarts) release whatever
        // was playing before the new native player is created, even if
        // a caller forgot to release first.
        // Beta209: liberacao COMPLETA (motor, pagina de
        // emergencia e player oficial incluidos) -- antes so
        // embed+nativo saiam e a pagina antiga seguia viva
        // sob o canal novo na troca.
        releasePlayer(tile);
        tile.surface.setVideoSize(VideoSize.UNKNOWN);
        tile.surface.setVisibility(View.VISIBLE);
        tile.center.setTextColor(WHITE);
        tile.surface.setKeepScreenOn(true);
        tile.streamInfo = "";
        tile.player = LivePlayback.buildPlayer(this);
        applyDecodeCap(tile);
        applyPictureScaling(tile.player);
        tile.player.setVideoSurfaceView(tile.surface);
        setTileAudio(tile);
        tile.playback = new LivePlayback(tile.player, tile.channel.url, tile.center::setText,
                tile.surface::setVideoSize, info -> {
                    boolean firstDetails = tile.streamInfo.isEmpty() && !info.isEmpty();
                    tile.streamInfo = info;
                    refreshStreamInfo(tile);
                    if (firstDetails && channelBanner != null && bannerTile == tile) {
                        channelBanner.registerInteraction();
                    }
                });
        NewsCatalog.Entry entry = newsEntryFor(tile);
        String page = NewsPlaybackPolicy.pageAfterFailure(entry, tile.channel.url);
        if (!page.isEmpty()) {
            tile.playback.onTerminalFailure(() -> startOfficialPageTile(tile, entry, page));
        }
        tile.playback.start();
    }

    /**
     * Teto de decode do tile: mosaico 2/3/4 limita a 720p (ou
     * tamanho do quadro, menor) p/ os decoders do Fire Stick
     * não disputarem 1080p/4K em quadro pequeno; tela cheia/
     * Retomar volta qualidade cheia. Só adaptativo nativo
     * (HLS/DASH/Kick); YouTube não permite forçar. Selo de
     * resolução segue o sinal real (LivePlayback).
     */
    @OptIn(markerClass = UnstableApi.class)
    private void applyDecodeCap(Tile tile) {
        if (tile.player == null) return;
        int[] cap = DecodeCap.capFor(
                isMosaic() ? visibleTiles : 1,
                tile.frame.getWidth(), tile.frame.getHeight());
        tile.player.setTrackSelectionParameters(
                tile.player.getTrackSelectionParameters()
                        .buildUpon()
                        .setMaxVideoSize(
                                cap == null
                                        ? Integer.MAX_VALUE
                                        : cap[0],
                                cap == null
                                        ? Integer.MAX_VALUE
                                        : cap[1])
                        .build());
    }

    private void setTileAudio(Tile tile) {
        // The home feature preview is always muted: it is a picture of
        // the last channel, not a second audible player.
        boolean audible = tile.index == audioSlot && tile != homePreviewTile;
        if (tile.youtubePlayer != null) tile.youtubePlayer.setAudible(audible);
        if (tile.enginePlayer != null) tile.enginePlayer.setAudible(audible);
        if (tile.pagePlayer != null) tile.pagePlayer.setAudible(audible);
        if (tile.officialPagePlayer != null) tile.officialPagePlayer.setAudible(audible);
        if (tile.player == null) return;
        // No early return above: if a native player somehow coexists
        // with the YouTube player, it must be silenced, never left
        // audible under the YouTube picture.
        boolean nativeAudible = audible && tile.youtubePlayer == null
                && tile.enginePlayer == null
                && tile.pagePlayer == null
                && tile.officialPagePlayer == null;
        tile.player.setVolume(nativeAudible ? 1f : 0f);
        tile.player.setTrackSelectionParameters(tile.player.getTrackSelectionParameters()
                .buildUpon().setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, !nativeAudible).build());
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
            // Foco explícito em TODO mosaico (2/3/4): deixar o de 4
            // para a busca espacial do Android travava 3->4 e
            // mandava 4->3 para superfície errada com o L/hint por
            // cima (prints do Helber, 2026-12-25). Vizinho é pela
            // geometria do layout, nunca pela tela recolhida.
            boolean mosaicTile = isMosaic() && tile.index < visibleTiles;
            tile.frame.setNextFocusLeftId(mosaicTile ? mosaicNeighborId(tile.index, false, false) : View.NO_ID);
            tile.frame.setNextFocusRightId(mosaicTile ? mosaicNeighborId(tile.index, false, true) : View.NO_ID);
            tile.frame.setNextFocusUpId(mosaicTile ? mosaicNeighborId(tile.index, true, false) : View.NO_ID);
            tile.frame.setNextFocusDownId(mosaicTile ? mosaicNeighborId(tile.index, true, true) : View.NO_ID);
        }
        if (audioSlot >= 0) setTileAudio(tiles[audioSlot]);
        updateSubtitle();
        if (mosaicGrid != null) mosaicGrid.requestLayout();
    }

    private void clearTile(Tile tile) {
        releasePlayer(tile);
        tile.channel = null;
        tile.source = null;
        tile.surface.setVisibility(View.GONE);
        tile.browsingFavorites = false;
        tile.countryOrder = Collections.emptyList();
        if (tile.index == expandedTile) restoreMosaic();
        else applyLayout();
        saveTiles();
    }

    private void releaseYouTubePlayer(Tile tile) {
        if (youtubeControlsTile == tile) youtubeControlsTile = null;
        if (tile.youtubePlayer != null) tile.youtubePlayer.close();
        tile.youtubePlayer = null;
    }

    private void releaseEnginePlayer(Tile tile) {
        if (tile.enginePlayer == null) return;
        MeeTubeEnginePlayer player = tile.enginePlayer;
        tile.enginePlayer = null;
        View view = player.view();
        // Beta209: GONE antes de remover -- camada morre ja.
        view.setVisibility(View.GONE);
        ViewGroup parent = (ViewGroup) view.getParent();
        if (parent != null) parent.removeView(view);
        player.close();
    }

    private void releaseNativePlayer(Tile tile) {
        if (tile.player != null) {
            // Beta206: soltar a superfície antes do release evita que o
            // Fire TV mantenha o último quadro congelado do mosaico
            // vazando por cima do MeeTube (com L e no mini player).
            try {
                tile.player.stop();
                tile.player.clearMediaItems();
                tile.player.clearVideoSurfaceView(tile.surface);
            } catch (Exception ignored) {
                // LivePlayback.close()/release() abaixo é a garantia final.
            }
        }
        if (tile.playback != null) tile.playback.close();
        else if (tile.player != null) tile.player.release();
        tile.playback = null;
        tile.player = null;
    }

    private void releasePagePlayer(Tile tile) {
        if (tile.pagePlayer == null) return;
        MeeTubeEmbeddedPlayer player = tile.pagePlayer;
        tile.pagePlayer = null;
        tile.pageVideoId = "";
        View view = player.view();
        // Beta209: GONE antes de remover -- camada morre ja.
        view.setVisibility(View.GONE);
        ViewGroup parent = (ViewGroup) view.getParent();
        if (parent != null) parent.removeView(view);
        player.close();
    }

    private void releaseOfficialPagePlayer(Tile tile) {
        if (officialControlsTile == tile) officialControlsTile = null;
        if (tile.officialPagePlayer == null) return;
        OfficialPagePlayer player = tile.officialPagePlayer;
        tile.officialPagePlayer = null;
        // Beta209: GONE antes de fechar/remover.
        player.view().setVisibility(View.GONE);
        player.close();
    }

    private void releasePlayer(Tile tile) {
        tile.officialPlaceholder = false;
        tile.botWaiting = false;
        tile.botWaitingVideoId = "";
        tile.botWaitingToken++;
        tile.officialBadge.animate().cancel();
        tile.officialBadge.setScaleX(1f);
        tile.officialBadge.setScaleY(1f);
        tile.officialBadge.setAlpha(1f);
        tile.center.setGravity(Gravity.CENTER);
        tile.center.setPadding(0, 0, 0, 0);
        releaseYouTubePlayer(tile);
        releaseEnginePlayer(tile);
        releasePagePlayer(tile);
        releaseOfficialPagePlayer(tile);
        releaseNativePlayer(tile);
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
            restoreTilesFrom(new JSONArray(storage.getString("tiles", "[]")), false);
        } catch (JSONException ignored) {
            // Keep panes restored before a malformed saved entry.
        }
        updateAudio();
    }

    /** Restore the saved mosaic composition (count, layout and the channel
     * in each pane), independent of whatever was watched fullscreen since.
     * Returns false when no mosaic was ever saved. */
    private boolean restoreMosaicSnapshot() {
        int count = storage.getInt("mosaicCount", 0);
        if (count <= 1) return false;
        try {
            JSONArray saved = new JSONArray(storage.getString("mosaicTiles", "[]"));
            for (Tile tile : tiles) {
                releasePlayer(tile);
                tile.channel = null;
                tile.source = null;
                tile.browsingFavorites = false;
                tile.surface.setVisibility(View.INVISIBLE);
            }
            audioSlot = -1;
            restoreTilesFrom(saved, true);
            visibleTiles = Math.max(2, Math.min(tiles.length, count));
            mosaicLayout = MosaicLayout.saved(
                    storage.getString("mosaicSavedLayout", ""), visibleTiles);
            if (audioSlot < 0 || audioSlot >= visibleTiles) {
                audioSlot = -1;
                for (int index = 0; index < visibleTiles; index++) {
                    if (tiles[index].channel != null) { audioSlot = index; break; }
                }
            }
            updateAudio();
            return true;
        } catch (JSONException ignored) {
            return false;
        }
    }

    private void restoreTilesFrom(JSONArray saved, boolean preserveUnknown) {
        for (Tile tile : tiles) {
            JSONObject item = saved.optJSONObject(tile.index);
            if (item == null) continue;
            String savedSource = item.optString("source");
            if (savedSource.startsWith("news:")) {
                String id = savedSource.substring("news:".length());
                NewsCatalog.Entry found = null;
                for (NewsCatalog.Entry news : newsCatalog()) {
                    if (news.id.equals(id)) { found = news; break; }
                }
                if (found != null) {
                    NewsPlaybackPolicy.Decision decision =
                            NewsPlaybackPolicy.select(found, reviewedNewsLives);
                    // Restore the tile when the channel can play now or
                    // may play once its YouTube live is verified. Never
                    // restore a channel with no YouTube identity and no
                    // approved fallback: its source was withdrawn.
                    if (!preserveUnknown && !decision.playable()
                            && decision.kind != NewsPlaybackPolicy.Kind.YOUTUBE_PENDING) {
                        continue;
                    }
                    // Composição do mosaico guarda a emissora
                    // do player oficial na quadra dela
                    // (2026-12-25), como qualquer canal.
                    Source transientSource = new Source(
                            TvAbertaChannels.sourceNameFor(id,
                                    "Notícias internacionais"), savedSource);
                    PlaylistParser.Channel channel = new PlaylistParser.Channel(
                            found.name, decision.url, found.logo);
                    transientSource.channels = Collections.singletonList(channel);
                    tile.source = transientSource;
                    tile.channel = channel;
                } else if (preserveUnknown) {
                    // Catalog not cached yet: keep the pane with its stable
                    // id; startPlayer fetches the catalog and starts it.
                    Source transientSource = new Source(
                            TvAbertaChannels.sourceNameFor(id,
                                    "Notícias internacionais"), savedSource);
                    PlaylistParser.Channel channel = new PlaylistParser.Channel(
                            item.optString("name", id), "", item.optString("logo"));
                    transientSource.channels = Collections.singletonList(channel);
                    tile.source = transientSource;
                    tile.channel = channel;
                } else {
                    continue;
                }
                tile.browsingFavorites = item.optBoolean("favorites");
                if (audioSlot < 0 || item.optBoolean("audio")) audioSlot = tile.index;
                continue;
            }
            Source matched = null;
            for (Source source : sources) {
                if (source.url.equals(savedSource)) { matched = source; break; }
            }
            if (matched == null && worldDirectory.url.equals(savedSource)) matched = worldDirectory;
            if (matched == null && kickDirectory.url.equals(savedSource)) matched = kickDirectory;
            if (matched == null && preserveUnknown && !savedSource.isEmpty()) {
                matched = new Source(item.optString("sourceName", "Lista"), savedSource);
            }
            if (matched == null) continue;
            PlaylistParser.Channel channel = new PlaylistParser.Channel(item.optString("name"),
                    item.optString("url"), item.optString("logo"), item.optString("country"),
                    item.optString("group"));
            if (PlaylistParser.isRadio(channel)) continue;
            tile.source = matched;
            tile.channel = channel;
            tile.browsingFavorites = item.optBoolean("favorites");
            if (audioSlot < 0 || item.optBoolean("audio")) audioSlot = tile.index;
        }
    }

    private void saveTiles() {
        JSONArray saved = new JSONArray();
        JSONArray mosaicSaved = new JSONArray();
        for (Tile tile : tiles) {
            JSONObject item = new JSONObject();
            if (tile.channel != null) {
                put(item, "source", tile.source.url);
                put(item, "sourceName", tile.source.name);
                put(item, "name", tile.channel.name);
                // News sources are restored from the current approved catalog.
                // Never persist a temporary news stream URL.
                if (!tile.source.url.startsWith("news:"))
                    put(item, "url", tile.channel.url);
                put(item, "logo", tile.channel.logoUrl);
                put(item, "country", tile.channel.country);
                put(item, "group", tile.channel.group);
                if (tile.index == audioSlot) put(item, "audio", true);
                if (tile.browsingFavorites) put(item, "favorites", true);
            }
            saved.put(item);
            // Emissora do player oficial entra na composição
            // do mosaico como qualquer canal (2026-12-25).
            mosaicSaved.put(item);
        }
        SharedPreferences.Editor editor = storage.edit()
                .putString("tiles", saved.toString())
                .putInt("resumeMode", visibleTiles)
                .putString("resumeLayout", mosaicLayout.name());
        // The mosaic composition is remembered separately: watching one
        // channel fullscreen afterwards must not erase the 2/3/4 panes the
        // user assembled. Only a visible mosaic updates this snapshot.
        if (visibleTiles > 1) {
            editor.putString("mosaicTiles", mosaicSaved.toString())
                    .putInt("mosaicCount", visibleTiles)
                    .putString("mosaicSavedLayout", mosaicLayout.name());
        }
        // commit(), not apply(): closing the app right after assembling
        // the mosaic must not lose the composition to an async write.
        editor.commit();
    }

    private void readEntries(String key, List<ChannelEntry> entries, int limit) {
        try {
            JSONArray saved = new JSONArray(storage.getString(key, "[]"));
            for (int index = 0; index < saved.length() && entries.size() < limit; index++) {
                JSONObject item = saved.getJSONObject(index);
                if (item.optString("source").startsWith("news:")) {
                    Source newsSource = new Source(
                            TvAbertaChannels.sourceNameFor(
                                    item.optString("source")
                                            .substring("news:".length()),
                                    "Notícias internacionais"),
                            item.optString("source"));
                    entries.add(new ChannelEntry(newsSource, new PlaylistParser.Channel(
                            item.optString("name"), "", item.optString("logo"))));
                    continue;
                }
                PlaylistParser.Channel channel = new PlaylistParser.Channel(
                        item.getString("name"), item.getString("url"), item.optString("logo"),
                        item.optString("country"), item.optString("group"));
                if (PlaylistParser.isRadio(channel)) continue;
                boolean knownSource = false;
                for (Source source : sources) {
                    if (source.url.equals(item.optString("source"))) {
                        entries.add(new ChannelEntry(source, channel));
                        knownSource = true;
                        break;
                    }
                }
                if (!knownSource && worldDirectory.url.equals(item.optString("source"))) {
                    entries.add(new ChannelEntry(worldDirectory, channel));
                    knownSource = true;
                }
                if (!knownSource && kickDirectory.url.equals(item.optString("source"))) {
                    entries.add(new ChannelEntry(kickDirectory, kickDirectory.channels.get(0)));
                    knownSource = true;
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
            put(item, "country", entry.channel.country);
            put(item, "group", entry.channel.group);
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
                        item.getString("name"), item.getString("url"), item.optString("logo"), item.optString("country"))));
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
        // Beta211: Activity visivel = host em primeiro plano;
        // so a partir daqui watching/heartbeat/SHOW podem dizer
        // assistindo e o startOnce pode mandar ACK_SHOWING.
        argosForeground = true;
        if (meetubeReturnHomeOnStart) {
            // Saiu com o MeeTube aberto (onStop o destruiu):
            // volta para a home, sem ressuscitar tile atrás dele.
            meetubeReturnHomeOnStart = false;
            showHome();
            if (homePreviewTile != null)
                maybeStartHomePreview(homePreviewTile);
        } else if (browser != null) {
            if (browser.playing != null) browser.preview(browser.playing, browser.playingFavorite);
        } else if (home == null) {
            resumePlayers();
        } else if (homePreviewTile != null) {
            maybeStartHomePreview(homePreviewTile);
        }
    }

    @Override protected void onStop() {
        // Beta211: desliga o primeiro plano ANTES de tudo --
        // nenhum aceite novo (heartbeat/SHOW/startOnce) passa
        // depois do onStop, nem reentrante durante o dreno.
        // O dreno REASON_HIDDEN abaixo continua valendo para o
        // que estava exibindo/enfileirado ao sair de frente.
        argosForeground = false;
        closePendingBrowserPage();
        destroyHomeMeeTubePreview();
        if (meetubePlayer != null) {
            destroyMeeTube();
            meetubeReturnHomeOnStart = true;
        }
        // Saiu da frente: encerra atual + enfileirados sem
        // animar e avisa o Argos de cada um, para ele voltar a
        // cobrir pelo overlay dele.
        drainArgosEvents(ArgosProtocol.REASON_HIDDEN, false);
        if (browser != null) browser.releasePreview();
        dismissChannelBanner();
        if (playerControls != null) playerControls.close(false);
        for (Tile tile : tiles) releasePlayer(tile);
        super.onStop();
    }

    @Override protected void onDestroy() {
        argosForeground = false;
        closePendingBrowserPage();
        destroyHomeMeeTubePreview();
        destroyMeeTube();
        drainArgosEvents(ArgosProtocol.REASON_HIDDEN, false);
        ArgosEventBridge.unregister(this);
        logos.close();
        loader.shutdownNow();
        super.onDestroy();
    }
}
