package br.com.mosaicotv.mobile;

/**
 * Ponte estática serviço -> Activity, como o ArgosEventBridge do :app.
 * O MobileArgosSinkService recebe do app Argos do celular; quem
 * desenha é a MobileMainActivity em primeiro plano, registrada aqui
 * em onStart e removida em onStop. Sem host (app em segundo plano),
 * o serviço responde not_watching e o Argos segue com a notificação
 * dele — o aviso nunca se perde. Conjunto inteiro da TV (beta14):
 * frame de radar/mapa tardio também atravessa por aqui, e o ack de
 * exibindo só sai do primeiro quadro de verdade em primeiro plano
 * (DoneListener.onShowing), igual à TV — é o sinal da narração
 * casada do Argos, nunca ack de aviso enfileirado ou invisível.
 */
final class MobileArgosBridge {
    enum ShowResult {
        SHOWING, QUEUED, DUPLICATE, EXACT_DUPLICATE, CONTEXT, NOT_WATCHING
    }

    interface DoneListener {
        void onDone(String eventId, String reason);

        /** Primeiro quadro exibido de verdade (ACK_SHOWING). */
        default void onShowing(String eventId) {
        }
    }

    interface Host {
        ShowResult argosShow(MobileArgosEvent event, DoneListener done);

        /** Esconde o aviso (id null = qualquer um). True se havia algo. */
        boolean argosHide(String eventId);

        boolean argosOfficialTarja();

        /** Assistindo em primeiro plano (heartbeat igual à TV). */
        default boolean argosWatching() {
            return true;
        }

        /** Frame de radar/mapa tardio (campos crus do Bundle). */
        default void argosFrame(java.util.Map<String, Object> fields) {
        }
    }

    private static Host host;
    private static long lastContactMs;

    private MobileArgosBridge() {
    }

    static synchronized void register(Host value) {
        host = value;
    }

    static synchronized void unregister(Host value) {
        if (host == value) host = null;
    }

    static synchronized Host host() {
        return host;
    }

    static synchronized void noteContact(long now) {
        lastContactMs = now;
    }

    static synchronized long lastContactMs() {
        return lastContactMs;
    }

    /**
     * App Argos falou com a gente há pouco: a busca própria fica em
     * pausa (o Argos já é a fonte), voltando sozinha quando ele some.
     */
    static boolean argosAppActive(long now, long lastContact) {
        return lastContact > 0 && now >= lastContact
                && now - lastContact <= ARGOS_ACTIVE_WINDOW_MS;
    }

    static final long ARGOS_ACTIVE_WINDOW_MS = 10L * 60_000L;
}