package br.com.mosaicotv.mobile;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import br.com.mosaicotv.TvCatalogBridge;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

/**
 * Catálogo do mobile igual ao da TV (beta10): mesmo catálogo
 * remoto curado, mesmas coleções e mesmas rotas, reusando os
 * arquivos-fonte da TV via TvCatalogBridge.
 */
public class MobileTvCatalogTest {

    private static String channel(String id, String name, String country,
                                  String collection, String youtube,
                                  String fallbacks, String page) {
        StringBuilder b = new StringBuilder();
        b.append("{\"id\":\"").append(id).append("\",\"name\":\"")
                .append(name).append("\",\"country\":\"").append(country)
                .append("\",\"logo_url\":null,\"youtube_channel_id\":")
                .append(youtube == null ? "null" : "\"" + youtube + "\"")
                .append(",\"fallbacks\":").append(fallbacks)
                .append(",\"live_only\":true");
        if (collection != null) {
            b.append(",\"collection\":\"").append(collection).append("\"");
        }
        if (page != null) {
            b.append(",\"official_page_url\":\"").append(page).append("\"");
        }
        return b.append("}").toString();
    }

    private static String catalogJson() {
        List<String> rows = new ArrayList<>();
        rows.add(channel("BR:Gaules", "Gaules", "BR", null,
                "UC5ZTRH1zclthyc6b_D3m2Pw", "[]", null));
        rows.add(channel("BR:Gaules 1", "Gaules 1", "BR", null,
                "UC5ZTRH1zclthyc6b_D3m2Pw", "[]", null));
        rows.add(channel("BR:Globo", "Globo", "BR", "tv-aberta", null,
                "[]", "https://globoplay.globo.com/"));
        rows.add(channel("BR:Band", "Band", "BR", "tv-aberta",
                "UCoa-D_VfMkFrCYodrOC9-mA", "[]",
                "https://www.band.com.br/ao-vivo"));
        rows.add(channel("BR:TV Gazeta", "TV Gazeta", "BR", "tv-aberta",
                "UCwQ6N3gJGWFG8bXgaxkedIw", "[]",
                "https://www.tvgazeta.com.br/aovivo/"));
        rows.add(channel("BR:CNN Brasil", "CNN Brasil", "BR", null,
                "UCvdwhh_fDyWccR42-rReZLw", "[]", null));
        rows.add(channel("AR:TN", "TN", "AR", null,
                "UCj6PcyLvpnIRT_2W_mwa9Aw", "[]", null));
        rows.add(channel("PE:Panamericana Televisión",
                "Panamericana Televisión", "PE", null, null, "[]", null)
                .replace("\"live_only\":true",
                        "\"live_only\":true,\"dailymotion_video_id\":\"xa50i1c\""));
        // Mundo 2: um mantido, Cubavisión removida pela curadoria
        // da TV (beta214) mesmo com fallback teveo.cu no catálogo.
        rows.add(channel("PT:RTP1", "RTP1", "PT", "mundo-2", null,
                "[\"https://streaming-live.rtp.pt/liverepeater/smil:rtp1HD.smil/playlist.m3u8\"]",
                null));
        rows.add(channel("CU:Cubavisión Internacional",
                "Cubavisión Internacional", "CU", "mundo-2", null,
                "[\"https://cdn.teveo.cu/live/video/x/playlist.m3u8\"]",
                null));
        rows.add(channel("MX:adn Noticias", "adn Noticias", "MX",
                "mundo-2", "UCaaaaaaaaaaaaaaaaaaaaaa", "[]", null));
        return "{\"schema_version\":1,\"channels\":["
                + String.join(",", rows) + "]}";
    }

    private static List<TvCatalogBridge.Item> items() throws Exception {
        return TvCatalogBridge.fromCatalogJson(catalogJson());
    }

    private static List<String> idsIn(List<TvCatalogBridge.Item> items,
                                      String collection) {
        List<String> out = new ArrayList<>();
        for (TvCatalogBridge.Item i : items) {
            if (collection.equals(i.collection)) out.add(i.id);
        }
        return out;
    }

