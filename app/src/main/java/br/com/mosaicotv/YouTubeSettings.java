package br.com.mosaicotv;

/**
 * Escolha do botão YouTube, pura/testável: os quatro modos, a chave
 * persistida e os rótulos do menu. Quem lê/escreve o
 * SharedPreferences é a MainActivity.
 *
 * - {@link #MODE_INTERNAL}: YouTube oficial dentro do Mosaico
 *   (leanback em WebView, Fase 4); os alertas do Argos recolhem o
 *   vídeo em L como em qualquer canal. Anúncio vem junto, é o
 *   YouTube oficial.
 * - {@link #MODE_MEETUBE_INTERNAL}: MeeTube embutido no Mosaico
 *   (módulo :meetube vendorizado, GPL-3.0): sem anúncio e com L,
 *   sem instalar app separado.
 * - {@link #MODE_MEETUBE}: chama o aplicativo MeeTube TV instalado
 *   no aparelho (sem anúncio, sem L — outro app em tela cheia não
 *   recolhe).
 * - {@link #MODE_TV_APP}: aplicativo do YouTube da TV, o caminho
 *   de sempre, sem L lá dentro.
 *
 * Migração da beta122: sem o modo gravado, vale o toggle antigo
 * {@link #PREF_YOUTUBE_INTERNAL} — ligado vira interno, desligado
 * (padrão) vira aplicativo da TV. Ninguém perde a escolha que já
 * fez; o MeeTube só entra se ele escolher.
 */
final class YouTubeSettings {
    /** Toggle da beta122; só serve de migração, não se grava mais. */
    static final String PREF_YOUTUBE_INTERNAL = "youtube_internal";
    static final boolean DEFAULT_INTERNAL = false;

    static final String PREF_YOUTUBE_MODE = "youtube_mode";
    static final String MODE_INTERNAL = "interno";
    static final String MODE_MEETUBE_INTERNAL = "meetube_interno";
    static final String MODE_MEETUBE = "meetube";
    static final String MODE_TV_APP = "tv";

    /** Pacote do MeeTube TV (app separado, instalado pelo usuário). */
    static final String MEETUBE_PACKAGE = "io.yash.meetube.tv";

    private YouTubeSettings() {
    }

    /** Modo vigente: o gravado, ou a migração do toggle antigo.
     * Valor desconhecido cai na migração, nunca num modo inventado. */
    static String resolveMode(String storedMode, boolean legacyInternal) {
        if (MODE_INTERNAL.equals(storedMode)
                || MODE_MEETUBE_INTERNAL.equals(storedMode)
                || MODE_MEETUBE.equals(storedMode)
                || MODE_TV_APP.equals(storedMode))
            return storedMode;
        return legacyInternal ? MODE_INTERNAL : MODE_TV_APP;
    }

    static String[] modes() {
        return new String[]{MODE_INTERNAL, MODE_MEETUBE_INTERNAL, MODE_MEETUBE, MODE_TV_APP};
    }

    static String modeLabel(String mode) {
        if (MODE_INTERNAL.equals(mode))
            return "Oficial dentro do Mosaico (com L)";
        if (MODE_MEETUBE_INTERNAL.equals(mode))
            return "MeeTube sem anúncio dentro do Mosaico (com L)";
        if (MODE_MEETUBE.equals(mode))
            return "MeeTube sem anúncio (app separado, sem L)";
        return "Aplicativo do YouTube da TV";
    }

    /** Linha do menu com a marca da escolha atual, como o formato
     * de imagem já faz. */
    static String menuLabel(String mode, String currentMode) {
        return (mode.equals(currentMode) ? "✓  " : "     ")
                + modeLabel(mode);
    }
}
