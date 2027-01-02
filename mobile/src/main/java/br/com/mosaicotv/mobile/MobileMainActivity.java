package br.com.mosaicotv.mobile;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ActivityInfo;
import android.content.res.Configuration;
import android.graphics.Typeface;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.animation.ValueAnimator;
import android.text.Editable;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.view.GestureDetector;
import android.view.KeyEvent;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowManager;
import android.view.inputmethod.InputMethodManager;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import android.webkit.WebChromeClient;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebResourceRequest;
import android.webkit.WebViewClient;

import androidx.core.content.FileProvider;
import androidx.media3.common.MediaItem;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.VideoSize;
import androidx.media3.exoplayer.ExoPlayer;

import br.com.mosaicotv.TvCatalogBridge;
import br.com.mosaicotv.TvHomeBridge;
import br.com.mosaicotv.TvArgosBridge;
import br.com.mosaicotv.TvYouTubeBridge;
import br.com.mosaicotv.TvLiveBridge;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.File;
import java.io.ByteArrayOutputStream;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Calendar;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Locale;
import java.util.Map;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Mosaico Mobile — 100% nativo para toque no celular (retrato e paisagem):
 * - Proporção 16:9 preservada (Ajustar / Preencher / Esticar) sem distorcer rostos.
 * - Mosaico 1, 2, 3 (1 grande + 2) e 4 telas (2x2), igual ao Mosaico TV.
 * - 1 toque no quadro: joga o áudio imediatamente para aquele canal.
 * - 2 toques no quadro: expande para tela cheia (2 toques volta ao mosaico).
 * - Segurar o dedo no quadro: troca o canal daquele quadro.
 * - 1 toque em tela cheia: mostra/esconde o display na hora (some em 2,5s).
 * - Deslizar para o lado em 1 tela/expandido: troca de canal (setas da TV).
 * - Voltar com quadra expandida: volta ao mosaico.
 * - YouTube sem propaganda igual à TV (beta13): canal do YouTube
 *   toca no motor do YouTube embutido na quadra (visitante, teto
 *   720p no mosaico e 2160p em tela cheia, ponte SABR única no
 *   anti-robô), o toque é sempre do Mosaico pelo escudo da beta9,
 *   a página do YouTube só entra como emergência anti-robô única
 *   ou pelo botão YouTube da home, e o player oficial incorporado
 *   com Referer das betas 8/9 foi arrancado, nunca reserva.
 * - Catálogo completo igual ao da TV (beta10): Gaules (Kick +
 *   2 YouTube ciclando no deslize), TV Aberta, Mundo 2 e listas
 *   por país, do mesmo catálogo remoto curado da TV.
 * - Home "mosaico vivo" igual à da TV adaptada ao toque (beta11):
 *   Retomar ao vivo em destaque com a sessão salva e cards com
 *   thumbnail oficial da live (logo oficial de reserva), fundo
 *   preto OLED, logo dourado oficial e peças vivas da TV.
 * - Canais em três colunas igual à TV (beta12): listas, canais e
 *   player ao vivo lado a lado em paisagem (pesos 1/1,55/2,05);
 *   em pé o player fica em cima e listas/canais dividem a largura
 *   sem espremer. Reabre na lista do canal tocando, busca nesta
 *   lista, toque sintoniza na quadra do áudio, segundo toque no
 *   canal tocando assiste em tela cheia e segurar Voltar >1s em
 *   Canais vai à pesquisa.
 * - Conjunto inteiro de alertas do Argos igual ao da TV (beta14):
 *   todas as categorias/rotas da TV em L (deitado, o painel da TV
 *   inteiro; em pé, a adaptação 70/30 com a tarja oficial inteira),
 *   fila serial sem repetir, tempos da TV contados da exibição
 *   confirmada e ack de exibindo só no primeiro quadro em primeiro
 *   plano, via TvArgosBridge sobre os mesmos arquivos-fonte da TV.
 * - Botão Atualizar integrado via GitHub Releases + FileProvider.
 */
public final class MobileMainActivity extends Activity {

    private static final String PREFS = "mosaico_mobile_v1";
    private static final String KEY_FAVS = "favorites";
    private static final String KEY_M3U_URL = "custom_m3u_url";
    private static final String KEY_MODE = "saved_mode";
    private static final String KEY_AUDIO_SLOT = "saved_audio_slot";
    private static final String KEY_FORMAT = "saved_format";
    private static final String KEY_TILE_PREFIX = "saved_tile_";
    // Beta25: pagina cheia de releases. Com per_page=15 as
    // releases da TV empurravam a do celular para fora da
    // lista e o Atualizar dizia que nao havia nada novo.
    private static final String RELEASES_API =
            "https://api.github.com/repos/helbermoura2/mosaico-tv/releases?per_page="
                    + MobileUpdateLogic.RELEASES_PER_PAGE;
    private static final String USGS_FEED =
            "https://earthquake.usgs.gov/earthquakes/feed/v1.0/summary/4.5_day.geojson";
    private static final long HUD_TIMEOUT_MS = 2500L;
    private static final long ALERT_AUTO_DISMISS_MS = 25000L;

    private static final int FORMAT_FIT = 0;     // Ajustar (16:9 perfeito sem distorcer)
    private static final int FORMAT_FILL = 1;    // Preencher (crop mantendo proporção)
    private static final int FORMAT_STRETCH = 2; // Esticar

    private final Handler mainHandler = new Handler(Looper.getMainLooper());
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    // Sintonia fora da fila de downloads (beta17): a resolução de
    // rota das quadras dividia a fila única de IO com catálogo
    // remoto, playlist mundial de até 16 MB, arte da home e feed
    // do Argos; na abertura depois da atualização, as quatro
    // quadras ficaram em "Carregando <canal>…" atrás dessas
    // tarefas (foto da beta16, 2026-12-30 às 22h38), inclusive a
    // CNN Portugal que tocava na beta15. Quadra sintoniza na
    // fila dela, em paralelo, sem esperar download nenhum.
    private final ExecutorService tuneIo =
            Executors.newFixedThreadPool(4);
    private final List<MobileCatalog.Channel> allChannels = new ArrayList<>();
    private final List<MobileCatalog.Channel> visibleChannels = new ArrayList<>();
    private final Set<String> favoriteIds = new HashSet<>();
    private final Tile[] tiles = new Tile[4];
    // Snapshot de lives verificadas (mesmo da TV), cache curto para
    // sintonizar vários canais do catálogo sem baixar toda vez.
    private volatile String liveSnapshotJson = "";
    private volatile long liveSnapshotAtMs = 0L;
    private volatile long liveSnapshotAttemptMs = 0L;

    private FrameLayout screenRoot;
    // Home "mosaico vivo" (beta11): tela inicial igual à da TV.
    // A sessão salva só sintoniza no Retomar/toque num card, para
    // a home não tocar vídeo escondida atrás dos cards.
    private ScrollView homePane;
    // YouTube da home igual à TV (beta13): página do YouTube
    // embutida em tela cheia dentro do Mosaico, com o L do Argos
    // por cima; fechar volta para a home sem app separado.
    private FrameLayout youtubeHomePane;
    private TvYouTubeBridge.Page youtubeHomePage;
    private boolean youtubeHomeOpen = false;
    private LinearLayout homeColumn;
    private TextView homeClock;
    private boolean homeVisible = true;
    private boolean sessionStarted = false;
    private boolean homeArtworkFetching = false;
    private Map<String, String> homeArtwork = Collections.emptyMap();
    private final MobileChannelArtwork channelArtwork =
            new MobileChannelArtwork();
    private final Runnable homeClockTask = new Runnable() {
        @Override public void run() {
            updateHomeClock();
            if (homeVisible) mainHandler.postDelayed(this, 20_000L);
        }
    };
    private LinearLayout rootColumn;
    private LinearLayout topHeader;
    // Coluna do player de Canais (beta12): palco + nome/fonte do
    // canal tocando + botão Assistir, igual à coluna direita da TV.
    private LinearLayout playerColumn;
    private LinearLayout playerInfo;
    private TextView playerName;
    private TextView playerSource;
    private TextView playerFavorite;
    private FrameLayout stageContainer;
    private LinearLayout mosaicRoot;
    private MobileArgosOverlay argosOverlay;
    private String lastUsgsId = "";
    private final Runnable dismissAlertTask = () -> finishArgosAlert(MobileArgosProtocol.REASON_FINISHED);
    // Avisos automáticos do Argos (beta6): app Argos do celular via
    // MobileArgosSinkService + busca própria no feed oficial do Argos,
    // com anti-repetição entre as duas fontes.
    private static final String KEY_ARGOS_SEEN = "argos_seen_v1";
    private static final long ARGOS_FEED_INTERVAL_MS = 2L * 60_000L;
    private final MobileArgosDedupe argosDedupe = new MobileArgosDedupe();
    private MobileArgosEvent lastArgosEvent;
    private MobileArgosEvent currentArgosEvent;
    private MobileArgosBridge.DoneListener currentArgosDone;
    // Fila serial da TV (beta14): FIFO sem teto, um de cada vez
    // pelo tempo inteiro, duplicata só exata e update silencioso
    // de contexto no lugar — a mesma ArgosSerialQueue da TV.
    private static final class ArgosPayload {
        final MobileArgosEvent event;
        final boolean replay;
        final MobileArgosBridge.DoneListener done;

        ArgosPayload(MobileArgosEvent event, boolean replay,
                     MobileArgosBridge.DoneListener done) {
            this.event = event;
            this.replay = replay;
            this.done = done;
        }
    }

    private final TvArgosBridge.SerialQueue<ArgosPayload> argosQueue =
            new TvArgosBridge.SerialQueue<>();
    private boolean argosReserveShowing;
    private long argosDeadlineUptimeMs;
    private long argosRemainingMs = -1L;
    private TvArgosBridge.Presentation argosPresentation;
    private ValueAnimator argosRevealAnimator;
    // Painel em L da TV (deitado) + gate de primeiro plano do ack.
    private TvArgosBridge.Panel argosPanel;
    private ValueAnimator argosAnimator;
    private boolean argosForeground;
    private boolean argosShowingSent;
    private long argosDisplayDurationMs;
    private final Map<String, TvArgosBridge.Frame> argosPendingFrames =
            new HashMap<>();
    private final Map<String, TvArgosBridge.SequenceAssembler>
            argosSequenceAssemblers = new HashMap<>();
    private final Map<String, List<TvArgosBridge.Frame>>
            argosPendingSequences = new HashMap<>();
    private boolean argosFeedRunning;
    private final Runnable argosFeedTask = this::pollArgosFeed;
    private final MobileArgosBridge.Host argosHost = new MobileArgosBridge.Host() {
        @Override public MobileArgosBridge.ShowResult argosShow(
                MobileArgosEvent event, MobileArgosBridge.DoneListener done) {
            if (!argosForeground && !TvYouTubeBridge.cobaltForeground()) {
                return MobileArgosBridge.ShowResult.NOT_WATCHING;
            }
            // Anti-repetição entre fontes (app Argos x feed próprio):
            // aviso legado/feed que já apareceu não repete. Categoria
            // da TV registra no dedupe para o feed não repetir depois,
            // mas quem decide duplicata/revisão/contexto é a fila
            // serial da TV (duplicata só exata; revisão enfileira;
            // contexto atualiza no lugar) — nenhum aviso se perde
            // por dedupe otimista, igual à TV.
            boolean fresh = argosDedupe.claim(
                    event, System.currentTimeMillis());
            if (!fresh && !event.hasCategory()) {
                return MobileArgosBridge.ShowResult.DUPLICATE;
            }
            TvArgosBridge.TvEvent tv = TvArgosBridge.parse(
                    MobileArgosProtocol.tvFields(event));
            if (tv == null) {
                return MobileArgosBridge.ShowResult.NOT_WATCHING;
            }
            TvArgosBridge.SerialQueue.Entry<ArgosPayload> context =
                    argosQueue.applyContextUpdate(tv);
            if (context != null) {
                if (context == argosQueue.current()) {
                    currentArgosEvent = event;
                    if (argosPanel != null && isLandscape()) {
                        argosPanel.updateContextEvent(context.event());
                    } else if (argosOverlay != null
                            && argosOverlay.isShowing()) {
                        // Em pé a lateral relê os detalhes melhores
                        // sem reentrada nem relógio novo.
                        argosOverlay.show(portraitAlert(event, context.event()),
                                false,
                                argosPresentation == null ? null
                                        : argosPresentation.view(),
                                argosPresentation == null ? 0f
                                        : argosPresentation
                                                .totalVirtualHeight());
                    }
                }
                return MobileArgosBridge.ShowResult.CONTEXT;
            }
            String offer = argosQueue.offer(tv,
                    new ArgosPayload(event, false, done));
            if ("DUPLICATE".equals(offer)) {
                // Duplicata exata da fila da TV: o payload novo
                // substitui o antigo na entrada e SHOWING/DONE
                // vão ao remetente mais novo. Nada de ACK_DONE
                // duplicate imediato aqui, senão o done chegaria
                // antes do showing e duplicado no fim.
                return MobileArgosBridge.ShowResult.EXACT_DUPLICATE;
            }
            if ("SHOW_NOW".equals(offer)) {
                displayArgosEntry(argosQueue.current());
                return MobileArgosBridge.ShowResult.SHOWING;
            }
            return MobileArgosBridge.ShowResult.QUEUED;
        }

        @Override public boolean argosHide(String eventId) {
            if (eventId == null) {
                boolean had = argosQueue.current() != null
                        || argosQueue.waitingCount() > 0;
                drainArgosEvents(MobileArgosProtocol.REASON_HIDDEN, true);
                return had;
            }
            boolean handled = false;
            for (TvArgosBridge.SerialQueue.Entry<ArgosPayload> removed
                    : argosQueue.removeWaiting(eventId)) {
                handled = true;
                if (removed.payload().done != null) {
                    removed.payload().done.onDone(eventId,
                            MobileArgosProtocol.REASON_HIDDEN);
                }
            }
            if (!argosQueue.contains(eventId)) {
                discardPendingArgosFrame(eventId);
            }
            if (currentArgosEvent != null
                    && eventId.equals(currentArgosEvent.id)) {
                finishArgosAlert(MobileArgosProtocol.REASON_HIDDEN);
                handled = true;
            }
            return handled;
        }

        @Override public boolean argosOfficialTarja() {
            return TvArgosBridge.officialAvailable();
        }

        @Override public boolean argosWatching() {
            return argosForeground || TvYouTubeBridge.cobaltForeground();
        }

        @Override public void argosFrame(Map<String, Object> fields) {
            onArgosFrame(fields);
        }
    };
    private TextView channelDisplay;
    private final Runnable hideChannelDisplayTask = () -> {
        if (channelDisplay != null) channelDisplay.setVisibility(View.GONE);
    };
    private LinearLayout hudOverlay;
    private TextView hudTitle;
    private TextView hudChannels;
    private TextView hudFavorites;
    private TextView hudMode1;
    private TextView hudMode2;
    private TextView hudMode3;
    private TextView hudMode4;
    private TextView hudFormat;
    private TextView hudMute;
    private LinearLayout controlBar;
    private LinearLayout browserPane;
    private LinearLayout drawerHeader;
    private TextView drawerClose;
    private TextView toggleListsButton;
    private LinearLayout listsColumn;
    private LinearLayout channelsColumn;
    private ListView listsList;
    private ListView channelsList;
    private TextView listTitle;
    private TextView listStatus;
    private final List<String> listNames = new ArrayList<>();
    private ListsAdapter listsAdapter;
    private EditText searchInput;
    private ChannelAdapter adapter;
    private boolean landscapeDrawerOpen = false;
    private boolean listsCollapsed = false;
    // Segurar Voltar >1s em Canais foca a pesquisa, igual à TV.
    private long backDownAtMs = 0L;
    private boolean backLongFired = false;
    private final Runnable backLongPress = () -> {
        if (!MobileChannelsLogic.shouldFocusSearch(
                channelsVisible(),
                SystemClock.uptimeMillis() - backDownAtMs)) {
            return;
        }
        backLongFired = true;
        focusChannelSearch();
    };

    private TextView btnMode1;
    private TextView btnMode2;
    private TextView btnMode3;
    private TextView btnMode4;
    private TextView btnFormat;
    private TextView btnMute;

    private int mode = 1;           // 1, 2, 3 (1 grande + 2) ou 4 telas
    private int formatMode = FORMAT_FIT;
    private int audioSlot = 0;
    private int expandedSlot = -1;
    private boolean globalMute = false;
    private boolean hudVisible = true;
    private String selectedCollection = MobileCatalog.COL_TV_ABERTA;
    private String searchQuery = "";

    private final Runnable hideHudTask = () -> setHudVisible(false);

    /** SurfaceView que preserva a proporção real do vídeo (16:9 por padrão). */
    private final class AspectSurfaceView extends SurfaceView {
        private float videoAspect = 16f / 9f;

        AspectSurfaceView() {
            super(MobileMainActivity.this);
        }

        void setVideoAspect(int w, int h) {
            if (w > 0 && h > 0) {
                videoAspect = (float) w / (float) h;
                requestLayout();
            }
        }

