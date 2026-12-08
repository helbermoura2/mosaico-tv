package br.com.mosaicotv;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

/** Unit tests for the server-clock reference used by the live snapshot fetch. */
public class NewsLiveRepositoryTest {

    @Test
    public void prefersServerDateHeader() {
        assertEquals(1796707721L,
                NewsLiveRepository.resolveNow("Tue, 08 Dec 2026 05:28:41 GMT", 0L));
    }

    @Test
    public void fallsBackToDeviceClock() {
        assertEquals(123L, NewsLiveRepository.resolveNow(null, 123L));
        assertEquals(123L, NewsLiveRepository.resolveNow("not a date", 123L));
        assertEquals(123L, NewsLiveRepository.resolveNow("", 123L));
        assertEquals(123L, NewsLiveRepository.resolveNow("   ", 123L));
    }
}
