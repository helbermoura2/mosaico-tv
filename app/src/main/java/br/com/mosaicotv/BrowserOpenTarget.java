package br.com.mosaicotv;

/**
 * Qual lista a tela Canais abre: a lista do canal tocando,
 * nunca um padrão fixo (defeito relatado 2026-12-18: voltava
 * sempre p/ a lista de Portugal — a fonte restaurada não
 * casava por identidade com as fontes carregadas e caía na
 * primeira lista). Decisão pura, testável; MainActivity só
 * fornece os índices resolvidos por URL/país.
 */
final class BrowserOpenTarget {
    private BrowserOpenTarget() {
    }

    static final int RECENT = 0;
    static final int FAVORITES = 1;

    /**
     * A fonte do canal tocando pode ir para a decisão de
     * abertura? Fontes fixas do app (Kick, notícias,
     * IPTV-org mundial agrupada por país) não vivem na
     * lista de fontes IPTV do usuário — descartá-las aqui
     * e cair na primeira lista foi o defeito da foto de
     * 2026-12-18 (Gaules Kick tocando, Canais abriu em
     * Portugal): a decisão nunca viu a fonte Kick.
     * Fonte IPTV só fica se ainda existir nas listas;
     * fonte apagada/desconhecida não fica (abre Recentes,
     * nunca a primeira lista).
     */
    static boolean keepsPlayingSource(String sourceUrl,
                                      boolean inSources) {
        String url = sourceUrl == null ? "" : sourceUrl;
        if (url.isEmpty()) return false;
        if (url.startsWith("news:")) return true;
        if (KickLive.GAULES.equals(url)) return true;
        if (CountryChannels.WORLD_URL.equals(url)) return true;
        return inSources;
    }

    /**
     * @param fromFavorites canal veio dos favoritos
     * @param sourceUrl URL da fonte do canal tocando ("" sem)
     * @param sourceIndex índice da fonte nas listas IPTV
     *        resolvido por URL, -1 se não é lista IPTV
     * @param countryIndex índice da coleção do país do canal
     *        (internacional ou agrupado por país), -1 sem
     * @param gaulesCollection índice da coleção Gaules
     * @param playingCountry canal tocando veio da coleção
     *        de país (ordem de país ativa)
     * @param mundo2Collection índice da coleção "Mundo 2"
     * @param playingMundo2 canal tocando é da lista Mundo 2
     *        (expansão separada, 2026-12-21): Canais reabre
     *        nela, nunca na lista do país dele
     */
    static int initialCollection(boolean fromFavorites,
                                 String sourceUrl,
                                 int sourceIndex,
                                 int countryIndex,
                                 int gaulesCollection,
                                 boolean playingCountry,
                                 int mundo2Collection,
                                 boolean playingMundo2) {
        return initialCollection(fromFavorites, sourceUrl, sourceIndex,
                countryIndex, gaulesCollection, playingCountry,
                mundo2Collection, playingMundo2, -1, false);
    }

    static int initialCollection(boolean fromFavorites,
                                 String sourceUrl,
                                 int sourceIndex,
                                 int countryIndex,
                                 int gaulesCollection,
                                 boolean playingCountry,
                                 int mundo2Collection,
                                 boolean playingMundo2,
                                 int tvAbertaCollection,
                                 boolean playingTvAberta) {
        if (fromFavorites) return FAVORITES;
        String url = sourceUrl == null ? "" : sourceUrl;
        if (url.startsWith("news:")) {
            String id = url.substring("news:".length());
            if (GaulesChannels.isGaulesId(id)) {
                return gaulesCollection;
            }
            if (playingTvAberta && tvAbertaCollection >= 0)
                return tvAbertaCollection;
            if (playingMundo2) return mundo2Collection;
            if (countryIndex >= 0) return countryIndex;
        }
        if (KickLive.GAULES.equals(url)) return gaulesCollection;
        if (playingCountry && countryIndex >= 0) {
            return countryIndex;
        }
        if (sourceIndex >= 0) return sourceIndex + 2;
        if (countryIndex >= 0) return countryIndex;
        return RECENT;
    }
}
