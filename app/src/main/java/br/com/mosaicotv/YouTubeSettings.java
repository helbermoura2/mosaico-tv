package br.com.mosaicotv;

/**
 * Ajuste do YouTube interno (Fase 4), puro/testável: a chave
 * persistida do toggle e o rótulo dele no menu. Quem lê/escreve o
 * SharedPreferences é a MainActivity.
 *
 * Desligado é o padrão e preserva o comportamento de sempre: o
 * botão YouTube abre o aplicativo da TV (externo, sem L lá dentro).
 * Ligado, o botão abre o youtube.com/tv (leanback) numa WebView
 * tela cheia dentro do Mosaico, e os alertas do Argos recolhem o
 * vídeo em L como em qualquer canal — sem recarregar a página.
 */
final class YouTubeSettings {
    /** "Abrir YouTube dentro do Mosaico"; padrão desligado. */
    static final String PREF_YOUTUBE_INTERNAL = "youtube_internal";
    static final boolean DEFAULT_INTERNAL = false;

    private YouTubeSettings() {
    }

    static String toggleLabel(boolean enabled) {
        return "Abrir YouTube dentro do Mosaico: "
                + (enabled ? "Ligado" : "Desligado");
    }
}
