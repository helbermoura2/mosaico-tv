package br.com.mosaicotv;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

/** Teto de decode do mosaico: 720p/tile, cheio em tela cheia. */
public class DecodeCapTest {

    @Test public void mosaicCapsAt720pOrTileSize() {
        // 4 quadros em tela 4K: tile grande, teto 720p.
        assertArrayEquals(new int[]{1280, 720},
                DecodeCap.capFor(4, 1920, 1080));
        assertArrayEquals(new int[]{1280, 720},
                DecodeCap.capFor(2, 1920, 2160));
        assertArrayEquals(new int[]{1280, 720},
                DecodeCap.capFor(3, 0, 0));
        // Tile menor que 720p: teto é o tile (piso 854x480).
        assertArrayEquals(new int[]{960, 540},
                DecodeCap.capFor(4, 960, 540));
        assertArrayEquals(new int[]{854, 480},
                DecodeCap.capFor(4, 480, 270));
    }

    @Test public void fullscreenAndSingleHaveNoCap() {
        assertNull(DecodeCap.capFor(1, 1920, 1080));
        assertNull(DecodeCap.capFor(0, 0, 0));
    }
}
