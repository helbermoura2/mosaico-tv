package br.com.mosaicotv;

/**
 * Saída garantida do Cobalt embutido (beta224, foto do Helber
 * em 2027-01-01: entrou no Cobalt na TV e o Voltar ficou preso
 * na interface do YouTube, sem caminho de volta para a home do
 * Mosaico). A interface do YouTube TV trata o Voltar curto como
 * navegação dela (fila, miniplayer e histórico nativos, que não
 * podem quebrar) e na raiz ela simplesmente não fecha a
 * activity — quem lançou foi o Mosaico, então quem garante a
 * saída é o Mosaico: segurar o Voltar fecha a activity do
 * Cobalt e devolve o controle para a home/mosaico/Canais de
 * onde ele foi aberto, pelo ciclo de vida que o host já trata.
 * Voltar curto nunca é consumido aqui: ele passa inteiro para
 * a interface do Cobalt, como sempre.
 *
 * Classe pura, testável sem Android; quem fecha é a
 * CobaltYouTubeActivity.
 */
final class CobaltExitLogic {

    /** Tempo segurando o Voltar para sair do Cobalt. */
    static final long LONG_BACK_MS = 800L;

    private CobaltExitLogic() {} /** beta229 TV: com o miniplayer aberto (Voltar curto), Play/Play-Pause e o outro botao que volta a tela cheia; fora do miniplayer essas teclas sao do Cobalt (pausar/retomar) e nunca sao roubadas. KeyEvent: ACTION_DOWN=0, KEYCODE_MEDIA_PLAY_PAUSE=85, KEYCODE_MEDIA_PLAY=126. */ static boolean shouldReturnFullscreen(boolean miniPlayerActive, int keyCode, int action) { return miniPlayerActive && action == 0 && (keyCode == 85 || keyCode == 126); }

    /**
     * true só no Voltar segurado: tecla Voltar, evento de
     * descida repetido pelo sistema (repeatCount maior que
     * zero prova que a tecla continua apertada, não é um toque
     * novo) e tempo de aperto maior ou igual ao limiar. Toque
     * curto, outra tecla e a soltura da tecla nunca saem por
     * aqui — a navegação nativa do Cobalt fica intacta.
     */
    static boolean shouldExitOnLongBack(boolean backKey,
                                        boolean actionDown,
                                        int repeatCount,
                                        long downTimeMs,
                                        long eventTimeMs) {
        return backKey && actionDown && repeatCount > 0
                && eventTimeMs - downTimeMs >= LONG_BACK_MS;
    }
}
