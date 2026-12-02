package br.com.mosaicotv;

import android.app.Activity;
import android.graphics.Color;
import android.net.Uri;
import android.view.Gravity;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.media3.common.C;
import androidx.media3.common.Format;
import androidx.media3.common.MediaItem;
import androidx.media3.common.TrackSelectionOverride;
import androidx.media3.common.Tracks;
import androidx.media3.common.MimeTypes;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.VideoSize;
import androidx.media3.exoplayer.ExoPlayer;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

@androidx.annotation.OptIn(markerClass = androidx.media3.common.util.UnstableApi.class)
final class YoutubeLivePlayback {
    static final String FIND_MANIFEST = """
            (() => {
                const player = document.getElementById('movie_player') || document.querySelector('.html5-video-player');
                const route = location.hash.slice(1) || location.pathname + location.search;
                const query = route.includes('?') ? route.slice(route.indexOf('?') + 1) : '';
                const id = player?.getVideoData?.()?.video_id || new URLSearchParams(query).get('v');
                if (!id || !/^[A-Za-z0-9_-]{11}$/.test(id)) return null;
                const snapshots = [player?.getPlayerResponse?.(), window.ytInitialPlayerResponse,
                    window.ytplayer?.config?.args?.player_response];
                for (let response of snapshots) {
                    if (typeof response === 'string') {
                        try { response = JSON.parse(response); } catch { continue; }
                    }
                    const isLive = response?.videoDetails?.isLive === true
                        || response?.microformat?.playerMicroformatRenderer?.liveBroadcastDetails?.isLiveNow === true;
                    if (response?.videoDetails?.videoId !== id || !isLive) continue;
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

    private static final int FULL_HD = 1080;
    private final List<MediaItem> manifests;
    private final Consumer<String> onFailure;
    private int manifestIndex;
    private int maxAvailableHeight;
    private int maxSupportedHeight;
    private boolean selectedHdTracks;
    private boolean startedHdPlayback;
    private boolean nextAttemptPending;

    static List<MediaItem> findManifests(String json) {
        List<MediaItem> available = new ArrayList<>(2);
        if (json == null) return available;
        try {
            JSONObject urls = new JSONObject(json);
            addManifest(available, urls.optString("dash"), MimeTypes.APPLICATION_MPD);
            addManifest(available, urls.optString("hls"), MimeTypes.APPLICATION_M3U8);
        } catch (JSONException ignored) {
            // This session did not expose a live manifest.
        }
        return available;
    }

    private static void addManifest(List<MediaItem> destination, String value, String mimeType) {
        MediaItem media = manifest(value, mimeType);
        if (media != null) destination.add(media);
    }

    static MediaItem manifest(String value, String mimeType) {
        if (value == null) return null;
        Uri uri = Uri.parse(value);
        String host = uri.getHost();
        if (!"https".equalsIgnoreCase(uri.getScheme()) || host == null || uri.getUserInfo() != null) return null;
        host = host.toLowerCase(Locale.ROOT);
        if (!host.equals("googlevideo.com") && !host.endsWith(".googlevideo.com")) return null;
        return new MediaItem.Builder().setUri(uri).setMimeType(mimeType).build();
    }

    YoutubeLivePlayback(Activity activity, FrameLayout root, List<MediaItem> manifests, Consumer<String> onFailure) {
        this.root = root;
        this.manifests = manifests;
        this.onFailure = onFailure;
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
        timeout = () -> tryNextManifest("O player nativo não recebeu vídeo a tempo.");
        player.setVideoSurfaceView(video);
        player.addListener(new Player.Listener() {
            @Override public void onTracksChanged(Tracks tracks) {
                if (!tracks.isEmpty() && !nextAttemptPending) selectHdTracks(tracks);
            }

            @Override public void onVideoSizeChanged(VideoSize size) {
                if (size.height < FULL_HD || !selectedHdTracks || nextAttemptPending) return;
                status.removeCallbacks(timeout);
                video.setVideoSize(size);
                status.setText("Player nativo  ·  " + size.height + "p");
            }

            @Override public void onPlayerError(PlaybackException error) {
                tryNextManifest("O player nativo não abriu a live (" + error.getErrorCodeName() + ").");
            }
        });
        video.setOnClickListener(view -> {
            if (!startedHdPlayback || nextAttemptPending) return;
            if (player.getPlayWhenReady()) player.pause();
            else player.play();
        });
        openManifest();
    }

    private void openManifest() {
        nextAttemptPending = true;
        selectedHdTracks = false;
        startedHdPlayback = false;
        player.pause();
        player.setMediaItem(manifests.get(manifestIndex));
        player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon()
                .clearOverridesOfType(C.TRACK_TYPE_VIDEO).build());
        nextAttemptPending = false;
        status.postDelayed(timeout, 15_000);
        player.prepare();
    }

    private void selectHdTracks(Tracks tracks) {
        Tracks.Group bestGroup = null;
        int bestHeight = 0;
        boolean selectedBelowHd = false;
        boolean selectedAtLeastHd = false;
        for (Tracks.Group group : tracks.getGroups()) {
            if (group.getType() != C.TRACK_TYPE_VIDEO) continue;
            for (int track = 0; track < group.length; track++) {
                Format format = group.getTrackFormat(track);
                maxAvailableHeight = Math.max(maxAvailableHeight, format.height);
                if (group.isTrackSelected(track)) {
                    if (format.height >= FULL_HD) selectedAtLeastHd = true;
                    else selectedBelowHd = true;
                }
                if (!group.isTrackSupported(track)) continue;
                maxSupportedHeight = Math.max(maxSupportedHeight, format.height);
                if (format.height >= FULL_HD && format.height > bestHeight) {
                    bestGroup = group;
                    bestHeight = format.height;
                }
            }
        }
        if (bestGroup == null) {
            tryNextManifest("A live não ofereceu 1080p compatível com este aparelho.");
            return;
        }
        if (selectedHdTracks && selectedAtLeastHd && !selectedBelowHd) {
            if (!startedHdPlayback) {
                startedHdPlayback = true;
                player.play();
            }
            return;
        }
        if (selectedBelowHd) player.pause();
        List<Integer> hdTracks = new ArrayList<>();
        for (int track = 0; track < bestGroup.length; track++) {
            if (bestGroup.isTrackSupported(track) && bestGroup.getTrackFormat(track).height >= FULL_HD) {
                hdTracks.add(track);
            }
        }
        selectedHdTracks = true;
        player.setTrackSelectionParameters(player.getTrackSelectionParameters().buildUpon()
                .setOverrideForType(new TrackSelectionOverride(bestGroup.getMediaTrackGroup(), hdTracks))
                .build());
        if (selectedAtLeastHd && !selectedBelowHd && !startedHdPlayback) {
            startedHdPlayback = true;
            player.play();
        }
    }

    private void tryNextManifest(String reason) {
        if (nextAttemptPending) return;
        nextAttemptPending = true;
        status.removeCallbacks(timeout);
        status.post(() -> {
            if (!nextAttemptPending) return;
            if (++manifestIndex < manifests.size()) {
                status.setText("Verificando a outra transmissão da live…");
                openManifest();
            } else {
                String available = maxAvailableHeight > 0 ? " Maior resolução no fluxo: " + maxAvailableHeight + "p." : "";
                String supported = maxSupportedHeight > 0 && maxSupportedHeight < maxAvailableHeight
                        ? " Maior resolução compatível: " + maxSupportedHeight + "p." : "";
                onFailure.accept(reason + available + supported);
            }
        });
    }

    void close() {
        nextAttemptPending = false;
        status.removeCallbacks(timeout);
        player.release();
        root.removeView(status);
        root.removeView(video);
    }
}
