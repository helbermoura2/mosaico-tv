package br.com.mosaicotv;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Contrato Argos TV -> Mosaico ("Argos cérebro, Mosaico tela"). Classe
 * pura, sem Android, para o parsing/validação e a autenticação serem
 * testáveis em teste unitário. O transporte (Messenger/Bundle) mora em
 * {@link ArgosEventSinkService}; o desenho, em {@link ArgosEventPanel}.
 *
 * Fase 1 (tarja oficial do android-core): SHOW_EVENT ganha campos
 * OPCIONAIS com os dados que a tarja oficial desenha (kind/state/
 * magnitude da página sísmica, issuer/message/area da civil, métricas
 * da chuva, ticker etc.). Compatibilidade: VERSION continua 1 — o
 * cliente Argos da Fase 0 recusa HELLO_ACK com outra versão — e a
 * novidade é anunciada no bit {@link #CAPABILITY_OFFICIAL_TARJA} das
 * capacidades. Argos antigo (só campos da Fase 0) continua funcionando:
 * a tarja oficial desenha com o que houver e o painel mantém a tarja
 * da Fase 0 como reserva quando a fachada do core não está no APK.
 * Mosaico antigo recebendo os campos novos simplesmente os ignora.
 *
 * Fase 3 (mapa oficial na coluna do L, SEM ducking — o volume do
 * canal não abaixa): SHOW_EVENT ganha mapJson, o companion completo
 * (lat/lon em par, magnitude, profundidade, mapJson) e a identidade
 * provider/catalog/officialEventId/aliases (idem companion), para o
 * mapa oficial do core desenhar epicentro/costas e o ShakeMap USGS
 * resolver o id sem adivinhar provedor. Bit
 * {@link #CAPABILITY_OFFICIAL_MAP}; VERSION continua 1 e o bit
 * sozinho não libera modo nenhum — quem decide o L continua o Argos.
 *
 * Fase 3 rodada 2 (radar civil na lateral do L + inset
 * storm/regional/Brasil sobreposto, SEM ducking): SHOW_EVENT ganha
 * o meta opcional do frame de radar (framePresent/frameAtEpochMs/
 * frameSource/frameScopeName/frameScopeWest/South/East/North/
 * frameCredit/framePartialCoverage) e a imagem chega depois, fora
 * de banda, em {@link #MSG_EVENT_FRAME} (eventId + o mesmo meta +
 * frameMime/frameWidth/frameHeight/frameBytes, no máximo
 * {@link #MAX_FRAME_BYTES} bytes), fire-and-forget, sem ack novo.
 * Bit {@link #CAPABILITY_RADAR_FRAME}, anunciado só com o bridge do
 * core compilado (o desenho do inset é do core); VERSION continua
 * 1. Meta malformado vira ausência inteira: sem framePresent
 * confiável não há placeholder inventado. Pendência chuva: o frame
 * vem do supplier vivo do Argos e pode chegar depois do SHOW_EVENT;
 * frameExpected (só chuva, só com supplier real) reserva o inset
 * com o texto de reserva do core, sem meta inventada, e o
 * EVENT_FRAME tardio carrega a meta honesta do frame que chegou.
 *
 * Cotação no L (2026-12-16, estilo CNN Money): SHOW_EVENT ganha os
 * campos OPCIONAIS de mercado marketLabels/marketValues/
 * marketChanges/marketSeries (String[] paralelos, no máximo 6
 * ativos; série separada por vírgula, no máximo 48 pontos finitos,
 * vazio = sem mini gráfico), marketAsOf e marketSource. A tarja
 * inferior vem pronta do Argos/core só com "COTAÇÕES" — valor
 * nenhum é desenhado nela pelo host; os cards moram na coluna
 * lateral. Saneamento all-or-nothing, como a meta do frame:
 * tamanhos divergentes ou item fora do teto derrubam o mercado
 * INTEIRO para ausência (painel mínimo, nenhum card inventado ou
 * truncado — preço cortado é preço errado). VERSION continua 1.
 *
 * Temperatura (beta97, restauração): o remetente (Argos TV,
 * MosaicoEventDetails.weather) já enviava os 16 campos weather*
 * do Summary horário real e o core pinado já tinha
 * ArgosTarja.weather/WeatherData, mas o Mosaico descartava os
 * campos no parse e a rota caía em NONE — tarja de temperatura
 * pronta nunca aparecia, só a reserva do host. SHOW_EVENT passa
 * a carregar os 16 campos com os MESMOS tetos do remetente
 * (textos longos 80, valores 24, conditionKey token
 * [A-Za-z]{1,32}, epochs plausíveis, stormForecast booleano);
 * ausência continua "" / 0 / false, nada inventado. A chuva do
 * mesmo cartão viaja nos campos rain* de sempre e entra
 * aninhada no WeatherData só quando há chuva real (adapter).
 * VERSION continua 1.
 *
 * Sísmico premium no L (beta107): SHOW_EVENT ganha o opcional
 * seismicMmi (double, intensidade estimada; NaN/ausente = sem
 * intensidade, faixa saneada 0..12) para a lateral do L — a
 * tarja pronta do core continua inteira e inalterada, a
 * lateral só mostra o que ela não mostra inteiro. Tempo: o
 * durationMs que chega já é o tempo inteiro de presença do
 * overlay (slot da tarja + tail do mapa: M6 45 s etc.) e o L
 * fica esse tempo todo, contado da exibição confirmada
 * (ACK_SHOWING) — expiresAtEpochMs é só validade (chega com
 * folga do remetente) e NÃO desconta latência de
 * chegada/fila do tempo em tela; expired() continua barrando
 * evento já vencido antes de exibir. Título sem prefixo
 * REPLAY/TESTE duplicado; flags demo/replay continuam.
 *
 * Ticker inteiro no L (varredura dos irmãos): SHOW_EVENT ganha
 * os opcionais rainBriefing (análise IA da chuva, teto 800 como
 * o weatherBriefing — a temperatura/sensação já viajavam nos
 * weather* do mesmo cartão e a rota da chuva agora os usa),
 * frameMotionText/frameMotionNewerAtEpochMs/
 * frameMotionOlderAtEpochMs (movimento das nuvens do ticker de
 * satélite, tudo-ou-nada sem derrubar o frame), marketContext
 * (segmento de sessão do ticker normal de cotações, teto 320),
 * alertId/originTimeEpochMs e a página do companion inteira
 * (companionId, tempos, país, área, resumo de tsunami, revisão,
 * magnitude anterior e resumos reais). Tetos iguais aos do
 * remetente; ausência continua ausência. VERSION continua 1.
 *
 * Fila serial + tudo em L no host (2026-12-18, regra do dono:
 * tudo entra em L, um de cada vez, tempo inteiro, nada
 * atropela, nenhum aviso perdido): SHOW_EVENT que chega com
 * outro aviso na tela enfileira no Mosaico (ArgosSerialQueue,
 * FIFO sem teto) em vez de substituir o atual; displayMode
 * OVERLAY não rebaixa mais nada aqui — toda categoria recolhe
 * em L com lateral DETALHES, salvo o toggle local do usuário
 * desligado (escolha explícita dele, mesmo protocolo). Acks:
 * ACK_RECEIVED = aceito/enfileirado (NÃO implica exibição
 * imediata), ACK_SHOWING só na exibição de verdade,
 * ACK_DONE no fim do tempo inteiro de cada um; "replaced" por
 * ocupação não existe mais. expiresAtEpochMs só barra aviso
 * já vencido na chegada; enfileirado não vence esperando e o
 * durationMs inteiro conta da exibição confirmada. Bit
 * {@link #CAPABILITY_SERIAL_ALL_L} anuncia o desenho: com ele,
 * o Argos não deve cair para o overlay dele por demora do
 * ACK_SHOWING depois do ACK_RECEIVED (o aviso está na fila do
 * host e vai exibir), nem mandar o próximo esperando
 * substituição — o próximo só entra depois do ACK_DONE do
 * anterior, aqui ou na fila do Argos. VERSION continua 1.
 *
 * Resumos sísmicos reais (complemento beta107): SHOW_EVENT
 * ganha os opcionais populationSummary / nearbySummary /
 * feltSummary (textos reais da fonte — população exposta,
 * cidades próximas, relatos de percepção — com o mesmo teto
 * de 320 do remetente, controle fora e espaços colapsados;
 * ausente = ""). Eles alimentam o Alert do core (ticker da
 * tarja pronta, SeismicFooter) e as linhas vivas da lateral
 * DETALHES; nada é resumido nem inventado aqui.
 *
 * Conjunto Curilas (beta109, Argos TV 1.0.233): SHOW_EVENT ganha
 * os opcionais summaryDay/summaryComplete/summaryAlertsJson
 * (array JSON do AlertCodec, no máximo 5 sismos, teto 24000)/
 * summaryTotalsJson (objeto JSON do DailySeismicTotals, teto
 * 2000) para o host montar a tarja de resumo pronta do core
 * (ArgosTarja.summary) em L, infoKind/infoTitle/infoDetail
 * (previsão do dia/voz/satélite/cotação pendente) e
 * validUntilEpochMs (validade da categoria para a lateral).
 * Tetos iguais aos do remetente; JSON fora do formato/teto vira
 * ausência inteira, nunca tarja pela metade. VERSION continua 1.
 *
 * Update silencioso de contexto: o fio NÃO tem mensagem própria
 * de update (só SHOW_EVENT/EVENT_FRAME/HIDE/BYE). Host tolerante:
 * um SHOW com o mesmo eventId, mesma identidade/magnitude/
 * revisão e só contexto sísmico melhor (população/cidades/
 * percepção, principal e companion) atualiza a lateral no lugar
 * — sem reentrada, sem som, sem relógio novo e sem entrar na
 * fila de novo (isContextOnlyUpdateOf/mergedContext). Revisão de
 * magnitude (ou título/detalhe/estado diferentes) continua
 * aviso novo na fila serial. O que o Argos precisa mandar para
 * isto valer de verdade: reenviar o SHOW_EVENT do mesmo
 * eventId com os resumos melhores (ou, melhor, uma mensagem
 * UPDATE_CONTEXT dedicada) — hoje o enriquecimento dele só
 * atualiza o overlay local e nada atravessa para o host.
 *
 * Mapa animado estilo Moji (beta117, variante B): EVENT_FRAME pode
 * repetir ate {@link #MAX_MAP_SEQUENCE_FRAMES} vezes para o mesmo
 * eventId, cada um com as chaves exatas frameIndex (0 = mais
 * antigo), frameCount, sequenceId, satelliteBase e satelliteAt
 * (epoch ms da base GOES do composto satelite+radar). Sem as
 * chaves de sequencia o frame e o unico legado de sempre, intacto.
 * Bit {@link #CAP_MAP_SEQUENCE} anuncia a montagem no host;
 * VERSION continua 1 e host antigo ignora as chaves novas e fica
 * com o frame unico que o produtor manda para ele. A sequencia e
 * sempre tardia/opcional: SHOW_EVENT (inclusive critico) nunca
 * espera frame nenhum para exibir.
 *
 * Alarme de chuva da Liberdade (beta147, Argos TV 1.0.244):
 * SHOW_EVENT categoria rain ganha os opcionais rainAlarm*
 * (eco de radar analisado no Argos: sobre/chegando, parcial,
 * distância/direção do eco, intensidade/área /10, pico mm/h,
 * deslocamento, ETA e epoch do quadro) com os mesmos tetos
 * do remetente (MosaicoEventDetails.sanitized). Ausência =
 * false/NaN/-1/""/0 e a tarja de chuva de sempre; alarme
 * inválido vira ausência inteira no adapter, nunca meio fato
 * desenhado. VERSION continua 1.
 */
final class ArgosProtocol {
    static final int VERSION = 1;
    static final String ACTION = "br.com.mosaicotv.action.ARGOS_EVENT_SINK";
    static final String ARGOS_PACKAGE = "top.monitorglobal.tv.preview";
    /**
     * SHA-256 do certificado de assinatura do Argos TV, extraído do APK
     * oficial publicado (monitor-global-tv-1.0.214.apk em
     * monitorglobal.top, sha256 do APK conferindo com o manifesto
     * stable.json, cujo certificateSha256 é este mesmo valor). É dado
     * público do APK de release, não segredo. Se o Argos trocar de
     * certificado, atualizar aqui junto com o manifesto.
     */
    static final String ARGOS_CERT_SHA256 =
            "1e11295641c7701f909a73683eda7b9fefc62504a20730c5785bdfe22e0d5b82";

    // Argos -> Mosaico
    static final int MSG_HELLO = 1;
    static final int MSG_HEARTBEAT = 2;
    static final int MSG_SHOW_EVENT = 3;
    static final int MSG_HIDE_EVENT = 4;
    static final int MSG_BYE = 5;
    /** Frame de radar tardio do evento atual (rodada 2, sem ack). */
    static final int MSG_EVENT_FRAME = 6;
    // Mosaico -> Argos
    static final int MSG_HELLO_ACK = 101;
    static final int MSG_HEARTBEAT_ACK = 102;
    static final int MSG_ACK_RECEIVED = 103;
    static final int MSG_ACK_SHOWING = 104;
    static final int MSG_ACK_DONE = 105;

    static final int CAPABILITY_L = 1;
    static final int CAPABILITY_OVERLAY = 2;
    /** Bit da Fase 1: tarja oficial do android-core presente no APK. */
    static final int CAPABILITY_OFFICIAL_TARJA = 4;
    /** Bit da Fase 3: mapa oficial do core na coluna do L. */
    static final int CAPABILITY_OFFICIAL_MAP = 8;
    /**
     * Bit da Fase 3 rodada 2: inset de radar do core (civil na
     * lateral do L, storm/civil rebaixado sobreposto) alimentado
     * por MSG_EVENT_FRAME. Só anunciado com o bridge do core no
     * APK: quem desenha o inset é o core, não o host.
     */
    static final int CAPABILITY_RADAR_FRAME = 16;
    /**
     * Bit da fila serial + tudo em L no host (2026-12-18): o
     * Mosaico enfileira SHOW_EVENT atrás do aviso atual (FIFO,
     * sem teto, sem "replaced"), exibe cada um pelo tempo
     * inteiro e recolhe toda categoria em L (displayMode
     * OVERLAY é ignorado; só o toggle local do usuário
     * desligado rebaixa para sobreposta). ACK_RECEIVED passa a
     * significar aceito/enfileirado — ACK_SHOWING pode demorar
     * o tempo dos avisos na frente e isso NÃO é falha: sem
     * fallback para o overlay do Argos depois do RECEIVED.
     */
    static final int CAPABILITY_SERIAL_ALL_L = 32;
    /**
     * Bit do mapa animado (beta117): o host monta sequencia de ate
     * {@link #MAX_MAP_SEQUENCE_FRAMES} EVENT_FRAME repetidos
     * (frameIndex/frameCount/sequenceId + satelliteBase/
     * satelliteAt) e entrega ao core. So anunciado com o bridge
     * do core no APK, como o bit do frame de radar: quem desenha
     * o inset animado e o core, nao o host.
     */
    static final int CAP_MAP_SEQUENCE = 64;
    /** Teto de frames da sequencia animada (memoria do Fire Stick). */
    static final int MAX_MAP_SEQUENCE_FRAMES = 6;
    /** Teto de cada dimensao decodificada de frame de sequencia. */
    static final int MAX_SEQUENCE_FRAME_DIMENSION = 512;
    /**
     * Gate honesto da base satelite: base GOES com mais de 35 min
     * (o mesmo MAX_AGE do produtor/core) nao sustenta o rotulo
     * SATELITE + RADAR; frame unico e o frame mais novo da
     * sequencia sao julgados contra agora, frames antigos da
     * sequencia contra o proprio at (base contemporanea do eco).
     */
    static final long SATELLITE_BASE_MAX_AGE_MS = 35L * 60_000L;
    /** Folga de relogio do remetente para satelliteAt no futuro. */
    static final long SATELLITE_CLOCK_SKEW_MS = 120_000L;

    /** Teto do frameBytes do EVENT_FRAME (256 KiB, cabe no Binder). */
    static final int MAX_FRAME_BYTES = 262_144;
    /** Teto de cada dimensão declarada/decodificada do frame. */
    static final int MAX_FRAME_DIMENSION = 1024;
    /** Capacidades sem tarja/mapa oficiais; o serviço soma se houver. */
    static final int CAPABILITIES = CAPABILITY_L | CAPABILITY_OVERLAY
            | CAPABILITY_SERIAL_ALL_L;

    static final String REASON_FINISHED = "finished";
    static final String REASON_DISMISSED = "dismissed";
    static final String REASON_REPLACED = "replaced";
    static final String REASON_NOT_WATCHING = "not_watching";
    static final String REASON_HIDDEN = "hidden";
    static final String REASON_ERROR = "error";

    /**
     * Duração vem do Argos e é o tempo inteiro de presença do
     * overlay (decisão do dono: em L o tempo é o mesmo, nenhum
     * teto do host corta categoria real — M8 com tail, pareado
     * e irmãos ficam muito abaixo disto). Só saneamos o
     * absurdo para um evento malformado nunca travar o L:
     * piso de 3 s e teto de sanidade de 15 min, que nenhuma
     * categoria real alcança.
     */
    static final long MIN_DURATION_MS = 3_000L;
    static final long MAX_DURATION_MS = 900_000L;
    static final long DEFAULT_DURATION_MS = 15_000L;
    /**
     * Defesa Civil (CAP severo/extremo) no máximo ~17 s, decisão
     * do Helber ("30 é muita coisa pra alerta. No resto está
     * certo"). O Argos já manda 17 s; o teto aqui é defesa do
     * host contra remetente antigo mandando 30 s. Cell broadcast
     * (civil_phone*) tem tempo próprio de 20 s e não entra;
     * nenhuma outra categoria é cortada.
     */
    static final long CIVIL_MAX_MS = 17_000L;

    static long cappedDurationMs(String category, long durationMs) {
        if ("civil_defense".equals(category)
                || "civil_replay".equals(category)) {
            return Math.min(CIVIL_MAX_MS, durationMs);
        }
        return durationMs;
    }

    enum DisplayMode {
        L, OVERLAY;

        /** displayMode desconhecido/ausente vira tarja sobreposta, nunca L. */
        static DisplayMode parse(String raw) {
            return raw != null && "L".equalsIgnoreCase(raw.trim()) ? L : OVERLAY;
        }
    }

    /**
     * Meta saneado do frame de radar (SHOW_EVENT e EVENT_FRAME
     * carregam os mesmos campos). Ausente é um objeto só,
     * {@link #ABSENT} com present=false — nunca null, para o painel
     * e o bridge não precisarem de checagem defensiva. Lixo em
     * qualquer campo essencial (fonte fora da whitelist, epoch
     * implausível, escopo não-finito/desordenado/fora do globo,
     * nome do escopo vazio) derruba o meta inteiro para ausência:
     * inset com fonte/área errada é pior que inset nenhum. O
     * crédito só é aparado no teto (pode vir vazio: o core monta o
     * dele a partir da fonte, como no overlay).
     */
    static final class FrameMeta {
        static final FrameMeta ABSENT = new FrameMeta(false, 0L, "", "",
                Double.NaN, Double.NaN, Double.NaN, Double.NaN, "", false,
                "", 0L, 0L, false, 0L);

        final boolean present;
        final long atEpochMs;
        /** Fonte canônica da whitelist (maiúsculas). */
        final String source;
        final String scopeName;
        final double scopeWest;
        final double scopeSouth;
        final double scopeEast;
        final double scopeNorth;
        final String credit;
        final boolean partialCoverage;
        /** Movimento das nuvens (ticker de satélite); "" = sem
         *  estimativa confiável, como no overlay. */
        final String motionText;
        final long motionNewerAtEpochMs;
        final long motionOlderAtEpochMs;
        /** Composto satelite+radar: base GOES sob o eco (furo
         *  corrigido na beta117: antes nao atravessava o fio e o
         *  header rotulava CAPPI/RADAR). */
        final boolean satelliteBase;
        /** Epoch ms da base GOES; 0 sem base satelite. */
        final long satelliteAtEpochMs;

        private FrameMeta(boolean present, long atEpochMs, String source,
                          String scopeName, double scopeWest,
                          double scopeSouth, double scopeEast,
                          double scopeNorth, String credit,
                          boolean partialCoverage, String motionText,
                          long motionNewerAtEpochMs,
                          long motionOlderAtEpochMs,
                          boolean satelliteBase,
                          long satelliteAtEpochMs) {
            this.present = present;
            this.atEpochMs = atEpochMs;
            this.source = source;
            this.scopeName = scopeName;
            this.scopeWest = scopeWest;
            this.scopeSouth = scopeSouth;
            this.scopeEast = scopeEast;
            this.scopeNorth = scopeNorth;
            this.credit = credit;
            this.partialCoverage = partialCoverage;
            this.motionText = motionText;
            this.motionNewerAtEpochMs = motionNewerAtEpochMs;
            this.motionOlderAtEpochMs = motionOlderAtEpochMs;
            this.satelliteBase = satelliteBase;
            this.satelliteAtEpochMs = satelliteAtEpochMs;
        }

        /** Rotulo honesto do header do inset. */
        String headerLabel() {
            return satelliteBase ? "SATÉLITE + RADAR" : source;
        }

        /**
         * Gate de idade da base contra agora (frame unico e frame
         * mais novo da sequencia): sem base, sempre passa; com
         * base, satelliteAt plausivel, nao futuro alem da folga
         * de relogio e idade ate 35 min.
         */
        boolean satelliteFreshAt(long nowEpochMs) {
            if (!satelliteBase) return true;
            return satelliteAtEpochMs > 0L
                    && satelliteAtEpochMs
                            <= nowEpochMs + SATELLITE_CLOCK_SKEW_MS
                    && nowEpochMs - satelliteAtEpochMs
                            <= SATELLITE_BASE_MAX_AGE_MS;
        }

        /**
         * Base contemporanea do proprio frame (frames antigos da
         * sequencia animada): a base nao pode ser muito mais
         * velha que o eco que ela sustenta, nem posterior a ele
         * alem da folga de relogio.
         */
        boolean satelliteContemporaneous() {
            if (!satelliteBase) return true;
            return satelliteAtEpochMs > 0L
                    && atEpochMs - satelliteAtEpochMs
                            <= SATELLITE_BASE_MAX_AGE_MS
                    && satelliteAtEpochMs - atEpochMs
                            <= SATELLITE_CLOCK_SKEW_MS;
        }

        /** Fontes que o core sabe desenhar (ArgosMapFrame.Source). */
        private static String whitelistSource(Object value) {
            if (!(value instanceof String)) return "";
            String candidate = ((String) value).trim()
                    .toUpperCase(Locale.ROOT);
            switch (candidate) {
                case "NASA":
                case "REALEARTH":
                case "RADAR":
                case "RAINVIEWER":
                case "STORM":
                    return candidate;
                default:
                    return "";
            }
        }

        static FrameMeta parse(Map<String, Object> fields) {
            if (fields == null || !flag(fields.get("framePresent"))) {
                return ABSENT;
            }
            long at = epoch(fields.get("frameAtEpochMs"));
            String source = whitelistSource(fields.get("frameSource"));
            String scopeName = text(fields.get("frameScopeName"), 80);
            double west = decimal(fields.get("frameScopeWest"),
                    -180.0, 180.0);
            double east = decimal(fields.get("frameScopeEast"),
                    -180.0, 180.0);
            double south = decimal(fields.get("frameScopeSouth"),
                    -90.0, 90.0);
            double north = decimal(fields.get("frameScopeNorth"),
                    -90.0, 90.0);
            if (at <= 0L || source.isEmpty() || scopeName.isEmpty()
                    || !Double.isFinite(west) || !Double.isFinite(east)
                    || !Double.isFinite(south) || !Double.isFinite(north)
                    || west >= east || south >= north) {
                return ABSENT;
            }
            // Movimento: tudo-ou-nada (texto + quadros
            // ordenados/plausíveis); lixo vira ausência do
            // segmento, nunca derruba o frame inteiro.
            String motionText = text(fields.get("frameMotionText"), 240);
            long motionNewer = epoch(
                    fields.get("frameMotionNewerAtEpochMs"));
            long motionOlder = epoch(
                    fields.get("frameMotionOlderAtEpochMs"));
            if (motionText.isEmpty() || motionOlder <= 0L
                    || motionNewer <= motionOlder) {
                motionText = "";
                motionNewer = 0L;
                motionOlder = 0L;
            }
            // Base satelite (chaves exatas satelliteBase/
            // satelliteAt): tudo-ou-nada como o resto do meta.
            // Base declarada sem horario plausivel derruba o meta
            // inteiro -- composto sem idade conhecida nao ganha
            // rotulo SATELITE + RADAR nem entra como radar puro.
            boolean satelliteBase = flag(fields.get("satelliteBase"));
            long satelliteAt = epoch(fields.get("satelliteAt"));
            if (satelliteBase && satelliteAt <= 0L) {
                return ABSENT;
            }
            return new FrameMeta(true, at, source, scopeName,
                    west, south, east, north,
                    text(fields.get("frameCredit"), 160),
                    flag(fields.get("framePartialCoverage")),
                    motionText, motionNewer, motionOlder,
                    satelliteBase, satelliteBase ? satelliteAt : 0L);
        }
    }

    /**
     * EVENT_FRAME validado (antes do decode, que é do serviço):
     * eventId, meta presente e saneado, mime da whitelist, dimensões
     * declaradas dentro do teto e bytes não-vazios dentro do teto.
     * Qualquer lixo devolve null e a mensagem é descartada em
     * silêncio — fire-and-forget não tem ack de erro.
     */
    static final class EventFrame {
        final String eventId;
        final FrameMeta meta;
        final String mime;
        final int width;
        final int height;
        final byte[] bytes;
        /** Posicao na sequencia (0 = mais antigo); 0 no legado. */
        final int frameIndex;
        /** Total da sequencia (1..6); 1 = frame unico legado. */
        final int frameCount;
        /** Identidade da sequencia; "" no frame unico legado. */
        final String sequenceId;

        private EventFrame(String eventId, FrameMeta meta, String mime,
                           int width, int height, byte[] bytes,
                           int frameIndex, int frameCount,
                           String sequenceId) {
            this.eventId = eventId;
            this.meta = meta;
            this.mime = mime;
            this.width = width;
            this.height = height;
            this.bytes = bytes;
            this.frameIndex = frameIndex;
            this.frameCount = frameCount;
            this.sequenceId = sequenceId;
        }

        boolean isSequenceFrame() {
            return frameCount > 1;
        }
    }

    static EventFrame parseEventFrame(Map<String, Object> fields) {
        if (fields == null) return null;
        String eventId = text(fields.get("eventId"), 128);
        FrameMeta meta = FrameMeta.parse(fields);
        String mime = text(fields.get("frameMime"), 32)
                .toLowerCase(Locale.ROOT);
        int width = frameDimension(fields.get("frameWidth"));
        int height = frameDimension(fields.get("frameHeight"));
        Object rawBytes = fields.get("frameBytes");
        if (eventId.isEmpty() || !meta.present
                || !("image/jpeg".equals(mime)
                        || "image/png".equals(mime)
                        || "image/webp".equals(mime))
                || width <= 0 || height <= 0
                || !(rawBytes instanceof byte[])) {
            return null;
        }
        byte[] bytes = (byte[]) rawBytes;
        if (bytes.length == 0 || bytes.length > MAX_FRAME_BYTES) {
            return null;
        }
        // Sequencia animada (chaves exatas frameIndex/frameCount/
        // sequenceId): ausentes = frame unico legado, intacto.
        // Presentes, valem todas juntas e dentro dos tetos --
        // sequencia malformada e descartada inteira, nunca vira
        // frame solto fora de ordem no inset.
        boolean hasIndex = fields.containsKey("frameIndex");
        boolean hasCount = fields.containsKey("frameCount");
        boolean hasSequence = fields.containsKey("sequenceId");
        if (!hasIndex && !hasCount && !hasSequence) {
            return new EventFrame(eventId, meta, mime, width, height,
                    bytes, 0, 1, "");
        }
        int frameIndex = sequenceInt(fields.get("frameIndex"));
        int frameCount = sequenceInt(fields.get("frameCount"));
        String sequenceId = text(fields.get("sequenceId"), 128);
        if (!hasIndex || !hasCount || !hasSequence
                || frameCount < 1
                || frameCount > MAX_MAP_SEQUENCE_FRAMES
                || frameIndex < 0 || frameIndex >= frameCount
                || sequenceId.isEmpty()
                || (frameCount == 1 && frameIndex != 0)) {
            return null;
        }
        return new EventFrame(eventId, meta, mime, width, height, bytes,
                frameIndex, frameCount, sequenceId);
    }

    /** Inteiro exato da sequencia: nao-numero/fracionario vira -1. */
    private static int sequenceInt(Object value) {
        if (!(value instanceof Number)) return -1;
        double parsed = ((Number) value).doubleValue();
        if (!Double.isFinite(parsed) || parsed != Math.floor(parsed)
                || parsed < Integer.MIN_VALUE
                || parsed > Integer.MAX_VALUE) {
            return -1;
        }
        return (int) parsed;
    }

    private static int frameDimension(Object value) {
        if (!(value instanceof Number)) return -1;
        long parsed = ((Number) value).longValue();
        return parsed >= 1 && parsed <= MAX_FRAME_DIMENSION
                ? (int) parsed : -1;
    }

    /**
     * Mercado saneado do SHOW_EVENT (cotação no L). Ausente é um
     * objeto só, {@link #ABSENT} com present=false — nunca null.
     * Arrays paralelos: labels/values/changes/series têm o mesmo
     * tamanho (1..6); changes pode ser vazio por item e series
     * vazia (ou de 1 ponto) significa sem mini gráfico daquele
     * ativo, nunca gráfico inventado. asOf 0 / source "" são
     * ausência do rodapé, não derrubam os cards.
     */
    static final class Market {
        static final Market ABSENT = new Market(false,
                Collections.emptyList(), Collections.emptyList(),
                Collections.emptyList(), Collections.emptyList(),
                0L, "", "");

        final boolean present;
        final List<String> labels;
        final List<String> values;
        final List<String> changes;
        /** Série real por ativo (pontos finitos); vazia = sem gráfico. */
        final List<List<Double>> series;
        final long asOfEpochMs;
        final String source;
        /** Segmento de sessão do ticker normal de cotações;
         *  "" = ausente (ticker do L fica no básico honesto). */
        final String context;

        private Market(boolean present, List<String> labels,
                       List<String> values, List<String> changes,
                       List<List<Double>> series, long asOfEpochMs,
                       String source, String context) {
            this.present = present;
            this.labels = labels;
            this.values = values;
            this.changes = changes;
            this.series = series;
            this.asOfEpochMs = asOfEpochMs;
            this.source = source;
            this.context = context;
        }

        int size() {
            return labels.size();
        }

        /**
         * All-or-nothing: labels/values são obrigatórios e
         * paralelos; changes/series ausentes viram vazio por item
         * (ausência = ausência), mas presentes com tamanho
         * divergente derrubam o mercado inteiro. Item fora do
         * teto (label/value 24, change 16), vazio onde não pode,
         * com controle, série com mais de 48 pontos ou ponto
         * não-finito/ilegível: idem, ausência inteira — nunca
         * truncar valor nem desenhar card pela metade.
         */
        static Market parse(Map<String, Object> fields) {
            if (fields == null) return ABSENT;
            List<?> labels = stringItems(fields.get("marketLabels"));
            List<?> values = stringItems(fields.get("marketValues"));
            if (labels == null || values == null
                    || labels.isEmpty() || labels.size() > 6
                    || values.size() != labels.size()) {
                return ABSENT;
            }
            List<?> changes = stringItems(fields.get("marketChanges"));
            List<?> series = stringItems(fields.get("marketSeries"));
            if ((fields.containsKey("marketChanges")
                        && (changes == null
                            || changes.size() != labels.size()))
                    || (fields.containsKey("marketSeries")
                        && (series == null
                            || series.size() != labels.size()))) {
                return ABSENT;
            }
            List<String> cleanLabels = new ArrayList<>();
            List<String> cleanValues = new ArrayList<>();
            List<String> cleanChanges = new ArrayList<>();
            List<List<Double>> cleanSeries = new ArrayList<>();
            for (int i = 0; i < labels.size(); i++) {
                String label = marketText(labels.get(i), 24, false);
                String value = marketText(values.get(i), 24, false);
                String change = changes == null ? ""
                        : marketText(changes.get(i), 16, true);
                List<Double> points = series == null
                        ? Collections.emptyList()
                        : marketSeries(series.get(i));
                if (label == null || value == null || change == null
                        || points == null) {
                    return ABSENT;
                }
                cleanLabels.add(label);
                cleanValues.add(value);
                cleanChanges.add(change);
                cleanSeries.add(points);
            }
            String source = marketText(
                    fields.get("marketSource"), 48, true);
            // Contexto é segmento opcional do ticker: lixo ou
            // acima do teto do remetente (320) vira ausência do
            // segmento, nunca derruba os cards reais.
            String context = marketText(
                    fields.get("marketContext"), 320, true);
            return new Market(true,
                    Collections.unmodifiableList(cleanLabels),
                    Collections.unmodifiableList(cleanValues),
                    Collections.unmodifiableList(cleanChanges),
                    Collections.unmodifiableList(cleanSeries),
                    epoch(fields.get("marketAsOf")),
                    source == null ? "" : source,
                    context == null ? "" : context);
        }

        /** String[] do Bundle ou List; outro tipo = null (lixo). */
        private static List<?> stringItems(Object value) {
            if (value instanceof List) return (List<?>) value;
            if (value instanceof String[]) {
                return java.util.Arrays.asList((String[]) value);
            }
            return null;
        }

        /**
         * Texto de mercado dentro do teto, sem controle; null =
         * inválido (derruba o mercado, ou só a fonte). Vazio só
         * onde allowEmpty (change/source). Não trunca: valor
         * cortado viraria outro preço na tela.
         */
        private static String marketText(Object value, int maxLength,
                                         boolean allowEmpty) {
            if (value == null) return allowEmpty ? "" : null;
            if (!(value instanceof String)) return null;
            String raw = ((String) value).trim();
            // Controle (quebra de linha, tab, etc.) derruba o
            // item ANTES de normalizar espaços: colapsar \s+
            // primeiro transformaria "Dólar\nX" em "Dólar X" e o
            // controle passaria escondido para a tela.
            for (int i = 0; i < raw.length(); i++) {
                if (Character.isISOControl(raw.charAt(i))) {
                    return null;
                }
            }
            String trimmed = raw.replaceAll("\\s+", " ");
            if (trimmed.length() > maxLength
                    || (!allowEmpty && trimmed.isEmpty())) {
                return null;
            }
            return trimmed;
        }

        /**
         * Série "1.2,3.4,..." de até 48 pontos finitos; vazia =
         * sem gráfico. Token ilegível/não-finito/absurdo ou mais
         * de 48 pontos devolve null e derruba o mercado inteiro.
         */
        private static List<Double> marketSeries(Object value) {
            if (value == null) return Collections.emptyList();
            if (!(value instanceof String)) return null;
            String raw = ((String) value).trim();
            if (raw.isEmpty()) return Collections.emptyList();
            String[] tokens = raw.split(",", -1);
            if (tokens.length > 48) return null;
            List<Double> points = new ArrayList<>();
            for (String token : tokens) {
                String clean = token.trim();
                if (clean.isEmpty()) return null;
                double point;
                try {
                    point = Double.parseDouble(clean);
                } catch (NumberFormatException invalid) {
                    return null;
                }
                if (!Double.isFinite(point)
                        || Math.abs(point) > 1.0e12) {
                    return null;
                }
                points.add(point);
            }
            return Collections.unmodifiableList(points);
        }
    }

    /** Evento validado, pronto para desenhar. */
    static final class Event {
        final String eventId;
        final String title;
        final String detail;
        final String severity;
        final String category;
        final DisplayMode displayMode;
        final long durationMs;
        final long expiresAtEpochMs;
        // --- Fase 1: campos opcionais que a tarja oficial desenha ---
        // Ausente = "" / NaN / 0 / -1 / false; nunca inventamos dado.
        final String kind;          // earthquake|tsunami (página sísmica)
        final String state;         // warning|watch|advisory|ended|...
        final String source;        // fonte desenhada na tarja
        final String ticker;        // rodapé; vazio = core monta o dele
        final String revision;      // "Nova estimativa..." / revisão
        final String countryCode;   // bandeira da página sísmica
        final String targetArea;    // área monitorada (regional)
        final String tsunamiSummary;
        final String issuer;        // civil: órgão emissor
        final String message;       // civil: mensagem oficial (rola)
        final String area;          // civil: área/município
        final String companionKind;
        final String companionState;
        final String companionTitle;
        final String companionDetail;
        final String companionSource;
        final String rainState;
        final String rainLevel;
        final String stopText;
        final double magnitude;
        final double previousMagnitude;
        final double depthKm;
        /** Intensidade estimada (MMI); NaN = sem intensidade. */
        final double seismicMmi;
        /** Resumos reais da fonte; "" = ausente, sem linha. */
        final String populationSummary;
        final String nearbySummary;
        final String feltSummary;
        final double rainRateMmH;
        final double rainAmountMm;
        final double rainForecastRateMmH;
        final long issuedAtEpochMs;
        final long eventTimeEpochMs;
        final int rainArrivalMinutes;
        final int rainEndMinutes;
        final int rainDurationMinutes;
        final boolean demo;
        final boolean replay;
        final boolean fromPhone;
        // --- Conteúdo civil/chuva/storm do core: campos estruturados
        // que a tarja pronta desenha (sem parsear texto composto). ---
        final String rainTitle;
        final String rainDurationText;
        final long rainExpiresEpochMs;
        final boolean rainLiquid;
        // Alarme de chuva da Liberdade (rainAlarm* do fio):
        // fatos do eco de radar para a tarja central do L.
        final boolean rainAlarm;
        final boolean rainAlarmRainNow;
        final boolean rainAlarmPartial;
        final double rainAlarmDistanceKm;
        final double rainAlarmSpeedKmh;
        final double rainAlarmPeakRateMmH;
        final int rainAlarmIntensityScore;
        final int rainAlarmAreaScore;
        final int rainAlarmEtaMinutes;
        final String rainAlarmDirection;
        final String rainAlarmMotionDirection;
        final long rainAlarmFrameAtEpochMs;
        final long civilExpiresEpochMs;
        final String stormMode;
        final String stormTitle;
        final String stormStateUf;
        final String stormStation;
        final String stormModels;
        final String stormSeverePotential;
        final String stormPlace;
        final String stormMovement;
        final String stormRadarSource;
        final double stormPeakDbz;
        final double originLatitude;
        final double originLongitude;
        final long stormPreviousAtEpochMs;
        final long stormStartEpochMs;
        final long stormEndEpochMs;
        final int stormCount;
        final boolean stormLightning;
        final boolean stormHailSignal;
        final boolean stormRadarPresent;
        // --- Fase 3: mapa oficial (sísmico/tsunami) + identidade ---
        // Ausente = "" / NaN / lista vazia; sem dado real, sem mapa.
        final String mapJson;
        final String provider;
        final String catalog;
        final String officialEventId;
        final List<String> aliases;
        final double companionOriginLatitude;
        final double companionOriginLongitude;
        final double companionMagnitude;
        final double companionDepthKm;
        final String companionMapJson;
        final String companionProvider;
        final String companionCatalog;
        final String companionOfficialEventId;
        final List<String> companionAliases;
        // --- Fase 3 rodada 2: meta do frame de radar (nunca null) ---
        final FrameMeta frameMeta;
        /** Chuva: frame real a caminho pelo supplier vivo do Argos. */
        final boolean frameExpected;
        // --- Coluna lateral do L (2026-12-16): o que a tarja não
        // mostra inteiro. A tarja resume os municípios ("Itu +3")
        // a partir de area; a lista completa e as instruções de
        // segurança do CAP não viajavam no protocolo. Campos
        // opcionais: ausente = lista vazia / "" e a lateral fica
        // mínima, sem repetir a tarja. O remetente (Argos TV)
        // preenche a partir dos geocodes/instruction do CAP. ---
        final List<String> municipalities;
        final String safetyInstructions;
        // --- Cotação no L (2026-12-16): mercado saneado, nunca
        // null; ausente = lateral mínima, sem card inventado. ---
        final Market market;
        // --- Temperatura (beta97): os 16 campos weather* do
        // Summary horário que a tarja pronta do core desenha
        // (ArgosTarja.WeatherData). Ausente = "" / 0 / false. ---
        final String weatherTemperature;
        final String weatherCondition;
        final String weatherHumidity;
        final String weatherWind;
        final String weatherTiming;
        final String weatherTemperatureValue;
        final String weatherFeelsValue;
        final String weatherHumidityValue;
        final String weatherWindValue;
        final String weatherGustValue;
        final String weatherWindDirection;
        final String weatherConditionKey;
        final long weatherExpiresEpochMs;
        final long weatherGeneratedAtEpochMs;
        final long weatherReferenceAtEpochMs;
        final boolean weatherStormForecast;
        final String weatherBriefing;
        final String weatherOutlook;
        final String weatherTrend;
        final long rainAtEpochMs;
        final String civilSender;
        // --- Ticker inteiro no L: análise IA da chuva e a
        // página do companion/identidade sísmica inteiras. ---
        final String rainBriefing;
        final String alertId;
        final long originTimeEpochMs;
        final String companionId;
        final long companionIssuedAtEpochMs;
        final long companionEventTimeEpochMs;
        final long companionOriginTimeEpochMs;
        final String companionCountryCode;
        final String companionTargetArea;
        final String companionTsunamiSummary;
        final String companionRevision;
        final double companionPreviousMagnitude;
        final String companionPopulationSummary;
        final String companionNearbySummary;
        final String companionFeltSummary;
        // --- Conjunto Curilas (beta109): resumo diário + info
        // genérica + validade da categoria. Ausente = "" /
        // false / 0; JSON saneado só no formato/teto, o parse
        // estrutural é do adapter (AlertCodec/DailySeismicTotals
        // são package-private no core). ---
        final String summaryDay;
        final boolean summaryComplete;
        final String summaryAlertsJson;
        final String summaryTotalsJson; final String forecastJson; final String cgeJson;
        final String infoKind;
        final String infoTitle;
        final String infoDetail;
        final long validUntilEpochMs;

        Event(String eventId, String title, String detail, String severity,
              String category, DisplayMode displayMode, long durationMs,
              long expiresAtEpochMs) {
            this(eventId, title, detail, severity, category, displayMode,
                    durationMs, expiresAtEpochMs, new Fields());
        }

        Event(String eventId, String title, String detail, String severity,
              String category, DisplayMode displayMode, long durationMs,
              long expiresAtEpochMs, Fields f) {
            this.eventId = eventId;
            this.title = title;
            this.detail = detail;
            this.severity = severity;
            this.category = category;
            this.displayMode = displayMode;
            this.durationMs = cappedDurationMs(category, durationMs);
            this.expiresAtEpochMs = expiresAtEpochMs;
            kind = f.kind; state = f.state; source = f.source;
            ticker = f.ticker; revision = f.revision;
            countryCode = f.countryCode; targetArea = f.targetArea;
            tsunamiSummary = f.tsunamiSummary; issuer = f.issuer;
            message = f.message; area = f.area;
            companionKind = f.companionKind;
            companionState = f.companionState;
            companionTitle = f.companionTitle;
            companionDetail = f.companionDetail;
            companionSource = f.companionSource;
            rainState = f.rainState; rainLevel = f.rainLevel;
            stopText = f.stopText; magnitude = f.magnitude;
            previousMagnitude = f.previousMagnitude; depthKm = f.depthKm;
            seismicMmi = f.seismicMmi;
            populationSummary = f.populationSummary;
            nearbySummary = f.nearbySummary;
            feltSummary = f.feltSummary;
            rainRateMmH = f.rainRateMmH; rainAmountMm = f.rainAmountMm;
            rainForecastRateMmH = f.rainForecastRateMmH;
            issuedAtEpochMs = f.issuedAtEpochMs;
            eventTimeEpochMs = f.eventTimeEpochMs;
            rainArrivalMinutes = f.rainArrivalMinutes;
            rainEndMinutes = f.rainEndMinutes;
            rainDurationMinutes = f.rainDurationMinutes;
            demo = f.demo; replay = f.replay; fromPhone = f.fromPhone;
            rainTitle = f.rainTitle; rainDurationText = f.rainDurationText;
            rainExpiresEpochMs = f.rainExpiresEpochMs;
            rainLiquid = f.rainLiquid;
            rainAlarm = f.rainAlarm;
            rainAlarmRainNow = f.rainAlarmRainNow;
            rainAlarmPartial = f.rainAlarmPartial;
            rainAlarmDistanceKm = f.rainAlarmDistanceKm;
            rainAlarmSpeedKmh = f.rainAlarmSpeedKmh;
            rainAlarmPeakRateMmH = f.rainAlarmPeakRateMmH;
            rainAlarmIntensityScore = f.rainAlarmIntensityScore;
            rainAlarmAreaScore = f.rainAlarmAreaScore;
            rainAlarmEtaMinutes = f.rainAlarmEtaMinutes;
            rainAlarmDirection = f.rainAlarmDirection;
            rainAlarmMotionDirection = f.rainAlarmMotionDirection;
            rainAlarmFrameAtEpochMs = f.rainAlarmFrameAtEpochMs;
            civilExpiresEpochMs = f.civilExpiresEpochMs;
            stormMode = f.stormMode; stormTitle = f.stormTitle;
            stormStateUf = f.stormStateUf; stormStation = f.stormStation;
            stormModels = f.stormModels;
            stormSeverePotential = f.stormSeverePotential;
            stormPlace = f.stormPlace; stormMovement = f.stormMovement;
            stormRadarSource = f.stormRadarSource;
            stormPeakDbz = f.stormPeakDbz;
            originLatitude = f.originLatitude;
            originLongitude = f.originLongitude;
            stormPreviousAtEpochMs = f.stormPreviousAtEpochMs;
            stormStartEpochMs = f.stormStartEpochMs;
            stormEndEpochMs = f.stormEndEpochMs;
            stormCount = f.stormCount;
            stormLightning = f.stormLightning;
            stormHailSignal = f.stormHailSignal;
            stormRadarPresent = f.stormRadarPresent;
            mapJson = f.mapJson; provider = f.provider;
            catalog = f.catalog; officialEventId = f.officialEventId;
            aliases = f.aliases;
            companionOriginLatitude = f.companionOriginLatitude;
            companionOriginLongitude = f.companionOriginLongitude;
            companionMagnitude = f.companionMagnitude;
            companionDepthKm = f.companionDepthKm;
            companionMapJson = f.companionMapJson;
            companionProvider = f.companionProvider;
            companionCatalog = f.companionCatalog;
            companionOfficialEventId = f.companionOfficialEventId;
            companionAliases = f.companionAliases;
            frameMeta = f.frameMeta;
            frameExpected = f.frameExpected;
            municipalities = f.municipalities;
            safetyInstructions = f.safetyInstructions;
            market = f.market;
            weatherTemperature = f.weatherTemperature;
            weatherCondition = f.weatherCondition;
            weatherHumidity = f.weatherHumidity;
            weatherWind = f.weatherWind;
            weatherTiming = f.weatherTiming;
            weatherTemperatureValue = f.weatherTemperatureValue;
            weatherFeelsValue = f.weatherFeelsValue;
            weatherHumidityValue = f.weatherHumidityValue;
            weatherWindValue = f.weatherWindValue;
            weatherGustValue = f.weatherGustValue;
            weatherWindDirection = f.weatherWindDirection;
            weatherConditionKey = f.weatherConditionKey;
            weatherExpiresEpochMs = f.weatherExpiresEpochMs;
            weatherGeneratedAtEpochMs = f.weatherGeneratedAtEpochMs;
            weatherReferenceAtEpochMs = f.weatherReferenceAtEpochMs;
            weatherStormForecast = f.weatherStormForecast;
            weatherBriefing = f.weatherBriefing;
            weatherOutlook = f.weatherOutlook;
            weatherTrend = f.weatherTrend;
            rainAtEpochMs = f.rainAtEpochMs;
            civilSender = f.civilSender;
            rainBriefing = f.rainBriefing;
            alertId = f.alertId;
            originTimeEpochMs = f.originTimeEpochMs;
            companionId = f.companionId;
            companionIssuedAtEpochMs = f.companionIssuedAtEpochMs;
            companionEventTimeEpochMs = f.companionEventTimeEpochMs;
            companionOriginTimeEpochMs = f.companionOriginTimeEpochMs;
            companionCountryCode = f.companionCountryCode;
            companionTargetArea = f.companionTargetArea;
            companionTsunamiSummary = f.companionTsunamiSummary;
            companionRevision = f.companionRevision;
            companionPreviousMagnitude = f.companionPreviousMagnitude;
            companionPopulationSummary = f.companionPopulationSummary;
            companionNearbySummary = f.companionNearbySummary;
            companionFeltSummary = f.companionFeltSummary;
            summaryDay = f.summaryDay;
            summaryComplete = f.summaryComplete;
            summaryAlertsJson = f.summaryAlertsJson;
            summaryTotalsJson = f.summaryTotalsJson; forecastJson = f.forecastJson; cgeJson = f.cgeJson;
            infoKind = f.infoKind;
            infoTitle = f.infoTitle;
            infoDetail = f.infoDetail;
            validUntilEpochMs = f.validUntilEpochMs;
        }

        /** Sacola dos campos opcionais, só para o construtor não explodir. */
        static final class Fields {
            String kind = "", state = "", source = "", ticker = "";
            String revision = "", countryCode = "", targetArea = "";
            String tsunamiSummary = "", issuer = "", message = "", area = "";
            String companionKind = "", companionState = "";
            String companionTitle = "", companionDetail = "";
            String companionSource = "", rainState = "", rainLevel = "";
            String stopText = "";
            double magnitude = Double.NaN, previousMagnitude = Double.NaN;
            double depthKm = Double.NaN, rainRateMmH = Double.NaN;
            double seismicMmi = Double.NaN;
            String populationSummary = "", nearbySummary = "";
            String feltSummary = "";
            double rainAmountMm = Double.NaN;
            double rainForecastRateMmH = Double.NaN;
            long issuedAtEpochMs, eventTimeEpochMs;
            int rainArrivalMinutes = -1, rainEndMinutes = -1;
            int rainDurationMinutes = -1;
            boolean demo, replay, fromPhone;
            String rainTitle = "", rainDurationText = "";
            long rainExpiresEpochMs, civilExpiresEpochMs;
            boolean rainLiquid;
            boolean rainAlarm, rainAlarmRainNow, rainAlarmPartial;
            double rainAlarmDistanceKm = Double.NaN;
            double rainAlarmSpeedKmh = Double.NaN;
            double rainAlarmPeakRateMmH = Double.NaN;
            int rainAlarmIntensityScore = -1;
            int rainAlarmAreaScore = -1;
            int rainAlarmEtaMinutes = -1;
            String rainAlarmDirection = "";
            String rainAlarmMotionDirection = "";
            long rainAlarmFrameAtEpochMs;
            String stormMode = "", stormTitle = "", stormStateUf = "";
            String stormStation = "", stormModels = "";
            String stormSeverePotential = "", stormPlace = "";
            String stormMovement = "", stormRadarSource = "";
            double stormPeakDbz = Double.NaN;
            double originLatitude = Double.NaN;
            double originLongitude = Double.NaN;
            long stormPreviousAtEpochMs, stormStartEpochMs, stormEndEpochMs;
            int stormCount = -1;
            boolean stormLightning, stormHailSignal, stormRadarPresent;
            String mapJson = "", provider = "", catalog = "";
            String officialEventId = "";
            List<String> aliases = Collections.emptyList();
            double companionOriginLatitude = Double.NaN;
            double companionOriginLongitude = Double.NaN;
            double companionMagnitude = Double.NaN;
            double companionDepthKm = Double.NaN;
            String companionMapJson = "", companionProvider = "";
            String companionCatalog = "", companionOfficialEventId = "";
            List<String> companionAliases = Collections.emptyList();
            FrameMeta frameMeta = FrameMeta.ABSENT;
            boolean frameExpected;
            List<String> municipalities = Collections.emptyList();
            String safetyInstructions = "";
            Market market = Market.ABSENT;
            String weatherTemperature = "", weatherCondition = "";
            String weatherHumidity = "", weatherWind = "";
            String weatherTiming = "", weatherTemperatureValue = "";
            String weatherFeelsValue = "", weatherHumidityValue = "";
            String weatherWindValue = "", weatherGustValue = "";
            String weatherWindDirection = "", weatherConditionKey = "";
            long weatherExpiresEpochMs, weatherGeneratedAtEpochMs;
            long weatherReferenceAtEpochMs;
            boolean weatherStormForecast;
            String weatherBriefing = "", weatherOutlook = "";
            String weatherTrend = "", civilSender = "";
            long rainAtEpochMs;
            String rainBriefing = "", alertId = "", companionId = "";
            long originTimeEpochMs, companionIssuedAtEpochMs;
            long companionEventTimeEpochMs, companionOriginTimeEpochMs;
            String companionCountryCode = "", companionTargetArea = "";
            String companionTsunamiSummary = "", companionRevision = "";
            double companionPreviousMagnitude = Double.NaN;
            String companionPopulationSummary = "";
            String companionNearbySummary = "", companionFeltSummary = "";
            String summaryDay = "", summaryAlertsJson = "";
            String summaryTotalsJson = ""; String forecastJson = ""; String cgeJson = "";
            boolean summaryComplete;
            String infoKind = "", infoTitle = "", infoDetail = "";
            long validUntilEpochMs;
        }

        boolean squeezes() {
            return displayMode == DisplayMode.L;
        }

        /**
         * Quanto tempo o painel fica em tela: o durationMs
         * inteiro que o Argos mandou (tempo de presença do
         * overlay, slot + tail), ancorado na exibição
         * confirmada por quem agenda o auto-exit
         * (MainActivity, no frame do ACK_SHOWING).
         * expiresAtEpochMs é validade separada, com folga do
         * remetente: não desconta latência de chegada/fila
         * deste tempo — era isso que fazia um M6 de 45 s
         * parecer ~10 s na foto do L. Quem barra evento já
         * vencido antes de exibir é {@link #expired(long)}.
         */
        long visibleMs() {
            return durationMs;
        }

        boolean expired(long nowEpochMs) {
            return expiresAtEpochMs > 0 && expiresAtEpochMs <= nowEpochMs;
        }

        /**
         * Contexto sísmico real (mesma regra do SeismicContext do
         * core): texto presente que não é "em consulta" nem
         * termina em "indisponível(is)".
         */
        static boolean realContext(String summary) {
            return summary != null && !summary.isEmpty()
                    && !summary.endsWith("indisponível")
                    && !summary.endsWith("indisponíveis")
                    && !summary.endsWith("em consulta");
        }

        /** Um campo de contexto melhorou sem rebaixar o atual? */
        private static boolean contextImproved(String current,
                                               String incoming) {
            if (incoming == null || incoming.isEmpty()
                    || incoming.equals(current)) {
                return false;
            }
            // Real sempre vence; pendente/indisponível só entra
            // onde ainda não há real (nunca rebaixa o real).
            return realContext(incoming) || !realContext(current);
        }

        /**
         * SHOW do mesmo eventId que é SÓ contexto melhor:
         * mesma categoria/título/detalhe/severidade/estado/
         * magnitude/magnitude anterior/revisão e pelo menos um
         * resumo (população/cidades/percepção, principal ou
         * companion) melhorado. Qualquer outra diferença —
         * revisão de magnitude incluída — é aviso novo e
         * enfileira como sempre. Ticker/duração/validade podem
         * diferir: o relógio em tela não reinicia.
         */
        boolean isContextOnlyUpdateOf(Event current) {
            if (current == null
                    || !eventId.equals(current.eventId)
                    || !category.equals(current.category)
                    || !title.equals(current.title)
                    || !detail.equals(current.detail)
                    || !severity.equals(current.severity)
                    || !kind.equals(current.kind)
                    || !state.equals(current.state)
                    || !revision.equals(current.revision)
                    || Double.compare(magnitude,
                            current.magnitude) != 0
                    || Double.compare(previousMagnitude,
                            current.previousMagnitude) != 0
                    || Double.compare(companionMagnitude,
                            current.companionMagnitude) != 0) {
                return false;
            }
            return contextImproved(current.populationSummary,
                            populationSummary)
                    || contextImproved(current.nearbySummary,
                            nearbySummary)
                    || contextImproved(current.feltSummary,
                            feltSummary)
                    || contextImproved(
                            current.companionPopulationSummary,
                            companionPopulationSummary)
                    || contextImproved(
                            current.companionNearbySummary,
                            companionNearbySummary)
                    || contextImproved(
                            current.companionFeltSummary,
                            companionFeltSummary);
        }

        /**
         * Este evento com o contexto do update aplicado campo a
         * campo (real vence, nunca rebaixa) e todo o resto —
         * duração, validade, identidade — intacto: a lateral
         * atualiza no lugar, sem reentrada/som/relógio novo.
         */
        Event mergedContext(Event update) {
            Fields f = new Fields();
            // Campos de Fields e Event têm os mesmos nomes:
            // copia por reflexão para campo novo do protocolo
            // não ficar para trás neste merge.
            try {
                for (java.lang.reflect.Field field
                        : Fields.class.getDeclaredFields()) {
                    java.lang.reflect.Field source =
                            Event.class.getDeclaredField(
                                    field.getName());
                    field.setAccessible(true);
                    source.setAccessible(true);
                    field.set(f, source.get(this));
                }
            } catch (ReflectiveOperationException failure) {
                return this;
            }
            f.populationSummary = betterContext(
                    populationSummary, update.populationSummary);
            f.nearbySummary = betterContext(
                    nearbySummary, update.nearbySummary);
            f.feltSummary = betterContext(
                    feltSummary, update.feltSummary);
            f.companionPopulationSummary = betterContext(
                    companionPopulationSummary,
                    update.companionPopulationSummary);
            f.companionNearbySummary = betterContext(
                    companionNearbySummary,
                    update.companionNearbySummary);
            f.companionFeltSummary = betterContext(
                    companionFeltSummary,
                    update.companionFeltSummary);
            return new Event(eventId, title, detail, severity,
                    category, displayMode, durationMs,
                    expiresAtEpochMs, f);
        }

        private static String betterContext(String current,
                                            String incoming) {
            return contextImproved(current, incoming)
                    ? incoming : current;
        }

        /**
         * Duplicata EXATA: todos os campos do protocolo iguais
         * (inclusive frameMeta/market e listas). É a única
         * dedup da fila serial do host: reenvio idêntico não
         * entra duas vezes, mas mesmo eventId com qualquer
         * campo diferente é atualização e enfileira — nenhum
         * aviso se perde por dedup otimista. Reflexão sobre os
         * próprios campos para campo novo do protocolo entrar
         * na comparação sozinho, sem lista manual para esquecer.
         */
        boolean exactDuplicateOf(Event other) {
            return other != null && sameFields(this, other);
        }

        private static boolean sameFields(Object a, Object b) {
            if (a == b) return true;
            if (a == null || b == null
                    || a.getClass() != b.getClass()) {
                return false;
            }
            if (a instanceof List) {
                List<?> left = (List<?>) a;
                List<?> right = (List<?>) b;
                if (left.size() != right.size()) return false;
                for (int i = 0; i < left.size(); i++) {
                    if (!sameFields(left.get(i), right.get(i))) {
                        return false;
                    }
                }
                return true;
            }
            Class<?> type = a.getClass();
            if (type == String.class || type == Double.class
                    || type == Long.class || type == Integer.class
                    || type == Boolean.class
                    || type == DisplayMode.class) {
                // Double.equals: NaN == NaN (ausência igual a
                // ausência), como o parse produz nos dois lados.
                return a.equals(b);
            }
            try {
                for (java.lang.reflect.Field field
                        : type.getDeclaredFields()) {
                    if (java.lang.reflect.Modifier.isStatic(
                            field.getModifiers())) {
                        continue;
                    }
                    field.setAccessible(true);
                    if (!sameFields(field.get(a), field.get(b))) {
                        return false;
                    }
                }
            } catch (IllegalAccessException inaccessible) {
                // Na dúvida, NÃO é duplicata: enfileira e mostra.
                // Perder aviso por dedup é o erro proibido.
                return false;
            }
            return true;
        }
    }

    /**
     * Valida o Bundle (já convertido para mapa) de um SHOW_EVENT.
     * Devolve null se faltar o essencial (eventId ou title); o chamador
     * responde ACK_DONE error. Texto é aparado e limitado para um evento
     * malformado não estourar o desenho da tarja.
     */
    static Event parseEvent(Map<String, Object> fields) {
        if (fields == null) return null;
        String eventId = text(fields.get("eventId"), 128);
        String title = text(fields.get("title"), 240);
        if (eventId.isEmpty() || title.isEmpty()) return null;
        long duration = number(fields.get("durationMs"), DEFAULT_DURATION_MS);
        duration = Math.max(MIN_DURATION_MS, Math.min(MAX_DURATION_MS, duration));
        Event.Fields f = new Event.Fields();
        f.kind = text(fields.get("kind"), 32);
        f.state = text(fields.get("state"), 32);
        f.source = text(fields.get("source"), 160);
        f.ticker = text(fields.get("ticker"), 600);
        f.revision = text(fields.get("revision"), 160);
        f.countryCode = text(fields.get("countryCode"), 8);
        f.targetArea = text(fields.get("targetArea"), 240);
        f.tsunamiSummary = text(fields.get("tsunamiSummary"), 600);
        f.issuer = text(fields.get("issuer"), 160);
        // A mensagem civil rola na tarja quando passa de 2 linhas; o
        // teto é generoso para não cortar o telefone de emergência.
        f.message = text(fields.get("message"), 1200);
        // Teto da fonte civil (DefesaCivilBr: area <= 350);
        // 240 cortava área real na tarja do L.
        f.area = text(fields.get("area"), 350);
        f.companionKind = text(fields.get("companionKind"), 32);
        f.companionState = text(fields.get("companionState"), 32);
        f.companionTitle = text(fields.get("companionTitle"), 240);
        f.companionDetail = text(fields.get("companionDetail"), 600);
        f.companionSource = text(fields.get("companionSource"), 160);
        f.rainState = text(fields.get("rainState"), 32);
        f.rainLevel = text(fields.get("rainLevel"), 32);
        f.stopText = text(fields.get("stopText"), 160);
        f.magnitude = decimal(fields.get("magnitude"), -2.0, 12.0);
        f.previousMagnitude = decimal(fields.get("previousMagnitude"), -2.0, 12.0);
        f.depthKm = decimal(fields.get("depthKm"), -10.0, 800.0);
        // Intensidade estimada opcional: fora de 0..12 ou
        // não-número vira NaN (ausência), nunca um MMI inventado.
        f.seismicMmi = decimal(fields.get("seismicMmi"), 0.0, 12.0);
        // Resumos reais opcionais: mesmo teto do remetente
        // (320), controle fora; ausente continua "".
        f.populationSummary = summaryText(
                fields.get("populationSummary"));
        f.nearbySummary = summaryText(fields.get("nearbySummary"));
        f.feltSummary = summaryText(fields.get("feltSummary"));
        f.rainRateMmH = decimal(fields.get("rainRateMmH"), 0.0, 1000.0);
        f.rainAmountMm = decimal(fields.get("rainAmountMm"), 0.0, 2000.0);
        f.rainForecastRateMmH = decimal(fields.get("rainForecastRateMmH"), 0.0, 1000.0);
        f.issuedAtEpochMs = epoch(fields.get("issuedAtEpochMs"));
        f.eventTimeEpochMs = epoch(fields.get("eventTimeEpochMs"));
        f.rainArrivalMinutes = minutes(fields.get("rainArrivalMinutes"));
        f.rainEndMinutes = minutes(fields.get("rainEndMinutes"));
        f.rainDurationMinutes = minutes(fields.get("rainDurationMinutes"));
        f.rainTitle = text(fields.get("rainTitle"), 160);
        f.rainDurationText = text(fields.get("rainDurationText"), 160);
        f.rainExpiresEpochMs = epoch(fields.get("rainExpiresEpochMs"));
        f.rainLiquid = flag(fields.get("rainLiquid"));
        // Alarme da Liberdade: mesmos tetos do remetente
        // (distância 0..60 km, velocidade 0..120 km/h, pico
        // 0..1000 mm/h, direções 24); escores/ETA fora da
        // faixa viram ausência no adapter (tudo-ou-nada).
        f.rainAlarm = flag(fields.get("rainAlarm"));
        f.rainAlarmRainNow = flag(fields.get("rainAlarmRainNow"));
        f.rainAlarmPartial = flag(fields.get("rainAlarmPartial"));
        f.rainAlarmDistanceKm =
                decimal(fields.get("rainAlarmDistanceKm"), 0.0, 60.0);
        f.rainAlarmSpeedKmh =
                decimal(fields.get("rainAlarmSpeedKmh"), 0.0, 120.0);
        f.rainAlarmPeakRateMmH =
                decimal(fields.get("rainAlarmPeakRateMmH"), 0.0, 1000.0);
        f.rainAlarmIntensityScore =
                count(fields.get("rainAlarmIntensityScore"));
        f.rainAlarmAreaScore =
                count(fields.get("rainAlarmAreaScore"));
        f.rainAlarmEtaMinutes =
                minutes(fields.get("rainAlarmEtaMinutes"));
        f.rainAlarmDirection =
                text(fields.get("rainAlarmDirection"), 24);
        f.rainAlarmMotionDirection =
                text(fields.get("rainAlarmMotionDirection"), 24);
        f.rainAlarmFrameAtEpochMs =
                epoch(fields.get("rainAlarmFrameAtEpochMs"));
        f.civilExpiresEpochMs = epoch(fields.get("civilExpiresEpochMs"));
        f.stormMode = text(fields.get("stormMode"), 32);
        f.stormTitle = text(fields.get("stormTitle"), 160);
        f.stormStateUf = text(fields.get("stormStateUf"), 8);
        f.stormStation = text(fields.get("stormStation"), 160);
        f.stormModels = text(fields.get("stormModels"), 160);
        f.stormSeverePotential = text(fields.get("stormSeverePotential"), 240);
        f.stormPlace = text(fields.get("stormPlace"), 160);
        f.stormMovement = text(fields.get("stormMovement"), 240);
        f.stormRadarSource = text(fields.get("stormRadarSource"), 160);
        f.stormPeakDbz = decimal(fields.get("stormPeakDbz"), 0.0, 100.0);
        double lat = decimal(fields.get("originLatitude"), -90.0, 90.0);
        double lon = decimal(fields.get("originLongitude"), -180.0, 180.0);
        if (Double.isFinite(lat) && Double.isFinite(lon)) {
            f.originLatitude = lat;
            f.originLongitude = lon;
        }
        f.stormPreviousAtEpochMs = epoch(fields.get("stormPreviousAtEpochMs"));
        f.stormStartEpochMs = epoch(fields.get("stormStartEpochMs"));
        f.stormEndEpochMs = epoch(fields.get("stormEndEpochMs"));
        f.stormCount = count(fields.get("stormCount"));
        f.stormLightning = flag(fields.get("stormLightning"));
        f.stormHailSignal = flag(fields.get("stormHailSignal"));
        f.stormRadarPresent = flag(fields.get("stormRadarPresent"));
        f.mapJson = mapJson(fields.get("mapJson"));
        f.provider = identity(fields.get("provider"));
        f.catalog = identity(fields.get("catalog"));
        f.officialEventId = identity(fields.get("officialEventId"));
        f.aliases = aliases(fields.get("aliases"));
        double companionLat = decimal(
                fields.get("companionOriginLatitude"), -90.0, 90.0);
        double companionLon = decimal(
                fields.get("companionOriginLongitude"), -180.0, 180.0);
        if (Double.isFinite(companionLat)
                && Double.isFinite(companionLon)) {
            f.companionOriginLatitude = companionLat;
            f.companionOriginLongitude = companionLon;
        }
        f.companionMagnitude = decimal(
                fields.get("companionMagnitude"), -2.0, 12.0);
        f.companionDepthKm = decimal(
                fields.get("companionDepthKm"), -10.0, 800.0);
        f.companionMapJson = mapJson(fields.get("companionMapJson"));
        f.companionProvider = identity(fields.get("companionProvider"));
        f.companionCatalog = identity(fields.get("companionCatalog"));
        f.companionOfficialEventId = identity(
                fields.get("companionOfficialEventId"));
        f.companionAliases = aliases(fields.get("companionAliases"));
        f.frameMeta = FrameMeta.parse(fields);
        f.frameExpected = flag(fields.get("frameExpected"));
        f.municipalities = municipalities(fields.get("municipalities"));
        f.safetyInstructions = text(fields.get("safetyInstructions"), 600);
        f.market = Market.parse(fields);
        // Temperatura: mesmos tetos do remetente
        // (MosaicoEventDetails.sanitized): textos do Summary 80,
        // valores curtos 24, conditionKey token de letras,
        // epochs plausíveis. Fora do teto apara como o
        // remetente; token/epoch lixo vira ausência.
        f.weatherTemperature = text(fields.get("weatherTemperature"), 80);
        f.weatherCondition = text(fields.get("weatherCondition"), 80);
        f.weatherHumidity = text(fields.get("weatherHumidity"), 80);
        f.weatherWind = text(fields.get("weatherWind"), 80);
        f.weatherTiming = text(fields.get("weatherTiming"), 80);
        f.weatherTemperatureValue =
                text(fields.get("weatherTemperatureValue"), 24);
        f.weatherFeelsValue = text(fields.get("weatherFeelsValue"), 24);
        f.weatherHumidityValue =
                text(fields.get("weatherHumidityValue"), 24);
        f.weatherWindValue = text(fields.get("weatherWindValue"), 24);
        f.weatherGustValue = text(fields.get("weatherGustValue"), 24);
        f.weatherWindDirection =
                text(fields.get("weatherWindDirection"), 24);
        f.weatherConditionKey =
                weatherConditionKey(fields.get("weatherConditionKey"));
        f.weatherExpiresEpochMs = epoch(fields.get("weatherExpiresEpochMs"));
        f.weatherGeneratedAtEpochMs =
                epoch(fields.get("weatherGeneratedAtEpochMs"));
        f.weatherReferenceAtEpochMs =
                epoch(fields.get("weatherReferenceAtEpochMs"));
        f.weatherStormForecast = flag(fields.get("weatherStormForecast"));
        // Tetos do remetente (800/800/160): 600 cortava
        // briefing/outlook reais do ticker de temperatura.
        f.weatherBriefing = text(fields.get("weatherBriefing"), 800);
        f.weatherOutlook = text(fields.get("weatherOutlook"), 800);
        f.weatherTrend = text(fields.get("weatherTrend"), 200);
        f.rainAtEpochMs = epoch(fields.get("rainAtEpochMs"));
        f.civilSender = text(fields.get("civilSender"), 80);
        f.rainBriefing = text(fields.get("rainBriefing"), 800);
        f.alertId = text(fields.get("alertId"), 128);
        f.originTimeEpochMs = epoch(fields.get("originTimeEpochMs"));
        f.companionId = text(fields.get("companionId"), 128);
        f.companionIssuedAtEpochMs =
                epoch(fields.get("companionIssuedAtEpochMs"));
        f.companionEventTimeEpochMs =
                epoch(fields.get("companionEventTimeEpochMs"));
        f.companionOriginTimeEpochMs =
                epoch(fields.get("companionOriginTimeEpochMs"));
        f.companionCountryCode =
                text(fields.get("companionCountryCode"), 8);
        f.companionTargetArea =
                text(fields.get("companionTargetArea"), 240);
        f.companionTsunamiSummary =
                text(fields.get("companionTsunamiSummary"), 600);
        f.companionRevision = text(fields.get("companionRevision"), 160);
        f.companionPreviousMagnitude = decimal(
                fields.get("companionPreviousMagnitude"), -2.0, 12.0);
        f.companionPopulationSummary =
                summaryText(fields.get("companionPopulationSummary"));
        f.companionNearbySummary =
                summaryText(fields.get("companionNearbySummary"));
        f.companionFeltSummary =
                summaryText(fields.get("companionFeltSummary"));
        // Conjunto Curilas: mesmos tetos do remetente
        // (MosaicoEventDetails.sanitized). summaryDay só ISO
        // yyyy-MM-dd (o dia do resumo; outro formato é
        // ausência, a tarja do core formata dele). JSON só no
        // formato/teto — estrutura quem valida é o adapter.
        // infoKind aceita underscore (daily_weather/
        // market_pending): o token() do remetente hoje apaga
        // esses dois (só letras), então a categoria do evento
        // continua sendo a fonte confiável do kind no host.
        f.summaryDay = summaryDay(fields.get("summaryDay"));
        f.summaryComplete = flag(fields.get("summaryComplete"));
        f.summaryAlertsJson = summaryJson(
                fields.get("summaryAlertsJson"), 24_000, '[', ']');
        f.summaryTotalsJson = summaryJson(
                fields.get("summaryTotalsJson"), 2_000, '{', '}'); f.forecastJson = summaryJson(fields.get("forecastJson"), 4000, '{', '}');
        f.cgeJson = summaryJson(fields.get("cgeJson"), 16_000, '{', '}'); f.infoKind = infoKind(fields.get("infoKind"));
        f.infoTitle = text(fields.get("infoTitle"), 240);
        f.infoDetail = text(fields.get("infoDetail"), 1200);
        f.validUntilEpochMs = epoch(fields.get("validUntilEpochMs"));
        f.demo = flag(fields.get("demo"));
        f.replay = flag(fields.get("replay"));
        f.fromPhone = flag(fields.get("fromPhone"));
        return new Event(
                eventId,
                title,
                text(fields.get("detail"), 600),
                text(fields.get("severity"), 64),
                text(fields.get("category"), 64),
                DisplayMode.parse(text(fields.get("displayMode"), 16)),
                duration,
                number(fields.get("expiresAtEpochMs"), 0L),
                f);
    }

    /** Dia do resumo ISO (yyyy-MM-dd); fora disso, ausência. */
    private static String summaryDay(Object value) {
        if (!(value instanceof String)) return "";
        String trimmed = ((String) value).trim();
        return trimmed.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")
                ? trimmed : "";
    }

    /**
     * JSON do resumo dentro do teto e com os delimitadores
     * certos; fora disso, ausência inteira (mesmo saneamento do
     * remetente). Não parseia aqui: estrutura é do adapter.
     */
    private static String summaryJson(Object value, int max,
                                      char open, char close) {
        if (!(value instanceof String)) return "";
        String trimmed = ((String) value).trim();
        return trimmed.length() <= max && trimmed.length() >= 2
                && trimmed.charAt(0) == open
                && trimmed.charAt(trimmed.length() - 1) == close
                ? trimmed : "";
    }

    /** Kind da info genérica: token com underscore permitido. */
    private static String infoKind(Object value) {
        if (!(value instanceof String)) return "";
        String trimmed = ((String) value).trim()
                .toLowerCase(Locale.ROOT);
        return trimmed.matches("[a-z][a-z0-9_]{0,31}")
                ? trimmed : "";
    }

    /**
     * mapJson do tsunami: objeto JSON dentro do teto do AlertCodec do
     * core (16000). Não parseia aqui (quem desenha parseia e degrada
     * para parcial); só barra tamanho absurdo e o que nem objeto é —
     * mesmo saneamento do remetente (MosaicoEventDetails).
     */
    private static String mapJson(Object value) {
        if (!(value instanceof String)) return "";
        String trimmed = ((String) value).trim();
        return trimmed.length() <= 16_000 && trimmed.startsWith("{")
                && trimmed.endsWith("}") ? trimmed : "";
    }

    /**
     * Chave da condição do modelo (Clear/Rain/...): token de
     * letras do remetente ([A-Za-z]{1,32}); fora disso, ausência
     * — o ícone da tarja cai no genérico, nunca num inventado.
     */
    private static String weatherConditionKey(Object value) {
        if (!(value instanceof String)) return "";
        String trimmed = ((String) value).trim();
        return trimmed.matches("[A-Za-z]{1,32}") ? trimmed : "";
    }

    /** Token de identidade: curto, sem espaço nem controle. */
    private static String identity(Object value) {
        if (!(value instanceof String)) return "";
        String trimmed = ((String) value).trim();
        return trimmed.matches("[A-Za-z0-9][A-Za-z0-9._-]{0,63}")
                ? trimmed : "";
    }

    /**
     * Aliases PROVIDER:id, no máximo 12 (teto do AlertCodec), cada um
     * token curto; inválido cai fora sem derrubar os demais. O Bundle
     * traz ArrayList<String>; String[] também é aceito.
     */
    private static List<String> aliases(Object value) {
        List<String> out = new ArrayList<>();
        Iterable<?> items = null;
        if (value instanceof List) {
            items = (List<?>) value;
        } else if (value instanceof String[]) {
            items = java.util.Arrays.asList((String[]) value);
        }
        if (items == null) return Collections.emptyList();
        for (Object item : items) {
            if (out.size() >= 12) break;
            if (!(item instanceof String)) continue;
            String trimmed = ((String) item).trim();
            if (trimmed.matches("[A-Za-z0-9][A-Za-z0-9:._-]{0,199}")) {
                out.add(trimmed);
            }
        }
        return Collections.unmodifiableList(out);
    }

    /**
     * Municípios afetados (lista completa, para a coluna do L):
     * ArrayList<String> no Bundle, String[] também aceito, como
     * aliases. No máximo 40 nomes, cada um curto e só com letras
     * (acentos incluídos), espaço, hífen, apóstrofo, barra e
     * ponto — nome com controle/dígito/símbolo cai fora sem
     * derrubar os demais; duplicado não repete.
     */
    private static List<String> municipalities(Object value) {
        List<String> out = new ArrayList<>();
        Iterable<?> items = null;
        if (value instanceof List) {
            items = (List<?>) value;
        } else if (value instanceof String[]) {
            items = java.util.Arrays.asList((String[]) value);
        }
        if (items == null) return Collections.emptyList();
        for (Object item : items) {
            if (out.size() >= 40) break;
            if (!(item instanceof String)) continue;
            String name = ((String) item).trim()
                    .replaceAll("\\s+", " ");
            if (name.length() >= 2 && name.length() <= 80
                    && name.matches("[\\p{L}][\\p{L} .'/\\-]{1,79}")
                    && !out.contains(name)) {
                out.add(name);
            }
        }
        return Collections.unmodifiableList(out);
    }

    /** Decimal opcional saneado: fora da faixa ou não-número vira NaN. */
    private static double decimal(Object value, double min, double max) {
        if (!(value instanceof Number)) return Double.NaN;
        double parsed = ((Number) value).doubleValue();
        return Double.isFinite(parsed) && parsed >= min && parsed <= max
                ? parsed : Double.NaN;
    }

    /** Epoch ms opcional: negativo/absurdo vira 0 (ausente). */
    private static long epoch(Object value) {
        long parsed = number(value, 0L);
        return parsed > 0L && parsed < 4_102_444_800_000L ? parsed : 0L;
    }

    /** Minutos opcionais da chuva: -1 = desconhecido, nunca zero inventado. */
    private static int minutes(Object value) {
        if (!(value instanceof Number)) return -1;
        long parsed = ((Number) value).longValue();
        return parsed >= 0 && parsed <= 10_080 ? (int) parsed : -1;
    }

    /** Contagem opcional (detecções): -1 = desconhecida. */
    private static int count(Object value) {
        if (!(value instanceof Number)) return -1;
        long parsed = ((Number) value).longValue();
        return parsed >= 0 && parsed <= 100_000 ? (int) parsed : -1;
    }

    private static boolean flag(Object value) {
        return value instanceof Boolean && (Boolean) value;
    }

    /**
     * Autenticação de cada mensagem: o UID chamador tem de pertencer ao
     * pacote do Argos TV E o fingerprint do certificado dele tem de
     * conferir com o fixado. Pacote sozinho não basta (outro app pode
     * reusar o nome se o Argos não estiver instalado); fingerprint
     * sozinho também não.
     */
    static boolean isAuthorized(String[] callerPackages, String callerCertSha256) {
        if (callerPackages == null) return false;
        boolean packageMatches = false;
        for (String candidate : callerPackages) {
            if (ARGOS_PACKAGE.equals(candidate)) {
                packageMatches = true;
                break;
            }
        }
        if (!packageMatches) return false;
        return ARGOS_CERT_SHA256.equals(normalizeFingerprint(callerCertSha256));
    }

    /** Aceita hex com/sem ':' e qualquer caixa; devolve minúsculo sem ':'. */
    static String normalizeFingerprint(String raw) {
        if (raw == null) return "";
        return raw.replace(":", "").replace(" ", "")
                .toLowerCase(Locale.ROOT);
    }

    private static String text(Object value, int maxLength) {
        if (!(value instanceof String)) return "";
        String trimmed = ((String) value).trim();
        return trimmed.length() <= maxLength
                ? trimmed : trimmed.substring(0, maxLength);
    }

    /**
     * Resumo sísmico real da fonte: teto de 320 (o mesmo do
     * remetente, então nada real é cortado aqui), caracteres
     * de controle fora e espaços colapsados — o texto chega
     * inteiro à tarja pronta e à lateral, sem resumo do resumo.
     */
    private static String summaryText(Object value) {
        if (!(value instanceof String)) return "";
        String raw = (String) value;
        StringBuilder clean = new StringBuilder(raw.length());
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            clean.append(Character.isISOControl(c) ? ' ' : c);
        }
        String trimmed = clean.toString()
                .replaceAll("\\s+", " ").trim();
        return trimmed.length() <= 320
                ? trimmed : trimmed.substring(0, 320).trim();
    }

    private static long number(Object value, long fallback) {
        return value instanceof Number ? ((Number) value).longValue() : fallback;
    }

    private ArgosProtocol() {
    }
}
