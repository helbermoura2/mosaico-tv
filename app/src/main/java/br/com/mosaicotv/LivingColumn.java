package br.com.mosaicotv;

/**
 * Matemática pura do L vivo premium (beta104): fases de brilho,
 * rolante de municípios, destaque das instruções, fração de
 * validade, contagem de valores de mercado e desenho progressivo
 * da sparkline. Sem Android e sem alocação no caminho de desenho
 * (só {@link #countValue} monta a string do valor contando, que é
 * o próprio texto desenhado naquele frame).
 *
 * Regra do dono: sempre o máximo, sempre premium, sempre animado
 * enquanto na tela — mas contido: brilho viajando sem strobe,
 * rolante com pausa legível nas pontas e loop sem emenda
 * (vai-e-volta suave, nunca salto), destaque sutil linha a linha
 * com o texto sempre legível. Reduced motion congela tudo na pose
 * completa (quem chama passa elapsed grande / progresso 1).
 */
final class LivingColumn {
    private LivingColumn() {
    }

    /** Frame do loop vivo: ~30 fps, custo só com o L aberto. */
    static final long FRAME_MS = 33L;

    /**
     * Taxa do loop vivo conforme vídeos simultâneos decodificando:
     * canal único/2 quadros mantém ~30 fps; mosaico de 3 desce a
     * ~24 fps e o de 4 a 20 fps — animação continua contínua e
     * premium (fases pelo relógio, sem salto), mas a thread
     * principal devolve fôlego aos 4 decodes/superfícies, que é
     * onde o L engasgava na TV com 4 canais.
     */
    static long frameMsForVideoLoad(int simultaneousVideos) {
        if (simultaneousVideos >= 4) return 50L;
        if (simultaneousVideos == 3) return 42L;
        return FRAME_MS;
    }
    /** Um ciclo completo do brilho dourado viajando. */
    static final long SHINE_LOOP_MS = 3_600L;
    /**
     * Pausa legível do rolante no início e no fim do ciclo:
     * tempo de ler a janela inteira antes de andar (correção
     * do dono 2026-12-18: rolante rápido demais p/ ler).
     */
    static final long SCROLL_PAUSE_MS = 2_600L;
    /**
     * Velocidade média do rolante em unidades virtuais por
     * segundo: ~meia linha de resumo por segundo (pico do
     * smoothstep 1,5x = 9 u/s), leitura confortável na TV.
     */
    static final float SCROLL_UNITS_PER_SECOND = 6f;
    /** Tempo de cada linha de instrução em destaque. */
    static final long INSTRUCTION_STEP_MS = 1_500L;
    /** Contagem do valor do card até o valor real. */
    static final long COUNT_MS = 1_400L;
    /** Desenho progressivo da sparkline até a ponta real. */
    static final long SPARK_MS = 1_600L;
    /** Atraso entre cards para a entrada não ser em uníssono. */
    static final long CARD_STAGGER_MS = 160L;

    private static float wrap(float phase) {
        return phase - (float) Math.floor(phase);
    }

    private static float clamp01(float value) {
        return Math.max(0f, Math.min(1f, value));
    }

    /** Fase 0..1 de um loop pelo relógio monotônico. */
    static float phase(long elapsedMs, long loopMs) {
        if (loopMs <= 0) return 0f;
        long local = Math.floorMod(elapsedMs, loopMs);
        return local / (float) loopMs;
    }

    /**
     * Centro da faixa de brilho como fração da largura da peça:
     * nasce fora à esquerda (-0,35), atravessa e sai à direita
     * (1,35), uma vez por ciclo — viagem contínua, sem strobe.
     */
    static float shineCenter(float phase) {
        return -0.35f + 1.7f * wrap(phase);
    }

    /** Opacidade do brilho: zero fora da peça, pico no meio. */
    static float shineAlpha(float phase) {
        float p = wrap(phase);
        if (p < 0.08f || p > 0.92f) return 0f;
        return (float) Math.sin((p - 0.08f) / 0.84f * Math.PI);
    }

    /**
     * Duração da viagem do rolante para o excesso dado: velocidade
     * constante legível, com piso para excesso pequeno não virar
     * tremida e teto para lista enorme não prender o ciclo.
     */
    static long scrollTravelMs(float overflowUnits) {
        if (overflowUnits <= 0f) return 0L;
        long travel = Math.round(
                overflowUnits / SCROLL_UNITS_PER_SECOND * 1000f);
        return Math.max(3_000L, Math.min(40_000L, travel));
    }

