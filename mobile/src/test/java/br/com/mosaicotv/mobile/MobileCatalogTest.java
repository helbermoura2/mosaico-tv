package br.com.mosaicotv.mobile;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.Test;

public class MobileCatalogTest {

    @Test public void builtInChannelsAreHttpsM3u8OrOfficialYoutubeLiveWithUniqueIds() {
        List<MobileCatalog.Channel> all = MobileCatalog.builtInChannels();
        assertTrue(all.size() >= 80);
        Set<String> ids = new HashSet<>();
        for (MobileCatalog.Channel c : all) {
            assertTrue("unique id: " + c.id, ids.add(c.id));
            if (c.url.startsWith(MobileYoutubeLive.PREFIX)) {
                String channelId = MobileYoutubeLive.channelId(c.url);
                assertTrue("youtube-live: " + c.url,
                        MobileYoutubeLive.isYoutubeLive(c.url));
                assertTrue("youtube channel id: " + channelId,
                        channelId.matches("UC[A-Za-z0-9_-]{22}"));
                assertEquals("youtube-live sem restream: " + c.url,
                        MobileYoutubeLive.PREFIX + channelId, c.url);
                assertFalse("youtube-live sem URL de stream: " + c.url,
                        c.url.contains("http") || c.url.contains(".m3u8")
                                || c.url.contains("/"));
            } else {
                assertTrue("https: " + c.url, c.url.startsWith("https://"));
                assertTrue("m3u8: " + c.url, c.url.toLowerCase().contains(".m3u8"));
            }
        }
    }

    @Test public void parseM3uExtractsChannelsCleanly() {
        String sample = "#EXTM3U\n"
                + "#EXTINF:-1,Canal Teste 1\n"
                + "https://example.com/live1.m3u8\n"
                + "#EXTINF:-1,Canal Teste 2\n"
                + "https://example.com/live2.m3u8\n";
        List<MobileCatalog.Channel> parsed = MobileCatalog.parseM3u(sample, "minha");
        assertEquals(2, parsed.size());
        assertEquals("Canal Teste 1", parsed.get(0).name);
        assertEquals("https://example.com/live1.m3u8", parsed.get(0).url);
        assertEquals(MobileCatalog.COL_CUSTOM, parsed.get(0).collection);
    }

    @Test public void filterSupportsCollectionFavoritesAndSearch() {
        List<MobileCatalog.Channel> all = MobileCatalog.builtInChannels();
        List<MobileCatalog.Channel> tvSp = MobileCatalog.filter(
                all, MobileCatalog.COL_TV_ABERTA, Collections.emptySet(), "");
        assertTrue(tvSp.size() >= 10);

        List<MobileCatalog.Channel> pt = MobileCatalog.filter(
                all, MobileCatalog.COL_MUNDO2, Collections.emptySet(), "PT");
        assertTrue(pt.size() >= 5);

        Set<String> favs = Collections.singleton("BR:Globo");
        List<MobileCatalog.Channel> favList = MobileCatalog.filter(
                all, MobileCatalog.COL_FAVORITES, favs, "");
        assertEquals(1, favList.size());
        assertEquals("Globo SP", favList.get(0).name);
    }
}
