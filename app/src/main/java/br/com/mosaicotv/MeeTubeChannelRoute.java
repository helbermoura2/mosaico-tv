package br.com.mosaicotv;

/**
 * Canal de teste da rota MeeTube (beta126, pedido do Helber em
 * 2026-12-20: "será que o meetube não ficaria melhor?" nos canais
 * do YouTube — testar num canal só antes de decidir pelos demais).
 *
 * O canal de teste é a TN da Argentina (id do catálogo "AR:TN",
 * live oficial do YouTube resolvida pelo snapshot como sempre).
 * Em tela cheia ela abre direto no MeeTube embutido, sem anúncio
 * e com o L do Argos, pelo deep link da página dele
 * (Shell.link -> castPlay). Todos os outros canais seguem no
 * player oficial em tile (YouTubeTilePlayer), sem mudança.
 *
 * No mosaico 2/3/4 e nas prévias (home/Canais) a TN continua no
 * player oficial: o MeeTube é um cliente inteiro de tela cheia —
 * numa quadra pequena os controles e a qualidade dele não cabem,
 * e o áudio da quadra é do mosaico. Expandir a quadra da TN para
 * tela cheia entra na rota MeeTube; voltar ao mosaico devolve a
 * quadra ao player oficial.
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
     * para a live/aparelho — o Mosaico não impõe teto aqui (o cap
     * de 720p é só dos tiles 2/3/4 do player nativo, DecodeCap).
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
