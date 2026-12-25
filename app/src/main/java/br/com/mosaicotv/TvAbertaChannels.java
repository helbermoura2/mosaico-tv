package br.com.mosaicotv;

import java.net.URI;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * "TV Aberta" trial (2026-12-24, pedido do Helber: "Pode colocar
 * tudo"): lista separada com as emissoras abertas brasileiras,
 * sem misturar com as listas dele — só Favoritos mistura, se ele
 * favoritar (mesma regra do Mundo 2).
 *
 * Duas rotas, só sinal oficial, restream pirata nunca:
 * - Motor (MeeTube/HLS): TV Cultura (HLS oficial já no catálogo),
 *   TV Brasil, RedeTV! e TV Gazeta (live oficial no YouTube
 *   quando houver; sem live, página oficial da emissora).
 * - Página oficial embutida SÓ em tela cheia (login gratuito da
 *   própria emissora, anúncios dela ficam): Globo, Band, SBT e
 *   Record, e reserva de RedeTV/Gazeta/TV Brasil sem live.
 *   Nunca na quadra do mosaico 2/3/4 nem carregando na prévia
 *   de Canais/home (login, DRM e peso no Fire Stick de 2 GB):
 *   prévia é logo + "Página oficial · abre em tela cheia", e
 *   abrir/Retomar promove a tela cheia preservando a composição
 *   do mosaico. Uma página por vez, com o L por cima.
 *
 * A ordem é a da TV aberta que ele conhece. TV Aberta não
 * mistura: fora de Internacionais e das listas por país, só
 * Favoritos mistura se ele favoritar. No catálogo, as novas
 * entram com collection "tv-aberta" e official_page_url da
 * allowlist abaixo; sem isso no catálogo, a lista mostra só o
 * que o catálogo tiver — canal inventado nunca.
 */
final class TvAbertaChannels {
    static final String LIST_NAME = "TV Aberta";
    /** Status honesto da rota: página, sem prometer resolução/codec. */
    static final String PAGE_STATUS = "Página oficial · tela cheia";
    static final String PREVIEW_STATUS =
            "Página oficial · abre em tela cheia";

    /** Ids do catálogo na ordem da lista TV Aberta. */
    static final List<String> IDS = Collections.unmodifiableList(Arrays.asList(
            "BR:Globo",
            "BR:Band",
            "BR:SBT",
            "BR:Record",
            "BR:RedeTV",
            "BR:TV Gazeta",
            "BR:TV Cultura",
            "BR:TV Brasil"));

    private static final Set<String> ID_SET = new HashSet<>(IDS);

    /**
     * Hosts das páginas oficiais ao vivo. Allowlist fechada: o
     * catálogo remoto nunca aponta a WebView para outro domínio.
     * Login é sempre na página da própria emissora.
     */
    private static final Set<String> PAGE_HOSTS = new HashSet<>(Arrays.asList(
            "globoplay.globo.com",
            "www.band.com.br",
            "bandplay.com",
            "www.sbt.com.br",
            "mais.sbt.com.br",
            "recordplus.com",
            "redetv.uol.com.br",
            "www.redetv.uol.com.br",
            "www.tvgazeta.com.br",
            "tvbrasil.ebc.com.br",
            "culturaplay.tvcultura.com.br"));

    private TvAbertaChannels() {
    }

    /**
     * Página de AO VIVO oficial quando o catálogo só traz a home
     * do serviço: abrir direto no sinal, não na vitrine. Só host
     * da allowlist; sem mapeamento, vale a URL do catálogo.
     */
    static String livePageUrl(String catalogId, String catalogUrl) {
        if ("BR:SBT".equals(catalogId))
            return allowedPageUrl("https://www.sbt.com.br/ao-vivo");
        return allowedPageUrl(catalogUrl);
    }

    static boolean isTvAbertaId(String catalogId) {
        return catalogId != null && ID_SET.contains(catalogId);
    }

    /** Posição na lista TV Aberta, ou -1 fora dela. */
    static int orderOf(String catalogId) {
        return IDS.indexOf(catalogId);
    }

    /**
     * Página oficial válida: HTTPS, host na allowlist, sem
     * credencial embutida nem fragmento. Qualquer outra coisa
     * volta vazia — página fora da lista nunca abre.
     */
    static String allowedPageUrl(String value) {
        try {
            if (value == null || value.length() > 2048) return "";
            URI uri = URI.create(value);
            String host = uri.getHost();
            if (host == null) return "";
            return "https".equalsIgnoreCase(uri.getScheme())
                    && PAGE_HOSTS.contains(host.toLowerCase(Locale.ROOT))
                    && uri.getUserInfo() == null
                    && uri.getFragment() == null ? value : "";
        } catch (IllegalArgumentException e) {
            return "";
        }
    }

    /** Nome da fonte consistente em toda superfície. */
    static String sourceNameFor(String catalogId, String fallback) {
        return isTvAbertaId(catalogId) ? LIST_NAME : fallback;
    }

    /**
     * Navegação dentro da página oficial: só HTTPS (o login da
     * emissora redireciona para o SSO dela, outro host HTTPS).
     * intent:/file:/data:/http e qualquer outro esquema são
     * bloqueados — a página nunca sai para outro app nem lê
     * arquivo local.
     */
    static boolean allowedNavigationUrl(String value) {
        try {
            if (value == null || value.length() > 4096) return false;
            URI uri = URI.create(value);
            return "https".equalsIgnoreCase(uri.getScheme())
                    && uri.getHost() != null
                    && uri.getUserInfo() == null;
        } catch (IllegalArgumentException e) {
            return false;
        }
    }
}
