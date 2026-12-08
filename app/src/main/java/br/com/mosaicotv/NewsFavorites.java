package br.com.mosaicotv;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;

/**
 * Stable identities for native news favorites. Does not modify the existing
 * "favorites" preference used by imported IPTV playlists.
 */
final class NewsFavorites {
    private static final String PREFS = "mosaico";
    private static final String KEY = "news_favorite_ids_v1";

    static List<String> load(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        List<String> result = new ArrayList<>();
        HashSet<String> seen = new HashSet<>();
        try {
            JSONArray stored = new JSONArray(prefs.getString(KEY, "[]"));
            for (int i = 0; i < stored.length() && i < 2000; i++) {
                String id = stored.optString(i, "");
                if (valid(id) && seen.add(id)) result.add(id);
            }
        } catch (JSONException ignored) {
            // Keep existing IPTV favorites untouched even if this separate key is invalid.
        }
        return result;
    }

    static void set(Context context, String id, boolean favorite) {
        if (!valid(id)) throw new IllegalArgumentException("Invalid channel identity");
        List<String> ids = load(context);
        ids.remove(id);
        if (favorite) ids.add(id);
        persist(context, ids);
    }

    static void move(Context context, String id, int destination) {
        List<String> ids = load(context);
        int from = ids.indexOf(id);
        if (from < 0 || destination < 0 || destination >= ids.size()) return;
        ids.add(destination, ids.remove(from));
        persist(context, ids);
    }

    /** Reorders the stored news favorites to match their relative order inside
     * the unified list (ids there are prefixed with "news:"). Entries are only
     * reordered, never added or removed. Same key and format as before. */
    static void reorder(Context context, List<String> unifiedOrder) {
        List<String> stored = load(context);
        List<String> prefixed = new ArrayList<>();
        for (String id : stored) prefixed.add("news:" + id);
        List<String> reordered = UnifiedFavoriteOrder.reorderByUnified(unifiedOrder, prefixed);
        List<String> next = new ArrayList<>();
        for (String id : reordered) next.add(id.substring("news:".length()));
        if (!next.equals(stored)) persist(context, next);
    }

    /** Stored news favorite ids that are no longer in the catalog. The ids are
     * reported, never deleted: a channel that left the catalog keeps its
     * favorite until the user explicitly removes it. Empty when the catalog is
     * empty, because an unloaded catalog cannot tell an orphan from a channel
     * that simply has not been fetched yet. */
    static List<String> orphanIds(Context context, List<NewsCatalog.Entry> catalog) {
        if (catalog == null || catalog.isEmpty()) return new ArrayList<>();
        List<String> available = new ArrayList<>();
        for (NewsCatalog.Entry entry : catalog) available.add(entry.id);
        return UnifiedFavoriteOrder.orphans(load(context), available);
    }

    private static void persist(Context context, List<String> ids) {
        JSONArray saved = new JSONArray();
        for (String item : ids) saved.put(item);
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                .putString(KEY, saved.toString()).apply();
    }

    static boolean contains(Context context, String id) {
        return load(context).contains(id);
    }

    static List<NewsCatalog.Entry> resolve(Context context, List<NewsCatalog.Entry> catalog) {
        List<String> ids = load(context);
        List<NewsCatalog.Entry> resolved = new ArrayList<>();
        for (String id : ids) {
            for (NewsCatalog.Entry channel : catalog) {
                if (channel.id.equals(id)) {
                    resolved.add(channel);
                    break;
                }
            }
        }
        return Collections.unmodifiableList(resolved);
    }

    private static boolean valid(String id) {
        return id != null && id.length() > 0 && id.length() <= 160
                && id.matches("[A-Z]{2}:[A-Za-z0-9À-ÿ .+_-]{1,120}");
    }
}