    /** Ciclo inteiro do rolante: pausa, desce, pausa, volta. */
    static long scrollCycleMs(float overflowUnits) {
        if (overflowUnits <= 0f) return 0L;
        return 2L * SCROLL_PAUSE_MS + 2L * scrollTravelMs(overflowUnits);
    }

    /**
     * Deslocamento do rolante (0..overflowUnits) no instante dado:
     * pausa legível no topo, descida suave (smoothstep) até o fim
     * da lista completa, pausa legível no fim e volta suave ao
     * topo — loop sem emenda e sem salto, lista inteira sempre
     * alcançável, nunca "+3". Sem excesso, parado em 0.
     */
    static float scrollOffset(long elapsedMs, float overflowUnits) {
        if (overflowUnits <= 0f) return 0f;
        long travel = scrollTravelMs(overflowUnits);
        long cycle = 2L * SCROLL_PAUSE_MS + 2L * travel;
        long local = Math.floorMod(elapsedMs, cycle);
        if (local < SCROLL_PAUSE_MS) return 0f;
        local -= SCROLL_PAUSE_MS;
        if (local < travel) {
            return overflowUnits * smooth(local / (float) travel);
        }
        local -= travel;
        if (local < SCROLL_PAUSE_MS) return overflowUnits;
        local -= SCROLL_PAUSE_MS;
        return overflowUnits * (1f - smooth(local / (float) travel));
    }

    /**
     * Rolante paginado p/ caber na duração do aviso (Defesa
     * Civil teto ~17 s): telas de {@code viewportLines} linhas,
     * cada uma parada o tempo de ler, transição suave de
     * 450 ms entre telas, última tela alcançada e pausada
     * antes do fim — lista completa legível até o fim sem
     * acelerar ilegível. Devolve deslocamento em unidades.
     */
    static float pagedScrollOffset(long elapsedMs, int totalLines,
                                   int viewportLines,
                                   float lineHeightUnits,
                                   long durationMs) {
        if (totalLines <= viewportLines || viewportLines <= 0
                || durationMs <= 0) {
            return 0f;
        }
        int pages = (totalLines + viewportLines - 1)
                / viewportLines;
        float overflow = (totalLines - viewportLines)
                * lineHeightUnits;
        long dwell = Math.max(1L, durationMs / pages);
        long elapsed = Math.max(0L, elapsedMs);
        int page = (int) Math.min(pages - 1, elapsed / dwell);
        float offset = page * viewportLines * lineHeightUnits;
        long within = elapsed - page * dwell;
        long transition = 450L;
        if (page < pages - 1 && within > dwell - transition) {
            float t = smooth(
                    (within - (dwell - transition))
                            / (float) transition);
            offset += viewportLines * lineHeightUnits * t;
        }
        return Math.min(overflow, offset);
    }

    /** O rolante contínuo cabe legível na duração do aviso? */
    static boolean scrollFitsDuration(float overflowUnits,
                                      long durationMs) {
        if (overflowUnits <= 0f) return true;
        if (durationMs <= 0) return false;
        return SCROLL_PAUSE_MS + scrollTravelMs(overflowUnits)
                + SCROLL_PAUSE_MS <= durationMs;
    }

    private static float smooth(float t) {
        t = clamp01(t);
        return t * t * (3f - 2f * t);
    }

    /**
     * Linha de instrução em destaque: avança linha a linha e
     * volta ao início, sempre uma linha real da lista.
     */
    static int instructionHighlight(long elapsedMs, int lineCount) {
        if (lineCount <= 0) return -1;
        long step = Math.max(0L, elapsedMs) / INSTRUCTION_STEP_MS;
        return (int) (step % lineCount);
    }

