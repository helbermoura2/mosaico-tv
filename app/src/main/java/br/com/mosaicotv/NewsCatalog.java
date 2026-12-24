package br.com.mosaicotv;

import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.net.URI;

final class NewsCatalog {
    static final class Entry {
        final String id, name, country, logo, youtubeChannelId;
        final List<String> fallbacks;
        final boolean panamericanaEmbed;
        // "Mundo 2" (2026-12-21, pedido do Helber): canais da
        // expansão vivem numa lista separada, sem misturar com
        // as listas por país nem com Internacionais; só os
        // favoritos misturam, quando ele favoritar.
        final boolean mundo2;
        // "TV Aberta" trial (2026-12-24): emissoras abertas na
        // lista separada; página oficial embutida quando não há
        // sinal de motor (Globo/Band/SBT/Record) ou como reserva
        // sem live no YouTube (RedeTV/Gazeta/TV Brasil).
        final boolean tvAberta;
        final boolean tvAbertaCollection;
        final String officialPageUrl;
        Entry(String id, String name, String country, String logo, String youtubeChannelId, List<String> fallbacks) {
            this(id, name, country, logo, youtubeChannelId, fallbacks, false, false);
        }
        Entry(String id, String name, String country, String logo, String youtubeChannelId,
              List<String> fallbacks, boolean panamericanaEmbed) {
            this(id, name, country, logo, youtubeChannelId, fallbacks, panamericanaEmbed, false);
        }
        Entry(String id, String name, String country, String logo, String youtubeChannelId,
              List<String> fallbacks, boolean panamericanaEmbed, boolean mundo2) {
            this(id, name, country, logo, youtubeChannelId, fallbacks,
                    panamericanaEmbed, mundo2, false, "");
        }
        Entry(String id, String name, String country, String logo, String youtubeChannelId,
              List<String> fallbacks, boolean panamericanaEmbed, boolean mundo2,
              boolean tvAberta, String officialPageUrl) {
            this(id, name, country, logo, youtubeChannelId, fallbacks,
                    panamericanaEmbed, mundo2, tvAberta, officialPageUrl, false);
        }
        Entry(String id, String name, String country, String logo, String youtubeChannelId,
              List<String> fallbacks, boolean panamericanaEmbed, boolean mundo2,
              boolean tvAberta, String officialPageUrl, boolean tvAbertaCollection) {
            this.id = id;
            this.name = name;
            this.country = country;
            this.logo = logo;
            this.youtubeChannelId = youtubeChannelId;
            this.panamericanaEmbed = panamericanaEmbed;
            this.mundo2 = mundo2;
            this.tvAberta = tvAberta;
            this.tvAbertaCollection = tvAbertaCollection;
            this.officialPageUrl = officialPageUrl == null ? "" : officialPageUrl;
            this.fallbacks = Collections.unmodifiableList(new ArrayList<>(fallbacks));
        }
        String stableKey() { return "news:" + id; }
    }

    static List<Entry> parse(String json) throws JSONException {
        JSONObject root = new JSONObject(json);
        if (root.getInt("schema_version") != 1) throw new JSONException("Unsupported news catalog");
        JSONArray channels = root.getJSONArray("channels");
        if (channels.length() > 2000) throw new JSONException("Catalog too large");
        List<Entry> entries = new ArrayList<>();
        HashSet<String> ids = new HashSet<>();
        for (int i = 0; i < channels.length(); i++) {
            JSONObject row = channels.getJSONObject(i);
            String id = row.getString("id"), name = row.getString("name"), country = row.getString("country");
            // Skip a single malformed entry instead of rejecting the whole
            // catalog: one bad channel (e.g. "PE:Latina Noticias 24/7",
            // whose slash breaks the id pattern, 2026-12-14) must not hide
            // every other international channel, SIC Noticias included.
            if (!id.matches("[A-Z]{2}:[A-Za-z0-9À-ÿ .+_-]{1,120}") || name.trim().isEmpty() || !country.matches("[A-Z]{2}") || !id.startsWith(country + ":") || !ids.add(id))
                continue;
            if (!row.optBoolean("live_only", false)) continue;
            String youtube = row.isNull("youtube_channel_id") ? "" : row.optString("youtube_channel_id");
            if (!youtube.matches("UC[A-Za-z0-9_-]{22}")) youtube = "";
            String logo = safeHttps(row.optString("logo_url", ""));
            List<String> fallback = new ArrayList<>();
            JSONArray urls = row.optJSONArray("fallbacks");
            if (urls != null && urls.length() > 8) continue;
            if (urls != null) for (int j = 0; j < urls.length(); j++) {
                String url = safeHttps(urls.optString(j));
                if (!url.isEmpty()) fallback.add(url);
            }
            boolean panamericana = "PE:Panamericana Televisión".equals(id)
                    && "xa50i1c".equals(row.optString("dailymotion_video_id"));
            boolean mundo2 = "mundo-2".equals(row.optString("collection"));
            boolean tvAberta = "tv-aberta".equals(row.optString("collection"))
                    || TvAbertaChannels.isTvAbertaId(id);
            // Página oficial só da allowlist fechada das
            // emissoras; catálogo adulterado não aponta a
            // WebView para outro domínio.
            String officialPage = TvAbertaChannels.allowedPageUrl(
                    row.optString("official_page_url", ""));
            entries.add(new Entry(id, name, country, logo, youtube, fallback,
                    panamericana, mundo2, tvAberta, officialPage,
                    "tv-aberta".equals(row.optString("collection"))));
        }
        return Collections.unmodifiableList(entries);
    }

    private static String safeHttps(String value) {
        try {
            if (value == null || value.length() > 2048) return "";
            URI uri = URI.create(value);
            String host = uri.getHost();
            return "https".equalsIgnoreCase(uri.getScheme()) && host != null
                && !host.isEmpty() && uri.getUserInfo() == null
                && uri.getFragment() == null ? value : "";
        } catch (IllegalArgumentException e) { return ""; }
    }
}
