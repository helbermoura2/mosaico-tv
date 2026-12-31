package br.com.mosaicotv.mobile;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Lógica pura da tela Canais em três colunas do celular (beta12),
 * igual à da TV adaptada ao toque: listas à esquerda, canais no
 * meio e player ao vivo à direita (pesos da TV: 1 / 1,55 / 2,05).
 * Em pé o player fica em cima e listas/canais dividem a largura
 * sem espremer. Reabre na lista do canal tocando (BrowserOpenTarget
 * da TV), busca dentro da lista, favoritos misturam as listas e
 * Mundo 2/TV Aberta nunca se misturam fora dos Favoritos.
 */
final class MobileChannelsLogic {

    // Pesos das três colunas na TV (ChannelBrowser.addColumn).
    static final float LISTS_WEIGHT = 1f;
    static final float CHANNELS_WEIGHT = 1.55f;
    static final float PLAYER_WEIGHT = 2.05f;
    /** Segurar Voltar mais de 1s em Canais vai à pesquisa (TV). */
    static final long BACK_LONG_MS = 1000L;

    enum TapAction {
        /** Toque sintoniza na quadra do áudio e fica em Canais. */
        TUNE,
        /** Toque no canal já tocando assiste em tela cheia. */
        WATCH_FULL
    }

    private MobileChannelsLogic() {}

    /**
     * Coluna de listas na ordem da TV: Favoritos, Gaules, TV
     * Aberta, Mundo 2, listas por país (ordem do catálogo) e
     * Minhas Listas por último. Nenhuma lista some, mesmo vazia:
     * a contagem honesta aparece na linha.
     */
    static List<String> lists(List<MobileCatalog.Channel> all) {
        List<String> catalog = MobileCatalog.collections(all);
        List<String> out = new ArrayList<>();
        addIfPresent(out, catalog, MobileCatalog.COL_FAVORITES);
        addIfPresent(out, catalog, MobileCatalog.COL_GAULES);
        addIfPresent(out, catalog, MobileCatalog.COL_TV_ABERTA);
        addIfPresent(out, catalog, MobileCatalog.COL_MUNDO2);
        for (String name : catalog) {
            if (!out.contains(name)
                    && !MobileCatalog.COL_CUSTOM.equals(name)) {
                out.add(name);
            }
        }
        addIfPresent(out, catalog, MobileCatalog.COL_CUSTOM);
        return out;
    }

    private static void addIfPresent(List<String> out,
                                     List<String> catalog, String name) {
        if (catalog.contains(name) && !out.contains(name)) out.add(name);
    }

    /** Quantos canais a lista tem (Favoritos conta os favoritos). */
    static int count(List<MobileCatalog.Channel> all, String list,
                     Set<String> favoriteIds) {
        return MobileCatalog.filter(all, list, favoriteIds, "").size();
    }

    /**
     * Qual lista Canais abre: a do canal tocando, nunca um padrão
     * fixo (defeito da TV de 2026-12-18). Vindo dos Favoritos abre
     * Favoritos; sem canal tocando vale a lista selecionada; lista
     * que sumiu do catálogo cai na TV Aberta, depois na primeira.
     */
    static String openList(String playingCollection, String selected,
                           List<String> lists, boolean fromFavorites) {
        if (lists == null || lists.isEmpty()) {
            return MobileCatalog.COL_TV_ABERTA;
        }
        if (fromFavorites && lists.contains(MobileCatalog.COL_FAVORITES)) {
            return MobileCatalog.COL_FAVORITES;
        }
        if (playingCollection != null
                && lists.contains(playingCollection)) {
            return playingCollection;
        }
        if (selected != null && lists.contains(selected)) return selected;
        if (lists.contains(MobileCatalog.COL_TV_ABERTA)) {
            return MobileCatalog.COL_TV_ABERTA;
        }
        return lists.get(0);
    }

    /** Linha do canal tocando na lista visível, -1 se não está nela. */
    static int playingIndex(List<MobileCatalog.Channel> visible,
                            String playingId) {
        if (visible == null || playingId == null) return -1;
        for (int i = 0; i < visible.size(); i++) {
            if (playingId.equals(visible.get(i).id)) return i;
        }
        return -1;
    }

    /**
     * Toque num canal: sintoniza na quadra do áudio e o player da
     * coluna mostra ao vivo; tocar de novo no canal que já está
     * tocando, com Canais aberto em paisagem, assiste em tela
     * cheia, como o segundo OK da TV abre o canal da prévia.
     */
    static TapAction tapAction(String tappedId, String playingId,
                               boolean channelsOpenLandscape) {
        if (channelsOpenLandscape && tappedId != null
                && tappedId.equals(playingId)) {
            return TapAction.WATCH_FULL;
        }
        return TapAction.TUNE;
    }

    /** Segurar Voltar >1s com Canais na frente foca a pesquisa. */
    static boolean shouldFocusSearch(boolean channelsVisible,
                                     long heldMs) {
        return channelsVisible && heldMs >= BACK_LONG_MS;
    }

    /** Status honesto da coluna de canais, sem número inventado. */
    static String statusText(String list, int visibleCount,
                             int totalCount, String query) {
        String q = query == null ? "" : query.trim();
        if (totalCount <= 0) {
            return MobileCatalog.COL_FAVORITES.equals(list)
                    ? "Nenhum favorito ainda · toque na estrela de um canal"
                    : "Nenhum canal nesta lista agora";
        }
        if (!q.isEmpty()) {
            return visibleCount == 0
                    ? "Nada para \"" + q + "\" nesta lista"
                    : visibleCount + " de " + totalCount
                            + " canais para \"" + q + "\"";
        }
        return totalCount == 1 ? "1 canal" : totalCount + " canais";
    }

    /** Rótulo da fonte na coluna do player, igual ao da TV. */
    static String sourceLabel(MobileCatalog.Channel channel) {
        if (channel == null) return "";
        String country = channel.country == null ? "" : channel.country;
        return country.isEmpty()
                ? channel.collection
                : channel.collection + "  ·  " + country;
    }
}
