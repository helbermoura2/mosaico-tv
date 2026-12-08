package br.com.mosaicotv;

import android.app.Activity;
import android.graphics.Color;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.TextView;

import com.google.android.exoplayer2.C;
import com.google.android.exoplayer2.ExoPlaybackException;
import com.google.android.exoplayer2.ExoPlayerFactory;
import com.google.android.exoplayer2.Format;
import com.google.android.exoplayer2.Player;
import com.google.android.exoplayer2.RendererCapabilities;
import com.google.android.exoplayer2.SimpleExoPlayer;
import com.google.android.exoplayer2.source.TrackGroup;
import com.google.android.exoplayer2.source.TrackGroupArray;
import com.google.android.exoplayer2.source.sabr.DefaultSabrChunkSource;
import com.google.android.exoplayer2.source.sabr.SabrMediaSource;
import com.google.android.exoplayer2.source.sabr.manifest.SabrManifest;
import com.google.android.exoplayer2.source.sabr.manifest.SabrManifestParser;
import com.google.android.exoplayer2.trackselection.DefaultTrackSelector;
import com.google.android.exoplayer2.trackselection.MappingTrackSelector.MappedTrackInfo;
import com.google.android.exoplayer2.trackselection.TrackSelectionArray;
import com.google.android.exoplayer2.upstream.DefaultHttpDataSourceFactory;
import com.google.android.exoplayer2.video.VideoListener;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemFormatInfo;
import com.liskovsoft.sharedutils.prefs.GlobalPreferences;
import com.liskovsoft.smartyoutubetv2.common.exoplayer.other.SabrLiveHeadFetcher;
import com.liskovsoft.youtubeapi.innertube.InnertubeService;
import com.liskovsoft.youtubeapi.common.helpers.AppClient;
import com.liskovsoft.youtubeapi.service.YouTubeMediaItemService;
import com.liskovsoft.youtubeapi.service.data.YouTubeMediaItemFormatInfo;
import com.liskovsoft.youtubeapi.videoinfo.V2.VideoInfoService;
import com.liskovsoft.youtubeapi.service.internal.MediaServiceData;

import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

final class YoutubeSabrPlayback {
    private static final int FULL_HD = 1080;
    private static final ExecutorService resolver = Executors.newSingleThreadExecutor();

    private final FrameLayout root;
    private final Activity activity;
    private final MainActivity.VideoSurface video;
    private final TextView status;
    private final Consumer<String> onFailure;
    private final Runnable timeout;
    private final DefaultTrackSelector selector = new DefaultTrackSelector();
    private SimpleExoPlayer player;
    private androidx.media3.exoplayer.ExoPlayer manifestPlayer;
    private LivePlayback manifestPlayback;
    private YoutubeLivePlayback fullscreenManifestPlayback;
    private boolean closed;
    private boolean failed;
    private String resolvedVideoId;
    private boolean sabrInitFailed;
    private YouTubeTilePlayer tilePlayer;
    private boolean audible;
    private java.util.concurrent.Future<?> resolution;
    private boolean trackSelected;
    private boolean rendered;
    private int frameRate;
    private java.util.function.BooleanSupplier fullscreenManifestFallback;
    private java.util.function.BooleanSupplier directStreamFallback;

    YoutubeSabrPlayback(Activity activity, FrameLayout root, String videoId, Consumer<String> onFailure) {
        this.activity = activity;
        this.root = root;
        this.onFailure = onFailure;
        TvPanels panels = new TvPanels(activity);
        video = new MainActivity.VideoSurface(activity);
        video.setKeepScreenOn(true);
        video.setFocusable(true);
        root.addView(video, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        status = panels.text("Buscando a live em Full HD pelo motor SABR…", 16, Color.WHITE, true);
        status.setPadding(panels.dp(14), panels.dp(8), panels.dp(14), panels.dp(8));
        status.setBackground(panels.glass(0xE6202020, 0xE6090909, 10, 0));
        FrameLayout.LayoutParams corner = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.END);
        corner.setMargins(0, panels.dp(18), panels.dp(18), 0);
        root.addView(status, corner);
        video.requestFocus();
        video.setOnClickListener(view -> {
            if (player != null && rendered) player.setPlayWhenReady(!player.getPlayWhenReady());
        });

        timeout = () -> fail("O motor SABR não recebeu vídeo em Full HD a tempo.");
        audible = true;
        resolve(activity, videoId);
    }

    YoutubeSabrPlayback(Activity activity, MainActivity.VideoSurface video, TextView status,
                        String address, boolean audible) {
        this.activity = activity;
        root = null;
        this.video = video;
        this.status = status;
        this.audible = audible;
        onFailure = status::setText;
        timeout = () -> fail("Tempo esgotado · OK para tentar novamente");
        status.setText("Buscando live do YouTube…");
        resolve(activity, address);
    }

