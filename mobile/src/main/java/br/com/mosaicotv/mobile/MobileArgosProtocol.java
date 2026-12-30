package br.com.mosaicotv.mobile;

import java.util.Collection;
import java.util.Locale;
import java.util.Map;

/**
 * Contrato Argos (app do celular) -> Mosaico Mobile. Mesmo desenho do
 * contrato Argos TV -> Mosaico TV (ArgosProtocol do :app /
 * MosaicoProtocol do android-tv): bind explícito na ACTION abaixo,
 * Messenger, códigos de mensagem iguais e autenticação de cada
 * mensagem por pacote + SHA-256 do certificado de quem envia. Tipos
 * aceitos, decisão consciente registrada em 2026-12-30: sismo e
 * tsunami (push e feed do Argos celular) e chuva, tempo e resumo
 * diário (avisos do Argos celular) — nada que o Argos já decidiu
 * avisar é recusado aqui; todos entram na mesma fila serial do
 * Mosaico Mobile, um de cada vez, sem atropelar nem repetir. Sem
 * quadros de mapa.
 *
 * Classe pura (sem android.*) para os testes de unidade.
 */
final class MobileArgosProtocol {
    static final int VERSION = 1;
    static final String ACTION = "br.com.mosaicotv.mobile.action.ARGOS_EVENT_SINK";

    /**
     * Pacotes do app Argos Orbis do celular: o distribuído
     * (mobile-preview/mobile-stable publicam top.monitorglobal.mobile.dev)
     * e o id de release do build.gradle do android-mobile.
     */
    static final String[] ARGOS_PACKAGES = {
            "top.monitorglobal.mobile.dev",
            "top.monitorglobal.mobile",
    };

    /**
     * SHA-256 do certificado de assinatura do Argos Orbis celular,
     * campo certificateSha256 dos manifestos públicos mobile-update.json
     * das releases mobile-preview e mobile-stable do Monitor-Global
     * (conferido em 2026-12-30). Dado público do APK, não segredo. Se o
     * Argos trocar de certificado, atualizar aqui junto com o manifesto.
     */
    static final String ARGOS_CERT_SHA256 =
            "088c3e39c0070e947ab05a3bbed26aa7e63bda7f0f3fb02bac1a09ddbaae11a1";

    // Argos -> Mosaico Mobile
    static final int MSG_HELLO = 1;
    static final int MSG_HEARTBEAT = 2;
    static final int MSG_SHOW_EVENT = 3;
    static final int MSG_HIDE_EVENT = 4;
    static final int MSG_BYE = 5;
    // Mosaico Mobile -> Argos
    static final int MSG_HELLO_ACK = 101;
    static final int MSG_HEARTBEAT_ACK = 102;
    static final int MSG_ACK_RECEIVED = 103;
    static final int MSG_ACK_SHOWING = 104;
    static final int MSG_ACK_DONE = 105;

    static final int CAPABILITY_L = 1;
    static final int CAPABILITY_OVERLAY = 2;
    static final int CAPABILITY_OFFICIAL_TARJA = 4;

    static final String REASON_FINISHED = "finished";
    static final String REASON_DISMISSED = "dismissed";
    static final String REASON_NOT_WATCHING = "not_watching";
    static final String REASON_HIDDEN = "hidden";
    static final String REASON_ERROR = "error";
    /** Já exibido (pelo feed próprio ou por envio anterior): sem fallback. */
    static final String REASON_DUPLICATE = "duplicate";

    static final long MIN_DURATION_MS = 5_000L;
    static final long MAX_DURATION_MS = 120_000L;
    static final long DEFAULT_DURATION_MS = 25_000L;

    private MobileArgosProtocol() {
    }

    static int capabilities(boolean officialTarja) {
        return CAPABILITY_L | CAPABILITY_OVERLAY
                | (officialTarja ? CAPABILITY_OFFICIAL_TARJA : 0);
    }

    /** Pacote do Argos celular E certificado conferindo; um só não basta. */
    static boolean isAuthorized(String[] callerPackages, String callerCertSha256) {
        if (callerPackages == null) return false;
        boolean packageMatches = false;
        for (String candidate : callerPackages) {
            if (isArgosPackage(candidate)) {
                packageMatches = true;
                break;
            }
        }
        if (!packageMatches) return false;
        return ARGOS_CERT_SHA256.equals(normalizeFingerprint(callerCertSha256));
    }

    /** Tipos que o Argos celular envia e o Mosaico Mobile mostra. */
    static boolean isSupportedKind(String kind) {
        return "earthquake".equals(kind) || "tsunami".equals(kind)
                || "rain".equals(kind) || "weather".equals(kind)
                || "daily".equals(kind);
    }

    /** Sismo/tsunami usam a tarja oficial sísmica; os demais, a reserva. */
    static boolean isSeismicKind(String kind) {
        return "earthquake".equals(kind) || "tsunami".equals(kind);
    }

