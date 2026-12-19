package br.com.mosaicotv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.HashMap;
import java.util.Map;

/**
 * Regressoes do mapa animado no host (beta117): protocolo da
 * sequencia (chaves exatas), gate honesto da base satelite,
 * header SATELITE + RADAR e montagem por (sequenceId, indice)
 * com descarte de sequencia velha/duplicada/incompleta. Frame
 * unico legado intacto e critico nunca esperando sequencia sao
 * contrato: sem chaves de sequencia, parse identico ao de antes.
 */
public class ArgosMapSequenceTest {
    private static final long NOW = 1_700_000_000_000L;
    private static final long MIN = 60_000L;

    private static Map<String, Object> frameFields(long at) {
        Map<String, Object> fields = new HashMap<>();
        fields.put("eventId", "evt-1");
        fields.put("framePresent", true);
        fields.put("frameAtEpochMs", at);
        fields.put("frameSource", "RADAR");
        fields.put("frameScopeName", "Santa Catarina");
        fields.put("frameScopeWest", -54.0);
        fields.put("frameScopeSouth", -30.0);
        fields.put("frameScopeEast", -48.0);
        fields.put("frameScopeNorth", -25.0);
        fields.put("frameCredit", "INPE / DECEA");
        fields.put("frameMime", "image/jpeg");
        fields.put("frameWidth", 512);
        fields.put("frameHeight", 512);
        fields.put("frameBytes", new byte[1024]);
        return fields;
    }

    private static ArgosProtocol.FrameMeta meta(long at,
            long satelliteAt) {
        Map<String, Object> fields = frameFields(at);
        if (satelliteAt > 0) {
            fields.put("satelliteBase", true);
            fields.put("satelliteAt", satelliteAt);
        }
        ArgosProtocol.FrameMeta meta =
                ArgosProtocol.parseEventFrame(fields).meta;
        assertTrue(meta.present);
        return meta;
    }

    @Test public void capabilityIsBit64OutsideBase() {
        assertEquals(64, ArgosProtocol.CAP_MAP_SEQUENCE);
        assertEquals(0, ArgosProtocol.CAPABILITIES
                & ArgosProtocol.CAP_MAP_SEQUENCE);
        assertEquals(6, ArgosProtocol.MAX_MAP_SEQUENCE_FRAMES);
        assertEquals(512,
                ArgosProtocol.MAX_SEQUENCE_FRAME_DIMENSION);
        assertEquals(1, ArgosProtocol.VERSION);
    }

    @Test public void legacySingleFrameIntact() {
        ArgosProtocol.EventFrame frame = ArgosProtocol
                .parseEventFrame(frameFields(NOW - 5 * MIN));
        assertNotNull(frame);
        assertFalse(frame.isSequenceFrame());
        assertEquals(0, frame.frameIndex);
        assertEquals(1, frame.frameCount);
        assertEquals("", frame.sequenceId);
        assertFalse(frame.meta.satelliteBase);
        assertEquals(0L, frame.meta.satelliteAtEpochMs);
        assertEquals("RADAR", frame.meta.headerLabel());
    }

    @Test public void sequenceKeysParseExactly() {
        Map<String, Object> fields = frameFields(NOW - 5 * MIN);
        fields.put("frameIndex", 5);
        fields.put("frameCount", 6);
        fields.put("sequenceId", "seq-abc");
        fields.put("satelliteBase", true);
        fields.put("satelliteAt", NOW - 12 * MIN);
        ArgosProtocol.EventFrame frame =
                ArgosProtocol.parseEventFrame(fields);
        assertNotNull(frame);
        assertTrue(frame.isSequenceFrame());
        assertEquals(5, frame.frameIndex);
        assertEquals(6, frame.frameCount);
        assertEquals("seq-abc", frame.sequenceId);
        assertTrue(frame.meta.satelliteBase);
        assertEquals(NOW - 12 * MIN, frame.meta.satelliteAtEpochMs);
        assertEquals("SATÉLITE + RADAR", frame.meta.headerLabel());
    }

