package br.com.mosaicotv;

import static org.junit.Assert.assertTrue;
import org.junit.Test;

/** Beta182: cache de live maior contra anti-robo. */
public class MeeTubeLoginCacheTest {
    @Test public void cacheAtLeastNinetyMinutes() {
        assertTrue(MeeTubeStreamResolver.CACHE_MS >= 90 * 60 * 1000L);
    }
}
