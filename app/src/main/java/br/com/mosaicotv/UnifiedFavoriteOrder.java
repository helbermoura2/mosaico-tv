package br.com.mosaicotv;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

/** Unified ordering of IPTV and news favorites. The saved order is the
 * display order, and {@link #reorderByUnified} mirrors it into each
 * underlying collection, so a move in the unified list really reorders the
 * IPTV favorites and the news favorites instead of only how they are shown.
 * Nothing is ever deleted here: ids that no longer resolve are reported by
 * {@link #orphans} and kept until the user explicitly removes them. */
final class UnifiedFavoriteOrder {
    private static final String KEY = "unified_favorite_order_v1";

    /** Reorders one collection's ids to match their relative order inside the
     * unified list. Ids absent from the unified list keep their original
     * relative order at the end, so a cross-type move never drops or
     * duplicates an entry. Pure: unit-testable without Android. */
    static List<String> reorderByUnified(List<String> unified, List<String> own) {
        List<String> result = new ArrayList<>();
        HashSet<String> placed = new HashSet<>();
        for (String id : unified) {
            if (own.contains(id) && placed.add(id)) result.add(id);
        }
        for (String id : own) if (placed.add(id)) result.add(id);
        return result;
    }

    /** Stored favorite ids that no longer resolve against the ids currently
     * available (channel left the catalog or its list). The ids are reported,
     * never deleted here: the caller decides what to tell the user, and only
     * an explicit user action removes them. Pure: unit-testable. */
    static List<String> orphans(List<String> stored, List<String> available) {
        HashSet<String> valid = new HashSet<>(available);
        List<String> result = new ArrayList<>();
        for (String id : stored) if (!valid.contains(id)) result.add(id);
        return result;
    }

    static List<String> reconcile(Context context, List<String> available) {
        SharedPreferences prefs = context.getSharedPreferences("mosaico", Context.MODE_PRIVATE);
        HashSet<String> valid = new HashSet<>(available);
        HashSet<String> seen = new HashSet<>();
        List<String> result = new ArrayList<>();
        try {
            JSONArray saved = new JSONArray(prefs.getString(KEY, "[]"));
            for (int i = 0; i < saved.length() && i < 2000; i++) {
                String id = saved.optString(i, "");
                if (valid.contains(id) && seen.add(id)) result.add(id);
            }
        } catch (JSONException ignored) {
            // Malformed ordering never destroys either favorites collection.
        }
        for (String id : available) if (seen.add(id)) result.add(id);
        return result;
    }

    static void move(Context context, List<String> ordered, int from, int to) {
        if (from < 0 || to < 0 || from >= ordered.size() || to >= ordered.size()) return;
        List<String> copy = new ArrayList<>(ordered);
        copy.add(to, copy.remove(from));
        save(context, copy);
    }

    static void save(Context context, List<String> ordered) {
        JSONArray saved = new JSONArray();
        for (String id : ordered) saved.put(id);
        context.getSharedPreferences("mosaico", Context.MODE_PRIVATE)
                .edit().putString(KEY, saved.toString()).apply();
    }

    private UnifiedFavoriteOrder() {}
}
