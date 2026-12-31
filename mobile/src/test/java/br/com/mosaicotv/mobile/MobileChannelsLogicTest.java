package br.com.mosaicotv.mobile;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.Test;

/**
 * Canais em três colunas do celular (beta12), igual à TV: listas
 * na ordem da TV, reabre na lista do canal tocando, busca dentro
 * da lista, favoritos misturam e Mundo 2/TV Aberta não se
 * misturam fora dos Favoritos.
 */
public class MobileChannelsLogicTest {

    private static MobileCatalog.Channel channel(
            String id, String name, String country, String collection) {
        return new MobileCatalog.Channel(id, name, country, collection,
                "news:" + id);
    }

    private static List<MobileCatalog.Channel> catalog() {
        List<MobileCatalog.Channel> all = new ArrayList<>();
        all.add(channel("kick:gaules", "Gaules · Kick", "BR",
                MobileCatalog.COL_GAULES));
        all.add(channel("BR:Globo", "Globo", "BR",
                MobileCatalog.COL_TV_ABERTA));
        all.add(channel("BR:Canal Gov", "Canal Gov", "BR",
                MobileCatalog.COL_TV_ABERTA));
        all.add(channel("AR:TN", "TN", "AR", MobileCatalog.COL_MUNDO2));
        all.add(channel("PT:RTP", "RTP", "PT", MobileCatalog.COL_MUNDO2));
        all.add(channel("AR:TN", "TN", "AR", "Argentina"));
        all.add(channel("m3u:x:0", "Meu Canal", "M3U",
                MobileCatalog.COL_CUSTOM));
        return all;
    }

    @Test public void listsFollowTvOrderWithCountriesBeforeCustom() {
        assertEquals(Arrays.asList(
                        MobileCatalog.COL_FAVORITES,
                        MobileCatalog.COL_GAULES,
                        MobileCatalog.COL_TV_ABERTA,
                        MobileCatalog.COL_MUNDO2,
                        "Argentina",
                        MobileCatalog.COL_CUSTOM),
                MobileChannelsLogic.lists(catalog()));
    }

    @Test public void reopenOnPlayingChannelListNeverFixedDefault() {
        List<String> lists = MobileChannelsLogic.lists(catalog());
        // Mundo 2 tocando reabre no Mundo 2, nunca no país dele.
        assertEquals(MobileCatalog.COL_MUNDO2,
                MobileChannelsLogic.openList(MobileCatalog.COL_MUNDO2,
                        "Argentina", lists, false));
        assertEquals(MobileCatalog.COL_TV_ABERTA,
                MobileChannelsLogic.openList(
                        MobileCatalog.COL_TV_ABERTA,
                        MobileCatalog.COL_MUNDO2, lists, false));
        // Vindo dos Favoritos abre Favoritos, como na TV.
        assertEquals(MobileCatalog.COL_FAVORITES,
                MobileChannelsLogic.openList(MobileCatalog.COL_MUNDO2,
                        MobileCatalog.COL_MUNDO2, lists, true));
        // Sem canal tocando vale a selecionada; lista que sumiu
        // cai na TV Aberta, nunca numa lista qualquer.
        assertEquals("Argentina",
                MobileChannelsLogic.openList(null, "Argentina",
                        lists, false));
        assertEquals(MobileCatalog.COL_TV_ABERTA,
                MobileChannelsLogic.openList("Sumiu", "Sumiu",
                        lists, false));
    }

