package br.com.mosaicotv;

import android.content.Context;
import android.os.SystemClock;
import android.util.Log;
import android.view.View;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Ponte Mosaico -> tarja oficial do android-core do Monitor-Global
 * (Fase 1). É o ÚNICO arquivo que conhece a fachada pública do core:
 *
 * <pre>
 * package top.monitorglobal.tv;
 * public final class ArgosTarja {
 *     public static final float DESIGN_WIDTH = 960f;
 *     public static final float DESIGN_HEIGHT = 126f; // sem mapa
 *     public static View create(Context context, Model model);
 *     public static void startPresentation(View tarja, long uptimeMs,
 *                                          boolean animated);
 *     public static final class Model {
 *         public String category, severity, title, detail, ticker,
 *             source, kind, state, revision, countryCode, targetArea,
 *             tsunamiSummary, issuer, message, area, companionKind,
 *             companionState, companionTitle, companionDetail,
 *             companionSource, rainState, rainLevel, stopText;
 *         public double magnitude, previousMagnitude, depthKm,
 *             rainRateMmH, rainAmountMm, rainForecastRateMmH;
 *         public long issuedAtEpochMs, eventTimeEpochMs,
 *             expiresAtEpochMs, durationMs;
 *         public int rainArrivalMinutes, rainEndMinutes,
 *             rainDurationMinutes;
 *         public boolean demo, replay, fromPhone;
 *     }
 * }
 * </pre>
 *
 * Contrato da fachada (ver fase1-protocolo.md no estudo): create()
 * devolve a tarja oficial da categoria — mesma arte, logo olho-radar
 * dourado, entradas por evento com efeito só na tarja e centrado,
 * extremo bem mais forte — SEM mapa (mapa é fase seguinte; a coluna
 * direita do L segue mínima) e sem ler Prefs do Argos (config vem no
 * Model). Categoria sem tarja oficial devolve null. A view desenha no
 * retângulo que receber escalando o desenho 960x126, para na
 * detach e não pede foco nem toque.
 *
 * Por que reflexão: a fachada está sendo promovida ao core em outra
 * frente e a API final pode mudar de nome/assinatura. Com reflexão o
 * Mosaico compila e roda com ou sem a fachada no APK — sem ela, o
 * painel desenha a tarja da Fase 0 (reserva, nunca tela em branco) e
 * o bit CAPABILITY_OFFICIAL_TARJA não é anunciado no handshake. Quando
 * a fachada pousar no core e o submodule for atualizado, a tarja
 * oficial entra sozinha; se a API final divergir deste contrato, só
 * este arquivo muda. Trocar reflexão por chamada direta é limpeza
 * posterior, depois que a API estabilizar nos dois repos.
 */
final class ArgosTarjaAdapter {
    private static final String TAG = "ArgosTarja";
    private static final String FACADE = "top.monitorglobal.tv.ArgosTarja";
    private static final String MODEL = FACADE + "$Model";

    /** Desenho oficial da tarja, sem mapa (960x126, como no overlay). */
    static final float DESIGN_WIDTH = 960f;
    static final float DESIGN_HEIGHT = 126f;

    private static Boolean facadePresent;

    private ArgosTarjaAdapter() {
    }

    /** true se a fachada do core está neste APK (cacheado). */
    static boolean available() {
        if (facadePresent == null) {
            try {
                Class.forName(FACADE);
                Class.forName(MODEL);
                facadePresent = Boolean.TRUE;
            } catch (ClassNotFoundException | LinkageError missing) {
                facadePresent = Boolean.FALSE;
            }
        }
        return facadePresent;
    }

