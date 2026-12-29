package br.com.mosaicotv;

/**
 * TESTE REMOVIVEL Alberta na TV (2026-12-28, ordem do Helber):
 * ela inteira na lateral do L, mapa sem tampar, boca mexendo com
 * a voz da Camila (honesto: a voz ainda nao e a dela), piscada e
 * capa/flutuacao animadas. Chave {@link #PREF_KEY} ligada por
 * padrao so neste teste; desligar/remover apaga a peca sem tocar
 * tarja, mapa, fila ou controle. Logica pura/testavel; quem
 * desenha e o host do L (Mosaico), acima do mapa.
 */
final class AlbertaTvTest {
    static final String PREF_KEY = "argos_alberta_teste";
    static final boolean DEFAULT_ENABLED = true;
    /** Rotulo honesto do teste na tela. */
    static final String LABEL = "TESTE \u00b7 voz Camila";

    private AlbertaTvTest() {
    }

    /** Boca 0..1: fala da Camila no inicio do slot (~18s). */
    static float mouthOpen(long elapsedMs, long durationMs) {
        long speakEnd = durationMs > 0
                ? Math.min(durationMs - 800L, 18000L) : 18000L;
        if (elapsedMs < 500L || elapsedMs > speakEnd) return 0f;
        double wave = Math.abs(Math.sin(elapsedMs / 95.0))
                * (0.55 + 0.45 * Math.sin(elapsedMs / 370.0));
        return (float) Math.max(0.12, Math.min(1.0, wave));
    }

    /** Piscada curta a cada ~3,4s. */
    static boolean blinking(long elapsedMs) {
        long phase = Math.floorMod(elapsedMs, 3400L);
        return phase >= 3200L && phase < 3320L;
    }

    /** Flutuacao vertical em unidades virtuais (-3..3). */
    static float floatOffset(long elapsedMs) {
        return (float) (Math.sin(elapsedMs / 620.0) * 3.0);
    }

    /** Balanco da capa/corpo em graus (-1,2..1,2). */
    static float swayDegrees(long elapsedMs) {
        return (float) (Math.sin(elapsedMs / 840.0) * 1.2);
    }

    /**
     * Altura da zona reservada dela acima dos detalhes/mapa.
     * Com mapa, ela cabe inteira na area acima do quadro e os
     * detalhes/validade ficam abaixo dela, sem tampar o mapa.
     * Sem mapa, ocupa a metade superior e os detalhes respiram
     * na metade inferior. Area curta demais = 0 (nao entra
     * cortada nunca: cabeca e pes inteiros ou nada).
     */
    static float zoneHeightUnits(float availUnits,
            boolean insetShowing) {
        if (availUnits < 120f) return 0f;
        float zone = insetShowing
                ? Math.min(availUnits * 0.62f, 150f)
                : Math.min(availUnits * 0.52f, 225f);
        float details = availUnits - zone;
        if (details < (insetShowing ? 42f : 110f)) {
            zone = availUnits - (insetShowing ? 42f : 110f);
        }
        return zone >= 90f ? zone : 0f;
    }
}
