package br.com.mosaicotv;

import android.app.ActivityManager;
import android.content.Context;

/**
 * Teto de desempenho do aparelho (dado do dono 2026-12-18: o
 * Mosaico roda num Fire TV Stick 4K Max, não na TV — GPU/CPU
 * modestas, 2 GB de RAM, decoders disputando com 4 tiles).
 * Aparelho modesto mantém o mesmo visual premium e animação
 * contínua, com menos trabalho por frame: taxa viva menor,
 * menos partículas/faixas de vidro, sem shader novo por frame.
 * TV forte continua no teto cheio de sempre.
 */
final class PerfTier {
    private PerfTier() {
    }

    /**
     * Modesto: low-RAM declarado, até ~3 GB de RAM total
     * (Fire Stick 4K Max tem 2 GB; irmãos mais fracos 1–1,5)
     * ou memory class apertada. Sem sinal nenhum, cheio.
     */
    static boolean modest(boolean lowRam, long totalMemMb,
                          int memoryClassMb) {
        if (lowRam) return true;
        if (totalMemMb > 0 && totalMemMb <= 3_072L) return true;
        return memoryClassMb > 0 && memoryClassMb <= 192;
    }

    /** Detecção real no aparelho, uma vez por painel. */
    static boolean detectModest(Context context) {
        try {
            ActivityManager manager = (ActivityManager)
                    context.getSystemService(
                            Context.ACTIVITY_SERVICE);
            if (manager == null) return false;
            ActivityManager.MemoryInfo info =
                    new ActivityManager.MemoryInfo();
            manager.getMemoryInfo(info);
            return modest(manager.isLowRamDevice(),
                    info.totalMem / (1024L * 1024L),
                    manager.getMemoryClass());
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    /**
     * Frame do loop vivo por vídeos simultâneos e teto do
     * aparelho. Modesto com 4 tiles: ~15 fps contínuos (fases
     * pelo relógio, sem salto) devolvendo a thread/GPU aos
     * decoders; canal único modesto ~24 fps; cheio como antes.
     */
    static long frameMs(int simultaneousVideos, boolean modest) {
        if (!modest) {
            return LivingColumn.frameMsForVideoLoad(
                    simultaneousVideos);
        }
        if (simultaneousVideos >= 4) return 66L;
        if (simultaneousVideos == 3) return 50L;
        return 42L;
    }

    /** Faixas do vidro do card: menos retângulos, mesmo visual. */
    static int glassBands(int fullBands, boolean modest) {
        return modest ? Math.max(3, fullBands / 3) : fullBands;
    }

    /** Passo das partículas de chuva (2 = metade das gotas). */
    static int rainStride(boolean modest) {
        return modest ? 2 : 1;
    }

    /** Camadas do brilho viajando. */
    static int shineLayers(boolean modest) {
        return modest ? 2 : 3;
    }
}
