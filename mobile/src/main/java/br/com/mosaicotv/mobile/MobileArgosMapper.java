package br.com.mosaicotv.mobile;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Mapeamento puro aviso -> o que a tela desenha: rótulos da
 * reserva (MobileArgosOverlay) e da coluna do L em pé para o
 * conjunto inteiro de categorias da TV (beta14). A rota da tarja
 * oficial é a do adapter da TV (TvArgosBridge); aqui só o texto
 * fiel da reserva. Só dado real do evento: campo ausente some da
 * linha, nunca vira número inventado.
 */
final class MobileArgosMapper {
    enum Route { SEISMIC, BRAZIL, TSUNAMI, GENERIC }

    /** Categoria efetiva: a da TV quando veio, senão a legada. */
    static String category(MobileArgosEvent e) {
        return MobileArgosProtocol.legacyCategory(e);
    }

    static final int ACCENT_RED = 0xFFE5243B;
    static final int ACCENT_AMBER = 0xFFE68A00;
    static final TimeZone BRASILIA = TimeZone.getTimeZone("America/Sao_Paulo");
    private static final Locale PT_BR = new Locale("pt", "BR");

    private MobileArgosMapper() {
    }

    static Route route(MobileArgosEvent e) {
        if (e.isTsunami()) return Route.TSUNAMI;
        if (!e.isSeismic()) return Route.GENERIC;
        if (e.isBrazil()
                || "brazil_earthquake".equals(category(e))) {
            return Route.BRAZIL;
        }
        return Route.SEISMIC;
    }

    static boolean severe(MobileArgosEvent e) {
        return e.isTsunami()
                || MobileArgosProtocol.isSevereCategory(
                        category(e), e.severity)
                || (Double.isFinite(e.magnitude) && e.magnitude >= 6.0);
    }

    /** "M6,1" no padrão do Argos (vírgula decimal); vazio sem magnitude real. */
    static String magnitudeLabel(double magnitude) {
        if (!Double.isFinite(magnitude)) return "";
        return String.format(PT_BR, "M%.1f", magnitude);
    }

    static String severityLabel(MobileArgosEvent e) {
        if (e.isTsunami()) return "TSUNAMI";
        switch (category(e)) {
            case "civil_defense":
            case "civil_replay":
                return "Extreme".equalsIgnoreCase(e.severity)
                        ? "ALERTA EXTREMO" : "ALERTA SEVERO";
            case "civil_phone":
            case "civil_phone_replay":
                return "Extreme".equalsIgnoreCase(e.severity)
                        ? "ALERTA EXTREMO · CELULAR"
                        : "ALERTA SEVERO · CELULAR";
            case "cge":
                return "CGE SÃO PAULO";
            case "rain":
                return "CHUVA";
            case "weather":
            case "temperature":
            case "temperatura":
            case "heat":
                return "TEMPERATURA";
            case "daily_weather":
                return "PREVISÃO DO DIA";
            case "storm_hail":
                return "GRANIZO";
            case "storm_potential":
                return "POTENCIAL SEVERO";
            case "storm_observation":
                return "TEMPESTADE";
            case "market":
                return "COTAÇÕES";
            case "market_pending":
                return "COTAÇÕES";
            case "summary":
                return "RESUMO DO DIA";
            case "satellite":
                return "SATÉLITE";
            case "voice":
                return "CONSULTA POR VOZ";
            case "regional_earthquake":
                return "SISMO REGIONAL";
            case "breaking_news":
                return "BREAKING NEWS";
            default:
                break;
        }
        if ("daily".equals(e.kind)) return "RESUMO DIÁRIO";
        String mag = magnitudeLabel(e.magnitude);
        if (e.isBrazil()) return mag.isEmpty() ? "SISMO NO BRASIL" : "SISMO " + mag + " · BRASIL";
        return mag.isEmpty() ? "SISMO" : "SISMO " + mag;
    }

    static String sourceLabel(MobileArgosEvent e) {
        String via = MobileArgosEvent.ORIGIN_ARGOS_APP.equals(e.origin)
                ? "ARGOS ORBIS · CELULAR" : "ARGOS ORBIS";
        return e.source.isEmpty() ? via : via + " · " + e.source.toUpperCase(PT_BR);
    }

    static String timeLabel(long epochMs) {
        if (epochMs <= 0) return "";
        SimpleDateFormat format = new SimpleDateFormat("HH:mm", PT_BR);
        format.setTimeZone(BRASILIA);
        return format.format(new Date(epochMs)) + " (Brasília)";
    }

    static String metaLine(MobileArgosEvent e) {
        List<String> parts = new ArrayList<>();
        if (Double.isFinite(e.depthKm)) {
            parts.add(String.format(PT_BR, "Prof. %.0f km", e.depthKm));
        }
        String time = timeLabel(e.eventTimeEpochMs);
        if (!time.isEmpty()) parts.add(time);
        if (e.located()) {
            parts.add(String.format(PT_BR, "%.2f°, %.2f°", e.latitude, e.longitude));
        }
        return join(parts, " · ");
    }

