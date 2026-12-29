package br.com.mosaicotv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Collections;
import java.util.Map;

import org.junit.Test;

public class TvAbertaChannelsTest {
    @Test public void orderIsOpenTvOrder() {
        assertEquals("BR:Globo", TvAbertaChannels.IDS.get(0));
        assertEquals("BR:TV Brasil", TvAbertaChannels.IDS.get(7));
        assertEquals(17, TvAbertaChannels.IDS.size());
        assertTrue(TvAbertaChannels.isTvAbertaId("BR:RedeTV"));
        assertTrue(TvAbertaChannels.isTvAbertaId("BR:Record News"));
        assertTrue(TvAbertaChannels.isTvAbertaId("BR:Rede Brasil"));
        assertTrue(TvAbertaChannels.isTvAbertaId("BR:TV Câmara"));
        assertFalse(TvAbertaChannels.isTvAbertaId("AR:TN"));
    }

    @Test public void mergeSpChannelsAddsVerifiedHlsWithoutDuplicates() {
        NewsCatalog.Entry remoteRedeBrasil = new NewsCatalog.Entry(
                "BR:Rede Brasil", "Rede Brasil", "BR", "", "",
                Collections.singletonList("https://redebrasil.nuvemplay.live/hls/stream.m3u8"),
                false, false, true, "", true);
        java.util.List<NewsCatalog.Entry> merged = TvAbertaChannels.mergeSpChannels(
                Collections.singletonList(remoteRedeBrasil));
        assertEquals(4, merged.size());
        int redeBrasilCount = 0;
        for (NewsCatalog.Entry e : merged) {
            if ("BR:Rede Brasil".equals(e.id)) redeBrasilCount++;
        }
        assertEquals(1, redeBrasilCount);
    }

    @Test public void onlyOfficialHostsOpen() {
        assertEquals("https://globoplay.globo.com/",
                TvAbertaChannels.allowedPageUrl("https://globoplay.globo.com/"));
        assertEquals("", TvAbertaChannels.allowedPageUrl(
                "https://pirata.example/globo"));
        assertEquals("", TvAbertaChannels.allowedPageUrl(
                "http://globoplay.globo.com/"));
        assertEquals("", TvAbertaChannels.allowedPageUrl(
                "https://user:pass@globoplay.globo.com/"));
        assertEquals("", TvAbertaChannels.allowedPageUrl(null));
    }

    @Test public void catalogPageUrlsAreAllAllowed() {
        // URLs exatas publicadas no catálogo IPTV (2026-12-24):
        // host fora da allowlist descartaria o canal no app.
        String[] catalogUrls = {
                "https://globoplay.globo.com/",
                "https://www.band.com.br/ao-vivo",
                "https://mais.sbt.com.br/",
                "https://recordplus.com/",
                "https://www.redetv.uol.com.br/aovivo",
                "https://www.tvgazeta.com.br/aovivo/",
                "https://culturaplay.tvcultura.com.br/",
                "https://tvbrasil.ebc.com.br/webtv",
        };
        for (String url : catalogUrls) {
            assertEquals(url, TvAbertaChannels.allowedPageUrl(url));
        }
    }

    @Test public void pageIsFallbackAfterEngineAndHls() {
        NewsCatalog.Entry globo = new NewsCatalog.Entry(
                "BR:Globo", "Globo", "BR", "", "",
                Collections.emptyList(), false, false, true,
                "https://globoplay.globo.com/", true);
        NewsPlaybackPolicy.Decision decision =
                NewsPlaybackPolicy.select(globo, Map.of());
        assertEquals(NewsPlaybackPolicy.Kind.HLS, decision.kind);
        assertEquals("https://cdn-6.nxplay.com.br/GLOBO_SP_TK/index.m3u8", decision.url);
        assertEquals("https://globoplay.globo.com/agora-na-tv/",
                NewsPlaybackPolicy.pageAfterFailure(globo, decision.url));
        assertEquals("", NewsPlaybackPolicy.pageAfterFailure(globo, "https://example.org/a.m3u8"));
        assertTrue(decision.playable());

        NewsCatalog.Entry cultura = new NewsCatalog.Entry(
                "BR:TV Cultura", "TV Cultura", "BR", "", "",
                Collections.singletonList(
                        "https://player-tvcultura.stream.uol.com.br/live/tvcultura.m3u8"),
                false, false, true,
                "https://culturaplay.tvcultura.com.br/", false);
        assertEquals("", NewsPlaybackPolicy.pageAfterFailure(cultura, decision.url));
        assertEquals(NewsPlaybackPolicy.Kind.HLS,
                NewsPlaybackPolicy.select(cultura, Map.of()).kind);
    }

