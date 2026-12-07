package br.com.mosaicotv;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.Locale;

/**
 * Decides whether a fetched news payload may be parsed as JSON.
 *
 * raw.githubusercontent.com serves published *.json files as text/plain, so a
 * strict "content-type must contain json" check rejects every refresh. Accept
 * text/plain only when the body itself is a JSON object; anything else is
 * still rejected before it can reach the cache. The strict parsers remain the
 * real validation: a text/plain body that only looks like JSON is refused
 * again when it is parsed.
 */
final class NewsHttpContent {
    static boolean isJsonPayload(String contentType, String body) {
        if (contentType != null && contentType.toLowerCase(Locale.ROOT).contains("json")) return true;
        if (contentType == null || body == null) return false;
        String type = contentType.toLowerCase(Locale.ROOT).trim();
        if (!type.startsWith("text/plain")) return false;
        String trimmed = body.trim();
        if (!trimmed.startsWith("{") || !trimmed.endsWith("}")) return false;
        try {
            new JSONObject(trimmed);
            return true;
        } catch (JSONException ignored) {
            return false;
        }
    }

    private NewsHttpContent() {}
}
