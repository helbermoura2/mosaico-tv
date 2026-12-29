package br.com.mosaicotv;

/**
 * TESTE REMOVIVEL Alberta na TV v2 ESPETACULAR (2026-12-28,
 * ordem do Helber apos reprovar a v1: recorte horroroso e boca
 * pintada). Ela mesma, inteira, em quadros REAIS do voo verde
 * aprovado: entra voando, para de frente flutuando com cabelo
 * e capa vivos em loop real, boca real deformada por malha
 * (textura dela, nada pintado) enquanto a Camila fala. Mapa
 * abaixo intocado, sem tampar. Chave PREF_KEY ligada por
 * padrao so neste teste. Logica pura/testavel; quem desenha
 * e o host do L (Mosaico), acima do mapa.
 */
final class AlbertaTvTest {
    static final String PREF_KEY = "argos_alberta_teste";
    static final boolean DEFAULT_ENABLED = true;
    static final String LABEL = "ALBERTA \u00b7 TESTE \u00b7 voz Camila";
    /** Quadros reais no atlas: entrada voando + loop flutuando. */
    static final int ENTRANCE_FRAMES = 20;
    static final int LOOP_FIRST = 20;
    static final int LOOP_LAST = 47;
    static final long FRAME_MS = 83L;

    private AlbertaTvTest() {
    }

    /**
     * Quadro do atlas pelo tempo do L: entrada uma vez
     * (voando ate parar de frente), depois loop vai-e-vem
     * dos quadros reais flutuando (cabelo/capa/corpo vivos,
     * sem salto de volta ao inicio).
     */
    static int frameIndex(long elapsedMs) {
        long frame = Math.max(0L, elapsedMs) / FRAME_MS;
        if (frame < ENTRANCE_FRAMES) return (int) frame;
        int span = LOOP_LAST - LOOP_FIRST;
        long cycle = (frame - ENTRANCE_FRAMES) % (2L * span);
        return cycle <= span
                ? LOOP_FIRST + (int) cycle
                : LOOP_LAST - (int) (cycle - span);
    }

    /** Boca 0..1: fala da Camila no inicio do slot (~18s). */
    static float mouthOpen(long elapsedMs, long durationMs) {
        long speakStart = ENTRANCE_FRAMES * FRAME_MS;
        long speakEnd = durationMs > 0
                ? Math.min(durationMs - 800L, 18000L) : 18000L;
        if (elapsedMs < speakStart || elapsedMs > speakEnd) return 0f;
        double wave = Math.abs(Math.sin(elapsedMs / 95.0))
                * (0.55 + 0.45 * Math.sin(elapsedMs / 370.0));
        return (float) Math.max(0.10, Math.min(1.0, wave));
    }

    /**
     * Altura da zona reservada dela acima dos detalhes/mapa.
     * Com mapa, ela cabe inteira acima do quadro e os
     * detalhes/validade ficam abaixo dela, sem tampar o
     * mapa. Area curta demais = 0 (nunca cortada).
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
