package br.com.mosaicotv;

import java.io.StringReader;
import java.net.URI;
import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.json.JSONObject;

/**
 * Ponte do catálogo da TV para o Mosaico Mobile (beta10, pedido do
 * Helber: "Quero o celular igual ao da tv").
 *
 * O mobile compila os MESMOS arquivos-fonte da TV (NewsCatalog,
 * Mundo2Channels, TvAbertaChannels, GaulesChannels,
 * NewsPlaybackPolicy, NewsLiveSnapshot/Selection, CountryChannels,
 * PlaylistParser, NewsCatalogRepository) — nada de cópia manual que
 * diverge: catálogo remoto, curadoria do Mundo 2 (removidos/
 * reparados/extras), ordem e páginas oficiais da TV Aberta, ciclo
 * dos 3 Gaules e decisão de rota são exatamente os da TV.
 *
 * Coleções iguais às da tela Canais da TV: Gaules, TV Aberta,
 * Mundo 2 e as listas por país (notícias do catálogo + iptv-org
 * classificado, sem misturar Mundo 2/TV Aberta/Gaules nelas).
 * Favoritos misturam, como na TV.
 *
 * Rota de um canal do catálogo é resolvida na sintonia, como na
 * TV: HLS oficial preferido, live verificada do YouTube pelo
 * snapshot, Dailymotion (Panamericana/Gazeta), HLS/DASH aprovado,
 * página oficial da emissora — nessa ordem, sem inventar URL.
 */
public final class TvCatalogBridge {

