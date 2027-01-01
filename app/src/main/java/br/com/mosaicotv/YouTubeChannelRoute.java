package br.com.mosaicotv;

/**
 * Todos os canais do YouTube no motor do YouTube (beta129,
 * decisão do Helber em 2026-12-20 depois da prova da TN:
 * "vamos colocar todos com o motor do youtube").
 *
 * Live oficial do YouTube resolvida pelo snapshot toca pelo
 * motor do YouTube sem abrir o aplicativo/página dele:
 * resolução em Java como visitante + motor nativo vendorizado,
 * sem anúncio e com o L. Vale em tela cheia, na quadra do
 * mosaico 2/3/4 (teto 720p), na prévia grande "Continuar
 * assistindo" da home (muda, sem foco; Retomar reaproveita o
 * mesmo player) e na prévia de Canais (com o áudio do canal
 * focado, beta141). Expandir a
 * quadra sobe o teto no mesmo motor. Canal com sinal HLS/DASH
 * aprovado ou embed que não é do YouTube (Dailymotion) segue
 * no player de sempre. O botão YouTube da home continua
 * abrindo a página do YouTube, com mini player e volta ao
 * vídeo.
 *
 * Beta138 (foto do Helber na beta137: tela preta com
 * "playability LOGIN_REQUIRED · tentativa 5"): a rotação de
 * quatro clientes da beta137 tratava a verificação anti-robô
 * do YouTube como falha comum e martelava a rota de visitante
 * a cada poucos segundos, em todas as superfícies, trocando o
 * visitorData a cada tentativa e mostrando só o erro do
 * último cliente (o IOS, que recusa visitante mesmo em rede
 * limpa). A disciplina agora é a do próprio YouTube
 * (streams.ts): visitante VISIONOS, IOS_PRODUCER só para o
 * que o VISIONOS recusa como indisponível (conteúdo infantil)
 * ou quando o segmento provado falha; anti-robô ganha uma
 * única nova tentativa com visitorData novo e depois um freio
 * compartilhado e persistido (10 min, dobrando até 60 min)
 * em que nenhuma superfície pergunta de novo — a reserva é o
 * HLS/DASH aprovado e, só em tela cheia sem essa reserva, a
 * página embutida do YouTube direto na live (rota com conta/
 * SABR quando ele estiver logado nela), com o controle do
 * Mosaico e o L.
 *
 * Beta139 (foto/vídeo do Helber na beta138: Canais preso em
 * "nova tentativa do motor em 8 min", mas a tela cheia abria a
 * página e a CHV tocava ao vivo): a beta138 adaptou o freio do
 * streams.ts sem adaptar a outra metade dele — durante o freio
 * o YouTube põe a rota da conta/SABR primeiro, não espera. A
 * espera virou beco sem saída nas prévias únicas (Canais e
 * home), que nem sondagem agendada tinham. Agora essas prévias
 * usam a mesma página em modo prévia (muda, sem foco e sem a
 * interface dela) quando o visitante está recusado e não há
 * HLS aprovado; a rota normal continua sendo o motor sem
 * página, e nenhuma superfície pergunta ao visitante com o
 * freio ligado. Quadra do mosaico continua sem página (quatro
 * páginas pesadas não cabem no Stick): HLS aprovado, espera
 * honesta e sondagem agendada; expandir abre a emergência.
 *
 * Beta140 (vídeo detalhado do Helber na beta139): a página
 * de canal vazava a home/recomendações dela em Canais, tela
 * cheia e home, com OSD/ajuda sobre a live, e a A24 ficou
 * morta 17–18 min na quadra. Página de canal agora nasce
 * coberta até player cheio com quadro e sem interface da
 * página em superfície de canal; prévia de Canais/quadra é
 * adotada pela tela cheia; o mosaico admite uma única
 * página de emergência na quadra durante o freio.
 *
 * Beta141 (vídeo dele na beta140, Canais/Favoritos TN↔C5N):
 * canais do YouTube sem áudio na prévia de Canais (a prévia
 * nascia muda no motor e na página; HLS/IPTV sempre tiveram
 * som) e "Reconectando no motor… (Forbidden numeric value:
 * NaN · tentativa 1)" sobreposto a cada troca de foco. A
 * causa do NaN era o parse: live sem approxDurationMs virava
 * duração NaN e o JSONObject da carga recusava — a primeira
 * sintonia morria sempre e só a segunda, por HLS, entrava.
 * Número da carga agora é sempre finito; prévia de Canais
 * tem o áudio do canal focado no motor e na página (a da
 * home continua muda); e cada superfície tem um único dono
 * do texto de estado (motor/página), o host não escreve por
 * cima — era o texto embaralhado do vídeo.
 *
 * Beta148 (vídeo do Helber na beta147, mosaico de 4 com
 * Gaules e TN no YouTube: um rodando, o outro parado no
 * quadro, sem erro na tela): cada motor/página pedia foco
 * de áudio ao Android mesmo mudo (handleAudioFocus sempre
 * ligado no NativeVideo), e quem perdia o foco era pausado
 * pelo sistema — só a última live do YouTube tocava, as
 * irmãs congelavam. Foco de áudio agora é só da superfície
 * audível (quadra focada do mosaico 2/3/4, prévia de
 * Canais com som, tela cheia); quadra muda e prévia muda
 * da home não pedem foco e nunca são pausadas por ele.
 *
 * Beta150 (foto dele na beta149, mosaico de 4: Gaules 1
 * preso em "Carregando...", C5N no freio anti-robô já em
 * 19 min): a beta149 não bastou. A página de emergência da
 * quadra não tinha vigia — cobertura "Carregando…" sem
 * prazo, com painel escondido (chat da live) contando como
 * aberto na leitura de player cheio, então o quadro nunca
 * revelava e só o áudio tocava atrás. E o freio dobrava a
 * cada sondagem recusada (10 → 20 min) enquanto retry
 * "network"/"stream" de cada quadra pedia resolução fresca
 * ao visitante sem espaçamento compartilhado. Agora:
 * cobertura com prazo e falha honesta, painel só conta se
 * visível, quadro pronto revela mesmo sem player "cheio"
 * depois de uma graça, freio fixo de 10 min sem escalar,
 * resolução fresca só para endereço expirado e pergunta ao
 * visitante espaçada e compartilhada entre superfícies.
 *
 * Classe pura, testável sem Android; quem sintoniza é a
 * MainActivity (startPlayer/tuneInternationalNews).
 */
