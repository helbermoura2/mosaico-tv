package br.com.mosaicotv;

/**
 * Todos os canais do YouTube no motor do MeeTube (beta129,
 * decisão do Helber em 2026-12-20 depois da prova da TN:
 * "vamos colocar todos com o motor do meetube").
 *
 * Live oficial do YouTube resolvida pelo snapshot toca pelo
 * motor do MeeTube sem abrir o aplicativo/página dele:
 * resolução em Java como visitante + motor nativo vendorizado,
 * sem anúncio e com o L. Vale em tela cheia, na quadra do
 * mosaico 2/3/4 (teto 720p), na prévia grande "Continuar
 * assistindo" da home (muda, sem foco; Retomar reaproveita o
 * mesmo player) e na prévia de Canais (muda). Expandir a
 * quadra sobe o teto no mesmo motor. Canal com sinal HLS/DASH
 * aprovado ou embed que não é do YouTube (Dailymotion) segue
 * no player de sempre; falha do motor cai para o player
 * oficial na mesma superfície, nunca abre a página nem deixa
 * tela morta. O botão YouTube da home continua abrindo a
 * página do MeeTube, com mini player e volta ao vídeo.
 *
 * Classe pura, testável sem Android; quem sintoniza é a
 * MainActivity (startPlayer/tuneInternationalNews).
 */
final class MeeTubeChannelRoute {
    private MeeTubeChannelRoute() {
    }

    /** true só para id de vídeo do YouTube (11 caracteres). */
    static boolean isYouTubeVideoId(String videoId) {
        return videoId != null
                && videoId.matches("[A-Za-z0-9_-]{11}");
    }

    /**
     * A rota MeeTube vale para esta sintonia? Toda live oficial
     * embutida do YouTube, em tela cheia e nunca numa superfície
     * de prévia (home/Canais têm rota própria, muda).
     */
    static boolean shouldRoute(String videoId, boolean embedded,
                               boolean fullscreen, boolean previewSurface) {
        return embedded && isYouTubeVideoId(videoId) && fullscreen
                && !previewSurface;
    }

    /** Prévia grande da home ("Continuar assistindo") no motor. */
    static boolean shouldRouteHomePreview(String videoId,
                                          boolean embedded) {
        return embedded && isYouTubeVideoId(videoId);
    }

    /** Quadra do mosaico 2/3/4 no motor, teto 720p. */
    static boolean shouldRouteTile(String videoId,
                                   boolean embedded) {
        return embedded && isYouTubeVideoId(videoId);
    }

    /**
     * Espera antes de tentar o motor de novo (beta133, foto do
     * Helber com a TN no oficial dentro do mosaico 4): falha
     * transitória de resolução/decoder/stream não pode virar
     * player oficial para sempre. Proteção (licença recusada)
     * e live encerrada não ganham nova tentativa no motor.
     * attempt 0/1 -> 3 s/8 s; depois, reserva oficial.
     */
    static long engineRetryDelayMs(String reason, int attempt) {
        if ("protection".equals(reason)
                || "live encerrada".equals(reason)
                || attempt < 0 || attempt > 1) return -1;
        return attempt == 0 ? 3_000L : 8_000L;
    }

    /**
     * Quadra/tela cheia que caiu na reserva oficial volta ao
     * motor: sem falha registrada (rota perdida atrás da
     * home/Canais ou vinda da prévia) volta na hora; com falha
     * na mesma live, espera o resfriamento e desiste após
     * quatro quedas seguidas, sem loop de tela preta.
     */
    static boolean shouldReturnToEngine(boolean officialPlayer,
                                        boolean routeApplies,
                                        boolean sameFailedVideo,
                                        int failures,
                                        long elapsedSinceFailureMs) {
        if (!officialPlayer || !routeApplies) return false;
        if (!sameFailedVideo || failures <= 0) return true;
        return failures < 4 && elapsedSinceFailureMs >= 45_000L;
    }

    /** Prévia de Canais (3 colunas) no motor, muda. */
    static boolean shouldRouteBrowserPreview(String videoId,
                                             boolean embedded) {
        return embedded && isYouTubeVideoId(videoId);
    }

    /**
     * Selo honesto: só afirma resolução que o player nativo
     * realmente decodificou (onVideoSizeChanged). Sem tamanho
     * conhecido, nenhum selo inventado. Em tela cheia o motor
     * não tem teto do Mosaico; na quadra o teto é 720p.
     */
    static String streamInfoLabel(int width, int height) {
        String described = StreamInfo.describe(width, height,
                "", "", 0, "", false, true);
        return described.isEmpty() ? "MeeTube"
                : "MeeTube · " + described;
    }

    /**
     * Link que a página do MeeTube abre direto no vídeo
     * (linkTarget dela aceita watch?v=). Id fora do formato de
     * vídeo do YouTube vira "" — sem link, o MeeTube abre na
     * página inicial dele, nunca num endereço inventado.
     */
    static String watchUrl(String videoId) {
        return isYouTubeVideoId(videoId)
                ? "https://www.youtube.com/watch?v=" + videoId
                : "";
    }
}
