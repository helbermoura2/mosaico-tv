package br.com.mosaicotv;

import static org.junit.Assert.assertTrue;
import org.junit.Test;

/** Beta182: cache de live maior contra anti-robo. */
public class YouTubeLoginCacheTest {
    @Test public void cacheAtLeastNinetyMinutes() {
        assertTrue(YouTubeVisitorResolver.CACHE_MS >= 90 * 60 * 1000L);
    }
}
