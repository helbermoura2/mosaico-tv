package br.com.mosaicotv;

/**
 * Porta de primeiro plano do host do Argos (beta211, defeito
 * "Nuvio na frente, ouve alerta, nenhuma tarja"): assistir de
 * verdade exige a Activity visível. Antes, {@code argosWatching}
 * julgava só o estado interno (fullscreen/mosaico/YouTube/fila
 * hospedada) e o host ficava registrado de onCreate a onDestroy:
 * com outro app na frente o Mosaico em background continuava
 * "assistindo", o heartbeat respondia 1, o SHOW_EVENT era aceito,
 * o L era desenhado invisível e o watchdog de 1,5 s mandava
 * ACK_SHOWING sem frame nenhum — o Argos narrava pelo ack e não
 * desenhava o overlay dele sobre o app aberto.
 *
 * A decisão é pura e testável aqui; a MainActivity só fornece os
 * fatos (flag de primeiro plano ligada em onStart e desligada em
 * onStop, fila hospedada, home/Canais, root visível, YouTube,
 * mosaico, canal em quadra visível, canal em tela cheia) e o
 * serviço traduz o resultado para heartbeat/SHOW_EVENT.
 */
final class ArgosWatchingGate {

    /** O que o startOnce (post/OnPreDraw/watchdog) pode fazer. */
    enum StartAction {
        /** Primeiro plano e entrada ainda atual: exibe e manda ACK_SHOWING. */
        START,
        /**
         * Entrada ainda atual, mas fora de primeiro plano: nunca
         * ACK_SHOWING; encerra atual + enfileirados com
         * ACK_DONE hidden para o Argos reenfileirar e cobrir
         * pelo overlay sobre o app aberto.
         */
        DRAIN_HIDDEN,
        /** Entrada já encerrada/trocada: o ack dela já saiu; nada a fazer. */
        IGNORE
    }

    private ArgosWatchingGate() {
    }

    /**
     * Assistindo = primeiro plano E (fila já hospedada OU tela de
     * vídeo). Sem primeiro plano é false sempre — inclusive com
     * fila hospedada, fullscreen com canal ou YouTube aberto: em
     * background nenhum aceite novo passa, o heartbeat responde 0
     * e o SHOW_EVENT volta ACK_DONE not_watching.
     *
     * Em primeiro plano a regra é a de sempre: com um L já aceito,
     * navegar para home/Canais não dispensa a fila (o painel
     * continua hospedado e os próximos entram na vez deles); sem
     * fila hospedada, home/Canais respondem not_watching e o
     * Argos desenha o overlay dele (anti-dupla-tarja).
     */
    static boolean watching(boolean foreground,
                            boolean queueHosted,
                            boolean homeOrBrowserOpen,
                            boolean rootVisible,
                            boolean youtubeOpen,
                            boolean mosaic,
                            boolean anyVisibleTileChannel,
                            boolean fullscreenChannel) {
        /* beta229 tarjas Cobalt: Cobalt na frente para a MainActivity (foreground=false), mas o painel/tarja esta hospedado sobre ele — resumo sismos meia-noite nao pode cair em not_watching/drain. Cobalt ativo = foreground + YouTube aberto para TODAS as tarjas. */ boolean cobalt = CobaltLBridge.foreground(); if (!foreground && !cobalt) return false; if (cobalt) return true;
        if (queueHosted) return true;
        if (youtubeOpen || fullscreenChannel || (mosaic && anyVisibleTileChannel)) return true;         if (homeOrBrowserOpen) return false;
        if (!rootVisible) return false;
        // YouTube aberto é assistindo: o alerta entra em L
        // recolhendo ele, mesmo sem canal em tile nenhum.
        if (youtubeOpen) return true;
        if (mosaic) return anyVisibleTileChannel;
        return fullscreenChannel;
    }

    /** arg1 do HEARTBEAT_ACK: 1 assistindo, 0 fora de tela. */
    static int heartbeatArg(boolean watching) {
        return watching ? 1 : 0;
    }

    /**
     * Gate do startOnce com a mesma flag: fora de primeiro plano
     * nunca START (logo nunca ACK_SHOWING sem frame); a entrada
     * ainda atual é encerrada como hidden para o Argos cobrir
     * pelo overlay. Entrada que já não é a atual (drenada no
     * onStop, escondida, substituída) é IGNORE — o ACK_DONE
     * dela já saiu e nada pode ser mandado de novo.
     */
    static StartAction startAction(boolean foreground,
                                   boolean stillCurrentEntry,
                                   boolean samePanel) {
        if (!stillCurrentEntry || !samePanel) return StartAction.IGNORE;
        if (!foreground && !CobaltLBridge.foreground()) return StartAction.DRAIN_HIDDEN;
        return StartAction.START;
    }
}
