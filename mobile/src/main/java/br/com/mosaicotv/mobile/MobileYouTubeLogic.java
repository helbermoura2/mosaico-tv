package br.com.mosaicotv.mobile;

/**
 * Decisões puras do YouTube sem propaganda no celular (beta13),
 * iguais às regras da TV: o canal do YouTube toca no motor do
 * YouTube embutido (visitante, sem página e sem anúncio), a
 * quadra do mosaico tem teto de 720p e a tela cheia/expandida
 * sobe para 2160p no mesmo motor, o player oficial incorporado
 * nunca é rota nem reserva, e a página do YouTube só entra como
 * emergência anti-robô/login — até uma página por quadra,
 * igual à TV (beta201), com o freio de 10 minutos respeitado
 * (quem impõe o freio é o resolvedor da TV, compartilhado e
 * persistido; aqui só se decide o que a quadra faz com a falha).
 *
 * Classe pura, testável sem Android; quem sintoniza é a
 * MobileMainActivity, e quem toca é o motor da TV compilado do
 * mesmo arquivo-fonte via TvYouTubeBridge.
 */
final class MobileYouTubeLogic {

    /** Teto de decode da quadra do mosaico 2/3/4, igual à TV. */
    static final int TILE_CAP_HEIGHT = 720;
    /** Teto em 1 tela/quadra expandida, igual à TV. */
    static final int FULL_CAP_HEIGHT = 2160;
    /** Freio anti-robô do visitante: 10 min, sem escalar. */
    static final long BOT_WAIT_MS = 10 * 60_000L;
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
    /**
     * Live encerrada (beta18): o programa acabou e outro já
     * pode estar no ar com outro video_id. Isso não é recusa
     * do visitante, então não espera o freio anti-robô de
     * 10 minutos: em segundos a quadra busca o snapshot
     * fresco de lives verificadas e, se a live nova já
     * estiver lá, troca sozinha para ela. Era a CNN Brasil
     * preta da beta17 às 23h07, com CNN Portugal, TN e T13
     * tocando e ela em "Live encerrada · nova tentativa
     * em 10 min" com outro programa já no ar.
     */
    static final long LIVE_ENDED_RETRY_MS = 5_000L;
    /**
     * Snapshot fresco ainda nomeia a mesma live encerrada
     * (a nova ainda não entrou no snapshot, que atualiza em
     * minutos): reconfere o snapshot a cada minuto, sem
     * religar o motor na live morta — quem não é reperguntado
     * é o visitante, e o freio dele continua intacto para
     * anti-robô/login de verdade.
     */
    static final long LIVE_ENDED_RECHECK_MS = 60_000L;

    enum FailureAction {
        /** Abrir o Cobalt embutido em tela cheia. */
        EMERGENCY_COBALT,
        /** Esperar o freio e sondar de novo. */
        WAIT_AND_RETRY
    }

    enum HomeBackAction {
        /** Voltar do mini player para a tela do vídeo. */
        RETURN_FROM_MINI_PLAYER,
        /** Voltar navega dentro da página do YouTube. */
        GO_BACK_IN_PAGE,
        /** Na raiz a página pede para sair: fecha para a home. */
        EXIT_TO_HOME
    }

    private MobileYouTubeLogic() {}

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

    /** A live que tocava acabou (programa trocou)? */
    static boolean liveEnded(String reason) {
        return "live encerrada".equals(reason);
    }

    /**
     * A rota resolvida ainda é a mesma live que acabou:
     * não religa o motor nela (seria reperguntar o visitante
     * pela live morta); só reconfere o snapshot depois.
     * Video_id diferente é a live nova e entra na hora.
     */
    static boolean sameEndedLive(String resolvedVideoId,
                                 String endedVideoId) {
        return endedVideoId != null && !endedVideoId.isEmpty()
                && endedVideoId.equals(resolvedVideoId);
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
                                       boolean fullscreen) {
        if (!botOrLoginRefusal(reason) || hasApprovedHls
                || !fullscreen) {
            return FailureAction.WAIT_AND_RETRY;
        }
        return FailureAction.EMERGENCY_COBALT;
    }

    /**
     * Espera antes de sondar de novo depois de uma falha
     * terminal: anti-robô/login/proteção esperam o freio de
     * 10 minutos do visitante, sem martelar a rota nem
     * reperguntar antes da hora. Live encerrada não é recusa
     * do visitante: em segundos busca o snapshot fresco e
     * troca para a live nova que já estiver no ar, sem
     * 10 minutos de tela preta por programa que trocou.
     */
    static long retryDelayMs(String reason) {
        return liveEnded(reason)
                ? LIVE_ENDED_RETRY_MS : BOT_WAIT_MS;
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
                    + "home · toque nesta quadra para tentar "
                    + "abrir agora · nova tentativa em 2 min";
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
     * Busca forçada do snapshot depois de live encerrada:
     * o cache pode nomear a live morta por até um minuto e
     * a rota em cache nem buscava de novo (beta17), então a
     * quadra repetia a live encerrada mesmo depois da
     * espera. Forçar é uma busca HTTP ao snapshot, não uma
     * pergunta ao visitante; o piso curto só junta quadras
     * irmãs que acabaram juntas na mesma busca.
     */
    static final long SNAPSHOT_FORCED_MIN_MS = 15_000L;

    static boolean snapshotForcedFetchDue(long nowMs,
                                          long lastAttemptMs) {
        return lastAttemptMs <= 0L
                || nowMs - lastAttemptMs
                        >= SNAPSHOT_FORCED_MIN_MS;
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

    /**
     * Texto honesto da espera na quadra, sem tela preta muda.
     * Beta25 (foto do Helber em 2027-01-01: CNN Brasil na
     * quadra em "verificação anti-robô · nova tentativa em
     * 10 min", sem caminho nenhum): a quadra em espera
     * anti-robô/login é tocável e o toque abre a emergência
     * Cobalt direto na live em tela cheia, na hora, sem
     * reperguntar o visitante e sem furar o freio de 10 min
     * do motor — o texto diz isso na quadra, em vez de só
     * prometer a nova tentativa. Rota nova para tocar na
     * quadra sem o visitante não existe provada (a CNN Brasil
     * não tem HLS oficial fora do YouTube e rodar cliente de
     * visitante foi o que ligou o freio na beta137), então a
     * mitigação honesta é esta: espera com saída tocável.
     */
    static String waitingLabel(String reason) {
        if ("bot-check".equals(reason)) {
            return "YouTube pediu verificação anti-robô · "
                    + "toque nesta quadra para abrir agora no "
                    + "YouTube em tela cheia · nova tentativa "
                    + "no motor em 10 min";
        }
        if ("login-required".equals(reason)) {
            return "Live indisponível para visitante · "
                    + "toque nesta quadra para abrir agora no "
                    + "YouTube em tela cheia · nova tentativa "
                    + "no motor em 10 min";
        }
        if ("live encerrada".equals(reason)) {
            return "Live encerrada · "
                    + "procurando a live nova do canal…";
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
                               boolean youtubeHomeOpen) {
        return !globalMute && !youtubeHomeOpen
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