    /**
     * Reparte as linhas visíveis entre municípios (A) e
     * instruções (B) quando os dois não cabem inteiros: cada um
     * ganha pelo menos 2 linhas (havendo espaço), o resto é
     * proporcional ao tamanho real de cada lista e ninguém passa
     * do que precisa — a sobra vai para quem ainda rola. O que
     * não couber rola/destaca em ciclo, nunca é cortado.
     * Resultado empacotado (A nos 32 bits altos, B nos baixos)
     * para o desenho não alocar por frame.
     */
    static long allocateViewports(int desiredA, int desiredB,
                                  int slots) {
        int a = Math.max(0, desiredA);
        int b = Math.max(0, desiredB);
        int total = Math.max(0, slots);
        if (a + b <= total) return pack(a, b);
        if (a == 0) return pack(0, Math.min(b, total));
        if (b == 0) return pack(Math.min(a, total), 0);
        int minEach = total >= 4 ? 2 : 1;
        int viewA = Math.max(minEach,
                Math.round(total * a / (float) (a + b)));
        viewA = Math.min(viewA, Math.min(a, total - minEach));
        int viewB = total - viewA;
        if (viewB > b) {
            viewB = b;
            viewA = Math.min(a, total - viewB);
        }
        return pack(viewA, viewB);
    }

    private static long pack(int a, int b) {
        return ((long) a << 32) | (b & 0xffffffffL);
    }

    static int viewportA(long packed) {
        return (int) (packed >> 32);
    }

    static int viewportB(long packed) {
        return (int) packed;
    }

    /**
     * Reparte a altura dos cards da lateral cheia (puro,
     * sem Android: mora aqui p/ teste unitario sem mock):
     * soma exata da area (sem preto morto), peso pelas linhas desejadas
     * com piso de uma linha visivel por card.
     */
    static float[] distributeCardHeights(int[] desired, int blocks,
                                         float area, float gap,
                                         float minHeight) {
        float[] heights = new float[desired.length];
        if (blocks <= 0 || area <= 0f) return heights;
        float available = Math.max(0f, area - gap * (blocks - 1));
        float weightSum = 0f;
        for (int d : desired) {
            if (d > 0) weightSum += Math.max(1, Math.min(d, 6));
        }
        float assigned = 0f;
        int last = -1;
        for (int i = 0; i < desired.length; i++) {
            if (desired[i] <= 0) continue;
            float weight = Math.max(1, Math.min(desired[i], 6));
            heights[i] = Math.max(Math.min(minHeight, available),
                    available * weight / weightSum);
            assigned += heights[i];
            last = i;
        }
        if (last >= 0) {
            heights[last] = Math.max(0f,
                    heights[last] + (available - assigned));
        }
        return heights;
    }

    /**
     * Deslocamento (em linhas, fracionário) da janela das
     * instruções para acompanhar o destaque viajando: a linha
     * ativa fica perto do meio da janela, a janela desliza suave
     * no começo de cada passo e rebobina ao voltar à primeira
     * linha. Sem excesso, 0 (tudo visível, parado).
     */
    static float instructionScrollLines(long elapsedMs,
                                        int lineCount,
                                        int viewportLines) {
        if (lineCount <= 0 || viewportLines <= 0
                || lineCount <= viewportLines) {
            return 0f;
        }
        int overflow = lineCount - viewportLines;
        long step = Math.max(0L, elapsedMs) / INSTRUCTION_STEP_MS;
        int active = (int) (step % lineCount);
        int previous = (active + lineCount - 1) % lineCount;
        float from = instructionTarget(previous, viewportLines,
                overflow);
        float to = instructionTarget(active, viewportLines, overflow);
        long inStep = Math.max(0L, elapsedMs) % INSTRUCTION_STEP_MS;
        float t = smooth(inStep / 450f);
        return from + (to - from) * t;
    }

    private static float instructionTarget(int active,
                                           int viewportLines,
                                           int overflow) {
        int centered = active - viewportLines / 2;
        return Math.max(0, Math.min(overflow, centered));
    }

    /** Respiração do destaque (0..1) dentro do passo da linha. */
    static float instructionPulse(long elapsedMs) {
        float p = phase(elapsedMs, INSTRUCTION_STEP_MS);
        return 0.5f - 0.5f * (float) Math.cos(p * 2f * Math.PI);
    }

    /**
     * Fração REAL do tempo restante de validade: 1 no início,
     * 0 no vencimento. Sem início real (issuedAt ausente) ou sem
     * vencimento, NaN — a barra não inventa fração; quem desenha
     * mostra só o shimmer contido sobre a trilha (documentado no
     * painel). Início depois do fim também é dado inválido: NaN.
     */
    static float validityFraction(long startEpochMs,
                                  long expiresEpochMs,
                                  long nowEpochMs) {
        if (startEpochMs <= 0 || expiresEpochMs <= startEpochMs) {
            return Float.NaN;
        }
        if (nowEpochMs <= startEpochMs) return 1f;
        if (nowEpochMs >= expiresEpochMs) return 0f;
        return (expiresEpochMs - nowEpochMs)
                / (float) (expiresEpochMs - startEpochMs);
    }

