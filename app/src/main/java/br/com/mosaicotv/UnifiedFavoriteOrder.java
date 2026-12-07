package br.com.mosaicotv;

import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONArray;
import org.json.JSONException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

/** Display ordering only; original IPTV and news favorites remain untouched. */
final class UnifiedFavoriteOrder {
    private static final String KEY = "unified_favorite_order_v1";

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
        JSONArray saved = new JSONArray();
        for (String id : copy) saved.put(id);
        context.getSharedPreferences("mosaico", Context.MODE_PRIVATE)
                .edit().putString(KEY, saved.toString()).apply();
    }

    private UnifiedFavoriteOrder() {}
}
