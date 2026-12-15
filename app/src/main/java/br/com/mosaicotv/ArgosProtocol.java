package br.com.mosaicotv;

import java.util.Locale;
import java.util.Map;

/**
 * Contrato v1 Argos TV -> Mosaico (Fase 0 da integração "Argos cérebro,
 * Mosaico tela"). Classe pura, sem Android, para o parsing/validação e a
 * autenticação serem testáveis em teste unitário. O transporte
 * (Messenger/Bundle) mora em {@link ArgosEventSinkService}; o desenho,
 * em {@link ArgosEventPanel}.
 */
final class ArgosProtocol {
    static final int VERSION = 1;
    static final String ACTION = "br.com.mosaicotv.action.ARGOS_EVENT_SINK";
    static final String ARGOS_PACKAGE = "top.monitorglobal.tv.preview";
    /**
     * SHA-256 do certificado de assinatura do Argos TV, extraído do APK
     * oficial publicado (monitor-global-tv-1.0.214.apk em
     * monitorglobal.top, sha256 do APK conferindo com o manifesto
     * stable.json, cujo certificateSha256 é este mesmo valor). É dado
     * público do APK de release, não segredo. Se o Argos trocar de
     * certificado, atualizar aqui junto com o manifesto.
     */
    static final String ARGOS_CERT_SHA256 =
            "1e11295641c7701f909a73683eda7b9fefc62504a20730c5785bdfe22e0d5b82";

    // Argos -> Mosaico
    static final int MSG_HELLO = 1;
    static final int MSG_HEARTBEAT = 2;
    static final int MSG_SHOW_EVENT = 3;
    static final int MSG_HIDE_EVENT = 4;
    static final int MSG_BYE = 5;
    // Mosaico -> Argos
    static final int MSG_HELLO_ACK = 101;
    static final int MSG_HEARTBEAT_ACK = 102;
    static final int MSG_ACK_RECEIVED = 103;
    static final int MSG_ACK_SHOWING = 104;
    static final int MSG_ACK_DONE = 105;

    static final int CAPABILITY_L = 1;
    static final int CAPABILITY_OVERLAY = 2;
    static final int CAPABILITIES = CAPABILITY_L | CAPABILITY_OVERLAY;

    static final String REASON_FINISHED = "finished";
    static final String REASON_DISMISSED = "dismissed";
    static final String REASON_REPLACED = "replaced";
    static final String REASON_NOT_WATCHING = "not_watching";
    static final String REASON_HIDDEN = "hidden";
    static final String REASON_ERROR = "error";

    /** Duração vem do Argos; só saneamos extremos para nunca travar o L. */
    static final long MIN_DURATION_MS = 3_000L;
    static final long MAX_DURATION_MS = 180_000L;
    static final long DEFAULT_DURATION_MS = 15_000L;

    enum DisplayMode {
        L, OVERLAY;

        /** displayMode desconhecido/ausente vira tarja sobreposta, nunca L. */
        static DisplayMode parse(String raw) {
            return raw != null && "L".equalsIgnoreCase(raw.trim()) ? L : OVERLAY;
        }
    }

    /** Evento validado, pronto para desenhar. */
    static final class Event {
        final String eventId;
        final String title;
        final String detail;
        final String severity;
        final String category;
        final DisplayMode displayMode;
        final long durationMs;
        final long expiresAtEpochMs;

        Event(String eventId, String title, String detail, String severity,
              String category, DisplayMode displayMode, long durationMs,
              long expiresAtEpochMs) {
            this.eventId = eventId;
            this.title = title;
            this.detail = detail;
            this.severity = severity;
            this.category = category;
            this.displayMode = displayMode;
            this.durationMs = durationMs;
            this.expiresAtEpochMs = expiresAtEpochMs;
        }

        boolean squeezes() {
            return displayMode == DisplayMode.L;
        }

        /** Quanto tempo o painel fica, respeitando a validade do evento. */
        long visibleMs(long nowEpochMs) {
            long visible = durationMs;
            if (expiresAtEpochMs > 0) {
                visible = Math.min(visible, expiresAtEpochMs - nowEpochMs);
            }
            return visible;
        }

        boolean expired(long nowEpochMs) {
            return expiresAtEpochMs > 0 && expiresAtEpochMs <= nowEpochMs;
        }
    }

    /**
     * Valida o Bundle (já convertido para mapa) de um SHOW_EVENT.
     * Devolve null se faltar o essencial (eventId ou title); o chamador
     * responde ACK_DONE error. Texto é aparado e limitado para um evento
     * malformado não estourar o desenho da tarja.
     */
    static Event parseEvent(Map<String, Object> fields) {
        if (fields == null) return null;
        String eventId = text(fields.get("eventId"), 128);
        String title = text(fields.get("title"), 240);
        if (eventId.isEmpty() || title.isEmpty()) return null;
        long duration = number(fields.get("durationMs"), DEFAULT_DURATION_MS);
        duration = Math.max(MIN_DURATION_MS, Math.min(MAX_DURATION_MS, duration));
        return new Event(
                eventId,
                title,
                text(fields.get("detail"), 600),
                text(fields.get("severity"), 64),
                text(fields.get("category"), 64),
                DisplayMode.parse(text(fields.get("displayMode"), 16)),
                duration,
                number(fields.get("expiresAtEpochMs"), 0L));
    }

    /**
     * Autenticação de cada mensagem: o UID chamador tem de pertencer ao
     * pacote do Argos TV E o fingerprint do certificado dele tem de
     * conferir com o fixado. Pacote sozinho não basta (outro app pode
     * reusar o nome se o Argos não estiver instalado); fingerprint
     * sozinho também não.
     */
    static boolean isAuthorized(String[] callerPackages, String callerCertSha256) {
        if (callerPackages == null) return false;
        boolean packageMatches = false;
        for (String candidate : callerPackages) {
            if (ARGOS_PACKAGE.equals(candidate)) {
                packageMatches = true;
                break;
            }
        }
        if (!packageMatches) return false;
        return ARGOS_CERT_SHA256.equals(normalizeFingerprint(callerCertSha256));
    }

    /** Aceita hex com/sem ':' e qualquer caixa; devolve minúsculo sem ':'. */
    static String normalizeFingerprint(String raw) {
        if (raw == null) return "";
        return raw.replace(":", "").replace(" ", "")
                .toLowerCase(Locale.ROOT);
    }

    private static String text(Object value, int maxLength) {
        if (!(value instanceof String)) return "";
        String trimmed = ((String) value).trim();
        return trimmed.length() <= maxLength
                ? trimmed : trimmed.substring(0, maxLength);
    }

    private static long number(Object value, long fallback) {
        return value instanceof Number ? ((Number) value).longValue() : fallback;
    }

    private ArgosProtocol() {
    }
}
