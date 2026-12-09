package br.com.mosaicotv;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

/** Strict client-side contract for server-reviewed official YouTube lives. */
final class NewsLiveSnapshot {
    static final class Live {
        final String channelId;
        final String videoId;
        Live(String channelId, String videoId) {
            this.channelId = channelId;
            this.videoId = videoId;
        }
    }

    static Map<String, Live> parse(String json, long nowEpochSeconds) throws JSONException {
        JSONObject root = new JSONObject(json);
        if (root.getInt("schema_version") != 1) throw new JSONException("Unsupported live snapshot");
        long generated = epoch(root.getString("generated_at"));
        if (generated > nowEpochSeconds + 60 || nowEpochSeconds - generated > 3600)
            throw new JSONException("Expired live snapshot");
        JSONArray rows = root.getJSONArray("lives");
        if (rows.length() > 2000) throw new JSONException("Too many live entries");
        Map<String, Live> result = new HashMap<>();
        for (int i = 0; i < rows.length(); i++) {
            JSONObject row = rows.getJSONObject(i);
            String id = row.getString("id");
            String channel = row.getString("youtube_channel_id");
            String video = row.getString("video_id");
            if (!id.matches("[A-Z]{2}:[A-Za-z0-9À-ÿ .+_-]{1,120}")
                    || !channel.matches("UC[A-Za-z0-9_-]{22}")
                    || !video.matches("[A-Za-z0-9_-]{11}")
                    || result.containsKey(id))
                throw new JSONException("Invalid or duplicate live entry");
            long verified;
            try {
                verified = epoch(row.getString("verified_at"));
            } catch (JSONException e) {
                // One bad timestamp must not blank the whole list: drop
                // only this entry and keep the remaining verified lives,
                // exactly like an expired verification is skipped below.
                // (No android.util.Log here: unit tests run against the
                // android.jar stubs, where Log calls throw. The repository
                // logs the received body when the whole parse fails.)
                continue;
            }
            if (verified > nowEpochSeconds + 60 || nowEpochSeconds - verified > 3600)
                continue;
            result.put(id, new Live(channel, video));
        }
        return Collections.unmodifiableMap(result);
    }

    private static long epoch(String value) throws JSONException {
        try {
            return Instant.parse(value).getEpochSecond();
        } catch (DateTimeParseException e) {
            throw new JSONException("Invalid live timestamp");
        }
    }

    private NewsLiveSnapshot() {}
}
