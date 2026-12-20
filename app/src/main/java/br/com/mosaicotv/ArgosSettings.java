package br.com.mosaicotv;

import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Ajustes do Argos Orbis dentro do Mosaico, puros/testáveis: a linha
 * de status do último contato e a regra do L. Quem lê/escreve o
 * SharedPreferences é a MainActivity (status) e o
 * ArgosEventSinkService (último contato, só de mensagem autenticada).
 *
 * O L é sempre ligado (Helber, 2026-12-20): toda categoria recolhe
 * em L com lateral DETALHES, o displayMode OVERLAY que o Argos ainda
 * mande não rebaixa nada e não há toggle para desligar. Um
 * {@code argos_squeeze_l=false} gravado por versão antiga é ignorado.
 * Sem ducking: o volume do canal nunca abaixa. O painel também não
 * consome tecla nenhuma — OK/Voltar comandam a tela de baixo e o
 * aviso fica o tempo inteiro dele.
 */
final class ArgosSettings {
    /** Epoch ms do último contato autenticado do Argos TV. */
    static final String PREF_LAST_CONTACT_MS = "argos_last_contact_ms";

    private ArgosSettings() {
    }

    /** L efetivo: sempre, para qualquer evento hospedado. */
    static boolean effectiveSqueeze(ArgosProtocol.Event event) {
        return event != null;
    }

    static String squeezeLabel() {
        return "Recolher o vídeo no alerta (L): Ligado";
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
