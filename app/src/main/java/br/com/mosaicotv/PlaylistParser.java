package br.com.mosaicotv;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.Reader;
import java.net.URI;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class PlaylistParser {
    private static final Pattern LOGO = Pattern.compile(
            "(?i)(?:^|\\s)tvg-logo\\s*=\\s*(?:\"([^\"]*)\"|'([^']*)'|([^\\s]+))");

    static final class Channel {
        final String name;
        final String url;

        final String logoUrl;

        Channel(String name, String url, String logoUrl) {
            this.name = name;
            this.url = url;
            this.logoUrl = logoUrl;
        }
    }

    static List<Channel> parse(Reader reader, URI base) throws IOException {
        List<Channel> channels = new ArrayList<>();
        String name = null;
        String logo = "";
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
                for (int i = 8; i < line.length(); i++) {
                    char character = line.charAt(i);
                    if (quote == character) quote = '\0';
                    else if (quote == '\0' && (character == '"' || (character == '\'' && previous == '='))) {
                        quote = character;
                    }
                    if (!Character.isWhitespace(character)) previous = character;
                    if (character == ',' && quote == '\0') {
                        name = line.substring(i + 1).trim();
                        logo = logoUrl(line.substring(8, i), base);
                        break;
                    }
                }
            } else if (!line.startsWith("#")) {
                try {
                    URI entry = URI.create(line);
                    if (!hasHeader && name == null && !entry.isAbsolute()) continue;
                    URI url = base.resolve(entry);
                    if (url.getHost() != null && ("https".equalsIgnoreCase(url.getScheme())
                            || "http".equalsIgnoreCase(url.getScheme()))) {
                        channels.add(new Channel(name == null || name.isEmpty()
                                ? "Canal " + (channels.size() + 1) : name, url.toString(), logo));
                    }
                } catch (IllegalArgumentException ignored) {
                    // A malformed entry does not invalidate the rest of the playlist.
                }
                name = null;
                logo = "";
            }
        }
        return channels;
    }

    private static String logoUrl(String metadata, URI base) {
        Matcher match = LOGO.matcher(metadata);
        if (!match.find()) return "";
        String address = match.group(1);
        if (address == null) address = match.group(2);
        if (address == null) address = match.group(3);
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

    private PlaylistParser() {}
}
