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
    /**
     * Página de emergência que não entregou quadro (beta16):
     * nova tentativa em 2 minutos, não nos 10 do freio do
     * visitante. O freio continua valendo para quem pergunta
     * ao visitante — o resolvedor nem pergunta com ele ligado
     * e cai direto na ponte SABR/página —, mas a página em si
     * pode ter falhado por falta de login na conta (instalação
     * nova do celular, sem o login que a TV já tem) ou por
     * tropeço transitório dela; esperar o freio inteiro com a
     * quadra preta era o "cnn nem rodou" da beta15. Dois
     * minutos é também o tempo que a ponte SABR cala depois
     * de uma recusa definitiva: quem logar no YouTube da home
     * espera no máximo isso para a quadra tentar de novo.
     */
    static final long PAGE_RETRY_MS = 2 * 60_000L;
    /**
     * Player nativo (reserva oficial/canal direto) que gastou
     * as reconexões da TV: o celular não tem tecla OK para
     * tentar de novo, então a quadra resintoniza sozinha
     * depois desta espera, sem morrer de vez na tela.
     */
    static final long NATIVE_RETRY_MS = 10_000L;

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

    /**
     * Espera depois que a página de emergência falhou sem
     * entregar quadro: 2 minutos para a página tentar de
     * novo (login feito nesse meio-tempo já vale), sem
     * reperguntar o visitante antes do freio dele acabar.
     * Saída da página e o resto esperam o freio inteiro.
     */
    static long emergencyRetryDelayMs(String pageReason) {
        return "page-cover-timeout".equals(pageReason)
                ? PAGE_RETRY_MS : BOT_WAIT_MS;
    }

    /**
     * Texto da espera depois da página de emergência: sem
     * quadro na página, o caminho que falta no celular novo
     * é entrar na conta uma vez no YouTube da home, igual ao
     * login que a TV já tem — dizer isso na quadra em vez de
     * só prometer nova tentativa em 10 minutos.
     */
    static String emergencyWaitingLabel(String engineReason,
                                        String pageReason) {
        if ("page-cover-timeout".equals(pageReason)) {
            return "YouTube pediu verificação anti-robô · "
                    + "entre na conta uma vez no YouTube da "
                    + "home · nova tentativa em 2 min";
        }
        return waitingLabel(engineReason);
    }

    /**
     * Texto de estado do player nativo sobre a quadra: só
     * antes do primeiro quadro. Depois que a imagem tocou,
     * reconexão é invisível como a renovação do motor
     * (beta151) — nada de texto sobre o vídeo, que era o
     * "Sinal indisponível" sobre a T13 tocando na beta15.
     */
    static boolean nativeStatusVisible(String status,
                                       boolean frameRendered) {
        return status != null && !status.isEmpty()
                && !frameRendered;
    }

    /**
     * Snapshot de lives verificadas (beta17): uma tentativa por
     * minuto, compartilhada pelas quatro quadras, valendo também
     * para a tentativa que falhou. Antes, sem cache de falha,
     * cada quadra refazia a busca que tinha acabado de falhar,
     * em fila, e as quatro ficavam em "Carregando <canal>…"
     * (foto da beta16, 2026-12-30 às 22h38).
     */
    static final long SNAPSHOT_ATTEMPT_MS = 60_000L;

    static boolean snapshotFetchDue(long nowMs, long lastAttemptMs) {
        return lastAttemptMs <= 0L
                || nowMs - lastAttemptMs >= SNAPSHOT_ATTEMPT_MS;
    }

    /**
     * Rota do catálogo que pode tocar já com o snapshot em cache
     * (mesmo velho ou vazio) não espera rede: reserva oficial
     * TN/T13, HLS direto da CNN Portugal e live verificada já
     * conhecida entram na hora. Só a rota vazia — canal que só
     * tem a live do YouTube, como a CNN Brasil — espera a busca
     * única do snapshot antes de declarar indisponível.
     */
    static boolean catalogRouteWaitsSnapshot(String route) {
        return route == null || route.isEmpty();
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
