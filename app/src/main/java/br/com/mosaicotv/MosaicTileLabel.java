package br.com.mosaicotv;

/**
 * Nome do canal na quadra do mosaico (beta153, pedido do
 * Helber em 2026-12-22: "colocar o nome dos canais no
 * mosaico em cima no canto e nao embaixo"): pílula pequena
 * e translúcida no canto superior esquerdo da quadra, sem
 * competir com o vídeo nem com o selo Áudio, que mora no
 * canto superior direito — a margem final reservada impede
 * os dois de se encostarem mesmo com nome longo (o nome
 * encolhe com reticências antes de chegar no selo).
 */
final class MosaicTileLabel {
    static final int TEXT_SIZE_SP = 12;
    static final int HORIZONTAL_PADDING_DP = 10;
    static final int VERTICAL_PADDING_DP = 4;
    static final int TOP_MARGIN_DP = 10;
    static final int START_MARGIN_DP = 12;
    /** Espaço reservado no canto direito para o selo Áudio. */
    static final int END_RESERVE_DP = 96;
    /** Fundo vidro fumê obsidian a 60%: legível sobre vídeo claro, discreto. */
    static final int BACKGROUND_COLOR = 0x990D1017;
    static final int STROKE_COLOR = 0x3BFFFFFF;
    static final int TEXT_COLOR = 0xF5FFFFFF;

    private MosaicTileLabel() {
    }

    /**
     * O nome só aparece nas quadras do mosaico (2/3/4): fora
     * da prévia da home e da tela cheia, onde o canal já é
     * identificado pelo display de troca e pelo menu.
     */
    static boolean shouldShow(boolean mosaic, boolean homePreview) {
        return mosaic && !homePreview;
    }
}
