package br.com.mosaicotv;

import org.junit.Test;

import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

/** The tile player loads the IFrame API from the privacy-enhanced
 * (nocookie) host, so lives that refuse the standard embed (T13's 24/7
 * signal, error 153) can play inside the tile. The HTML is built by a pure
 * static helper so these tests need no WebView. */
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
    public void playerHtmlRejectsInvalidVideoId() {
        try {
            YouTubeTilePlayer.playerHtml("not-a-video-id");
            fail("expected IllegalArgumentException");
        } catch (IllegalArgumentException expected) {
            // expected
        }
    }
}