    @Test public void recordAndBandUseSeparateSourcesAndBackups() {
        NewsCatalog.Entry record = new NewsCatalog.Entry("BR:Record", "Record", "BR",
                "", "", Collections.emptyList(), false, false, true, "https://recordplus.com/", true);
        NewsCatalog.Entry band = new NewsCatalog.Entry("BR:Band", "Band", "BR",
                "", "UCoa-D_VfMkFrCYodrOC9-mA", Collections.emptyList(), false, false, true,
                "https://www.band.com.br/ao-vivo", true);
        NewsCatalog.Entry tvBrasil = new NewsCatalog.Entry("BR:TV Brasil", "TV Brasil", "BR",
                "", "UCSv9d0kQegylHWpP83jWSQg", Collections.emptyList(), false, false, true,
                "https://tvbrasil.ebc.com.br/webtv", true);
        NewsCatalog.Entry gazeta = new NewsCatalog.Entry("BR:TV Gazeta", "TV Gazeta", "BR",
                "", "UCwQ6N3gJGWFG8bXgaxkedIw", Collections.emptyList(), false, false, true,
                "https://www.tvgazeta.com.br/aovivo/", true);

        NewsPlaybackPolicy.Decision r = NewsPlaybackPolicy.select(record);
        NewsPlaybackPolicy.Decision b = NewsPlaybackPolicy.select(band);
        NewsPlaybackPolicy.Decision br = NewsPlaybackPolicy.select(tvBrasil);
        NewsPlaybackPolicy.Decision gz = NewsPlaybackPolicy.select(gazeta);

        assertEquals(NewsPlaybackPolicy.Kind.HLS, r.kind);
        assertEquals("https://cdn-6.nxplay.com.br/RECORD_SP/index.m3u8", r.url);
        assertEquals("https://recordplus.com/", NewsPlaybackPolicy.pageAfterFailure(record, r.url));
        assertTrue(b.officialPage());
        assertEquals("https://www.band.com.br/ao-vivo", b.url);
        assertEquals(NewsPlaybackPolicy.Kind.HLS, br.kind);
        assertEquals(NewsPlaybackPolicy.TV_BRASIL_HLS, br.url);
        assertEquals("https://tvbrasil.ebc.com.br/webtv", NewsPlaybackPolicy.pageAfterFailure(tvBrasil, br.url));
        assertEquals(NewsPlaybackPolicy.Kind.DAILYMOTION, gz.kind);
        assertEquals(YouTubeTilePlayer.TV_GAZETA_VIDEO, gz.videoId);
        assertEquals("", NewsPlaybackPolicy.pageAfterFailure(band, r.url));
        assertEquals("", NewsPlaybackPolicy.pageAfterFailure(record, b.url));
    }

    @Test public void livePageOpensSignalNotShowcase() {
        assertEquals("https://www.sbt.com.br/ao-vivo",
                TvAbertaChannels.livePageUrl("BR:SBT",
                        "https://mais.sbt.com.br/"));
        assertEquals("https://www.band.com.br/ao-vivo",
                TvAbertaChannels.livePageUrl("BR:Band",
                        "https://www.band.com.br/ao-vivo"));
        assertEquals("https://globoplay.globo.com/agora-na-tv/",
                TvAbertaChannels.livePageUrl("BR:Globo",
                        "https://globoplay.globo.com/"));
        assertEquals("https://play.redetvgo.com.br/",
                TvAbertaChannels.livePageUrl("BR:RedeTV",
                        "https://www.redetv.uol.com.br/aovivo"));
        assertEquals("https://www.tvgazeta.com.br/aovivo/",
                TvAbertaChannels.livePageUrl("BR:TV Gazeta",
                        "https://www.tvgazeta.com.br/"));
        assertEquals("https://tvbrasil.ebc.com.br/webtv",
                TvAbertaChannels.livePageUrl("BR:TV Brasil",
                        "https://tvbrasil.ebc.com.br/"));
        assertEquals("https://culturaplay.tvcultura.com.br"
                        + "/channels/14-01-tv-cultura-ao-vivo",
                TvAbertaChannels.livePageUrl("BR:TV Cultura",
                        "https://culturaplay.tvcultura.com.br/"));
        assertEquals("", TvAbertaChannels.livePageUrl("BR:Record",
                "https://pirata.example/"));
    }

    @Test public void navigationIsHttpsOnly() {
        assertTrue(TvAbertaChannels.allowedNavigationUrl(
                "https://accounts.google.com/signin"));
        assertFalse(TvAbertaChannels.allowedNavigationUrl(
                "http://globoplay.globo.com/"));
        assertFalse(TvAbertaChannels.allowedNavigationUrl(
                "intent://scan#Intent;scheme=zxing;end"));
        assertFalse(TvAbertaChannels.allowedNavigationUrl(
                "file:///etc/passwd"));
        assertFalse(TvAbertaChannels.allowedNavigationUrl(
                "data:text/html,oi"));
        assertFalse(TvAbertaChannels.allowedNavigationUrl(null));
    }

    @Test public void sourceAndStatusAreConsistent() {
        assertEquals("TV Aberta", TvAbertaChannels.sourceNameFor(
                "BR:Globo", "Notícias internacionais"));
        assertEquals("Notícias internacionais",
                TvAbertaChannels.sourceNameFor(
                        "PT:SIC Notícias", "Notícias internacionais"));
        assertEquals("Player oficial da emissora",
                TvAbertaChannels.PAGE_STATUS);
        assertEquals("Ao vivo · abre no mosaico",
                TvAbertaChannels.PREVIEW_STATUS);
    }

    @Test public void catalogParsesCollectionAndRejectsForeignPage()
            throws Exception {
        String json = "{\"schema_version\":1,\"channels\":["
                + "{\"id\":\"BR:Globo\",\"name\":\"Globo\",\"country\":\"BR\","
                + "\"live_only\":true,\"collection\":\"tv-aberta\","
                + "\"official_page_url\":\"https://globoplay.globo.com/\"},"
                + "{\"id\":\"BR:SBT\",\"name\":\"SBT\",\"country\":\"BR\","
                + "\"live_only\":true,\"collection\":\"tv-aberta\","
                + "\"official_page_url\":\"https://evil.example/\"}]}";
        java.util.List<NewsCatalog.Entry> entries =
                NewsCatalog.parse(json);
        assertEquals(2, entries.size());
        assertTrue(entries.get(0).tvAbertaCollection);
        assertEquals("https://globoplay.globo.com/",
                entries.get(0).officialPageUrl);
        assertEquals("", entries.get(1).officialPageUrl);
    }
}