    @Test public void malformedSequenceRejectedWhole() {
        // Parcial, fora do teto, indice fora, id vazio, fracionario.
        Object[][] garbage = {
                {"frameCount", 7},
                {"frameCount", 0},
                {"frameIndex", 6},
                {"frameIndex", -1},
                {"sequenceId", "  "},
                {"frameIndex", 1.5},
                {"frameCount", "6"},
        };
        for (Object[] pair : garbage) {
            Map<String, Object> fields = frameFields(NOW);
            fields.put("frameIndex", 0);
            fields.put("frameCount", 6);
            fields.put("sequenceId", "seq-1");
            fields.put((String) pair[0], pair[1]);
            assertNull(pair[0] + "=" + pair[1],
                    ArgosProtocol.parseEventFrame(fields));
        }
        Map<String, Object> fields = frameFields(NOW);
        fields.put("frameIndex", 0);
        assertNull(ArgosProtocol.parseEventFrame(fields));
    }

    @Test public void satelliteBaseWithoutTimeDropsMeta() {
        Map<String, Object> fields = frameFields(NOW);
        fields.put("satelliteBase", true);
        assertNull(ArgosProtocol.parseEventFrame(fields));
        fields.put("satelliteAt", -5L);
        assertNull(ArgosProtocol.parseEventFrame(fields));
        // satelliteAt sem base nao inventa base.
        fields.put("satelliteBase", false);
        fields.put("satelliteAt", NOW);
        ArgosProtocol.EventFrame frame =
                ArgosProtocol.parseEventFrame(fields);
        assertNotNull(frame);
        assertFalse(frame.meta.satelliteBase);
        assertEquals(0L, frame.meta.satelliteAtEpochMs);
    }

    @Test public void satelliteAgeGateHonest() {
        // Base fresca (ate 35 min) passa; velha/futura nao.
        assertTrue(meta(NOW - 5 * MIN, NOW - 35 * MIN)
                .satelliteFreshAt(NOW));
        assertFalse(meta(NOW - 5 * MIN, NOW - 36 * MIN)
                .satelliteFreshAt(NOW));
        assertFalse(meta(NOW, NOW + 10 * MIN)
                .satelliteFreshAt(NOW));
        assertTrue(meta(NOW, NOW + MIN).satelliteFreshAt(NOW));
        // Sem base sempre passa.
        assertTrue(meta(NOW - 90 * MIN, 0).satelliteFreshAt(NOW));
        // Frame antigo da sequencia: base contemporanea do eco.
        assertTrue(meta(NOW - 50 * MIN, NOW - 55 * MIN)
                .satelliteContemporaneous());
        assertFalse(meta(NOW - 50 * MIN, NOW - 95 * MIN)
                .satelliteContemporaneous());
    }

    @Test public void assemblerCompletesOutOfOrder() {
        ArgosMapSequenceAssembler<String> assembler =
                new ArgosMapSequenceAssembler<>();
        ArgosMapSequenceAssembler.Result<String> result = null;
        int[] order = {2, 0, 1};
        for (int index : order) {
            result = assembler.offer("seq-1", index, 3,
                    meta(NOW - (3 - index) * 10 * MIN, 0),
                    "bmp-" + index, NOW);
            assertTrue(result.accepted);
            assertTrue(result.discarded.isEmpty());
        }
        assertNotNull(result);
        assertEquals(3, result.complete.size());
        for (int i = 0; i < 3; i++) {
            assertEquals(i, result.complete.get(i).index);
            assertEquals("bmp-" + i, result.complete.get(i).payload);
        }
        assertFalse(assembler.hasIncomplete());
    }

    @Test public void assemblerRejectsDuplicateAndDelivered() {
        ArgosMapSequenceAssembler<String> assembler =
                new ArgosMapSequenceAssembler<>();
        assertTrue(assembler.offer("seq-1", 0, 2,
                meta(NOW - 10 * MIN, 0), "a", NOW).accepted);
        ArgosMapSequenceAssembler.Result<String> duplicate =
                assembler.offer("seq-1", 0, 2,
                        meta(NOW - 10 * MIN, 0), "a2", NOW);
        assertFalse(duplicate.accepted);
        assertEquals(1, duplicate.discarded.size());
        assertEquals("a2", duplicate.discarded.get(0));
        assertEquals(2, assembler.offer("seq-1", 1, 2,
                meta(NOW, 0), "b", NOW).complete.size());
        // Reentrega da mesma sequencia: velha, descartada.
        ArgosMapSequenceAssembler.Result<String> again =
                assembler.offer("seq-1", 0, 2,
                        meta(NOW - 10 * MIN, 0), "a3", NOW);
        assertFalse(again.accepted);
        assertEquals("a3", again.discarded.get(0));
    }

