package br.com.mosaicotv;

import android.app.Activity;
import android.graphics.Color;
import android.net.Uri;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.VideoSize;
import androidx.media3.exoplayer.ExoPlayer;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.Locale;
import java.util.function.Consumer;

@androidx.annotation.OptIn(markerClass = androidx.media3.common.util.UnstableApi.class)
final class YoutubeLivePlayback {
    static final String FIND_MANIFEST = """
            (() => {
                const route = location.hash.slice(1) || location.pathname + location.search;
                const query = route.split('?')[1];
                const id = query && new URLSearchParams(query).get('v');
                if (!id || !/^[A-Za-z0-9_-]{11}$/.test(id)) return null;
                const player = document.getElementById('movie_player');
                const current = player?.getPlayerResponse?.();
                for (const response of [current, window.ytInitialPlayerResponse]) {
                    if (response?.videoDetails?.videoId !== id || !response.videoDetails.isLive) continue;
                    const streams = response.streamingData;
                    if (streams?.dashManifestUrl || streams?.hlsManifestUrl) {
                        return {dash: streams.dashManifestUrl, hls: streams.hlsManifestUrl};
                    }
                }
                return null;
            })()
            """;

    private final FrameLayout root;
    private final MainActivity.VideoSurface video;
    private final TextView status;
    private final ExoPlayer player;
    private final Runnable timeout;

    static MediaItem pickManifest(String json) {
        if (json == null) return null;
        try {
            JSONObject urls = new JSONObject(json);
            Uri manifest = trustedManifest(urls.optString("dash"));
            if (manifest != null) {
                return new MediaItem.Builder().setUri(manifest).setMimeType(MimeTypes.APPLICATION_MPD).build();
            }
            manifest = trustedManifest(urls.optString("hls"));
            if (manifest != null) {
                return new MediaItem.Builder().setUri(manifest).setMimeType(MimeTypes.APPLICATION_M3U8).build();
            }
        } catch (JSONException ignored) {
            // The live player did not expose a manifest in this session.
        }
        return null;
    }

    private static Uri trustedManifest(String value) {
        Uri uri = Uri.parse(value);
        String host = uri.getHost();
        if (!"https".equalsIgnoreCase(uri.getScheme()) || host == null || uri.getUserInfo() != null) return null;
        host = host.toLowerCase(Locale.ROOT);
        return host.equals("googlevideo.com") || host.endsWith(".googlevideo.com") ? uri : null;
    }

    YoutubeLivePlayback(Activity activity, FrameLayout root, MediaItem manifest, Consumer<String> onFailure) {
        this.root = root;
        TvPanels panels = new TvPanels(activity);
        video = new MainActivity.VideoSurface(activity);
        video.setKeepScreenOn(true);
        video.setFocusable(true);
        status = panels.text("Abrindo a live no player nativo…", 16, Color.WHITE, true);
        status.setPadding(panels.dp(14), panels.dp(8), panels.dp(14), panels.dp(8));
        status.setBackground(panels.glass(0xE6202020, 0xE6090909, 10, 0));
        root.addView(video, new FrameLayout.LayoutParams(-1, -1, Gravity.CENTER));
        FrameLayout.LayoutParams corner = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.END);
        corner.setMargins(0, panels.dp(18), panels.dp(18), 0);
        root.addView(status, corner);
        video.requestFocus();

        player = MainActivity.createChannelPlayer(activity);
        timeout = () -> onFailure.accept("O player nativo não recebeu vídeo a tempo.");
        player.setVideoSurfaceView(video);
        player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon()
                .setPreferredVideoMimeTypes(MimeTypes.VIDEO_H264, MimeTypes.VIDEO_VP9)
                .build());
        player.addListener(new Player.Listener() {
            @Override public void onVideoSizeChanged(VideoSize size) {
                if (size.height <= 0) return;
                status.removeCallbacks(timeout);
                video.setVideoSize(size);
                status.setText("Player nativo  ·  " + size.height + "p");
            }

            @Override public void onPlayerError(PlaybackException error) {
                onFailure.accept("O player nativo não abriu esta live (" + error.getErrorCodeName() + ").");
            }
        });
        video.setOnClickListener(view -> {
            if (player.getPlayWhenReady()) player.pause();
            else player.play();
        });
        status.postDelayed(timeout, 15_000);
        player.setMediaItem(manifest);
        player.prepare();
        player.play();
    }

    void close() {
        status.removeCallbacks(timeout);
        player.release();
        root.removeView(status);
        root.removeView(video);
    }
}
