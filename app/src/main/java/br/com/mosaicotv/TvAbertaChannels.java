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
 * Rotas, só sinal oficial, restream pirata nunca — a
 * transmissão dentro da quadra do mosaico 2/3/4, nunca só
 * página/vitrine (Helber, 2026-12-25: "quero que você pegue
 * as transmissões e coloque no mosaico", "pode pegar players
 * o que for preciso, procure todos lugares. Busque exaustivo
 * oficial"):
 * - Motor (YouTube/HLS): live oficial verificada no YouTube
 *   da emissora quando houver (SBT, Band Jornalismo, RedeTV!,
 *   TV Gazeta, TV Brasil) e HLS oficial aprovado (TV Cultura).
 * - Player oficial da emissora embutido na quadra: sem live
 *   direta verificada, o player da própria emissora
 *   (Globoplay, Bandplay, +SBT/ao vivo, RecordPlus, site da
 *   RedeTV!/Gazeta) toca dentro do quadrante, um por quadra,
 *   vídeo pronto enchendo a quadra sem vitrine em volta.
 *   Login gratuito/DRM são da emissora, dentro do player dela
 *   — nunca contornados. Prévia de Canais/home continua logo
 *   + status, sem WebView carregando; abrir/Retomar sintoniza
 *   na quadra preservando a composição do mosaico.
 *
 * A ordem é a da TV aberta que ele conhece. TV Aberta não
 * mistura: fora de Internacionais e das listas por país, só
 * Favoritos mistura se ele favoritar. No catálogo, as novas
 * entram com collection "tv-aberta" e official_page_url da
 * allowlist abaixo; sem isso no catálogo, a lista mostra só o
 * que o catálogo tiver — canal inventado nunca.
 */
final class TvAbertaChannels {
    // Player compartilhável fixo. Não libera o domínio no catálogo remoto.
    static final String BAND_EMBED =
            "https://www.vidks.net/player/vid/rede-bandeirantes.ks?share";
    static final String LIST_NAME = "TV Aberta";
    /** Status honesto da rota: página, sem prometer resolução/codec. */
    static final String PAGE_STATUS = "Player oficial da emissora";
    static final String PREVIEW_STATUS =
            "Ao vivo · abre no mosaico";

    /** Ids do catálogo na ordem da lista TV Aberta (SP · sem religiosos). */
    static final List<String> IDS = Collections.unmodifiableList(Arrays.asList(
            "BR:Globo",
            "BR:Band",
            "BR:SBT",
            "BR:Record",
            "BR:RedeTV",
            "BR:TV Gazeta",
            "BR:TV Cultura",
            "BR:TV Brasil",
            "BR:Record News",
            "BR:Jovem Pan News",
            "BR:Rede Brasil",
            "BR:ISTV",
            "BR:Rede NGT",
            "BR:Canal Gov",
            "BR:Canal Educação",
            "BR:TV Câmara",
            "BR:TV Senado"));

    private static final Set<String> ID_SET = new HashSet<>(IDS);

    /**
     * Canais abertos não-religiosos de São Paulo em HLS HTTPS direto
     * verificados ao vivo (H.264+AAC), mesclados sem duplicar caso
     * o catálogo remoto ainda não os publique.
     */
    private static final List<NewsCatalog.Entry> SP_EXTRA_HLS =
            Collections.unmodifiableList(Arrays.asList(
                    new NewsCatalog.Entry(
                            "BR:Rede Brasil", "Rede Brasil", "BR", "", "",
                            Collections.singletonList(
                                    "https://redebrasil.nuvemplay.live/hls/stream.m3u8"),
                            false, false, true, "", true),
                    new NewsCatalog.Entry(
                            "BR:ISTV", "ISTV", "BR", "", "",
                            Collections.singletonList(
                                    "https://stmv1.srvstm.com/sistema7933/sistema7933/playlist.m3u8"),
                            false, false, true, "", true),
                    new NewsCatalog.Entry(
                            "BR:Rede NGT", "Rede NGT", "BR", "", "",
                            Collections.singletonList(
                                    "https://isaocorp.cloudecast.com/ngt/index.m3u8"),
                            false, false, true, "", true),
                    new NewsCatalog.Entry(
                            "BR:Canal Educação", "Canal Educação", "BR", "", "",
                            Collections.singletonList(
                                    "https://canaleducacao-stream.ebc.com.br/index.m3u8"),
                            false, false, true, "", true)));

    static List<NewsCatalog.Entry> mergeSpChannels(List<NewsCatalog.Entry> base) {
        java.util.List<NewsCatalog.Entry> out = new java.util.ArrayList<>(
                base == null ? Collections.emptyList() : base);
        Set<String> present = new HashSet<>();
        for (NewsCatalog.Entry e : out) present.add(e.id);
        for (NewsCatalog.Entry extra : SP_EXTRA_HLS) {
            if (present.add(extra.id)) out.add(extra);
        }
        return Collections.unmodifiableList(out);
    }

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
            "play.redetvgo.com.br",
            "redetvgo.com.br",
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
        if ("BR:Globo".equals(catalogId))
            return allowedPageUrl(
                    "https://globoplay.globo.com/agora-na-tv/");
        if ("BR:Band".equals(catalogId))
            return allowedPageUrl("https://www.band.com.br/ao-vivo");
        if ("BR:RedeTV".equals(catalogId))
            return allowedPageUrl("https://play.redetvgo.com.br/");
        if ("BR:TV Gazeta".equals(catalogId))
            return allowedPageUrl("https://www.tvgazeta.com.br/aovivo/");
        if ("BR:TV Brasil".equals(catalogId))
            return allowedPageUrl("https://tvbrasil.ebc.com.br/webtv");
        if ("BR:TV Cultura".equals(catalogId))
            return allowedPageUrl("https://culturaplay.tvcultura.com.br"
                    + "/channels/14-01-tv-cultura-ao-vivo");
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