    @Test public void gaulesCollectionIsTheThreeInCycleOrder()
            throws Exception {
        List<TvCatalogBridge.Item> items = items();
        assertEquals(java.util.Arrays.asList(
                        "kick:gaules", "BR:Gaules", "BR:Gaules 1"),
                idsIn(items, TvCatalogBridge.COL_GAULES));
        assertEquals("Gaules · Kick", items.get(0).name);
        assertEquals("Gaules · YouTube", items.get(1).name);
        assertEquals("Gaules 1 · YouTube", items.get(2).name);
    }

    @Test public void tvAbertaAndMundo2StaySeparateAndCurated()
            throws Exception {
        List<TvCatalogBridge.Item> items = items();
        List<String> tvAberta = idsIn(items, TvCatalogBridge.COL_TV_ABERTA);
        // Ordem da TV aberta + extras SP mesclados, sem inventar
        // Jovem Pan/TV Senado fora do catálogo.
        assertEquals("BR:Globo", tvAberta.get(0));
        assertTrue(tvAberta.contains("BR:Rede Brasil"));
        assertTrue(tvAberta.contains("BR:Canal Educação"));
        assertFalse(tvAberta.contains("BR:Jovem Pan News"));
        assertFalse(tvAberta.contains("BR:CNN Brasil"));

        List<String> mundo2 = idsIn(items, TvCatalogBridge.COL_MUNDO2);
        assertTrue(mundo2.contains("PT:RTP1"));
        assertTrue(mundo2.contains("SR:Trishul TV"));
        assertTrue(mundo2.size() >= 79);
        // Curadoria da TV: Cubavisión fora, religioso fora.
        assertFalse(mundo2.contains("CU:Cubavisión Internacional"));
        assertFalse(mundo2.contains("MZ:TV Maná"));
        // CNN Brasil fica em Brasil · Notícias, como na TV.
        assertTrue(idsIn(items, "Brasil · Notícias")
                .contains("BR:CNN Brasil"));
        assertTrue(idsIn(items, "Argentina").contains("AR:TN"));
    }

    @Test public void routesFollowTvPlaybackPolicy() throws Exception {
        items();
        // Globo: HLS preferido da TV, sem página.
        assertEquals("https://cdn-6.nxplay.com.br/GLOBO_SP_TK/index.m3u8",
                TvCatalogBridge.routeFor("BR:Globo", ""));
        // Band sem live verificada: página oficial da emissora.
        assertEquals("official-page:https://www.band.com.br/ao-vivo",
                TvCatalogBridge.routeFor("BR:Band", ""));
        // Gazeta/Panamericana: Dailymotion oficial da TV.
        assertEquals("dailymotion:x9xwtpy",
                TvCatalogBridge.routeFor("BR:TV Gazeta", ""));
        assertEquals("dailymotion:xa50i1c", TvCatalogBridge.routeFor(
                "PE:Panamericana Televisión", ""));
        // Reparo Mundo 2: adn Noticias aponta o HLS verificado.
        assertEquals(
                "https://mdstrm.com/live-stream-playlist/60b578b060947317de7b57ac.m3u8",
                TvCatalogBridge.routeFor("MX:adn Noticias", ""));
        // Sem rota oficial validada: vazio, nunca inventado.
        assertEquals("", TvCatalogBridge.routeFor("BR:CNN Brasil", ""));
        assertEquals("", TvCatalogBridge.routeFor("XX:Nada", ""));
    }

    @Test public void verifiedSnapshotLiveWinsOverPage() throws Exception {
        items();
        String now = Instant.now().toString();
        String snapshot = "{\"schema_version\":1,\"generated_at\":\"" + now
                + "\",\"lives\":[{\"id\":\"BR:Band\","
                + "\"youtube_channel_id\":\"UCoa-D_VfMkFrCYodrOC9-mA\","
                + "\"video_id\":\"abcdefghijk\",\"verified_at\":\"" + now
                + "\"}]}";
        assertEquals("youtube-embed:abcdefghijk",
                TvCatalogBridge.routeFor("BR:Band", snapshot));
        // Snapshot de outro canal não vaza para a Band.
        String other = snapshot.replace("BR:Band", "BR:SBT");
        assertEquals("official-page:https://www.band.com.br/ao-vivo",
                TvCatalogBridge.routeFor("BR:Band", other));
    }

