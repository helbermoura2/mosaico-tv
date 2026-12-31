package br.com.mosaicotv;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.view.View;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Ponte do conjunto inteiro de alertas do Argos da TV para o
 * celular (beta14, ordem do Helber em 2026-12-30: "Quero o
 * celular igual ao da tv"). As peças são os MESMOS arquivos-fonte
 * da TV, compilados no mobile sem cópia que diverge, como o
 * catálogo (beta10), a home (beta11), as três colunas (beta12) e
 * o MeeTube (beta13):
 *
 * <ul>
 *   <li>{@link ArgosProtocol}: parse/validação do SHOW_EVENT
 *       inteiro (todas as categorias e campos opcionais da TV:
 *       sísmico/Brasil/regional, Defesa Civil/cell, chuva e
 *       alarme, temperatura, storm/granizo, cotações, resumo,
 *       CGE, previsão do dia, voz, satélite, cotação pendente e
 *       desconhecida em reserva), tempos (durationMs inteiro da
 *       exibição confirmada, Defesa Civil no máximo ~17 s, cell
 *       com o tempo que o Argos mandar) e o EVENT_FRAME de
 *       radar/mapa animado com os tetos da TV.</li>
 *   <li>{@link ArgosTarjaAdapter} + ArgosTarjaBridge (source set
 *       condicional, como no :app): a tarja pronta do
 *       android-core pinado por rota, inteira, nunca redesenhada
 *       — inclusive mapa oficial/inset de radar, previsão com
 *       lateral hora a hora e a Alberta teste removível da
 *       lateral (chave {@code argos_alberta_teste}, mapa nunca
 *       coberto).</li>
 *   <li>{@link ArgosEventPanel}: o desenho em L da TV (vídeo
 *       recolhido, lateral DETALHES em altura cheia sem repetir a
 *       tarja, mapa até a borda vermelha com validade acima e
 *       detalhes no rodapé rolante, fundo preto absoluto). É a
 *       geometria 16:9 da TV: no celular deitado ela entra
 *       inteira; em pé, quem desenha é a adaptação retrato já
 *       aprovada do mobile (vídeo 70% + DETALHES 30% + tarja
 *       oficial inteira embaixo), alimentada pela mesma
 *       apresentação oficial e pelos mesmos textos de lateral
 *       daqui.</li>
 *   <li>{@link ArgosSerialQueue}: fila serial FIFO sem teto, um
 *       de cada vez pelo tempo inteiro, duplicata só exata,
 *       update silencioso de contexto no lugar — nada atropela,
 *       nada se perde, nada repete.</li>
 *   <li>{@link ArgosWatchingGate}: ack de exibindo só em
 *       primeiro plano e no primeiro quadro de verdade; fora
 *       disso o aviso volta hidden/not_watching para o Argos
 *       cobrir pelo overlay dele (som sem imagem é defeito).</li>
 * </ul>
 *
 * Só a fachada é nova, porque as peças da TV são internas do
 * pacote dela. Quem decide fila, elegibilidade, anti-repetição e
 * narração continua o Argos (cérebro); aqui só se desenha (tela)
 * e se devolvem os acks do contrato.
 */
public final class TvArgosBridge {

    private TvArgosBridge() {
    }

    /** Tarja oficial do android-core presente neste APK. */
    public static boolean officialAvailable() {
        return ArgosTarjaAdapter.available();
    }

    /**
     * Capacidades do HELLO_ACK, as mesmas da TV: L + overlay +
     * fila serial tudo-em-L sempre; tarja/mapa/radar/sequência
     * oficiais só com o core compilado — capacidade anunciada é
     * capacidade entregue.
     */
    public static int capabilities() {
        return ArgosProtocol.CAPABILITIES
                | (officialAvailable()
                        ? ArgosProtocol.CAPABILITY_OFFICIAL_TARJA
                                | ArgosProtocol.CAPABILITY_OFFICIAL_MAP
                                | ArgosProtocol.CAPABILITY_RADAR_FRAME
                                | ArgosProtocol.CAP_MAP_SEQUENCE
                        : 0);
    }

    /** Evento da TV já validado pelo parse oficial do protocolo. */
    public static final class TvEvent {
        final ArgosProtocol.Event event;

        TvEvent(ArgosProtocol.Event event) {
            this.event = event;
        }

        public String eventId() {
            return event.eventId;
        }

        public String category() {
            return event.category;
        }

        public String title() {
            return event.title;
        }

        public String detail() {
            return event.detail;
        }

        public String severity() {
            return event.severity;
        }

        /** Tempo inteiro em tela, contado da exibição confirmada. */
        public long durationMs() {
            return event.visibleMs();
        }

        public boolean expired(long nowEpochMs) {
            return event.expired(nowEpochMs);
        }

        /** Rota da tarja oficial (nome do enum do adapter da TV). */
        public String route() {
            return ArgosTarjaAdapter.route(event).name();
        }

        public boolean replay() {
            return event.replay;
        }

        public boolean demo() {
            return event.demo;
        }
    }

    /**
     * SHOW_EVENT (mapa do Bundle) -> evento validado pelo MESMO
     * parse da TV, com todos os campos opcionais. Null quando
     * falta o essencial (eventId/título): o chamador responde
     * ACK_DONE error, como na TV.
     */
    public static TvEvent parse(Map<String, Object> fields) {
        ArgosProtocol.Event event = ArgosProtocol.parseEvent(fields);
        return event == null ? null : new TvEvent(event);
    }

    /**
     * Textos da lateral DETALHES em pé, dos mesmos dados que o
     * painel da TV desenha na lateral dele (linhas sísmicas,
     * totais do resumo, municípios, instruções, validade e
     * fonte), sem repetir a tarja pronta. Vazio quando a lateral
     * não tem conteúdo próprio real — nada inventado.
     */
    public static String detailText(TvEvent tv) {
        if (tv == null) return "";
        ArgosProtocol.Event event = tv.event;
        List<String> parts = new ArrayList<>();
        if (ArgosEventPanel.isSeismicEvent(event)) {
            for (ArgosEventPanel.SeismicRow row
                    : ArgosEventPanel.seismicColumnRows(event)) {
                if (!"FONTE".equals(row.label)) {
                    parts.add(row.label + ": " + row.value);
                }
            }
        } else if (ArgosEventPanel.isMarketEvent(event)) {
            // Cotações em pé: os cards da lateral da TV viram
            // linhas com os mesmos valores reais do protocolo.
            if (event.market.present) {
                for (int i = 0; i < event.market.labels.size(); i++) {
                    StringBuilder line = new StringBuilder(
                            event.market.labels.get(i));
                    if (i < event.market.values.size()) {
                        line.append(": ").append(event.market.values.get(i));
                    }
                    if (i < event.market.changes.size()
                            && !event.market.changes.get(i).isEmpty()) {
                        line.append(" (").append(event.market.changes.get(i))
                                .append(")");
                    }
                    parts.add(line.toString());
                }
            }
        } else if (ArgosTarjaAdapter.route(event)
                == ArgosTarjaAdapter.Route.FORECAST) {
            // Previsão em pé: lateral complementar com as horas
            // estruturadas do forecastJson (a central pagina sem
            // repetir, effectiveSqueeze ligado), nunca o texto
            // da tarja repetido.
            for (ArgosTarjaAdapter.ForecastHour hour
                    : ArgosTarjaAdapter.forecastHours(event)) {
                parts.add(String.format(java.util.Locale.ROOT,
                        "%02dh %d°C · chuva %d%%%s", hour.hour,
                        Math.round(hour.temp), hour.chance,
                        hour.hail ? " · granizo" : ""));
            }
            parts.addAll(ArgosEventPanel.summaryTotalsLines(event));
        } else {
            parts.addAll(ArgosEventPanel.summaryTotalsLines(event));
            if (!event.municipalities.isEmpty()) {
                parts.add("Municípios afetados: "
                        + String.join(", ", event.municipalities));
            }
            if (!event.safetyInstructions.trim().isEmpty()) {
                parts.add("Instruções de segurança: "
                        + event.safetyInstructions.trim());
            }
            // message/infoDetail são o texto da própria tarja:
            // lateral nunca repete a tarja (regra da TV, todas
            // as rotas). Só complementar: municípios, instruções,
            // validade e fonte abaixo.
        }
        long validUntil = ArgosEventPanel.columnValidUntil(event);
        if (validUntil > System.currentTimeMillis()) {
            parts.add("Válido até "
                    + ArgosEventPanel.formatEventTimeBrt(validUntil)
                    + " (Brasília)");
        }
        String source = ArgosEventPanel.columnSource(event);
        if (!source.isEmpty()) parts.add("Fonte: " + source);
        return String.join(" · ", parts);
    }

    /**
     * Apresentação oficial (tarja pronta do core) para a
     * adaptação em pé: a mesma fábrica por rota do painel da TV.
     * {@code effectiveSqueeze} segue a regra da TV (lateral
     * aberta); em pé o chamador só o liga na previsão, cuja
     * lateral hora a hora não pode repetir na central. Null sem
     * core/rota oficial: a reserva do mobile desenha.
     */
    public static final class Presentation {
        private final ArgosTarjaAdapter.Presentation inner;

        Presentation(ArgosTarjaAdapter.Presentation inner) {
            this.inner = inner;
        }

        public View view() {
            return inner.view();
        }

        public float totalVirtualHeight() {
            return inner.totalVirtualHeight();
        }

        public boolean animated() {
            return inner.animated();
        }

        public long entranceMs() {
            return inner.entranceMs();
        }

        public void start(long uptimeMs) {
            inner.startPresentation(uptimeMs);
        }

        public void setReveal(float progress) {
            inner.setReveal(progress);
        }

        public void stop() {
            inner.stop();
        }

        /** Frame de radar tardio para o inset já reservado. */
        public boolean setRadarFrame(Frame frame) {
            return frame != null && ArgosTarjaAdapter.setRadarFrame(
                    inner, frame.bitmap, frame.meta);
        }

        /** Sequência animada completa do mapa (até 6 frames). */
        public boolean setMapSequence(List<Frame> frames) {
            if (frames == null || frames.isEmpty()) return false;
            List<ArgosMapSequenceAssembler.Frame<Bitmap>> sequence =
                    new ArrayList<>();
            for (Frame frame : frames) {
                sequence.add(new ArgosMapSequenceAssembler.Frame<>(
                        frame.frameIndex, frame.meta, frame.bitmap));
            }
            return ArgosTarjaAdapter.setMapSequence(inner, sequence);
        }
    }

    public static Presentation createPresentation(
            Context context, TvEvent tv, boolean effectiveSqueeze) {
        if (context == null || tv == null) return null;
        ArgosTarjaAdapter.Presentation inner = ArgosTarjaAdapter.create(
                context, tv.event, effectiveSqueeze);
        return inner == null ? null : new Presentation(inner);
    }

    /**
     * O painel em L da TV, inteiro, para o celular deitado. O
     * chamador recolhe o vídeo pela fração de
     * {@link #videoFraction(int, int, float)} e anima os graus
     * squeeze/reveal como a MainActivity da TV (600 ms, sem
     * contato com os controles: toque/Voltar são da tela de
     * baixo e nenhuma tecla dispensa o aviso).
     */
    public static final class Panel {
        private final ArgosEventPanel inner;

        Panel(Context context) {
            inner = new ArgosEventPanel(context);
        }

        public View view() {
            return inner;
        }

        public void setEvent(TvEvent tv) {
            inner.setEvent(tv == null ? null : tv.event,
                    ArgosSettings.effectiveSqueeze(
                            tv == null ? null : tv.event));
        }

        /** Update silencioso de contexto na lateral, no lugar. */
        public void updateContextEvent(TvEvent tv) {
            if (tv != null) inner.updateContextEvent(tv.event);
        }

        /** Primeiro quadro exibido: ancora a entrada oficial. */
        public void startTarjaPresentation() {
            inner.startTarjaPresentation();
        }

        public void beginTarjaExit() {
            inner.beginTarjaExit();
        }

        public void stopTarja() {
            inner.stopTarja();
        }

        public void setSqueeze(float value) {
            inner.setSqueeze(value);
        }

        public float squeeze() {
            return inner.squeeze();
        }

        public void setReveal(float value) {
            inner.setReveal(value);
        }

        public float reveal() {
            return inner.reveal();
        }

        public void setVideoLoad(int simultaneousVideos) {
            inner.setVideoLoad(simultaneousVideos);
        }

        public boolean officialTarjaShowing() {
            return inner.officialTarjaShowing();
        }

        public boolean setRadarFrame(String eventId, Frame frame) {
            return frame != null
                    && inner.setRadarFrame(eventId, frame.bitmap, frame.meta);
        }

        public boolean setMapSequence(String eventId, List<Frame> frames) {
            if (frames == null || frames.isEmpty()) return false;
            List<ArgosMapSequenceAssembler.Frame<Bitmap>> sequence =
                    new ArrayList<>();
            for (Frame frame : frames) {
                sequence.add(new ArgosMapSequenceAssembler.Frame<>(
                        frame.frameIndex, frame.meta, frame.bitmap));
            }
            return inner.setMapSequence(eventId, sequence);
        }
    }

    public static Panel createPanel(Context context) {
        return new Panel(context);
    }

    /**
     * Fração final do vídeo recolhido no L (mesma conta da TV:
     * proporção preservada, tarja em largura total 960x126 e
     * coluna à direita), interpolada pelo grau do recolhimento.
     */
    public static float videoFraction(int width, int height, float degree) {
        float scale = ArgosEventPanel.videoScale(width, height);
        float clamped = Math.max(0f, Math.min(1f, degree));
        return 1f - (1f - scale) * clamped;
    }

    /**
     * Gate de primeiro plano do ack de exibindo, o mesmo da TV:
     * fora de primeiro plano nunca ACK_SHOWING; a entrada atual
     * encerra hidden para o Argos cobrir pelo overlay dele.
     * Devolve "START", "DRAIN_HIDDEN" ou "IGNORE".
     */
    public static String startAction(boolean foreground,
                                     boolean stillCurrentEntry,
                                     boolean samePanel) {
        return ArgosWatchingGate.startAction(
                foreground, stillCurrentEntry, samePanel).name();
    }

    /**
     * Fila serial da TV com payload opaco do chamador (o
     * DoneListener do mobile): FIFO sem teto, duplicata só
     * exata, contexto silencioso no lugar, promoção só no fim do
     * tempo inteiro do atual.
     */
    public static final class SerialQueue<T> {
        /** Uma entrada aceita: evento + payload de quem mandou. */
        public static final class Entry<T> {
            final ArgosSerialQueue.Entry<T> inner;

            Entry(ArgosSerialQueue.Entry<T> inner) {
                this.inner = inner;
            }

            public TvEvent event() {
                return new TvEvent(inner.event);
            }

            public String eventId() {
                return inner.event.eventId;
            }

            public T payload() {
                return inner.payload;
            }

            @Override public boolean equals(Object other) {
                return other instanceof Entry
                        && ((Entry<?>) other).inner == inner;
            }

            @Override public int hashCode() {
                return System.identityHashCode(inner);
            }
        }

        private final ArgosSerialQueue<T> inner = new ArgosSerialQueue<>();
        // A identidade da entrada precisa sobreviver entre
        // current()/advance()/contexto: a Activity compara a
        // entrada atual por referência no gate de exibindo da TV.
        // Um wrapper novo a cada leitura faria o gate responder
        // IGNORE para sempre e nenhum ack/relógio nasceria.
        private final Map<ArgosSerialQueue.Entry<T>, Entry<T>> wrappers =
                new IdentityHashMap<>();

        private Entry<T> wrap(ArgosSerialQueue.Entry<T> entry) {
            if (entry == null) return null;
            Entry<T> wrapped = wrappers.get(entry);
            if (wrapped == null) {
                wrapped = new Entry<>(entry);
                wrappers.put(entry, wrapped);
            }
            return wrapped;
        }

        /** "SHOW_NOW", "QUEUED" ou "DUPLICATE" (enum da TV). */
        public String offer(TvEvent tv, T payload) {
            return inner.offer(tv.event, payload).name();
        }

        /**
         * Update silencioso de contexto aplicado no lugar, ou
         * null se não é update de nenhum aviso conhecido.
         */
        public Entry<T> applyContextUpdate(TvEvent tv) {
            ArgosSerialQueue.Entry<T> updated =
                    inner.applyContextUpdate(tv.event);
            return wrap(updated);
        }

        public Entry<T> current() {
            return wrap(inner.current());
        }

        public int waitingCount() {
            return inner.waitingCount();
        }

        public boolean contains(String eventId) {
            return inner.contains(eventId);
        }

        /** Promove o próximo da fila a atual (ou null). */
        public Entry<T> advance() {
            ArgosSerialQueue.Entry<T> finished = inner.current();
            Entry<T> next = wrap(inner.advance());
            if (finished != null) wrappers.remove(finished);
            return next;
        }

        public List<Entry<T>> removeWaiting(String eventId) {
            List<Entry<T>> out = new ArrayList<>();
            for (ArgosSerialQueue.Entry<T> entry
                    : inner.removeWaiting(eventId)) {
                out.add(wrap(entry));
                wrappers.remove(entry);
            }
            return out;
        }

        /** Atual + enfileirados, na ordem, para fechar cada um. */
        public List<Entry<T>> drainAll() {
            List<Entry<T>> out = new ArrayList<>();
            for (ArgosSerialQueue.Entry<T> entry : inner.drainAll()) {
                out.add(wrap(entry));
            }
            wrappers.clear();
            return out;
        }
    }

    /**
     * Frame de radar/mapa já validado e decodificado nos tetos
     * da TV (meta saneado, mime/dimensões/bytes, gate da base
     * satélite, decode em duas passagens). A posse do Bitmap é
     * de quem recebe: aceito, o painel/apresentação guarda e
     * recicla; recusado, quem recusou recicla com
     * {@link #recycle()}.
     */
    public static final class Frame {
        final Bitmap bitmap;
        final ArgosProtocol.FrameMeta meta;
        public final String eventId;
        public final int frameIndex;
        public final int frameCount;
        public final String sequenceId;
        public final long atEpochMs;

        Frame(String eventId, Bitmap bitmap, ArgosProtocol.FrameMeta meta,
              int frameIndex, int frameCount, String sequenceId) {
            this.eventId = eventId;
            this.bitmap = bitmap;
            this.meta = meta;
            this.frameIndex = frameIndex;
            this.frameCount = frameCount;
            this.sequenceId = sequenceId;
            this.atEpochMs = meta.atEpochMs;
        }

        public boolean isSequenceFrame() {
            return frameCount > 1 && frameIndex >= 0;
        }

        public void recycle() {
            if (bitmap != null && !bitmap.isRecycled()) bitmap.recycle();
        }
    }

    /**
     * EVENT_FRAME (mapa do Bundle) -> frame validado/decodificado
     * ou null (inválido/atrasado some em silêncio, como na TV:
     * fire-and-forget, sem ack, inset fica com o placeholder ou
     * o frame bom).
     */
    public static Frame parseFrame(Map<String, Object> fields) {
        ArgosProtocol.EventFrame frame =
                ArgosProtocol.parseEventFrame(fields);
        if (frame == null) return null;
        long now = System.currentTimeMillis();
        boolean satelliteOk = !frame.isSequenceFrame()
                || frame.frameIndex == frame.frameCount - 1
                ? frame.meta.satelliteFreshAt(now)
                : frame.meta.satelliteContemporaneous();
        if (!satelliteOk) return null;
        Bitmap bitmap = decodeFrame(frame);
        if (bitmap == null) return null;
        return new Frame(frame.eventId, bitmap, frame.meta,
                frame.frameIndex, frame.frameCount, frame.sequenceId);
    }

    /** Decode em duas passagens, igual ao serviço da TV. */
    private static Bitmap decodeFrame(ArgosProtocol.EventFrame frame) {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeByteArray(frame.bytes, 0,
                frame.bytes.length, bounds);
        if (bounds.outWidth < 1 || bounds.outHeight < 1
                || bounds.outWidth > ArgosProtocol.MAX_FRAME_DIMENSION
                || bounds.outHeight > ArgosProtocol.MAX_FRAME_DIMENSION
                || bounds.outWidth != frame.width
                || bounds.outHeight != frame.height
                || bounds.outMimeType == null
                || !bounds.outMimeType.equalsIgnoreCase(frame.mime)) {
            return null;
        }
        BitmapFactory.Options options = new BitmapFactory.Options();
        if (frame.isSequenceFrame()) {
            int sample = 1;
            int cap = ArgosProtocol.MAX_SEQUENCE_FRAME_DIMENSION;
            while ((frame.width + sample - 1) / sample > cap
                    || (frame.height + sample - 1) / sample > cap) {
                sample *= 2;
            }
            options.inSampleSize = sample;
        }
        Bitmap bitmap = BitmapFactory.decodeByteArray(
                frame.bytes, 0, frame.bytes.length, options);
        if (bitmap == null
                || (!frame.isSequenceFrame()
                        && (bitmap.getWidth() != frame.width
                                || bitmap.getHeight() != frame.height))
                || (frame.isSequenceFrame()
                        && (bitmap.getWidth()
                                        > ArgosProtocol
                                                .MAX_SEQUENCE_FRAME_DIMENSION
                                || bitmap.getHeight()
                                        > ArgosProtocol
                                                .MAX_SEQUENCE_FRAME_DIMENSION))) {
            if (bitmap != null) bitmap.recycle();
            return null;
        }
        return bitmap;
    }

    /**
     * Montador da sequência animada do mapa (beta117 da TV):
     * frames por (sequenceId, frameIndex), só a sequência
     * completa e ordenada entra; incompleta nunca bloqueia a
     * exibição (crítico não espera sequência).
     */
    public static final class SequenceAssembler {
        private final ArgosMapSequenceAssembler<Bitmap> inner =
                new ArgosMapSequenceAssembler<>();

        /** Sequência completa ordenada, ou lista vazia. */
        public List<Frame> offer(Frame frame) {
            if (frame == null) return new ArrayList<>();
            ArgosMapSequenceAssembler.Result<Bitmap> result = inner.offer(
                    frame.sequenceId, frame.frameIndex, frame.frameCount,
                    frame.meta, frame.bitmap, System.currentTimeMillis());
            for (Bitmap discarded : result.discarded) {
                if (discarded != null && !discarded.isRecycled()) {
                    discarded.recycle();
                }
            }
            List<Frame> complete = new ArrayList<>();
            for (ArgosMapSequenceAssembler.Frame<Bitmap> item
                    : result.complete) {
                complete.add(new Frame(frame.eventId, item.payload,
                        item.meta, item.index, frame.frameCount,
                        frame.sequenceId));
            }
            return complete;
        }

        public void discardIncomplete() {
            for (Bitmap discarded : inner.discardIncomplete()) {
                if (discarded != null && !discarded.isRecycled()) {
                    discarded.recycle();
                }
            }
        }
    }

    /** Mapa vazio tipado para o chamador montar campos do fio. */
    public static Map<String, Object> newFields() {
        return new HashMap<>();
    }
}
