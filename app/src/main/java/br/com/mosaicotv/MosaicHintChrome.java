package br.com.mosaicotv;

/**
 * Legenda de botões do mosaico (beta152, foto do Helber na
 * beta151): pequena, translúcida e encostada na borda
 * inferior, para não competir com as quadras de baixo.
 * Some sozinha em poucos segundos e, depois de sumir, só
 * volta com entrada do controle — relayout sem tecla não
 * a traz de volta.
 */
final class MosaicHintChrome {
    static final int TEXT_SIZE_SP = 11;
    static final int HORIZONTAL_PADDING_DP = 12;
    static final int VERTICAL_PADDING_DP = 4;
    static final int BOTTOM_MARGIN_DP = 6;
    /** Fundo vidro fumê obsidian a 42%: translúcido sobre o vídeo. */
    static final int BACKGROUND_COLOR = 0x6B0D1017;
    static final int STROKE_COLOR = 0x38FFFFFF;
    static final int TEXT_COLOR = 0xEBFFFFFF;
    static final long VISIBLE_MS = 3500L;
    static final long FADE_MS = 450L;

    private MosaicHintChrome() {
    }

    /**
     * A legenda só aparece no mosaico, com a grade na tela,
     * fora da home, do YouTube e da tela cheia, e nunca
     * depois do auto-sumir sem uma tecla no meio.
     */
    static boolean shouldShow(boolean mosaic, boolean homeShowing,
            boolean rootVisible, boolean youtubeOpen,
            boolean fullscreen, boolean autoHidden) {
        return mosaic && !homeShowing && rootVisible
                && !youtubeOpen && !fullscreen && !autoHidden;
    }
}