    private static String sabrFailureMessage(Throwable failure) {
        StringBuilder message = new StringBuilder("Falha ao preparar a live no SABR (");
        message.append(failure.getClass().getSimpleName());
        Throwable cause = failure.getCause();
        if (cause != null) {
            message.append(" <- ").append(cause.getClass().getSimpleName())
                    .append(": ").append(cause.getMessage());
        }
        message.append(").");
        return message.toString();
    }

    private void resolve(Activity activity, String address) {
        status.postDelayed(timeout, 35_000);
        android.content.Context context = activity.getApplicationContext();
        resolution = resolver.submit(() -> {
            try {
                String videoId = YoutubeLiveAddress.resolve(address);
                resolvedVideoId = videoId;
                try {
                    GlobalPreferences.instance(context);
                    MediaServiceData.instance().setSabrLiveEnabled(true);
                    SabrLiveHeadFetcher.install();
                } catch (Throwable initFailure) {
                    sabrInitFailed = true;
                    android.util.Log.w("MosaicoSabr", "Falha ao inicializar o SABR", initFailure);
                    String message = sabrFailureMessage(initFailure);
                    activity.runOnUiThread(() -> fail(message));
                    return;
                }
                MediaItemFormatInfo info = null;
                if (videoId != null) {
                    info = root == null ? YouTubeMediaItemService.instance().getFormatInfo(videoId)
                            : resolveFormats(videoId);
                }
                MediaItemFormatInfo available = info;
                androidx.media3.common.MediaItem generated = root != null ? generateDash(info) : null;
                SabrManifest manifest = info != null && (root != null || info.isLive()) && hasSabrSource(info)
                        ? new SabrManifestParser().parse(info) : null;
                activity.runOnUiThread(() -> {
                    try {
                    if (closed || failed) return;
                    if (videoId == null || (root == null && available != null && !available.isLive())) fail("Canal fora do ar");
                    else if (manifest != null) {
                        if (root != null) {
                            fullscreenManifestFallback = () -> startManifest(activity, available, generated);
                        }
                        prepare(activity, manifest);
                    }
                    else if (available != null && startManifest(activity, available, generated)) return;
                    else fail("Live sem fluxo compatível disponível");
                    } catch (Throwable failure) {
                        // Um erro aqui antes fechava o aplicativo; mostra o
                        // motivo na tela para poder diagnosticar.
                        android.util.Log.w("MosaicoSabr", "Falha ao preparar a live", failure);
                        fail(sabrFailureMessage(failure));
                    }
                });
            } catch (Throwable failure) {
                android.util.Log.w("MosaicoSabr", "Falha ao resolver live", failure);
                String message = sabrFailureMessage(failure);
                activity.runOnUiThread(() -> fail(message));
            }
        });
    }

    private static boolean hasSabrSource(MediaItemFormatInfo info) {
        String configuration = info.getVideoPlaybackUstreamerConfig();
        return info.containsSabrFormats()
                && configuration != null && !configuration.isEmpty()
                && YoutubeLivePlayback.manifest(info.getServerAbrStreamingUrl(),
                        androidx.media3.common.MimeTypes.APPLICATION_MPD) != null;
    }

    private static MediaItemFormatInfo resolveFormats(String videoId) {
        // The general SmartTube resolver can abort on a profile before it reaches WEB.
        // Query the library's separate WEB implementation first for full-screen SABR.
        MediaItemFormatInfo fallback = null;
        for (int route = 0; route < 3 && !Thread.currentThread().isInterrupted(); route++) {
            try {
                MediaItemFormatInfo info;
                if (route == 0) {
                    info = InnertubeService.createFormatInfo(videoId);
                } else if (route == 1) {
                    info = YouTubeMediaItemFormatInfo.from(
                            VideoInfoService.instance().getVideoInfo(AppClient.TV_SAMSUNG, videoId, null));
                } else {
                    info = YouTubeMediaItemService.instance().getFormatInfo(videoId);
                }
                if (info == null || info.isUnplayable() || !videoId.equals(info.getVideoId())) continue;
                if (hasSabrSource(info)) return info;
                if (fallback == null || (!fallback.isLive() && info.isLive())
                        || (info.isLive() && (info.containsHlsUrl() || info.containsDashUrl()
                                || YoutubeGeneratedDash.hasFullHdTracks(info)))) {
                    fallback = info;
                }
            } catch (RuntimeException | LinkageError error) {
                android.util.Log.w("MosaicoSabr", "Consulta alternativa " + (route + 1)
                        + " falhou: " + error.getClass().getSimpleName());
            }
        }
        return fallback;
    }

