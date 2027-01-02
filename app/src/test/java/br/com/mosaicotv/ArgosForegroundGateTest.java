package br.com.mosaicotv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import org.junit.Test;

/**
 * Beta211 (defeito "Nuvio na frente, ouve alerta, nenhuma
 * tarja"): com outro app na frente, o Mosaico em background
 * continuava "assistindo" por dentro -- argosWatching julgava
 * so o estado interno, o host ficava registrado de onCreate a
 * onDestroy, o heartbeat respondia 1, o SHOW_EVENT era aceito,
 * o L era desenhado invisivel e o watchdog de 1,5 s mandava
 * ACK_SHOWING sem frame; o Argos narrava pelo ack e nao
 * desenhava o overlay sobre o app aberto.
 *
 * Correcao coberta aqui: flag de primeiro plano (onStart liga,
 * onStop desliga antes do dreno) dentro de argosWatching via
 * ArgosWatchingGate -- sem foreground, watching=false,
 * heartbeat=0 e SHOW volta not_watching -- e o mesmo gate no
 * startOnce (post/OnPreDraw/watchdog): fora de primeiro plano
 * nunca ACK_SHOWING, o evento encerra hidden para o Argos
 * reenfileirar e cobrir pelo overlay. Em primeiro plano
 * assistindo, o caminho normal nao regride.
 */
public class ArgosForegroundGateTest {

    private static String read(String path) throws Exception {
        File file = new File(path);
        if (!file.isFile()) {
            file = new File("app", path);
        }
        if (!file.isFile()) {
            file = new File("../", path);
        }
        return new String(Files.readAllBytes(file.toPath()),
                StandardCharsets.UTF_8);
    }

    private static String body(String source, String startMarker,
                               String endMarker) {
        int start = source.indexOf(startMarker);
        assertTrue("presente: " + startMarker, start >= 0);
        int end = source.indexOf(endMarker,
                start + startMarker.length());
        assertTrue("fim presente: " + endMarker, end > start);
        return source.substring(start, end);
    }

    // watching(foreground, queueHosted, homeOrBrowserOpen,
    // rootVisible, youtubeOpen, mosaic, anyVisibleTileChannel,
    // fullscreenChannel)

    /** O defeito: fullscreen com canal, mas outro app na frente. */
    @Test
    public void backgroundFullscreenIsNotWatching() {
        assertFalse(ArgosWatchingGate.watching(
                false, false, false, true, false, false, false, true));
        // Fila hospedada nao salva background: nenhum aceite
        // novo passa depois do onStop.
        assertFalse(ArgosWatchingGate.watching(
                false, true, false, true, false, false, false, true));
        // YouTube aberto e mosaico com canal idem.
        assertFalse(ArgosWatchingGate.watching(
                false, false, false, true, true, false, false, false));
        assertFalse(ArgosWatchingGate.watching(
                false, false, false, true, false, true, true, false));
    }

    /** Heartbeat em background responde 0, nao 1. */
    @Test
    public void backgroundHeartbeatIsZero() {
        boolean watching = ArgosWatchingGate.watching(
                false, false, false, true, false, false, false, true);
        assertEquals(0, ArgosWatchingGate.heartbeatArg(watching));
        assertEquals(0, ArgosWatchingGate.heartbeatArg(false));
        assertEquals(1, ArgosWatchingGate.heartbeatArg(true));
    }

    /** Caminho normal em primeiro plano nao regride. */
    @Test
    public void foregroundWatchingStaysWatching() {
        // Fullscreen com canal.
        assertTrue(ArgosWatchingGate.watching(
                true, false, false, true, false, false, false, true));
        // Mosaico com canal em quadra visivel.
        assertTrue(ArgosWatchingGate.watching(
                true, false, false, true, false, true, true, false));
        // YouTube aberto, sem canal em tile.
        assertTrue(ArgosWatchingGate.watching(
                true, false, false, true, true, false, false, false));
        // Fila hospedada sobre home/Canais: o L continua e os
        // proximos entram na vez deles.
        assertTrue(ArgosWatchingGate.watching(
                true, true, true, false, false, false, false, false));
        // Sem fila, home/Canais seguem not_watching (overlay
        // do Argos, anti-dupla-tarja).
        assertFalse(ArgosWatchingGate.watching(
                true, false, true, true, false, false, false, true));
        // Fullscreen/mosaico sem canal nao e assistindo.
        assertFalse(ArgosWatchingGate.watching(
                true, false, false, true, false, false, false, false));
        assertFalse(ArgosWatchingGate.watching(
                true, false, false, true, false, true, false, false));
        // Root escondida sem fila tambem nao.
        assertFalse(ArgosWatchingGate.watching(
                true, false, false, false, true, false, false, true));
    }