    /**
     * Campos do Model da fachada a partir do evento validado. Puro e
     * testável: chave = nome do campo público do Model, valor já
     * saneado pelo {@link ArgosProtocol}. Ausente continua ausente
     * ("" / NaN / 0 / -1 / false) — a tarja decide o que desenhar sem
     * o dado, nunca inventamos número aqui.
     */
    static Map<String, Object> modelFields(ArgosProtocol.Event event) {
        Map<String, Object> fields = new LinkedHashMap<>();
        fields.put("category", event.category);
        fields.put("severity", event.severity);
        fields.put("title", event.title);
        fields.put("detail", event.detail);
        fields.put("ticker", event.ticker);
        fields.put("source", event.source);
        fields.put("kind", event.kind);
        fields.put("state", event.state);
        fields.put("revision", event.revision);
        fields.put("countryCode", event.countryCode);
        fields.put("targetArea", event.targetArea);
        fields.put("tsunamiSummary", event.tsunamiSummary);
        fields.put("issuer", event.issuer);
        fields.put("message", event.message);
        fields.put("area", event.area);
        fields.put("companionKind", event.companionKind);
        fields.put("companionState", event.companionState);
        fields.put("companionTitle", event.companionTitle);
        fields.put("companionDetail", event.companionDetail);
        fields.put("companionSource", event.companionSource);
        fields.put("rainState", event.rainState);
        fields.put("rainLevel", event.rainLevel);
        fields.put("stopText", event.stopText);
        fields.put("magnitude", event.magnitude);
        fields.put("previousMagnitude", event.previousMagnitude);
        fields.put("depthKm", event.depthKm);
        fields.put("rainRateMmH", event.rainRateMmH);
        fields.put("rainAmountMm", event.rainAmountMm);
        fields.put("rainForecastRateMmH", event.rainForecastRateMmH);
        fields.put("issuedAtEpochMs", event.issuedAtEpochMs);
        fields.put("eventTimeEpochMs", event.eventTimeEpochMs);
        fields.put("expiresAtEpochMs", event.expiresAtEpochMs);
        fields.put("durationMs", event.durationMs);
        fields.put("rainArrivalMinutes", event.rainArrivalMinutes);
        fields.put("rainEndMinutes", event.rainEndMinutes);
        fields.put("rainDurationMinutes", event.rainDurationMinutes);
        fields.put("demo", event.demo);
        fields.put("replay", event.replay);
        fields.put("fromPhone", event.fromPhone);
        return fields;
    }

    /**
     * Cria a tarja oficial do evento, ou null se a fachada não está no
     * APK, não cobre a categoria ou falhou — o chamador desenha a
     * reserva da Fase 0. Nunca lança: tarja quebrada não pode derrubar
     * o canal nem virar tela em branco com ack de exibindo.
     */
    static View create(Context context, ArgosProtocol.Event event) {
        if (!available()) return null;
        try {
            Class<?> facade = Class.forName(FACADE);
            Class<?> modelClass = Class.forName(MODEL);
            Object model = modelClass.getDeclaredConstructor().newInstance();
            for (Map.Entry<String, Object> entry : modelFields(event).entrySet()) {
                setField(modelClass, model, entry.getKey(), entry.getValue());
            }
            Method create = facade.getMethod("create", Context.class, modelClass);
            Object view = create.invoke(null, context, model);
            return view instanceof View ? (View) view : null;
        } catch (ReflectiveOperationException | LinkageError
                | RuntimeException failure) {
            Log.w(TAG, "tarja oficial indisponível, usando reserva: "
                    + rootCause(failure));
            return null;
        }
    }

    /**
     * Dispara a entrada oficial (efeito por evento, só na tarja) no
     * primeiro frame exibido, como o Banner do Argos faz com
     * startPresentation. Sem fachada/método, é no-op: a reserva da
     * Fase 0 não tem entrada própria além do reveal do painel.
     */
    static void startPresentation(View tarja) {
        if (tarja == null || !available()) return;
        try {
            Method start = Class.forName(FACADE).getMethod(
                    "startPresentation", View.class, long.class, boolean.class);
            start.invoke(null, tarja, SystemClock.uptimeMillis(), true);
        } catch (ReflectiveOperationException | LinkageError
                | RuntimeException failure) {
            Log.w(TAG, "entrada da tarja oficial não disparou: "
                    + rootCause(failure));
        }
    }

    /**
     * Preenche um campo do Model se ele existir com tipo compatível.
     * Campo que a fachada final não tiver é ignorado (e vice-versa):
     * divergência de API degrada o dado, não quebra a exibição.
     */
    private static void setField(Class<?> modelClass, Object model,
                                 String name, Object value) {
        try {
            Field field = modelClass.getField(name);
            field.set(model, value);
        } catch (NoSuchFieldException | IllegalAccessException
                | IllegalArgumentException ignored) {
            // Contrato ainda assentando entre os repos; ver javadoc.
        }
    }

    private static String rootCause(Throwable failure) {
        Throwable cause = failure instanceof InvocationTargetException
                && failure.getCause() != null ? failure.getCause() : failure;
        return cause.getClass().getSimpleName()
                + (cause.getMessage() == null ? "" : ": " + cause.getMessage());
    }
}