    private static androidx.media3.common.MediaItem generateDash(MediaItemFormatInfo info) {
        if (info == null) return null;
        try {
            return YoutubeGeneratedDash.create(info);
        } catch (java.io.IOException | RuntimeException error) {
            android.util.Log.w("MosaicoSabr", "Não foi possível montar DASH: " + error.getClass().getSimpleName());
            return null;
        }
    }

    @androidx.annotation.OptIn(markerClass = androidx.media3.common.util.UnstableApi.class)
    private boolean startManifest(Activity activity, MediaItemFormatInfo info,
                                  androidx.media3.common.MediaItem generated) {
        List<androidx.media3.common.MediaItem> sources = new java.util.ArrayList<>(3);
        androidx.media3.common.MediaItem dash = YoutubeLivePlayback.manifest(
                info.getDashManifestUrl(), androidx.media3.common.MimeTypes.APPLICATION_MPD);
        if (dash != null) sources.add(dash);
        androidx.media3.common.MediaItem hls = YoutubeLivePlayback.manifest(
                info.getHlsManifestUrl(), androidx.media3.common.MimeTypes.APPLICATION_M3U8);
        if (hls != null) sources.add(hls);
        if (generated != null) sources.add(generated);
        if (sources.isEmpty()) return false;
        status.removeCallbacks(timeout);
        if (root != null) {
            video.setVisibility(android.view.View.INVISIBLE);
            status.setVisibility(android.view.View.INVISIBLE);
            fullscreenManifestPlayback = new YoutubeLivePlayback(activity, root, sources, this::fail);
            return true;
        }
        androidx.media3.common.MediaItem media = hls != null ? hls : dash;
        manifestPlayer = MainActivity.createChannelPlayer(activity);
        manifestPlayer.setVideoSurfaceView(video);
        setAudible(audible);
        manifestPlayback = new LivePlayback(manifestPlayer, media, status::setText, video::setVideoSize);
        manifestPlayback.start();
        return true;
    }

    private void prepare(Activity activity, SabrManifest manifest) {
        try {
            DefaultHttpDataSourceFactory data = new DefaultHttpDataSourceFactory("MosaicoTV");
            SabrMediaSource source = new SabrMediaSource.Factory(
                    new DefaultSabrChunkSource.Factory(data), null).createMediaSource(manifest);
            player = ExoPlayerFactory.newSimpleInstance(activity, selector);
            player.setVideoSurfaceView(video);
            setAudible(audible);
            player.addVideoListener(new VideoListener() {
                @Override public void onVideoSizeChanged(int width, int height, int rotation, float ratio) {
                    video.setVideoSize(new androidx.media3.common.VideoSize(width, height, ratio));
                }

                @Override public void onRenderedFirstFrame() {
                    if (player == null || closed) return;
                    Format format = player.getVideoFormat();
                    if (!trackSelected || format == null || format.height < FULL_HD) return;
                    rendered = true;
                    status.removeCallbacks(timeout);
                    if (root == null) {
                        status.setText("");
                        return;
                    }
                    status.setText(String.format(Locale.ROOT, "SABR · %dp%s", format.height,
                            frameRate > 0 ? " · " + frameRate + " fps" : ""));
                }
            });
            player.addListener(new Player.EventListener() {
                @Override public void onTracksChanged(TrackGroupArray groups, TrackSelectionArray selections) {
                    selectVideo();
                }

                @Override public void onPlayerError(ExoPlaybackException error) {
                    android.util.Log.w("MosaicoSabr", "Falha na reprodução", error);
                    video.post(() -> fail("O motor SABR não conseguiu reproduzir esta live."));
                }
            });
            player.prepare(source);
        } catch (RuntimeException | LinkageError error) {
            android.util.Log.w("MosaicoSabr", "Falha ao iniciar o player", error);
            fail("O motor SABR não pôde iniciar neste aparelho.");
        }
    }