    /**
     * Fração REAL restante do slot do evento (barra de tempo da
     * lateral sísmica): 1 na exibição confirmada, 0 no fim do
     * durationMs inteiro (slot + tail do overlay). Sem duração
     * real, NaN — a barra não inventa fração. Elapsed é do
     * relógio monotônico ancorado no ACK_SHOWING, o mesmo do
     * auto-exit: a barra esvazia exatamente quando o L sai.
     */
    static float slotRemainingFraction(long elapsedMs,
                                       long durationMs) {
        if (durationMs <= 0) return Float.NaN;
        float remaining = 1f - Math.max(0L, elapsedMs)
                / (float) durationMs;
        return clamp01(remaining);
    }

    /** Progresso da contagem do valor: ease-out, para no real. */
    static float countProgress(long elapsedMs, int cardIndex) {
        long local = elapsedMs
                - Math.max(0, cardIndex) * CARD_STAGGER_MS;
        if (local <= 0) return 0f;
        if (local >= COUNT_MS) return 1f;
        float t = local / (float) COUNT_MS;
        return 1f - (1f - t) * (1f - t) * (1f - t);
    }

    /** Progresso do desenho da sparkline (0..1), com stagger. */
    static float sparkProgress(long elapsedMs, int cardIndex) {
        long local = elapsedMs
                - Math.max(0, cardIndex) * CARD_STAGGER_MS;
        if (local <= 0) return 0f;
        if (local >= SPARK_MS) return 1f;
        return smooth(local / (float) SPARK_MS);
    }

    /** Pulso contínuo da ponta da sparkline (escala do halo). */
    static float tipPulse(long elapsedMs) {
        float p = phase(elapsedMs, 1_600L);
        return 1f + 0.9f * (0.5f - 0.5f
                * (float) Math.cos(p * 2f * Math.PI));
    }

    /** Opacidade do halo da ponta, inversa da expansão. */
    static float tipHaloAlpha(long elapsedMs) {
        float p = phase(elapsedMs, 1_600L);
        return 0.55f * (0.5f + 0.5f
                * (float) Math.cos(p * 2f * Math.PI));
    }

    /**
     * Balanço vertical da pílula percentual, em unidades
     * virtuais, na direção REAL do sinal: alta flutua para cima
     * (y negativo), queda afunda, zero respira quase parado.
     */
    static float pillSway(long elapsedMs, int direction) {
        float wave = 0.5f - 0.5f * (float) Math.cos(
                phase(elapsedMs, 2_200L) * 2f * Math.PI);
        if (direction > 0) return -1.7f * wave;
        if (direction < 0) return 1.7f * wave;
        return 0.5f * (wave - 0.5f);
    }

    /**
     * Valor de mercado contando até o real, preservando o formato
     * que veio ("R$ 5,6733", "US$ 87,34", "128.450"): prefixo,
     * sufixo, casas decimais, separador decimal e agrupamento de
     * milhar são os do texto original, e em progresso 1 o texto
     * devolvido é o original, caractere a caractere — a contagem
     * para exatamente no valor real, nunca num vizinho formatado.
     * Texto sem número reconhecível volta intacto em qualquer
     * progresso (nada inventado).
     */
    static String countValue(String original, float progress) {
        if (original == null) return "";
        if (progress >= 1f) return original;
        ValueFormat format = ValueFormat.parse(original);
        if (format == null) return original;
        double current = format.value * clamp01(progress);
        return format.render(current);
    }

    /** Formato de um valor de mercado como veio no protocolo. */
    static final class ValueFormat {
        final String prefix;
        final String suffix;
        final double value;
        final int decimals;
        final char decimalSeparator;
        final char groupingSeparator; // 0 = sem agrupamento

        private ValueFormat(String prefix, String suffix, double value,
                            int decimals, char decimalSeparator,
                            char groupingSeparator) {
            this.prefix = prefix;
            this.suffix = suffix;
            this.value = value;
            this.decimals = decimals;
            this.decimalSeparator = decimalSeparator;
            this.groupingSeparator = groupingSeparator;
        }