final class YouTubeChannelRoute {
    private YouTubeChannelRoute() {
    }

    static String artworkUrl(String videoId, String logo) {
        return isYouTubeVideoId(videoId)
                ? "https://i.ytimg.com/vi/" + videoId + "/hqdefault.jpg"
                : (logo == null ? "" : logo);
    }

    /** true só para id de vídeo do YouTube (11 caracteres). */
    static boolean isYouTubeVideoId(String videoId) {
        return videoId != null
                && videoId.matches("[A-Za-z0-9_-]{11}");
    }

    /**
     * A rota YouTube vale para esta sintonia? Toda live oficial
     * embutida do YouTube, em tela cheia e nunca numa superfície
     * de prévia (home/Canais têm rota própria; a da home é
     * muda, a de Canais tem o áudio do canal focado).
     */
    static boolean shouldRoute(String videoId, boolean embedded,
                               boolean fullscreen, boolean previewSurface) {
        return embedded && isYouTubeVideoId(videoId) && fullscreen
                && !previewSurface;
    }

    /** Prévia grande da home ("Continuar assistindo") no motor. */
    static boolean shouldRouteHomePreview(String videoId,
                                          boolean embedded) {
        return embedded && isYouTubeVideoId(videoId);
    }

    /** Quadra do mosaico 2/3/4 no motor, teto 720p. */
    static boolean shouldRouteTile(String videoId,
                                   boolean embedded) {
        return embedded && isYouTubeVideoId(videoId);
    }

