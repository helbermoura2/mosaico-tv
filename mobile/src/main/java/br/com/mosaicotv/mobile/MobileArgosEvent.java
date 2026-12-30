package br.com.mosaicotv.mobile;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Aviso do Argos já normalizado no Mosaico Mobile, venha ele do app
 * Argos do celular (MobileArgosSinkService) ou da busca própria no
 * feed oficial (MobileArgosFeed). Só dado real da fonte: campo
 * ausente fica vazio/NaN, nunca inventado. Imutável depois de
 * construído pelo Builder.
 */
final class MobileArgosEvent {
    static final String ORIGIN_ARGOS_APP = "argos-app";
    static final String ORIGIN_FEED = "feed";
    static final String ORIGIN_USGS = "usgs";

    final String id;
    final String kind;
    final String version;
    final String title;
    final String detail;
    final String state;
    final long issuedAtEpochMs;
    final long eventTimeEpochMs;
    final boolean eligible;
    final double magnitude;
    final double depthKm;
    final double latitude;
    final double longitude;
    final String countryCode;
    final String source;
    final String targetArea;
    final String tsunamiSummary;
    final String populationSummary;
    final String nearbySummary;
    final String feltSummary;
    final String officialEventId;
    final List<String> aliases;
    final String origin;
    final long durationMs;

    private MobileArgosEvent(Builder b) {
        id = b.id;
        kind = b.kind;
        version = b.version;
        title = b.title;
        detail = b.detail;
        state = b.state;
        issuedAtEpochMs = b.issuedAtEpochMs;
        eventTimeEpochMs = b.eventTimeEpochMs;
        eligible = b.eligible;
        magnitude = b.magnitude;
        depthKm = b.depthKm;
        latitude = b.latitude;
        longitude = b.longitude;
        countryCode = b.countryCode;
        source = b.source;
        targetArea = b.targetArea;
        tsunamiSummary = b.tsunamiSummary;
        populationSummary = b.populationSummary;
        nearbySummary = b.nearbySummary;
        feltSummary = b.feltSummary;
        officialEventId = b.officialEventId;
        aliases = Collections.unmodifiableList(new ArrayList<>(b.aliases));
        origin = b.origin;
        durationMs = b.durationMs;
    }

    boolean isSeismic() {
        return MobileArgosProtocol.isSeismicKind(kind);
    }

    boolean isTsunami() {
        return "tsunami".equals(kind);
    }

    boolean isBrazil() {
        return "BR".equalsIgnoreCase(countryCode);
    }

    boolean located() {
        return Double.isFinite(latitude) && Double.isFinite(longitude)
                && Math.abs(latitude) <= 90 && Math.abs(longitude) <= 180
                && !(latitude == 0.0 && longitude == 0.0);
    }

    static final class Builder {
        String id = "";
        String kind = "earthquake";
        String version = "";
        String title = "";
        String detail = "";
        String state = "";
        long issuedAtEpochMs;
        long eventTimeEpochMs;
        boolean eligible = true;
        double magnitude = Double.NaN;
        double depthKm = Double.NaN;
        double latitude = Double.NaN;
        double longitude = Double.NaN;
        String countryCode = "";
        String source = "";
        String targetArea = "";
        String tsunamiSummary = "";
        String populationSummary = "";
        String nearbySummary = "";
        String feltSummary = "";
        String officialEventId = "";
        final List<String> aliases = new ArrayList<>();
        String origin = ORIGIN_FEED;
        long durationMs = MobileArgosProtocol.DEFAULT_DURATION_MS;

        MobileArgosEvent build() {
            return new MobileArgosEvent(this);
        }
    }
}
