package br.com.mosaicotv.mobile;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import br.com.mosaicotv.TvCatalogBridge;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import org.junit.Test;

/**
 * Home "mosaico vivo" do celular (beta11): prateleiras na ordem da
 * TV, Retomar com a sessão salva e imagem oficial do card
 * (thumbnail da live verificada, logo de reserva, nada inventado).
 */
public class MobileHomeTest {

    private static MobileCatalog.Channel channel(
            String id, String name, String collection, String logo) {
        return new MobileCatalog.Channel(id, name, "BR", collection,
                "news:" + id, logo);
    }

    private static List<MobileCatalog.Channel> catalog() {
        List<MobileCatalog.Channel> all = new ArrayList<>();
        all.add(channel("kick:gaules", "Gaules · Kick",
                MobileCatalog.COL_GAULES, "https://example.com/g.png"));
        all.add(channel("BR:Gaules", "Gaules · YouTube",
                MobileCatalog.COL_GAULES, "https://example.com/g.png"));
        all.add(channel("BR:Globo", "Globo",
                MobileCatalog.COL_TV_ABERTA, "https://example.com/globo.png"));
        all.add(channel("BR:Canal Gov", "Canal Gov",
                MobileCatalog.COL_TV_ABERTA, ""));
        for (int i = 0; i < 15; i++) {
            all.add(channel("AR:Canal " + i, "Canal " + i,
                    MobileCatalog.COL_MUNDO2, ""));
        }
        // Canal Gov também no Mundo 2, como na TV: aparece nas duas.
        all.add(channel("BR:Canal Gov", "Canal Gov",
                MobileCatalog.COL_MUNDO2, ""));
        all.add(channel("AR:TN", "TN", "Argentina", ""));
        return all;
    }

    @Test public void shelvesFollowTvOrderAndCapCards() {
        List<MobileHomeLogic.Shelf> shelves = MobileHomeLogic.shelves(
                catalog(), Collections.emptySet());
        assertEquals(3, shelves.size());
        assertEquals(MobileCatalog.COL_GAULES, shelves.get(0).title);
        assertEquals(MobileCatalog.COL_TV_ABERTA, shelves.get(1).title);
        assertEquals(MobileCatalog.COL_MUNDO2, shelves.get(2).title);
        // Recorte da prateleira sem derrubar informação: total real
        // guardado para o "Ver todos".
        assertEquals(MobileHomeLogic.SHELF_MAX_CARDS,
                shelves.get(2).cards.size());
        assertEquals(16, shelves.get(2).total);
        assertTrue(shelves.get(2).hasMore());
        assertFalse(shelves.get(0).hasMore());
        // Lista por país não vira prateleira da home.
        for (MobileHomeLogic.Shelf shelf : shelves) {
            assertFalse("Argentina".equals(shelf.title));
        }
    }

    @Test public void favoritesShelfComesFirstOnlyWhenPresent() {
        List<MobileHomeLogic.Shelf> with = MobileHomeLogic.shelves(
                catalog(), new HashSet<>(Arrays.asList("BR:Globo")));
        assertEquals(MobileCatalog.COL_FAVORITES, with.get(0).title);
        assertEquals(1, with.get(0).cards.size());
        assertEquals("BR:Globo", with.get(0).cards.get(0).id);

        List<MobileHomeLogic.Shelf> without = MobileHomeLogic.shelves(
                catalog(), new HashSet<>(Arrays.asList("XX:Nada")));
        assertEquals(MobileCatalog.COL_GAULES, without.get(0).title);
    }

    @Test public void artworkPrefersLiveThumbnailThenOfficialLogo() {
        MobileCatalog.Channel globo = channel("BR:Globo", "Globo",
                MobileCatalog.COL_TV_ABERTA,
                "https://example.com/globo.png");
        Map<String, String> live = new HashMap<>();
        live.put("BR:Globo",
                "https://i.ytimg.com/vi/abcdefghijk/hqdefault.jpg");
        assertEquals("https://i.ytimg.com/vi/abcdefghijk/hqdefault.jpg",
                MobileHomeLogic.artworkFor(globo, live));
        assertTrue(MobileHomeLogic.isThumbnail(
                MobileHomeLogic.artworkFor(globo, live), globo.logoUrl));
        // Sem live verificada: logo oficial de reserva.
        assertEquals("https://example.com/globo.png",
                MobileHomeLogic.artworkFor(globo,
                        Collections.emptyMap()));
        assertFalse(MobileHomeLogic.isThumbnail(
                globo.logoUrl, globo.logoUrl));
        // Sem imagem oficial nenhuma: vazio, iniciais no card.
        MobileCatalog.Channel semLogo = channel("BR:X", "Canal X",
                MobileCatalog.COL_TV_ABERTA, "");
        assertEquals("", MobileHomeLogic.artworkFor(semLogo, live));
        assertEquals("CA", MobileHomeLogic.initials("Canal X"));
        assertEquals("TV", MobileHomeLogic.initials(""));
        // URL fora de http(s) nunca entra no card.
        Map<String, String> dirty = new HashMap<>();
        dirty.put("BR:Globo", "file:///etc/passwd");
        assertEquals("https://example.com/globo.png",
                MobileHomeLogic.artworkFor(globo, dirty));
    }