    /**
     * Foco de áudio do Android (beta148): só a superfície
     * audível pede. Quadra muda do mosaico 2/3/4 e prévia
     * muda da home tocam sem foco — pedir foco mesmo mudo
     * fazia o Android pausar as lives irmãs do YouTube
     * (uma rodando, a outra parada no quadro, sem erro).
     */
    static boolean audioFocusFor(boolean audible,
                                 boolean previewMuted) {
        return audible && !previewMuted;
    }

    /** Prévia de Canais (3 colunas) no motor, com áudio. */
    static boolean shouldRouteBrowserPreview(String videoId,
                                             boolean embedded) {
        return embedded && isYouTubeVideoId(videoId);
    }

    /**
     * Rota da tentativa (beta136, fotos do Helber com C5N/TN/A24
     * pretos na beta135): a primeira sintonia vai pelos formatos
     * numerados; se ela não entrega quadro, a seguinte vai pelo
     * manifesto HLS da mesma live resolvida (outra entrega do
     * mesmo motor, na borda da live, sem player oficial e sem
     * controles/propaganda dele), e assim alternando. Uma rota
     * recusada no aparelho nunca vira tela preta para sempre.
     */
    static boolean preferHlsOnAttempt(int attempt) {
        return attempt > 0 && attempt % 2 == 1;
    }

    /** Vigia do primeiro quadro (beta136): sem tocar nem
     * informar tamanho nesse prazo, a tentativa é refeita por
     * outra rota — nunca preto mudo esperando para sempre. */
    static final long FIRST_FRAME_WATCHDOG_MS = 8_000L;

    /**
     * Clientes de visitante da resolução (beta138): só os dois
     * que o próprio YouTube usa como visitante. ANDROID e IOS
     * saíram da escada — o IOS recusa visitante com
     * LOGIN_REQUIRED mesmo em rede limpa (provado da VM na TN
     * atual, com VISIONOS/IOS_PRODUCER/ANDROID respondendo), e
     * era o erro dele, o último da rotação, que a beta137
     * mostrava na foto do Helber, escondendo a causa real.
     */
    static String guestClientName(int step) {
        if (step == 0) return "VISIONOS";
        if (step == 1) return "IOS_PRODUCER";
        return "";
    }

    static int guestClientCount() {
        return 2;
    }

    /**
     * Teto de altura da tentativa: se o decoder/superfície do
     * aparelho recusar a primeira sintonia, as seguintes
     * descem (720p, depois 480p) em vez de repetir a mesma
     * carga preta; tocando, expandir sobe de novo.
     */
    /** Teto de fps da quadra (beta156): mosaico/prévia
     * (teto <= 720p) nasce em 30 fps — 720p60 VP9/AV1 ao
     * lado de três quadras no Stick de 2 GB é o caminho do
     * preto com áudio; 60 fps só em tela cheia. */
    static int fpsCapForHeight(int maxHeight) {
        return maxHeight > 0 && maxHeight <= 720 ? 30 : 0;
    }

    /** Diagnóstico honesto da carga (beta156): rota e
     * formato no texto de estado, para a foto do Helber
     * dizer onde a imagem morreu. */
    static String loadDiag(boolean hls, int capHeight,
                           int itag, int height, int fps,
                           String mime) {
        if (hls) return "motor HLS · teto " + capHeight
                + "p" + (fpsCapForHeight(capHeight) > 0
                        ? fpsCapForHeight(capHeight) : "");
        String codec = mime == null ? ""
                : mime.contains("avc1") ? " avc"
                : mime.contains("vp09") ? " vp9"
                : mime.contains("av01") ? " av1" : "";
        return "motor itag " + itag + " · " + height + "p"
                + fps + codec;
    }

