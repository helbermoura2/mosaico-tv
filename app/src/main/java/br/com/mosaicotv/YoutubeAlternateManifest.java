package br.com.mosaicotv;

import android.content.Context;
import android.util.Log;

import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;

import com.liskovsoft.sharedutils.prefs.GlobalPreferences;
import com.liskovsoft.youtubeapi.common.helpers.AppClient;
import com.liskovsoft.youtubeapi.videoinfo.V2.VideoInfoService;
import com.liskovsoft.youtubeapi.videoinfo.models.VideoInfo;

import java.util.ArrayList;
import java.util.List;

final class YoutubeAlternateManifest {
    private YoutubeAlternateManifest() {}

    static List<MediaItem> resolve(Context context, String videoId) {
        GlobalPreferences.instance(context);
        List<MediaItem> manifests = new ArrayList<>();
        // Try profiles that can return conventional live manifests independently of SABR.
        for (AppClient client : new AppClient[]{AppClient.IOS, AppClient.WEB_SAFARI}) {
            if (Thread.currentThread().isInterrupted()) break;
            try {
                VideoInfo info = VideoInfoService.instance().getVideoInfo(client, videoId, null);
                if (info == null || !info.isLive()) continue;
                add(manifests, info.getHlsManifestUrl(), MimeTypes.APPLICATION_M3U8);
                add(manifests, info.getDashManifestUrl(), MimeTypes.APPLICATION_MPD);
                if (!manifests.isEmpty()) break;
            } catch (RuntimeException | LinkageError error) {
                Log.w("MosaicoYouTube", "Consulta de manifesto falhou (" + client + "): "
                        + error.getClass().getSimpleName());
            }
        }
        return manifests;
    }

    private static void add(List<MediaItem> manifests, String url, String mimeType) {
        MediaItem media = YoutubeLivePlayback.manifest(url, mimeType);
        if (media != null) manifests.add(media);
    }
}
