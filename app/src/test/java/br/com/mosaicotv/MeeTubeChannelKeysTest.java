package br.com.mosaicotv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Controle do canal de teste MeeTube (beta127): na TN em tela
 * cheia quem manda é o Mosaico, igual a qualquer canal. Regressão
 * dos dois defeitos provados pelo Helber na beta126: OK não
 * mostrava o display/menu do Mosaico (a tecla ia para a página) e
 * Voltar caía na home do MeeTube e depois tela preta só com áudio
 * (a tecla navegava na página em vez de sair da rota).
 *
 * Códigos de android.view.KeyEvent como inteiros, iguais aos da
 * classe pura.
 */
public class MeeTubeChannelKeysTest {
    private static final int BACK = 4;
    private static final int DPAD_UP = 19;
    private static final int DPAD_DOWN = 20;
    private static final int DPAD_LEFT = 21;
    private static final int DPAD_RIGHT = 22;
    private static final int DPAD_CENTER = 23;
    private static final int VOLUME_UP = 24;
    private static final int VOLUME_DOWN = 25;
    private static final int ENTER = 66;
    private static final int MENU = 82;
    private static final int MEDIA_PLAY_PAUSE = 85;
    private static final int NUMPAD_ENTER = 160;
    private static final int CHANNEL_UP = 166;
    private static final int CHANNEL_DOWN = 167;

    @Test public void okOpensMosaicChannelMenu() {
        assertEquals(MeeTubeChannelKeys.Action.OPEN_MENU,
                MeeTubeChannelKeys.forKey(DPAD_CENTER));
        assertEquals(MeeTubeChannelKeys.Action.OPEN_MENU,
                MeeTubeChannelKeys.forKey(ENTER));
        assertEquals(MeeTubeChannelKeys.Action.OPEN_MENU,
                MeeTubeChannelKeys.forKey(NUMPAD_ENTER));
        assertEquals(MeeTubeChannelKeys.Action.OPEN_MENU,
                MeeTubeChannelKeys.forKey(MENU));
        assertEquals(MeeTubeChannelKeys.Action.OPEN_MENU,
                MeeTubeChannelKeys.forKey(DPAD_DOWN));
        assertTrue(MeeTubeChannelKeys.isMosaicKey(DPAD_CENTER));
    }

    @Test public void backExitsChannelRouteNeverPage() {
        // Voltar sai da rota (Canais 3 colunas ou mosaico); nunca é
        // navegação na página do MeeTube.
        assertEquals(MeeTubeChannelKeys.Action.EXIT_CHANNEL,
                MeeTubeChannelKeys.forKey(BACK));
        assertTrue(MeeTubeChannelKeys.isMosaicKey(BACK));
    }

    @Test public void lateralArrowsAndChannelKeysSwitchChannel() {
        assertEquals(MeeTubeChannelKeys.Action.CHANNEL_PREVIOUS,
                MeeTubeChannelKeys.forKey(DPAD_LEFT));
        assertEquals(MeeTubeChannelKeys.Action.CHANNEL_NEXT,
                MeeTubeChannelKeys.forKey(DPAD_RIGHT));
        assertEquals(MeeTubeChannelKeys.Action.CHANNEL_NEXT,
                MeeTubeChannelKeys.forKey(CHANNEL_UP));
        assertEquals(MeeTubeChannelKeys.Action.CHANNEL_PREVIOUS,
                MeeTubeChannelKeys.forKey(CHANNEL_DOWN));
    }

    @Test public void upOpensQuickChannelsLikeAnyChannel() {
        assertEquals(MeeTubeChannelKeys.Action.QUICK_CHANNELS,
                MeeTubeChannelKeys.forKey(DPAD_UP));
    }

    @Test public void otherKeysStayWithPageOrSystem() {
        assertEquals(MeeTubeChannelKeys.Action.PAGE,
                MeeTubeChannelKeys.forKey(VOLUME_UP));
        assertEquals(MeeTubeChannelKeys.Action.PAGE,
                MeeTubeChannelKeys.forKey(VOLUME_DOWN));
        assertEquals(MeeTubeChannelKeys.Action.PAGE,
                MeeTubeChannelKeys.forKey(MEDIA_PLAY_PAUSE));
        assertFalse(MeeTubeChannelKeys.isMosaicKey(VOLUME_UP));
    }

    // beta158 (regressão do Helber na beta157: Voltar dentro
    // do MeeTube caía na home do Mosaico): Voltar navega no
    // histórico da página — filme, mini e busca — e só sai
    // na raiz, quando a página pede. Substitui a saída
    // direta da beta130.
    @Test public void backWhileWatchingFilmNavigatesInPage() {
        assertEquals(MeeTubeChannelKeys.BackAction.PAGE,
                MeeTubeChannelKeys.backAction(false, true, false));
    }

    @Test public void backInMiniPlayerNavigatesInPage() {
        assertEquals(MeeTubeChannelKeys.BackAction.PAGE,
                MeeTubeChannelKeys.backAction(true, false, false));
        assertEquals(MeeTubeChannelKeys.BackAction.PAGE,
                MeeTubeChannelKeys.backAction(true, true, false));
    }

    @Test public void backBrowsingPageNavigatesInPage() {
        assertEquals(MeeTubeChannelKeys.BackAction.PAGE,
                MeeTubeChannelKeys.backAction(false, false, false));
    }

    @Test public void backInChannelModeAlwaysExitsRoute() {
        assertEquals(MeeTubeChannelKeys.BackAction.EXIT,
                MeeTubeChannelKeys.backAction(true, true, true));
        assertEquals(MeeTubeChannelKeys.BackAction.EXIT,
                MeeTubeChannelKeys.backAction(false, false, true));
    }
}