    static int heightCapOnAttempt(int maxHeight, int attempt) {
        if (attempt >= 4) return Math.min(maxHeight, 480);
        if (attempt >= 2) return Math.min(maxHeight, 720);
        return maxHeight;
    }

    /** Freio da verificação anti-robô (beta138, disciplina do
     * streams.ts do YouTube): recusa espera 10 min antes de
     * uma única sondagem. Beta150: sem dobrar — a sondagem é
     * uma pergunta só, espaçada e compartilhada, então
     * escalar para 20/40/60 min só deixava a quadra morta
     * mais tempo (foto do Helber: 19 min na beta149) sem
     * perguntar menos ao YouTube. Três resoluções de
     * visitante seguidas passando esquecem o freio. */
    static final long BOT_FIRST_WAIT_MS = 10 * 60_000L;
    static final long BOT_MAX_WAIT_MS = BOT_FIRST_WAIT_MS;
    static final int BOT_PASSES_TO_FORGET = 3;

    /** A recusa é a verificação anti-robô ("Sign in to confirm
     * you're not a bot")? LOGIN_REQUIRED sozinho também é
     * idade/membros — quem separa é o motivo, que a beta137
     * descartava no parse. */
    static boolean isBotCheck(String status, String reason) {
        return "LOGIN_REQUIRED".equals(status)
                && reason != null
                && reason.toLowerCase(java.util.Locale.ROOT)
                        .contains("bot");
    }

    static boolean isLoginRequired(String status) {
        return "LOGIN_REQUIRED".equals(status);
    }

    /** Espera do freio depois de uma recusa nova: sempre os
     * mesmos 10 min (beta150), nunca escalando à toa; valor
     * persistido de versão antiga acima do teto é cortado. */
    static long nextBotWaitMs(long previousWaitMs, int passed) {
        return BOT_FIRST_WAIT_MS;
    }

    /** Espera persistida saneada: freio antigo de 20/40/60
     * min gravado pela beta149 ou anterior não segura a
     * quadra além do teto atual. */
    static long clampBotWaitMs(long waitMs) {
        if (waitMs <= 0) return 0;
        return Math.min(waitMs, BOT_MAX_WAIT_MS);
    }

    /** Quanto falta do freio agora (0 = pode sondar uma vez).
     * Relógio voltado para trás não segura o freio. */
    static long botWaitRemainingMs(long refusedAtMs, long waitMs,
                                   long nowMs) {
        if (refusedAtMs <= 0 || waitMs <= 0 || nowMs < refusedAtMs)
            return 0;
        long remaining = refusedAtMs + waitMs - nowMs;
        return Math.max(0, remaining);
    }

    /** Contagem viva mm:ss da espera anti-robô (beta179). */
    static String botCountdownLabel(long remainingMs) {
        long seconds = Math.max(0L, (remainingMs + 999L) / 1000L);
        return String.format(java.util.Locale.ROOT, "%d:%02d",
                seconds / 60L, seconds % 60L);
    }

    /** A única página de emergência passa para a quadra
     * focada ou recém-sintonizada (beta179, foto T13 preta):
     * quem espera nunca fica preso atrás da primeira quadra. */

    /** Rótulo honesto da espera do freio para a tela. */
    static String botWaitLabel(long remainingMs) {
        if (remainingMs <= 0) return "agora";
        long minutes = (remainingMs + 59_999L) / 60_000L;
        return minutes <= 1 ? "1 min" : minutes + " min";
    }

    /**
     * Página embutida do YouTube como reserva de emergência
     * (beta138): só em tela cheia, só quando o visitante foi
     * recusado por anti-robô/login e o canal não tem HLS/DASH
     * aprovado para cair. É a rota com conta/SABR que o
     * Mosaico já tem embutida; a rota normal do canal continua
     * sendo o motor sem página.
     */
    static boolean shouldOpenCobaltFallback(boolean fullscreen,
                                          boolean hasApprovedHls,
                                          boolean botOrLoginRefusal) {
        return fullscreen && !hasApprovedHls && botOrLoginRefusal;
    }

