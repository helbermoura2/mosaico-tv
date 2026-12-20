package br.com.mosaicotv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * YouTube interno (Fase 4): constantes puras do leanback, allowlist
 * de navegação e o toggle desligado por padrão. Nenhum teste aqui
 * precisa de WebView — o comportamento na TV é veredito do aparelho.
 */
public class YouTubeLeanbackPlayerTest {

    @Test public void leanbackUrlIsTheTvInterfaceOverHttps() {
        assertEquals("https://www.youtube.com/tv",
                YouTubeLeanbackPlayer.LEANBACK_URL);
        assertTrue(YouTubeLeanbackPlayer.isAllowedUrl(
                YouTubeLeanbackPlayer.LEANBACK_URL));
    }

    @Test public void userAgentPresentsAsSmartTvNotMobile() {
        String ua = YouTubeLeanbackPlayer.USER_AGENT;
        assertTrue(ua.contains("SMART-TV"));
        assertTrue(ua.contains("TV Safari"));
        assertFalse(ua.contains("Mobile"));
        assertFalse(ua.contains("Android"));
    }

    @Test public void loadWatchdogHasAHonestDeadline() {
        assertTrue(YouTubeLeanbackPlayer.LOAD_TIMEOUT_MS >= 10_000);
        assertTrue(YouTubeLeanbackPlayer.LOAD_TIMEOUT_MS <= 60_000);
    }

    @Test public void allowlistCoversLeanbackAndGoogleLogin() {
        assertTrue(YouTubeLeanbackPlayer.isAllowedUrl(
                "https://www.youtube.com/tv"));
        assertTrue(YouTubeLeanbackPlayer.isAllowedUrl(
                "https://youtube.com/tv#/watch?v=abc"));
        assertTrue(YouTubeLeanbackPlayer.isAllowedUrl(
                "https://accounts.google.com/signin"));
        assertTrue(YouTubeLeanbackPlayer.isAllowedUrl(
                "https://accounts.youtube.com/accounts/SetSID"));
        assertTrue(YouTubeLeanbackPlayer.isAllowedUrl(
                "https://consent.youtube.com/m?continue=x"));
        assertTrue(YouTubeLeanbackPlayer.isAllowedUrl(
                "https://www.google.com.br/accounts"));
        assertTrue(YouTubeLeanbackPlayer.isAllowedUrl(
                "https://accounts.google.com.br/signin"));
        assertTrue(YouTubeLeanbackPlayer.isAllowedUrl(
                "https://youtu.be/abc"));
    }

    @Test public void allowlistBlocksEverythingElse() {
        assertFalse(YouTubeLeanbackPlayer.isAllowedUrl(null));
        assertFalse(YouTubeLeanbackPlayer.isAllowedUrl(""));
        assertFalse(YouTubeLeanbackPlayer.isAllowedUrl("about:blank"));
        assertFalse(YouTubeLeanbackPlayer.isAllowedUrl(
                "http://www.youtube.com/tv"));
        assertFalse(YouTubeLeanbackPlayer.isAllowedUrl(
                "intent://www.youtube.com/#Intent;end"));
        assertFalse(YouTubeLeanbackPlayer.isAllowedUrl(
                "https://www.example.com/"));
        // Host que só contém a marca no nome não é a marca.
        assertFalse(YouTubeLeanbackPlayer.isAllowedUrl(
                "https://notyoutube.com/tv"));
        assertFalse(YouTubeLeanbackPlayer.isAllowedUrl(
                "https://youtube.com.evil.com/tv"));
        assertFalse(YouTubeLeanbackPlayer.isAllowedUrl(
                "https://google.evil.com/signin"));
        assertFalse(YouTubeLeanbackPlayer.isAllowedUrl(
                "https://accounts.google.com.evil.com/signin"));
    }

    @Test public void internalToggleDefaultsOffExternalUntouched() {
        assertFalse(YouTubeSettings.DEFAULT_INTERNAL);
        assertEquals("youtube_internal",
                YouTubeSettings.PREF_YOUTUBE_INTERNAL);
        assertEquals("Abrir YouTube dentro do Mosaico: Desligado",
                YouTubeSettings.toggleLabel(false));
        assertEquals("Abrir YouTube dentro do Mosaico: Ligado",
                YouTubeSettings.toggleLabel(true));
    }
}
