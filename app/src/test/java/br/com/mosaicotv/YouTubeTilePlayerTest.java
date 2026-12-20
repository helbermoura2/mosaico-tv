package br.com.mosaicotv;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/** The tile player loads the IFrame API from the privacy-enhanced
 * (nocookie) host, so lives that refuse the standard embed (T13's 24/7
 * signal, error 153) can play inside the tile, and it identifies itself
 * to YouTube as the app (br.com.mosaicotv): a page that presents itself
 * as youtube.com is refused as a self-embed (player error 152). The HTML
 * is built by a pure static helper so these tests need no WebView. */
public class YouTubeTilePlayerTest {

    @Test
    public void playerHtmlUsesNocookieHost() {
        String html = YouTubeTilePlayer.playerHtml("h5efji0_wtQ");
        assertTrue(html.contains("host:'https://www.youtube-nocookie.com'"));
        assertTrue(html.contains("videoId:'h5efji0_wtQ'"));
        assertTrue(html.contains("https://www.youtube.com/iframe_api"));
        assertTrue(html.contains("autoplay:1"));
        assertTrue(html.contains("mute:1"));
        assertTrue(html.contains("playsinline:1"));
    }

    @Test
    public void playerHtmlKeepsNocookieHostForOtherChannels() {
        // The nocookie host is used for every channel, not only T13: it is
        // the same IFrame player, so the approved channels play as before.
        String html = YouTubeTilePlayer.playerHtml("uYkIREpKUUs");
        assertTrue(html.contains("host:'https://www.youtube-nocookie.com'"));
        assertTrue(html.contains("videoId:'uYkIREpKUUs'"));
    }

    @Test
    public void playerHtmlIdentifiesAppOrigin() {
        // The embedder identity is what YouTube checks: origin and
        // widget_referrer must name the app, never youtube.com.
        String html = YouTubeTilePlayer.playerHtml("h5efji0_wtQ");
        assertTrue(html.contains("origin:'https://br.com.mosaicotv'"));
        assertTrue(html.contains("widget_referrer:'https://br.com.mosaicotv'"));
    }

    @Test
    public void playerHtmlKeepsCheckingLiveEdgeAfterTune() {
        // Regressão beta127 (atraso de 12h+ no mosaico): a checagem
        // única no primeiro PLAYING era consumida antes de a borda
        // real da live existir e o tile ficava no começo da janela
        // DVR. A página agora usa seekableEnd (janela DVR real) e
        // repete a checagem nos primeiros minutos da sintonia.
        String html = YouTubeTilePlayer.playerHtml("h5efji0_wtQ");
        assertTrue(html.contains("getProgressState"));
        assertTrue(html.contains("seekableEnd"));
        assertTrue(html.contains("setInterval(startAtLiveEdge,10000)"));
        assertTrue(html.contains("liveEdgeDeadline"));
        assertTrue(html.contains("pendingLiveEdge=true;liveEdgeDeadline"));
    }

    @Test
    public void playerHtmlHasFrozenTileWatchdog() {
        // Regressão beta128 (mosaico de 2: TN travada, C9N normal):
        // PAUSED/CUED era ignorado e PLAYING com posição parada
        // nunca era detectado. A página manda heartbeat e sabe
        // retomar; o host decide retomar/reconectar.
        String html = YouTubeTilePlayer.playerHtml("h5efji0_wtQ");
        assertTrue(html.contains("tick:"));
        assertTrue(html.contains("getPlayerState()"));
        assertTrue(html.contains("getCurrentTime()"));
        assertTrue(html.contains("function resumeLive()"));
        assertTrue(html.contains("player.playVideo()"));
        assertTrue(YouTubeTilePlayer.frozenPosition(120.0, 120.2));
        assertFalse(YouTubeTilePlayer.frozenPosition(120.0, 125.0));
        assertFalse(YouTubeTilePlayer.frozenPosition(-1, 120.0));
    }

    @Test
    public void playerHtmlRejectsInvalidVideoId() {
        try {
            YouTubeTilePlayer.playerHtml("not-a-video-id");
            fail("expected IllegalArgumentException");
        } catch (IllegalArgumentException expected) {
            // expected
        }
    }
}
