package br.com.mosaicotv;

/**
 * Teto de decode por tile no mosaico (ideia do dono
 * 2026-12-18: "em mosaico 2, 3 ou 4 telas, diminuir para
 * 720p não ajuda?" — ajuda: 4 decoders 1080p/4K num Fire
 * Stick disputam hardware à toa num quadro de 1/4 da tela).
 * Mosaico: no máximo 720p, ou o tamanho real do tile se
 * menor (piso 854x480 p/ nunca ficar sem variante jogável).
 * Tela cheia/Retomar/canal único: sem teto, qualidade cheia.
 * Só limita o decode adaptativo (HLS/DASH/Kick nativo);
 * YouTube (WebView) não permite forçar e não é forçado.
 * O selo SD/HD/Full HD/4K continua o do sinal real.
 */
final class DecodeCap {
    private DecodeCap() {
    }

    static final int MAX_WIDTH = 1280;
    static final int MAX_HEIGHT = 720;
    static final int FLOOR_WIDTH = 854;
    static final int FLOOR_HEIGHT = 480;

    /**
     * {largura, altura} máximas do decode, ou null sem teto
     * (menos de 2 telas). Tile ainda sem medida: 720p.
     */
    static int[] capFor(int mosaicTiles, int tileWidthPx,
                        int tileHeightPx) {
        if (mosaicTiles < 2) return null;
        int width = tileWidthPx > 0
                ? Math.min(MAX_WIDTH,
                        Math.max(FLOOR_WIDTH, tileWidthPx))
                : MAX_WIDTH;
        int height = tileHeightPx > 0
                ? Math.min(MAX_HEIGHT,
                        Math.max(FLOOR_HEIGHT, tileHeightPx))
                : MAX_HEIGHT;
        return new int[]{width, height};
    }
}