    @Test public void kickRouteValidatesLikeTv() throws Exception {
        String live = "{\"slug\":\"gaules\",\"livestream\":{\"is_live\":true},"
                + "\"playback_url\":\"https://abc.playback.live-video.net/x.m3u8\"}";
        assertEquals("https://abc.playback.live-video.net/x.m3u8",
                TvCatalogBridge.kickStreamUrl(live));
        assertNull(TvCatalogBridge.kickStreamUrl(
                "{\"slug\":\"gaules\",\"livestream\":null}"));
        try {
            TvCatalogBridge.kickStreamUrl(
                    "{\"slug\":\"outro\",\"livestream\":{\"is_live\":true},"
                            + "\"playback_url\":\"https://abc.playback.live-video.net/x.m3u8\"}");
            fail("slug errado tinha que recusar");
        } catch (Exception expected) {
            // esperado
        }
        try {
            TvCatalogBridge.kickStreamUrl(
                    "{\"slug\":\"gaules\",\"livestream\":{\"is_live\":true},"
                            + "\"playback_url\":\"https://evil.example/x.m3u8\"}");
            fail("host fora da Kick tinha que recusar");
        } catch (Exception expected) {
            // esperado
        }
    }

    @Test public void countryItemsDedupeAndStayHttps() throws Exception {
        List<TvCatalogBridge.Item> news = items();
        String playlist = "#EXTM3U\n"
                + "#EXTINF:-1 tvg-country=\"AR\",TN\n"
                + "https://example.com/tn.m3u8\n"
                + "#EXTINF:-1 tvg-country=\"AR\",Canal Novo AR\n"
                + "https://example.com/novo.m3u8\n"
                + "#EXTINF:-1 tvg-country=\"AR\",Canal Http AR\n"
                + "http://example.com/http.m3u8\n"
                + "#EXTINF:-1 tvg-country=\"US\",Canal EUA\n"
                + "https://example.com/eua.m3u8\n";
        List<TvCatalogBridge.Item> country =
                TvCatalogBridge.countryItems(playlist, news);
        assertEquals(1, country.size());
        assertEquals("Canal Novo AR", country.get(0).name);
        assertEquals("Argentina", country.get(0).collection);
    }

    @Test public void swipeCyclesGaulesAndStaysInList() throws Exception {
        List<MobileCatalog.Channel> all = new ArrayList<>();
        for (TvCatalogBridge.Item i : items()) {
            all.add(new MobileCatalog.Channel(
                    i.id, i.name, i.country, i.collection, i.url));
        }
        MobileCatalog.Channel kick = all.get(0);
        List<MobileCatalog.Channel> cycle =
                MobileCatalog.swipeCycle(all, kick);
        assertEquals(3, cycle.size());
        assertEquals("BR:Gaules",
                MobileCatalog.nextInCycle(cycle, kick, 1).id);
        assertEquals("BR:Gaules 1", MobileCatalog.nextInCycle(
                cycle, cycle.get(1), 1).id);
        assertEquals("kick:gaules", MobileCatalog.nextInCycle(
                cycle, cycle.get(2), 1).id);
        assertEquals("BR:Gaules 1",
                MobileCatalog.nextInCycle(cycle, kick, -1).id);

        // Mundo 2 desliza só dentro do Mundo 2.
        MobileCatalog.Channel mundo2 = null;
        for (MobileCatalog.Channel c : all) {
            if (MobileCatalog.COL_MUNDO2.equals(c.collection)) {
                mundo2 = c;
                break;
            }
        }
        for (MobileCatalog.Channel c
                : MobileCatalog.swipeCycle(all, mundo2)) {
            assertEquals(MobileCatalog.COL_MUNDO2, c.collection);
        }
        // Coleções na ordem da TV, países antes de Favoritos.
        List<String> collections = MobileCatalog.collections(all);
        assertEquals(MobileCatalog.COL_GAULES, collections.get(0));
        assertEquals(MobileCatalog.COL_TV_ABERTA, collections.get(1));
        assertEquals(MobileCatalog.COL_MUNDO2, collections.get(2));
        assertTrue(collections.indexOf("Argentina")
                < collections.indexOf(MobileCatalog.COL_FAVORITES));
        // Apelido dos ids antigos preserva favorito/sessão.
        assertEquals("SR:Trishul TV",
                MobileCatalog.canonicalId("SR:Trishul"));
        assertEquals("BR:Globo", MobileCatalog.canonicalId("BR:Globo"));
    }
}
