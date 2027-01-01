package br.com.mosaicotv.mobile;

/**
 * Decisões puras da atualização do Mosaico Mobile (beta25).
 * A comparação antiga era só igualdade de tag: se a release
 * mais nova do celular ficasse fora das 30 releases padrão da
 * API do GitHub (as releases da TV empurram as do celular para
 * trás) ou se o aparelho já estivesse numa beta mais nova que
 * a publicada, o botão Atualizar oferecia baixar a mesma
 * versão ou até voltar para uma antiga. Agora a oferta só
 * existe quando o número da beta publicada é maior que o da
 * instalada, e a busca pede a página cheia de releases.
 *
 * Classe pura, testável sem Android; quem baixa e instala é a
 * MobileMainActivity.
 */
final class MobileUpdateLogic {

    /** Releases pedidas por página: a página cheia da API. */
    static final int RELEASES_PER_PAGE = 100;

    private MobileUpdateLogic() {}

    /**
     * Número da beta de uma tag de release do celular
     * ("mosaico-mobile-v1.0.0-beta25" vira 25) ou de um nome
     * de versão instalado ("1.0.0-beta25" vira 25). Sem número
     * de beta legível devolve -1, e -1 nunca é oferta.
     */
    static int betaNumber(String tagOrVersion) {
        if (tagOrVersion == null) return -1;
        int marker = tagOrVersion.lastIndexOf("beta");
        if (marker < 0) return -1;
        int start = marker + "beta".length();
        int end = start;
        while (end < tagOrVersion.length()
                && Character.isDigit(tagOrVersion.charAt(end))) {
            end++;
        }
        if (end == start) return -1;
        try {
            return Integer.parseInt(
                    tagOrVersion.substring(start, end));
        } catch (NumberFormatException overflow) {
            return -1;
        }
    }

    /** Só oferece atualização quando a publicada é mais nova. */
    static boolean updateAvailable(String releaseTag,
                                   String installedVersion) {
        int published = betaNumber(releaseTag);
        int installed = betaNumber(installedVersion);
        return published > 0 && installed > 0
                && published > installed;
    }
}
