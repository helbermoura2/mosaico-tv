package br.com.mosaicotv;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Montagem da sequencia animada do mapa (beta117, mapa estilo
 * Moji): EVENT_FRAME repetido (frameIndex/frameCount/sequenceId)
 * chega fora de ordem, duplicado ou de sequencia velha, e so a
 * sequencia completa, ordenada e honesta e entregue ao painel/
 * core. Classe pura e generica no payload (Bitmap no host,
 * qualquer coisa no teste) para a regra ser testavel sem Android.
 *
 * Posse do payload: quem oferece entrega a posse ao assembler.
 * Payload recusado ou de sequencia descartada volta em
 * {@link Result#discarded} para o chamador liberar (reciclar o
 * Bitmap); payload aceito so sai em {@link Result#complete}
 * (entregue) ou num descarte posterior. Nada vaza nem recicla
 * duas vezes se o chamador liberar exatamente os discarded.
 *
 * Regras:
 * - Aceitacao por (sequenceId, frameIndex): duplicado mantem o
 *   primeiro e recusa o novo.
 * - Sequencia nova (outro sequenceId) para o mesmo evento
 *   descarta a incompleta anterior inteira.
 * - Sequencia velha nao entra: sequenceId ja entregue, ou frame
 *   mais novo (maior at) anterior ao mais novo ja entregue
 *   (last-good), e recusado sem tocar no exibido.
 * - frameCount divergente dentro da mesma sequencia, fonte/
 *   escopo divergentes entre frames, at nao crescente com o
 *   indice ou base satelite fora do gate honesto derrubam o
 *   frame/sequencia -- timeline mentirosa nao anima.
 * - Incompleta nunca bloqueia nada: o evento (inclusive critico)
 *   exibe sem sequencia; ela so entra quando completar, se o
 *   evento ainda for o atual/enfileirado (quem decide e o host).
 */
final class ArgosMapSequenceAssembler<T> {

    /** Um frame aceito da sequencia, na ordem de exibicao. */
    static final class Frame<T> {
        final int index;
        final ArgosProtocol.FrameMeta meta;
        final T payload;

        Frame(int index, ArgosProtocol.FrameMeta meta, T payload) {
            this.index = index;
            this.meta = meta;
            this.payload = payload;
        }
    }

    /** Resultado de um offer: entregue, esperando ou recusado. */
    static final class Result<T> {
        /** Sequencia completa ordenada; vazia se nao completou. */
        final List<Frame<T>> complete;
        /** Payloads para o chamador liberar ja (recusados/velhos). */
        final List<T> discarded;
        /** true se o frame oferecido ficou guardado/entregue. */
        final boolean accepted;

        Result(List<Frame<T>> complete, List<T> discarded,
               boolean accepted) {
            this.complete = complete;
            this.discarded = discarded;
            this.accepted = accepted;
        }
    }

    private String sequenceId = "";
    private int frameCount;
    private final List<Frame<T>> frames = new ArrayList<>();
    /** Ultima sequencia entregue: repeticao dela e velha. */
    private String deliveredSequenceId = "";
    /** at do frame mais novo ja entregue (last-good). */
    private long deliveredNewestAtEpochMs;

    /**
     * Oferece um frame de sequencia (frameCount > 1, ja validado
     * pelo protocolo). nowEpochMs julga o gate da base satelite
     * do frame mais novo; frames antigos sao julgados pela base
     * contemporanea do proprio at.
     */
    Result<T> offer(String offeredSequenceId, int frameIndex,
                    int offeredFrameCount,
                    ArgosProtocol.FrameMeta meta, T payload,
                    long nowEpochMs) {
        List<T> discarded = new ArrayList<>();
        if (payload == null || meta == null || !meta.present
                || offeredSequenceId == null
                || offeredSequenceId.isEmpty()
                || offeredFrameCount < 2
                || offeredFrameCount
                        > ArgosProtocol.MAX_MAP_SEQUENCE_FRAMES
                || frameIndex < 0 || frameIndex >= offeredFrameCount) {
            if (payload != null) discarded.add(payload);
            return new Result<>(Collections.emptyList(), discarded,
                    false);
        }
        // Sequencia ja entregue ou mais velha que o last-good:
        // nao reanima o passado por cima do mapa atual.
        if (offeredSequenceId.equals(deliveredSequenceId)
                || (frameIndex == offeredFrameCount - 1
                        && deliveredNewestAtEpochMs > 0L
                        && meta.atEpochMs
                                < deliveredNewestAtEpochMs)) {
            discarded.add(payload);
            return new Result<>(Collections.emptyList(), discarded,
                    false);
        }
        // Gate honesto da base satelite: frame mais novo contra
        // agora (idade ate 35 min), antigos contra o proprio at.
        boolean satelliteOk = frameIndex == offeredFrameCount - 1
                ? meta.satelliteFreshAt(nowEpochMs)
                : meta.satelliteContemporaneous();
        if (!satelliteOk) {
            discarded.add(payload);
            return new Result<>(Collections.emptyList(), discarded,
                    false);
        }
        if (!offeredSequenceId.equals(sequenceId)) {
            // Sequencia nova: a incompleta anterior morre inteira
            // (bitmaps liberados pelo chamador), sem misturar.
            discarded.addAll(drainPayloads());
            sequenceId = offeredSequenceId;
            frameCount = offeredFrameCount;
        } else if (offeredFrameCount != frameCount) {
            discarded.add(payload);
            return new Result<>(Collections.emptyList(), discarded,
                    false);
        }
        for (Frame<T> existing : frames) {
            if (existing.index == frameIndex) {
                discarded.add(payload);
                return new Result<>(Collections.emptyList(),
                        discarded, false);
            }
            if (!sameMap(existing.meta, meta)) {
                discarded.add(payload);
                return new Result<>(Collections.emptyList(),
                        discarded, false);
            }
        }
        frames.add(new Frame<>(frameIndex, meta, payload));
        if (frames.size() < frameCount) {
            return new Result<>(Collections.emptyList(), discarded,
                    true);
        }
        // Completa: ordena e confere a timeline (at crescente com
        // o indice e mais novo nao anterior ao last-good).
        List<Frame<T>> ordered = new ArrayList<>(frames);
        ordered.sort((a, b) -> Integer.compare(a.index, b.index));
        frames.clear();
        String completedId = sequenceId;
        sequenceId = "";
        frameCount = 0;
        for (int i = 1; i < ordered.size(); i++) {
            if (ordered.get(i).meta.atEpochMs
                    <= ordered.get(i - 1).meta.atEpochMs) {
                for (Frame<T> frame : ordered) {
                    discarded.add(frame.payload);
                }
                return new Result<>(Collections.emptyList(),
                        discarded, false);
            }
        }
        long newestAt = ordered.get(ordered.size() - 1).meta.atEpochMs;
        if (deliveredNewestAtEpochMs > 0L
                && newestAt < deliveredNewestAtEpochMs) {
            for (Frame<T> frame : ordered) {
                discarded.add(frame.payload);
            }
            return new Result<>(Collections.emptyList(), discarded,
                    false);
        }
        deliveredSequenceId = completedId;
        deliveredNewestAtEpochMs = newestAt;
        return new Result<>(Collections.unmodifiableList(ordered),
                discarded, true);
    }

    /** Descarta a incompleta (evento acabou/trocou); devolve payloads. */
    List<T> discardIncomplete() {
        List<T> discarded = drainPayloads();
        sequenceId = "";
        frameCount = 0;
        return discarded;
    }

    boolean hasIncomplete() {
        return !frames.isEmpty();
    }

    private List<T> drainPayloads() {
        List<T> payloads = new ArrayList<>();
        for (Frame<T> frame : frames) payloads.add(frame.payload);
        frames.clear();
        return payloads;
    }

    /** Mesmo mapa: fonte e escopo identicos entre os frames. */
    private static boolean sameMap(ArgosProtocol.FrameMeta a,
                                   ArgosProtocol.FrameMeta b) {
        return a.source.equals(b.source)
                && a.scopeName.equals(b.scopeName)
                && a.scopeWest == b.scopeWest
                && a.scopeSouth == b.scopeSouth
                && a.scopeEast == b.scopeEast
                && a.scopeNorth == b.scopeNorth;
    }
}
