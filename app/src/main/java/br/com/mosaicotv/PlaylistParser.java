package br.com.mosaicotv;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;
import java.net.URI;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class PlaylistParser {
    private static final Pattern LOGO = attribute("tvg-logo");
    private static final Pattern COUNTRY = attribute("tvg-country");
    private static final Pattern RADIO = attribute("radio");
    private static final Pattern MEDIA_TYPE = attribute("tvg-type");
    private static final Pattern RADIO_GROUP = Pattern.compile("\\b(?:radio|radios|radiofonia)\\b");
    private static final Pattern AUDIO_FILE = Pattern.compile(".*\\.(?:aac|flac|m4a|mp3|oga|opus|wav)$");
    private static final Pattern GROUP = attribute("group-title");
    private static final Pattern ID = attribute("tvg-id");
    private static final Pattern ID_COUNTRY = Pattern.compile("\\.([A-Za-z]{2})(?:@[^.\\s]+)?$");
    private static final List<String> ISO_COUNTRIES = Arrays.asList(Locale.getISOCountries());

    private static Pattern attribute(String name) {
        return Pattern.compile("(?i)(?:^|\\s)" + name
                + "\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s]+))");
    }

    static final class Channel {
        final String name;
        final String url;

        final String logoUrl;
        final String country;
        final String group;

        Channel(String name, String url, String logoUrl) {
            this(name, url, logoUrl, "");
        }

        Channel(String name, String url, String logoUrl, String country) {
            this(name, url, logoUrl, country, "");
        }

        Channel(String name, String url, String logoUrl, String country, String group) {
            this.name = name;
            this.url = url;
            this.logoUrl = logoUrl;
            this.country = countryCode(country);
            this.group = group;
        }
    }

    static List<Channel> parse(Reader reader, URI base) throws IOException {
        List<Channel> channels = new ArrayList<>();
        String name = null;
        String logo = "";
        String country = "";
        String group = "";
        boolean markedRadio = false;
        boolean hasHeader = false;
        BufferedReader lines = new BufferedReader(reader);
        String line;
        while ((line = lines.readLine()) != null) {
            line = line.replaceFirst("^\uFEFF", "").trim();
            if (line.isEmpty()) continue;
            if (line.startsWith("#EXT-X-")) {
                throw new IOException("Use a URL da lista de canais, em vez do endereço HLS de um canal.");
            }
            if (line.startsWith("#EXTM3U")) {
                hasHeader = true;
            } else if (line.startsWith("#EXTINF:")) {
                char quote = '\0';
                char previous = '\0';
                name = null;
                logo = "";
                country = "";
                group = "";
                markedRadio = false;
                for (int i = 8; i < line.length(); i++) {
                    char character = line.charAt(i);
                    if (quote == character) quote = '\0';
                    else if (quote == '\0' && (character == '"' || (character == '\'' && previous == '='))) {
                        quote = character;
                    }
                    if (!Character.isWhitespace(character)) previous = character;
                    if (character == ',' && quote == '\0') {
                        name = line.substring(i + 1).trim();
                        String metadata = line.substring(8, i);
                        logo = logoUrl(metadata, base);
                        group = value(GROUP, metadata);
                        String radio = value(RADIO, metadata);
                        String type = value(MEDIA_TYPE, metadata);
                        markedRadio = "true".equalsIgnoreCase(radio) || "1".equals(radio)
                                || "yes".equalsIgnoreCase(radio) || "radio".equalsIgnoreCase(type)
                                || "audio".equalsIgnoreCase(type);
                        country = countryCode(value(COUNTRY, metadata));
                        if (country.isEmpty()) {
                            Matcher suffix = ID_COUNTRY.matcher(value(ID, metadata));
                            if (suffix.find()) country = countryCode(suffix.group(1));
                        }
                        break;
                    }
                }
            } else if (!line.startsWith("#")) {
                try {
                    URI entry = URI.create(line);
                    if (!hasHeader && name == null && !entry.isAbsolute()) continue;
                    URI url = base.resolve(entry);
                    if (!markedRadio && !isRadio(name, group, url) && url.getHost() != null && ("https".equalsIgnoreCase(url.getScheme())
                            || "http".equalsIgnoreCase(url.getScheme()))) {
                        channels.add(new Channel(name == null || name.isEmpty()
                                ? "Canal " + (channels.size() + 1) : name, url.toString(), logo, country, group));
                    }
                } catch (IllegalArgumentException ignored) {
                    // A malformed entry does not invalidate the rest of the playlist.
                }
                name = null;
                logo = "";
                country = "";
                group = "";
                markedRadio = false;
            }
        }
        return channels;
    }

    static boolean isRadio(Channel channel) {
        try {
            return isRadio(channel.name, channel.group, URI.create(channel.url));
        } catch (IllegalArgumentException failure) {
            return false;
        }
    }

    private static boolean isRadio(String name, String group, URI url) {
        if (RADIO_GROUP.matcher(CountryChannels.key(group)).find()) return true;
        String path = url.getPath();
        if (path != null && AUDIO_FILE.matcher(path.toLowerCase(Locale.ROOT)).matches()) return true;
        if ("hls.hunter.fm".equalsIgnoreCase(url.getHost())) return true;
        String normalized = CountryChannels.key(name == null ? "" : name);
        return normalized.startsWith("radio ") && !normalized.matches(".*\\b(?:tv|television|televisao)\\b.*");
    }

    private static String logoUrl(String metadata, URI base) {
        String address = value(LOGO, metadata);
        if (address.isEmpty()) return "";
        try {
            URI resolved = base.resolve(address.trim().replace(" ", "%20"));
            if (resolved.getHost() != null && ("https".equalsIgnoreCase(resolved.getScheme())
                    || "http".equalsIgnoreCase(resolved.getScheme()))) return resolved.toString();
        } catch (IllegalArgumentException ignored) {
            // A bad logo address leaves the channel playable.
        }
        return "";
    }

    private static String value(Pattern attribute, String metadata) {
        Matcher match = attribute.matcher(metadata);
        if (!match.find()) return "";
        for (int group = 1; group <= match.groupCount(); group++) {
            if (match.group(group) != null) return match.group(group);
        }
        return "";
    }

    static String countryCode(String value) {
        String code = value.trim().toUpperCase(Locale.ROOT);
        return ISO_COUNTRIES.contains(code) ? code : "";
    }

    private PlaylistParser() {}
}
