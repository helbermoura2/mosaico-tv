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
        // DVR. A página usa seekableEnd (janela DVR real) e repete
        // a checagem.
        String html = YouTubeTilePlayer.playerHtml("h5efji0_wtQ");
        assertTrue(html.contains("getProgressState"));
        assertTrue(html.contains("seekableEnd"));
        assertTrue(html.contains("setInterval(startAtLiveEdge,10000)"));
    }

    @Test
    public void liveEdgeGuardNeverExpires() {
        // Regressão beta134 (Helber, 2026-12-21: "as vezes volta 12
        // horas de video sozinho"): a guarda da beta127 morria em
        // 3 minutos ou ao confirmar uma vez perto da borda. Se a
        // sintonia passava disso em buffer/propaganda, o seek era
        // ignorado, o player resetava para o começo da janela ou a
        // quadra era reaproveitada/adotada já atrás, ela ficava
        // 12h atrás para sempre. A guarda agora vale a vida toda
        // da quadra, sem prazo nem confirmação que a desligue:
        // tocando e mais de 60 s atrás da borda, busca a borda;
        // pausado não briga e vídeo que não é live não é puxado.
        String html = YouTubeTilePlayer.playerHtml("h5efji0_wtQ");
        assertFalse(html.contains("liveEdgeDeadline"));
        assertFalse(html.contains("pendingLiveEdge"));
        assertTrue(html.contains("edge-position>60"));
        assertTrue(html.contains("getPlayerState()!==1"));
        assertTrue(html.contains("vd.isLive===false"));
        assertTrue(html.contains("startAtLiveEdge(true)"));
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