    public static final String COL_GAULES = "Gaules";
    public static final String COL_TV_ABERTA = TvAbertaChannels.LIST_NAME;
    public static final String COL_MUNDO2 = "Mundo 2";
    /** Canal do catálogo: rota resolvida na sintonia (news:<id>). */
    public static final String NEWS_PREFIX = "news:";
    /** Gaules da Kick: stream resolvido na API oficial da Kick. */
    public static final String KICK_ROUTE = "kick:gaules";
    public static final String KICK_ID = "kick:gaules";
    public static final String KICK_API_URL =
            "https://kick.com/api/v2/channels/gaules";
    // Mesmo User-Agent do KickLive da TV (LivePlayback.TV_USER_AGENT,
    // que não entra no mobile por depender do decoder da TV).
    public static final String KICK_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 11; Android TV) AppleWebKit/537.36"
                    + " (KHTML, like Gecko) Chrome/120.0.6099.43 Safari/537.36";
    public static final String CATALOG_URL = NewsCatalogRepository.DEFAULT_URL;
    public static final String WORLD_URL = CountryChannels.WORLD_URL;

    /** Canal pronto para a lista do mobile. */
    public static final class Item {
        public final String id;
        public final String name;
        public final String country;
        public final String collection;
        public final String url;
        /** Logo oficial publicado pelo catálogo/playlist (reserva
         *  do card da home); vazio sem logo publicado. */
        public final String logoUrl;

        Item(String id, String name, String country,
             String collection, String url) {
            this(id, name, country, collection, url, "");
        }

        Item(String id, String name, String country,
             String collection, String url, String logoUrl) {
            this.id = id;
            this.name = name;
            this.country = country;
            this.collection = collection;
            this.url = url;
            this.logoUrl = logoUrl == null ? "" : logoUrl;
        }
    }

    /** Último catálogo curado, para resolver a rota na sintonia. */
    private static volatile Map<String, NewsCatalog.Entry> registry =
            Collections.emptyMap();

    private TvCatalogBridge() {}

    static String countryName(String code) {
        if ("BR".equals(code)) return "Brasil · Notícias";
        return new Locale("", code)
                .getDisplayCountry(Locale.forLanguageTag("pt-BR"));
    }

    private static boolean hasNewsSource(NewsCatalog.Entry entry) {
        return !GaulesChannels.isGaulesId(entry.id)
                && (!entry.youtubeChannelId.isEmpty()
                        || !entry.fallbacks.isEmpty()
                        || !entry.officialPageUrl.isEmpty());
    }

    /**
     * Catálogo remoto curado igual ao da TV
     * (Mundo2Channels.curate sobre TvAbertaChannels.mergeSpChannels),
     * já dividido nas coleções da tela Canais. Sem entrada no
     * catálogo, sem canal inventado (ex.: Jovem Pan News e
     * TV Senado só entram se o catálogo os publicar).
     */
    public static List<Item> fromCatalogJson(String json) throws Exception {
        List<NewsCatalog.Entry> catalog = Mundo2Channels.curate(
                TvAbertaChannels.mergeSpChannels(NewsCatalog.parse(json)));
        return itemsFromCatalog(catalog);
    }

    /** Catálogo em cache no aparelho (mesmo arquivo da TV), curado. */
    public static List<Item> cachedItems(android.content.Context context) {
        List<NewsCatalog.Entry> cached = NewsCatalogRepository.cached(context);
        if (cached.isEmpty()) return Collections.emptyList();
        return itemsFromCatalog(Mundo2Channels.curate(
                TvAbertaChannels.mergeSpChannels(cached)));
    }

    /** Baixa o catálogo remoto, grava o cache e devolve curado. */
    public static List<Item> refreshItems(android.content.Context context)
            throws Exception {
        List<NewsCatalog.Entry> fresh = NewsCatalogRepository.refresh(context);
        return itemsFromCatalog(Mundo2Channels.curate(
                TvAbertaChannels.mergeSpChannels(fresh)));
    }

    static List<Item> itemsFromCatalog(List<NewsCatalog.Entry> catalog) {
        Map<String, NewsCatalog.Entry> byId = new LinkedHashMap<>();
        for (NewsCatalog.Entry e : catalog) byId.put(e.id, e);
        registry = Collections.unmodifiableMap(byId);

        List<Item> out = new ArrayList<>();
        // Gaules: Kick + os dois YouTube que o catálogo tiver,
        // na ordem do ciclo das setas da TV.
        NewsCatalog.Entry gaules = byId.get(GaulesChannels.YOUTUBE_ID);
        out.add(new Item(KICK_ID, GaulesChannels.KICK_NAME, "BR",
                COL_GAULES, KICK_ROUTE,
                gaules == null ? "" : gaules.logo));
        for (String id : GaulesChannels.YOUTUBE_IDS) {
            NewsCatalog.Entry e = byId.get(id);
            if (e == null) continue;
            out.add(new Item(e.id, GaulesChannels.displayName(e),
                    e.country, COL_GAULES, NEWS_PREFIX + e.id, e.logo));
        }
        // TV Aberta: ordem da TV aberta, lista separada.
        for (String id : TvAbertaChannels.IDS) {
            NewsCatalog.Entry e = byId.get(id);
            if (e == null) continue;
            out.add(new Item(e.id, e.name, e.country,
                    COL_TV_ABERTA, NEWS_PREFIX + e.id, e.logo));
        }
        // Mundo 2: só a expansão, ordenada por país e nome.
        Collator order = Collator.getInstance(Locale.forLanguageTag("pt-BR"));
        List<NewsCatalog.Entry> mundo2 = new ArrayList<>();
        for (NewsCatalog.Entry e : catalog) {
            if (e.mundo2 && hasNewsSource(e)) mundo2.add(e);
        }
        mundo2.sort(Comparator
                .comparing((NewsCatalog.Entry e) -> countryName(e.country), order)
                .thenComparing(e -> e.name, order));
        for (NewsCatalog.Entry e : mundo2) {
            out.add(new Item(e.id, e.name, e.country,
                    COL_MUNDO2, NEWS_PREFIX + e.id, e.logo));
        }
        // Listas por país: notícias do catálogo fora de Mundo 2,
        // TV Aberta e Gaules (a parte iptv-org entra em
        // countryItems, deduplicada pelo nome, como na TV).
        List<NewsCatalog.Entry> news = new ArrayList<>();
        for (NewsCatalog.Entry e : catalog) {
            if (e.mundo2 || TvAbertaChannels.isTvAbertaId(e.id)
                    || GaulesChannels.isGaulesId(e.id)
                    || !CountryChannels.includes(e.country)
                    || !hasNewsSource(e)) continue;
            news.add(e);
        }
        news.sort(Comparator
                .comparing((NewsCatalog.Entry e) -> countryName(e.country), order)
                .thenComparing(e -> e.name, order));
        for (NewsCatalog.Entry e : news) {
            out.add(new Item(e.id, e.name, e.country,
                    countryName(e.country), NEWS_PREFIX + e.id, e.logo));
        }
        return Collections.unmodifiableList(out);
    }

    /**
     * Parte iptv-org das listas por país, igual à TV: playlist
     * mundial classificada por CountryChannels (países incluídos,
     * Brasil só notícias), sem duplicar canal já vindo do catálogo
     * de notícias nem repetir URL. Só HTTPS: o mobile não libera
     * cleartext, então http apareceria na lista sem tocar.
     */
    public static List<Item> countryItems(String playlistText,
                                          List<Item> newsItems) {
        List<Item> out = new ArrayList<>();
        if (playlistText == null || playlistText.isEmpty()) return out;
        List<PlaylistParser.Channel> world;
        try {
            world = PlaylistParser.parse(new StringReader(playlistText),
                    URI.create(WORLD_URL));
        } catch (Exception e) {
            return out;
        }
        CountryChannels classifier = new CountryChannels(world);
        Map<String, Set<String>> namesByCountry = new HashMap<>();
        if (newsItems != null) {
            for (Item item : newsItems) {
                if (COL_GAULES.equals(item.collection)
                        || COL_TV_ABERTA.equals(item.collection)
                        || COL_MUNDO2.equals(item.collection)) continue;
                namesByCountry.computeIfAbsent(item.country,
                        k -> new HashSet<>())
                        .add(CountryChannels.key(item.name));
            }
        }
        Set<String> urls = new HashSet<>();
        Collator order = Collator.getInstance(Locale.forLanguageTag("pt-BR"));
        for (PlaylistParser.Channel channel : world) {
            String country = classifier.country(channel);
            if (!CountryChannels.includes(country)) continue;
            if (!channel.url.startsWith("https://")) continue;
            Set<String> names = namesByCountry.computeIfAbsent(
                    country, k -> new HashSet<>());
            if (!names.add(CountryChannels.key(channel.name))) continue;
            if (!urls.add(channel.url)) continue;
            out.add(new Item("iptv:" + country + ":" + channel.url,
                    channel.name, country, countryName(country),
                    channel.url, channel.logoUrl));
        }
        out.sort(Comparator
                .comparing((Item i) -> countryName(i.country), order)
                .thenComparing(i -> i.name, order));
        return out;
    }

    /**
     * Rota jogável do canal do catálogo, decisão da TV
     * (NewsPlaybackPolicy) com o snapshot de lives verificadas:
     * "youtube-embed:<videoId>", "dailymotion:<id>", HLS/DASH
     * https direto ou "official-page:<url>". "" = ainda sem
     * transmissão oficial validada (status honesto, sem inventar).
     */
    public static String routeFor(String catalogId, String snapshotJson) {
        NewsCatalog.Entry entry = registry.get(catalogId);
        if (entry == null) return "";
        Map<String, NewsLiveSnapshot.Live> snapshot =
                Collections.emptyMap();
        if (snapshotJson != null && !snapshotJson.isEmpty()) {
            try {
                snapshot = NewsLiveSnapshot.parse(snapshotJson,
                        System.currentTimeMillis() / 1000L);
            } catch (Exception ignored) {
                // Snapshot vencido/ilegível: cai na rota nativa
                // aprovada, igual à TV sem snapshot fresco.
            }
        }
        NewsPlaybackPolicy.Decision decision =
                NewsPlaybackPolicy.select(entry, snapshot);
        switch (decision.kind) {
            case YOUTUBE:
                return "youtube-embed:" + decision.videoId;
            case DAILYMOTION:
                return decision.videoId;
            case HLS:
            case DASH:
                return decision.url;
            case OFFICIAL_PAGE:
                return "official-page:" + decision.url;
            default:
                return "";
        }
    }

    /**
     * Reserva HLS/DASH aprovada do canal, decisão da TV
     * (NewsPlaybackPolicy.selectNative, beta201: TN/T13 têm
     * HLS oficial provado). É para onde a quadra cai quando o
     * motor toma anti-robô/login, em vez de esperar o freio
     * com a tela preta — o celular chamava a falha sempre sem
     * reserva (foto da beta14: TN e T13 pretas). Só manifesto
     * HTTPS aprovado; "" = sem reserva, página de emergência.
     */
    public static String nativeRouteFor(String catalogId) {
        NewsCatalog.Entry entry = registry.get(catalogId);
        if (entry == null) return "";
        NewsPlaybackPolicy.Decision decision =
                NewsPlaybackPolicy.selectNative(entry);
        if ((decision.kind == NewsPlaybackPolicy.Kind.HLS
                || decision.kind == NewsPlaybackPolicy.Kind.DASH)
                && decision.url != null
                && decision.url.startsWith("https://")) {
            return decision.url;
        }
        return "";
    }

    /**
     * Arte oficial do card da home, igual à TV
     * (YouTubeChannelRoute.artworkUrl): thumbnail oficial da live
     * verificada no snapshot ganha; sem live verificada, o logo
     * oficial do catálogo é a reserva. Nada inventado.
     */
    public static String artworkUrl(String videoId, String logo) {
        return videoId != null && videoId.matches("[A-Za-z0-9_-]{11}")
                ? "https://i.ytimg.com/vi/" + videoId + "/hqdefault.jpg"
                : (logo == null ? "" : logo);
    }

    /**
     * Mapa id -> arte do card para o catálogo curado inteiro, com
     * o snapshot de lives verificadas aplicado uma vez só.
     * Snapshot vencido/ilegível: só os logos oficiais, como a TV
     * sem snapshot fresco.
     */
    public static Map<String, String> artworkUrls(String snapshotJson) {
        Map<String, NewsLiveSnapshot.Live> snapshot =
                Collections.emptyMap();
        if (snapshotJson != null && !snapshotJson.isEmpty()) {
            try {
                snapshot = NewsLiveSnapshot.parse(snapshotJson,
                        System.currentTimeMillis() / 1000L);
            } catch (Exception ignored) {
                // Sem snapshot fresco, logo oficial é a reserva.
            }
        }
        Map<String, String> out = new LinkedHashMap<>();
        for (NewsCatalog.Entry entry : registry.values()) {
            NewsLiveSnapshot.Live live = snapshot.get(entry.id);
            String artwork = artworkUrl(
                    live == null ? "" : live.videoId, entry.logo);
            if (!artwork.isEmpty()) out.put(entry.id, artwork);
        }
        return Collections.unmodifiableMap(out);
    }

    /** HTML do embed Dailymotion oficial (Panamericana/Gazeta). */
    public static String dailymotionHtml(String route) {
        return YouTubeTilePlayer.dailymotionHtml(route);
    }

    /**
     * Script da TV que extrai o player oficial da página da
     * emissora para preencher a quadra (sem vitrine) e aplica o
     * áudio da quadra. Login/DRM continuam da emissora.
     */
    public static String pageScript(boolean audible) {
        return TvAbertaPlayerScript.script(audible);
    }

    /** Navegação dentro da página oficial: só HTTPS, como na TV. */
    public static boolean allowedPageNavigation(String url) {
        return TvAbertaChannels.allowedNavigationUrl(url);
    }

    /**
     * Stream HLS da live do Gaules na Kick, mesma validação do
     * KickLive da TV: slug gaules, live ativa e playback_url
     * https em *.playback.live-video.net terminando em .m3u8.
     * null = fora do ar; exceção = resposta inválida.
     */
    public static String kickStreamUrl(String json) throws Exception {
        JSONObject channel = new JSONObject(json);
        if (!"gaules".equalsIgnoreCase(channel.optString("slug"))
                || !channel.has("livestream")) {
            throw new IllegalStateException("Canal Kick não identificado");
        }
        if (channel.isNull("livestream")) return null;
        JSONObject live = channel.optJSONObject("livestream");
        if (live == null || !live.has("is_live")) {
            throw new IllegalStateException("Estado da live indisponível");
        }
        if (!live.optBoolean("is_live")) return null;
        URI stream = URI.create(channel.optString("playback_url"));
        if (!"https".equalsIgnoreCase(stream.getScheme())
                || stream.getHost() == null
                || stream.getUserInfo() != null
                || !stream.getHost().endsWith(".playback.live-video.net")
                || !stream.getPath().endsWith(".m3u8")) {
            throw new IllegalStateException(
                    "Endereço de reprodução Kick inválido");
        }
        return stream.toString();
    }
}