    /** startOnce fora de primeiro plano nunca confirma exibicao. */
    @Test
    public void startOnceOutsideForegroundNeverShows() {
        // Entrada atual, painel certo, background: encerra
        // hidden (Argos reenfileira/cobre pelo overlay), nunca
        // START -- logo nunca ACK_SHOWING sem frame, nem pelo
        // watchdog de 1,5 s.
        assertEquals(ArgosWatchingGate.StartAction.DRAIN_HIDDEN,
                ArgosWatchingGate.startAction(false, true, true));
        // Em primeiro plano o watchdog continua valendo
        // (tarja preta sem pre-draw nao fica sem start).
        assertEquals(ArgosWatchingGate.StartAction.START,
                ArgosWatchingGate.startAction(true, true, true));
        // Entrada ja drenada no onStop/escondida: o ACK_DONE
        // hidden dela ja saiu, nada de novo e mandado.
        assertEquals(ArgosWatchingGate.StartAction.IGNORE,
                ArgosWatchingGate.startAction(false, false, true));
        assertEquals(ArgosWatchingGate.StartAction.IGNORE,
                ArgosWatchingGate.startAction(true, false, true));
        assertEquals(ArgosWatchingGate.StartAction.IGNORE,
                ArgosWatchingGate.startAction(true, true, false));
    }

    /**
     * Contrato de fonte: a flag nasce/morre no ciclo de vida
     * visivel e entra em watching, display e startOnce.
     */
    @Test
    public void lifecycleFlagGatesWatchingAndStart()
            throws Exception {
        String main = read("src/main/java/br/com/mosaicotv/"
                + "MainActivity.java");

        String onStart = body(main,
                "@Override protected void onStart() {",
                "@Override protected void onStop() {");
        assertTrue("onStart liga o primeiro plano",
                onStart.contains("argosForeground = true;"));

        String onStop = body(main,
                "@Override protected void onStop() {",
                "@Override protected void onDestroy() {");
        int flagOff = onStop.indexOf("argosForeground = false;");
        int drain = onStop.indexOf(
                "drainArgosEvents(ArgosProtocol.REASON_HIDDEN, false);");
        assertTrue("onStop desliga o primeiro plano", flagOff >= 0);
        assertTrue("dreno hidden do onStop continua valendo",
                drain > flagOff);

        String watching = body(main,
                "@Override public boolean argosWatching() {",
                "@Override public void argosShow(");
        assertTrue("watching passa pela porta com a flag",
                watching.contains("ArgosWatchingGate.watching(")
                        && watching.contains("argosForeground,"));

        String display = body(main,
                "private void displayArgosEvent(",
                "/**\n     * Frame de radar tardio");
        int displayGate = display.indexOf("if (!argosForeground && !TvYouTubeBridge.cobaltForeground()) {");
        int draw = display.indexOf("argosPanel.setEvent(");
        assertTrue("promocao em background drena hidden",
                displayGate >= 0
                        && display.contains(
                                "ArgosProtocol.REASON_HIDDEN"));
        assertTrue("gate antes de desenhar o L",
                draw > displayGate);

        // startOnce: gate antes do ACK_SHOWING, dreno hidden no
        // ramo fora de primeiro plano e watchdog de 1,5 s vivo
        // para o caso em primeiro plano.
        int startOnce = display.indexOf("Runnable startOnce");
        assertTrue("startOnce presente", startOnce >= 0);
        String start = display.substring(startOnce);
        int gate = start.indexOf("ArgosWatchingGate.startAction(");
        int drainHidden = start.indexOf("StartAction.DRAIN_HIDDEN");
        int showing = start.indexOf(
                "ArgosEventSinkService.sendShowing(");
        assertTrue("gate do startOnce usa a flag",
                gate >= 0 && start.contains("argosForeground,"));
        assertTrue("ramo hidden antes do ACK_SHOWING",
                drainHidden > gate && showing > drainHidden);
        assertTrue("watchdog de 1,5 s preservado",
                start.contains(
                        "argosHandler.postDelayed(startOnce, 1_500L);"));
        assertTrue("post e OnPreDraw preservados",
                start.contains("panel.post(startOnce);")
                        && display.contains("addOnPreDrawListener"));
    }

    /** Servico: heartbeat 0 e SHOW not_watching em background. */
    @Test
    public void serviceAnswersHeartbeatZeroAndNotWatching()
            throws Exception {
        String service = read("src/main/java/br/com/mosaicotv/"
                + "ArgosEventSinkService.java");
        assertTrue("heartbeat traduz watching pela porta",
                service.contains(
                        "ArgosWatchingGate.heartbeatArg(isWatching())"));
        String show = body(service,
                "private void onShowEvent(",
                "private void onEventFrame(");
        assertTrue("SHOW sem watching volta not_watching",
                show.contains("!host.argosWatching()")
                        && show.contains(
                                "ArgosProtocol.REASON_NOT_WATCHING"));
        // RECEIVED so depois do gate: aceite nunca precede a
        // checagem de primeiro plano/watching.
        assertTrue("gate antes do ACK_RECEIVED",
                show.indexOf("REASON_NOT_WATCHING")
                        < show.indexOf("MSG_ACK_RECEIVED"));
    }
}