    static String detailText(MobileArgosEvent e) {
        List<String> parts = new ArrayList<>();
        addIf(parts, e.detail);
        addIf(parts, e.tsunamiSummary);
        addIf(parts, e.populationSummary);
        addIf(parts, e.nearbySummary);
        addIf(parts, e.feltSummary);
        if (!e.targetArea.isEmpty() && !e.detail.contains(e.targetArea)) {
            parts.add("Área: " + e.targetArea);
        }
        return join(parts, " · ");
    }

    static MobileArgosOverlay.Alert toOverlayAlert(MobileArgosEvent e) {
        return new MobileArgosOverlay.Alert(
                severityLabel(e), sourceLabel(e), e.title,
                detailText(e), metaLine(e),
                severe(e) ? ACCENT_RED : ACCENT_AMBER);
    }

    /** Proporção oficial da tarja do core: 960 de largura virtual. */
    static final float TARJA_VIRTUAL_WIDTH = 960f;
    /** Teto da faixa inferior: o vídeo nunca fica com menos da metade da tela. */
    static final float MAX_BAND_FRACTION = 0.45f;

    /**
     * Altura da faixa inferior (tarja). Oficial: largura total na
     * proporção 960 x altura virtual do core, sem distorcer; reserva:
     * a altura fixa de antes (em pé) ou o rodapé do L (deitado).
     */
    static int bandHeight(int w, int h, boolean landscape, float officialVirtualHeight,
                          int fallbackLandscapeMin, int fallbackPortrait) {
        if (w <= 0 || h <= 0) return 0;
        int band;
        if (officialVirtualHeight > 0f) {
            band = Math.round(w * officialVirtualHeight / TARJA_VIRTUAL_WIDTH);
        } else if (landscape) {
            band = Math.max(fallbackLandscapeMin, Math.round(
                    h * (1f - MobileArgosOverlay.LANDSCAPE_VIDEO_HEIGHT_FRACTION)));
        } else {
            band = fallbackPortrait;
        }
        return Math.max(1, Math.min(band, Math.round(h * MAX_BAND_FRACTION)));
    }

    /** Largura do palco de vídeo no L deitado (resto é DETALHES). */
    static int stageVideoWidth(int w) {
        return Math.round(w * MobileArgosOverlay.LANDSCAPE_VIDEO_WIDTH_FRACTION);
    }

    /**
     * L em pé, adaptado ao celular: vídeo recolhido à esquerda com
     * 70% da largura do palco (altura do palco mantida, legível),
     * coluna DETALHES nos 30% da direita e tarja inteira embaixo
     * dos dois, igual ao desenho do L da TV.
     */
    static int portraitVideoWidth(int stageWidth) {
        return Math.round(stageWidth
                * MobileArgosOverlay.PORTRAIT_VIDEO_WIDTH_FRACTION);
    }

    static int portraitColumnWidth(int stageWidth) {
        return stageWidth - portraitVideoWidth(stageWidth);
    }

    /**
     * Altura da grade no L em pé (beta25, fotos do Helber em
     * 2027-01-01: quadras enormes pretas com o vídeo em faixa):
     * a grade recolhia só na largura (70%) e herdava a altura
     * inteira da tela com o L aberto, então cada quadra ficava
     * muito mais alta que larga e o vídeo 16:9 virava uma faixa
     * no meio do preto. No L em pé as quadras visíveis empilham
     * numa coluna só, cada uma com a largura do vídeo recolhido
     * e altura 16:9 exata; a altura da grade é a soma delas,
     * nunca maior que a zona acima da tarja (tela curta corta a
     * soma, e aí quem sobra é faixa mínima, não quadra gigante).
     * O espaço que sobra na zona fica preto OLED em volta da
     * grade centrada, com a coluna DETALHES e a tarja inteiras
     * nos lugares de sempre — nada sobre Canais, que continua
     * escondido enquanto o L está na tela.
     */
    static int portraitMosaicHeight(int videoWidth,
                                    int visibleTiles,
                                    int zoneHeight) {
        if (videoWidth <= 0 || visibleTiles <= 0
                || zoneHeight <= 0) return 0;
        int tileHeight = Math.round(videoWidth * 9f / 16f);
        int stacked = tileHeight * Math.min(visibleTiles, 4);
        return Math.max(1, Math.min(stacked, zoneHeight));
    }

    /** Quadras visíveis que empilham no L em pé. */
    static int portraitVisibleTiles(int mode, int expandedSlot) {
        if (expandedSlot >= 0) return 1;
        return Math.max(1, Math.min(mode, 4));
    }

    private static void addIf(List<String> parts, String value) {
        if (value != null && !value.trim().isEmpty() && !parts.contains(value.trim())) {
            parts.add(value.trim());
        }
    }

    private static String join(List<String> parts, String separator) {
        StringBuilder out = new StringBuilder();
        for (String part : parts) {
            if (out.length() > 0) out.append(separator);
            out.append(part);
        }
        return out.toString();
    }
}
