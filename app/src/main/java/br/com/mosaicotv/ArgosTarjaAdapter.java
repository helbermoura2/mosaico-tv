package br.com.mosaicotv;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.util.Log;
import android.view.View;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Ponte Mosaico -> tarja oficial do android-core do Monitor-Global
 * (Fase 1), contra a API REAL do core (PR Monitor-Global #894,
 * documentada em fase1-core-api.md do estudo):
 *
 * <pre>
 * ArgosTarja.seismic(context, alert, demo, replay, durationMs, config)
 * ArgosTarja.regional(context, alert, demo, replay, durationMs, config)
 * ArgosTarja.summary(context, alerts, dayIso, replay, complete, ...)
 * ArgosTarja.entrance(context, Category, headline, status, contentView,
 *                     durationMs, replay, demo, config)
 *   -> ArgosTarja.Handle { view(), totalVirtualHeight(),
 *        startPresentation(uptimeMs, animated), setReveal(progress),
 *        setExiting(), stop(), animated(), entranceMs(),
 *        openingLeadMs(), mapSpace() }
 * Alert(id, kind, version, title, detail, state, issuedAt, eventTime,
 *       eligible) + campos públicos (magnitude, depth, source, ...)
 * ArgosBannerConfig.Builder / defaults()
 * </pre>
 *
 * Não há ArgosTarja.create(Model): aquela fachada era o contrato
 * pedido antes da frente do core entregar; a API acima é a que existe.
 *
 * Sem reflexão: quem chama o core é {@code ArgosTarjaBridge}, compilado
 * de um source set condicional (app/build.gradle):
 * <ul>
 *   <li>com o core presente (checkout pinado external/Monitor-Global):
 *       {@code app/src/argosCore/java} — bridge real, chamada direta
 *       tipada contra ArgosTarja/Alert/ArgosBannerConfig. API que
 *       mudar quebra a compilação na hora, não em runtime na TV.</li>
 *   <li>sem o core: {@code app/src/noArgosCore/java} — stub que
 *       devolve null; o painel desenha a reserva da Fase 0 e o bit
 *       CAPABILITY_OFFICIAL_TARJA não é anunciado.</li>
 * </ul>
 * Fase 3 (mapa oficial na coluna do L, sem ducking): nas rotas
 * sísmicas com dado real de mapa (lat/lon ou mapJson, do evento ou
 * do companion), o bridge pede ao core o mapSpace de
 * {@link #mapSpace} (sísmico no L: {@link #SEISMIC_MAP_SPACE},
 * quadro maior preenchendo a coluna; resto: {@link #MAP_SPACE})
 * + defaultMapHostFactory() + mapRightEdge {@link #MAP_RIGHT_EDGE}
 * — o mesmo MapInset do overlay, encaixado na coluna do L e, na
 * rodada 2, também como inset acima da tarja sobreposta
 * (regional/Brasil em overlay, como no overlay do Argos). Sem dado
 * real, sem mapa inventado: a coluna volta ao texto.
 *
 * Fase 3 rodada 2 (radar, sem ducking): civil com framePresent
 * reserva o inset de radar do core — na lateral do L efetivo ou
 * acima da tarja quando rebaixado para sobreposto — e storm com
 * framePresent reserva o inset sobreposto. O bridge passa o
 * MapFrameData placeholder (meta sem imagem) para civil/storm do
 * core na criação e o frame tardio entra por
 * Presentation.setRadarFrame -> Handle.setMapFrame, sem re-entrada.
 * Sem meta, comportamento anterior intacto (mapSpace 0 nessas
 * rotas, coluna de texto no L civil).
 *
 * Este arquivo é o lado comum e puro do mapeamento (rota por
 * categoria + dados do Alert), testável sem o core e sem Android além
 * de Context/View na assinatura.
 *
 * Mapeamento de rota (categorias que o Argos TV realmente envia,
 * Banner.java do Monitor-Global):
 * <ul>
 *   <li>breaking_news / earthquake / tsunami -> seismic() com
 *       Alert montado dos campos do SHOW_EVENT.</li>
 *   <li>brazil_earthquake -> brazil() com o mesmo Alert: a tarja
 *       do Brasil pronta do core (SISMO NO BRASIL, mapa do estado
 *       com epicentro, magnitude/profundidade/horário/fonte do
 *       SHOW_EVENT), promovida inteira ao android-core — nada
 *       redesenhado pelo host, sem ducking. Protocolo sem campo
 *       novo: os campos sísmicos que já viajavam são os que a
 *       tarja desenha.</li>
 *   <li>regional_earthquake -> regional() (Alert.compact).</li>
 *   <li>civil_defense / civil_phone / civil_replay /
 *       civil_phone_replay -> entrance(CIVIL_SEVERE|CIVIL_EXTREME)
 *       sobre conteúdo do host (a reserva do painel com
 *       issuer/message/area). A entrada oficial SEVERO/EXTREMO já
 *       está no core; a fábrica de conteúdo civil
 *       (TvBroadcastInfoView) ainda não — por isso o conteúdo é do
 *       host, documentado, e não uma imitação da tarja civil.</li>
 *   <li>rain -> rain() com o RainData dos campos rain* do
 *       SHOW_EVENT: conteúdo de chuva pronto do core. Com os
 *       fatos rainAlarm* válidos (alarme da Liberdade, Argos
 *       TV 1.0.244) o RainData leva o alarme inteiro e o core
 *       desenha a variante premium (distância/intensidade-
 *       área/chegada) na tarja central do L; sem eles, a
 *       chuva por previsão de sempre.</li>
 *   <li>weather (aliases temperature/temperatura/heat, os mesmos
 *       da animação ambiente do painel) -> weather() com o
 *       WeatherData dos 16 campos weather* + a chuva do mesmo
 *       cartão aninhada só quando há chuva real nos campos
 *       rain*: o boletim de temperatura inteiro do core,
 *       restaurado na beta97 — o core pinado já tinha a
 *       fábrica e o remetente já enviava os campos, mas a rota
 *       caía em NONE e o parse descartava os weather*.</li>
 *   <li>storm_hail / storm_potential / storm_observation ->
 *       entrance(VOICE, headline=título do evento) sobre conteúdo
 *       do host: é a categoria de efeitos que o Argos TV usa para
 *       storm/granizo (TvBroadcastInfoView), e o headline com
 *       GRANIZO/POTENCIAL SEVERO escolhe a variante da entrada,
 *       como no overlay.</li>
 *   <li>market -> marketHeadline(): a tarja oficial de mercado
 *       inteira do core (chrome oficial, corpo só "COTAÇÕES"),
 *       com mapSpace 0 — sem inset/mapa; os cards dólar/Brent
 *       continuam na lateral do host, intactos, e nenhum valor
 *       é repetido na faixa. Pin das tarjas vivas (Argos TV
 *       1.0.228): o bridge passa o MarketData mapeado aqui
 *       (marketData: Dólar/Brent pelos labels reais) ao overload
 *       marketHeadline(..., MarketData) — gráfico de área da
 *       série do dólar atrás do título e seta pelo sinal do
 *       Brent, sem repetir valor na tarja; sem item
 *       reconhecível, null e o overload anterior.</li>
 *   <li>summary -> summary() do core (NewsBannerView de resumo
 *       pronta inteira) com a lista de Alerts parseada aqui do
 *       summaryAlertsJson (formato AlertCodec, máximo 5) e o
 *       summaryDay/summaryComplete do fio. Os totais do dia
 *       (summaryTotalsJson) NÃO entram na tarja: o core pinado
 *       não expõe overload summary(..., DailySeismicTotals) nem
 *       o tipo (package-private) — eles moram validados na
 *       lateral DETALHES, sem inventar contagem. Sem lista/dia
 *       válidos, reserva fiel do host (título/detalhe do fio),
 *       ainda em L.</li>
 *   <li>daily_weather/voice/satellite/market_pending (infoKind
 *       idem, quando vier) -> o core pinado NÃO expõe fachada
 *       ArgosTarja para TvBroadcastInfoView.dailyWeather/
 *       voiceStatus/satellite/marketPending (package-private).
 *       Previsão/voz/cotação pendente usam a entrada oficial do
 *       core (entrance VOICE/MARKET) sobre conteúdo fiel do
 *       host (infoTitle/infoDetail/ticker do fio, logo oficial);
 *       satélite fica na reserva fiel + inset do frame real na
 *       lateral (o Handle de entrada não aceita setMapFrame).
 *       Quando o core expuser a fachada info, só o bridge troca.</li>
 *   <li>qualquer outra desconhecida -> reserva da Fase 0, em L.</li>
 * </ul>
 */
final class ArgosTarjaAdapter {
    private static final String TAG = "ArgosTarja";

    /** Canvas virtual oficial da tarja, sem mapa (960x126). */
    static final float DESIGN_WIDTH = 960f;
    static final float DESIGN_HEIGHT = 126f;
    /**
     * Área do mapa acima da tarja, em unidades virtuais: 254 faz o
     * inset oficial sair no tamanho dele (200x250: altura
     * mapSpace-4, largura 0,8x a altura) e a altura total virar
     * 126+254=380. Numa tela 16:9 (960x540 virtuais) a coluna do L
     * tem 224 de largura e 414 de altura acima da tarja: selo no
     * topo, mapa de 250 e a tarja embaixo.
     */
    static final int MAP_SPACE = 254;
    /**
     * Inset generico no L (civil/chuva/weather/storm/satelite):
     * quadro menor que o oficial sobreposto para a lateral
     * DETALHES cheia respirar -- com 254 sobravam 44-58u de
     * conteudo minusculo no topo (foto do Helber). 176 deixa
     * ~122u de cards/fonte grande acima do mapa, que continua
     * heroi da metade inferior da coluna. Sobreposto (toggle
     * desligado) mantem o inset oficial de 254.
     */
    static final int L_MAP_SPACE = 356;
    /**
     * Mapa sísmico maior na coluna do L (beta107, foto do
     * Breaking M6,6: mapa pequeno e ~40% de preto morto acima).
     * O core aceita mapSpace parametrizado sem teto próprio
     * (ArgosBannerConfig só saneia >= 0; BannerMapPlacement
     * desenha o quadro retrato altura=mapSpace-4,
     * largura=0,8x altura, ancorado em mapRightEdge) — quem
     * limita é a coluna: no 16:9 ela tem 224 virtuais
     * (736..960) e, com a borda direita em 948, o quadro de
     * 208x260 (mapSpace 264) começa em 740, dentro da coluna
     * sem tocar o vídeo nem espremer a tarja. É o máximo com
     * respiro dos dois lados; acima dele sobram 150 virtuais
     * para placa DETALHES + informações vivas + barra do slot,
     * preenchendo a coluna sem preto morto. Só no L efetivo:
     * sobreposta (regional/Brasil em overlay) o inset continua
     * o oficial 200x250 de sempre sobre o vídeo.
     */
    static final int SEISMIC_MAP_SPACE = 356;

    /** Altura do quadro do inset para um mapSpace (core: -4). */
    static float mapFrameHeight(int mapSpace) {
        return Math.max(0, mapSpace - 4);
    }

    /** Largura retrato do quadro (core: 0,8x a altura). */
    static String footerTickerDetails(ArgosProtocol.Event event) { if (event == null || event.market.present) return ""; List<String> parts = new ArrayList<>(); if (ArgosEventPanel.isSeismicEvent(event)) { for (ArgosEventPanel.SeismicRow row : ArgosEventPanel.seismicColumnRows(event)) { if (!"FONTE".equals(row.label)) parts.add(row.label + ": " + row.value); } } else { parts.addAll(ArgosEventPanel.summaryTotalsLines(event)); if (!event.municipalities.isEmpty()) parts.add("Municípios afetados: " + String.join(", ", event.municipalities)); if (!event.safetyInstructions.trim().isEmpty()) parts.add("Instruções de segurança: " + event.safetyInstructions.trim()); } String source = ArgosEventPanel.columnSource(event); if (!source.isEmpty()) parts.add("Fonte: " + source); return String.join(" · ", parts); } static float mapFrameWidth(int mapSpace) {
        return mapSpace >= L_MAP_SPACE ? MAP_RIGHT_EDGE - MAP_LEFT_EDGE : mapFrameHeight(mapSpace) * 0.8f;
    }

    /** Rota sísmica (breaking/earthquake/tsunami/Brasil/regional). */
    static boolean isSeismicRoute(ArgosProtocol.Event event) {
        Route route = route(event);
        return route == Route.SEISMIC || route == Route.BRAZIL
                || route == Route.REGIONAL;
    }

    /**
     * mapSpace que o bridge pede ao core: 0 sem inset; sísmico
     * no L efetivo ganha o quadro maior da coluna
     * ({@link #SEISMIC_MAP_SPACE}); generico no L fica no
     * inset menor {@link #L_MAP_SPACE} da lateral cheia e
     * sobreposto (radar civil/chuva/storm, sísmico) fica no
     * inset oficial {@link #MAP_SPACE} de sempre.
     */
    static int mapSpace(ArgosProtocol.Event event,
                        boolean effectiveSqueeze) {
        return mapSpace(event, effectiveSqueeze, 1920, 1080);
    }

    /** Teto do mapa do L pela altura virtual real: em tela
     * mais larga que 16:9, 356 fixo cobria a placa DETALHES
     * (foto celular 18:40). TV 16:9 continua 356. */
    static int lMapSpaceFor(int width, int height) {
        if (width <= 0 || height <= 0) return L_MAP_SPACE;
        int fit = Math.round(960f * height / width - 126f - 58f);
        return Math.max(0, Math.min(L_MAP_SPACE, fit));
    }

    static int mapSpace(ArgosProtocol.Event event,
                        boolean effectiveSqueeze,
                        int width, int height) {
        if (!wantsInset(event, effectiveSqueeze)) return 0;
        if (!effectiveSqueeze) return MAP_SPACE;
        return lMapSpaceFor(width, height);
    }
    /**
     * Borda direita do quadro do mapa: 12 unidades de respiro da
     * borda da tela, então o quadro de 200 começa em 748 — dentro
     * da coluna (que começa em 736 no 16:9), sem tocar o vídeo.
     */
    static final float MAP_RIGHT_EDGE = DESIGN_WIDTH - 12f; static final float MAP_LEFT_EDGE = 739f;

    enum Route {
        SEISMIC, BRAZIL, REGIONAL,
        ENTRANCE_CIVIL_SEVERE, ENTRANCE_CIVIL_EXTREME,
        ENTRANCE_RAIN, ENTRANCE_WEATHER, ENTRANCE_STORM,
        ENTRANCE_MARKET, SUMMARY, FORECAST, INFO, CGE,
        NONE;

        /** Conteúdo civil/chuva/temperatura/storm/mercado pronto
         *  do core (marketHeadline inteira, mapSpace 0). */
        boolean isInfoContent() {
            return this == ENTRANCE_CIVIL_SEVERE
                    || this == ENTRANCE_CIVIL_EXTREME
                    || this == ENTRANCE_RAIN
                    || this == ENTRANCE_WEATHER
                    || this == ENTRANCE_STORM
                    || this == ENTRANCE_MARKET
                    || this == SUMMARY
                    || this == FORECAST || this == INFO || this == CGE;
        }
    }

    /**
     * Apresentação da tarja oficial já criada: o painel adiciona
     * {@link #view()} na faixa do L/sobreposta, chama
     * {@link #startPresentation(long)} no frame do ACK_SHOWING, anima
     * {@link #setReveal(float)} na entrada (0->1 em
     * {@link #entranceMs()}) e na saída (após {@link #setExiting()},
     * 1->0 junto do recolhimento) e {@link #stop()} ao remover.
     */
    interface Presentation {
        View view();
        /** Altura virtual total (126 + mapSpace do mapa, se houver). */
        float totalVirtualHeight();
        /** Área do mapa reservada acima da tarja; 0 = só tarja. */
        int mapSpace();
        boolean animated();
        long entranceMs();
        void startPresentation(long uptimeMs);
        void setReveal(float progress);
        void setExiting();
        void stop();
        /**
         * Frame de radar tardio para o inset já reservado (rodada
         * 2): troca a imagem sem re-entrada. false = sem inset/core
         * para receber (o painel descarta e mantém o frame bom).
         * A posse do Bitmap continua do painel, que recicla o
         * antigo após a troca — o core nunca recicla.
         */
        default boolean setRadarFrame(Bitmap bitmap,
                                      ArgosProtocol.FrameMeta meta) {
            return false;
        }

        /**
         * Sequencia animada completa e ordenada (beta117, mapa
         * estilo Moji, ate 6 frames, indice 0 = mais antigo).
         *
         * O bridge real sobrescreve isto e entrega a sequencia
         * inteira ao core (Handle.setMapSequence: crossfade,
         * hold no mais novo, horario avancando no footer; pin
         * aguardando o merge). Esta reserva, para apresentacao
         * sem core, entrega so o frame mais novo pelo caminho de
         * sempre (setRadarFrame) -- mapa correto e atual, sem
         * animacao inventada no host. Posse: sequencia aceita
         * pelo core e do core (ele recicla substituida/liberada);
         * na reserva do host, os Bitmaps sao do painel.
         */
        default boolean setMapSequence(
                List<ArgosMapSequenceAssembler.Frame<Bitmap>> frames) {
            if (frames == null || frames.isEmpty()) return false;
            ArgosMapSequenceAssembler.Frame<Bitmap> newest =
                    frames.get(frames.size() - 1);
            return setRadarFrame(newest.payload, newest.meta);
        }
    }

    /**
     * Dados do Alert do core, já mapeados do evento. Puro/testável: o
     * bridge real só copia isto para top.monitorglobal.tv.Alert.
     * Ausente continua ausente ("" / NaN / 0): nada inventado para a
     * tarja desenhar como dado real.
     */
    static final class AlertData {
        String id = "";
        String kind = "earthquake";
        String title = "";
        String detail = "";
        String state = "";
        long issuedAtEpochMs;
        long eventTimeEpochMs;
        long originTimeEpochMs;
        double magnitude = Double.NaN;
        double previousMagnitude = Double.NaN;
        double depthKm = Double.NaN;
        String revision = "";
        String source = "";
        String countryCode = "";
        String targetArea = "";
        String tsunamiSummary = "";
        // Resumos reais da fonte: o ticker da tarja pronta
        // (SeismicFooter do core) os desenha inteiros.
        String populationSummary = "";
        String nearbySummary = "";
        String feltSummary = "";
        boolean compact;
        // Fase 3: o que o mapa oficial desenha (epicentro/costas) e
        // a identidade que o ShakeMap oficial resolve.
        double originLatitude = Double.NaN;
        double originLongitude = Double.NaN;
        String mapJson = "";
        String provider = "";
        String catalog = "";
        String officialEventId = "";
        List<String> aliases = new ArrayList<>();
        AlertData companion;
    }

    private ArgosTarjaAdapter() {
    }

    /**
     * true só quando o bridge real foi compilado neste APK (core
     * presente no build). É isto que autoriza anunciar o bit 4
     * CAPABILITY_OFFICIAL_TARJA no HELLO_ACK.
     */
    static boolean available() {
        return ArgosTarjaBridge.available();
    }

    /**
     * Desenha o logo OFICIAL animado do Argos (o mesmo
     * OfficialArgosLogo do overlay: moldura e símbolos parados, olho
     * piscando a cada 11 s, ponteiro do radar girando em 7,2 s) na
     * ponta direita da tarja. O canvas precisa estar escalado para o
     * canvas virtual 960x126 da tarja. Para o conteúdo do host
     * (civil/chuva/storm), que ainda não foi promovido ao core: a
     * marca é a oficial do core, nunca um redesenho nosso — o alvo de
     * círculos concêntricos da beta90 foi vetado pelo Helber
     * ("Aquilo não é o logo do Argos"). Sem core/asset, devolve
     * false e nada é desenhado no lugar.
     */
    static boolean drawOfficialBrand(Context context, Canvas canvas,
                                     long elapsedMs, boolean animate,
                                     int alpha) {
        if (!available() || canvas == null) return false;
        try {
            return ArgosTarjaBridge.drawOfficialBrand(
                    context, canvas, elapsedMs, animate, alpha);
        } catch (RuntimeException | LinkageError failure) {
            Log.w(TAG, "logo oficial indisponível: "
                    + failure.getClass().getSimpleName());
            return false;
        }
    }

    /** Rota da tarja oficial para a categoria/severidade do evento. */
    static Route route(ArgosProtocol.Event event) {
        if (event == null) return Route.NONE;
        String category = event.category == null ? ""
                : event.category.trim().toLowerCase(Locale.ROOT);
        switch (category) {
            case "breaking_news":
            case "earthquake":
            case "tsunami":
                return Route.SEISMIC;
            case "brazil_earthquake":
                return Route.BRAZIL;
            case "regional_earthquake":
                return Route.REGIONAL;
            case "civil_defense":
            case "civil_phone":
            case "civil_replay":
            case "civil_phone_replay":
                // Só Severe/Extreme são redirecionados; sem severidade
                // reconhecida, severo (nunca extremo inventado).
                return "Extreme".equalsIgnoreCase(event.severity)
                        ? Route.ENTRANCE_CIVIL_EXTREME
                        : Route.ENTRANCE_CIVIL_SEVERE;
            case "rain":
                return Route.ENTRANCE_RAIN;
            case "weather":
            case "temperature":
            case "temperatura":
            case "heat":
                return Route.ENTRANCE_WEATHER;
            case "storm_hail":
            case "storm_potential":
            case "storm_observation":
                return Route.ENTRANCE_STORM;
            case "market":
                return Route.ENTRANCE_MARKET;
            case "summary":
                return Route.SUMMARY; case "cge": return event.cgeJson.isEmpty() ? Route.NONE : Route.CGE; case "daily_weather": return event.forecastJson.isEmpty() ? Route.INFO : Route.FORECAST;
            case "voice":
            case "satellite":
            case "market_pending":
                return Route.INFO;
            default:
                // Categoria desconhecida mas infoKind conhecido
                // (o remetente manda os dois iguais; o token()
                // dele apaga daily_weather/market_pending, por
                // isso a categoria manda e isto é só tolerância).
                return isInfoKind(event.infoKind)
                        ? ("daily_weather".equals(event.infoKind) && !event.forecastJson.isEmpty() ? Route.FORECAST : Route.INFO) : Route.NONE;
        }
    }

    static boolean isBrazil(ArgosProtocol.Event event) {
        return event != null && "brazil_earthquake".equalsIgnoreCase(
                event.category == null ? "" : event.category.trim());
    }

    /**
     * Headline da entrada oficial. Civil/chuva/temperatura/
     * mercado: null = headline oficial do core (ALERTA
     * SEVERO/EXTREMO, CHUVA, TEMPERATURA, COTAÇÕES). Storm: o título
     * do evento, como o voiceTitle do Argos TV (é ele que escolhe a
     * variante granizo/potencial severo da entrada).
     */
    static String entranceHeadline(ArgosProtocol.Event event) {
        return route(event) == Route.ENTRANCE_STORM
                ? stripDemoReplayPrefix(event) : null;
    }

    /**
     * Status da aba direita, espelhando TvBroadcastInfoView
     * .bannerStatus(): demo TESTE FICTÍCIO, replay REPLAY, civil de
     * celular CELULAR, senão AO VIVO. (O default do core cobre
     * demo/replay/AO VIVO, mas não o CELULAR; passamos explícito.)
     */
    static String entranceStatus(ArgosProtocol.Event event) {
        if (event.demo) return "TESTE FICTÍCIO";
        if (event.replay) return "REPLAY";
        if (event.fromPhone) return "CELULAR";
        return "AO VIVO";
    }

    /** Kinds da info genérica que o Argos redireciona em L. */
    static boolean isInfoKind(String kind) {
        if (kind == null) return false;
        switch (kind.trim().toLowerCase(Locale.ROOT)) {
            case "daily_weather":
            case "voice":
            case "satellite":
            case "market_pending":
                return true;
            default:
                return false;
        }
    }

    /**
     * Kind efetivo da info: a categoria do evento (sempre
     * presente no fio) antes do infoKind (que o token() do
     * remetente apaga quando tem underscore). "" fora da info.
     */
    static String infoKind(ArgosProtocol.Event event) {
        if (event == null) return "";
        String category = event.category == null ? ""
                : event.category.trim().toLowerCase(Locale.ROOT);
        if (isInfoKind(category)) return category;
        return isInfoKind(event.infoKind)
                ? event.infoKind.trim().toLowerCase(Locale.ROOT)
                : "";
    }

    /**
     * Título da info como veio no fio (infoTitle, senão o título
     * do evento sem prefixo TESTE/REPLAY duplicado).
     */
    static String infoTitle(ArgosProtocol.Event event) {
        return event.infoTitle.isEmpty()
                ? stripDemoReplayPrefix(event) : event.infoTitle;
    }

    /**
     * Hora da previsão premium para a lateral DETALHES do L:
     * dado estruturado do forecastJson (Open-Meteo), nunca o
     * texto fio do infoDetail — foto 2026-12-27 11:31: lateral
     * repetindo o resumo antigo em blocão porque só lia texto.
     */
    static final class ForecastHour {
        final int hour;
        final double temp;
        final int chance;
        final int code;
        final boolean hail;

        ForecastHour(int hour, double temp, int chance,
                     int code, boolean hail) {
            this.hour = hour;
            this.temp = temp;
            this.chance = chance;
            this.code = code;
            this.hail = hail;
        }
    }

    /** Horas validadas do forecastJson (máx. 8 na lateral);
     *  vazia = sem previsão estruturada, lateral cai no texto. */
    static List<ForecastHour> forecastHours(
            ArgosProtocol.Event event) {
        List<ForecastHour> out = new ArrayList<>();
        if (event == null || event.forecastJson.isEmpty()) {
            return out;
        }
        try {
            org.json.JSONArray hours = new org.json.JSONObject(
                    event.forecastJson).optJSONArray("hours");
            if (hours == null) return out;
            for (int i = 0; i < hours.length()
                    && out.size() < 8; i++) {
                org.json.JSONObject o = hours.getJSONObject(i);
                int hour = o.getInt("hour");
                double temp = o.getDouble("temp");
                int chance = o.getInt("chance");
                int code = o.optInt("code", -1);
                if (hour < 0 || hour > 23
                        || !Double.isFinite(temp)
                        || temp < -30 || temp > 60
                        || chance < 0 || chance > 100) {
                    continue;
                }
                out.add(new ForecastHour(hour, temp, chance,
                        code, code == 96 || code == 99
                        || o.optBoolean("hail", false)));
            }
        } catch (Exception invalid) {
            return new ArrayList<>();
        }
        return out;
    }

    /** Hora do pico de chuva do forecastJson; -1 sem dado. */
    static int forecastPeakHour(ArgosProtocol.Event event) {
        if (event == null || event.forecastJson.isEmpty()) {
            return -1;
        }
        try {
            return new org.json.JSONObject(event.forecastJson)
                    .optInt("peakHour", -1);
        } catch (Exception invalid) {
            return -1;
        }
    }

    /** Detalhe da info como veio (infoDetail, senão detail). */
    static String infoDetail(ArgosProtocol.Event event) {
        return event.infoDetail.isEmpty()
                ? event.detail : event.infoDetail;
    }

    /**
     * Rótulo da aba da reserva/conteúdo info, espelhando a
     * abertura oficial do core (BannerOpening/TvBroadcastInfoView):
     * previsão PREVISÃO, voz CONSULTA POR VOZ, satélite SATÉLITE,
     * cotação pendente COTAÇÕES, resumo RESUMO DIÁRIO.
     */
    static String infoHeadline(ArgosProtocol.Event event) {
        if (route(event) == Route.SUMMARY) return "RESUMO DIÁRIO";
        switch (infoKind(event)) {
            case "daily_weather": return "PREVISÃO";
            case "voice": return "CONSULTA POR VOZ";
            case "satellite": return "SATÉLITE";
            case "market_pending": return "COTAÇÕES";
            default: return "";
        }
    }

    /**
     * Totais do dia validados (DailySeismicTotals do fio):
     * dia igual ao do resumo, bandas somando o total, parcial
     * nunca vira total definitivo (regra do core). null =
     * ausência; a lateral não inventa contagem.
     */
    static final class SummaryTotals {
        final String day;
        final int total, m6, m5, m4, below4;

        SummaryTotals(String day, int total, int m6, int m5,
                      int m4, int below4) {
            this.day = day;
            this.total = total;
            this.m6 = m6;
            this.m5 = m5;
            this.m4 = m4;
            this.below4 = below4;
        }
    }

    static SummaryTotals summaryTotals(ArgosProtocol.Event event) {
        if (event == null || event.summaryTotalsJson.isEmpty()
                || event.summaryDay.isEmpty()) {
            return null;
        }
        try {
            org.json.JSONObject json =
                    new org.json.JSONObject(event.summaryTotalsJson);
            String day = json.getString("day");
            int total = json.getInt("total");
            int m6 = json.getInt("m6");
            int m5 = json.getInt("m5");
            int m4 = json.getInt("m4");
            int below4 = json.getInt("below4");
            boolean partial = json.optBoolean("partial", false);
            if (partial || !day.equals(event.summaryDay)
                    || total < 0 || total > 20_000
                    || m6 < 0 || m5 < 0 || m4 < 0 || below4 < 0
                    || (long) m6 + m5 + m4 + below4 != total) {
                return null;
            }
            return new SummaryTotals(day, total, m6, m5, m4, below4);
        } catch (Exception invalid) {
            return null;
        }
    }

    /**
     * Lista de sismos do resumo (máximo 5, formato AlertCodec)
     * como AlertData puros para ArgosTarja.summary do core.
     * Item inválido (sem id, kind fora de earthquake/tsunami,
     * sem tempos) derruba a lista INTEIRA: resumo pela metade
     * com página inventada é pior que a reserva fiel. Vazia =
     * sem tarja de resumo do core nesta exibição.
     */
    static List<AlertData> summaryAlerts(ArgosProtocol.Event event) {
        List<AlertData> out = new ArrayList<>();
        if (event == null || event.summaryAlertsJson.isEmpty()
                || event.summaryDay.isEmpty()) {
            return out;
        }
        try {
            org.json.JSONArray items =
                    new org.json.JSONArray(event.summaryAlertsJson);
            if (items.length() == 0 || items.length() > 5) {
                return new ArrayList<>();
            }
            for (int i = 0; i < items.length(); i++) {
                AlertData data = alertDataFromCodec(
                        items.getJSONObject(i), true);
                if (data == null) return new ArrayList<>();
                out.add(data);
            }
            return out;
        } catch (Exception invalid) {
            return new ArrayList<>();
        }
    }

    /**
     * Um Alert do JSON do AlertCodec (mesmos campos/tetos do
     * read() do core, que é package-private): textos aparados
     * em 1400, aliases no máximo 12, mapa no máximo 16000,
     * companion só um nível e só pareado earthquake/tsunami.
     * null = registro inválido.
     */
    private static AlertData alertDataFromCodec(
            org.json.JSONObject json, boolean paired)
            throws org.json.JSONException {
        AlertData data = new AlertData();
        data.id = codecText(json, "id");
        data.kind = codecText(json, "kind");
        data.title = codecText(json, "title");
        data.detail = codecText(json, "detail");
        data.state = codecText(json, "state");
        data.issuedAtEpochMs = json.getLong("issuedAt");
        data.eventTimeEpochMs = json.getLong("eventTime");
        if (data.id.isEmpty()
                || !("earthquake".equals(data.kind)
                        || "tsunami".equals(data.kind))
                || data.issuedAtEpochMs <= 0
                || data.eventTimeEpochMs <= 0) {
            return null;
        }
        org.json.JSONObject map = json.optJSONObject("map");
        if (map != null && map.toString().length() <= 16_000) {
            data.mapJson = map.toString();
        }
        data.populationSummary = codecText(json, "populationSummary");
        data.nearbySummary = codecText(json, "nearbySummary");
        data.feltSummary = codecText(json, "feltSummary");
        data.originTimeEpochMs = json.optLong("originTime", 0L);
        double lat = json.optDouble("originLatitude", Double.NaN);
        double lon = json.optDouble("originLongitude", Double.NaN);
        if (Double.isFinite(lat) && Double.isFinite(lon)
                && Math.abs(lat) <= 90 && Math.abs(lon) <= 180) {
            data.originLatitude = lat;
            data.originLongitude = lon;
        }
        data.provider = codecText(json, "provider");
        data.catalog = codecText(json, "catalog");
        data.officialEventId = codecText(json, "officialEventId");
        org.json.JSONArray aliases = json.optJSONArray("aliases");
        if (aliases != null) {
            for (int i = 0; i < Math.min(12, aliases.length()); i++) {
                String alias = aliases.optString(i, "");
                data.aliases.add(alias.substring(
                        0, Math.min(200, alias.length())));
            }
        }
        data.targetArea = codecText(json, "targetArea");
        data.compact = json.optBoolean("compact", false);
        data.source = codecText(json, "source");
        data.countryCode = codecText(json, "countryCode");
        data.tsunamiSummary = codecText(json, "tsunamiSummary");
        data.revision = codecText(json, "revision");
        data.magnitude = codecDecimal(json, "magnitude", -2, 12);
        data.depthKm = codecDecimal(json, "depth", -10, 800);
        data.previousMagnitude =
                codecDecimal(json, "previousMagnitude", -2, 12);
        org.json.JSONObject companion = json.optJSONObject("companion");
        if (paired && companion != null) {
            AlertData other = alertDataFromCodec(companion, false);
            // Pareado como no AlertPairing do core: um sismo e
            // um boletim de tsunami; fora disso, sem companion.
            if (other != null && !data.kind.equals(other.kind)) {
                data.companion = other;
            }
        }
        return data;
    }

    private static String codecText(org.json.JSONObject json,
                                    String key) {
        String value = json.optString(key, "");
        return value.substring(0, Math.min(value.length(), 1400));
    }

    private static double codecDecimal(org.json.JSONObject json,
                                       String key,
                                       double min, double max) {
        double value = json.optDouble(key, Double.NaN);
        return Double.isFinite(value) && value >= min && value <= max
                ? value : Double.NaN;
    }

    /** Alert (dados) a partir dos campos do SHOW_EVENT. */
    static AlertData alertData(ArgosProtocol.Event event) {
        AlertData data = new AlertData();
        // Id real do Alert (ShakeMap resolve "USGS:...", mapa
        // demo de tsunami); Argos antigo sem o campo cai no
        // eventId do protocolo, como antes.
        data.id = event.alertId.isEmpty()
                ? event.eventId : event.alertId;
        data.originTimeEpochMs = event.originTimeEpochMs;
        data.kind = alertKind(event);
        data.title = stripDemoReplayPrefix(event);
        data.detail = stripRevisionPrefix(event);
        data.state = event.state;
        data.issuedAtEpochMs = event.issuedAtEpochMs;
        data.eventTimeEpochMs = event.eventTimeEpochMs;
        data.magnitude = event.magnitude;
        data.previousMagnitude = event.previousMagnitude;
        data.depthKm = event.depthKm;
        data.revision = event.revision;
        data.source = event.source;
        data.countryCode = event.countryCode;
        data.targetArea = event.targetArea;
        data.tsunamiSummary = event.tsunamiSummary;
        data.populationSummary = event.populationSummary;
        data.nearbySummary = event.nearbySummary;
        data.feltSummary = event.feltSummary;
        data.compact = route(event) == Route.REGIONAL;
        data.originLatitude = event.originLatitude;
        data.originLongitude = event.originLongitude;
        data.mapJson = event.mapJson;
        data.provider = event.provider;
        data.catalog = event.catalog;
        data.officialEventId = event.officialEventId;
        data.aliases = new ArrayList<>(event.aliases);
        if (!event.companionKind.isEmpty()
                || !event.companionTitle.isEmpty()) {
            AlertData companion = new AlertData();
            companion.id = event.companionId.isEmpty()
                    ? event.eventId + "-companion"
                    : event.companionId;
            companion.kind = "tsunami".equals(event.companionKind)
                    || "earthquake".equals(event.companionKind)
                    ? event.companionKind
                    : ("tsunami".equals(data.kind)
                            ? "earthquake" : "tsunami");
            companion.title = event.companionTitle;
            companion.detail = event.companionDetail;
            companion.state = event.companionState;
            companion.source = event.companionSource;
            companion.magnitude = event.companionMagnitude;
            companion.depthKm = event.companionDepthKm;
            companion.originLatitude = event.companionOriginLatitude;
            companion.originLongitude = event.companionOriginLongitude;
            companion.mapJson = event.companionMapJson;
            companion.provider = event.companionProvider;
            companion.catalog = event.companionCatalog;
            companion.officialEventId = event.companionOfficialEventId;
            companion.aliases = new ArrayList<>(event.companionAliases);
            // Página do companion inteira (tempos/país/área/
            // resumo/revisão/resumos que a tarja pareada
            // desenha); Argos antigo sem os campos mantém o
            // comportamento anterior (tempos do principal).
            companion.issuedAtEpochMs =
                    event.companionIssuedAtEpochMs > 0
                            ? event.companionIssuedAtEpochMs
                            : event.issuedAtEpochMs;
            companion.eventTimeEpochMs =
                    event.companionEventTimeEpochMs > 0
                            ? event.companionEventTimeEpochMs
                            : event.eventTimeEpochMs;
            companion.originTimeEpochMs =
                    event.companionOriginTimeEpochMs;
            companion.countryCode = event.companionCountryCode;
            companion.targetArea = event.companionTargetArea;
            companion.tsunamiSummary = event.companionTsunamiSummary;
            companion.revision = event.companionRevision;
            companion.previousMagnitude =
                    event.companionPreviousMagnitude;
            companion.populationSummary =
                    event.companionPopulationSummary;
            companion.nearbySummary = event.companionNearbySummary;
            companion.feltSummary = event.companionFeltSummary;
            data.companion = companion;
        }
        return data;
    }

    private static String alertKind(ArgosProtocol.Event event) {
        if ("tsunami".equals(event.kind) || "earthquake".equals(event.kind)) {
            return event.kind;
        }
        // Argos antigo sem o campo kind: a categoria diz o suficiente.
        return "tsunami".equalsIgnoreCase(event.category)
                ? "tsunami" : "earthquake";
    }

    /**
     * A Fase 0 prefixa TESTE/REPLAY no título; com os booleanos
     * demo/replay a tarja oficial monta o rótulo dela. Tiramos o
     * prefixo exato para não duplicar ("TESTE · TESTE · ...").
     */
    static String stripDemoReplayPrefix(ArgosProtocol.Event event) {
        String title = event.title == null ? "" : event.title;
        if (event.demo && title.startsWith("TESTE · ")) {
            return title.substring("TESTE · ".length());
        }
        if (event.replay && title.startsWith("REPLAY · ")) {
            return title.substring("REPLAY · ".length());
        }
        return title;
    }

    /**
     * Idem para a revisão: a Fase 0 prefixa "revisão · " no detalhe;
     * com o campo revision a página sísmica desenha a revisão no
     * lugar dela.
     */
    private static String stripRevisionPrefix(ArgosProtocol.Event event) {
        String detail = event.detail == null ? "" : event.detail;
        if (!event.revision.isEmpty()
                && detail.startsWith(event.revision + " · ")) {
            return detail.substring(event.revision.length() + 3);
        }
        return detail;
    }

    /** Dados civis puros do SHOW_EVENT para ArgosTarja.civil. */
    static final class CivilData {
        String issuer = "", message = "", area = "", severity = "";
        long sentEpochMs, expiresEpochMs;
    }

    static CivilData civilData(ArgosProtocol.Event event) {
        CivilData data = new CivilData();
        data.issuer = event.issuer;
        data.message = event.message;
        data.area = event.area;
        data.severity = event.severity;
        data.sentEpochMs = event.issuedAtEpochMs;
        data.expiresEpochMs = event.civilExpiresEpochMs;
        return data;
    }

    /** Dados de chuva puros do SHOW_EVENT para ArgosTarja.rain. */
    static final class RainData {
        String state = "", level = "", title = "", stopText = "";
        String durationText = "";
        double rateMmH = Double.NaN, amountMm = Double.NaN;
        double forecastRateMmH = Double.NaN;
        long atEpochMs, expiresEpochMs;
        int arrivalMinutes = -1, endMinutes = -1, durationMinutes = -1;
        boolean rain;
        /** Alarme de chuva da Liberdade (eco de radar): fatos
         *  rainAlarm* do fio, tudo-ou-nada — alarm=false é a
         *  chuva por previsão de sempre, sem meio fato. */
        boolean alarm, alarmRainNow, alarmPartial;
        double alarmDistanceKm = Double.NaN;
        double alarmSpeedKmh = Double.NaN;
        double alarmPeakRateMmH = Double.NaN;
        int alarmIntensityScore = -1, alarmAreaScore = -1;
        int alarmEtaMinutes = -1;
        String alarmDirection = "", alarmMotionDirection = "";
        long alarmFrameAtEpochMs;
        /** Boletim horário real do mesmo cartão (temperatura/
         *  sensação/idade do modelo do ticker da chuva); null
         *  sem weather real — nunca resumo inventado. */
        WeatherData weather;
        /** Análise IA da chuva vinda do evento; "" = ausente. */
        String briefing = "";
    }

    static RainData rainData(ArgosProtocol.Event event) {
        RainData data = new RainData();
        data.state = event.rainState;
        data.level = event.rainLevel;
        // Argos antigo sem rainTitle: o título do evento é o rain.title.
        data.title = event.rainTitle.isEmpty()
                ? stripDemoReplayPrefix(event) : event.rainTitle;
        data.stopText = event.stopText;
        data.durationText = event.rainDurationText.isEmpty()
                ? "Duração ainda indefinida" : event.rainDurationText;
        data.rateMmH = event.rainRateMmH;
        data.amountMm = event.rainAmountMm;
        data.forecastRateMmH = event.rainForecastRateMmH;
        data.atEpochMs = event.rainAtEpochMs > 0
                ? event.rainAtEpochMs : event.issuedAtEpochMs;
        data.expiresEpochMs = event.rainExpiresEpochMs;
        data.arrivalMinutes = event.rainArrivalMinutes;
        data.endMinutes = event.rainEndMinutes;
        data.durationMinutes = event.rainDurationMinutes;
        data.rain = event.rainLiquid
                || "now".equals(event.rainState);
        // Alarme da Liberdade inteiro ou ausência inteira
        // (mesma regra do saneamento do remetente): escores
        // fora de 1..10/0..10 ou quadro sem epoch não viram
        // tarja de alarme pela metade.
        if (hasRainAlarm(event)) {
            data.alarm = true;
            data.alarmRainNow = event.rainAlarmRainNow;
            data.alarmPartial = event.rainAlarmPartial;
            data.alarmDistanceKm = event.rainAlarmDistanceKm;
            data.alarmSpeedKmh = event.rainAlarmSpeedKmh;
            data.alarmPeakRateMmH = event.rainAlarmPeakRateMmH;
            data.alarmIntensityScore = event.rainAlarmIntensityScore;
            data.alarmAreaScore = event.rainAlarmAreaScore;
            data.alarmEtaMinutes = event.rainAlarmEtaMinutes;
            data.alarmDirection = event.rainAlarmDirection;
            data.alarmMotionDirection =
                    event.rainAlarmMotionDirection;
            data.alarmFrameAtEpochMs = event.rainAlarmFrameAtEpochMs;
        }
        // Ticker da chuva inteiro: weather do mesmo cartão +
        // análise IA do evento (o cache do Argos não existe
        // neste processo; sem isto o L perdia temperatura,
        // sensação e análise que a tarja normal mostra).
        data.briefing = event.rainBriefing;
        data.weather = hasRealWeather(event)
                ? weatherFields(event) : null;
        return data;
    }

    /**
     * true quando algum campo weather* carrega dado real do
     * Summary horário. Tudo nos defaults de ausência = o
     * remetente não tinha boletim neste cartão.
     */
    static boolean hasRealWeather(ArgosProtocol.Event event) {
        return !event.weatherTemperature.isEmpty()
                || !event.weatherCondition.isEmpty()
                || !event.weatherHumidity.isEmpty()
                || !event.weatherWind.isEmpty()
                || !event.weatherTiming.isEmpty()
                || !event.weatherTemperatureValue.isEmpty()
                || !event.weatherFeelsValue.isEmpty()
                || !event.weatherConditionKey.isEmpty()
                || event.weatherExpiresEpochMs > 0
                || event.weatherGeneratedAtEpochMs > 0
                || event.weatherReferenceAtEpochMs > 0
                || event.weatherStormForecast;
    }

    /**
     * Dados de temperatura puros do SHOW_EVENT para
     * ArgosTarja.weather: os 16 campos weather* do Summary
     * horário, na mesma ordem do WeatherData do core, mais a
     * chuva do mesmo cartão aninhada (rain, null sem chuva
     * real). Valor curto ausente vira o marcador honesto do
     * core ("—", direção "N/D" — os defaults de null do
     * WeatherData dele), como o overlay desenha sem Summary;
     * texto longo ausente continua "".
     */
    static final class WeatherData {
        String temperature = "", condition = "", humidity = "";
        String wind = "", timing = "";
        String temperatureValue = "—", feelsValue = "—";
        String humidityValue = "—", windValue = "—";
        String gustValue = "—", windDirection = "N/D";
        String conditionKey = "";
        long expiresEpochMs, generatedAtEpochMs, referenceAtEpochMs;
        boolean stormForecast;
        String briefing = "", outlook = "", trend = "";
        /** Chuva real do mesmo cartão; null = sem chuva. */
        RainData rain;
    }

    /** Campos weather* puros, sem a chuva aninhada (a rota da
     *  chuva usa o mesmo mapeamento para o ticker dela). */
    private static WeatherData weatherFields(
            ArgosProtocol.Event event) {
        WeatherData data = new WeatherData();
        data.temperature = event.weatherTemperature;
        data.condition = event.weatherCondition;
        data.humidity = event.weatherHumidity;
        data.wind = event.weatherWind;
        data.timing = event.weatherTiming;
        data.temperatureValue = valueOrDash(
                event.weatherTemperatureValue);
        data.feelsValue = valueOrDash(event.weatherFeelsValue);
        data.humidityValue = valueOrDash(event.weatherHumidityValue);
        data.windValue = valueOrDash(event.weatherWindValue);
        data.gustValue = valueOrDash(event.weatherGustValue);
        data.windDirection = event.weatherWindDirection.isEmpty()
                ? "N/D" : event.weatherWindDirection;
        data.conditionKey = event.weatherConditionKey;
        data.expiresEpochMs = event.weatherExpiresEpochMs;
        data.generatedAtEpochMs = event.weatherGeneratedAtEpochMs;
        data.referenceAtEpochMs = event.weatherReferenceAtEpochMs;
        data.stormForecast = event.weatherStormForecast;
        data.briefing = event.weatherBriefing;
        data.outlook = event.weatherOutlook;
        data.trend = event.weatherTrend;
        return data;
    }

    static WeatherData weatherData(ArgosProtocol.Event event) {
        WeatherData data = weatherFields(event);
        // Chuva aninhada só com chuva real no protocolo: o
        // remetente monta o boletim a partir de rain(rain) e,
        // sem Summary de chuva, todos os campos rain* vêm nos
        // defaults de ausência. Sem sinal nenhum, rain fica
        // null — nunca um resumo seco inventado dos defaults
        // (o título do evento, "Temperatura", não é chuva).
        data.rain = hasRealRain(event) ? rainData(event) : null;
        return data;
    }

    private static String valueOrDash(String value) {
        return value == null || value.isEmpty() ? "—" : value;
    }

    /**
     * true quando algum campo rain* carrega dado real do
     * Summary de chuva (estado/nível/título/textos, líquido,
     * métricas finitas, minutos, validade). Tudo nos defaults
     * de ausência = o remetente não tinha chuva neste cartão.
     */
    /** Alarme da Liberdade válido no fio (tudo-ou-nada). */
    static boolean hasRainAlarm(ArgosProtocol.Event event) {
        return event.rainAlarm
                && event.rainAlarmIntensityScore >= 1
                && event.rainAlarmIntensityScore <= 10
                && event.rainAlarmAreaScore >= 0
                && event.rainAlarmAreaScore <= 10
                && event.rainAlarmFrameAtEpochMs > 0;
    }

    static boolean hasRealRain(ArgosProtocol.Event event) {
        return !event.rainState.isEmpty()
                || !event.rainLevel.isEmpty()
                || !event.rainTitle.isEmpty()
                || !event.rainDurationText.isEmpty()
                || !event.stopText.isEmpty()
                || event.rainLiquid
                || Double.isFinite(event.rainRateMmH)
                || Double.isFinite(event.rainAmountMm)
                || Double.isFinite(event.rainForecastRateMmH)
                || event.rainArrivalMinutes >= 0
                || event.rainEndMinutes >= 0
                || event.rainDurationMinutes >= 0
                || event.rainExpiresEpochMs > 0
                || hasRainAlarm(event);
    }

    /** Dados de storm puros do SHOW_EVENT para ArgosTarja.storm. */
    static final class StormData {
        String mode = "", title = "", stateUf = "", station = "";
        String models = "", severePotentialLabel = "", place = "";
        String movementText = "", radarSource = "";
        double latitude = Double.NaN, longitude = Double.NaN;
        double peakDbz = Double.NaN;
        long atEpochMs, previousAtEpochMs, startEpochMs, endEpochMs;
        int count = -1;
        boolean lightning, hailSignal, radarPresent;
    }

    static StormData stormData(ArgosProtocol.Event event) {
        StormData data = new StormData();
        String category = event.category == null ? ""
                : event.category.trim().toLowerCase(Locale.ROOT);
        // Argos antigo sem stormMode: a categoria diz a forma.
        data.mode = !event.stormMode.isEmpty() ? event.stormMode
                : "storm_observation".equals(category) ? "observed"
                : "forecast";
        data.title = !event.stormTitle.isEmpty() ? event.stormTitle
                : "storm_hail".equals(category)
                        ? "POSSIBILIDADE DE GRANIZO" : "POTENCIAL SEVERO";
        data.stateUf = event.stormStateUf;
        data.station = event.stormStation;
        data.models = !event.stormModels.isEmpty()
                ? event.stormModels : event.source;
        data.severePotentialLabel = event.stormSeverePotential;
        data.place = event.stormPlace;
        data.movementText = event.stormMovement;
        data.radarSource = event.stormRadarSource;
        data.latitude = event.originLatitude;
        data.longitude = event.originLongitude;
        data.peakDbz = event.stormPeakDbz;
        data.atEpochMs = event.issuedAtEpochMs;
        data.previousAtEpochMs = event.stormPreviousAtEpochMs;
        data.startEpochMs = event.stormStartEpochMs;
        data.endEpochMs = event.stormEndEpochMs;
        data.count = event.stormCount;
        data.lightning = event.stormLightning;
        data.hailSignal = event.stormHailSignal;
        data.radarPresent = event.stormRadarPresent;
        return data;
    }

    /**
     * Dados de mercado puros para o overload
     * ArgosTarja.marketHeadline(..., MarketData) do core novo
     * (tarjas vivas, Argos TV 1.0.228): o gráfico de área atrás
     * do título da tarja usa a série do dólar e a seta usa o
     * sinal do Brent — os valores NÃO são repetidos na tarja,
     * moram só nos cards da lateral. Ausente continua ausente
     * ("" / série vazia): item não reconhecido fica fora daqui
     * e continua desenhando no card da lateral como sempre.
     */
    static final class MarketDataData {
        String dollarValue = "", dollarChange = "";
        double[] dollarSeries = new double[0];
        String brentValue = "", brentChange = "";
        double[] brentSeries = new double[0];
        long asOfEpochMs;
        String source = "";
        /** Segmento de sessão do ticker normal; "" = ausente. */
        String context = "";
    }

    /**
     * Mapeia os itens Dólar/Brent do evento (arrays paralelos do
     * protocolo) para o MarketDataData puro. Identificação pelos
     * labels reais ("DÓLAR USD/BRL", "Dólar", "BRENT",
     * "Petróleo Brent"), tolerante a caixa/acento, sem inventar:
     * label sem correspondência fica fora; primeiro item de cada
     * ativo vence. Sem nenhum item reconhecível, null — o bridge
     * chama o marketHeadline anterior, comportamento intacto.
     */
    static MarketDataData marketData(ArgosProtocol.Event event) {
        if (event == null || !event.market.present) return null;
        ArgosProtocol.Market market = event.market;
        MarketDataData data = new MarketDataData();
        boolean foundDollar = false;
        boolean foundBrent = false;
        for (int i = 0; i < market.size(); i++) {
            String label = normalizeMarketLabel(market.labels.get(i));
            if (!foundDollar && isDollarLabel(label)) {
                foundDollar = true;
                data.dollarValue = market.values.get(i);
                data.dollarChange = market.changes.get(i);
                data.dollarSeries = toSeriesArray(market.series.get(i));
            } else if (!foundBrent && isBrentLabel(label)) {
                foundBrent = true;
                data.brentValue = market.values.get(i);
                data.brentChange = market.changes.get(i);
                data.brentSeries = toSeriesArray(market.series.get(i));
            }
        }
        if (!foundDollar && !foundBrent) return null;
        data.asOfEpochMs = market.asOfEpochMs;
        data.source = market.source;
        data.context = market.context;
        return data;
    }

    /** Label em caixa alta sem acento, para reconhecer o ativo. */
    static String normalizeMarketLabel(String label) {
        if (label == null) return "";
        String normalized = java.text.Normalizer.normalize(
                label.trim().toUpperCase(Locale.ROOT),
                java.text.Normalizer.Form.NFD);
        return normalized.replaceAll("\\p{M}", "");
    }

    private static boolean isDollarLabel(String normalizedLabel) {
        return normalizedLabel.contains("DOLAR")
                || normalizedLabel.contains("USD/BRL")
                || normalizedLabel.contains("USD BRL");
    }

    private static boolean isBrentLabel(String normalizedLabel) {
        return normalizedLabel.contains("BRENT");
    }

    private static double[] toSeriesArray(List<Double> series) {
        if (series == null || series.isEmpty()) return new double[0];
        double[] points = new double[series.size()];
        for (int i = 0; i < series.size(); i++) {
            points[i] = series.get(i);
        }
        return points;
    }

    /**
     * O mapa oficial entra na rota sísmica (seismic/regional, Brasil
     * incluído) e só com dado real: lat/lon em par ou mapJson, do
     * evento ou do companion (a página do companion desenha o mapa
     * dele). Rodada 1 era só na coluna do L efetivo; a rodada 2
     * libera também a tarja sobreposta (regional/Brasil em overlay):
     * o inset de 200x250 ancorado em MAP_RIGHT_EDGE acima da tarja,
     * igual ao overlay do Argos, e o recorte do painel garante que
     * só esse retângulo aparece sobre o vídeo. Por isso
     * effectiveSqueeze não barra mais — ele só decide a geometria
     * (coluna x inset), que é do painel. Civil/chuva/storm não usam
     * este mapa (radar é wantsRadarInset). Sem dado, sem mapa
     * inventado: a coluna de texto diagramada continua — e uma
     * falha de rede do mapa (satélite/ShakeMap) nunca apaga o mapa
     * bom: quem garante o last-good é o MapInset do core, que só
     * troca o desenho por um melhor.
     */
    static boolean wantsOfficialMap(ArgosProtocol.Event event,
                                    boolean effectiveSqueeze) {
        if (event == null) return false;
        Route route = route(event);
        if (route == Route.SUMMARY) {
            // Resumo: o mapa oficial do core desenha a página
            // atual do resumo; entra só com dado real de alguma
            // página (lat/lon em par ou mapJson do AlertCodec).
            for (AlertData alert : summaryAlerts(event)) {
                if (located(alert.originLatitude,
                                alert.originLongitude)
                        || !alert.mapJson.isEmpty()
                        || (alert.companion != null
                                && (located(
                                        alert.companion.originLatitude,
                                        alert.companion.originLongitude)
                                || !alert.companion.mapJson
                                        .isEmpty()))) {
                    return true;
                }
            }
            return false;
        }
        if (route != Route.SEISMIC && route != Route.BRAZIL
                && route != Route.REGIONAL) {
            return false;
        }
        return located(event.originLatitude, event.originLongitude)
                || !event.mapJson.isEmpty()
                || located(event.companionOriginLatitude,
                        event.companionOriginLongitude)
                || !event.companionMapJson.isEmpty();
    }

    /**
     * O inset de radar entra com framePresent saneado no meta:
     * civil (severo/extremo) na lateral do L efetivo e, rebaixado
     * para sobreposto pelo ajuste local, como inset acima da tarja
     * — idem regional/Brasil sobreposto. Tudo em L no host
     * (2026-12-18): storm/chuva/temperatura/regional/Brasil
     * recolhem como todo o resto; sobreposto só com o toggle
     * local do usuário desligado. effectiveSqueeze não
     * barra nenhuma: só muda a geometria do recorte no painel.
     * Chuva e temperatura são a exceção do frame tardio: o
     * frame vem do supplier vivo do Argos e pode chegar depois
     * do SHOW_EVENT, então frameExpected (sem meta ainda) já
     * reserva o inset com o texto de reserva do core — sem
     * frame real, nenhum meta é inventado, e o EVENT_FRAME
     * tardio traz fonte/asOf reais. O remetente marca
     * frameExpected no boletim de temperatura com a mesma
     * regra da chuva (supplier vivo com frame ou busca em
     * andamento), então weather segue exatamente a regra da
     * chuva aqui. Sem meta nem expectativa, sem inset: civil
     * volta à coluna de texto, storm/chuva/temperatura à tarja
     * de sempre. Rotas sísmicas nunca recebem frame de radar.
     * Mercado também não: marketHeadline é mapSpace 0 sempre,
     * mesmo se um frameMeta/frameExpected vier no evento — a
     * lateral é dos cards, sem inset por cima deles.
     */
    static boolean wantsRadarInset(ArgosProtocol.Event event,
                                   boolean effectiveSqueeze) {
        if (event == null) return false;
        Route route = route(event);
        if (route == Route.ENTRANCE_RAIN
                || route == Route.ENTRANCE_WEATHER
                // CGE (foto 2026-12-24 19:17): sem isto o bridge
                // criava a tarja CGE sem reserva do core e a
                // lateral caia no placeholder preto do host ate o
                // frame tardio chegar. Com frameExpected/meta, o
                // inset e do core (placeholder premium dele) e o
                // frame entra por setMapFrame, como chuva.
                || route == Route.CGE) {
            return event.frameMeta.present || event.frameExpected;
        }
        if (route == Route.INFO) {
            // Satélite: frame real (meta) ou esperado reserva o
            // inset na lateral; quem desenha é o host (sem
            // fachada info no core, o Handle de entrada não
            // aceita setMapFrame). Demais info: sem inset.
            return "satellite".equals(infoKind(event))
                    && (event.frameMeta.present
                            || event.frameExpected);
        }
        if (!event.frameMeta.present) return false;
        return route == Route.ENTRANCE_CIVIL_SEVERE
                || route == Route.ENTRANCE_CIVIL_EXTREME
                || route == Route.ENTRANCE_STORM;
    }

    /** true quando algum inset (mapa oficial ou radar) reserva área. */
    static boolean wantsInset(ArgosProtocol.Event event,
                              boolean effectiveSqueeze) {
        return route(event) == Route.CGE || wantsOfficialMap(event, effectiveSqueeze)
                || wantsRadarInset(event, effectiveSqueeze);
    }

    /**
     * Entrega o frame tardio à apresentação, se houver core para
     * desenhá-lo. Sem apresentação (stub/reserva) ou em falha do
     * core, false — o painel descarta o frame novo e mantém o bom,
     * nunca apaga o inset por uma entrega que falhou.
     */
    static boolean setRadarFrame(Presentation presentation, Bitmap bitmap,
                                 ArgosProtocol.FrameMeta meta) {
        if (presentation == null || bitmap == null || meta == null
                || !meta.present) {
            return false;
        }
        try {
            return ArgosTarjaBridge.setRadarFrame(
                    presentation, bitmap, meta);
        } catch (RuntimeException | LinkageError failure) {
            Log.w(TAG, "frame de radar recusado pelo core: "
                    + failure.getClass().getSimpleName());
            return false;
        }
    }

    /**
     * Entrega a sequencia animada completa a apresentacao, se
     * houver core para desenha-la. Sem apresentacao ou em falha
     * do core, false -- o painel mantem o frame bom e recicla a
     * sequencia recusada, nunca apaga o inset por entrega falha.
     * O bridge real entrega a sequencia ao core
     * (Handle.setMapSequence, pin aguardando merge); sem core,
     * vale a reserva do frame mais novo do adapter.
     */
    static boolean setMapSequence(Presentation presentation,
            List<ArgosMapSequenceAssembler.Frame<Bitmap>> frames) {
        if (presentation == null || frames == null
                || frames.isEmpty()) {
            return false;
        }
        try {
            return ArgosTarjaBridge.setMapSequence(
                    presentation, frames);
        } catch (RuntimeException | LinkageError failure) {
            Log.w(TAG, "sequencia do mapa recusada pelo core: "
                    + failure.getClass().getSimpleName());
            return false;
        }
    }

    private static boolean located(double latitude, double longitude) {
        return Double.isFinite(latitude) && Double.isFinite(longitude);
    }

    /**
     * Cria a apresentação oficial do evento, ou null sem core, sem
     * rota oficial ou em falha — o chamador desenha a reserva da
     * Fase 0. Todo o conteúdo — sísmico e
     * civil/chuva/temperatura/storm/mercado — é a tarja pronta
     * do core;
     * nada é redesenhado pelo host.
     * Nunca lança: tarja quebrada não derruba o canal nem vira faixa
     * em branco com ack de exibindo.
     */
    static Presentation create(Context context, ArgosProtocol.Event event) {
        return create(context, event, false);
    }

    /**
     * Idem, sabendo se o L vai recolher de verdade (tudo em L
     * no host + ajuste local ligado): a geometria do inset (coluna do
     * L x acima da tarja sobreposta) depende disso, a reserva da
     * área (mapSpace) não — mapa oficial e radar entram nos dois.
     */
    static Presentation create(Context context, ArgosProtocol.Event event,
                               boolean effectiveSqueeze) {
        if (!available() || route(event) == Route.NONE) return null;
        try {
            return ArgosTarjaBridge.create(context, event,
                    effectiveSqueeze);
        } catch (RuntimeException | LinkageError failure) {
            Log.w(TAG, "tarja oficial indisponível, usando reserva: "
                    + failure.getClass().getSimpleName()
                    + (failure.getMessage() == null
                            ? "" : ": " + failure.getMessage()));
            return null;
        }
    }
}
