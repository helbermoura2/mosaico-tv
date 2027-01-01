package br.com.mosaicotv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

/**
 * Controle do canal de teste YouTube (beta127): na TN em tela
 * cheia quem manda é o Mosaico, igual a qualquer canal. Regressão
 * dos dois defeitos provados pelo Helber na beta126: OK não
 * mostrava o display/menu do Mosaico (a tecla ia para a página) e
 * Voltar caía na home do YouTube e depois tela preta só com áudio
 * (a tecla navegava na página em vez de sair da rota).
 *
 * Códigos de android.view.KeyEvent como inteiros, iguais aos da
 * classe pura.
 */
public class YouTubeChannelKeysTest {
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
        assertEquals(YouTubeChannelKeys.Action.OPEN_MENU,
                YouTubeChannelKeys.forKey(DPAD_CENTER));
        assertEquals(YouTubeChannelKeys.Action.OPEN_MENU,
                YouTubeChannelKeys.forKey(ENTER));
        assertEquals(YouTubeChannelKeys.Action.OPEN_MENU,
                YouTubeChannelKeys.forKey(NUMPAD_ENTER));
        assertEquals(YouTubeChannelKeys.Action.OPEN_MENU,
                YouTubeChannelKeys.forKey(MENU));
        assertEquals(YouTubeChannelKeys.Action.OPEN_MENU,
                YouTubeChannelKeys.forKey(DPAD_DOWN));
        assertTrue(YouTubeChannelKeys.isMosaicKey(DPAD_CENTER));
    }

    @Test public void backExitsChannelRouteNeverPage() {
        // Voltar sai da rota (Canais 3 colunas ou mosaico); nunca é
        // navegação na página do YouTube.
        assertEquals(YouTubeChannelKeys.Action.EXIT_CHANNEL,
                YouTubeChannelKeys.forKey(BACK));
        assertTrue(YouTubeChannelKeys.isMosaicKey(BACK));
    }

    @Test public void lateralArrowsAndChannelKeysSwitchChannel() {
        assertEquals(YouTubeChannelKeys.Action.CHANNEL_PREVIOUS,
                YouTubeChannelKeys.forKey(DPAD_LEFT));
        assertEquals(YouTubeChannelKeys.Action.CHANNEL_NEXT,
                YouTubeChannelKeys.forKey(DPAD_RIGHT));
        assertEquals(YouTubeChannelKeys.Action.CHANNEL_NEXT,
                YouTubeChannelKeys.forKey(CHANNEL_UP));
        assertEquals(YouTubeChannelKeys.Action.CHANNEL_PREVIOUS,
                YouTubeChannelKeys.forKey(CHANNEL_DOWN));
    }

    @Test public void upOpensQuickChannelsLikeAnyChannel() {
        assertEquals(YouTubeChannelKeys.Action.QUICK_CHANNELS,
                YouTubeChannelKeys.forKey(DPAD_UP));
    }

    @Test public void otherKeysStayWithPageOrSystem() {
        assertEquals(YouTubeChannelKeys.Action.PAGE,
                YouTubeChannelKeys.forKey(VOLUME_UP));
        assertEquals(YouTubeChannelKeys.Action.PAGE,
                YouTubeChannelKeys.forKey(VOLUME_DOWN));
        assertEquals(YouTubeChannelKeys.Action.PAGE,
                YouTubeChannelKeys.forKey(MEDIA_PLAY_PAUSE));
        assertFalse(YouTubeChannelKeys.isMosaicKey(VOLUME_UP));
    }

    // beta158 (regressão do Helber na beta157: Voltar dentro
    // do YouTube caía na home do Mosaico): Voltar navega no
    // histórico da página — filme, mini e busca — e só sai
    // na raiz, quando a página pede. Substitui a saída
    // direta da beta130.
    @Test public void backWhileWatchingFilmNavigatesInPage() {
        assertEquals(YouTubeChannelKeys.BackAction.PAGE,
                YouTubeChannelKeys.backAction(false, true, false));
    }

    @Test public void backInMiniPlayerNavigatesInPage() {
        assertEquals(YouTubeChannelKeys.BackAction.PAGE,
                YouTubeChannelKeys.backAction(true, false, false));
        assertEquals(YouTubeChannelKeys.BackAction.PAGE,
                YouTubeChannelKeys.backAction(true, true, false));
    }

    @Test public void backBrowsingPageNavigatesInPage() {
        assertEquals(YouTubeChannelKeys.BackAction.PAGE,
                YouTubeChannelKeys.backAction(false, false, false));
    }

    @Test public void backInChannelModeAlwaysExitsRoute() {
        assertEquals(YouTubeChannelKeys.BackAction.EXIT,
                YouTubeChannelKeys.backAction(true, true, true));
        assertEquals(YouTubeChannelKeys.BackAction.EXIT,
                YouTubeChannelKeys.backAction(false, false, true));
    }
}
