package br.com.mosaicotv;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Cinco canais de notícias do Irã (pedido do Helber, 2027-01-02), só sinal
 * oficial, lista por país "Irã" separada do Mundo 2 e da TV Aberta:
 * - Press TV (inglês), HispanTV (espanhol) e Iran International (persa):
 *   manifesto, variante e segmento provados ao vivo em 2027-01-02.
 * - IRINN e IRINN 2 (persa, Telewebion/IRIB): playlist oficial viva;
 *   segmento recusado (403) da máquina de auditoria — trial, prova de
 *   geo é o aparelho no Brasil, como Cubavisión.
 * Fora: Al-Alam (endpoint oficial 502) e Press TV French (variante 404).
 */
final class IranChannels {

    private IranChannels() {}

    /** Nomes aceitos da lista mundial iptv-org para o Irã: só estes cinco,
     *  nunca o país inteiro (religiosos/restreams sem procedência fora). */
    static final Set<String> ALLOWED_WORLD_NAMES = Collections.unmodifiableSet(
            new HashSet<>(Arrays.asList(
                    "press tv", "hispan tv", "hispantv",
                    "iran international", "irinn", "irinn 2")));

    static final List<NewsCatalog.Entry> CHANNELS = Collections.unmodifiableList(Arrays.asList(
            hls("IR:Press TV", "Press TV",
                    "https://live.presstv.co.uk/hls/presstv.m3u8"),
            hls("IR:HispanTV", "HispanTV",
                    "https://live.presstv.co.uk/hls/hispantv.m3u8"),
            hls("IR:Iran International", "Iran International",
                    "https://hlspackager.akamaized.net/live/DB/IRAN_INTERNATIONAL/HLS/IRAN_INTERNATIONAL.m3u8"),
            hls("IR:IRINN", "IRINN",
                    "https://ncdn.telewebion.ir/irinn/live/playlist.m3u8"),
            hls("IR:IRINN 2", "IRINN 2",
                    "https://ncdn.telewebion.ir/irinn2/live/playlist.m3u8")));

    private static NewsCatalog.Entry hls(String id, String name, String url) {
        return new NewsCatalog.Entry(id, name, "IR", "", "",
                Collections.singletonList(url), false, false);
    }
}
