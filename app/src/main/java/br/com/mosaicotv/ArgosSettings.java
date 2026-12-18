package br.com.mosaicotv;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Ajustes do Argos Orbis dentro do Mosaico (Fase 3), puros/testáveis:
 * a chave persistida do toggle do L, o rótulo dele no menu e a linha
 * de status do último contato. Quem lê/escreve o SharedPreferences é
 * a MainActivity (toggle) e o ArgosEventSinkService (último contato,
 * só de mensagem autenticada).
 *
 * Tudo em L no host (2026-12-18): com o toggle ligado (padrão),
 * TODA categoria recolhe em L com lateral DETALHES — o
 * displayMode OVERLAY que o Argos ainda mande (regional/Brasil/
 * storm/tsunami sem ameaça etc.) não rebaixa mais nada aqui.
 * Desligar o toggle é escolha explícita do usuário e NÃO muda
 * o protocolo: o Argos manda o mesmo SHOW_EVENT; aqui tudo só
 * rebaixa para tarja sobreposta (vídeo não recolhe, sem
 * coluna), com os mesmos acks, a mesma fila serial e a mesma
 * narração do lado do Argos. Sem ducking em nenhum dos modos:
 * o volume do canal nunca abaixa.
 */
final class ArgosSettings {
    /** "Recolher o vídeo no alerta (L)"; padrão ligado. */
    static final String PREF_SQUEEZE_L = "argos_squeeze_l";
    /** Epoch ms do último contato autenticado do Argos TV. */
    static final String PREF_LAST_CONTACT_MS = "argos_last_contact_ms";
    static final boolean DEFAULT_SQUEEZE_L = true;

    private ArgosSettings() {
    }

    /**
     * L efetivo: tudo em L no host — basta o ajuste local
     * ligado; o displayMode do SHOW_EVENT não decide mais
     * (OVERLAY de categoria nenhuma cai para sobreposta).
     * Toggle desligado pelo usuário = sobreposta para tudo,
     * escolha explícita dele preservada.
     */
    static boolean effectiveSqueeze(ArgosProtocol.Event event,
                                    boolean squeezeEnabled) {
        return squeezeEnabled && event != null;
    }

    static String squeezeToggleLabel(boolean enabled) {
        return "Recolher o vídeo no alerta (L): "
                + (enabled ? "Ligado" : "Desligado");
    }

    /** Linha de status do submenu; sem contato, diz isso sem inventar. */
    static String lastContactLabel(long lastContactMs) {
        if (lastContactMs <= 0L) {
            return "Último contato do Argos: ainda sem contato";
        }
        SimpleDateFormat format = new SimpleDateFormat(
                "dd/MM 'às' HH:mm", Locale.forLanguageTag("pt-BR"));
        format.setTimeZone(TimeZone.getTimeZone("America/Sao_Paulo"));
        return "Último contato do Argos: "
                + format.format(new Date(lastContactMs));
    }
}
