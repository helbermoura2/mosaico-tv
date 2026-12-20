package br.com.mosaicotv;

/**
 * Canal de teste da rota MeeTube (beta126, pedido do Helber em
 * 2026-12-20: "será que o meetube não ficaria melhor?" nos canais
 * do YouTube — testar num canal só antes de decidir pelos demais).
 *
 * O canal de teste é a TN da Argentina (id do catálogo "AR:TN",
 * live oficial do YouTube resolvida pelo snapshot como sempre).
 * Desde a beta128 ela toca pelo motor do MeeTube sem abrir o
 * aplicativo/página dele (pedido do Helber: "player do MeeTube
 * sem abrir o aplicativo dele"): resolução em Java como
 * visitante + motor nativo vendorizado, sem anúncio e com o L.
 * Vale em tela cheia, na quadra do mosaico 2/3/4 (teto 720p) e
 * na prévia grande "Continuar assistindo" da home (muda, sem
 * foco; Retomar reaproveita o mesmo player). Expandir a quadra
 * sobe o teto no mesmo motor. Todos os outros canais seguem no
 * player oficial em tile, sem mudança; falha do motor cai para
 * o oficial na mesma superfície, nunca abre a página.
 *
 * Classe pura, testável sem Android; quem sintoniza é a
 * MainActivity (startPlayer/tuneInternationalNews).
 */
final class MeeTubeChannelRoute {
    /** Id do catálogo da TN (Argentina), canal de teste. */
    static final String TEST_CHANNEL_ID = "AR:TN";

    private MeeTubeChannelRoute() {
    }

    /** true só para o canal de teste. */
    static boolean isTestChannel(String catalogId) {
        return TEST_CHANNEL_ID.equals(catalogId);
    }

    /**
     * A rota MeeTube vale para esta sintonia? Só o canal de teste,
     * só live oficial embutida (YouTube), só em tela cheia e nunca
     * numa superfície de prévia (home/Canais).
     */
    static boolean shouldRoute(String catalogId, boolean embedded,
                               boolean fullscreen, boolean previewSurface) {
        return isTestChannel(catalogId) && embedded && fullscreen
                && !previewSurface;
    }

    /**
     * A prévia grande da home ("Continuar assistindo") do canal de
     * teste também roda no motor (beta128): só ele, só live
     * oficial embutida.
     */
    static boolean shouldRouteHomePreview(String catalogId,
                                          boolean embedded) {
        return isTestChannel(catalogId) && embedded;
    }

    /** Quadra do mosaico 2/3/4 do canal de teste no motor. */
    static boolean shouldRouteTile(String catalogId,
                                   boolean embedded) {
        return isTestChannel(catalogId) && embedded;
    }

    /**
     * Link que a página do MeeTube abre direto no vídeo
     * (linkTarget dela aceita watch?v=). Id fora do formato de
     * vídeo do YouTube vira "" — sem link, o MeeTube abre na
     * página inicial dele, nunca num endereço inventado.
     */
    /**
     * Selo honesto do canal de teste: só afirma resolução que o
     * player nativo realmente decodificou (onVideoSizeChanged).
     * Sem tamanho conhecido, nenhum selo inventado. A qualidade em
     * tela cheia é a máxima real que a página do MeeTube escolher
     * para a live/aparelho — em tela cheia o motor não tem teto
     * do Mosaico; na quadra o teto é 720p, como os demais.
     */
    static String streamInfoLabel(int width, int height) {
        String described = StreamInfo.describe(width, height,
                "", "", 0, "", false, true);
        return described.isEmpty() ? "MeeTube · teste"
                : "MeeTube · teste · " + described;
    }

    static String watchUrl(String videoId) {
        return videoId != null && videoId.matches("[A-Za-z0-9_-]{11}")
                ? "https://www.youtube.com/watch?v=" + videoId
                : "";
    }
}
