package br.com.mosaicotv.mobile;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Lógica pura da home "mosaico vivo" do celular (beta11), igual à
 * da TV adaptada ao toque: Retomar ao vivo em destaque com a sessão
 * salva e prateleiras de cards por coleção. Sem Android, para teste
 * unitário direto.
 *
 * Imagem do card, sem inventar nada: thumbnail oficial da live
 * (snapshot verificado da TV) primeiro, logo oficial do catálogo
 * como reserva e, sem nenhuma das duas, só as iniciais do nome
 * sobre o vidro fumê — nunca imagem gerada ou logo desenhado.
 */
final class MobileHomeLogic {

    /** Cards por prateleira; o resto abre em "Ver todos". */
    static final int SHELF_MAX_CARDS = 12;

    private MobileHomeLogic() {}

    /** Uma prateleira da home: título + cards na ordem da lista. */
    static final class Shelf {
        final String title;
        final List<MobileCatalog.Channel> cards;
        /** Total real da coleção (cards pode ser o recorte). */
        final int total;

        Shelf(String title, List<MobileCatalog.Channel> cards, int total) {
            this.title = title;
            this.cards = cards;
            this.total = total;
        }

        boolean hasMore() {
            return total > cards.size();
        }
    }

    /**
     * Prateleiras na ordem da tela Canais da TV: Favoritos primeiro
     * (só quando há favorito, como a TV mistura só neles), depois
     * Gaules, TV Aberta e Mundo 2. Listas por país e Minhas Listas
     * continuam na tela Canais; a home é o mosaico vivo, não o
     * catálogo inteiro repetido. Canal repetido entre coleções
     * (Canal Gov/Record News em TV Aberta e Mundo 2) aparece nas
     * duas, como na TV; dentro da mesma prateleira, uma vez só.
     */
    static List<Shelf> shelves(List<MobileCatalog.Channel> all,
                               Set<String> favoriteIds) {
        List<Shelf> out = new ArrayList<>();
        if (all == null || all.isEmpty()) return out;
        if (favoriteIds != null && !favoriteIds.isEmpty()) {
            List<MobileCatalog.Channel> favorites = new ArrayList<>();
            for (MobileCatalog.Channel c : all) {
                if (favoriteIds.contains(c.id)
                        && !containsId(favorites, c.id)) {
                    favorites.add(c);
                }
            }
            if (!favorites.isEmpty()) {
                out.add(shelf(MobileCatalog.COL_FAVORITES, favorites));
            }
        }
        String[] order = {
                MobileCatalog.COL_GAULES,
                MobileCatalog.COL_TV_ABERTA,
                MobileCatalog.COL_MUNDO2,
        };
        for (String collection : order) {
            List<MobileCatalog.Channel> members = new ArrayList<>();
            for (MobileCatalog.Channel c : all) {
                if (collection.equals(c.collection)
                        && !containsId(members, c.id)) {
                    members.add(c);
                }
            }
            if (!members.isEmpty()) {
                out.add(shelf(collection, members));
            }
        }
        return out;
    }

    private static Shelf shelf(String title,
                               List<MobileCatalog.Channel> members) {
        int total = members.size();
        List<MobileCatalog.Channel> cards = total <= SHELF_MAX_CARDS
                ? new ArrayList<>(members)
                : new ArrayList<>(members.subList(0, SHELF_MAX_CARDS));
        return new Shelf(title, cards, total);
    }

    private static boolean containsId(List<MobileCatalog.Channel> list,
                                      String id) {
        for (MobileCatalog.Channel c : list) {
            if (c.id.equals(id)) return true;
        }
        return false;
    }

    /**
     * Imagem oficial do card: thumbnail da live verificada (mapa do
     * snapshot da TV) ganha do logo do catálogo; sem as duas, vazio
     * e o card mostra só as iniciais. URL não http(s) nunca entra.
     */
    static String artworkFor(MobileCatalog.Channel channel,
                             Map<String, String> liveArtwork) {
        if (channel == null) return "";
        if (liveArtwork != null) {
            String thumb = liveArtwork.get(channel.id);
            if (isWebUrl(thumb)) return thumb;
        }
        return isWebUrl(channel.logoUrl) ? channel.logoUrl : "";
    }

    /** A imagem é thumbnail (preenche o card) ou logo (reserva)? */
    static boolean isThumbnail(String artworkUrl, String logoUrl) {
        return artworkUrl != null && !artworkUrl.isEmpty()
                && !artworkUrl.equals(logoUrl == null ? "" : logoUrl);
    }

    static boolean isWebUrl(String url) {
        return url != null
                && (url.startsWith("https://") || url.startsWith("http://"));
    }

    /** Iniciais do nome para o card sem imagem oficial (2 letras). */
    static String initials(String name) {
        if (name == null || name.trim().isEmpty()) return "TV";
        String trimmed = name.trim();
        int end = trimmed.offsetByCodePoints(0,
                Math.min(2, trimmed.codePointCount(0, trimmed.length())));
        return trimmed.substring(0, end).toUpperCase(Locale.ROOT);
    }

    /**
     * Resumo honesto da sessão salva para o Retomar: modo do
     * mosaico e os canais das quadras visíveis, na ordem. Sem
     * canal salvo, diz isso em vez de inventar um.
     */
    static String resumeSummary(int mode,
                                List<MobileCatalog.Channel> tiles,
                                int audioSlot) {
        List<String> names = new ArrayList<>();
        if (tiles != null) {
            for (int i = 0; i < tiles.size() && i < mode; i++) {
                MobileCatalog.Channel c = tiles.get(i);
                if (c != null && !c.name.trim().isEmpty()) {
                    names.add(c.name.trim());
                }
            }
        }
        if (names.isEmpty()) return "Nenhum canal salvo ainda";
        String modeLabel = mode <= 1 ? "1 tela" : "Mosaico " + mode + " telas";
        return modeLabel + " · " + String.join(" + ", names);
    }

    /** Canal em destaque do Retomar: o do áudio, ou o primeiro. */
    static MobileCatalog.Channel resumeChannel(
            List<MobileCatalog.Channel> tiles, int audioSlot, int mode) {
        if (tiles == null || tiles.isEmpty()) return null;
        if (audioSlot >= 0 && audioSlot < tiles.size()
                && audioSlot < mode && tiles.get(audioSlot) != null) {
            return tiles.get(audioSlot);
        }
        for (int i = 0; i < tiles.size() && i < mode; i++) {
            if (tiles.get(i) != null) return tiles.get(i);
        }
        return null;
    }

    /** Mapa id -> arte viva, só com URLs web (defesa na borda). */
    static Map<String, String> cleanArtwork(Map<String, String> raw) {
        Map<String, String> out = new LinkedHashMap<>();
        if (raw == null) return out;
        for (Map.Entry<String, String> e : raw.entrySet()) {
            if (e.getKey() != null && isWebUrl(e.getValue())) {
                out.put(e.getKey(), e.getValue());
            }
        }
        return out;
    }
}
