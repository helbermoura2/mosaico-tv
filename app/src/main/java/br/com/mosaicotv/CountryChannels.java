package br.com.mosaicotv;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

final class CountryChannels {
    static final String WORLD_URL = "https://iptv-org.github.io/iptv/index.m3u";
    private static final Set<String> INCLUDED_COUNTRIES = new HashSet<>(Arrays.asList(
            // South America
            "AR", "BO", "BR", "CL", "CO", "EC", "GY", "PY", "PE", "SR", "UY", "VE",
            // Mexico and Central America
            "MX", "BZ", "CR", "SV", "GT", "HN", "NI", "PA",
            // Caribbean
            "AG", "BS", "BB", "CU", "DM", "DO", "GD", "HT", "JM", "KN", "LC", "VC", "TT",
            // Other countries where Portuguese is an official language
            "AO", "CV", "GQ", "GW", "MZ", "PT", "ST", "TL",
            // Irã: só os cinco canais de notícias oficiais curados
            // (IranChannels); a lista mundial é filtrada por nome.
            "IR"));
    private static final Map<String, String> ALIASES = new HashMap<>();
    private static final Set<String> BRAZIL_NEWS = new HashSet<>(Arrays.asList(
            "band news", "bandnews", "bandnews tv", "cnn brasil", "cnn brasil money",
            "globo news", "globonews", "jovem pan news", "record news", "sbt news",
            "bmc news", "metropoles", "times brasil cnbc", "tv brasil noticias"));
    private static final Pattern ACCENTS = Pattern.compile("\\p{M}+");
    private static final Pattern PREFIX = Pattern.compile("^[0-9][0-9. /-]*[ /-]+");
    private static final Pattern SUFFIX = Pattern.compile(
            "(?:\\s+(?:fhd|uhd|hd|sd|4k|xui|[0-9]{3,4}[pi])|\\s*\\([0-9]{3,4}[pi]\\)|\\s*\\[(?:not 24/7|geo-blocked)\\])$");

    static {
        aliases("PE", "america tv", "america television", "panamericana", "latina");
        aliases("EC", "tc television", "tc televisiðn", "teleamazonas", "ecuavisa", "ecuador tv",
                "telerama", "unsion tv");
        aliases("PY", "trece paraguay", "c9n", "npy", "telefuturo", "abc tv paraguay");
        aliases("CO", "citytv bogota", "cablenoticias", "red plus");
        aliases("UY", "canal 4 monte carlo", "tnu");
        aliases("PT", "sic noticias", "cnn portugal", "rtp3", "rtp noticias", "correio da manha tv");
        for (String name : BRAZIL_NEWS) ALIASES.put(name, "BR");
    }

    private static void aliases(String country, String... names) {
        for (String name : names) ALIASES.put(key(name), country);
    }

    static String key(String name) {
        String value = ACCENTS.matcher(Normalizer.normalize(name, Normalizer.Form.NFD))
                .replaceAll("").toLowerCase(Locale.ROOT).trim();
        value = PREFIX.matcher(value).replaceFirst("");
        String previous;
        do {
            previous = value;
            value = SUFFIX.matcher(value).replaceFirst("").trim();
        } while (!value.equals(previous));
        return value.replaceAll("[^\\p{L}0-9]+", " ").trim();
    }

    private final Map<String, String> namedCountries = new HashMap<>();
    private final Set<String> worldNews = new HashSet<>();

    CountryChannels(List<PlaylistParser.Channel> world) {
        for (PlaylistParser.Channel channel : world) {
            if (channel.country.isEmpty()) continue;
            String name = key(channel.name);
            if (name.isEmpty()) continue;
            namedCountries.merge(name, channel.country, (left, right) -> left.equals(right) ? left : "");
            if ("BR".equals(channel.country) && newsGroup(channel.group)) worldNews.add(name);
        }
    }

    static boolean includes(String country) {
        return INCLUDED_COUNTRIES.contains(country);
    }

    String country(PlaylistParser.Channel channel) {
        String name = key(channel.name);
        String country = channel.country;
        if (country.isEmpty()) country = ALIASES.getOrDefault(name, namedCountries.getOrDefault(name, ""));
        if ("BR".equals(country) && !BRAZIL_NEWS.contains(name) && !worldNews.contains(name)
                && !newsGroup(channel.group)) return "";
        if ("IR".equals(country) && !IranChannels.ALLOWED_WORLD_NAMES.contains(name)) return "";
        return country;
    }

    private static boolean newsGroup(String group) {
        String category = key(group);
        return category.matches(".*\\b(news|noticias|jornalismo)\\b.*");
    }

}
