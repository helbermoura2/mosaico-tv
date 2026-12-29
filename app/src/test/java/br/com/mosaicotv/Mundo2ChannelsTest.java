package br.com.mosaicotv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.net.URI;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import org.junit.Test;

public class Mundo2ChannelsTest {

    @Test public void extraChannelsHaveValidIdsHttpsM3u8AndNoDuplicates() {
        Set<String> seen = new HashSet<>();
        assertTrue(Mundo2Channels.EXTRA_CHANNELS.size() >= 75);
        for (NewsCatalog.Entry e : Mundo2Channels.EXTRA_CHANNELS) {
            assertTrue("id pattern: " + e.id,
                    e.id.matches("[A-Z]{2}:[A-Za-z0-9À-ÿ .+_-]{1,120}"));
            assertTrue("id starts with country: " + e.id, e.id.startsWith(e.country + ":"));
            assertTrue("unique id: " + e.id, seen.add(e.id));
            assertTrue("mundo2 flag: " + e.id, e.mundo2);
            assertFalse("not tvAberta: " + e.id, e.tvAberta);
            assertEquals("single verified HLS: " + e.id, 1, e.fallbacks.size());
            URI uri = URI.create(e.fallbacks.get(0));
            assertEquals("https", uri.getScheme().toLowerCase(Locale.ROOT));
            assertNotNull(uri.getHost());
            assertTrue("ends with .m3u8: " + e.fallbacks.get(0),
                    uri.getPath().toLowerCase(Locale.ROOT).endsWith(".m3u8"));
            NewsPlaybackPolicy.Decision decision = NewsPlaybackPolicy.select(e);
            assertEquals("playable native HLS: " + e.id, NewsPlaybackPolicy.Kind.HLS, decision.kind);
        }
    }

    @Test public void repairedUrlsAreValidHttpsM3u8() {
        assertEquals(12, Mundo2Channels.REPAIRED_HLS.size());
        for (String url : Mundo2Channels.REPAIRED_HLS.values()) {
            URI uri = URI.create(url);
            assertEquals("https", uri.getScheme().toLowerCase(Locale.ROOT));
            assertTrue(uri.getPath().toLowerCase(Locale.ROOT).endsWith(".m3u8"));
        }
    }

    @Test public void curateRemovesDeadMundo2RepairsInPlaceAndPreservesOtherCollections() {
        NewsCatalog.Entry deadMundo2 = new NewsCatalog.Entry(
                "SV:Canal 12", "Canal 12", "SV", "", "UC4rvyYYuqGGti3-u6VjN4SA",
                Collections.emptyList(), false, true);
        NewsCatalog.Entry religiousMundo2 = new NewsCatalog.Entry(
                "MZ:TV Maná", "TV Maná", "MZ", "", "",
                Collections.singletonList("https://example.com/mana.m3u8"), false, true);
        NewsCatalog.Entry repairable = new NewsCatalog.Entry(
                "NI:TN8", "TN8", "NI", "https://logo.test/tn8.png", "UCvYKEdThn5Ui7m5xntkukHQ",
                Collections.emptyList(), false, true);
        NewsCatalog.Entry nonMundo2SameId = new NewsCatalog.Entry(
                "BR:TV Senado", "TV Senado", "BR", "", "",
                Collections.singletonList("https://example.com/senado.m3u8"), false, false, true, "", true);

        List<NewsCatalog.Entry> curated = Mundo2Channels.curate(
                Arrays.asList(deadMundo2, religiousMundo2, repairable, nonMundo2SameId));

        boolean foundDead = false;
        boolean foundReligious = false;
        boolean foundNonMundo2 = false;
        NewsCatalog.Entry foundRepaired = null;
        for (NewsCatalog.Entry e : curated) {
            if ("SV:Canal 12".equals(e.id)) foundDead = true;
            if ("MZ:TV Maná".equals(e.id)) foundReligious = true;
            if ("BR:TV Senado".equals(e.id) && e.tvAberta) foundNonMundo2 = true;
            if ("NI:TN8".equals(e.id)) foundRepaired = e;
        }
        assertFalse(foundDead);
        assertFalse(foundReligious);
        assertTrue(foundNonMundo2);
        assertNotNull(foundRepaired);
        assertEquals("", foundRepaired.youtubeChannelId);
        assertEquals(NewsPlaybackPolicy.Kind.HLS, NewsPlaybackPolicy.select(foundRepaired).kind);
        assertEquals("https://logo.test/tn8.png", foundRepaired.logo);
    }
}
