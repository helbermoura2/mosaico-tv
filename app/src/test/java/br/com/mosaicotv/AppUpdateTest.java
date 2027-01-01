package br.com.mosaicotv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/** Manifesto de atualizacao nunca pode vir do cache do CDN. */
public class AppUpdateTest {
    @Test
    public void manifestUrlBreaksCdnCache() {
        String feed = "https://raw.githubusercontent.com/helbermoura2/cena-downloads/mosaico-tv/latest.json";
        assertEquals(feed + "?t=123", AppUpdate.freshManifestUrl(feed, 123L));
        assertEquals(feed + "?x=1&t=123", AppUpdate.freshManifestUrl(feed + "?x=1", 123L));
        assertTrue(AppUpdate.validUrl(AppUpdate.freshManifestUrl(feed, 123L)));
    }

    @Test
    public void downloadLimitFitsCobaltApk() {
        // APK com Cobalt embutido tem mais de 140 MB; teto antigo de
        // 100 MB abortava a atualizacao no aparelho (beta220 -> beta221).
        assertTrue(AppUpdate.MAX_APK_BYTES > 200L * 1024 * 1024);
    }
}
