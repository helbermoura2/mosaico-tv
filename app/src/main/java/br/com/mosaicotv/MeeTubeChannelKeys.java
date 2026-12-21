package br.com.mosaicotv;

/**
 * Teclas do canal de teste MeeTube (TN em tela cheia, beta126;
 * correção da beta127 depois da prova do Helber no Stick).
 *
 * Na rota de canal o controle é do Mosaico, igual a qualquer canal
 * em tela cheia — não da página do MeeTube:
 *
 * - OK (e Menu/baixo) abre o menu do canal do Mosaico, com a
 *   identidade/display do canal. Antes o OK ia para a página e o
 *   display do Mosaico nunca aparecia.
 * - Voltar sai da rota direto para Canais (3 colunas) ou para o
 *   mosaico de onde a quadra foi expandida. Antes o Voltar era
 *   entregue à página, que navegava para a home dela (tela
 *   inicial do YouTube) e depois deixava tela preta só com áudio.
 * - Cima abre os canais rápidos, como em qualquer canal.
 * - Setas laterais e CH+/CH- trocam de canal (já era assim).
 * - O resto (volume, play/pause etc.) continua com a página/sistema.
 *
 * O botão YouTube da home não é canal: lá o controle continua
 * sendo da página do MeeTube, inclusive o Voltar navegando nela.
 *
 * Classe pura (códigos de tecla do Android como inteiros, sem
 * importar android.view.KeyEvent) para testar sem Android; quem
 * executa a ação é a MainActivity.dispatchKeyEvent.
 */
final class MeeTubeChannelKeys {
    enum Action {
        /** Entregar à página do MeeTube / caminho normal. */
        PAGE,
        CHANNEL_PREVIOUS,
        CHANNEL_NEXT,
        /** Menu do canal do Mosaico (display/opções). */
        OPEN_MENU,
        QUICK_CHANNELS,
        /** Sair da rota: Canais 3 colunas ou mosaico. */
        EXIT_CHANNEL
    }

    // Códigos de android.view.KeyEvent (valores estáveis da API).
    private static final int KEYCODE_BACK = 4;
    private static final int KEYCODE_DPAD_UP = 19;
    private static final int KEYCODE_DPAD_DOWN = 20;
    private static final int KEYCODE_DPAD_LEFT = 21;
    private static final int KEYCODE_DPAD_RIGHT = 22;
    private static final int KEYCODE_DPAD_CENTER = 23;
    private static final int KEYCODE_ENTER = 66;
    private static final int KEYCODE_MENU = 82;
    private static final int KEYCODE_NUMPAD_ENTER = 160;
    private static final int KEYCODE_CHANNEL_UP = 166;
    private static final int KEYCODE_CHANNEL_DOWN = 167;

    /** O que o Voltar faz com o MeeTube aberto (beta130). */
    enum BackAction {
        /** Mini player: voltar para a tela do vídeo (beta128,
         * aprovado pelo Helber — Play/Pause faz o mesmo). */
        RETURN_TO_VIDEO,
        /** Sair do MeeTube para a home do Mosaico (ou Canais/
         * mosaico no modo canal). */
        EXIT,
        /** Navegar dentro da página do MeeTube. */
        PAGE
    }

    private MeeTubeChannelKeys() {
    }

    /**
     * Voltar no botão YouTube da home (beta130, pedido do Helber
     * depois da prova da beta128): assistindo um filme em tela
     * cheia, o Voltar sai do MeeTube. Antes ele só minimizava
     * para o mini player e o Voltar seguinte voltava ao vídeo —
     * um loop sem saída pelo Voltar curto (só o longo saía).
     * Com o mini player aberto, o Voltar continua voltando para
     * a tela do vídeo, como ele aprovou; navegando na página
     * (sem vídeo em tela cheia nem mini), o Voltar navega nela
     * e na raiz ela pede para sair. Menu/painel aberto sobre o
     * filme não conta como tela cheia: a página fecha o menu.
     */
    static BackAction backAction(boolean miniPlayerActive,
                                 boolean watchingFullscreen,
                                 boolean channelMode) {
        if (channelMode) return BackAction.EXIT;
        if (miniPlayerActive) return BackAction.RETURN_TO_VIDEO;
        if (watchingFullscreen) return BackAction.EXIT;
        return BackAction.PAGE;
    }

    /** O que a tecla faz com o canal de teste em tela cheia. */
    static Action forKey(int keyCode) {
        switch (keyCode) {
            case KEYCODE_DPAD_LEFT:
            case KEYCODE_CHANNEL_DOWN:
                return Action.CHANNEL_PREVIOUS;
            case KEYCODE_DPAD_RIGHT:
            case KEYCODE_CHANNEL_UP:
                return Action.CHANNEL_NEXT;
            case KEYCODE_DPAD_CENTER:
            case KEYCODE_ENTER:
            case KEYCODE_NUMPAD_ENTER:
            case KEYCODE_MENU:
            case KEYCODE_DPAD_DOWN:
                return Action.OPEN_MENU;
            case KEYCODE_DPAD_UP:
                return Action.QUICK_CHANNELS;
            case KEYCODE_BACK:
                return Action.EXIT_CHANNEL;
            default:
                return Action.PAGE;
        }
    }

    /** true quando a tecla é do Mosaico e nunca chega à página. */
    static boolean isMosaicKey(int keyCode) {
        return forKey(keyCode) != Action.PAGE;
    }
}