    @Test public void resumeSummaryTellsTheSavedSessionHonestly() {
        List<MobileCatalog.Channel> tiles = Arrays.asList(
                channel("BR:Globo", "Globo",
                        MobileCatalog.COL_TV_ABERTA, ""),
                channel("BR:Band", "Band",
                        MobileCatalog.COL_TV_ABERTA, ""),
                null, null);
        assertEquals("Mosaico 2 telas · Globo + Band",
                MobileHomeLogic.resumeSummary(2, tiles, 0));
        assertEquals("1 tela · Globo",
                MobileHomeLogic.resumeSummary(1, tiles, 0));
        assertEquals("Nenhum canal salvo ainda",
                MobileHomeLogic.resumeSummary(1,
                        Arrays.asList(null, null), 0));
        // Destaque do Retomar é o canal do áudio.
        assertEquals("BR:Band",
                MobileHomeLogic.resumeChannel(tiles, 1, 2).id);
        assertEquals("BR:Globo",
                MobileHomeLogic.resumeChannel(tiles, 3, 2).id);
    }

    @Test public void bridgeArtworkUsesSnapshotThumbnailAndLogo()
            throws Exception {
        String catalog = "{\"schema_version\":1,\"channels\":["
                + "{\"id\":\"BR:Band\",\"name\":\"Band\",\"country\":\"BR\","
                + "\"logo_url\":\"https://example.com/band.png\","
                + "\"youtube_channel_id\":\"UCoa-D_VfMkFrCYodrOC9-mA\","
                + "\"fallbacks\":[],\"live_only\":true,"
                + "\"collection\":\"tv-aberta\","
                + "\"official_page_url\":\"https://www.band.com.br/ao-vivo\"}"
                + "]}";
        List<TvCatalogBridge.Item> items =
                TvCatalogBridge.fromCatalogJson(catalog);
        boolean bandHasLogo = false;
        for (TvCatalogBridge.Item item : items) {
            if ("BR:Band".equals(item.id)) {
                bandHasLogo = "https://example.com/band.png"
                        .equals(item.logoUrl);
            }
        }
        assertTrue(bandHasLogo);
        // Sem snapshot: logo oficial. Com live verificada:
        // thumbnail oficial do YouTube, igual ao artworkUrl da TV.
        assertEquals("https://example.com/band.png",
                TvCatalogBridge.artworkUrls("").get("BR:Band"));
        String now = Instant.now().toString();
        String snapshot = "{\"schema_version\":1,\"generated_at\":\""
                + now + "\",\"lives\":[{\"id\":\"BR:Band\","
                + "\"youtube_channel_id\":\"UCoa-D_VfMkFrCYodrOC9-mA\","
                + "\"video_id\":\"abcdefghijk\",\"verified_at\":\""
                + now + "\"}]}";
        assertEquals("https://i.ytimg.com/vi/abcdefghijk/hqdefault.jpg",
                TvCatalogBridge.artworkUrls(snapshot).get("BR:Band"));
        assertEquals("logo", TvCatalogBridge.artworkUrl("curto", "logo"));
    }

    @Test public void customM3uKeepsOfficialTvgLogo() {
        List<MobileCatalog.Channel> parsed = MobileCatalog.parseM3u(
                "#EXTM3U\n"
                        + "#EXTINF:-1 tvg-logo=\"https://example.com/a.png\",Canal A\n"
                        + "https://example.com/a.m3u8\n"
                        + "#EXTINF:-1,Canal B\n"
                        + "https://example.com/b.m3u8\n",
                "minha");
        assertEquals(2, parsed.size());
        assertEquals("https://example.com/a.png", parsed.get(0).logoUrl);
        assertEquals("", parsed.get(1).logoUrl);
    }
}
