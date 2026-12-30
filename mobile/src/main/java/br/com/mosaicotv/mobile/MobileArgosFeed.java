package br.com.mosaicotv.mobile;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Busca própria do Mosaico Mobile na MESMA fonte que o Argos usa: o
 * feed público tv-alerts (policy telegram-v1) do Worker do Argos — o
 * PhoneRepository.FEED / PhoneBackgroundAlerts do app Argos celular e
 * o FeedClient do Argos TV. O Argos continua sendo o cérebro: quem
 * decide se um evento merece aviso é o campo {@code eligible} do
 * próprio feed; aqui só se aplicam as mesmas travas de frescor do
 * PhoneBackgroundAlerts (emitido há no máximo 45 min, sismo de no
 * máximo 6 h, fonte do tipo saudável). Nada é inventado: registro
 * incompleto é descartado, feed com versão/política desconhecida ou
 * fontes caídas vira lista vazia (nunca "tudo limpo" falso).
 *
 * Classe pura (org.json) para os testes de unidade.
 */
final class MobileArgosFeed {
    static final String URL =
            "https://black-sky-9ba0.terrestre.workers.dev/tv-alerts?policy=telegram-v1";
    static final int MAX_BYTES = 256 * 1024;
    static final long MAX_ISSUED_AGE_MS = 45L * 60_000L;
    static final long MAX_QUAKE_AGE_MS = 6L * 3_600_000L;
    static final long CLOCK_SKEW_MS = 60_000L;
    private static final int MAX_RECORDS = 120;

    private MobileArgosFeed() {
    }

    /** Eventos que o Argos marcou para aviso e ainda estão frescos, mais novos primeiro. */
    static List<MobileArgosEvent> parse(String body, long now) {
        if (body == null || body.isEmpty() || body.length() > MAX_BYTES) {
            return Collections.emptyList();
        }
        try {
            return parse(new JSONObject(body), now);
        } catch (JSONException e) {
            return Collections.emptyList();
        }
    }

    static List<MobileArgosEvent> parse(JSONObject root, long now) {
        if (root == null
                || !"tv-alerts-v1".equals(root.optString("version"))
                || !"telegram-v1".equals(root.optString("policy"))) {
            return Collections.emptyList();
        }
        long server = root.optLong("serverTime", 0L);
        if (root.has("serverTime") && (server <= 0 || server > now + CLOCK_SKEW_MS)) {
            return Collections.emptyList();
        }
        JSONObject sources = root.optJSONObject("sources");
        JSONArray records = root.optJSONArray("alerts");
        if (sources == null || records == null || records.length() > 256) {
            return Collections.emptyList();
        }
        List<MobileArgosEvent> out = new ArrayList<>();
        for (int i = 0; i < Math.min(MAX_RECORDS, records.length()); i++) {
            JSONObject record = records.optJSONObject(i);
            MobileArgosEvent event = read(record);
            if (event == null) continue;
            if (!sources.optBoolean(event.kind, false)) continue;
            if (!fresh(event, now)) continue;
            out.add(event);
        }
        out.sort((a, b) -> Long.compare(b.eventTimeEpochMs, a.eventTimeEpochMs));
        return out;
    }

    /** Mesmas travas do PhoneBackgroundAlerts do Argos celular. */
    static boolean fresh(MobileArgosEvent e, long now) {
        if (!e.eligible) return false;
        long age = now - e.issuedAtEpochMs;
        if (age < 0 || age > MAX_ISSUED_AGE_MS) return false;
        if (e.eventTimeEpochMs <= 0 || e.eventTimeEpochMs > now + CLOCK_SKEW_MS) return false;
        return !"earthquake".equals(e.kind) || now - e.eventTimeEpochMs <= MAX_QUAKE_AGE_MS;
    }

    /** Um registro do feed (formato do AlertCodec do android-core). */
    static MobileArgosEvent read(JSONObject o) {
        if (o == null) return null;
        String id = s(o, "id", 200);
        String kind = s(o, "kind", 32);
        String title = s(o, "title", 240);
        if (id.isEmpty() || title.isEmpty()) return null;
        if (!"earthquake".equals(kind) && !"tsunami".equals(kind)) return null;
        long issuedAt = o.optLong("issuedAt", 0L);
        long eventTime = o.optLong("eventTime", 0L);
        if (issuedAt <= 0 || eventTime <= 0) return null;
        MobileArgosEvent.Builder b = new MobileArgosEvent.Builder();
        b.id = id;
        b.kind = kind;
        b.version = s(o, "version", 400);
        b.title = title;
        b.detail = s(o, "detail", 1400);
        b.state = s(o, "state", 64);
        b.issuedAtEpochMs = issuedAt;
        b.eventTimeEpochMs = eventTime;
        b.eligible = o.optBoolean("eligible", false);
        b.magnitude = finite(o.optDouble("magnitude", Double.NaN), -2.0, 10.5);
        b.depthKm = finite(o.optDouble("depth", Double.NaN), -10.0, 800.0);
        b.latitude = finite(o.optDouble("originLatitude", Double.NaN), -90.0, 90.0);
        b.longitude = finite(o.optDouble("originLongitude", Double.NaN), -180.0, 180.0);
        b.countryCode = s(o, "countryCode", 8);
        b.source = s(o, "source", 160);
        b.targetArea = s(o, "targetArea", 200);
        b.tsunamiSummary = s(o, "tsunamiSummary", 320);
        b.populationSummary = s(o, "populationSummary", 320);
        b.nearbySummary = s(o, "nearbySummary", 320);
        b.feltSummary = s(o, "feltSummary", 320);
        b.officialEventId = s(o, "officialEventId", 200);
        JSONArray aliases = o.optJSONArray("aliases");
        if (aliases != null) {
            for (int i = 0; i < Math.min(12, aliases.length()); i++) {
                String alias = aliases.optString(i, "").trim();
                if (!alias.isEmpty() && alias.length() <= 200) b.aliases.add(alias);
            }
        }
        b.origin = MobileArgosEvent.ORIGIN_FEED;
        return b.build();
    }

    private static String s(JSONObject o, String key, int max) {
        return MobileArgosProtocol.text(o.opt(key), max);
    }

    private static double finite(double value, double min, double max) {
        return Double.isFinite(value) && value >= min && value <= max ? value : Double.NaN;
    }
}