    /**
     * Página em modo prévia como reserva de emergência
     * (beta139): prévia única (Canais/home), muda, sem foco e
     * sem a interface da página, só quando o visitante foi
     * recusado por anti-robô/login e não há HLS/DASH aprovado.
     * É a rota da conta/SABR que a tela cheia provou no
     * aparelho dele; sem recusa, a prévia continua no motor
     * sem página.
     */

    /**
     * Única página de emergência na quadra do mosaico
     * (beta140, vídeo do Helber na beta139: A24 morta por
     * 17–18 min no mosaico de 4 enquanto a tela cheia tocava
     * pela página): quatro páginas pesadas não cabem no Fire
     * Stick, mas uma cabe — a primeira quadra sem HLS aprovado
     * na recusa anti-robô/login usa a página em modo prévia
     * (interface escondida, áudio da quadra focada); as demais
     * esperam o freio com o motivo na tela, como antes.
     */
    /* Beta201: todas as quadras rodam. O teto de 1 pagina
     * (beta140) garantia uma quadra esperando sempre que duas
     * caiam no anti-robo sem HLS -- foi o que o Helber viu na
     * beta200. Estado/audio/foco ja sao por quadra (beta148);
     * pagina em previa tem teto 720p30 no decodes(). */

    /**
     * Espera antes de tentar o motor de novo: falha transitória
     * de resolução/decoder/stream tenta de novo com resolução
     * fresca, nascendo na cabeça da live — nada de atraso,
     * nunca 12h atrás. Espera crescente com teto de 60 s
     * (beta138: mais espaçada que a da beta137, que martelava
     * a rota de visitante a cada 1–15 s). Proteção, live
     * encerrada e recusa anti-robô/login não ganham nova
     * tentativa no motor: quem chama cai para o HLS/DASH
     * aprovado, para a página de emergência (tela cheia ou
     * prévia única) ou espera o freio acabar na quadra.
     */
    /** Nova tentativa do motor pede resolução fresca ao
     * visitante? Só quando o endereço expirou (403 do
     * segmento). Rede e stream reusam a resolução em cache
     * alternando formatos numerados ↔ HLS da mesma live:
     * voltar do YouTube para o mosaico 4 fazia cada quadra
     * martelar a rota de visitante a cada retry até o
     * YouTube ligar o freio anti-robô (fotos do Helber
     * 2026-12-22, beta148/149: TN/C5N esperando o freio e
     * Gaules preso em "Carregando..." só com áudio). */
    static boolean freshResolutionOnRetry(String reason) {
        return "expired".equals(reason);
    }

    /** Resolução fresca compartilhada (beta150): endereço
     * provado há menos de um minuto não é perguntado de novo
     * por outra quadra/superfície — o cache é um só para o
     * canal, e retry de irmã reusa o mesmo endereço. */
    static final long FRESH_CACHE_MIN_AGE_MS = 60_000L;
    /** Espaçamento mínimo entre perguntas ao visitante de
     * qualquer superfície/canal: quadras do mosaico, prévia
     * da home e prévia de Canais dividem a mesma fila e o
     * mesmo ritmo, nunca uma rajada paralela. */
    static final long GUEST_ASK_MIN_SPACING_MS = 5_000L;
    /** Falha recente da mesma live compartilhada também
     * contra pedido fresco: outra superfície não repergunta
     * o que acabou de falhar. */
    static final long SHARED_FAILURE_MS = 30_000L;

    /** O pedido fresco pode perguntar ao visitante agora, ou
     * reusa o cache compartilhado ainda jovem? */
    static boolean freshAskAllowed(boolean hasCache,
                                   long cacheAgeMs) {
        return freshAskAllowed(hasCache, cacheAgeMs, false);
    }