    @Test public void assemblerNewSequenceDiscardsIncomplete() {
        ArgosMapSequenceAssembler<String> assembler =
                new ArgosMapSequenceAssembler<>();
        assembler.offer("seq-old", 0, 3, meta(NOW - 20 * MIN, 0),
                "old-0", NOW);
        assembler.offer("seq-old", 1, 3, meta(NOW - 10 * MIN, 0),
                "old-1", NOW);
        ArgosMapSequenceAssembler.Result<String> result =
                assembler.offer("seq-new", 0, 2,
                        meta(NOW - 10 * MIN, 0), "new-0", NOW);
        assertTrue(result.accepted);
        assertEquals(2, result.discarded.size());
        assertTrue(result.discarded.contains("old-0"));
        assertTrue(result.discarded.contains("old-1"));
        assertEquals(2, assembler.offer("seq-new", 1, 2,
                meta(NOW, 0), "new-1", NOW).complete.size());
    }

    @Test public void assemblerRejectsStaleAndBadTimeline() {
        ArgosMapSequenceAssembler<String> assembler =
                new ArgosMapSequenceAssembler<>();
        assembler.offer("seq-1", 0, 2, meta(NOW - 10 * MIN, 0),
                "a", NOW);
        assembler.offer("seq-1", 1, 2, meta(NOW, 0), "b", NOW);
        // Sequencia com mais novo anterior ao entregue: velha.
        ArgosMapSequenceAssembler.Result<String> stale =
                assembler.offer("seq-2", 1, 2,
                        meta(NOW - 5 * MIN, 0), "c", NOW);
        assertFalse(stale.accepted);
        assertEquals("c", stale.discarded.get(0));
        // Timeline nao crescente derruba a sequencia inteira.
        ArgosMapSequenceAssembler<String> other =
                new ArgosMapSequenceAssembler<>();
        other.offer("seq-x", 0, 2, meta(NOW, 0), "x0", NOW);
        ArgosMapSequenceAssembler.Result<String> bad =
                other.offer("seq-x", 1, 2, meta(NOW - MIN, 0),
                        "x1", NOW);
        assertFalse(bad.accepted);
        assertTrue(bad.complete.isEmpty());
        assertEquals(2, bad.discarded.size());
    }

    @Test public void assemblerSatelliteGatePerFrame() {
        ArgosMapSequenceAssembler<String> assembler =
                new ArgosMapSequenceAssembler<>();
        // Antigo com base contemporanea (idade > 35 min vs agora,
        // mas junto do eco) entra.
        assertTrue(assembler.offer("seq-1", 0, 2,
                meta(NOW - 50 * MIN, NOW - 55 * MIN), "old", NOW)
                .accepted);
        // Mais novo com base velha contra agora: recusado.
        ArgosMapSequenceAssembler.Result<String> staleBase =
                assembler.offer("seq-1", 1, 2,
                        meta(NOW - 5 * MIN, NOW - 60 * MIN),
                        "new", NOW);
        assertFalse(staleBase.accepted);
        assertEquals("new", staleBase.discarded.get(0));
        // Com base fresca completa.
        assertEquals(2, assembler.offer("seq-1", 1, 2,
                meta(NOW - 5 * MIN, NOW - 12 * MIN), "new2", NOW)
                .complete.size());
    }

    @Test public void assemblerDiscardIncompleteFreesAll() {
        ArgosMapSequenceAssembler<String> assembler =
                new ArgosMapSequenceAssembler<>();
        assembler.offer("seq-1", 0, 3, meta(NOW - 20 * MIN, 0),
                "a", NOW);
        assertTrue(assembler.hasIncomplete());
        assertEquals(1, assembler.discardIncomplete().size());
        assertFalse(assembler.hasIncomplete());
        assertTrue(assembler.discardIncomplete().isEmpty());
    }
}