        static ValueFormat parse(String text) {
            int start = -1;
            for (int i = 0; i < text.length(); i++) {
                char c = text.charAt(i);
                if (Character.isDigit(c)) {
                    start = i;
                    break;
                }
                if ((c == '-' || c == '−') && i + 1 < text.length()
                        && Character.isDigit(text.charAt(i + 1))) {
                    start = i;
                    break;
                }
            }
            if (start < 0) return null;
            int end = start;
            boolean negative = text.charAt(end) == '-'
                    || text.charAt(end) == '−';
            if (negative) end++;
            int digitsStart = end;
            while (end < text.length()) {
                char c = text.charAt(end);
                if (Character.isDigit(c) || c == '.' || c == ',') {
                    end++;
                } else {
                    break;
                }
            }
            // Separador pendurado no fim não é do número.
            while (end > digitsStart
                    && (text.charAt(end - 1) == '.'
                            || text.charAt(end - 1) == ',')) {
                end--;
            }
            if (end <= digitsStart) return null;
            String token = text.substring(digitsStart, end);
            int lastDot = token.lastIndexOf('.');
            int lastComma = token.lastIndexOf(',');
            char decimal = 0;
            char grouping = 0;
            int decimals = 0;
            String intPart;
            String fracPart = "";
            if (lastDot >= 0 && lastComma >= 0) {
                // Os dois: o último é o decimal, o outro agrupa
                // ("1.234,56" ou "1,234.56").
                decimal = lastDot > lastComma ? '.' : ',';
                grouping = decimal == '.' ? ',' : '.';
                int cut = Math.max(lastDot, lastComma);
                intPart = token.substring(0, cut)
                        .replace(String.valueOf(grouping), "");
                fracPart = token.substring(cut + 1);
                decimals = fracPart.length();
            } else if (lastComma >= 0) {
                // Só vírgula: decimal brasileiro ("5,6733").
                decimal = ',';
                intPart = token.substring(0, lastComma)
                        .replace(",", "");
                fracPart = token.substring(lastComma + 1);
                decimals = fracPart.length();
                if (token.indexOf(',') != lastComma) grouping = ',';
            } else if (lastDot >= 0) {
                String after = token.substring(lastDot + 1);
                boolean repeated = token.indexOf('.') != lastDot;
                if (repeated || after.length() == 3) {
                    // "128.450" / "1.234.567": ponto de milhar.
                    grouping = '.';
                    intPart = token.replace(".", "");
                } else {
                    decimal = '.';
                    intPart = token.substring(0, lastDot);
                    fracPart = after;
                    decimals = after.length();
                }
            } else {
                intPart = token;
            }
            if (intPart.isEmpty() && fracPart.isEmpty()) return null;
            double magnitude;
            try {
                magnitude = Double.parseDouble(
                        (intPart.isEmpty() ? "0" : intPart)
                                + (fracPart.isEmpty()
                                        ? "" : "." + fracPart));
            } catch (NumberFormatException invalid) {
                return null;
            }
            if (!Double.isFinite(magnitude)) return null;
            return new ValueFormat(text.substring(0, start),
                    text.substring(end),
                    negative ? -magnitude : magnitude,
                    decimals, decimal == 0 ? ',' : decimal, grouping);
        }

        String render(double current) {
            boolean negative = current < 0;
            double magnitude = Math.abs(current);
            double scale = Math.pow(10, decimals);
            long scaled = Math.round(magnitude * scale);
            long intPart = decimals == 0 ? scaled
                    : scaled / (long) scale;
            long fracPart = decimals == 0 ? 0
                    : scaled % (long) scale;
            StringBuilder out = new StringBuilder(prefix);
            if (negative) out.append('-');
            String digits = Long.toString(intPart);
            if (groupingSeparator != 0 && digits.length() > 3) {
                int first = digits.length() % 3;
                if (first > 0) out.append(digits, 0, first);
                for (int i = first; i < digits.length(); i += 3) {
                    if (i > 0) out.append(groupingSeparator);
                    out.append(digits, i, i + 3);
                }
            } else {
                out.append(digits);
            }
            if (decimals > 0) {
                out.append(decimalSeparator);
                String frac = Long.toString(fracPart);
                for (int i = frac.length(); i < decimals; i++) {
                    out.append('0');
                }
                out.append(frac);
            }
            out.append(suffix);
            return out.toString();
        }
    }
}