        @Override protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
            int maxW = MeasureSpec.getSize(widthMeasureSpec);
            int maxH = MeasureSpec.getSize(heightMeasureSpec);
            if (maxW <= 0 || maxH <= 0 || formatMode == FORMAT_STRETCH) {
                setMeasuredDimension(maxW, maxH);
                return;
            }
            float viewAspect = (float) maxW / (float) maxH;
            int outW = maxW;
            int outH = maxH;
            if (formatMode == FORMAT_FIT) {
                if (viewAspect > videoAspect) {
                    outW = Math.round(maxH * videoAspect);
                } else {
                    outH = Math.round(maxW / videoAspect);
                }
            } else { // FORMAT_FILL
                if (viewAspect > videoAspect) {
                    outH = Math.round(maxW / videoAspect);
                } else {
                    outW = Math.round(maxH * videoAspect);
                }
            }
            setMeasuredDimension(Math.max(2, outW), Math.max(2, outH));
        }
    }

    private final class Tile {
        final int index;
        final FrameLayout frame;
        final AspectSurfaceView surface;
        final TextView badge;
        final TextView status;
        final View border;
        ExoPlayer player;
        // Player nativo da TV (beta16): reserva oficial e
        // canal direto reconectam igual à TV, sem morrer no
        // primeiro erro de rede/token como o ExoPlayer pelado.
        TvLiveBridge.Live live;
        boolean nativeFrameRendered;
        Runnable nativeRetryTask;
        WebView webView;
        // Motor do YouTube da quadra (beta13) e a página de
        // emergência anti-robô dela, quando ela é a única.
        TvYouTubeBridge.Engine engine;
        TvYouTubeBridge.Page emergencyPage;
        String emergencyVideoId = "";
        // Beta25: quadra em espera anti-robo/login tocavel. O
        // toque abre a emergencia Cobalt direto nesta live em
        // tela cheia, sem reperguntar o visitante nem furar o
        // freio do motor (CNN Brasil da foto de 2027-01-01).
        String botWaitingVideoId = "";
        String botWaitingReason = "";
        // Reserva HLS/DASH aprovada da TV (beta201) desta
        // sintonia: anti-robô cai nela em vez de tela preta.
        volatile String nativeFallback = "";
        // Live que acabou nesta quadra (beta18): enquanto o
        // snapshot fresco nomear o mesmo video_id, o motor
        // não religa nela; video_id novo é o programa novo
        // e entra sozinho, sem esperar o freio anti-robô.
        volatile String endedVideoId = "";
        Runnable engineRetryTask;
        final View touchShield;
        final GestureDetector detector;
        String webKind = ""; // dailymotion | page (YouTube é motor)
        int tuneGeneration;
        MobileCatalog.Channel channel;

        Tile(int index) {
            this.index = index;
            frame = new FrameLayout(MobileMainActivity.this);
            frame.setBackgroundColor(MobileDesign.OLED_BLACK);
            frame.setClipChildren(true);

            surface = new AspectSurfaceView();
            frame.addView(surface, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));

            status = new TextView(MobileMainActivity.this);
            status.setTextColor(MobileDesign.TEXT_SECONDARY);
            status.setTextSize(12);
            status.setGravity(Gravity.CENTER);
            status.setPadding(dp(8), dp(8), dp(8), dp(8));
            status.setText("Segure para escolher canal");
            frame.addView(status, new FrameLayout.LayoutParams(-1, -1));

            badge = new TextView(MobileMainActivity.this);
            badge.setTextSize(11);
            badge.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
            badge.setSingleLine(true);
            badge.setEllipsize(TextUtils.TruncateAt.END);
            badge.setPadding(dp(8), dp(3), dp(8), dp(3));
            FrameLayout.LayoutParams badgeLp = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.START);
            badgeLp.setMargins(dp(6), dp(6), dp(6), 0);
            frame.addView(badge, badgeLp);

            border = new View(MobileMainActivity.this);
            frame.addView(border, new FrameLayout.LayoutParams(-1, -1));

            detector = new GestureDetector(MobileMainActivity.this,
                    new GestureDetector.SimpleOnGestureListener() {
                        @Override public boolean onDown(MotionEvent e) { return true; }

                        @Override public boolean onSingleTapConfirmed(MotionEvent e) {
                            onTileSingleTap(Tile.this);
                            return true;
                        }

                        @Override public boolean onDoubleTap(MotionEvent e) {
                            onTileDoubleTap(Tile.this);
                            return true;
                        }

                        @Override public void onLongPress(MotionEvent e) {
                            onTileLongPress(Tile.this);
                        }

                        @Override public boolean onFling(MotionEvent e1, MotionEvent e2,
                                float velocityX, float velocityY) {
                            return onTileFling(Tile.this, e1, e2, velocityX, velocityY);
                        }
                    });
            frame.setOnTouchListener((v, ev) -> detector.onTouchEvent(ev));
            // Escudo de toque transparente por cima de tudo na quadra.
            // Sem ele, a página de emergência do YouTube ou a do
            // player da emissora consome todo toque antes do frame:
            // some o display, não troca de canal e não volta ao
            // mosaico (foto da beta8, player oficial da época). Com
            // o escudo, o toque é sempre do Mosaico, igual às
            // quadras HLS e ao motor do YouTube; badge/status/borda
            // continuam visíveis por baixo do escudo transparente.
            touchShield = new View(MobileMainActivity.this);
            touchShield.setOnTouchListener((v, ev) -> detector.onTouchEvent(ev));
            frame.addView(touchShield, new FrameLayout.LayoutParams(-1, -1));
        }

        void tune(MobileCatalog.Channel ch) {
            if (ch != channel) {
                // Canal novo não herda a live encerrada do
                // anterior; resintonia do mesmo canal mantém,
                // para não religar o motor na live morta.
                endedVideoId = "";
            }
            this.channel = ch;
            nativeFallback = "";
            release();
            if (ch == null) {
                status.setText("Segure para escolher canal");
                status.setVisibility(View.VISIBLE);
                refreshChrome();
                return;
            }
            status.setText("Carregando " + ch.name + "…");
            status.setVisibility(View.VISIBLE);
            showChannelDisplay(this, ch);
            if (MobileYoutubeLive.isYoutubeLive(ch.url)) {
                tuneYoutubeLive(ch);
                refreshChrome();
                return;
            }
            if (ch.url.startsWith(TvCatalogBridge.NEWS_PREFIX)
                    || TvCatalogBridge.KICK_ROUTE.equals(ch.url)) {
                tuneCatalogRoute(ch);
                refreshChrome();
                return;
            }
            tuneDirect(ch, ch.url);
        }

        /**
         * HLS/DASH direto no player nativo da TV (beta16):
         * mesmo LivePlayback da TV — User-Agent de TV,
         * redirect entre protocolos, decodificadores de
         * reserva e reconexão sozinha no erro de rede/HTTP,
         * atrás da janela ao vivo, no fim do stream e no
         * buffer travado. Antes era um ExoPlayer pelado sem
         * reconexão: a reserva oficial da T13 tocava e
         * parava em menos de um minuto com o erro terminal
         * escrito sobre o quadro congelado (foto da beta15).
         * Texto de estado só antes do primeiro quadro;
         * depois dele, reconexão é invisível, sem texto
         * sobre o vídeo. Gastas as reconexões da TV, a
         * quadra resintoniza sozinha depois de uma espera
         * curta — celular não tem tecla OK para tentar de
         * novo, e canal ao vivo não morre de vez na tela.
         */
        void tuneDirect(MobileCatalog.Channel ch, String url) {
            releaseNativePlayer();
            cancelNativeRetry();
            nativeFrameRendered = false;
            surface.setVisibility(View.VISIBLE);
            final TvLiveBridge.Live[] liveRef =
                    new TvLiveBridge.Live[1];
            try {
            TvLiveBridge.Live created = TvLiveBridge.createLive(
                    MobileMainActivity.this, url,
                    new TvLiveBridge.LiveListener() {
                        @Override public void onStatus(
                                String text) {
                            if (live != liveRef[0]) return;
                            if (MobileYouTubeLogic
                                    .nativeStatusVisible(text,
                                            nativeFrameRendered)) {
                                status.setText(text);
                                status.setVisibility(
                                        View.VISIBLE);
                            } else {
                                status.setVisibility(View.GONE);
                            }
                        }
                        @Override public void onVideoSize(
                                int width, int height) {
                            if (live == liveRef[0]
                                    && width > 0 && height > 0) {
                                surface.setVideoAspect(
                                        width, height);
                            }
                        }
                        @Override public void onTerminalFailure() {
                            if (live != liveRef[0]
                                    || channel != ch) return;
                            // Sem quadro tocando atrás do
                            // texto: superfície some e o
                            // estado fica no preto da quadra
                            // até a resintonia, nunca sobre
                            // imagem congelada.
                            surface.setVisibility(View.GONE);
                            status.setText("Sinal indisponível · "
                                    + ch.name
                                    + " · reconectando…");
                            status.setVisibility(View.VISIBLE);
                            scheduleNativeRetry(ch, url);
                        }
                    });
            liveRef[0] = created;
            live = created;
            player = created.player();
            player.setVideoSurfaceView(surface);
            player.addListener(new Player.Listener() {
                @Override public void onRenderedFirstFrame() {
                    if (live != liveRef[0]) return;
                    nativeFrameRendered = true;
                    status.setVisibility(View.GONE);
                }
            });
            applyAudioVolume();
            created.start();
            } catch (Throwable error) {
                // A peça da TV (decodificadores FFmpeg de
                // reserva) não pode derrubar a quadra se falhar
                // ao nascer neste aparelho: cai no player da
                // beta15, que tocava, com resintonia no erro —
                // nunca tela preta muda nem app fechado.
                releaseNativePlayer();
                tuneDirectFallback(ch, url);
                return;
            }
            refreshChrome();
        }

        /** Player da beta15, só se o player da TV não nascer. */
        void tuneDirectFallback(MobileCatalog.Channel ch,
                                String url) {
            surface.setVisibility(View.VISIBLE);
            ExoPlayer p = new ExoPlayer.Builder(
                    MobileMainActivity.this).build();
            player = p;
            p.setVideoSurfaceView(surface);
            p.addListener(new Player.Listener() {
                @Override public void onRenderedFirstFrame() {
                    if (player != p) return;
                    nativeFrameRendered = true;
                    status.setVisibility(View.GONE);
                }

                @Override public void onVideoSizeChanged(
                        VideoSize videoSize) {
                    if (player == p && videoSize.width > 0
                            && videoSize.height > 0) {
                        surface.setVideoAspect(
                                videoSize.width, videoSize.height);
                    }
                }

                @Override public void onPlayerError(
                        PlaybackException error) {
                    if (player != p || channel != ch) return;
                    surface.setVisibility(View.GONE);
                    status.setText("Sinal indisponível · "
                            + ch.name + " · reconectando…");
                    status.setVisibility(View.VISIBLE);
                    scheduleNativeRetry(ch, url);
                }
            });
            p.setMediaItem(MediaItem.fromUri(url));
            p.prepare();
            p.setPlayWhenReady(true);
            applyAudioVolume();
            refreshChrome();
        }

        /** Resintonia do player nativo depois da falha
         * terminal, com a mesma URL aprovada da sintonia. */
        void scheduleNativeRetry(MobileCatalog.Channel ch,
                                 String url) {
            cancelNativeRetry();
            final int generation = tuneGeneration;
            nativeRetryTask = () -> {
                nativeRetryTask = null;
                if (generation != tuneGeneration
                        || channel != ch || !sessionStarted) {
                    return;
                }
                if (!argosForeground && !TvYouTubeBridge.cobaltForeground()) {
                    // Fora de primeiro plano não resintoniza
                    // atrás de outro app: espera voltar.
                    scheduleNativeRetry(ch, url);
                    return;
                }
                tuneDirect(ch, url);
                updateAllAudioAndChrome();
            };
            mainHandler.postDelayed(nativeRetryTask,
                    MobileYouTubeLogic.NATIVE_RETRY_MS);
        }

        void cancelNativeRetry() {
            if (nativeRetryTask != null) {
                mainHandler.removeCallbacks(nativeRetryTask);
                nativeRetryTask = null;
            }
        }

        /** Fecha o player nativo, da TV ou da reserva beta15. */
        void releaseNativePlayer() {
            if (live != null) {
                releaseLive();
            } else if (player != null) {
                player.clearVideoSurfaceView(surface);
                player.release();
                player = null;
            }
        }

        /** Fecha o player nativo da TV, liberando o ExoPlayer. */
        void releaseLive() {
            if (live != null) {
                live.close();
                live = null;
                player = null;
            }
        }

        /**
         * Canal do catálogo da TV: a rota é a decisão da TV
         * (TvCatalogBridge/NewsPlaybackPolicy) com o snapshot de
         * lives verificadas; Gaules Kick resolve na API da Kick.
         * Sem rota oficial validada, status honesto — nunca
         * restream inventado.
         */
        void tuneCatalogRoute(MobileCatalog.Channel ch) {
            final int generation = ++tuneGeneration;
            tuneIo.execute(() -> {
                String route = "";
                try {
                    if (TvCatalogBridge.KICK_ROUTE.equals(ch.url)) {
                        String json = fetchText(TvCatalogBridge.KICK_API_URL,
                                TvCatalogBridge.KICK_USER_AGENT, 256 * 1024);
                        String stream = TvCatalogBridge.kickStreamUrl(json);
                        route = stream == null ? "" : stream;
                    } else {
                        String catalogId = ch.url.substring(
                                TvCatalogBridge.NEWS_PREFIX.length());
                        nativeFallback =
                                TvCatalogBridge.nativeRouteFor(
                                        catalogId);
                        // Rota que já toca com o snapshot em
                        // cache (reserva oficial TN/T13, HLS
                        // direto, live conhecida) não espera
                        // rede nenhuma (beta17). Só a rota
                        // vazia espera a busca única e
                        // compartilhada do snapshot.
                        if (!endedVideoId.isEmpty()) {
                            // Live encerrada: o cache nomeia a
                            // live morta e a rota em cache nem
                            // buscava de novo, repetindo a
                            // encerrada depois da espera
                            // (beta17). Snapshot fresco decide:
                            // video_id novo entra na hora.
                            route = TvCatalogBridge.routeFor(
                                    catalogId,
                                    liveSnapshotFresh());
                        } else {
                            route = TvCatalogBridge.routeFor(
                                    catalogId, cachedSnapshot());
                            if (MobileYouTubeLogic
                                    .catalogRouteWaitsSnapshot(
                                            route)) {
                                route = TvCatalogBridge.routeFor(
                                        catalogId, liveSnapshot());
                            }
                        }
                    }
                } catch (Exception ignored) {
                    route = "";
                }
                final String resolved = route;
                mainHandler.post(() -> {
                    if (generation != tuneGeneration || channel != ch) return;
                    if (resolved.isEmpty()) {
                        if (!endedVideoId.isEmpty()) {
                            // A live morta saiu do snapshot e
                            // a nova ainda não entrou: não
                            // morre em "Sinal indisponível",
                            // reconfere o snapshot em um
                            // minuto até a nova aparecer.
                            surface.setVisibility(View.VISIBLE);
                            status.setText(MobileYouTubeLogic
                                    .waitingLabel(
                                            "live encerrada"));
                            status.setVisibility(View.VISIBLE);
                            scheduleEngineRetry(
                                    "live encerrada",
                                    MobileYouTubeLogic
                                            .LIVE_ENDED_RECHECK_MS);
                            return;
                        }
                        status.setText("Sinal indisponível · " + ch.name);
                        status.setVisibility(View.VISIBLE);
                        return;
                    }
                    tuneRoute(ch, resolved);
                });
            });
        }

        void tuneRoute(MobileCatalog.Channel ch, String route) {
            if (route.startsWith("youtube-embed:")) {
                String videoId =
                        route.substring("youtube-embed:".length());
                if (MobileYouTubeLogic.sameEndedLive(
                        videoId, endedVideoId)) {
                    // Snapshot fresco ainda nomeia a live que
                    // acabou: não religa o motor nela nem
                    // repergunta o visitante; reconfere o
                    // snapshot em um minuto, até a live nova
                    // do canal aparecer com outro video_id.
                    surface.setVisibility(View.VISIBLE);
                    status.setText(MobileYouTubeLogic
                            .waitingLabel("live encerrada"));
                    status.setVisibility(View.VISIBLE);
                    scheduleEngineRetry("live encerrada",
                            MobileYouTubeLogic
                                    .LIVE_ENDED_RECHECK_MS);
                    refreshChrome();
                    return;
                }
                // Live nova (ou sintonia comum): quem toca é o
                // motor do YouTube, nunca o embed oficial que
                // o nome antigo da rota sugeria (beta13).
                endedVideoId = "";
                showYoutubeEngine(videoId);
            } else if (route.startsWith("dailymotion:")) {
                showWebPage(null, TvCatalogBridge.dailymotionHtml(route),
                        "dailymotion");
            } else if (route.startsWith("official-page:")) {
                showWebPage(route.substring("official-page:".length()), null,
                        "page");
            } else {
                tuneDirect(ch, route);
            }
            refreshChrome();
        }

        /**
         * Player oficial da emissora (TV Aberta) ou embed
         * Dailymotion (Panamericana/Gazeta) dentro da quadra,
         * igual à TV: sem foco/toque próprio, tela cheia HTML5
         * recusada e navegação só HTTPS.
         */
        void showWebPage(String pageUrl, String html, String kind) {
            webKind = kind;
            if (webView == null) {
                webView = new WebView(MobileMainActivity.this);
                WebSettings settings = webView.getSettings();
                settings.setJavaScriptEnabled(true);
                settings.setDomStorageEnabled(true);
                settings.setMediaPlaybackRequiresUserGesture(false);
                webView.setFocusable(false);
                webView.setFocusableInTouchMode(false);
                webView.setOnTouchListener((v, ev) -> detector.onTouchEvent(ev));
                webView.setWebChromeClient(new WebChromeClient() {
                    @Override public void onShowCustomView(View view,
                            CustomViewCallback callback) {
                        if (callback != null) callback.onCustomViewHidden();
                    }
                });
                webView.setWebViewClient(new WebViewClient() {
                    @Override public boolean shouldOverrideUrlLoading(
                            WebView view, WebResourceRequest request) {
                        String url = request.getUrl() == null
                                ? "" : request.getUrl().toString();
                        return !TvCatalogBridge.allowedPageNavigation(url);
                    }

                    @Override public void onPageFinished(
                            WebView view, String url) {
                        applyWebAudio();
                    }
                });
                webView.setBackgroundColor(MobileDesign.OLED_BLACK);
                frame.addView(webView, 1, new FrameLayout.LayoutParams(-1, -1));
            }
            surface.setVisibility(View.GONE);
            webView.setVisibility(View.VISIBLE);
            status.setVisibility(View.GONE);
            if (html != null) {
                webView.loadDataWithBaseURL("https://br.com.mosaicotv.mobile",
                        html, "text/html", "UTF-8", null);
            } else {
                webView.loadUrl(pageUrl);
            }
            // Página/player nasce depois (SPA): reaplica o script
            // da TV algumas vezes, como o tick do OfficialPagePlayer.
            for (long delay : new long[] {1500L, 4000L, 9000L}) {
                mainHandler.postDelayed(() -> {
                    if (webView != null && !webKind.isEmpty()) {
                        applyWebAudio();
                    }
                }, delay);
            }
        }

        /** Áudio da quadra web: só a quadra com áudio ouve. */
        void applyWebAudio() {
            if (webView == null) return;
            boolean audible = MobileYouTubeLogic.tileAudible(
                    index, audioSlot, globalMute, youtubeHomeOpen);
            try {
                if ("dailymotion".equals(webKind)) {
                    webView.evaluateJavascript(
                            "if(window.player)player.setMute("
                                    + !audible + ");", null);
                } else if ("page".equals(webKind)) {
                    webView.evaluateJavascript(
                            TvCatalogBridge.pageScript(audible), null);
                }
            } catch (Exception ignored) {
                // Página ainda carregando; o próximo tick reaplica.
            }
        }

        /** CNN Brasil e afins: live oficial do YouTube, video_id do
         *  mesmo snapshot da TV, motor do YouTube na quadra. */
        void tuneYoutubeLive(MobileCatalog.Channel ch) {
            final int generation = ++tuneGeneration;
            final String channelId = MobileYoutubeLive.channelId(ch.url);
            tuneIo.execute(() -> {
                String videoId = "";
                try {
                    HttpURLConnection conn = (HttpURLConnection) new URL(
                            MobileYoutubeLive.SNAPSHOT_URL).openConnection();
                    conn.setConnectTimeout(8000);
                    conn.setReadTimeout(8000);
                    StringBuilder body = new StringBuilder();
                    try (BufferedReader reader = new BufferedReader(
                            new InputStreamReader(conn.getInputStream(),
                                    StandardCharsets.UTF_8))) {
                        String line;
                        while ((line = reader.readLine()) != null) {
                            body.append(line);
                        }
                    }
                    videoId = MobileYoutubeLive.videoIdFromSnapshot(
                            body.toString(), channelId);
                } catch (Exception ignored) {
                    videoId = "";
                }
                final String resolved = videoId;
                mainHandler.post(() -> {
                    if (generation != tuneGeneration || channel != ch) return;
                    if (resolved.isEmpty()
                            || MobileYouTubeLogic.sameEndedLive(
                                    resolved, endedVideoId)) {
                        if (!endedVideoId.isEmpty()) {
                            // Live nova ainda não entrou no
                            // snapshot: reconfere em um minuto
                            // sem religar o motor na encerrada.
                            surface.setVisibility(View.VISIBLE);
                            status.setText(MobileYouTubeLogic
                                    .waitingLabel(
                                            "live encerrada"));
                            status.setVisibility(View.VISIBLE);
                            scheduleEngineRetry(
                                    "live encerrada",
                                    MobileYouTubeLogic
                                            .LIVE_ENDED_RECHECK_MS);
                            return;
                        }
                        status.setText("Sinal indisponível · " + ch.name);
                        status.setVisibility(View.VISIBLE);
                        return;
                    }
                    endedVideoId = "";
                    showYoutubeEngine(resolved);
                });
            });
        }

        /**
         * Live do YouTube no motor do YouTube embutido, igual à
         * TV (beta13): resolução de visitante sem página, sem
         * propaganda e nascendo na cabeça da live; teto de 720p
         * na quadra do mosaico e 2160p em 1 tela/expandida, com
         * upgrade no mesmo motor ao expandir. O escudo de toque
         * continua por cima de tudo: toque é sempre do Mosaico.
         * Anti-robô/login já tenta a ponte SABR única dentro do
         * motor; só a falha terminal chega aqui.
         */
        void showYoutubeEngine(String videoId) {
            if (!TvYouTubeBridge.isVideoId(videoId)
                    || MobileYouTubeLogic.officialEmbedAllowed(
                            videoId)) {
                status.setText("Sinal indisponível · "
                        + (channel == null ? "" : channel.name));
                status.setVisibility(View.VISIBLE);
                return;
            }
            if (engine != null && videoId.equals(engine.videoId())
                    && !engine.failed()) {
                // Mesmo motor/live continua, sem resintonizar.
                surface.setVisibility(View.GONE);
                status.setVisibility(View.GONE);
                applyAudioVolume();
                return;
            }
            releaseEngine();
            releaseEmergencyPage();
            surface.setVisibility(View.GONE);
            // O estado é do motor (texto na própria superfície);
            // o status da quadra por cima duplicava o texto.
            status.setVisibility(View.GONE);
            final TvYouTubeBridge.Engine[] engineRef =
                    new TvYouTubeBridge.Engine[1];
            TvYouTubeBridge.Engine created =
                    TvYouTubeBridge.createEngine(
                            MobileMainActivity.this, videoId,
                            MobileYouTubeLogic.capHeight(
                                    mode, expandedSlot, index),
                            MobileYouTubeLogic.tileAudible(
                                    index, audioSlot, globalMute,
                                    youtubeHomeOpen),
                            new TvYouTubeBridge.EngineListener() {
                                @Override public void onFailed(
                                        String reason) {
                                    if (engine != engineRef[0]) return;
                                    onEngineFailed(videoId, reason);
                                }
                                @Override public void onPlaying() {
                                    if (engine == engineRef[0]) {
                                        endedVideoId = "";
                                        status.setVisibility(
                                                View.GONE);
                                    }
                                }
                            });
            if (created == null) {
                status.setText("Sinal indisponível · "
                        + (channel == null ? "" : channel.name));
                status.setVisibility(View.VISIBLE);
                return;
            }
            engineRef[0] = created;
            engine = created;
            // Abaixo de status/badge/borda/escudo, acima da
            // superfície nativa: L e toque continuam do Mosaico.
            frame.addView(engine.view(), 1,
                    new FrameLayout.LayoutParams(-1, -1));
            engine.start();
            applyAudioVolume();
        }

        /**
         * Falha terminal do motor: anti-robô/login com reserva
         * HLS aprovada toca nela já; sem reserva abre a página
         * de emergência da quadra (até 4, igual à TV beta201) ou ela passa para a
         * quadra do áudio); o resto espera o freio de 10 minutos
         * e sonda o motor de novo, com o motivo na tela. Player
         * oficial nunca é a reserva, igual à TV.
         */
        void onEngineFailed(String videoId, String reason) {
            releaseEngine();
            if (channel == null) return;
            boolean hasApprovedHls = nativeFallback != null
                    && !nativeFallback.isEmpty();
            if (MobileYouTubeLogic.liveEnded(reason)) {
                // Programa acabou, outro já pode estar no ar:
                // não é anti-robô e não espera o freio de
                // 10 minutos (CNN Brasil preta da beta17).
                // Com reserva oficial, ela toca já e fica;
                // sem reserva, em segundos o snapshot fresco
                // decide e a live nova entra sozinha.
                endedVideoId = videoId;
                if (hasApprovedHls) {
                    tuneDirect(channel, nativeFallback);
                    return;
                }
                surface.setVisibility(View.VISIBLE);
                status.setText(MobileYouTubeLogic
                        .waitingLabel(reason));
                status.setVisibility(View.VISIBLE);
                scheduleEngineRetry(reason);
                return;
            }
            if (MobileYouTubeLogic.botOrLoginRefusal(reason)
                    && hasApprovedHls) {
                // Reserva oficial da TV (beta201, TN/T13):
                // toca já no player nativo em vez de esperar o
                // freio de tela preta; ao fim do freio sonda o
                // motor de novo, sem martelar o visitante.
                tuneDirect(channel, nativeFallback);
                scheduleEngineRetry(reason);
                return;
            }
            MobileYouTubeLogic.FailureAction action =
                    MobileYouTubeLogic.failureAction(reason, false,
                            mode <= 1 || expandedSlot == index);
            if (action == MobileYouTubeLogic.FailureAction
                    .EMERGENCY_COBALT) {
                showEmergencyPage(videoId, reason);
            } else {
                surface.setVisibility(View.VISIBLE);
                status.setText(
                        MobileYouTubeLogic.waitingLabel(reason));
                status.setVisibility(View.VISIBLE);
                if (MobileYouTubeLogic.botOrLoginRefusal(reason)) {
                    botWaitingVideoId = videoId;
                    botWaitingReason = reason;
                }
                scheduleEngineRetry(reason);
            }
        }

        /** Páginas de emergência abertas no mosaico (máx. 4). */

        /** Quadra irmã com a página de emergência aberta. */

        /**
         * Página de emergência anti-robô na quadra, igual à TV:
         * modo prévia (interface escondida, coberta até o
         * quadro, sem foco), áudio só da quadra do áudio e
         * toque sempre do Mosaico pelo escudo. Falha dela não
         * vira loop de página: espera o freio e sonda o motor.
         */
        void showEmergencyPage(String videoId, String reason) {
            botWaitingVideoId = "";
            botWaitingReason = "";
            cancelEngineRetry();
            releaseEmergencyPage();
            surface.setVisibility(View.GONE);
            // Um único dono do texto de estado (beta141 da TV):
            // a página já mostra "Carregando (página sem quadro
            // há Xs)"; o status do host por cima duplicava e
            // sobrepunha o texto (foto da beta14).
            status.setVisibility(View.GONE);
            final TvYouTubeBridge.Page[] pageRef =
                    new TvYouTubeBridge.Page[1];
            TvYouTubeBridge.Page created =
                    TvYouTubeBridge.createPage(
                            MobileMainActivity.this, videoId, false,
                            new TvYouTubeBridge.PageListener() {
                                @Override public void onExit() {
                                    if (emergencyPage == pageRef[0]) {
                                        onEmergencyFailed(reason,
                                                "page-exit");
                                    }
                                }
                                @Override public void onFailed(
                                        String failedReason) {
                                    if (emergencyPage == pageRef[0]) {
                                        // O motivo real da
                                        // página (sem quadro no
                                        // prazo) decide o texto
                                        // e a espera, não o
                                        // motivo do motor.
                                        onEmergencyFailed(reason,
                                                failedReason);
                                    }
                                }
                                @Override public void onVideoSize(
                                        int width, int height) {
                                    if (emergencyPage == pageRef[0]
                                            && width > 0
                                            && height > 0) {
                                        status.setVisibility(
                                                View.GONE);
                                    }
                                }
                            });
            pageRef[0] = created;
            emergencyPage = created;
            emergencyVideoId = videoId;
            frame.addView(emergencyPage.view(), 1,
                    new FrameLayout.LayoutParams(-1, -1));
            emergencyPage.start();
            applyAudioVolume();
        }

        void onEmergencyFailed(String reason,
                               String pageReason) {
            String waitingVideoId = emergencyVideoId;
            releaseEmergencyPage();
            if (MobileYouTubeLogic.botOrLoginRefusal(reason)) {
                botWaitingVideoId = waitingVideoId;
                botWaitingReason = reason;
            }
            if (channel == null) return;
            surface.setVisibility(View.VISIBLE);
            status.setText(MobileYouTubeLogic
                    .emergencyWaitingLabel(reason, pageReason));
            status.setVisibility(View.VISIBLE);
            // Página sem quadro tenta de novo em 2 minutos,
            // sem reperguntar o visitante antes do freio:
            // o resolvedor cai direto na ponte/página, e
            // login feito nesse meio-tempo já vale. Esperar
            // os 10 minutos inteiros era a CNN preta da
            // beta15, sem nunca rodar.
            scheduleEngineRetry(reason, MobileYouTubeLogic
                    .emergencyRetryDelayMs(pageReason));
        }

        /**
         * Sondagem ao fim do freio: resintoniza o canal inteiro
         * (snapshot/rota frescos, a live pode ter trocado de
         * video_id), nunca repergunta o visitante antes da hora.
         */
        void scheduleEngineRetry(String reason) {
            scheduleEngineRetry(reason,
                    MobileYouTubeLogic.retryDelayMs(reason));
        }

        void scheduleEngineRetry(String reason, long delayMs) {
            cancelEngineRetry();
            final MobileCatalog.Channel retryChannel = channel;
            final int generation = tuneGeneration;
            engineRetryTask = () -> {
                engineRetryTask = null;
                if (generation != tuneGeneration
                        || channel != retryChannel
                        || retryChannel == null
                        || !sessionStarted) {
                    return;
                }
                tune(retryChannel);
                updateAllAudioAndChrome();
            };
            mainHandler.postDelayed(engineRetryTask, delayMs);
        }

        void cancelEngineRetry() {
            if (engineRetryTask != null) {
                mainHandler.removeCallbacks(engineRetryTask);
                engineRetryTask = null;
            }
        }

        void releaseEngine() {
            if (engine != null) {
                frame.removeView(engine.view());
                engine.close();
                engine = null;
            }
        }

        void releaseEmergencyPage() {
            if (emergencyPage != null) {
                frame.removeView(emergencyPage.view());
                emergencyPage.close();
                emergencyPage = null;
            }
            emergencyVideoId = "";
        }

        /** Teto do motor acompanha mosaico/expandida na hora. */
        void applyEngineCap() {
            if (engine != null) {
                engine.upgrade(MobileYouTubeLogic.capHeight(
                        mode, expandedSlot, index));
            }
        }

        void applyAudioVolume() {
            boolean audible = MobileYouTubeLogic.tileAudible(
                    index, audioSlot, globalMute, youtubeHomeOpen);
            if (engine != null) engine.setAudible(audible);
            if (emergencyPage != null) {
                emergencyPage.setAudible(audible);
            }
            if (webView != null && !webKind.isEmpty()) {
                applyWebAudio();
            }
            if (player != null) {
                player.setVolume(audible ? 1f : 0f);
            }
        }

        void refreshChrome() {
            boolean active = (index == audioSlot);
            boolean multi = (mode > 1 && expandedSlot < 0);
            border.setBackground(multi ? MobileDesign.tileBorder(MobileMainActivity.this, active) : null);
            if (channel == null) {
                badge.setVisibility(View.GONE);
                return;
            }
            if (multi) {
                badge.setVisibility(View.VISIBLE);
                badge.setText((active && !globalMute ? "🔊 " : "") + channel.name);
                badge.setTextColor(active && !globalMute ? MobileDesign.ON_PEARL : MobileDesign.TEXT_PRIMARY);
                badge.setBackground(MobileDesign.audioBadge(MobileMainActivity.this, active && !globalMute));
            } else {
                badge.setVisibility(View.GONE);
            }
        }

        void release() {
            botWaitingVideoId = "";
            botWaitingReason = "";
            tuneGeneration++;
            cancelEngineRetry();
            cancelNativeRetry();
            releaseEngine();
            releaseEmergencyPage();
            webKind = "";
            if (webView != null) {
                webView.stopLoading();
                webView.loadUrl("about:blank");
                frame.removeView(webView);
                webView.destroy();
                webView = null;
            }
            releaseNativePlayer();
        }
    }

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        loadPrefs();
        argosDedupe.importFrom(getSharedPreferences(PREFS, MODE_PRIVATE)
                .getString(KEY_ARGOS_SEEN, ""), System.currentTimeMillis());
        allChannels.addAll(MobileCatalog.builtInChannels());
        buildUi();
        refreshFilteredChannels();
        restoreSession();
        // Canais já abre na lista do canal da sessão, igual à TV.
        MobileCatalog.Channel restored = playingChannel();
        selectList(MobileChannelsLogic.openList(
                restored == null ? null : restored.collection,
                selectedCollection, listNames, false));
        applyOrientationLayout();
        updateModeButtons();
        // Home viva primeiro, igual à TV: Retomar/toque sintoniza.
        showHome();
        scheduleHudHide();

        loadTvCatalogAsync();
        String savedM3u = getSharedPreferences(PREFS, MODE_PRIVATE).getString(KEY_M3U_URL, "");
        if (!savedM3u.isEmpty()) loadCustomM3uAsync(savedM3u, false);
    }

    @Override public void onBackPressed() {
        if (youtubeHomeOpen) {
            // Voltar navega dentro da página do YouTube igual à
            // TV; mini player volta ao vídeo e, na raiz, a página
            // pede para sair e o host fecha para a home.
            onYouTubeHomeBack();
            return;
        }
        if (expandedSlot >= 0) {
            // Voltar da quadra expandida volta ao mosaico, igual à TV.
            expandedSlot = -1;
            rebuildMosaicLayout();
            updateAllAudioAndChrome();
            return;
        }
        if (landscapeDrawerOpen) {
            closeLandscapeDrawer();
            return;
        }
        // Igual à TV: o L não tem contato com os controles e
        // nenhuma tecla dispensa o aviso — Voltar comanda a tela
        // de baixo e o aviso fica o tempo inteiro dele.
        if (!homeVisible) {
            // Voltar do player volta à home, igual à TV; na home,
            // Voltar sai do app e o Retomar traz a sessão de volta.
            showHome();
            return;
        }
        super.onBackPressed();
    }

    /** Canais na frente: drawer aberto deitado ou painel em pé. */
    private boolean channelsVisible() {
        return !homeVisible && !youtubeHomeOpen
                && (landscapeDrawerOpen || !isLandscape());
    }

    private void focusChannelSearch() {
        if (searchInput == null) return;
        searchInput.requestFocus();
        searchInput.setSelection(searchInput.length());
        InputMethodManager keyboard =
                getSystemService(InputMethodManager.class);
        if (keyboard != null) {
            keyboard.showSoftInput(searchInput, 0);
        }
    }

    /**
     * Segurar Voltar mais de 1s em Canais pula para a pesquisa,
     * igual ao controle da TV; toque curto continua sendo o
     * Voltar normal (fecha Canais / volta à home).
     */
    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getKeyCode() == KeyEvent.KEYCODE_BACK
                && channelsVisible()) {
            if (event.getAction() == KeyEvent.ACTION_DOWN
                    && event.getRepeatCount() == 0) {
                backDownAtMs = SystemClock.uptimeMillis();
                backLongFired = false;
                mainHandler.removeCallbacks(backLongPress);
                mainHandler.postDelayed(backLongPress,
                        MobileChannelsLogic.BACK_LONG_MS);
            } else if (event.getAction() == KeyEvent.ACTION_UP) {
                mainHandler.removeCallbacks(backLongPress);
                if (backLongFired) {
                    backLongFired = false;
                    return true;
                }
            }
        }
        return super.dispatchKeyEvent(event);
    }

    @Override public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        applyOrientationLayout();
        // Girar no meio do aviso troca o desenho (painel da TV
        // deitado x adaptação em pé) sem re-ack, sem repetir e
        // sem reiniciar o tempo inteiro dele.
        if (argosQueue.current() != null) {
            long remaining = argosShowingSent
                    ? Math.max(0L, argosDeadlineUptimeMs
                            - SystemClock.uptimeMillis())
                    : argosDisplayDurationMs;
            stopArgosRenderers();
            displayArgosEntry(argosQueue.current(), remaining);
        }
    }

    @Override protected void onStop() {
        super.onStop();
        boolean cobaltLaunched = TvYouTubeBridge.cobaltForeground() || (youtubeHomeOpen
                && youtubeHomePage != null
                && youtubeHomePage.launched())
                || java.util.Arrays.stream(tiles).anyMatch(
                        t -> t != null
                                && t.emergencyPage != null
                                && t.emergencyPage.launched());
        if (cobaltLaunched) {
            // Cobalt embutido na frente: o L continua sobre a
            // activity dele, mesma fila serial e mesmo tempo;
            // sair sem voltar drena pela ponte.
            TvYouTubeBridge.registerCobaltHostGone(() -> {
                argosForeground = false;
                drainArgosEvents(
                        MobileArgosProtocol.REASON_HIDDEN,
                        false);
            });
            saveSession();
            return;
        }
        // Igual à TV (beta211): fora de primeiro plano nenhum L
        // invisível nem ack de exibindo — atual + enfileirados
        // voltam hidden para o Argos cobrir pelo overlay dele
        // sobre o app aberto. Som sem imagem é defeito.
        argosForeground = false;
        drainArgosEvents(MobileArgosProtocol.REASON_HIDDEN, false);
        MobileArgosBridge.unregister(argosHost);
        stopArgosFeed();
        saveArgosSeen();
        saveSession();
        for (Tile t : tiles) {
            if (t != null && t.player != null) t.player.setPlayWhenReady(false);
            if (t != null && t.webView != null) t.webView.onPause();
            // Motor/emergência calam fora da tela; a sintonia
            // continua e o áudio volta no onStart, sem resintonizar.
            if (t != null && t.engine != null) t.engine.setAudible(false);
            if (t != null && t.emergencyPage != null) {
                t.emergencyPage.setAudible(false);
            }
        }
        if (youtubeHomePage != null) {
            youtubeHomePage.setPreviewMode(true);
            youtubeHomePage.setAudible(false);
        }
    }

    @Override protected void onStart() {
        super.onStart();
        argosForeground = true;
        TvYouTubeBridge.cobaltHostResumed();
        if (youtubeHomeOpen && youtubeHomePage != null
                && youtubeHomePage.launched()) {
            closeYouTubeHomePage();
            showHome();
        }
        for (Tile t : tiles) {
            if (t != null && t.emergencyPage != null
                    && t.emergencyPage.launched()) {
                String reason = "bot-check";
                String waitingVideoId = t.emergencyVideoId;
                t.releaseEmergencyPage();
                t.botWaitingVideoId = waitingVideoId;
                t.botWaitingReason = reason;
                t.surface.setVisibility(View.VISIBLE);
                t.status.setText(MobileYouTubeLogic
                        .waitingLabel(reason));
                t.status.setVisibility(View.VISIBLE);
                t.scheduleEngineRetry(reason);
            }
        }
        MobileArgosBridge.register(argosHost);
        startArgosFeed();
        for (Tile t : tiles) {
            if (t != null && t.player != null && isSlotVisible(t.index)) {
                t.player.setPlayWhenReady(true);
            }
            if (t != null && t.webView != null) t.webView.onResume();
        }
        updateAllAudioAndChrome();
    }

    @Override protected void onDestroy() {
        argosForeground = false;
        MobileArgosBridge.unregister(argosHost);
        drainArgosEvents(MobileArgosProtocol.REASON_HIDDEN, false);
        stopArgosRenderers();
        mainHandler.removeCallbacksAndMessages(null);
        for (Tile t : tiles) if (t != null) t.release();
        if (youtubeHomePage != null) {
            youtubeHomePage.close();
            youtubeHomePage = null;
        }
        channelArtwork.close();
        io.shutdownNow();
        super.onDestroy();
    }

    private void buildUi() {
        rootColumn = new LinearLayout(this);
        rootColumn.setOrientation(LinearLayout.VERTICAL);
        rootColumn.setBackgroundColor(MobileDesign.OLED_BLACK);

        // Header compacto em retrato com logo oficial dourado + versão + botão Atualizar
        topHeader = new LinearLayout(this);
        topHeader.setOrientation(LinearLayout.HORIZONTAL);
        topHeader.setGravity(Gravity.CENTER_VERTICAL);
        topHeader.setPadding(dp(12), dp(8), dp(12), dp(6));
        topHeader.setBackgroundColor(MobileDesign.OLED_BLACK);

        ImageView logo = new ImageView(this);
        logo.setImageResource(R.drawable.logo_dourado_transparente);
        logo.setScaleType(ImageView.ScaleType.FIT_START);
        topHeader.addView(logo, new LinearLayout.LayoutParams(dp(96), dp(30)));

        TextView ver = new TextView(this);
        ver.setText("v" + BuildConfig.VERSION_NAME);
        ver.setTextColor(MobileDesign.TEXT_SECONDARY);
        ver.setTextSize(11);
        topHeader.addView(ver, marginStart(dp(6)));

        topHeader.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1f));

        TextView btnHome = makePill("Início", false, v -> showHome());
        topHeader.addView(btnHome);

        TextView btnAlert = makePill("🔔", false, v -> toggleLatestUsgsAlert());
        topHeader.addView(btnAlert, marginStart(dp(6)));

        TextView btnUpdate = makePill("Atualizar", false, v -> checkForUpdates());
        topHeader.addView(btnUpdate, marginStart(dp(6)));

        rootColumn.addView(topHeader, new LinearLayout.LayoutParams(-1, -2));

        // Palco de vídeo (1, 2, 3 ou 4 telas)
        stageContainer = new FrameLayout(this);
        stageContainer.setBackgroundColor(MobileDesign.OLED_BLACK);

        mosaicRoot = new LinearLayout(this);
        mosaicRoot.setOrientation(LinearLayout.VERTICAL);
        for (int i = 0; i < 4; i++) tiles[i] = new Tile(i);
        stageContainer.addView(mosaicRoot, new FrameLayout.LayoutParams(-1, -1));

        // HUD flutuante translúcido estilo Apple (completo para Samsung DeX e paisagem; some em 2,5s ou ao tocar!)
        hudOverlay = new LinearLayout(this);
        hudOverlay.setOrientation(LinearLayout.VERTICAL);
        hudOverlay.setPadding(dp(12), dp(8), dp(12), dp(8));
        hudOverlay.setBackground(MobileDesign.glassCard(this, 18));

        hudTitle = new TextView(this);
        hudTitle.setTextColor(MobileDesign.TEXT_PRIMARY);
        hudTitle.setTextSize(13);
        hudTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        hudTitle.setSingleLine(true);
        hudTitle.setEllipsize(TextUtils.TruncateAt.END);
        hudTitle.setPadding(dp(2), 0, dp(2), dp(6));
        hudOverlay.addView(hudTitle, new LinearLayout.LayoutParams(-1, -2));

        HorizontalScrollView hudScroll = new HorizontalScrollView(this);
        hudScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout hudRow = new LinearLayout(this);
        hudRow.setOrientation(LinearLayout.HORIZONTAL);
        hudRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView hudHome = makePill("Início", false, v -> showHome());
        hudChannels = makePill("Canais", false, v -> openOrToggleDrawer(null));
        hudFavorites = makePill("★ Favoritos", false, v -> openOrToggleDrawer(MobileCatalog.COL_FAVORITES));
        hudMode1 = makePill("1 Tela", true, v -> { setMosaicMode(1); scheduleHudHide(); });
        hudMode2 = makePill("2 Telas", false, v -> { setMosaicMode(2); scheduleHudHide(); });
        hudMode3 = makePill("3 Telas", false, v -> { setMosaicMode(3); scheduleHudHide(); });
        hudMode4 = makePill("4 Telas", false, v -> { setMosaicMode(4); scheduleHudHide(); });
        hudFormat = makePill("Ajustar", false, v -> { cycleFormatMode(); scheduleHudHide(); });
        hudMute = makePill("🔊", false, v -> { toggleGlobalMute(); scheduleHudHide(); });
        TextView hudM3u = makePill("+ M3U", false, v -> promptAddM3u());
        TextView hudAlert = makePill("🔔", false, v -> toggleLatestUsgsAlert());
        TextView hudUpdate = makePill("Atualizar", false, v -> checkForUpdates());
        TextView hudRotate = makePill("Girar", false, v -> toggleOrientation());

        hudRow.addView(hudHome);
        hudRow.addView(hudChannels, marginStart(dp(6)));
        hudRow.addView(hudFavorites, marginStart(dp(6)));
        hudRow.addView(hudMode1, marginStart(dp(6)));
        hudRow.addView(hudMode2, marginStart(dp(6)));
        hudRow.addView(hudMode3, marginStart(dp(6)));
        hudRow.addView(hudMode4, marginStart(dp(6)));
        hudRow.addView(hudFormat, marginStart(dp(8)));
        hudRow.addView(hudMute, marginStart(dp(6)));
        hudRow.addView(hudM3u, marginStart(dp(6)));
        hudRow.addView(hudAlert, marginStart(dp(6)));
        hudRow.addView(hudUpdate, marginStart(dp(6)));
        hudRow.addView(hudRotate, marginStart(dp(6)));

        hudScroll.addView(hudRow);
        hudOverlay.addView(hudScroll, new LinearLayout.LayoutParams(-1, -2));

        FrameLayout.LayoutParams hudLp = new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM);
        hudLp.setMargins(dp(10), 0, dp(10), dp(10));
        stageContainer.addView(hudOverlay, hudLp);

        // Display compacto de troca de canal, igual ao da TV: só na
        // troca, nome do canal em pílula premium no topo, some sozinho.
        channelDisplay = new TextView(this);
        channelDisplay.setTextColor(MobileDesign.TEXT_PRIMARY);
        channelDisplay.setTextSize(14);
        channelDisplay.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        channelDisplay.setSingleLine(true);
        channelDisplay.setEllipsize(TextUtils.TruncateAt.END);
        channelDisplay.setPadding(dp(14), dp(7), dp(14), dp(7));
        channelDisplay.setBackground(MobileDesign.glassCard(this, 16));
        channelDisplay.setVisibility(View.GONE);
        FrameLayout.LayoutParams displayLp = new FrameLayout.LayoutParams(
                -2, -2, Gravity.TOP | Gravity.START);
        displayLp.setMargins(dp(10), dp(10), dp(10), 0);
        stageContainer.addView(channelDisplay, displayLp);

        // Coluna do player (beta12): palco ao vivo em cima e, com
        // Canais aberto em paisagem, nome/fonte do canal tocando e
        // botão Assistir embaixo, igual à coluna direita da TV.
        playerColumn = new LinearLayout(this);
        playerColumn.setOrientation(LinearLayout.VERTICAL);
        playerColumn.setBackgroundColor(MobileDesign.OLED_BLACK);
        playerColumn.addView(stageContainer,
                new LinearLayout.LayoutParams(-1, 0, 1f));
        playerInfo = new LinearLayout(this);
        playerInfo.setOrientation(LinearLayout.VERTICAL);
        playerInfo.setPadding(dp(14), dp(10), dp(14), dp(12));
        playerInfo.setVisibility(View.GONE);
        LinearLayout playerBadgeRow = new LinearLayout(this);
        playerBadgeRow.setOrientation(LinearLayout.HORIZONTAL);
        playerBadgeRow.setGravity(Gravity.CENTER_VERTICAL);
        playerBadgeRow.addView(TvHomeBridge.liveBadge(this));
        playerFavorite = makePill("☆ Favoritar", false, v -> {
            MobileCatalog.Channel playing = playingChannel();
            if (playing != null) toggleFavorite(playing.id);
        });
        playerBadgeRow.addView(playerFavorite, marginStart(dp(10)));
        playerInfo.addView(playerBadgeRow,
                new LinearLayout.LayoutParams(-1, -2));
        playerName = new TextView(this);
        playerName.setTextColor(MobileDesign.TEXT_PRIMARY);
        playerName.setTextSize(20);
        playerName.setTypeface(
                Typeface.create("sans-serif-medium", Typeface.BOLD));
        playerName.setSingleLine(true);
        playerName.setEllipsize(TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams playerNameLp =
                new LinearLayout.LayoutParams(-1, -2);
        playerNameLp.topMargin = dp(8);
        playerInfo.addView(playerName, playerNameLp);
        playerSource = new TextView(this);
        playerSource.setTextColor(MobileDesign.TEXT_SECONDARY);
        playerSource.setTextSize(12);
        playerSource.setSingleLine(true);
        playerSource.setEllipsize(TextUtils.TruncateAt.END);
        playerInfo.addView(playerSource,
                new LinearLayout.LayoutParams(-1, -2));
        View watchButton = TvHomeBridge.resumeButton(this,
                "Assistir em tela cheia", this::closeLandscapeDrawer);
        LinearLayout.LayoutParams watchLp =
                new LinearLayout.LayoutParams(-2, -2);
        watchLp.topMargin = dp(10);
        playerInfo.addView(watchButton, watchLp);
        playerColumn.addView(playerInfo,
                new LinearLayout.LayoutParams(-1, -2));
        rootColumn.addView(playerColumn,
                new LinearLayout.LayoutParams(-1, dp(230)));

        // Barra compacta de controle (1 / 2 / 3 / 4 telas + Formato + Som + Lista M3U)
        HorizontalScrollView barScroll = new HorizontalScrollView(this);
        barScroll.setHorizontalScrollBarEnabled(false);
        barScroll.setBackgroundColor(0xFF07090F);
        controlBar = new LinearLayout(this);
        controlBar.setOrientation(LinearLayout.HORIZONTAL);
        controlBar.setGravity(Gravity.CENTER_VERTICAL);
        controlBar.setPadding(dp(10), dp(8), dp(10), dp(8));

        TextView btnHomeBar = makePill("Início", false, v -> showHome());
        TextView btnChannelsBar = makePill("Canais", false, v -> {
            // Em pé Canais já está embaixo: volta à lista do canal
            // tocando e mostra a linha dele, igual a reabrir na TV.
            MobileCatalog.Channel playing = playingChannel();
            selectList(MobileChannelsLogic.openList(
                    playing == null ? null : playing.collection,
                    selectedCollection, listNames, false));
            scrollToPlayingChannel();
        });
        btnMode1 = makePill("1 Tela", true, v -> setMosaicMode(1));
        btnMode2 = makePill("2 Telas", false, v -> setMosaicMode(2));
        btnMode3 = makePill("3 Telas", false, v -> setMosaicMode(3));
        btnMode4 = makePill("4 Telas", false, v -> setMosaicMode(4));
        btnFormat = makePill("Ajustar", false, v -> cycleFormatMode());
        btnMute = makePill("🔊", false, v -> toggleGlobalMute());
        TextView btnM3u = makePill("+ M3U", false, v -> promptAddM3u());

        controlBar.addView(btnHomeBar);
        controlBar.addView(btnChannelsBar, marginStart(dp(6)));
        controlBar.addView(btnMode1, marginStart(dp(6)));
        controlBar.addView(btnMode2, marginStart(dp(6)));
        controlBar.addView(btnMode3, marginStart(dp(6)));
        controlBar.addView(btnMode4, marginStart(dp(6)));
        controlBar.addView(btnFormat, marginStart(dp(8)));
        controlBar.addView(btnMute, marginStart(dp(6)));
        controlBar.addView(btnM3u, marginStart(dp(6)));
        barScroll.addView(controlBar);
        rootColumn.addView(barScroll, new LinearLayout.LayoutParams(-1, -2));

        // Canais em três colunas igual à TV (beta12): listas e
        // canais aqui, player ao vivo na coluna do palco. Em
        // paisagem as três ficam lado a lado; em pé o player fica
        // em cima e listas/canais dividem a largura sem espremer.
        browserPane = new LinearLayout(this);
        browserPane.setOrientation(LinearLayout.VERTICAL);
        browserPane.setBackgroundColor(MobileDesign.OLED_BLACK);

        drawerHeader = new LinearLayout(this);
        drawerHeader.setOrientation(LinearLayout.HORIZONTAL);
        drawerHeader.setGravity(Gravity.CENTER_VERTICAL);
        drawerHeader.setPadding(dp(12), dp(10), dp(10), dp(4));
        TextView drawerTitle = new TextView(this);
        drawerTitle.setText("Canais");
        drawerTitle.setTextColor(MobileDesign.TEXT_PRIMARY);
        drawerTitle.setTextSize(17);
        drawerTitle.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        drawerHeader.addView(drawerTitle, new LinearLayout.LayoutParams(0, -2, 1f));
        toggleListsButton = makePill("Recolher listas", false,
                v -> toggleLists());
        drawerHeader.addView(toggleListsButton);
        drawerClose = makePill("✕ Fechar", true,
                v -> closeLandscapeDrawer());
        drawerHeader.addView(drawerClose, marginStart(dp(6)));
        browserPane.addView(drawerHeader, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout columnsRow = new LinearLayout(this);
        columnsRow.setOrientation(LinearLayout.HORIZONTAL);
        columnsRow.setPadding(dp(8), dp(4), dp(8), dp(8));

        // Coluna 1: listas, na ordem da TV, com ícone vivo da TV
        // e contagem honesta de canais de cada lista.
        listsColumn = new LinearLayout(this);
        listsColumn.setOrientation(LinearLayout.VERTICAL);
        listsColumn.setBackground(MobileDesign.glassCard(this, 16));
        listsColumn.setPadding(dp(6), dp(8), dp(6), dp(6));
        TextView listsHeading = new TextView(this);
        listsHeading.setText("Listas");
        listsHeading.setTextColor(MobileDesign.TEXT_PRIMARY);
        listsHeading.setTextSize(13);
        listsHeading.setTypeface(
                Typeface.create("sans-serif-medium", Typeface.BOLD));
        listsHeading.setPadding(dp(8), 0, dp(8), dp(4));
        listsColumn.addView(listsHeading,
                new LinearLayout.LayoutParams(-1, -2));
        listsList = new ListView(this);
        listsList.setDivider(null);
        listsList.setDividerHeight(dp(3));
        listsList.setVerticalScrollBarEnabled(false);
        listsAdapter = new ListsAdapter();
        listsList.setAdapter(listsAdapter);
        listsColumn.addView(listsList,
                new LinearLayout.LayoutParams(-1, 0, 1f));
        columnsRow.addView(listsColumn,
                new LinearLayout.LayoutParams(0, -1,
                        MobileChannelsLogic.LISTS_WEIGHT));

        // Coluna 2: canais da lista, título, busca nesta lista e
        // status honesto, como a coluna do meio da TV.
        channelsColumn = new LinearLayout(this);
        channelsColumn.setOrientation(LinearLayout.VERTICAL);
        channelsColumn.setBackground(MobileDesign.glassCard(this, 16));
        channelsColumn.setPadding(dp(8), dp(8), dp(8), dp(6));
        listTitle = new TextView(this);
        listTitle.setTextColor(MobileDesign.TEXT_PRIMARY);
        listTitle.setTextSize(15);
        listTitle.setTypeface(
                Typeface.create("sans-serif-medium", Typeface.BOLD));
        listTitle.setSingleLine(true);
        listTitle.setEllipsize(TextUtils.TruncateAt.END);
        listTitle.setPadding(dp(4), 0, dp(4), dp(4));
        channelsColumn.addView(listTitle,
                new LinearLayout.LayoutParams(-1, -2));
        searchInput = new EditText(this);
        searchInput.setHint("Buscar nesta lista");
        searchInput.setHintTextColor(MobileDesign.TEXT_SECONDARY);
        searchInput.setTextColor(MobileDesign.TEXT_PRIMARY);
        searchInput.setTextSize(14);
        searchInput.setSingleLine(true);
        searchInput.setPadding(dp(12), dp(8), dp(12), dp(8));
        searchInput.setBackground(MobileDesign.glassCard(this, 14));
        searchInput.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) {}
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) {
                searchQuery = s == null ? "" : s.toString();
                refreshFilteredChannels();
            }
            @Override public void afterTextChanged(Editable s) {}
        });
        channelsColumn.addView(searchInput,
                new LinearLayout.LayoutParams(-1, -2));
        listStatus = new TextView(this);
        listStatus.setTextColor(MobileDesign.TEXT_SECONDARY);
        listStatus.setTextSize(11);
        listStatus.setPadding(dp(4), dp(5), dp(4), dp(3));
        channelsColumn.addView(listStatus,
                new LinearLayout.LayoutParams(-1, -2));
        channelsList = new ListView(this);
        channelsList.setDivider(null);
        channelsList.setDividerHeight(dp(4));
        channelsList.setClipToPadding(false);
        channelsList.setVerticalScrollBarEnabled(false);
        adapter = new ChannelAdapter();
        channelsList.setAdapter(adapter);
        channelsColumn.addView(channelsList,
                new LinearLayout.LayoutParams(-1, 0, 1f));
        LinearLayout.LayoutParams channelsLp =
                new LinearLayout.LayoutParams(0, -1,
                        MobileChannelsLogic.CHANNELS_WEIGHT);
        channelsLp.setMarginStart(dp(8));
        columnsRow.addView(channelsColumn, channelsLp);

        browserPane.addView(columnsRow,
                new LinearLayout.LayoutParams(-1, 0, 1f));
        rebuildLists();

        rootColumn.addView(browserPane, new LinearLayout.LayoutParams(-1, 0, 1f));

        screenRoot = new FrameLayout(this);
        screenRoot.setBackgroundColor(MobileDesign.OLED_BLACK);
        // Area segura: barra de navegacao e recorte de camera
        // nunca cobrem a tarja do L nem a home (foto 2026-12-31
        // 01h00, tarja cortada embaixo). O preto OLED preenche
        // o resto, igual ao fundo da TV.
        screenRoot.setOnApplyWindowInsetsListener((v, insets) -> {
            int left = insets.getSystemWindowInsetLeft();
            int right = insets.getSystemWindowInsetRight();
            int bottom = insets.getSystemWindowInsetBottom();
            if (android.os.Build.VERSION.SDK_INT >= 28
                    && insets.getDisplayCutout() != null) {
                left = Math.max(left,
                        insets.getDisplayCutout().getSafeInsetLeft());
                right = Math.max(right,
                        insets.getDisplayCutout().getSafeInsetRight());
                bottom = Math.max(bottom,
                        insets.getDisplayCutout().getSafeInsetBottom());
            }
            v.setPadding(left, 0, right, bottom);
            return insets;
        });
        screenRoot.addView(rootColumn, new FrameLayout.LayoutParams(-1, -1));
        homePane = buildHomePane();
        screenRoot.addView(homePane, new FrameLayout.LayoutParams(-1, -1));
        // YouTube da home (beta13): página do YouTube em tela
        // cheia dentro do Mosaico, abaixo do L do Argos, que é
        // adicionado depois e continua por cima de tudo.
        youtubeHomePane = new FrameLayout(this);
        youtubeHomePane.setBackgroundColor(MobileDesign.OLED_BLACK);
        youtubeHomePane.setVisibility(View.GONE);
        screenRoot.addView(youtubeHomePane,
                new FrameLayout.LayoutParams(-1, -1));
        stageContainer.addOnLayoutChangeListener(
                (v, l, t, r, b, ol, ot, orr, ob) -> {
                    if (argosOverlay != null && argosOverlay.isShowing()) {
                        applyAlertStageLayout();
                    }
                });
        // Sem dispensa por toque, igual à TV: o callback da
        // reserva não encerra aviso nenhum.
        argosOverlay = new MobileArgosOverlay(this, () -> {
        });
        screenRoot.addView(argosOverlay, new FrameLayout.LayoutParams(-1, -1));
        TvYouTubeBridge.registerL(argosOverlay, screenRoot);
        setContentView(screenRoot);
        rebuildMosaicLayout();
    }

    // ---------- Home "mosaico vivo" (beta11, igual à TV) ----------

    /** Recipiente da home: preto OLED, rolagem vertical por toque. */
    private ScrollView buildHomePane() {
        ScrollView pane = new ScrollView(this);
        pane.setBackground(MobileDesign.homeBackdrop(this));
        pane.setFillViewport(true);
        pane.setVerticalScrollBarEnabled(false);
        homeColumn = new LinearLayout(this);
        homeColumn.setOrientation(LinearLayout.VERTICAL);
        homeColumn.setPadding(dp(20), dp(16), dp(20), dp(32));
        pane.addView(homeColumn, new ScrollView.LayoutParams(-1, -2));
        return pane;
    }

    private List<MobileCatalog.Channel> tileChannels() {
        List<MobileCatalog.Channel> out = new ArrayList<>();
        for (Tile t : tiles) out.add(t == null ? null : t.channel);
        return out;
    }

    /** Mostra a home viva e busca a arte oficial fresca. */
    private void showHome() {
        if (homePane == null) return;
        if (youtubeHomeOpen) closeYouTubeHomePage();
        if (landscapeDrawerOpen) closeLandscapeDrawer();
        homeVisible = true;
        homePane.setVisibility(View.VISIBLE);
        homePane.bringToFront();
        if (argosOverlay != null && argosOverlay.isShowing()) {
            argosOverlay.bringToFront();
        }
        if (argosPanel != null && argosQueue.current() != null) {
            argosPanel.view().bringToFront();
        }
        rebuildHome();
        fetchHomeArtwork();
        mainHandler.removeCallbacks(homeClockTask);
        mainHandler.post(homeClockTask);
    }

    private void hideHome() {
        homeVisible = false;
        if (homePane != null) homePane.setVisibility(View.GONE);
        mainHandler.removeCallbacks(homeClockTask);
    }

    /**
     * Botão YouTube da home igual à TV (beta13): a página do
     * YouTube 2.1.6 limpo abre embutida em tela cheia, com
     * Assistir próximo, fila e miniplayer íntegros, o L do
     * Argos por cima e as quadras caladas atrás dela. Toque
     * aqui é da página (é a interface dela); sair é no Voltar
     * ou no Fechar do Mosaico, sem app separado.
     */
    private void openYouTubeHome() {
        if (youtubeHomePane == null) return;
        hideHome();
        youtubeHomeOpen = true;
        if (youtubeHomePage == null) {
            youtubeHomePage = TvYouTubeBridge.createPage(
                    this, null, false,
                    new TvYouTubeBridge.PageListener() {
                        @Override public void onExit() {
                            closeYouTubeHomePage();
                            showHome();
                        }
                        @Override public void onFailed(
                                String reason) {
                            closeYouTubeHomePage();
                            showHome();
                            Toast.makeText(
                                    MobileMainActivity.this,
                                    "YouTube indisponível no "
                                            + "YouTube · " + reason,
                                    Toast.LENGTH_SHORT).show();
                        }
                    });
            youtubeHomePane.addView(youtubeHomePage.view(),
                    new FrameLayout.LayoutParams(-1, -1));
            // Fechar do Mosaico sempre alcançável por toque,
            // por cima da página sem cobrir o vídeo inteiro.
            TextView close = makePill("✕ Fechar", true, v -> {
                closeYouTubeHomePage();
                showHome();
            });
            FrameLayout.LayoutParams closeLp =
                    new FrameLayout.LayoutParams(
                            -2, -2, Gravity.TOP | Gravity.END);
            closeLp.setMargins(0, dp(10), dp(10), 0);
            youtubeHomePane.addView(close, closeLp);
            youtubeHomePage.start();
        } else {
            youtubeHomePage.setPreviewMode(false);
        }
        youtubeHomePane.setVisibility(View.VISIBLE);
        youtubeHomePane.bringToFront();
        if (argosOverlay != null && argosOverlay.isShowing()) {
            argosOverlay.bringToFront();
        }
        if (argosPanel != null && argosQueue.current() != null) {
            argosPanel.view().bringToFront();
        }
        updateAllAudioAndChrome();
    }

    /** Fecha a página do YouTube da home e libera o player. */
    private void closeYouTubeHomePage() {
        youtubeHomeOpen = false;
        if (youtubeHomePane != null) {
            youtubeHomePane.setVisibility(View.GONE);
            youtubeHomePane.removeAllViews();
        }
        if (youtubeHomePage != null) {
            youtubeHomePage.close();
            youtubeHomePage = null;
        }
        updateAllAudioAndChrome();
        // Quem estava esperando o freio/página tenta já:
        // fechar o YouTube da home é quando o login na
        // conta pode ter acabado de acontecer, e a quadra
        // sem reserva (CNN Brasil) não pode continuar preta
        // esperando o resto da espera com a conta já dentro.
        if (sessionStarted) {
            for (Tile t : tiles) {
                if (t != null && t.channel != null
                        && t.engineRetryTask != null) {
                    t.tune(t.channel);
                }
            }
            updateAllAudioAndChrome();
        }
    }

    /** Voltar com a página do YouTube da home aberta. */
    private void onYouTubeHomeBack() {
        if (youtubeHomePage == null) {
            closeYouTubeHomePage();
            showHome();
            return;
        }
        switch (MobileYouTubeLogic.homeBackAction(
                youtubeHomePage.miniPlayerActive(),
                youtubeHomePage.canGoBack())) {
            case RETURN_FROM_MINI_PLAYER:
                youtubeHomePage.returnFromMiniPlayer();
                break;
            case GO_BACK_IN_PAGE:
                youtubeHomePage.goBack();
                break;
            default:
                closeYouTubeHomePage();
                showHome();
                break;
        }
    }

    /**
     * Retomar ao vivo: volta à sessão salva (modo, quadras e áudio)
     * sintonizando o que ainda não tocava; já tocando, só sai da
     * home sem resintonizar nada.
     */
    private void resumeLive() {
        hideHome();
        if (!sessionStarted) {
            sessionStarted = true;
            for (int i = 0; i < mode && i < tiles.length; i++) {
                if (tiles[i] != null && tiles[i].channel != null) {
                    tiles[i].tune(tiles[i].channel);
                }
            }
            updateAllAudioAndChrome();
        }
        setHudVisible(true);
    }

    /** Toque no card sintoniza o canal na quadra do áudio. */
    private void openHomeChannel(MobileCatalog.Channel channel) {
        if (channel == null) return;
        int target = isSlotVisible(audioSlot) ? audioSlot : 0;
        tiles[target].channel = channel;
        selectedCollection = channel.collection;
        rebuildLists();
        refreshFilteredChannels();
        if (!sessionStarted) {
            // Primeira sintonia: as outras quadras salvas entram
            // junto, preservando o mosaico da sessão.
            resumeLive();
        } else {
            hideHome();
            tiles[target].tune(channel);
            updateAllAudioAndChrome();
            setHudVisible(true);
        }
        saveSession();
        updateHudTitle();
    }

    /** "Ver todos" da prateleira abre a lista em Canais 3 colunas. */
    private void openCollectionFromHome(String collection) {
        selectList(collection);
        hideHome();
        if (isLandscape()) {
            landscapeDrawerOpen = true;
            applyOrientationLayout();
        }
        scrollToPlayingChannel();
        setHudVisible(true);
    }

    /**
     * Thumbnail oficial das lives verificadas (snapshot da TV)
     * para os cards; sem snapshot fresco, o logo oficial do
     * catálogo continua de reserva em cada card.
     */
    private void fetchHomeArtwork() {
        if (homeArtworkFetching) return;
        homeArtworkFetching = true;
        io.execute(() -> {
            Map<String, String> artwork = MobileHomeLogic.cleanArtwork(
                    TvCatalogBridge.artworkUrls(liveSnapshot()));
            mainHandler.post(() -> {
                homeArtworkFetching = false;
                if (!artwork.equals(homeArtwork)) {
                    homeArtwork = artwork;
                    if (homeVisible) rebuildHome();
                }
            });
        });
    }

    private void updateHomeClock() {
        if (homeClock == null) return;
        Calendar now = Calendar.getInstance();
        homeClock.setText(String.format(Locale.ROOT, "%02d:%02d",
                now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE)));
    }

    private TextView homeText(String text, float sizeSp, int color,
                              boolean bold) {
        TextView view = new TextView(this);
        view.setText(text);
        view.setTextSize(sizeSp);
        view.setTextColor(color);
        if (bold) {
            view.setTypeface(Typeface.create("sans-serif-medium",
                    Typeface.BOLD));
        }
        return view;
    }

    private void roundClip(View view, int radiusDp) {
        final float radius = dp(radiusDp);
        view.setOutlineProvider(new android.view.ViewOutlineProvider() {
            @Override public void getOutline(View v,
                                             android.graphics.Outline outline) {
                outline.setRoundRect(0, 0, v.getWidth(), v.getHeight(),
                        radius);
            }
        });
        view.setClipToOutline(true);
    }

    /** Resposta ao toque do card: encolhe leve e volta, sem travar. */
    private void pressable(View view) {
        view.setOnTouchListener((v, event) -> {
            if (event.getAction() == MotionEvent.ACTION_DOWN) {
                v.animate().scaleX(0.97f).scaleY(0.97f)
                        .setDuration(90).start();
            } else if (event.getAction() == MotionEvent.ACTION_UP
                    || event.getAction() == MotionEvent.ACTION_CANCEL) {
                v.animate().scaleX(1f).scaleY(1f)
                        .setDuration(140).start();
            }
            return false;
        });
    }

    /** Card de canal: imagem oficial, selo AO VIVO vivo e nome. */
    private View homeCard(MobileCatalog.Channel channel) {
        FrameLayout card = new FrameLayout(this);
        card.setBackground(MobileDesign.homeCard(this));
        roundClip(card, 18);
        card.setContentDescription(channel.name + ", "
                + channel.collection);
        MobileChannelArtwork.Art art = channelArtwork.new Art(this);
        art.bind(channel,
                MobileHomeLogic.artworkFor(channel, homeArtwork));
        card.addView(art, new FrameLayout.LayoutParams(-1, -1));

        View scrim = new View(this);
        scrim.setBackground(MobileDesign.cardScrim(this));
        FrameLayout.LayoutParams scrimLp = new FrameLayout.LayoutParams(
                -1, dp(64), Gravity.BOTTOM);
        card.addView(scrim, scrimLp);

        View badge = TvHomeBridge.liveBadge(this);
        FrameLayout.LayoutParams badgeLp = new FrameLayout.LayoutParams(
                -2, -2, Gravity.TOP | Gravity.START);
        badgeLp.setMargins(dp(8), dp(8), 0, 0);
        card.addView(badge, badgeLp);

        if (favoriteIds.contains(channel.id)) {
            TextView star = homeText("★", 15, MobileDesign.GOLD, true);
            FrameLayout.LayoutParams starLp = new FrameLayout.LayoutParams(
                    -2, -2, Gravity.TOP | Gravity.END);
            starLp.setMargins(0, dp(6), dp(9), 0);
            card.addView(star, starLp);
        }

        LinearLayout labels = new LinearLayout(this);
        labels.setOrientation(LinearLayout.VERTICAL);
        labels.setPadding(dp(10), 0, dp(10), dp(8));
        TextView name = homeText(channel.name, 14,
                MobileDesign.TEXT_PRIMARY, true);
        name.setSingleLine(true);
        name.setEllipsize(TextUtils.TruncateAt.END);
        labels.addView(name);
        TextView sub = homeText(
                channel.country + "  ·  " + channel.collection, 11,
                MobileDesign.TEXT_SECONDARY, false);
        sub.setSingleLine(true);
        sub.setEllipsize(TextUtils.TruncateAt.END);
        labels.addView(sub);
        card.addView(labels, new FrameLayout.LayoutParams(
                -1, -2, Gravity.BOTTOM));

        card.setOnClickListener(v -> openHomeChannel(channel));
        pressable(card);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                isLandscape() ? dp(208) : dp(184),
                isLandscape() ? dp(146) : dp(130));
        lp.setMarginEnd(dp(10));
        card.setLayoutParams(lp);
        return card;
    }

    /** Destaque Retomar ao vivo com a sessão salva, igual à TV. */
    private View resumeCard(List<View> cascade) {
        List<MobileCatalog.Channel> session = tileChannels();
        MobileCatalog.Channel featured = MobileHomeLogic.resumeChannel(
                session, audioSlot, mode);
        FrameLayout card = new FrameLayout(this);
        card.setBackground(MobileDesign.homeCard(this));
        roundClip(card, 20);
        card.setContentDescription("Retomar ao vivo");
        if (featured != null) {
            MobileChannelArtwork.Art art = channelArtwork.new Art(this);
            art.bind(featured,
                    MobileHomeLogic.artworkFor(featured, homeArtwork));
            card.addView(art, new FrameLayout.LayoutParams(-1, -1));
        }
        View scrim = new View(this);
        scrim.setBackground(MobileDesign.cardScrim(this));
        card.addView(scrim, new FrameLayout.LayoutParams(
                -1, dp(170), Gravity.BOTTOM));
        // Mosaico da sessao: as quadras salvas em miniatura com
        // a arte oficial de cada canal, grudadas como no L.
        LinearLayout mosaicMini = new LinearLayout(this);
        mosaicMini.setOrientation(LinearLayout.VERTICAL);
        int shown = 0;
        for (int row = 0; row < 2 && shown < mode; row++) {
            LinearLayout miniRow = new LinearLayout(this);
            miniRow.setOrientation(LinearLayout.HORIZONTAL);
            for (int col = 0; col < 2 && shown < mode; col++, shown++) {
                MobileCatalog.Channel ch = shown < session.size()
                        ? session.get(shown) : null;
                FrameLayout cell = new FrameLayout(this);
                cell.setBackground(MobileDesign.homeCard(this));
                roundClip(cell, 10);
                if (ch != null) {
                    MobileChannelArtwork.Art cellArt =
                            channelArtwork.new Art(this);
                    cellArt.bind(ch, MobileHomeLogic.artworkFor(
                            ch, homeArtwork));
                    cell.addView(cellArt,
                            new FrameLayout.LayoutParams(-1, -1));
                    TextView cellName = homeText(ch.name, 9,
                            MobileDesign.TEXT_PRIMARY, true);
                    cellName.setSingleLine(true);
                    cellName.setEllipsize(TextUtils.TruncateAt.END);
                    cellName.setPadding(dp(6), 0, dp(6), dp(4));
                    cell.addView(cellName, new FrameLayout.LayoutParams(
                            -1, -2, Gravity.BOTTOM));
                }
                LinearLayout.LayoutParams cellLp =
                        new LinearLayout.LayoutParams(
                                isLandscape() ? dp(132) : dp(104),
                                isLandscape() ? dp(74) : dp(58));
                if (col == 0) cellLp.setMarginEnd(dp(4));
                miniRow.addView(cell, cellLp);
            }
            if (row == 0) {
                LinearLayout.LayoutParams rowLp =
                        new LinearLayout.LayoutParams(-2, -2);
                rowLp.bottomMargin = dp(4);
                mosaicMini.addView(miniRow, rowLp);
            } else {
                mosaicMini.addView(miniRow);
            }
        }
        FrameLayout.LayoutParams mosaicLp = new FrameLayout.LayoutParams(
                -2, -2, Gravity.TOP | Gravity.END);
        mosaicLp.setMargins(0, dp(14), dp(14), 0);
        card.addView(mosaicMini, mosaicLp);

        View badge = TvHomeBridge.liveBadge(this);
        FrameLayout.LayoutParams badgeLp = new FrameLayout.LayoutParams(
                -2, -2, Gravity.TOP | Gravity.START);
        badgeLp.setMargins(dp(12), dp(12), 0, 0);
        card.addView(badge, badgeLp);

        LinearLayout labels = new LinearLayout(this);
        labels.setOrientation(LinearLayout.VERTICAL);
        labels.setPadding(dp(16), 0, dp(16), dp(14));
        labels.addView(homeText("Continuar assistindo", 12,
                MobileDesign.GOLD, true));
        TextView title = homeText(
                featured == null ? "Retomar ao vivo" : featured.name,
                26, MobileDesign.TEXT_PRIMARY, true);
        title.setSingleLine(true);
        title.setEllipsize(TextUtils.TruncateAt.END);
        labels.addView(title);
        TextView summary = homeText(
                MobileHomeLogic.resumeSummary(mode, session, audioSlot),
                12, MobileDesign.TEXT_SECONDARY, false);
        summary.setSingleLine(true);
        summary.setEllipsize(TextUtils.TruncateAt.END);
        labels.addView(summary);
        View resume = TvHomeBridge.resumeButton(
                this, "Retomar ao vivo", this::resumeLive);
        LinearLayout.LayoutParams resumeLp = new LinearLayout.LayoutParams(
                -2, -2);
        resumeLp.topMargin = dp(10);
        labels.addView(resume, resumeLp);
        card.addView(labels, new FrameLayout.LayoutParams(
                -1, -2, Gravity.BOTTOM));

        card.setOnClickListener(v -> resumeLive());
        pressable(card);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                -1, isLandscape() ? dp(264) : dp(248));
        lp.topMargin = dp(14);
        card.setLayoutParams(lp);
        cascade.add(card);
        return card;
    }

    /** Monta a home inteira: marca, Retomar e prateleiras vivas. */
    private void rebuildHome() {
        if (homeColumn == null) return;
        homeColumn.removeAllViews();
        List<View> cascade = new ArrayList<>();

        LinearLayout header = new LinearLayout(this);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        ImageView logo = new ImageView(this);
        // Logo dourado oficial, sem alteração (mesmo recurso).
        logo.setImageResource(R.drawable.logo_dourado_transparente);
        logo.setScaleType(ImageView.ScaleType.FIT_START);
        logo.setContentDescription("Mosaico TV");
        header.addView(logo, new LinearLayout.LayoutParams(dp(150), dp(47)));
        header.addView(new View(this),
                new LinearLayout.LayoutParams(0, 1, 1f));
        homeClock = homeText("", 16, MobileDesign.TEXT_PRIMARY, true);
        header.addView(homeClock);
        TextView bell = makePill("🔔", false,
                v -> toggleLatestUsgsAlert());
        header.addView(bell, marginStart(dp(10)));
        TextView update = makePill("Atualizar", false,
                v -> checkForUpdates());
        header.addView(update, marginStart(dp(6)));
        homeColumn.addView(header, new LinearLayout.LayoutParams(-1, -2));
        cascade.add(header);
        updateHomeClock();

        TextView subtitle = homeText(
                "Mosaico vivo · toque num card para sintonizar",
                12, MobileDesign.TEXT_SECONDARY, false);
        LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(
                -1, -2);
        subLp.topMargin = dp(2);
        homeColumn.addView(subtitle, subLp);
        cascade.add(subtitle);

        // Botão YouTube igual à TV: abre direto no YouTube
        // embutido, sem propaganda e sem sair do Mosaico.
        TextView youtubeButton = makePill(
                "▶ YouTube sem propaganda", true,
                v -> openYouTubeHome());
        youtubeButton.setContentDescription(
                "YouTube sem propaganda no YouTube embutido");
        LinearLayout.LayoutParams youtubeLp =
                new LinearLayout.LayoutParams(-2, -2);
        youtubeLp.topMargin = dp(12);
        homeColumn.addView(youtubeButton, youtubeLp);
        cascade.add(youtubeButton);

        homeColumn.addView(resumeCard(cascade));

        for (MobileHomeLogic.Shelf shelf
                : MobileHomeLogic.shelves(allChannels, favoriteIds)) {
            LinearLayout shelfHeader = new LinearLayout(this);
            shelfHeader.setOrientation(LinearLayout.HORIZONTAL);
            shelfHeader.setGravity(Gravity.CENTER_VERTICAL);
            View shelfBar = new View(this);
            shelfBar.setBackgroundColor(MobileDesign.GOLD);
            LinearLayout.LayoutParams barLp =
                    new LinearLayout.LayoutParams(dp(4), dp(20));
            barLp.setMarginEnd(dp(10));
            shelfHeader.addView(shelfBar, barLp);
            shelfHeader.addView(homeText(shelf.title, 18,
                    MobileDesign.TEXT_PRIMARY, true));
            TextView count = homeText("  " + shelf.total, 12,
                    MobileDesign.TEXT_SECONDARY, false);
            shelfHeader.addView(count);
            shelfHeader.addView(new View(this),
                    new LinearLayout.LayoutParams(0, 1, 1f));
            if (shelf.hasMore()) {
                TextView all = makePill("Ver todos", false,
                        v -> openCollectionFromHome(shelf.title));
                shelfHeader.addView(all);
            }
            LinearLayout.LayoutParams headLp =
                    new LinearLayout.LayoutParams(-1, -2);
            headLp.topMargin = dp(20);
            headLp.bottomMargin = dp(10);
            homeColumn.addView(shelfHeader, headLp);
            cascade.add(shelfHeader);

            HorizontalScrollView scroll = new HorizontalScrollView(this);
            scroll.setHorizontalScrollBarEnabled(false);
            scroll.setClipToPadding(false);
            LinearLayout row = new LinearLayout(this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            for (MobileCatalog.Channel channel : shelf.cards) {
                row.addView(homeCard(channel));
            }
            scroll.addView(row);
            homeColumn.addView(scroll,
                    new LinearLayout.LayoutParams(-1, -2));
            cascade.add(scroll);
        }

        TextView version = homeText(
                "Mosaico Mobile v" + BuildConfig.VERSION_NAME,
                11, MobileDesign.TEXT_SECONDARY, false);
        LinearLayout.LayoutParams verLp = new LinearLayout.LayoutParams(
                -1, -2);
        verLp.topMargin = dp(24);
        homeColumn.addView(version, verLp);

        // Entrada em cascata da TV: cada peça sobe e aparece em
        // fila; movimento reduzido deixa tudo parado no lugar.
        TvHomeBridge.cascade(cascade);
    }

    /** Display de troca: compacto, só na troca, some em 2,5s. */
    private void showChannelDisplay(Tile tile, MobileCatalog.Channel ch) {
        if (channelDisplay == null || ch == null) return;
        boolean focused = mode == 1 || expandedSlot == tile.index
                || tile.index == audioSlot;
        if (!focused) return;
        channelDisplay.setText(ch.name + "  ·  " + ch.collection);
        channelDisplay.setVisibility(View.VISIBLE);
        channelDisplay.bringToFront();
        if (hudOverlay != null && hudVisible) hudOverlay.bringToFront();
        mainHandler.removeCallbacks(hideChannelDisplayTask);
        mainHandler.postDelayed(hideChannelDisplayTask, HUD_TIMEOUT_MS);
    }

    /** Deslize lateral = setas da TV: troca de canal em 1 tela/expandido. */
    private boolean onTileFling(Tile tile, MotionEvent e1, MotionEvent e2,
            float velocityX, float velocityY) {
        if (e1 == null || e2 == null) return false;
        if (mode > 1 && expandedSlot < 0) return false;
        float dx = e2.getX() - e1.getX();
        float dy = e2.getY() - e1.getY();
        if (Math.abs(dx) < dp(64) || Math.abs(dx) < Math.abs(dy) * 1.5f
                || Math.abs(velocityX) < 400f) {
            return false;
        }
        if (allChannels.isEmpty() || tile.channel == null) return false;
        // Igual às setas da TV: deslize fica na mesma lista —
        // Gaules cicla os 3 (Kick -> YouTube -> Gaules 1), Mundo 2
        // só com Mundo 2, TV Aberta só com TV Aberta, país só com
        // o país. Favoritos deslizam entre favoritos.
        List<MobileCatalog.Channel> cycle =
                MobileCatalog.COL_FAVORITES.equals(selectedCollection)
                        && favoriteIds.contains(tile.channel.id)
                        ? MobileCatalog.filter(allChannels,
                                MobileCatalog.COL_FAVORITES, favoriteIds, "")
                        : MobileCatalog.swipeCycle(allChannels, tile.channel);
        int step = dx < 0 ? 1 : -1;
        MobileCatalog.Channel next =
                MobileCatalog.nextInCycle(cycle, tile.channel, step);
        if (next == null) return false;
        audioSlot = tile.index;
        tile.tune(next);
        updateAllAudioAndChrome();
        saveSession();
        return true;
    }

    private void onTileSingleTap(Tile tile) {
        // Beta25: quadra em espera anti-robo/login e tocavel —
        // o toque abre a emergencia Cobalt direto na live em
        // tela cheia, na hora, sem reperguntar o visitante e
        // sem furar o freio de 10 min do motor; ao voltar do
        // Cobalt a espera e a sondagem sao reagendadas. Era a
        // CNN Brasil
        // da foto de 2027-01-01, presa no aviso sem caminho.
        if (tile.botWaitingVideoId != null
                && !tile.botWaitingVideoId.isEmpty()
                && MobileYouTubeLogic.botOrLoginRefusal(
                        tile.botWaitingReason)) {
            audioSlot = tile.index;
            globalMute = false;
            String videoId = tile.botWaitingVideoId;
            String reason = tile.botWaitingReason;
            tile.showEmergencyPage(videoId, reason);
            updateAllAudioAndChrome();
            saveSession();
            return;
        }
        // Com Canais aberto o toque no player é do player (áudio/
        // HUD), igual à coluna da TV; fechar é no Fechar/Voltar.
        if (mode > 1 && expandedSlot < 0) {
            if (audioSlot != tile.index) {
                audioSlot = tile.index;
                globalMute = false;
                updateAllAudioAndChrome();
                saveSession();
                String name = tile.channel != null ? tile.channel.name : ("Quadro " + (tile.index + 1));
                Toast.makeText(this, "🔊 Áudio: " + name, Toast.LENGTH_SHORT).show();
            } else {
                setHudVisible(!hudVisible);
            }
        } else {
            setHudVisible(!hudVisible);
        }
    }

    private void onTileDoubleTap(Tile tile) {
        if (mode <= 1) {
            toggleOrientation();
            return;
        }
        if (expandedSlot == tile.index) {
            expandedSlot = -1;
        } else {
            expandedSlot = tile.index;
            audioSlot = tile.index;
        }
        rebuildMosaicLayout();
        updateAllAudioAndChrome();
    }

    private void onTileLongPress(Tile tile) {
        audioSlot = tile.index;
        updateAllAudioAndChrome();
        List<MobileCatalog.Channel> cycle = tile.channel == null
                ? allChannels
                : MobileCatalog.swipeCycle(allChannels, tile.channel);
        if (cycle.isEmpty()) cycle = allChannels;
        final List<MobileCatalog.Channel> choices = cycle;
        CharSequence[] names = new CharSequence[choices.size()];
        for (int i = 0; i < choices.size(); i++) {
            MobileCatalog.Channel c = choices.get(i);
            names[i] = "[" + c.country + "] " + c.name;
        }
        new AlertDialog.Builder(this)
                .setTitle("Escolher canal para Quadro " + (tile.index + 1))
                .setItems(names, (d, which) -> {
                    tile.channel = choices.get(which);
                    if (!sessionStarted) {
                        resumeLive();
                    } else {
                        tile.tune(choices.get(which));
                    }
                    saveSession();
                    updateHudTitle();
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    private void cycleFormatMode() {
        formatMode = (formatMode + 1) % 3;
        String label = formatMode == FORMAT_FIT ? "Ajustar"
                : formatMode == FORMAT_FILL ? "Preencher" : "Esticar";
        btnFormat.setText(label);
        hudFormat.setText(label);
        for (Tile t : tiles) {
            if (t != null) t.surface.requestLayout();
        }
        Toast.makeText(this, "Formato: " + label, Toast.LENGTH_SHORT).show();
        saveSession();
    }

    private void setMosaicMode(int newMode) {
        mode = newMode;
        expandedSlot = -1;
        if (audioSlot >= mode) audioSlot = 0;
        for (int i = 0; i < 4; i++) {
            if (i < mode) {
                if (sessionStarted && tiles[i].player == null
                        && tiles[i].engine == null
                        && tiles[i].emergencyPage == null
                        && tiles[i].webView == null
                        && tiles[i].channel != null) {
                    tiles[i].tune(tiles[i].channel);
                }
            } else {
                tiles[i].release();
            }
        }
        applyOrientationLayout();
        updateModeButtons();
        updateAllAudioAndChrome();
        saveSession();
    }

    private void detachAllTileFrames() {
        for (Tile t : tiles) {
            if (t != null) {
                ViewGroup p = (ViewGroup) t.frame.getParent();
                if (p != null) p.removeView(t.frame);
                t.frame.setVisibility(View.GONE);
            }
        }
        mosaicRoot.removeAllViews();
    }

    /**
     * Beta25: com o L em pe na tela, as quadras empilham numa
     * coluna so, cada uma 16:9 exata na largura recolhida de
     * 70% — a grade deitada (2x2, 1 grande + 2) dentro da
     * coluna estreita e alta do L em pe era a quadra enorme
     * preta com video em faixa das fotos de 2027-01-01. Fora
     * do L em pe, a grade e a de sempre, igual a TV.
     */
    private boolean portraitAlertStackApplied;

    /** Reconstrói a grade igual ao Mosaico TV: 1 Tela, 2 Telas, 3 Telas (1 grande + 2) e 4 Telas (2x2). */
    private void rebuildMosaicLayout() {
        detachAllTileFrames();
        boolean landscape = isLandscape();
        if (portraitAlertStackApplied && !landscape) {
            mosaicRoot.setOrientation(LinearLayout.VERTICAL);
            int visible = MobileArgosMapper
                    .portraitVisibleTiles(mode, expandedSlot);
            for (int i = 0; i < visible; i++) {
                int slot = expandedSlot >= 0 ? expandedSlot : i;
                tiles[slot].frame.setVisibility(View.VISIBLE);
                mosaicRoot.addView(tiles[slot].frame,
                        new LinearLayout.LayoutParams(-1, 0, 1f));
            }
            return;
        }
        if (expandedSlot >= 0) {
            mosaicRoot.setOrientation(LinearLayout.VERTICAL);
            tiles[expandedSlot].frame.setVisibility(View.VISIBLE);
            mosaicRoot.addView(tiles[expandedSlot].frame, new LinearLayout.LayoutParams(-1, -1));
            return;
        }
        if (mode == 1) {
            mosaicRoot.setOrientation(LinearLayout.VERTICAL);
            tiles[0].frame.setVisibility(View.VISIBLE);
            mosaicRoot.addView(tiles[0].frame, new LinearLayout.LayoutParams(-1, -1));
        } else if (mode == 2) {
            mosaicRoot.setOrientation(landscape ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
            tiles[0].frame.setVisibility(View.VISIBLE);
            tiles[1].frame.setVisibility(View.VISIBLE);
            LinearLayout.LayoutParams lp = landscape
                    ? new LinearLayout.LayoutParams(0, -1, 1f)
                    : new LinearLayout.LayoutParams(-1, 0, 1f);
            mosaicRoot.addView(tiles[0].frame, lp);
            mosaicRoot.addView(tiles[1].frame, new LinearLayout.LayoutParams(lp));
        } else if (mode == 3) {
            // Estilo Mosaico TV de 3 telas: 1 grande principal + 2 secundárias!
            tiles[0].frame.setVisibility(View.VISIBLE);
            tiles[1].frame.setVisibility(View.VISIBLE);
            tiles[2].frame.setVisibility(View.VISIBLE);
            if (landscape) {
                mosaicRoot.setOrientation(LinearLayout.HORIZONTAL);
                mosaicRoot.addView(tiles[0].frame, new LinearLayout.LayoutParams(0, -1, 1.55f));
                LinearLayout rightCol = new LinearLayout(this);
                rightCol.setOrientation(LinearLayout.VERTICAL);
                rightCol.addView(tiles[1].frame, new LinearLayout.LayoutParams(-1, 0, 1f));
                rightCol.addView(tiles[2].frame, new LinearLayout.LayoutParams(-1, 0, 1f));
                mosaicRoot.addView(rightCol, new LinearLayout.LayoutParams(0, -1, 1f));
            } else {
                mosaicRoot.setOrientation(LinearLayout.VERTICAL);
                mosaicRoot.addView(tiles[0].frame, new LinearLayout.LayoutParams(-1, 0, 1.45f));
                LinearLayout bottomRow = new LinearLayout(this);
                bottomRow.setOrientation(LinearLayout.HORIZONTAL);
                bottomRow.addView(tiles[1].frame, new LinearLayout.LayoutParams(0, -1, 1f));
                bottomRow.addView(tiles[2].frame, new LinearLayout.LayoutParams(0, -1, 1f));
                mosaicRoot.addView(bottomRow, new LinearLayout.LayoutParams(-1, 0, 1f));
            }
        } else {
            // 4 telas: grade 2x2
            mosaicRoot.setOrientation(LinearLayout.VERTICAL);
            LinearLayout top = new LinearLayout(this);
            top.setOrientation(LinearLayout.HORIZONTAL);
            LinearLayout bottom = new LinearLayout(this);
            bottom.setOrientation(LinearLayout.HORIZONTAL);
            for (int i = 0; i < 4; i++) tiles[i].frame.setVisibility(View.VISIBLE);
            top.addView(tiles[0].frame, new LinearLayout.LayoutParams(0, -1, 1f));
            top.addView(tiles[1].frame, new LinearLayout.LayoutParams(0, -1, 1f));
            bottom.addView(tiles[2].frame, new LinearLayout.LayoutParams(0, -1, 1f));
            bottom.addView(tiles[3].frame, new LinearLayout.LayoutParams(0, -1, 1f));
            mosaicRoot.addView(top, new LinearLayout.LayoutParams(-1, 0, 1f));
            mosaicRoot.addView(bottom, new LinearLayout.LayoutParams(-1, 0, 1f));
        }
    }

    private boolean isSlotVisible(int index) {
        return tiles[index] != null && tiles[index].frame.getVisibility() == View.VISIBLE;
    }

    private boolean isLandscape() {
        return getResources().getConfiguration().orientation == Configuration.ORIENTATION_LANDSCAPE;
    }

    /**
     * Três colunas igual à TV (beta12). Em paisagem, Canais aberto
     * divide a tela em listas+canais (peso 2,55) e player ao vivo
     * (peso 2,05); fechado, o player volta à tela cheia. Em pé o
     * player fica em cima e listas/canais dividem a largura
     * embaixo, legíveis sem espremer.
     */
    private void applyOrientationLayout() {
        boolean landscape = isLandscape();
        View barContainer = (View) controlBar.getParent();
        ensureColumnOrder(landscape);
        if (landscape) {
            rootColumn.setOrientation(LinearLayout.HORIZONTAL);
            topHeader.setVisibility(View.GONE);
            barContainer.setVisibility(View.GONE);
            browserPane.setVisibility(
                    landscapeDrawerOpen ? View.VISIBLE : View.GONE);
            browserPane.setLayoutParams(new LinearLayout.LayoutParams(
                    0, -1, MobileChannelsLogic.LISTS_WEIGHT
                            + MobileChannelsLogic.CHANNELS_WEIGHT));
            playerColumn.setLayoutParams(landscapeDrawerOpen
                    ? new LinearLayout.LayoutParams(0, -1,
                            MobileChannelsLogic.PLAYER_WEIGHT)
                    : new LinearLayout.LayoutParams(-1, -1));
            if (argosOverlay != null) argosOverlay.bringToFront();
            hideSystemBars(true);
        } else {
            landscapeDrawerOpen = false;
            rootColumn.setOrientation(LinearLayout.VERTICAL);
            topHeader.setVisibility(View.VISIBLE);
            barContainer.setVisibility(View.VISIBLE);
            int stageH = mode == 1 ? dp(225) : mode == 2 ? dp(340) : dp(310);
            playerColumn.setLayoutParams(
                    new LinearLayout.LayoutParams(-1, stageH));
            browserPane.setLayoutParams(
                    new LinearLayout.LayoutParams(-1, 0, 1f));
            browserPane.setVisibility(View.VISIBLE);
            hideSystemBars(false);
            if (portraitChromeHiddenForAlert) {
                // Girar com o L na tela nao traz Canais de volta.
                portraitChromeHiddenForAlert = false;
                hidePortraitChromeForAlert();
            }
        }
        if (drawerClose != null) {
            drawerClose.setVisibility(
                    landscape ? View.VISIBLE : View.GONE);
        }
        if (playerInfo != null) {
            playerInfo.setVisibility(landscape && landscapeDrawerOpen
                    ? View.VISIBLE : View.GONE);
        }
        applyListsLayout();
        updateChannelsPills();
        updatePlayerInfo();
        rebuildMosaicLayout();
        updateAllAudioAndChrome();
        applyAlertStageLayout();
        if (homeVisible && homePane != null) rebuildHome();
    }

    /** Listas/canais antes do player deitado; player em cima em pé. */
    private void ensureColumnOrder(boolean landscape) {
        int browserIndex = rootColumn.indexOfChild(browserPane);
        int playerIndex = rootColumn.indexOfChild(playerColumn);
        if (browserIndex < 0 || playerIndex < 0) return;
        boolean browserFirst = browserIndex < playerIndex;
        if (landscape == browserFirst) return;
        rootColumn.removeView(browserPane);
        rootColumn.removeView(playerColumn);
        if (landscape) {
            rootColumn.addView(browserPane);
            rootColumn.addView(playerColumn);
        } else {
            rootColumn.addView(playerColumn);
            rootColumn.addView(browserPane);
        }
    }

    /** Recolher/mostrar listas, como o botão da TV. */
    private void toggleLists() {
        listsCollapsed = !listsCollapsed;
        applyListsLayout();
    }

    private void applyListsLayout() {
        if (listsColumn == null || channelsColumn == null) return;
        listsColumn.setVisibility(
                listsCollapsed ? View.GONE : View.VISIBLE);
        if (toggleListsButton != null) {
            toggleListsButton.setText(listsCollapsed
                    ? "Mostrar listas" : "Recolher listas");
        }
        if (isLandscape()) {
            listsColumn.setLayoutParams(new LinearLayout.LayoutParams(
                    0, -1, MobileChannelsLogic.LISTS_WEIGHT));
            LinearLayout.LayoutParams channelsLp =
                    new LinearLayout.LayoutParams(0, -1,
                            MobileChannelsLogic.CHANNELS_WEIGHT);
            if (!listsCollapsed) channelsLp.setMarginStart(dp(8));
            channelsColumn.setLayoutParams(channelsLp);
        } else {
            // Em pé: listas estreitas e legíveis, canais com o
            // resto da largura, sem espremer nome nenhum.
            listsColumn.setLayoutParams(new LinearLayout.LayoutParams(
                    dp(122), -1));
            LinearLayout.LayoutParams channelsLp =
                    new LinearLayout.LayoutParams(0, -1, 1f);
            if (!listsCollapsed) channelsLp.setMarginStart(dp(8));
            channelsColumn.setLayoutParams(channelsLp);
        }
    }

    private void updateChannelsPills() {
        boolean landscape = isLandscape();
        if (hudChannels != null) {
            hudChannels.setVisibility(
                    landscape ? View.VISIBLE : View.GONE);
            stylePill(hudChannels, landscapeDrawerOpen
                    && !MobileCatalog.COL_FAVORITES
                            .equals(selectedCollection));
        }
        if (hudFavorites != null) {
            hudFavorites.setVisibility(
                    landscape ? View.VISIBLE : View.GONE);
            stylePill(hudFavorites, landscapeDrawerOpen
                    && MobileCatalog.COL_FAVORITES
                            .equals(selectedCollection));
        }
    }

    /** Canal da quadra do áudio, o que o player da coluna mostra. */
    private MobileCatalog.Channel playingChannel() {
        Tile active = tiles[audioSlot];
        return active == null ? null : active.channel;
    }

    /** Nome, fonte e favorito do canal tocando, coluna do player. */
    private void updatePlayerInfo() {
        if (playerName == null) return;
        MobileCatalog.Channel playing = playingChannel();
        playerName.setText(playing == null
                ? "Escolha um canal" : playing.name);
        playerSource.setText(playing == null ? ""
                : MobileChannelsLogic.sourceLabel(playing)
                        + (mode > 1
                                ? "  ·  quadro " + (audioSlot + 1)
                                : ""));
        if (playerFavorite != null) {
            boolean fav = playing != null
                    && favoriteIds.contains(playing.id);
            playerFavorite.setText(fav ? "★ Favorito" : "☆ Favoritar");
            stylePill(playerFavorite, fav);
            playerFavorite.setVisibility(
                    playing == null ? View.GONE : View.VISIBLE);
        }
    }

    /**
     * Abre Canais reabrindo na lista do canal tocando, igual à TV;
     * botão Favoritos abre Favoritos e lista explícita (Ver todos
     * da home) abre nela. Tocar de novo no mesmo botão fecha.
     */
    private void openOrToggleDrawer(String collection) {
        if (!isLandscape()) return;
        boolean fromFavorites =
                MobileCatalog.COL_FAVORITES.equals(collection);
        if (landscapeDrawerOpen && (collection == null
                || collection.equals(selectedCollection))) {
            closeLandscapeDrawer();
            return;
        }
        MobileCatalog.Channel playing = playingChannel();
        selectList(MobileChannelsLogic.openList(
                collection != null && !fromFavorites
                        ? collection
                        : playing == null ? null : playing.collection,
                selectedCollection, listNames, fromFavorites));
        landscapeDrawerOpen = true;
        applyOrientationLayout();
        scrollToPlayingChannel();
        mainHandler.removeCallbacks(hideHudTask);
    }

    private void closeLandscapeDrawer() {
        if (!landscapeDrawerOpen) return;
        landscapeDrawerOpen = false;
        applyOrientationLayout();
        scheduleHudHide();
    }

    /** Linha do canal tocando visível ao abrir a lista dele. */
    private void scrollToPlayingChannel() {
        MobileCatalog.Channel playing = playingChannel();
        if (playing == null || channelsList == null) return;
        int index = MobileChannelsLogic.playingIndex(
                visibleChannels, playing.id);
        if (index >= 0) channelsList.setSelection(index);
    }

    private void saveSession() {
        SharedPreferences.Editor ed = getSharedPreferences(PREFS, MODE_PRIVATE).edit();
        ed.putInt(KEY_MODE, mode);
        ed.putInt(KEY_AUDIO_SLOT, audioSlot);
        ed.putInt(KEY_FORMAT, formatMode);
        for (int i = 0; i < 4; i++) {
            String cid = (tiles[i] != null && tiles[i].channel != null) ? tiles[i].channel.id : "";
            ed.putString(KEY_TILE_PREFIX + i, cid);
        }
        ed.apply();
    }

    private MobileCatalog.Channel findChannelById(String id) {
        if (id == null || id.isEmpty()) return null;
        String canonical = MobileCatalog.canonicalId(id);
        for (MobileCatalog.Channel c : allChannels) {
            if (canonical.equals(c.id) || id.equals(c.id)) return c;
        }
        return null;
    }

    private void restoreSession() {
        SharedPreferences sp = getSharedPreferences(PREFS, MODE_PRIVATE);
        int savedMode = sp.getInt(KEY_MODE, 1);
        if (savedMode == 1 || savedMode == 2 || savedMode == 3 || savedMode == 4) {
            mode = savedMode;
        }
        int savedAudio = sp.getInt(KEY_AUDIO_SLOT, 0);
        audioSlot = (savedAudio >= 0 && savedAudio < mode) ? savedAudio : 0;
        int savedFormat = sp.getInt(KEY_FORMAT, FORMAT_FIT);
        if (savedFormat >= 0 && savedFormat <= 2) {
            formatMode = savedFormat;
            String label = formatMode == FORMAT_FIT ? "Ajustar"
                    : formatMode == FORMAT_FILL ? "Preencher" : "Esticar";
            if (btnFormat != null) btnFormat.setText(label);
            if (hudFormat != null) hudFormat.setText(label);
        }
        for (int i = 0; i < 4; i++) {
            String savedId = sp.getString(KEY_TILE_PREFIX + i, "");
            MobileCatalog.Channel ch = findChannelById(savedId);
            if (ch == null && i < allChannels.size()) {
                ch = allChannels.get(i);
            }
            if (i < mode && sessionStarted) {
                tiles[i].tune(ch);
            } else {
                // Home na frente: guarda a sessão sem sintonizar;
                // o Retomar ao vivo sintoniza as quadras salvas.
                tiles[i].channel = ch;
            }
        }
    }

    private void applyAlertStageLayout() {
        if (mosaicRoot == null) return;
        boolean panelShowing = argosPanel != null
                && argosQueue.current() != null && isLandscape();
        if (panelShowing) {
            // Girar para deitado com o L na tela: a grade ja
            // voltou ao desenho deitado no applyOrientationLayout.
            portraitAlertStackApplied = false;
            applyArgosFraction(argosPanel.squeeze(), argosPanel.reveal());
            return;
        }
        if (argosOverlay == null) return;
        boolean landscape = isLandscape();
        argosOverlay.setLandscape(landscape);
        if (!argosOverlay.isShowing()) {
            if (portraitAlertStackApplied) {
                portraitAlertStackApplied = false;
                rebuildMosaicLayout();
                updateAllAudioAndChrome();
            }
            restorePortraitChrome();
            mosaicRoot.setLayoutParams(new FrameLayout.LayoutParams(-1, -1));
            if (youtubeHomePane != null) {
                youtubeHomePane.setLayoutParams(
                        new FrameLayout.LayoutParams(-1, -1));
            }
            return;
        }
        int w = screenRoot.getWidth();
        int h = screenRoot.getHeight();
        if (w <= 0 || h <= 0) return;
        if (landscape) {
            if (portraitAlertStackApplied) {
                portraitAlertStackApplied = false;
                rebuildMosaicLayout();
                updateAllAudioAndChrome();
            }
            int lw = MobileArgosMapper.stageVideoWidth(w);
            int lh = h - MobileArgosMapper.bandHeight(w, h, true,
                    argosOverlay.officialVirtualHeight(), dp(56), dp(54));
            mosaicRoot.setLayoutParams(new FrameLayout.LayoutParams(lw, lh, Gravity.TOP | Gravity.START));
        } else {
            // Beta24 (fotos Helber): em pe o palco parcial com
            // Canais embaixo fazia a tarja cair sobre Canais e o
            // inset do mapa flutuar cortado sobre a lista. Com o
            // L na tela, Canais/controles somem e o palco ocupa
            // a tela inteira acima da tarja, igual ao L deitado;
            // tudo volta ao fim do aviso.
            hidePortraitChromeForAlert();
            if (!portraitAlertStackApplied) {
                portraitAlertStackApplied = true;
                rebuildMosaicLayout();
                updateAllAudioAndChrome();
            }
            // Beta25 (fotos Helber 2027-01-01, quadras enormes
            // pretas com video em faixa): a grade recolhia so
            // na largura (70%) e herdava a altura inteira da
            // tela (altura -1), entao cada quadra ficava muito
            // mais alta que larga. Agora a grade empilhada tem
            // altura 16:9 exata por quadra, centrada na zona
            // acima da tarja; a coluna DETALHES ocupa a zona
            // inteira nos 30% da direita e a tarja inteira fica
            // embaixo dos dois, sem cair sobre Canais. O preto
            // que sobra e fundo OLED em volta da grade, nao
            // quadra gigante com faixa de video no meio.
            int[] stageLoc = new int[2];
            int[] rootLoc = new int[2];
            stageContainer.getLocationOnScreen(stageLoc);
            screenRoot.getLocationOnScreen(rootLoc);
            int stageW = stageContainer.getWidth() > 0
                    ? stageContainer.getWidth() : w;
            int stageH = stageContainer.getHeight() > 0
                    ? stageContainer.getHeight() : h;
            argosOverlay.setStageBounds(stageLoc[0] - rootLoc[0],
                    stageLoc[1] - rootLoc[1], stageW, stageH);
            int tarjaH = MobileArgosMapper.bandHeight(w, h, false,
                    argosOverlay.officialVirtualHeight(),
                    dp(56), dp(54));
            int zoneTop = Math.max(0, stageLoc[1] - rootLoc[1]);
            int zoneHeight = Math.max(1, Math.min(stageH,
                    h - tarjaH - zoneTop));
            int videoW = MobileArgosMapper
                    .portraitVideoWidth(stageW);
            int mosaicH = MobileArgosMapper.portraitMosaicHeight(
                    videoW,
                    MobileArgosMapper.portraitVisibleTiles(
                            mode, expandedSlot),
                    zoneHeight);
            FrameLayout.LayoutParams params =
                    new FrameLayout.LayoutParams(videoW, mosaicH,
                            Gravity.TOP | Gravity.START);
            params.topMargin = Math.max(0,
                    (zoneHeight - mosaicH) / 2);
            FrameLayout.LayoutParams current =
                    (FrameLayout.LayoutParams)
                            mosaicRoot.getLayoutParams();
            if (current == null || current.width != params.width
                    || current.height != params.height
                    || current.gravity != params.gravity
                    || current.topMargin != params.topMargin) {
                mosaicRoot.setLayoutParams(params);
            }
        }
    }

    private boolean portraitChromeHiddenForAlert;

    private void hidePortraitChromeForAlert() {
        if (portraitChromeHiddenForAlert || isLandscape()) return;
        portraitChromeHiddenForAlert = true;
        if (browserPane != null) browserPane.setVisibility(View.GONE);
        if (topHeader != null) topHeader.setVisibility(View.GONE);
        if (controlBar != null && controlBar.getParent() instanceof View) {
            ((View) controlBar.getParent()).setVisibility(View.GONE);
        }
        if (hudOverlay != null) hudOverlay.setVisibility(View.GONE);
        if (playerColumn != null) {
            playerColumn.setLayoutParams(
                    new LinearLayout.LayoutParams(-1, 0, 1f));
        }
    }

    private void restorePortraitChrome() {
        if (!portraitChromeHiddenForAlert) return;
        portraitChromeHiddenForAlert = false;
        if (!isLandscape()) applyOrientationLayout();
    }

    /** Reserva sem evento (teste sem rede): só a tarja própria. */
    private void showArgosAlert(MobileArgosOverlay.Alert alert) {
        if (argosOverlay == null) return;
        if (landscapeDrawerOpen) closeLandscapeDrawer();
        if (homeVisible) resumeLive();
        drainArgosEvents(MobileArgosProtocol.REASON_HIDDEN, false);
        argosReserveShowing = true;
        argosOverlay.show(alert, isLandscape());
        applyAlertStageLayout();
        armArgosTimer(ALERT_AUTO_DISMISS_MS);
    }

    /**
     * Enfileira na fila serial da TV (feed próprio, replay do
     * sino, USGS): duplicata exata não entra, contexto atualiza
     * no lugar e o próximo só exibe no fim do tempo inteiro do
     * atual. Devolve true se entrou (exibindo ou esperando).
     */
    private boolean enqueueArgosEvent(MobileArgosEvent event, boolean replay,
                                      MobileArgosBridge.DoneListener done) {
        Map<String, Object> fields = MobileArgosProtocol.tvFields(event);
        if (replay) fields.put("replay", true);
        TvArgosBridge.TvEvent tv = TvArgosBridge.parse(fields);
        if (tv == null) return false;
        if (argosQueue.applyContextUpdate(tv) != null) return true;
        String offer = argosQueue.offer(tv,
                new ArgosPayload(event, replay, done));
        if ("DUPLICATE".equals(offer)) return false;
        if ("SHOW_NOW".equals(offer)) {
            displayArgosEntry(argosQueue.current());
        }
        return true;
    }

    private void armArgosTimer(long durationMs) {
        mainHandler.removeCallbacks(dismissAlertTask);
        argosRemainingMs = -1L;
        argosDeadlineUptimeMs = SystemClock.uptimeMillis() + durationMs;
        mainHandler.postDelayed(dismissAlertTask, durationMs);
    }

    /** Alerta da reserva em pé com a lateral da TV (sem repetir a tarja). */
    private MobileArgosOverlay.Alert portraitAlert(
            MobileArgosEvent event, TvArgosBridge.TvEvent tv) {
        MobileArgosOverlay.Alert base =
                MobileArgosMapper.toOverlayAlert(event);
        String detail = TvArgosBridge.detailText(tv);
        if (detail.isEmpty()) detail = base.detail;
        String meta = base.meta;
        return new MobileArgosOverlay.Alert(base.severity, base.source,
                tv.title(), detail, meta, base.accentColor);
    }

    private void displayArgosEntry(
            TvArgosBridge.SerialQueue.Entry<ArgosPayload> entry) {
        displayArgosEntry(entry, -1L);
    }

    /**
     * Exibe o atual da fila serial igual à TV: deitado, o painel
     * em L da TV inteiro (vídeo recolhido, lateral DETALHES,
     * tarja pronta do core, mapa/inset e Alberta teste da
     * lateral); em pé, a adaptação 70/30 com a mesma tarja
     * oficial inteira e a mesma lateral. O tempo inteiro conta
     * do primeiro quadro de verdade em primeiro plano, que é
     * também o ack de exibindo (narração casada do Argos):
     * latência de chegada/fila não come tempo de tela e aviso
     * invisível nunca ganha ack.
     */
    private void displayArgosEntry(
            TvArgosBridge.SerialQueue.Entry<ArgosPayload> entry,
            long remainingOverrideMs) {
        if (entry == null) return;
        if (!argosForeground && !TvYouTubeBridge.cobaltForeground()) {
            drainArgosEvents(MobileArgosProtocol.REASON_HIDDEN, false);
            return;
        }
        ArgosPayload payload = entry.payload();
        MobileArgosEvent event = payload.event;
        TvArgosBridge.TvEvent tv = entry.event();
        // Aviso do Argos nunca fica só com som atrás da home nem
        // espremido na coluna do player: fecha Canais, retoma a
        // sessão e o L aparece sobre o vídeo em tela cheia.
        if (landscapeDrawerOpen) closeLandscapeDrawer();
        if (homeVisible) resumeLive();
        lastArgosEvent = event;
        saveArgosSeen();
        currentArgosEvent = event;
        currentArgosDone = payload.done;
        argosReserveShowing = false;
        argosDisplayDurationMs = remainingOverrideMs >= 0
                ? remainingOverrideMs : tv.durationMs();
        stopArgosRenderers();
        final boolean landscape = isLandscape();
        if (landscape) {
            if (argosPanel == null) {
                argosPanel = TvArgosBridge.createPanel(this);
                argosPanel.view().setFocusable(false);
                argosPanel.view().setClickable(false);
                screenRoot.addView(argosPanel.view(),
                        new FrameLayout.LayoutParams(-1, -1));
                TvYouTubeBridge.registerL(argosPanel.view(),
                        screenRoot);
            }
            TvYouTubeBridge.attachLIfCobalt(argosPanel.view());
            argosPanel.setVideoLoad(mode);
            argosPanel.setEvent(tv);
            TvArgosBridge.Frame pending =
                    argosPendingFrames.remove(event.id);
            if (pending != null) {
                argosPanel.setRadarFrame(event.id, pending);
            }
            List<TvArgosBridge.Frame> sequence =
                    argosPendingSequences.remove(event.id);
            if (sequence != null) {
                argosPanel.setMapSequence(event.id, sequence);
            }
            argosPanel.view().bringToFront();
            applyArgosFraction(1f, 1f); animateArgos(1f, 1f);
        } else {
            TvArgosBridge.Presentation presentation = null;
            try {
                // Em pé a lateral é a coluna 30%: só a previsão
                // liga a lateral hora a hora do core (sem repetir
                // na central); nas demais rotas o inset oficial
                // entra no tamanho dele acima da tarja.
                presentation = TvArgosBridge.createPresentation(
                        this, tv, "FORECAST".equals(tv.route()));
            } catch (RuntimeException failure) {
                presentation = null;
            }
            argosPresentation = presentation;
            View official = presentation == null ? null : presentation.view();
            if (official != null) {
                official.setFocusable(false);
                official.setClickable(false);
                presentation.setReveal(presentation.animated() ? 0f : 1f);
            }
            argosOverlay.show(portraitAlert(event, tv), false, official,
                    presentation == null ? 0f
                            : presentation.totalVirtualHeight());
            TvYouTubeBridge.attachLIfCobalt(argosOverlay);
            argosOverlay.bringToFront();
            applyAlertStageLayout();
            TvArgosBridge.Frame pending =
                    argosPendingFrames.remove(event.id);
            if (pending != null) {
                if (presentation == null
                        || !presentation.setRadarFrame(pending)) {
                    pending.recycle();
                }
            }
            List<TvArgosBridge.Frame> sequence =
                    argosPendingSequences.remove(event.id);
            if (sequence != null) {
                if (presentation == null
                        || !presentation.setMapSequence(sequence)) {
                    for (TvArgosBridge.Frame frame : sequence) {
                        frame.recycle();
                    }
                }
            }
        }
        // Start/ack/relógio no primeiro quadro (post + OnPreDraw
        // + watchdog de 1,5 s, quem chegar primeiro, uma vez só),
        // com o gate de primeiro plano da TV em todos eles.
        final TvArgosBridge.Panel panel = argosPanel;
        final TvArgosBridge.Presentation presentation = argosPresentation;
        boolean[] started = {false};
        Runnable startOnce = () -> {
            if (started[0]) return;
            String action = TvArgosBridge.startAction(argosForeground,
                    argosQueue.current() == entry,
                    landscape ? argosPanel == panel
                            : argosPresentation == presentation);
            if ("IGNORE".equals(action)) return;
            started[0] = true;
            if ("DRAIN_HIDDEN".equals(action)) {
                drainArgosEvents(MobileArgosProtocol.REASON_HIDDEN, false);
                return;
            }
            if (landscape && panel != null) {
                panel.startTarjaPresentation();
            } else if (presentation != null) {
                startArgosReveal(presentation);
            }
            if (!argosShowingSent) {
                argosShowingSent = true;
                // Payload lido na hora: reenvio exato antes do
                // primeiro quadro troca o remetente na entrada e
                // o ack de exibindo vai ao mais novo, como na TV.
                ArgosPayload currentPayload = entry.payload();
                if (currentPayload != null
                        && currentPayload.done != null) {
                    currentPayload.done.onShowing(event.id);
                }
            }
            if (argosDisplayDurationMs <= 0) {
                finishArgosAlert(MobileArgosProtocol.REASON_FINISHED);
            } else {
                armArgosTimer(argosDisplayDurationMs);
            }
        };
        View anchor = landscape && panel != null
                ? panel.view() : argosOverlay;
        anchor.getViewTreeObserver().addOnPreDrawListener(
                new android.view.ViewTreeObserver.OnPreDrawListener() {
                    @Override public boolean onPreDraw() {
                        if (anchor.getViewTreeObserver().isAlive()) {
                            anchor.getViewTreeObserver()
                                    .removeOnPreDrawListener(this);
                        }
                        startOnce.run();
                        return true;
                    }
                });
        anchor.post(startOnce);
        mainHandler.postDelayed(startOnce, 1_500L);
    }

    /** Recolhe o vídeo pelo grau do L, como a MainActivity da TV. */
    private void applyArgosFraction(float squeeze, float reveal) { if (argosPanel != null) { squeeze = 1f; reveal = 1f; }
        if (argosPanel == null || screenRoot == null) return;
        argosPanel.setVideoLoad(mode);
        argosPanel.setSqueeze(squeeze);
        argosPanel.setReveal(reveal);
        // Beta24, igual a TV beta223 (Helber: no Cobalt o L
        // entrava mas a tela nao encolhia e a imagem ficava
        // cortada): o conteudo do Cobalt recolhe pelo mesmo
        // grau que recolhe a grade aqui, no retangulo
        // topo-esquerdo, e restaura no grau zero. Sem Cobalt
        // na frente, a ponte so guarda o grau.
        TvYouTubeBridge.applyCobaltDegree(squeeze, reveal);
        int width = screenRoot.getWidth();
        int height = screenRoot.getHeight(); if (width <= 0 || height <= 0) { final float s = squeeze; final float r = reveal; screenRoot.post(() -> applyArgosFraction(s, r)); return; }
        float fraction = TvArgosBridge.videoFraction(
                width, height, Math.max(squeeze, reveal));
        int gridWidth = Math.round(width * fraction);
        int gridHeight = Math.round(height * fraction);
        mosaicRoot.setLayoutParams(new FrameLayout.LayoutParams(
                gridWidth, gridHeight, Gravity.TOP | Gravity.START));
        if (youtubeHomeOpen && youtubeHomePane != null) {
            youtubeHomePane.setLayoutParams(new FrameLayout.LayoutParams(
                    gridWidth, gridHeight, Gravity.TOP | Gravity.START));
        }
        argosPanel.view().bringToFront();
    }

    private void animateArgos(float squeezeTarget, float revealTarget) {
        if (argosPanel == null) return;
        if (argosAnimator != null) argosAnimator.cancel();
        float squeezeFrom = argosPanel.squeeze();
        float revealFrom = argosPanel.reveal();
        if (squeezeFrom == squeezeTarget && revealFrom == revealTarget) {
            applyArgosFraction(squeezeTarget, revealTarget);
            if (argosQueue.current() == null
                    && squeezeTarget == 0f && revealTarget == 0f) {
                removeArgosPanel();
            }
            return;
        }
        argosAnimator = ValueAnimator.ofFloat(0f, 1f);
        argosAnimator.setDuration(600);
        argosAnimator.addUpdateListener(animation -> {
            float step = (Float) animation.getAnimatedValue();
            applyArgosFraction(
                    squeezeFrom + (squeezeTarget - squeezeFrom) * step,
                    revealFrom + (revealTarget - revealFrom) * step);
        });
        argosAnimator.addListener(new android.animation.AnimatorListenerAdapter() {
            @Override public void onAnimationEnd(android.animation.Animator animation) {
                if (argosQueue.current() == null
                        && squeezeTarget == 0f && revealTarget == 0f) {
                    removeArgosPanel();
                }
            }
        });
        argosAnimator.start();
    }

    private void removeArgosPanel() {
        if (argosAnimator != null) {
            argosAnimator.cancel();
            argosAnimator = null;
        }
        if (argosPanel != null) {
            argosPanel.stopTarja();
            screenRoot.removeView(argosPanel.view());
            argosPanel = null;
        }
        // Beta24, igual a TV beta223: painel removido sem
        // animacao de saida tambem restaura o conteudo do
        // Cobalt para a tela cheia, sem residuo recolhido.
        TvYouTubeBridge.restoreCobaltContent();
        mosaicRoot.setLayoutParams(new FrameLayout.LayoutParams(-1, -1));
        if (youtubeHomePane != null) {
            youtubeHomePane.setLayoutParams(
                    new FrameLayout.LayoutParams(-1, -1));
        }
    }

    private void startArgosReveal(TvArgosBridge.Presentation presentation) {
        presentation.start(SystemClock.uptimeMillis());
        long entranceMs = presentation.animated()
                ? presentation.entranceMs() : 0L;
        if (entranceMs <= 0L) {
            presentation.setReveal(1f);
            return;
        }
        argosRevealAnimator = ValueAnimator.ofFloat(0f, 1f);
        argosRevealAnimator.setDuration(entranceMs);
        argosRevealAnimator.addUpdateListener(animation -> {
            if (argosPresentation == presentation) {
                presentation.setReveal((Float) animation.getAnimatedValue());
            }
        });
        argosRevealAnimator.start();
    }

    /** Para os dois desenhos (painel da TV e reserva em pé). */
    private void stopArgosRenderers() {
        if (argosRevealAnimator != null) {
            argosRevealAnimator.cancel();
            argosRevealAnimator = null;
        }
        if (argosPresentation != null) {
            argosPresentation.stop();
            argosPresentation = null;
        }
        if (argosOverlay != null) argosOverlay.dismiss();
        if (argosPanel != null) {
            argosPanel.stopTarja();
            argosPanel.setEvent(null);
        }
    }

    /**
     * Frame de radar/mapa tardio, igual à TV: o do atual entra no
     * desenho dele; o de aviso enfileirado fica guardado
     * (last-good por eventId) e entra quando ele exibir; o de
     * evento desconhecido/encerrado recicla e some. Sem ack.
     */
    private void onArgosFrame(Map<String, Object> fields) {
        TvArgosBridge.Frame frame = TvArgosBridge.parseFrame(fields);
        if (frame == null) return;
        String eventId = frame.eventId;
        boolean current = currentArgosEvent != null
                && eventId != null && eventId.equals(currentArgosEvent.id);
        if (eventId == null || (!current && !argosQueue.contains(eventId))) {
            frame.recycle();
            return;
        }
        if (frame.isSequenceFrame()) {
            TvArgosBridge.SequenceAssembler assembler =
                    argosSequenceAssemblers.computeIfAbsent(eventId,
                            key -> new TvArgosBridge.SequenceAssembler());
            List<TvArgosBridge.Frame> complete = assembler.offer(frame);
            if (complete.isEmpty()) return;
            if (current && isLandscape() && argosPanel != null) {
                argosPanel.setMapSequence(eventId, complete);
                return;
            }
            if (current && argosPresentation != null
                    && argosPresentation.setMapSequence(complete)) {
                return;
            }
            if (current) {
                for (TvArgosBridge.Frame item : complete) item.recycle();
                return;
            }
            List<TvArgosBridge.Frame> previous =
                    argosPendingSequences.put(eventId, complete);
            if (previous != null) {
                for (TvArgosBridge.Frame item : previous) item.recycle();
            }
            return;
        }
        if (current && isLandscape() && argosPanel != null) {
            argosPanel.setRadarFrame(eventId, frame);
            return;
        }
        if (current && argosPresentation != null) {
            if (!argosPresentation.setRadarFrame(frame)) frame.recycle();
            return;
        }
        if (current) {
            frame.recycle();
            return;
        }
        TvArgosBridge.Frame previous = argosPendingFrames.get(eventId);
        if (previous != null && previous.atEpochMs >= frame.atEpochMs) {
            frame.recycle();
            return;
        }
        if (previous != null) previous.recycle();
        argosPendingFrames.put(eventId, frame);
    }

    private void discardPendingArgosFrame(String eventId) {
        TvArgosBridge.Frame pending = argosPendingFrames.remove(eventId);
        if (pending != null) pending.recycle();
        TvArgosBridge.SequenceAssembler assembler =
                argosSequenceAssemblers.remove(eventId);
        if (assembler != null) assembler.discardIncomplete();
        List<TvArgosBridge.Frame> sequence =
                argosPendingSequences.remove(eventId);
        if (sequence != null) {
            for (TvArgosBridge.Frame frame : sequence) frame.recycle();
        }
    }

    /**
     * Encerra o atual com ack do motivo e promove o próximo da
     * fila serial na hora (ack do que terminou antes do ack de
     * exibindo do próximo; o L não expande entre eventos). Fila
     * vazia: o painel da TV sai animado, a reserva em pé some.
     */
    private void finishArgosAlert(String reason) {
        mainHandler.removeCallbacks(dismissAlertTask);
        argosRemainingMs = -1L;
        if (argosReserveShowing) {
            argosReserveShowing = false;
            stopArgosRenderers();
            applyAlertStageLayout();
            return;
        }
        TvArgosBridge.SerialQueue.Entry<ArgosPayload> finished =
                argosQueue.current();
        if (finished == null) return;
        if (finished.payload().done != null) {
            finished.payload().done.onDone(
                    finished.eventId(), reason);
        }
        TvArgosBridge.SerialQueue.Entry<ArgosPayload> next =
                argosQueue.advance();
        if (!argosQueue.contains(finished.eventId())) {
            discardPendingArgosFrame(finished.eventId());
        }
        currentArgosEvent = null;
        currentArgosDone = null;
        argosShowingSent = false;
        if (next != null) {
            displayArgosEntry(next);
        } else if (argosPanel != null && isLandscape()) {
            argosPanel.beginTarjaExit();
            animateArgos(0f, 0f);
        } else {
            stopArgosRenderers();
            removeArgosPanel();
            applyAlertStageLayout();
        }
    }

    /**
     * Esvazia a fila serial inteira (BYE, sair de primeiro
     * plano): ack do motivo para o atual E para cada enfileirado,
     * na ordem — nenhum aviso aceito some sem ack.
     */
    private void drainArgosEvents(String reason, boolean animate) {
        mainHandler.removeCallbacks(dismissAlertTask);
        argosRemainingMs = -1L;
        argosReserveShowing = false;
        List<TvArgosBridge.SerialQueue.Entry<ArgosPayload>> drained =
                argosQueue.drainAll();
        for (TvArgosBridge.SerialQueue.Entry<ArgosPayload> entry : drained) {
            if (entry.payload().done != null) {
                entry.payload().done.onDone(entry.eventId(), reason);
            }
        }
        for (TvArgosBridge.Frame pending : argosPendingFrames.values()) {
            pending.recycle();
        }
        argosPendingFrames.clear();
        for (TvArgosBridge.SequenceAssembler assembler
                : argosSequenceAssemblers.values()) {
            assembler.discardIncomplete();
        }
        argosSequenceAssemblers.clear();
        for (List<TvArgosBridge.Frame> sequence
                : argosPendingSequences.values()) {
            for (TvArgosBridge.Frame frame : sequence) frame.recycle();
        }
        argosPendingSequences.clear();
        currentArgosEvent = null;
        currentArgosDone = null;
        argosShowingSent = false;
        if (animate && argosPanel != null && isLandscape()
                && !drained.isEmpty()) {
            argosPanel.beginTarjaExit();
            animateArgos(0f, 0f);
        } else {
            stopArgosRenderers();
            removeArgosPanel();
            if (argosOverlay != null) applyAlertStageLayout();
        }
    }

    private void saveArgosSeen() {
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putString(KEY_ARGOS_SEEN, argosDedupe.export()).apply();
    }

    private void startArgosFeed() {
        if (argosFeedRunning) return;
        argosFeedRunning = true;
        mainHandler.removeCallbacks(argosFeedTask);
        mainHandler.postDelayed(argosFeedTask, 3000L);
    }

    private void stopArgosFeed() {
        argosFeedRunning = false;
        mainHandler.removeCallbacks(argosFeedTask);
    }

    /**
     * Busca própria no feed oficial do Argos enquanto o app está na
     * frente. Com o app Argos do celular falando com a gente há pouco,
     * ele já é a fonte e a busca pula a rodada; o anti-repetição cobre
     * a corrida entre as duas.
     */
    private void pollArgosFeed() {
        if (!argosFeedRunning) return;
        mainHandler.postDelayed(argosFeedTask, ARGOS_FEED_INTERVAL_MS);
        long now = System.currentTimeMillis();
        if (MobileArgosBridge.argosAppActive(now, MobileArgosBridge.lastContactMs())) return;
        io.execute(() -> {
            String body = httpGet(MobileArgosFeed.URL, MobileArgosFeed.MAX_BYTES);
            if (body == null) return;
            List<MobileArgosEvent> events = MobileArgosFeed.parse(body, System.currentTimeMillis());
            if (events.isEmpty()) return;
            mainHandler.post(() -> {
                if (!argosFeedRunning) return;
                long at = System.currentTimeMillis();
                // Fila serial completa: todos os avisos novos entram,
                // do mais antigo para o mais novo, um de cada vez com
                // tempo cheio. Nada é marcado visto sem aparecer.
                for (int i = events.size() - 1; i >= 0; i--) {
                    MobileArgosEvent e = events.get(i);
                    if (argosDedupe.claim(e, at)) {
                        enqueueArgosEvent(e, false, null);
                    }
                }
            });
        });
    }

    private static String httpGet(String url, int maxBytes) {
        HttpURLConnection conn = null;
        try {
            conn = (HttpURLConnection) new URL(url).openConnection();
            conn.setConnectTimeout(8000);
            conn.setReadTimeout(12000);
            conn.setInstanceFollowRedirects(false);
            conn.setRequestProperty("Accept", "application/json");
            conn.setRequestProperty("User-Agent", "MosaicoMobile");
            if (conn.getResponseCode() != 200) return null;
            java.io.ByteArrayOutputStream bytes = new java.io.ByteArrayOutputStream();
            try (InputStream input = conn.getInputStream()) {
                byte[] buffer = new byte[8192];
                int read;
                while ((read = input.read(buffer)) != -1) {
                    if (bytes.size() + read > maxBytes) return null;
                    bytes.write(buffer, 0, read);
                }
            }
            return new String(bytes.toByteArray(), StandardCharsets.UTF_8);
        } catch (Exception e) {
            return null;
        } finally {
            if (conn != null) conn.disconnect();
        }
    }

    /**
     * 🔔: replay do último aviso do Argos (qualquer fonte), com a
     * tarja oficial em modo replay. Sem aviso ainda nesta sessão,
     * busca o último sismo M4,5+ do USGS como antes.
     */
    private void toggleLatestUsgsAlert() {
        // Igual à TV, nenhum toque dispensa o aviso em tela: o
        // sino com aviso mostrando não faz nada; sem aviso, ele
        // enfileira o replay na fila serial, na vez dele.
        if (argosQueue.current() != null || argosReserveShowing) {
            return;
        }
        if (lastArgosEvent != null) {
            enqueueArgosEvent(lastArgosEvent, true, null);
            return;
        }
        Toast.makeText(this, "Buscando último sismo USGS…", Toast.LENGTH_SHORT).show();
        io.execute(() -> {
            try {
                String body = httpGet(USGS_FEED, 2 * 1024 * 1024);
                JSONObject root = body == null ? null : new JSONObject(body);
                JSONArray features = root == null ? null : root.optJSONArray("features");
                if (features != null && features.length() > 0) {
                    MobileArgosEvent event = usgsEvent(features.getJSONObject(0));
                    if (event != null) {
                        lastUsgsId = event.id;
                        mainHandler.post(() -> enqueueArgosEvent(event, true, null));
                        return;
                    }
                }
            } catch (Exception ignored) {
            }
            mainHandler.post(() -> showArgosAlert(new MobileArgosOverlay.Alert(
                    "SEM AVISO", "ARGOS ORBIS · MOBILE",
                    "Nenhum aviso do Argos nesta sessão",
                    "Sem conexão com o feed sísmico agora. Os avisos do Argos aparecem sozinhos quando chegam.",
                    "Ele sai sozinho no tempo dele", MobileArgosMapper.ACCENT_AMBER)));
        });
    }

    /** Último sismo do feed USGS como aviso (replay manual do 🔔). */
    private static MobileArgosEvent usgsEvent(JSONObject f) throws org.json.JSONException {
        JSONObject props = f.getJSONObject("properties");
        JSONArray coords = f.getJSONObject("geometry").getJSONArray("coordinates");
        long time = props.optLong("time", 0L);
        double mag = props.optDouble("mag", Double.NaN);
        String place = props.optString("place", "").trim();
        if (time <= 0 || !Double.isFinite(mag)) return null;
        MobileArgosEvent.Builder b = new MobileArgosEvent.Builder();
        b.id = "usgs:" + f.optString("id", "");
        b.officialEventId = f.optString("id", "");
        b.kind = "earthquake";
        b.version = String.valueOf(props.optLong("updated", time));
        b.title = MobileArgosMapper.magnitudeLabel(mag) + (place.isEmpty() ? "" : " · " + place);
        b.detail = "Último sismo M4,5+ do USGS";
        b.state = "earthquake";
        b.issuedAtEpochMs = time;
        b.eventTimeEpochMs = time;
        b.magnitude = mag;
        if (coords.length() >= 3) b.depthKm = coords.optDouble(2, Double.NaN);
        if (coords.length() >= 2) {
            b.longitude = coords.optDouble(0, Double.NaN);
            b.latitude = coords.optDouble(1, Double.NaN);
        }
        b.source = "USGS";
        b.origin = MobileArgosEvent.ORIGIN_USGS;
        b.durationMs = ALERT_AUTO_DISMISS_MS;
        return b.build();
    }

    private void hideSystemBars(boolean hide) {
        int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE;
        if (hide) {
            flags |= View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                    | View.SYSTEM_UI_FLAG_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                    | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                    | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
        }
        getWindow().getDecorView().setSystemUiVisibility(flags);
    }

    private void toggleOrientation() {
        setRequestedOrientation(isLandscape()
                ? ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
                : ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE);
    }

    private void toggleGlobalMute() {
        globalMute = !globalMute;
        String icon = globalMute ? "🔇" : "🔊";
        btnMute.setText(icon);
        if (hudMute != null) hudMute.setText(icon);
        updateAllAudioAndChrome();
    }

    private void setHudVisible(boolean visible) {
        hudVisible = visible;
        hudOverlay.setVisibility(visible ? View.VISIBLE : View.GONE);
        mainHandler.removeCallbacks(hideHudTask);
        if (visible && !landscapeDrawerOpen) scheduleHudHide();
    }

    private void scheduleHudHide() {
        mainHandler.removeCallbacks(hideHudTask);
        if (!landscapeDrawerOpen) mainHandler.postDelayed(hideHudTask, HUD_TIMEOUT_MS);
    }

    private void updateAllAudioAndChrome() {
        for (Tile t : tiles) {
            if (t != null) {
                t.applyEngineCap();
                t.applyAudioVolume();
                t.refreshChrome();
            }
        }
        updateHudTitle();
    }

    private void updateHudTitle() {
        Tile active = tiles[audioSlot];
        String name = (active != null && active.channel != null)
                ? active.channel.name : "Mosaico Mobile";
        String prefix = mode > 1 ? ("Q" + (audioSlot + 1) + " · ") : "";
        hudTitle.setText(prefix + name + (globalMute ? " (Mudo)" : ""));
        updatePlayerInfo();
        if (adapter != null) adapter.notifyDataSetChanged();
    }

    private void updateModeButtons() {
        stylePill(btnMode1, mode == 1);
        stylePill(btnMode2, mode == 2);
        stylePill(btnMode3, mode == 3);
        stylePill(btnMode4, mode == 4);
        if (hudMode1 != null) {
            stylePill(hudMode1, mode == 1);
            stylePill(hudMode2, mode == 2);
            stylePill(hudMode3, mode == 3);
            stylePill(hudMode4, mode == 4);
        }
    }

    /** Coluna de listas na ordem da TV, com contagem honesta. */
    private void rebuildLists() {
        listNames.clear();
        listNames.addAll(MobileChannelsLogic.lists(allChannels));
        if (listsAdapter != null) listsAdapter.notifyDataSetChanged();
        if (listsList != null) {
            int index = listNames.indexOf(selectedCollection);
            if (index >= 0) listsList.setSelection(index);
        }
    }

    /**
     * Troca a lista da coluna de canais: título, busca limpa e
     * canais da lista, como selectCollection da TV. Mundo 2 e TV
     * Aberta só se encontram nos Favoritos.
     */
    private void selectList(String list) {
        selectedCollection = list;
        if (searchInput != null && searchInput.length() > 0) {
            searchQuery = "";
            searchInput.setText("");
        }
        rebuildLists();
        refreshFilteredChannels();
        updateChannelsPills();
    }

    private void refreshFilteredChannels() {
        visibleChannels.clear();
        visibleChannels.addAll(MobileCatalog.filter(allChannels, selectedCollection, favoriteIds, searchQuery));
        if (adapter != null) adapter.notifyDataSetChanged();
        if (listTitle != null) listTitle.setText(selectedCollection);
        if (listStatus != null) {
            listStatus.setText(MobileChannelsLogic.statusText(
                    selectedCollection, visibleChannels.size(),
                    MobileChannelsLogic.count(allChannels,
                            selectedCollection, favoriteIds),
                    searchQuery));
        }
    }

    /** Verifica a última release mosaico-mobile-v* no GitHub e baixa/instala o APK no celular. */
    private void checkForUpdates() {
        Toast.makeText(this, "Verificando atualizações…", Toast.LENGTH_SHORT).show();
        io.execute(() -> {
            try {
                HttpURLConnection conn = (HttpURLConnection) new URL(RELEASES_API).openConnection();
                conn.setRequestProperty("Accept", "application/vnd.github+json");
                conn.setRequestProperty("User-Agent", "MosaicoMobile/" + BuildConfig.VERSION_NAME);
                conn.setConnectTimeout(8000);
                conn.setReadTimeout(12000);
                StringBuilder sb = new StringBuilder();
                try (BufferedReader br = new BufferedReader(
                        new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = br.readLine()) != null) sb.append(line);
                }
                JSONArray releases = new JSONArray(sb.toString());
                String foundTag = null;
                String foundApkUrl = null;
                for (int i = 0; i < releases.length(); i++) {
                    JSONObject rel = releases.getJSONObject(i);
                    String tag = rel.optString("tag_name", "");
                    if (!tag.startsWith("mosaico-mobile-v")) continue;
                    JSONArray assets = rel.optJSONArray("assets");
                    if (assets == null) continue;
                    for (int j = 0; j < assets.length(); j++) {
                        JSONObject a = assets.getJSONObject(j);
                        if (a.optString("name", "").endsWith(".apk")) {
                            foundTag = tag;
                            foundApkUrl = a.optString("browser_download_url", "");
                            break;
                        }
                    }
                    if (foundApkUrl != null && !foundApkUrl.isEmpty()) break;
                }
                final String tag = foundTag;
                final String apkUrl = foundApkUrl;
                mainHandler.post(() -> {
                    if (tag == null || apkUrl == null) {
                        Toast.makeText(this, "Nenhuma atualização encontrada", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    // Beta25: comparacao por numero da beta, nao
                    // igualdade de tag — instalada mais nova que
                    // a publicada nao recebe oferta de voltar
                    // para tras, e a mesma versao nao rebaixa.
                    if (!MobileUpdateLogic.updateAvailable(tag,
                            BuildConfig.VERSION_NAME)) {
                        Toast.makeText(this, "Você já está na última versão (" + BuildConfig.VERSION_NAME + ")", Toast.LENGTH_SHORT).show();
                        return;
                    }
                    new AlertDialog.Builder(this)
                            .setTitle("Nova versão disponível")
                            .setMessage("Atualizar de " + BuildConfig.VERSION_NAME + " para " + tag.replace("mosaico-mobile-v", "") + "?")
                            .setPositiveButton("Baixar e instalar", (d, w) -> downloadAndInstallApk(apkUrl))
                            .setNegativeButton("Depois", null)
                            .show();
                });
            } catch (Exception e) {
                mainHandler.post(() -> Toast.makeText(this, "Erro ao verificar atualização", Toast.LENGTH_SHORT).show());
            }
        });
    }

    private void downloadAndInstallApk(String apkUrl) {
        Toast.makeText(this, "Baixando atualização…", Toast.LENGTH_SHORT).show();
        io.execute(() -> {
            try {
                File dir = new File(getCacheDir(), "updates");
                if (!dir.exists()) dir.mkdirs();
                File apkFile = new File(dir, "MosaicoMobile-update.apk");
                HttpURLConnection conn = (HttpURLConnection) new URL(apkUrl).openConnection();
                conn.setInstanceFollowRedirects(true);
                conn.setConnectTimeout(10000);
                conn.setReadTimeout(30000);
                try (InputStream in = conn.getInputStream();
                     FileOutputStream out = new FileOutputStream(apkFile)) {
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
                }
                Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".updates", apkFile);
                Intent install = new Intent(Intent.ACTION_VIEW);
                install.setDataAndType(uri, "application/vnd.android.package-archive");
                install.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
                mainHandler.post(() -> startActivity(install));
            } catch (Exception e) {
                mainHandler.post(() -> Toast.makeText(this, "Erro ao baixar APK", Toast.LENGTH_SHORT).show());
            }
        });
    }

    private void promptAddM3u() {
        EditText input = new EditText(this);
        input.setHint("https://.../lista.m3u8");
        input.setSingleLine(true);
        String saved = getSharedPreferences(PREFS, MODE_PRIVATE).getString(KEY_M3U_URL, "");
        input.setText(saved);
        new AlertDialog.Builder(this)
                .setTitle("Adicionar lista M3U / M3U8")
                .setView(input)
                .setPositiveButton("Carregar", (d, w) -> {
                    String url = input.getText().toString().trim();
                    if (!url.isEmpty()) loadCustomM3uAsync(url, true);
                })
                .setNegativeButton("Cancelar", null)
                .show();
    }

    /**
     * Catálogo completo igual ao da TV: cache do aparelho primeiro
     * (mesmo arquivo/formato da TV), depois o catálogo remoto
     * curado e a playlist mundial iptv-org das listas por país.
     * A reserva embutida só segura a tela até o catálogo chegar;
     * sem rede e sem cache, ela continua valendo.
     */
    private void loadTvCatalogAsync() {
        io.execute(() -> {
            List<TvCatalogBridge.Item> cached =
                    TvCatalogBridge.cachedItems(this);
            if (!cached.isEmpty()) {
                mainHandler.post(() -> applyTvCatalog(cached,
                        Collections.emptyList()));
            }
            List<TvCatalogBridge.Item> fresh = Collections.emptyList();
            try {
                fresh = TvCatalogBridge.refreshItems(this);
            } catch (Exception ignored) {
                // Sem rede: cache/reserva continuam, sem apagar lista.
            }
            List<TvCatalogBridge.Item> news =
                    !fresh.isEmpty() ? fresh : cached;
            List<TvCatalogBridge.Item> country =
                    loadCountryItems(news);
            if (!news.isEmpty() || !country.isEmpty()) {
                List<TvCatalogBridge.Item> applyNews = news;
                mainHandler.post(() -> applyTvCatalog(applyNews, country));
            }
        });
    }

    /** Playlist mundial iptv-org com cache de 6h no aparelho. */
    private List<TvCatalogBridge.Item> loadCountryItems(
            List<TvCatalogBridge.Item> news) {
        File cache = new File(getFilesDir(), "iptv-org-index.m3u");
        String playlist = "";
        try {
            if (cache.isFile() && cache.length() > 0
                    && cache.length() <= 16 * 1024 * 1024) {
                playlist = new String(readAll(cache), StandardCharsets.UTF_8);
            }
            boolean stale = !cache.isFile()
                    || System.currentTimeMillis() - cache.lastModified()
                            > 6L * 60 * 60 * 1000;
            if (stale) {
                String downloaded = fetchText(TvCatalogBridge.WORLD_URL,
                        null, 16 * 1024 * 1024);
                if (!downloaded.isEmpty()) {
                    playlist = downloaded;
                    try (FileOutputStream out = new FileOutputStream(cache)) {
                        out.write(playlist.getBytes(StandardCharsets.UTF_8));
                    }
                }
            }
        } catch (Exception ignored) {
            // Sem playlist mundial, as listas por país ficam com as
            // notícias do catálogo, como na TV sem a lista.
        }
        return TvCatalogBridge.countryItems(playlist, news);
    }

    private static byte[] readAll(File file) throws Exception {
        try (FileInputStream in = new FileInputStream(file);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
            return out.toByteArray();
        }
    }

    /** Troca a reserva pelo catálogo da TV, preservando quadras. */
    private void applyTvCatalog(List<TvCatalogBridge.Item> news,
                                List<TvCatalogBridge.Item> country) {
        if (news.isEmpty() && country.isEmpty()) return;
        List<MobileCatalog.Channel> custom = new ArrayList<>();
        for (MobileCatalog.Channel c : allChannels) {
            if (MobileCatalog.COL_CUSTOM.equals(c.collection)) custom.add(c);
        }
        // Quadras tocando: guarda o id para resintonizar no canal
        // equivalente do catálogo da TV (apelido dos ids antigos).
        String[] tileIds = new String[tiles.length];
        for (int i = 0; i < tiles.length; i++) {
            tileIds[i] = tiles[i] != null && tiles[i].channel != null
                    ? tiles[i].channel.id : "";
        }
        allChannels.clear();
        for (TvCatalogBridge.Item item : news) {
            allChannels.add(new MobileCatalog.Channel(item.id, item.name,
                    item.country, item.collection, item.url, item.logoUrl));
        }
        for (TvCatalogBridge.Item item : country) {
            allChannels.add(new MobileCatalog.Channel(item.id, item.name,
                    item.country, item.collection, item.url, item.logoUrl));
        }
        allChannels.addAll(custom);
        for (int i = 0; i < tiles.length; i++) {
            if (tiles[i] == null || tileIds[i].isEmpty()) continue;
            MobileCatalog.Channel ch = findChannelById(tileIds[i]);
            if (ch == null) continue;
            if (i < mode && sessionStarted) {
                if (tiles[i].channel == null
                        || !ch.id.equals(tiles[i].channel.id)
                        || !ch.url.equals(tiles[i].channel.url)) {
                    tiles[i].tune(ch);
                } else {
                    tiles[i].channel = ch;
                }
            } else {
                tiles[i].channel = ch;
            }
        }
        if (!MobileChannelsLogic.lists(allChannels)
                .contains(selectedCollection)) {
            MobileCatalog.Channel playing = playingChannel();
            selectedCollection = MobileChannelsLogic.openList(
                    playing == null ? null : playing.collection,
                    selectedCollection,
                    MobileChannelsLogic.lists(allChannels), false);
        }
        rebuildLists();
        refreshFilteredChannels();
        updateHudTitle();
        if (homeVisible) {
            rebuildHome();
            fetchHomeArtwork();
        }
    }

    /** Snapshot em cache, sem rede: rota que já toca não espera. */
    private String cachedSnapshot() {
        return liveSnapshotJson;
    }

    /**
     * Snapshot de lives verificadas, uma busca por minuto
     * compartilhada pelas quadras (beta17): sincronizada, quem
     * chega durante a busca espera o mesmo resultado em vez de
     * baixar de novo, e a falha também fica em cache por um
     * minuto — antes cada quadra refazia a busca que tinha
     * acabado de falhar, em fila, com as quatro em
     * "Carregando <canal>…" (foto da beta16).
     */
    private synchronized String liveSnapshot() {
        long now = System.currentTimeMillis();
        if (!MobileYouTubeLogic.snapshotFetchDue(
                now, liveSnapshotAttemptMs)) {
            return liveSnapshotJson;
        }
        return fetchLiveSnapshotLocked(now);
    }

    /**
     * Snapshot fresco forçado depois de live encerrada
     * (beta18): o cache de um minuto pode nomear a live
     * morta e a quadra repetiria a encerrada. É busca HTTP
     * ao snapshot compartilhado, não pergunta ao visitante;
     * o piso de 15 segundos junta quadras irmãs na mesma
     * busca sem voltar a esperar o minuto inteiro.
     */
    private synchronized String liveSnapshotFresh() {
        long now = System.currentTimeMillis();
        if (!MobileYouTubeLogic.snapshotForcedFetchDue(
                now, liveSnapshotAttemptMs)) {
            return liveSnapshotJson;
        }
        return fetchLiveSnapshotLocked(now);
    }

    private String fetchLiveSnapshotLocked(long now) {
        liveSnapshotAttemptMs = now;
        try {
            String json = fetchText(MobileYoutubeLive.SNAPSHOT_URL,
                    null, 512 * 1024);
            if (!json.isEmpty()) {
                liveSnapshotJson = json;
                liveSnapshotAtMs = now;
            }
        } catch (Exception ignored) {
            // Sem snapshot fresco, a rota nativa aprovada decide.
        }
        return liveSnapshotJson;
    }

    private static String fetchText(String url, String userAgent,
                                    int maxBytes) throws Exception {
        HttpURLConnection conn =
                (HttpURLConnection) new URL(url).openConnection();
        conn.setConnectTimeout(8000);
        conn.setReadTimeout(15000);
        if (userAgent != null) conn.setRequestProperty("User-Agent", userAgent);
        try {
            if (conn.getResponseCode() != 200) return "";
            try (InputStream in = conn.getInputStream();
                 ByteArrayOutputStream out = new ByteArrayOutputStream()) {
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) != -1) {
                    if (out.size() + n > maxBytes) return "";
                    out.write(buf, 0, n);
                }
                return new String(out.toByteArray(), StandardCharsets.UTF_8);
            }
        } finally {
            conn.disconnect();
        }
    }

    private void loadCustomM3uAsync(String url, boolean showToast) {
        io.execute(() -> {
            try {
                HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
                conn.setConnectTimeout(8000);
                conn.setReadTimeout(12000);
                StringBuilder sb = new StringBuilder();
                try (BufferedReader br = new BufferedReader(
                        new InputStreamReader(conn.getInputStream(), StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = br.readLine()) != null) sb.append(line).append('\n');
                }
                List<MobileCatalog.Channel> parsed = MobileCatalog.parseM3u(sb.toString(), "m3u");
                mainHandler.post(() -> {
                    allChannels.removeIf(c -> MobileCatalog.COL_CUSTOM.equals(c.collection));
                    allChannels.addAll(parsed);
                    getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString(KEY_M3U_URL, url).apply();
                    if (showToast) {
                        selectedCollection = MobileCatalog.COL_CUSTOM;
                        rebuildLists();
                        Toast.makeText(this, parsed.size() + " canais carregados", Toast.LENGTH_SHORT).show();
                    }
                    refreshFilteredChannels();
                    if (homeVisible) rebuildHome();
                });
            } catch (Exception e) {
                if (showToast) {
                    mainHandler.post(() -> Toast.makeText(this, "Erro ao carregar lista M3U", Toast.LENGTH_SHORT).show());
                }
            }
        });
    }

    private void loadPrefs() {
        SharedPreferences sp = getSharedPreferences(PREFS, MODE_PRIVATE);
        Set<String> saved = sp.getStringSet(KEY_FAVS, null);
        if (saved != null) {
            for (String id : saved) {
                favoriteIds.add(MobileCatalog.canonicalId(id));
            }
        }
    }

    private void toggleFavorite(String id) {
        if (!favoriteIds.remove(id)) favoriteIds.add(id);
        getSharedPreferences(PREFS, MODE_PRIVATE).edit()
                .putStringSet(KEY_FAVS, new HashSet<>(favoriteIds)).apply();
        rebuildLists();
        refreshFilteredChannels();
        updatePlayerInfo();
    }

    private TextView makePill(String text, boolean active, View.OnClickListener onClick) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextSize(12);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        tv.setPadding(dp(11), dp(6), dp(11), dp(6));
        stylePill(tv, active);
        tv.setOnClickListener(onClick);
        return tv;
    }

    private void stylePill(TextView tv, boolean active) {
        tv.setBackground(MobileDesign.pill(this, active));
        tv.setTextColor(active ? MobileDesign.ON_PEARL : MobileDesign.TEXT_PRIMARY);
    }

    private LinearLayout.LayoutParams marginStart(int px) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.setMarginStart(px);
        return lp;
    }

    private int dp(int v) { return MobileDesign.dp(this, v); }

    /** Coluna de listas: ícone vivo da TV, nome e contagem. */
    private final class ListsAdapter extends BaseAdapter {
        @Override public int getCount() { return listNames.size(); }
        @Override public String getItem(int pos) {
            return listNames.get(pos);
        }
        @Override public long getItemId(int pos) { return pos; }

        @Override public View getView(int pos, View convertView,
                                      ViewGroup parent) {
            String list = getItem(pos);
            boolean selected = list.equals(selectedCollection);
            LinearLayout row = new LinearLayout(
                    MobileMainActivity.this);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setMinimumHeight(dp(44));
            row.setPadding(dp(8), dp(5), dp(8), dp(5));
            if (selected) {
                row.setBackground(MobileDesign.pill(
                        MobileMainActivity.this, true));
            }
            row.addView(TvHomeBridge.listIcon(
                    MobileMainActivity.this, list, selected),
                    new LinearLayout.LayoutParams(dp(20), dp(20)));
            LinearLayout col = new LinearLayout(
                    MobileMainActivity.this);
            col.setOrientation(LinearLayout.VERTICAL);
            TextView label = new TextView(MobileMainActivity.this);
            label.setText(list);
            label.setTextSize(13);
            label.setTypeface(Typeface.create(
                    "sans-serif-medium", Typeface.BOLD));
            label.setSingleLine(true);
            label.setEllipsize(TextUtils.TruncateAt.END);
            label.setTextColor(selected
                    ? MobileDesign.ON_PEARL
                    : MobileDesign.TEXT_PRIMARY);
            col.addView(label);
            TextView count = new TextView(MobileMainActivity.this);
            int total = MobileChannelsLogic.count(
                    allChannels, list, favoriteIds);
            count.setText(total == 1 ? "1 canal" : total + " canais");
            count.setTextSize(10);
            count.setTextColor(selected
                    ? MobileDesign.ON_PEARL
                    : MobileDesign.TEXT_SECONDARY);
            col.addView(count);
            LinearLayout.LayoutParams colLp =
                    new LinearLayout.LayoutParams(0, -2, 1f);
            colLp.setMarginStart(dp(8));
            row.addView(col, colLp);
            row.setContentDescription(list + ", " + count.getText());
            row.setOnClickListener(v -> {
                selectList(list);
                scrollToPlayingChannel();
            });
            pressable(row);
            return row;
        }
    }

    private final class ChannelAdapter extends BaseAdapter {
        @Override public int getCount() { return visibleChannels.size(); }
        @Override public MobileCatalog.Channel getItem(int pos) { return visibleChannels.get(pos); }
        @Override public long getItemId(int pos) { return pos; }

        @Override public View getView(int pos, View convertView, ViewGroup parent) {
            MobileCatalog.Channel ch = getItem(pos);
            LinearLayout row;
            TextView title;
            TextView sub;
            TextView star;
            if (convertView == null) {
                row = new LinearLayout(MobileMainActivity.this);
                row.setOrientation(LinearLayout.HORIZONTAL);
                row.setGravity(Gravity.CENTER_VERTICAL);
                row.setPadding(dp(12), dp(10), dp(12), dp(10));
                row.setBackground(MobileDesign.glassCard(MobileMainActivity.this, 14));

                LinearLayout col = new LinearLayout(MobileMainActivity.this);
                col.setOrientation(LinearLayout.VERTICAL);
                title = new TextView(MobileMainActivity.this);
                title.setTextColor(MobileDesign.TEXT_PRIMARY);
                title.setTextSize(14);
                title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
                title.setSingleLine(true);
                title.setEllipsize(TextUtils.TruncateAt.END);
                sub = new TextView(MobileMainActivity.this);
                sub.setTextColor(MobileDesign.TEXT_SECONDARY);
                sub.setTextSize(11);
                sub.setSingleLine(true);
                col.addView(title);
                col.addView(sub);
                row.addView(col, new LinearLayout.LayoutParams(0, -2, 1f));

                star = new TextView(MobileMainActivity.this);
                star.setTextSize(18);
                star.setPadding(dp(10), dp(4), dp(4), dp(4));
                row.addView(star);
                row.setTag(new View[] { title, sub, star });
            } else {
                row = (LinearLayout) convertView;
                View[] h = (View[]) row.getTag();
                title = (TextView) h[0];
                sub = (TextView) h[1];
                star = (TextView) h[2];
            }
            boolean fav = favoriteIds.contains(ch.id);
            MobileCatalog.Channel playing = playingChannel();
            boolean isPlaying = playing != null
                    && ch.id.equals(playing.id);
            // Canal tocando aceso na lista dele, como na TV.
            row.setBackground(isPlaying
                    ? MobileDesign.pill(MobileMainActivity.this, true)
                    : MobileDesign.glassCard(
                            MobileMainActivity.this, 14));
            title.setText((isPlaying ? "▶ " : "") + ch.name);
            title.setTextColor(isPlaying
                    ? MobileDesign.ON_PEARL
                    : MobileDesign.TEXT_PRIMARY);
            sub.setText(ch.country + "  ·  " + ch.collection);
            sub.setTextColor(isPlaying
                    ? MobileDesign.ON_PEARL
                    : MobileDesign.TEXT_SECONDARY);
            star.setText(fav ? "★" : "☆");
            star.setTextColor(fav ? MobileDesign.LIVE_CORAL
                    : isPlaying ? MobileDesign.ON_PEARL
                    : MobileDesign.TEXT_SECONDARY);
            star.setOnClickListener(v -> toggleFavorite(ch.id));
            row.setOnClickListener(v -> {
                // Toque sintoniza na quadra do áudio e o player da
                // coluna mostra ao vivo; tocar de novo no canal que
                // já toca, deitado, assiste em tela cheia (TV).
                MobileCatalog.Channel current = playingChannel();
                if (MobileChannelsLogic.tapAction(ch.id,
                        current == null ? null : current.id,
                        landscapeDrawerOpen)
                        == MobileChannelsLogic.TapAction.WATCH_FULL) {
                    closeLandscapeDrawer();
                    return;
                }
                int target = isSlotVisible(audioSlot) ? audioSlot : 0;
                audioSlot = target;
                tiles[target].channel = ch;
                if (!sessionStarted) {
                    resumeLive();
                } else {
                    tiles[target].tune(ch);
                }
                saveSession();
                updateAllAudioAndChrome();
            });
            // Segurar o canal favorita/desfavorita, como as opções
            // de segurar OK na TV; a estrela faz o mesmo no toque.
            row.setOnLongClickListener(v -> {
                toggleFavorite(ch.id);
                Toast.makeText(MobileMainActivity.this,
                        favoriteIds.contains(ch.id)
                                ? "★ Favorito: " + ch.name
                                : "Removido dos favoritos: " + ch.name,
                        Toast.LENGTH_SHORT).show();
                return true;
            });
            return row;
        }
    }
}