    @Test public void mundo2AndTvAbertaStaySeparateExceptFavorites() {
        List<MobileCatalog.Channel> all = catalog();
        Set<String> favs = new HashSet<>(Arrays.asList(
                "BR:Globo", "AR:TN"));
        List<MobileCatalog.Channel> mundo2 = MobileCatalog.filter(
                all, MobileCatalog.COL_MUNDO2, favs, "");
        for (MobileCatalog.Channel c : mundo2) {
            assertEquals(MobileCatalog.COL_MUNDO2, c.collection);
        }
        List<MobileCatalog.Channel> aberta = MobileCatalog.filter(
                all, MobileCatalog.COL_TV_ABERTA, favs, "");
        for (MobileCatalog.Channel c : aberta) {
            assertEquals(MobileCatalog.COL_TV_ABERTA, c.collection);
        }
        // Favoritos é a única lista que mistura as duas.
        List<MobileCatalog.Channel> favorites = MobileCatalog.filter(
                all, MobileCatalog.COL_FAVORITES, favs, "");
        assertEquals(2, favorites.size());
        assertEquals(2, MobileChannelsLogic.count(
                all, MobileCatalog.COL_FAVORITES, favs));
        assertEquals(2, MobileChannelsLogic.count(
                all, MobileCatalog.COL_MUNDO2, favs));
    }

    @Test public void searchStaysInsideSelectedList() {
        List<MobileCatalog.Channel> all = catalog();
        // "TN" existe no Mundo 2 e na Argentina; buscar na TV
        // Aberta não traz nenhum dos dois.
        assertTrue(MobileCatalog.filter(all,
                MobileCatalog.COL_TV_ABERTA,
                Collections.emptySet(), "TN").isEmpty());
        assertEquals(1, MobileCatalog.filter(all,
                MobileCatalog.COL_MUNDO2,
                Collections.emptySet(), "tn").size());
        assertEquals("Nada para \"TN\" nesta lista",
                MobileChannelsLogic.statusText(
                        MobileCatalog.COL_TV_ABERTA, 0, 2, "TN"));
        assertEquals("1 de 2 canais para \"TN\"",
                MobileChannelsLogic.statusText(
                        MobileCatalog.COL_MUNDO2, 1, 2, "TN"));
    }

    @Test public void tapTunesAndSecondTapOnPlayingWatchesFull() {
        assertEquals(MobileChannelsLogic.TapAction.TUNE,
                MobileChannelsLogic.tapAction("AR:TN", "BR:Globo",
                        true));
        assertEquals(MobileChannelsLogic.TapAction.WATCH_FULL,
                MobileChannelsLogic.tapAction("AR:TN", "AR:TN",
                        true));
        // Em pé Canais fica aberto: tocar no que toca resintoniza.
        assertEquals(MobileChannelsLogic.TapAction.TUNE,
                MobileChannelsLogic.tapAction("AR:TN", "AR:TN",
                        false));
    }

    @Test public void longBackOverOneSecondFocusesSearch() {
        assertFalse(MobileChannelsLogic.shouldFocusSearch(true, 999));
        assertTrue(MobileChannelsLogic.shouldFocusSearch(true, 1000));
        assertFalse(MobileChannelsLogic.shouldFocusSearch(false, 2000));
    }

    @Test public void playingRowAndHonestStatus() {
        List<MobileCatalog.Channel> visible = MobileCatalog.filter(
                catalog(), MobileCatalog.COL_MUNDO2,
                Collections.emptySet(), "");
        assertEquals(1, MobileChannelsLogic.playingIndex(
                visible, "PT:RTP"));
        assertEquals(-1, MobileChannelsLogic.playingIndex(
                visible, "BR:Globo"));
        assertEquals("2 canais", MobileChannelsLogic.statusText(
                MobileCatalog.COL_MUNDO2, 2, 2, ""));
        assertEquals("1 canal", MobileChannelsLogic.statusText(
                MobileCatalog.COL_GAULES, 1, 1, ""));
        assertTrue(MobileChannelsLogic.statusText(
                MobileCatalog.COL_FAVORITES, 0, 0, "")
                .contains("estrela"));
        assertEquals("Mundo 2  ·  AR", MobileChannelsLogic.sourceLabel(
                channel("AR:TN", "TN", "AR",
                        MobileCatalog.COL_MUNDO2)));
    }

    @Test public void columnWeightsAreTheTvWeights() {
        assertEquals(1f, MobileChannelsLogic.LISTS_WEIGHT, 0f);
        assertEquals(1.55f, MobileChannelsLogic.CHANNELS_WEIGHT, 0f);
        assertEquals(2.05f, MobileChannelsLogic.PLAYER_WEIGHT, 0f);
    }
}