    /** Beta151 (foto do Helber na beta150: C5N tocando atrás
     * de "Reconectando no motor… (expired · tentativa 1 · em
     * 5 s)", mosaico travando, antes liso): endereço que o
     * segmento acabou de recusar (403) nunca volta pelo cache
     * jovem — a regra da beta150 devolvia o mesmo endereço
     * expirado, a quadra recarregava, tomava outro 403 e a
     * espera visível escalava. Cache jovem só protege
     * endereço que ainda não foi recusado. */
    static boolean freshAskAllowed(boolean hasCache,
                                   long cacheAgeMs,
                                   boolean addressesRefused) {
        return addressesRefused || !hasCache
                || cacheAgeMs >= FRESH_CACHE_MIN_AGE_MS;
    }

    /**
     * A resolução em cache (ainda dentro da validade) é
     * devolvida para este pedido? Beta202: a condição antiga
     * do resolvedor era um OU de três termos e o termo
     * "sem pedido fresco" devolvia o endereço recusado
     * (403) mesmo com addressesRefused — cache jovem morto
     * voltava por até 60 s na renovação silenciosa de
     * network/stream e no retry, apesar de a beta201 dizer
     * que cache jovem recusado nunca volta. Agora a regra é
     * uma só, provada em teste: recusado nunca volta, com
     * ou sem pedido fresco, em qualquer idade; sem recusa,
     * pedido comum reusa o cache e pedido fresco só
     * repergunta depois do minuto de proteção.
     */
    static boolean cachedResolutionReturned(boolean hasCache,
                                            long cacheAgeMs,
                                            boolean forceFresh,
                                            boolean addressesRefused) {
        if (!hasCache || addressesRefused) return false;
        if (!forceFresh) return true;
        return cacheAgeMs < FRESH_CACHE_MIN_AGE_MS;
    }

    /** Renovação de quadra que já estava tocando (beta151):
     * o motor nativo segue tocando o buffer enquanto tenta o
     * segmento de novo, e a página do YouTube renova os
     * endereços no lugar sem reiniciar — o host fazia o
     * contrário: overlay, espera de 5 s, resolução espaçada
     * e recarga da cabeça da live, quadro congelado o tempo
     * todo. Tocando, a renovação é imediata e invisível;
     * só vira reconexão visível se ela falhar. */
    static boolean silentRenewal(String reason,
                                 boolean wasPlaying) {
        return wasPlaying && ("expired".equals(reason)
                || "network".equals(reason)
                || "stream".equals(reason));
    }

    /** Falha recente compartilhada: quadra tocando que
     * precisa renovar não fica 30 s congelada atrás da falha
     * de uma irmã — 5 s de respiro bastam contra a
     * martelada; sintonia fria mantém os 30 s. */
    static boolean sharedFailureBlocks(long failureAgeMs,
                                       boolean urgent) {
        return failureAgeMs >= 0 && failureAgeMs
                < (urgent ? 5_000L : SHARED_FAILURE_MS);
    }

    /** Quanto esperar antes da próxima pergunta ao visitante
     * para respeitar o espaçamento compartilhado (0 = já). */
    static long guestAskDelayMs(long lastAskAtMs, long nowMs) {
        return guestAskDelayMs(lastAskAtMs, nowMs, false);
    }

    /** Espaçamento do visitante vale para sintonia fria
     * (rajada de quadras/prévias). Renovação urgente de
     * quadra tocando não dorme na fila única: o buffer que
     * ainda toca é de segundos, e dormir 5 s segurando a
     * fila congelava a quadra e atrasava as irmãs
     * (beta151). A fila continua serializando as perguntas,
     * então não vira rajada paralela. */
    static long guestAskDelayMs(long lastAskAtMs, long nowMs,
                                boolean urgent) {
        if (urgent || lastAskAtMs <= 0 || nowMs < lastAskAtMs)
            return 0;
        return Math.max(0, lastAskAtMs
                + GUEST_ASK_MIN_SPACING_MS - nowMs);
    }