    private void selectVideo() {
        MappedTrackInfo mapping = selector.getCurrentMappedTrackInfo();
        if (closed || trackSelected || mapping == null) return;
        for (int renderer = 0; renderer < mapping.getRendererCount(); renderer++) {
            if (mapping.getRendererType(renderer) != C.TRACK_TYPE_VIDEO) continue;
            TrackGroupArray groups = mapping.getTrackGroups(renderer);
            int bestGroup = -1;
            int bestTrack = -1;
            Format best = null;
            for (int group = 0; group < groups.length; group++) {
                TrackGroup tracks = groups.get(group);
                for (int track = 0; track < tracks.length; track++) {
                    Format format = tracks.getFormat(track);
                    if (format.height < FULL_HD || mapping.getTrackSupport(renderer, group, track)
                            != RendererCapabilities.FORMAT_HANDLED) continue;
                    if (best == null || format.height > best.height
                            || (format.height == best.height && format.frameRate > best.frameRate)) {
                        best = format;
                        bestGroup = group;
                        bestTrack = track;
                    }
                }
            }
            if (best == null) continue;
            trackSelected = true;
            frameRate = Math.max(0, Math.round(best.frameRate));
            selector.setParameters(selector.buildUponParameters().setSelectionOverride(renderer, groups,
                    new DefaultTrackSelector.SelectionOverride(bestGroup, bestTrack)));
            player.setPlayWhenReady(true);
            return;
        }
        video.post(() -> fail("O fluxo SABR não ofereceu uma faixa compatível em 1080p ou mais."));
    }

    private void fail(String reason) {
        if (closed || failed) return;
        java.util.function.BooleanSupplier fallback = fullscreenManifestFallback;
        fullscreenManifestFallback = null;
        if (player != null) {
            SimpleExoPlayer previous = player;
            player = null;
            previous.release();
        }
        if (fallback != null && fallback.getAsBoolean()) return;
        if (sabrInitFailed && tilePlayer == null && resolvedVideoId != null
                && resolvedVideoId.matches("[A-Za-z0-9_-]{11}")) {
            android.view.ViewGroup parent = root != null ? root
                    : (video.getParent() instanceof android.view.ViewGroup
                            ? (android.view.ViewGroup) video.getParent() : contentParent());
            if (parent != null) {
                try {
                    tilePlayer = new YouTubeTilePlayer(parent, resolvedVideoId, status::setText,
                            new YouTubeTilePlayer.Listener() {
                                @Override public boolean onLiveEnded() { return false; }
                                @Override public boolean onEmbedBlocked() { return false; }
                            });
                    tilePlayer.setAudible(audible);
                    failed = true;
                    status.removeCallbacks(timeout);
                    if (resolution != null) resolution.cancel(true);
                    tilePlayer.start();
                    return;
                } catch (Throwable iframeFailure) {
                    if (tilePlayer != null) {
                        try { tilePlayer.close(); } catch (Throwable ignored) { }
                        tilePlayer = null;
                    }
                    if (tryDirectStreamFallback()) return;
                    failed = true;
                    status.removeCallbacks(timeout);
                    if (resolution != null) resolution.cancel(true);
                    onFailure.accept("IFrame indisponível (",
                            + iframeFailure.getClass().getSimpleName()
                            + ": " + iframeFailure.getMessage() + ").");
                    return;
                }
            }
            if (tryDirectStreamFallback()) return;
        }
        failed = true;
        status.removeCallbacks(timeout);
        if (resolution != null) resolution.cancel(true);
        onFailure.accept(reason);
    }

    private android.view.ViewGroup contentParent() {
        if (activity == null) return null;
        android.view.View content = activity.findViewById(android.R.id.content);
        return content instanceof android.view.ViewGroup
                ? (android.view.ViewGroup) content : null;
    }

    void setDirectStreamFallback(java.util.function.BooleanSupplier directStreamFallback) {
        this.directStreamFallback = directStreamFallback;
    }

    private boolean tryDirectStreamFallback() {
        java.util.function.BooleanSupplier directFallback = directStreamFallback;
        directStreamFallback = null;
        if (directFallback == null) return false;
        boolean handled;
        try {
            handled = directFallback.getAsBoolean();
        } catch (Throwable failure) {
            android.util.Log.w("MosaicoSabr", "Falha no fallback de stream direto", failure);
            return false;
        }
        if (!handled) return false;
        failed = true;
        status.removeCallbacks(timeout);
        if (resolution != null) resolution.cancel(true);
        return true;
    }

    boolean failed() {
        return failed || (manifestPlayback != null && manifestPlayback.failed());
    }

    void setAudible(boolean audible) {
        this.audible = audible;
        if (player != null) player.setVolume(audible ? 1f : 0f);
        if (manifestPlayer != null) manifestPlayer.setVolume(audible ? 1f : 0f);
        if (tilePlayer != null) tilePlayer.setAudible(audible);
    }

    void close() {
        if (closed) return;
        closed = true;
        status.removeCallbacks(timeout);
        if (resolution != null) resolution.cancel(true);
        if (player != null) player.release();
        if (tilePlayer != null) tilePlayer.close();
        if (manifestPlayback != null) manifestPlayback.close();
        if (fullscreenManifestPlayback != null) fullscreenManifestPlayback.close();
        if (root != null) {
            root.removeView(video);
            root.removeView(status);
        }
    }
}
