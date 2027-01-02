package br.com.mosaicotv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.junit.Test;

public class IranChannelsTest {

    @Test public void fiveOfficialIranNewsChannelsOutsideMundo2() {
        assertEquals(5, IranChannels.CHANNELS.size());
        Set<String> ids = new HashSet<>();
        for (NewsCatalog.Entry e : IranChannels.CHANNELS) {
            assertTrue(e.id.startsWith("IR:"));
            assertEquals("IR", e.country);
            assertFalse("fora do Mundo 2: " + e.id, e.mundo2);
            assertFalse(e.tvAberta);
            assertTrue(ids.add(e.id));
            assertEquals(1, e.fallbacks.size());
            assertTrue(e.fallbacks.get(0).startsWith("https://"));
            assertTrue(e.fallbacks.get(0).endsWith(".m3u8"));
            assertEquals(NewsPlaybackPolicy.Kind.HLS,
                    NewsPlaybackPolicy.select(e).kind);
        }
        assertTrue(ids.contains("IR:Press TV"));
        assertTrue(ids.contains("IR:HispanTV"));
        assertTrue(ids.contains("IR:Iran International"));
        assertTrue(ids.contains("IR:IRINN"));
        assertTrue(ids.contains("IR:IRINN 2"));
    }

    @Test public void curateAddsIranAndWorldListIsNameFiltered() {
        List<NewsCatalog.Entry> curated =
                Mundo2Channels.curate(Collections.emptyList());
        int iran = 0;
        for (NewsCatalog.Entry e : curated) if ("IR".equals(e.country)) iran++;
        assertEquals(5, iran);
        assertTrue(CountryChannels.includes("IR"));
        CountryChannels classifier = new CountryChannels(Collections.emptyList());
        assertEquals("IR", classifier.country(new PlaylistParser.Channel(
                "Press TV", "https://example.com/p.m3u8", "", "IR", "news")));
        assertEquals("", classifier.country(new PlaylistParser.Channel(
                "IRIB Quran", "https://example.com/q.m3u8", "", "IR", "religious")));
        assertEquals("", classifier.country(new PlaylistParser.Channel(
                "Al-Alam", "https://example.com/a.m3u8", "", "IR", "news")));
    }
}
