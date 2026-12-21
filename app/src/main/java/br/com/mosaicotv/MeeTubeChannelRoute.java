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
     * Espera antes de tentar o motor de novo (beta133; sem teto
     * desde a beta135, quando o player oficial foi arrancado):
     * falha transitória de resolução/decoder/stream tenta de
     * novo com resolução fresca, nascendo na cabeça da live —
     * nada de atraso, nunca 12h atrás. Espera crescente com
     * teto de 60 s, para sempre enquanto a superfície estiver
     * na tela. Proteção (licença recusada) e live encerrada
     * não ganham nova tentativa no motor: quem chama cai para
     * o sinal HLS/DASH aprovado ou busca a live nova.
     */
    /**
     * Rota da tentativa (beta136, fotos do Helber com C5N/TN/A24
     * pretos na beta135): a primeira sintonia vai pelos formatos
     * numerados; se ela não entrega quadro, a seguinte vai pelo
     * manifesto HLS da mesma live resolvida (outra entrega do
     * mesmo motor, na borda da live, sem player oficial e sem
     * controles/propaganda dele), e assim alternando. Uma rota
     * recusada no aparelho nunca vira tela preta para sempre.
     */
    static boolean preferHlsOnAttempt(int attempt) {
        return attempt > 0 && attempt % 2 == 1;
    }

    /** Vigia do primeiro quadro (beta136): sem tocar nem
     * informar tamanho nesse prazo, a tentativa é refeita por
     * outra rota — nunca preto mudo esperando para sempre. */
    static final long FIRST_FRAME_WATCHDOG_MS = 8_000L;

    /**
     * Cliente de resolução da tentativa (beta137, fotos do
     * Helber com home/tela cheia presas em "Reconectando no
     * motor…" na beta136): alternar só formatos/HLS do mesmo
     * cliente repetia a mesma recusa no aparelho para sempre.
     * Cada tentativa começa por outro cliente oficial de
     * visitante (VISIONOS, IOS_PRODUCER/HLS, ANDROID, IOS) e
     * o resolvedor só entrega endereço provado com segmento
     * de verdade; cliente recusado cai para o próximo na
     * mesma sintonia, sem esperar o vigia.
     */
    static int resolverClientOnAttempt(int attempt) {
        return Math.floorMod(attempt, 4);
    }

    /**
     * Teto de altura da tentativa: se o decoder/superfície do
     * aparelho recusar a primeira sintonia, as seguintes
     * descem (720p, depois 480p) em vez de repetir a mesma
     * carga preta; tocando, expandir sobe de novo.
     */
    static int heightCapOnAttempt(int maxHeight, int attempt) {
        if (attempt >= 4) return Math.min(maxHeight, 480);
        if (attempt >= 2) return Math.min(maxHeight, 720);
        return maxHeight;
    }

    static long engineRetryDelayMs(String reason, int attempt) {
        if ("protection".equals(reason)
                || "live encerrada".equals(reason)
                || attempt < 0) return -1;
        if (attempt == 0) return 1_000L;
        if (attempt == 1) return 2_000L;
        if (attempt == 2) return 4_000L;
        if (attempt == 3) return 8_000L;
        return 15_000L;
    }

    /**
     * O player oficial do YouTube não existe mais no Mosaico
     * (beta135): id de vídeo do YouTube nunca abre embed
     * oficial em superfície nenhuma. Só o embed que não é do
     * YouTube (Dailymotion da Panamericana) segue no player
     * embutido de sempre.
     */
    static boolean officialEmbedAllowed(String videoId) {
        // Só o embed Dailymotion, com id de verdade depois do
        // prefixo: id vazio/nulo/qualquer outro não é embed
        // permitido (a negação simples deixava "" passar).
        return videoId != null
                && videoId.startsWith("dailymotion:")
                && videoId.length() > "dailymotion:".length();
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