    static boolean isArgosPackage(String candidate) {
        if (candidate == null) return false;
        for (String known : ARGOS_PACKAGES) {
            if (known.equals(candidate)) return true;
        }
        return false;
    }

    /** Aceita hex com/sem ':' e qualquer caixa; devolve minúsculo sem ':'. */
    static String normalizeFingerprint(String raw) {
        if (raw == null) return "";
        return raw.replace(":", "").replace(" ", "").toLowerCase(Locale.ROOT);
    }

    /**
     * SHOW_EVENT -> evento. Null quando falta o essencial (id, tipo
     * aceito, título, horário real) — evento incompleto nunca vira
     * tarja com dado inventado.
     */
    static MobileArgosEvent parseEvent(Map<String, Object> fields) {
        if (fields == null) return null;
        String id = text(fields.get("eventId"), 200);
        String kind = text(fields.get("kind"), 32).toLowerCase(Locale.ROOT);
        String title = text(fields.get("title"), 240);
        long issuedAt = epoch(fields.get("issuedAtEpochMs"));
        long eventTime = epoch(fields.get("eventTimeEpochMs"));
        if (id.isEmpty() || title.isEmpty()) return null;
        if (!isSupportedKind(kind)) return null;
        if (eventTime <= 0 && issuedAt <= 0) return null;
        MobileArgosEvent.Builder b = new MobileArgosEvent.Builder();
        b.id = id;
        b.kind = kind;
        b.version = text(fields.get("version"), 400);
        b.title = title;
        b.detail = text(fields.get("detail"), 1400);
        b.state = text(fields.get("state"), 64);
        b.issuedAtEpochMs = issuedAt > 0 ? issuedAt : eventTime;
        b.eventTimeEpochMs = eventTime > 0 ? eventTime : issuedAt;
        b.eligible = !Boolean.FALSE.equals(fields.get("eligible"));
        b.magnitude = decimal(fields.get("magnitude"), -2.0, 10.5);
        b.depthKm = decimal(fields.get("depthKm"), -10.0, 800.0);
        b.latitude = decimal(fields.get("latitude"), -90.0, 90.0);
        b.longitude = decimal(fields.get("longitude"), -180.0, 180.0);
        b.countryCode = text(fields.get("countryCode"), 8);
        b.source = text(fields.get("source"), 160);
        b.targetArea = text(fields.get("targetArea"), 200);
        b.tsunamiSummary = text(fields.get("tsunamiSummary"), 320);
        b.populationSummary = text(fields.get("populationSummary"), 320);
        b.nearbySummary = text(fields.get("nearbySummary"), 320);
        b.feltSummary = text(fields.get("feltSummary"), 320);
        b.officialEventId = text(fields.get("officialEventId"), 200);
        Object aliases = fields.get("aliases");
        if (aliases instanceof Collection) {
            for (Object alias : (Collection<?>) aliases) {
                addAlias(b, alias);
            }
        } else if (aliases instanceof Object[]) {
            for (Object alias : (Object[]) aliases) {
                addAlias(b, alias);
            }
        }
        b.origin = MobileArgosEvent.ORIGIN_ARGOS_APP;
        b.durationMs = cappedDuration(number(fields.get("durationMs"), DEFAULT_DURATION_MS));
        return b.build();
    }

    static long cappedDuration(long durationMs) {
        if (durationMs <= 0) return DEFAULT_DURATION_MS;
        return Math.max(MIN_DURATION_MS, Math.min(MAX_DURATION_MS, durationMs));
    }

    private static void addAlias(MobileArgosEvent.Builder b, Object alias) {
        String value = text(alias, 200);
        if (!value.isEmpty() && b.aliases.size() < 12) b.aliases.add(value);
    }

    static String text(Object value, int maxLength) {
        if (!(value instanceof String)) return "";
        StringBuilder out = new StringBuilder();
        String raw = ((String) value).trim();
        for (int i = 0; i < raw.length() && out.length() < maxLength; i++) {
            char c = raw.charAt(i);
            if (c == '\n' || c == '\t') {
                out.append(' ');
            } else if (!Character.isISOControl(c)) {
                out.append(c);
            }
        }
        return out.toString().trim();
    }

    static double decimal(Object value, double min, double max) {
        double parsed;
        if (value instanceof Number) {
            parsed = ((Number) value).doubleValue();
        } else {
            return Double.NaN;
        }
        if (!Double.isFinite(parsed) || parsed < min || parsed > max) return Double.NaN;
        return parsed;
    }

    static long epoch(Object value) {
        long parsed = number(value, 0L);
        // 2000-01-01 .. 2100-01-01: fora disso não é horário real.
        return parsed >= 946_684_800_000L && parsed <= 4_102_444_800_000L ? parsed : 0L;
    }

    static long number(Object value, long fallback) {
        if (value instanceof Long || value instanceof Integer) {
            return ((Number) value).longValue();
        }
        if (value instanceof Double || value instanceof Float) {
            double d = ((Number) value).doubleValue();
            return Double.isFinite(d) ? (long) d : fallback;
        }
        return fallback;
    }
}