    /** Próximo jornal pronto no snapshot (beta218/beta20):
     * só sintoniza quando o snapshot nomeia OUTRO vídeo —
     * resintonizar o encerrado reperguntava o visitante a
     * cada tentativa e acordava o freio anti-robô. */
    static boolean nextLiveReady(String endedVideoId,
                                 String snapshotVideoId) {
        return snapshotVideoId != null
                && isYouTubeVideoId(snapshotVideoId)
                && !snapshotVideoId.equals(endedVideoId);
    }

    static long engineRetryDelayMs(String reason, int attempt) {
        return engineRetryDelayMs(reason, attempt, false);
    }

    /** Espera da reconexão: sintonia fria mantém o ritmo
     * espaçado da beta150 (5/15/30/60 s, anti-robô). Quadra
     * que já tocava renova na hora e sem overlay (beta151)
     * — esperar com o quadro congelado era o travamento da
     * foto; se a renovação silenciosa falhar, as seguintes
     * voltam ao ritmo espaçado e visível. */
    static long engineRetryDelayMs(String reason, int attempt,
                                   boolean wasPlaying) {
        if ("protection".equals(reason)
                || "live encerrada".equals(reason)
                || "bot-check".equals(reason)
                || "login-required".equals(reason)
                || attempt < 0) return -1;
        if (wasPlaying && attempt == 0
                && silentRenewal(reason, true)) return 0L;
        if (attempt == 0) return 5_000L;
        if (attempt == 1) return 15_000L;
        if (attempt == 2) return 30_000L;
        return 60_000L;
    }

    /**
     * O player oficial do YouTube não existe mais no Mosaico
     * (beta135): id de vídeo do YouTube nunca abre embed
     * oficial em superfície nenhuma. Só o embed que não é do
     * YouTube (Dailymotion da Panamericana) segue no player
     * embutido de sempre.
     */
    static boolean officialEmbedAllowed(String videoId) {
        // Só o embed Dailymotion, com id de verdade depois do
        // prefixo: id vazio/nulo/qualquer outro não é embed
        // permitido (a negação simples deixava "" passar).
        return videoId != null
                && videoId.startsWith("dailymotion:")
                && videoId.length() > "dailymotion:".length();
    }

    /**
     * Selo honesto: só afirma resolução que o player nativo
     * realmente decodificou (onVideoSizeChanged). Sem tamanho
     * conhecido, nenhum selo inventado. Em tela cheia o motor
     * não tem teto do Mosaico; na quadra o teto é 720p.
     */
    static String streamInfoLabel(int width, int height) {
        String described = StreamInfo.describe(width, height,
                "", "", 0, "", false, true);
        return described.isEmpty() ? "YouTube"
                : "YouTube · " + described;
    }

    /**
     * Deep link que o Cobalt entrega ao YouTube TV para abrir
     * direto no vídeo/live. O data do Intent NÃO é a URL
     * carregada (essa vem do cobalt.APP_URL do manifest): é
     * uma string entregue ao web app via
     * h5vcc.runtime.initialDeepLink/evento deeplink, e o
     * parser dele espera a URL canônica watch?v= — a rota
     * interna tv#/watch?v= tem path /tv e o v dentro do
     * fragmento, então era tratada como lançamento sem
     * conteúdo e caía na home (foto Helber beta26,
     * 2027-01-01 19:29). Id fora do formato de vídeo vira
     * "" — sem link, o YouTube abre na página inicial dele,
     * nunca num endereço inventado.
     */
    static String watchUrl(String videoId) {
        return isYouTubeVideoId(videoId)
                ? "https://www.youtube.com/watch?v=" + videoId
                : "";
    }

