package br.com.mosaicotv.mobile;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Anti-repetição entre as duas fontes de aviso do Mosaico Mobile (app
 * Argos do celular e busca própria no feed). O mesmo sismo chega com
 * ids diferentes conforme o catálogo (USGS/EMSC/GEOFON/USP), então
 * casar só por id não basta — foi exatamente a classe de erro que
 * repetiria a tarja: o Argos manda "us7000abcd" e o feed traz
 * "EMSC:2026..." com o us7000abcd em aliases, ou nenhuma ponte de id
 * e só a mesma origem física.
 *
 * Mesmo evento quando:
 * <ul>
 *   <li>qualquer identidade bate (id, officialEventId ou aliases, sem
 *   diferenciar caixa); ou</li>
 *   <li>mesmo tipo, origens a no máximo {@link #MAX_TIME_DELTA_MS}, e
 *   epicentros a no máximo {@link #MAX_DISTANCE_KM} (sismo, magnitudes
 *   a no máximo {@link #MAX_MAGNITUDE_DELTA} quando as duas
 *   existem).</li>
 * </ul>
 * Memória limitada ({@link #MAX_ENTRIES}) e janela de 24 h;
 * exporta/importa JSON para sobreviver a reabrir o app sem repetir.
 */
final class MobileArgosDedupe {
    static final long MAX_TIME_DELTA_MS = 120_000L;
    static final double MAX_DISTANCE_KM = 150.0;
    static final double MAX_TSUNAMI_DISTANCE_KM = 400.0;
    static final double MAX_MAGNITUDE_DELTA = 0.6;
    static final long WINDOW_MS = 24L * 3_600_000L;
    static final int MAX_ENTRIES = 200;

    private static final class Entry {
        final Set<String> keys = new LinkedHashSet<>();
        String kind = "";
        long eventTime;
        double lat = Double.NaN;
        double lon = Double.NaN;
        double magnitude = Double.NaN;
        long seenAt;
    }

    private final List<Entry> entries = new ArrayList<>();

    /**
     * Registra o evento e devolve true se ele é novo (deve aparecer);
     * false se já foi exibido por qualquer fonte. Um duplicado ainda
     * acrescenta as identidades novas dele à entrada existente.
     */
    synchronized boolean claim(MobileArgosEvent event, long now) {
        if (event == null) return false;
        prune(now);
        Entry match = find(event);
        if (match != null) {
            match.keys.addAll(keysOf(event));
            return false;
        }
        Entry entry = new Entry();
        entry.keys.addAll(keysOf(event));
        entry.kind = event.kind;
        entry.eventTime = event.eventTimeEpochMs;
        if (event.located()) {
            entry.lat = event.latitude;
            entry.lon = event.longitude;
        }
        entry.magnitude = event.magnitude;
        entry.seenAt = now;
        entries.add(entry);
        while (entries.size() > MAX_ENTRIES) entries.remove(0);
        return true;
    }

    synchronized boolean seen(MobileArgosEvent event, long now) {
        prune(now);
        return event != null && find(event) != null;
    }

    synchronized int size() {
        return entries.size();
    }

    private Entry find(MobileArgosEvent event) {
        Set<String> keys = keysOf(event);
        for (Entry entry : entries) {
            for (String key : keys) {
                if (entry.keys.contains(key)) return entry;
            }
        }
        for (Entry entry : entries) {
            if (samePhysicalEvent(entry, event)) return entry;
        }
        return null;
    }

    private static boolean samePhysicalEvent(Entry entry, MobileArgosEvent event) {
        // Assinatura física é só de sismo/tsunami; chuva/tempo/resumo
        // casam só por identidade, nunca fundem dois avisos distintos.
        if (!event.isSeismic()) return false;
        if (!entry.kind.equals(event.kind)) return false;
        if (entry.eventTime <= 0 || event.eventTimeEpochMs <= 0) return false;
        if (Math.abs(entry.eventTime - event.eventTimeEpochMs) > MAX_TIME_DELTA_MS) return false;
        if (!Double.isFinite(entry.lat) || !event.located()) return false;
        double limit = event.isTsunami() ? MAX_TSUNAMI_DISTANCE_KM : MAX_DISTANCE_KM;
        if (distanceKm(entry.lat, entry.lon, event.latitude, event.longitude) > limit) return false;
        if (!event.isTsunami() && Double.isFinite(entry.magnitude)
                && Double.isFinite(event.magnitude)
                && Math.abs(entry.magnitude - event.magnitude) > MAX_MAGNITUDE_DELTA) {
            return false;
        }
        return true;
    }

    static Set<String> keysOf(MobileArgosEvent event) {
        Set<String> keys = new LinkedHashSet<>();
        addKey(keys, event.id);
        addKey(keys, event.officialEventId);
        for (String alias : event.aliases) addKey(keys, alias);
        return keys;
    }

    private static void addKey(Set<String> keys, String raw) {
        if (raw == null) return;
        String key = raw.trim().toLowerCase(Locale.ROOT);
        if (key.isEmpty()) return;
        keys.add(key);
        // "USGS:us7000abcd" e "us7000abcd" são o mesmo evento.
        int colon = key.indexOf(':');
        if (colon > 0 && colon < key.length() - 1) keys.add(key.substring(colon + 1));
    }

    static double distanceKm(double lat1, double lon1, double lat2, double lon2) {
        double r = 6371.0;
        double dLat = Math.toRadians(lat2 - lat1);
        double dLon = Math.toRadians(lon2 - lon1);
        double a = Math.sin(dLat / 2) * Math.sin(dLat / 2)
                + Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2))
                * Math.sin(dLon / 2) * Math.sin(dLon / 2);
        return 2 * r * Math.asin(Math.min(1.0, Math.sqrt(a)));
    }

    private void prune(long now) {
        entries.removeIf(e -> now - e.seenAt > WINDOW_MS || e.seenAt > now + WINDOW_MS);
    }

    synchronized String export() {
        JSONArray list = new JSONArray();
        try {
            for (Entry e : entries) {
                JSONObject o = new JSONObject();
                o.put("k", new JSONArray(new ArrayList<>(e.keys)));
                o.put("t", e.kind);
                o.put("e", e.eventTime);
                if (Double.isFinite(e.lat)) o.put("la", e.lat);
                if (Double.isFinite(e.lon)) o.put("lo", e.lon);
                if (Double.isFinite(e.magnitude)) o.put("m", e.magnitude);
                o.put("s", e.seenAt);
                list.put(o);
            }
        } catch (JSONException ignored) {
            return "[]";
        }
        return list.toString();
    }

    synchronized void importFrom(String json, long now) {
        if (json == null || json.isEmpty() || json.length() > 256 * 1024) return;
        try {
            JSONArray list = new JSONArray(json);
            List<Entry> restored = new ArrayList<>();
            for (int i = 0; i < Math.min(MAX_ENTRIES, list.length()); i++) {
                JSONObject o = list.getJSONObject(i);
                Entry e = new Entry();
                JSONArray keys = o.getJSONArray("k");
                for (int k = 0; k < Math.min(32, keys.length()); k++) {
                    String key = keys.optString(k, "");
                    if (!key.isEmpty()) e.keys.add(key);
                }
                e.kind = o.optString("t", "");
                e.eventTime = o.optLong("e", 0L);
                e.lat = o.optDouble("la", Double.NaN);
                e.lon = o.optDouble("lo", Double.NaN);
                e.magnitude = o.optDouble("m", Double.NaN);
                e.seenAt = o.optLong("s", 0L);
                if (!e.keys.isEmpty()) restored.add(e);
            }
            entries.clear();
            entries.addAll(restored);
            prune(now);
        } catch (JSONException ignored) {
            // Cache corrompido nunca apaga a memória válida.
        }
    }
}
