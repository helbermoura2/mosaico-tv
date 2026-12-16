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
 * Desligar o toggle NÃO muda o protocolo: o Argos continua decidindo
 * L/tarja e mandando o mesmo SHOW_EVENT; aqui o L só rebaixa para
 * tarja sobreposta (vídeo não recolhe, sem coluna/mapa), com os
 * mesmos acks e a mesma narração do lado do Argos. Sem ducking em
 * nenhum dos modos: o volume do canal nunca abaixa.
 */
final class ArgosSettings {
    /** "Recolher o vídeo no alerta (L)"; padrão ligado. */
    static final String PREF_SQUEEZE_L = "argos_squeeze_l";
    /** Epoch ms do último contato autenticado do Argos TV. */
    static final String PREF_LAST_CONTACT_MS = "argos_last_contact_ms";
    static final boolean DEFAULT_SQUEEZE_L = true;

    private ArgosSettings() {
    }

    /** L efetivo: o Argos pediu L e o ajuste local permite recolher. */
    static boolean effectiveSqueeze(ArgosProtocol.Event event,
                                    boolean squeezeEnabled) {
        return squeezeEnabled && event != null && event.squeezes();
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