    /**
     * Extra url_params do Cobalt: cada chave=valor é anexado
     * à URL de partida do APP_URL no cold start, então
     * v=<id> faz a própria página de TV nascer no vídeo.
     * O filtro do Cobalt (^[a-zA-Z0-9_=]*$) descarta id com
     * hífen em silêncio: para esses, devolve null e quem
     * segura a navegação é o deep link + o script de guarda.
     */
    static CharSequence[] cobaltUrlParams(String videoId) {
        return isYouTubeVideoId(videoId)
                && videoId.matches("[A-Za-z0-9_]{11}")
                ? new CharSequence[]{"v=" + videoId}
                : null;
    }

    /**
     * Script de guarda injetado na página do Cobalt pela
     * activity (evaluateJavaScript), repetido nos primeiros
     * segundos porque a página pode ainda não ter carregado
     * na primeira tentativa. Três trabalhos, todos da classe
     * do defeito beta26 (toque na quadra anti-robô abria a
     * home com popup "Update Available" do TizenTube):
     *
     * 1. Semeia a config do userscript TizenTube
     *    (localStorage ytaf-configuration) com o updater, a
     *    boas-vindas e o reload-home desligados. Embutido, o
     *    GetVersion() devolve o versionName do Mosaico, que
     *    nunca iguala a release do TizenTubeCobalt: sem
     *    desligar, o popup nasce em toda abertura e o
     *    "Update Now" baixaria um APK separado dentro do
     *    Mosaico. A config semeada vale da próxima abertura.
     * 2. Nesta abertura, intercepta só a consulta de release
     *    do updater e responde a própria versão como a mais
     *    nova: nenhum modal, nenhum toast de falha, e o
     *    resto do userscript (adblock/SponsorBlock) intacto.
     * 3. Com navigate=true e id válido, leva a rota da
     *    página de TV para #/watch?v=<id> se ela ainda não
     *    estiver lá — a emergência tem que cair na live,
     *    não na home, mesmo se o deep link for consumido
     *    antes do reload-home do userscript.
     */
    static String cobaltGuardScript(String videoId,
                                    boolean navigate) {
        String id = isYouTubeVideoId(videoId) ? videoId : "";
        return "(function(){try{"
                + "var c={};try{c=JSON.parse(localStorage"
                + ".getItem('ytaf-configuration')||'{}')"
                + "}catch(e){}"
                + "c.enableUpdater=false;"
                + "c.showWelcomeToast=false;"
                + "c.reloadHomeOnStartup=false;"
                + "c.dontCheckUpdateUntil=4102444800;"
                + "localStorage.setItem('ytaf-configuration',"
                + "JSON.stringify(c));"
                + "if(!window.__mosaicoCobaltGuard){"
                + "window.__mosaicoCobaltGuard=true;"
                + "var f=window.fetch;"
                + "window.fetch=function(u,o){try{"
                + "var s=(typeof u==='string')?u:"
                + "((u&&u.url)||'');"
                + "if(s.indexOf('api.github.com/repos/reisxd/"
                + "TizenTubeCobalt/releases/latest')>=0){"
                + "var v='2.0.2';try{v=window.h5vcc.tizentube"
                + ".GetVersion()}catch(e){}"
                + "return Promise.resolve(new Response("
                + "JSON.stringify({tag_name:'v'+v,"
                + "published_at:'2026-01-01T00:00:00Z',"
                + "body:'',assets:[]}),{status:200,headers:"
                + "{'Content-Type':'application/json'}}))}"
                + "}catch(e){}"
                + "return f.apply(this,arguments)}}"
                + (navigate && !id.isEmpty()
                        ? "if(location.hash.indexOf('v=" + id
                                + "')<0){location.hash="
                                + "'/watch?v=" + id + "'}"
                        : "")
                + "}catch(e){}})();";
    }
}
