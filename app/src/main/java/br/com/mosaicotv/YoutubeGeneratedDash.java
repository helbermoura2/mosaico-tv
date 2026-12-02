package br.com.mosaicotv;

import android.util.Base64;

import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;

import com.liskovsoft.mediaserviceinterfaces.data.MediaFormat;
import com.liskovsoft.mediaserviceinterfaces.data.MediaItemFormatInfo;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

@androidx.annotation.OptIn(markerClass = androidx.media3.common.util.UnstableApi.class)
final class YoutubeGeneratedDash {
    private static final int MAX_MPD_BYTES = 256 * 1024;

    private YoutubeGeneratedDash() {}

    static boolean hasFullHdTracks(MediaItemFormatInfo info) {
        if (!info.isLive() || !info.containsDashFormats() || info.getStartTimeMs() <= 0) return false;
        List<MediaFormat> formats = info.getAdaptiveFormats();
        if (formats == null) return false;
        boolean video = false;
        boolean audio = false;
        for (MediaFormat format : formats) {
            if (format == null) continue;
            String address = format.getUrl();
            if (address == null || address.isEmpty()) continue;
            if (YoutubeLivePlayback.manifest(address, MimeTypes.APPLICATION_MPD) == null) return false;
            video |= format.getHeight() >= 1080;
            audio |= format.getMimeType() != null && format.getMimeType().startsWith("audio/");
        }
        return video && audio;
    }

    static MediaItem create(MediaItemFormatInfo info) throws IOException {
        if (!hasFullHdTracks(info)) return null;
        long start = info.getStartTimeMs();
        // Media3 needs a wall-clock origin to open a dynamic DASH timeline.
        if (start < 1_262_304_000_000L || start >= System.currentTimeMillis()) return null;
        try (InputStream input = info.createMpdStream()) {
            if (input == null) return null;
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int count;
            while ((count = input.read(buffer)) != -1) {
                if (bytes.size() + count > MAX_MPD_BYTES) return null;
                bytes.write(buffer, 0, count);
            }
            String mpd = new String(bytes.toByteArray(), StandardCharsets.UTF_8);
            int root = mpd.indexOf("<MPD ");
            if (root < 0 || !mpd.contains("type=\"dynamic\"") || !mpd.contains("<SegmentTimeline")) return null;
            if (!mpd.contains("availabilityStartTime=")) {
                SimpleDateFormat iso = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.ROOT);
                iso.setTimeZone(TimeZone.getTimeZone("UTC"));
                mpd = mpd.substring(0, root + 4) + " availabilityStartTime=\"" + iso.format(new Date(start))
                        + "\" timeShiftBufferDepth=\"PT2H\"" + mpd.substring(root + 4);
            }
            String uri = "data:application/dash+xml;base64,"
                    + Base64.encodeToString(mpd.getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP);
            return new MediaItem.Builder().setUri(uri).setMimeType(MimeTypes.APPLICATION_MPD).build();
        }
    }
}
