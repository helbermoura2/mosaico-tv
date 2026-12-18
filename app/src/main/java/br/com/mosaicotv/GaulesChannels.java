package br.com.mosaicotv;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Os três Gaules do Mosaico (beta109, pedido do Helber:
 * "Fecha o ciclo dos 3 Gaules"): Kick (fonte fixa do app,
 * KickLive) + os dois YouTube do catálogo de notícias
 * (BR:Gaules, a live "Gaules 24", e BR:Gaules 1, a live
 * principal). Só no app — o catálogo não muda aqui.
 *
 * Ordem do ciclo das setas laterais e da lista rápida:
 * Kick -> Gaules · YouTube -> Gaules 1 · YouTube -> Kick...
 * (e o inverso na seta contrária). Os nomes distinguem a
 * plataforma/live em todo lugar onde o canal aparece: lista
 * rápida, coleção Gaules, favoritos, recentes, mosaico e
 * display de troca de canal. Classe pura, testável sem
 * Android; quem monta as entradas e sintoniza é a
 * MainActivity (gaulesChannels/changeChannel).
 */
final class GaulesChannels {
    /** Id do catálogo da live "Gaules 24" no YouTube. */
    static final String YOUTUBE_ID = "BR:Gaules";
    /** Id do catálogo da live principal no YouTube. */
    static final String YOUTUBE_1_ID = "BR:Gaules 1";

    static final String KICK_NAME = "Gaules · Kick";
    static final String YOUTUBE_NAME = "Gaules · YouTube";
    static final String YOUTUBE_1_NAME = "Gaules 1 · YouTube";

    /** Ids YouTube na ordem do ciclo (depois do Kick). */
    static final List<String> YOUTUBE_IDS =
            Collections.unmodifiableList(
                    Arrays.asList(YOUTUBE_ID, YOUTUBE_1_ID));

    private GaulesChannels() {
    }

    /** true para um dos dois Gaules do YouTube no catálogo. */
    static boolean isGaulesId(String catalogId) {
        return YOUTUBE_ID.equals(catalogId)
                || YOUTUBE_1_ID.equals(catalogId);
    }

    /**
     * Nome de exibição do Gaules do catálogo, ou null fora
     * dos dois — quem chama cai no nome do catálogo.
     */
    static String displayName(String catalogId) {
        if (YOUTUBE_ID.equals(catalogId)) return YOUTUBE_NAME;
        if (YOUTUBE_1_ID.equals(catalogId)) return YOUTUBE_1_NAME;
        return null;
    }

    /** Nome de exibição da entrada, Gaules distinguido. */
    static String displayName(NewsCatalog.Entry entry) {
        String gaules = entry == null ? null : displayName(entry.id);
        return gaules != null ? gaules : entry.name;
    }

    /**
     * Próximo índice do ciclo: step +1 avança, -1 volta, com
     * volta completa nos dois sentidos (Kick <-> YouTube <->
     * Gaules 1). count <= 1 ou índice fora da lista: -1
     * (nada para onde ciclar).
     */
    static int nextIndex(int current, int step, int count) {
        if (count <= 1 || current < 0 || current >= count) {
            return -1;
        }
        return Math.floorMod(current + (step < 0 ? -1 : 1), count);
    }
}
