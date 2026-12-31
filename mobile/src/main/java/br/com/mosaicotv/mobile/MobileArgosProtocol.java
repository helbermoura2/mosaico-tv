package br.com.mosaicotv.mobile;

import java.util.Collection;
import java.util.Locale;
import java.util.Map;

/**
 * Contrato Argos (app do celular) -> Mosaico Mobile. Mesmo desenho do
 * contrato Argos TV -> Mosaico TV (ArgosProtocol do :app /
 * MosaicoProtocol do android-tv): bind explícito na ACTION abaixo,
 * Messenger, códigos de mensagem iguais e autenticação de cada
 * mensagem por pacote + SHA-256 do certificado de quem envia.
 * Conjunto inteiro igual ao da TV (beta14, ordem do Helber em
 * 2026-12-30: "Quero o celular igual ao da tv"): além dos tipos
 * legados do Argos celular (sismo/tsunami de push e feed, chuva,
 * tempo e resumo diário de aviso), o SHOW_EVENT aceita TODAS as
 * categorias da TV com os campos opcionais inteiros do fio da TV
 * (category/severity/expiresAtEpochMs + campos por rota), que o
 * parse oficial da TV valida na TvArgosBridge — nenhuma rota que
 * o Argos já decidiu avisar é recusada aqui. EVENT_FRAME traz o
 * frame de radar/mapa animado tardio, como na TV. Todos entram
 * na mesma fila serial, um de cada vez pelo tempo inteiro, sem
 * atropelar nem repetir; ACK_SHOWING só no primeiro quadro de
 * verdade em primeiro plano (narração casada do Argos), ACK_DONE
 * no fim do tempo inteiro de cada um.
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
    /** Frame de radar/mapa tardio do evento (igual à TV, sem ack). */
    static final int MSG_EVENT_FRAME = 6;
    // Mosaico Mobile -> Argos
    static final int MSG_HELLO_ACK = 101;
    static final int MSG_HEARTBEAT_ACK = 102;
    static final int MSG_ACK_RECEIVED = 103;
    static final int MSG_ACK_SHOWING = 104;
    static final int MSG_ACK_DONE = 105;

    static final int CAPABILITY_L = 1;
    static final int CAPABILITY_OVERLAY = 2;
    static final int CAPABILITY_OFFICIAL_TARJA = 4;
    static final int CAPABILITY_OFFICIAL_MAP = 8;
    static final int CAPABILITY_RADAR_FRAME = 16;
    /** Fila serial + tudo em L no host, igual à TV (bit 32). */
    static final int CAPABILITY_SERIAL_ALL_L = 32;
    static final int CAP_MAP_SEQUENCE = 64;

    static final String REASON_FINISHED = "finished";
    static final String REASON_DISMISSED = "dismissed";
    static final String REASON_NOT_WATCHING = "not_watching";
    static final String REASON_HIDDEN = "hidden";
    static final String REASON_ERROR = "error";
    /** Já exibido (pelo feed próprio ou por envio anterior): sem fallback. */
    static final String REASON_DUPLICATE = "duplicate";

    // Tempos iguais aos da TV (ArgosProtocol): o durationMs que
    // chega é o tempo inteiro de presença, contado da exibição
    // confirmada; piso de sanidade 3 s, teto de sanidade 15 min
    // (nenhuma categoria real alcança) e Defesa Civil no máximo
    // ~17 s. Cell broadcast tem tempo próprio de 20 s, que vem do
    // Argos e não é cortado aqui. O padrão legado do celular
    // (25 s, sempre mandado pelo remetente) fica só para aviso
    // sem durationMs.
    static final long MIN_DURATION_MS = 3_000L;
    static final long MAX_DURATION_MS = 900_000L;
    static final long DEFAULT_DURATION_MS = 25_000L;
    static final long CIVIL_MAX_MS = 17_000L;

    private MobileArgosProtocol() {
    }

    static int capabilities(boolean officialTarja) {
        return CAPABILITY_L | CAPABILITY_OVERLAY | CAPABILITY_SERIAL_ALL_L
                | (officialTarja ? CAPABILITY_OFFICIAL_TARJA
                        | CAPABILITY_OFFICIAL_MAP | CAPABILITY_RADAR_FRAME
                        | CAP_MAP_SEQUENCE : 0);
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

    /** Tipos legados que o Argos celular envia (sem category). */
    static boolean isSupportedKind(String kind) {
        return "earthquake".equals(kind) || "tsunami".equals(kind)
                || "rain".equals(kind) || "weather".equals(kind)
                || "daily".equals(kind);
    }

    /**
     * Categorias do conjunto inteiro da TV (ArgosTarjaAdapter.
     * route): toda rota que a TV desenha em L entra aqui igual.
     * Categoria desconhecida também entra (reserva fiel em L,
     * como na TV) — quem barra é só a falta do essencial
     * (eventId/título), nunca a categoria.
     */
    static boolean isTvCategory(String category) {
        if (category == null) return false;
        switch (category.trim().toLowerCase(Locale.ROOT)) {
            case "breaking_news":
            case "earthquake":
            case "tsunami":
            case "brazil_earthquake":
            case "regional_earthquake":
            case "civil_defense":
            case "civil_phone":
            case "civil_replay":
            case "civil_phone_replay":
            case "rain":
            case "weather":
            case "temperature":
            case "temperatura":
            case "heat":
            case "storm_hail":
            case "storm_potential":
            case "storm_observation":
            case "market":
            case "summary":
            case "cge":
            case "daily_weather":
            case "voice":
            case "satellite":
            case "market_pending":
                return true;
            default:
                return false;
        }
    }

    /** Rotas sísmicas da TV (tarja oficial sísmica/Brasil/regional). */
    static boolean isSeismicCategory(String category) {
        if (category == null) return false;
        switch (category.trim().toLowerCase(Locale.ROOT)) {
            case "breaking_news":
            case "earthquake":
            case "tsunami":
            case "brazil_earthquake":
            case "regional_earthquake":
                return true;
            default:
                return false;
        }
    }

    /** Defesa Civil (CAP severo/extremo) com teto de ~17 s. */
    static boolean isCivilCategory(String category) {
        return "civil_defense".equals(category)
                || "civil_replay".equals(category);
    }

    /** Cell broadcast: tempo próprio (20 s do Argos), uma vez só. */
    static boolean isCellCategory(String category) {
        return "civil_phone".equals(category)
                || "civil_phone_replay".equals(category);
    }

    /** Severo/extremo que sempre aparece uma vez só, som imediato. */
    static boolean isSevereCategory(String category, String severity) {
        return isCivilCategory(category) || isCellCategory(category)
                || "Extreme".equalsIgnoreCase(severity == null ? "" : severity)
                || "Severe".equalsIgnoreCase(severity == null ? "" : severity);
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
     * SHOW_EVENT -> evento. Com category (conjunto inteiro da TV),
     * o essencial é o mesmo da TV (eventId + título; validade de
     * chegada em expiresAtEpochMs) e os campos crus do fio ficam
     * guardados para o parse oficial da TV montar a rota inteira.
     * Sem category, vale o contrato legado do Argos celular (tipo
     * aceito + horário real). Null quando falta o essencial —
     * evento incompleto nunca vira tarja com dado inventado.
     */
    static MobileArgosEvent parseEvent(Map<String, Object> fields) {
        if (fields == null) return null;
        String id = text(fields.get("eventId"), 200);
        String kind = text(fields.get("kind"), 32).toLowerCase(Locale.ROOT);
        String category = text(fields.get("category"), 48)
                .toLowerCase(Locale.ROOT);
        String title = text(fields.get("title"), 240);
        long issuedAt = epoch(fields.get("issuedAtEpochMs"));
        long eventTime = epoch(fields.get("eventTimeEpochMs"));
        if (id.isEmpty() || title.isEmpty()) return null;
        if (category.isEmpty()) {
            if (!isSupportedKind(kind)) return null;
            if (eventTime <= 0 && issuedAt <= 0) return null;
        } else if (kind.isEmpty()) {
            // Categoria da TV sem kind sísmico: o kind do envelope
            // é a própria categoria (dedupe/lateral), sem inventar
            // página sísmica para rota que não é sísmica.
            kind = isSeismicCategory(category)
                    ? ("tsunami".equals(category) ? "tsunami" : "earthquake")
                    : category;
        }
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
        // Latitude/longitude do fio da TV (originLatitude/
        // originLongitude) valem quando o legado não veio.
        if (!Double.isFinite(b.latitude)) {
            b.latitude = decimal(fields.get("originLatitude"), -90.0, 90.0);
        }
        if (!Double.isFinite(b.longitude)) {
            b.longitude = decimal(fields.get("originLongitude"), -180.0, 180.0);
        }
        b.origin = MobileArgosEvent.ORIGIN_ARGOS_APP;
        b.category = category;
        b.severity = text(fields.get("severity"), 32);
        b.expiresAtEpochMs = epoch(fields.get("expiresAtEpochMs"));
        b.fields = new java.util.HashMap<>(fields);
        b.durationMs = cappedDuration(category,
                number(fields.get("durationMs"), DEFAULT_DURATION_MS));
        return b.build();
    }

    static long cappedDuration(long durationMs) {
        return cappedDuration("", durationMs);
    }

    /** Tempo inteiro da TV: sanidade 3 s..15 min, civil até ~17 s. */
    static long cappedDuration(String category, long durationMs) {
        if (durationMs <= 0) durationMs = DEFAULT_DURATION_MS;
        long capped = Math.max(MIN_DURATION_MS,
                Math.min(MAX_DURATION_MS, durationMs));
        if (isCivilCategory(category)) {
            capped = Math.min(CIVIL_MAX_MS, capped);
        }
        return capped;
    }

    /**
     * Categoria da TV para o aviso legado do Argos celular (sem
     * category no fio): sismo no Brasil vira a tarja SISMO NO
     * BRASIL, tempo vai para a rota TEMPERATURA da TV (nunca
     * PREVISÃO: foto 2026-12-31 01h00, boletim horário caindo
     * em daily_weather sem temperatura), resumo diário sem a
     * lista do resumo cai na reserva fiel da rota summary e os
     * demais vão para a rota homônima da TV.
     */
    static String legacyCategory(MobileArgosEvent e) {
        if (e.hasCategory()) return e.category;
        switch (e.kind) {
            case "earthquake":
                return e.isBrazil() ? "brazil_earthquake" : "earthquake";
            case "tsunami":
                return "tsunami";
            case "rain":
                return "rain";
            case "weather":
                return "weather";
            case "daily":
                return "summary";
            default:
                return e.kind;
        }
    }

    /**
     * Campos do fio da TV para um evento do envelope (legado do
     * celular, feed próprio ou replay USGS): com category, os
     * campos crus que chegaram; sem ela, a tradução fiel do
     * envelope para a categoria da TV, só com dado real dele.
     * Quem valida/monta é o parse oficial da TV.
     */
    static Map<String, Object> tvFields(MobileArgosEvent e) {
        if (e.hasCategory() && !e.fields.isEmpty()) {
            return new java.util.HashMap<>(e.fields);
        }
        Map<String, Object> f = new java.util.HashMap<>();
        String category = legacyCategory(e);
        f.put("eventId", e.id);
        f.put("title", e.title);
        f.put("detail", e.detail);
        f.put("category", category);
        f.put("severity", e.severity);
        f.put("displayMode", "L");
        f.put("durationMs", e.durationMs);
        if (e.expiresAtEpochMs > 0) {
            f.put("expiresAtEpochMs", e.expiresAtEpochMs);
        }
        f.put("kind", e.isTsunami() ? "tsunami"
                : e.isSeismic() ? "earthquake" : "");
        f.put("state", e.state);
        f.put("source", e.source);
        f.put("countryCode", e.countryCode);
        f.put("targetArea", e.targetArea);
        f.put("tsunamiSummary", e.tsunamiSummary);
        f.put("populationSummary", e.populationSummary);
        f.put("nearbySummary", e.nearbySummary);
        f.put("feltSummary", e.feltSummary);
        f.put("officialEventId", e.officialEventId);
        if (!e.aliases.isEmpty()) {
            f.put("aliases", e.aliases.toArray(new String[0]));
        }
        if (Double.isFinite(e.magnitude)) f.put("magnitude", e.magnitude);
        if (Double.isFinite(e.depthKm)) f.put("depthKm", e.depthKm);
        if (e.located()) {
            f.put("originLatitude", e.latitude);
            f.put("originLongitude", e.longitude);
        }
        if (e.issuedAtEpochMs > 0) {
            f.put("issuedAtEpochMs", e.issuedAtEpochMs);
        }
        if (e.eventTimeEpochMs > 0) {
            f.put("eventTimeEpochMs", e.eventTimeEpochMs);
        }
        if ("daily_weather".equals(category)) {
            f.put("infoKind", "daily_weather");
            f.put("infoTitle", e.title);
            f.put("infoDetail", e.detail);
        }
        if ("weather".equals(category) || "temperature".equals(category)) {
            // Rota TEMPERATURA da TV: título/detalhe reais do
            // boletim vão como info fiel, sem infoKind — nunca
            // previsão (daily_weather) para o boletim horário.
            f.put("infoTitle", e.title);
            f.put("infoDetail", e.detail);
        }
        if ("rain".equals(category)) {
            f.put("rainTitle", e.title);
            if (e.issuedAtEpochMs > 0) {
                f.put("rainAtEpochMs", e.issuedAtEpochMs);
            }
        }
        return f;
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
