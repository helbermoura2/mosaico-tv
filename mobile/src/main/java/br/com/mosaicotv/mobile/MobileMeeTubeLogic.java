package br.com.mosaicotv.mobile;

/**
 * Decisões puras do YouTube sem propaganda no celular (beta13),
 * iguais às regras da TV: o canal do YouTube toca no motor do
 * MeeTube embutido (visitante, sem página e sem anúncio), a
 * quadra do mosaico tem teto de 720p e a tela cheia/expandida
 * sobe para 2160p no mesmo motor, o player oficial incorporado
 * nunca é rota nem reserva, e a página do MeeTube só entra como
 * emergência anti-robô/login — até uma página por quadra,
 * igual à TV (beta201), com o freio de 10 minutos respeitado
 * (quem impõe o freio é o resolvedor da TV, compartilhado e
 * persistido; aqui só se decide o que a quadra faz com a falha).
 *
 * Classe pura, testável sem Android; quem sintoniza é a
 * MobileMainActivity, e quem toca é o motor da TV compilado do
 * mesmo arquivo-fonte via TvMeeTubeBridge.
 */
final class MobileMeeTubeLogic {

    /** Teto de decode da quadra do mosaico 2/3/4, igual à TV. */
    static final int TILE_CAP_HEIGHT = 720;
    /** Teto em 1 tela/quadra expandida, igual à TV. */
    static final int FULL_CAP_HEIGHT = 2160;
    /** Freio anti-robô do visitante: 10 min, sem escalar. */
    static final long BOT_WAIT_MS = 10 * 60_000L;
    /**
     * Até quatro páginas de emergência, uma por quadra, igual
     * à TV desde a beta201: o teto de uma página garantia
     * espera com 2+ quadras sem HLS no freio (foto do Helber
     * na beta14, 2026-12-30: CNN Brasil na página, TN e T13
     * pretas esperando). A ponte SABR única continua sendo a
     * primeira reserva dentro do motor; a página visível é a
     * exceção do anti-robô/login, nunca rota comum.
     */
    static final int MAX_EMERGENCY_PAGES = 4;

    enum FailureAction {
        /** Abrir a página de emergência nesta quadra. */
        EMERGENCY_PAGE,
        /** A página única passa para esta quadra (a do áudio). */
        TRANSFER_EMERGENCY,
        /** Esperar o freio e sondar o motor de novo. */
        WAIT_AND_RETRY
    }

    enum HomeBackAction {
        /** Voltar do mini player para a tela do vídeo. */
        RETURN_FROM_MINI_PLAYER,
        /** Voltar navega dentro da página do MeeTube. */
        GO_BACK_IN_PAGE,
        /** Na raiz a página pede para sair: fecha para a home. */
        EXIT_TO_HOME
    }

    private MobileMeeTubeLogic() {}

    /** Teto da quadra: mosaico 720p, 1 tela/expandida 2160p. */
    static int capHeight(int mode, int expandedSlot, int index) {
        return mode <= 1 || expandedSlot == index
                ? FULL_CAP_HEIGHT : TILE_CAP_HEIGHT;
    }

    /**
     * O player oficial do YouTube não existe mais no celular,
     * igual à TV desde a beta135: id de vídeo do YouTube nunca
     * abre embed oficial em superfície nenhuma. Só o embed que
     * não é do YouTube (Dailymotion) segue no player de sempre.
     */
    static boolean officialEmbedAllowed(String videoId) {
        return videoId != null
                && videoId.startsWith("dailymotion:")
                && videoId.length() > "dailymotion:".length();
    }

    /** A recusa do motor é anti-robô/login do visitante? */
    static boolean botOrLoginRefusal(String reason) {
        return "bot-check".equals(reason)
                || "login-required".equals(reason);
    }

    /**
     * O que a quadra faz quando o motor falha de vez (o motor
     * já tentou de novo sozinho nas falhas transitórias e já
     * pediu a ponte SABR única no anti-robô, igual à TV):
     * anti-robô/login sem HLS aprovado abre a página de
     * emergência se ela estiver livre; se a página única estiver
     * numa quadra muda e esta for a quadra do áudio, a página
     * passa para cá em vez de a quadra que se ouve esperar
     * atrás da irmã; nos demais casos espera o freio e sonda o
     * motor de novo. Player oficial nunca é a resposta.
     */
    static FailureAction failureAction(String reason,
                                       boolean hasApprovedHls,
                                       int openEmergencyPages,
                                       boolean audioTile,
                                       boolean occupantIsAudioTile) {
        if (!botOrLoginRefusal(reason) || hasApprovedHls) {
            return FailureAction.WAIT_AND_RETRY;
        }
        if (openEmergencyPages < MAX_EMERGENCY_PAGES) {
            return FailureAction.EMERGENCY_PAGE;
        }
        if (audioTile && !occupantIsAudioTile) {
            return FailureAction.TRANSFER_EMERGENCY;
        }
        return FailureAction.WAIT_AND_RETRY;
    }

    /**
     * Espera antes de sondar o motor de novo depois de uma
     * falha terminal: o freio de 10 minutos do visitante, sem
     * martelar a rota nem reperguntar antes da hora.
     */
    static long retryDelayMs(String reason) {
        return BOT_WAIT_MS;
    }

    /** Texto honesto da espera na quadra, sem tela preta muda. */
    static String waitingLabel(String reason) {
        if ("bot-check".equals(reason)) {
            return "YouTube pediu verificação anti-robô · "
                    + "nova tentativa no motor em 10 min";
        }
        if ("login-required".equals(reason)) {
            return "Live indisponível para visitante · "
                    + "nova tentativa no motor em 10 min";
        }
        if ("live encerrada".equals(reason)) {
            return "Live encerrada · nova tentativa em 10 min";
        }
        if ("protection".equals(reason)) {
            return "Live protegida · nova tentativa em 10 min";
        }
        return "Sinal indisponível no motor · "
                + "nova tentativa em 10 min";
    }

    /**
     * Áudio da quadra: só a quadra do áudio ouve, e com a
     * página do YouTube da home aberta as quadras calam — quem
     * ouve é a página, sem duas lives falando juntas.
     */
    static boolean tileAudible(int index, int audioSlot,
                               boolean globalMute,
                               boolean meetubeHomeOpen) {
        return !globalMute && !meetubeHomeOpen
                && index == audioSlot;
    }

    /** Voltar com a página do YouTube da home aberta. */
    static HomeBackAction homeBackAction(boolean miniPlayerActive,
                                         boolean canGoBack) {
        if (miniPlayerActive) {
            return HomeBackAction.RETURN_FROM_MINI_PLAYER;
        }
        return canGoBack
                ? HomeBackAction.GO_BACK_IN_PAGE
                : HomeBackAction.EXIT_TO_HOME;
    }
}
