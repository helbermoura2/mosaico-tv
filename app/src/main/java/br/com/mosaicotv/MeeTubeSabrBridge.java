package br.com.mosaicotv;

import android.app.Activity;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import org.json.JSONObject;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Pattern;

import io.yash.meetube.tv.MeeTubeView;

/**
 * Ponte SABR autenticada única (beta202): UMA página oculta do
 * MeeTube (1x1, INVISIBLE, muda, sem foco, sem tecla) resolve
 * a live pela conta — o mesmo pipeline da página de
 * emergência (TVHTML5 + Onesie + signatureTimestamp + n +
 * SABR, em window.meetubeSabrResolve no app.js) — e devolve o
 * payload serializável para as até 4 quadras tocarem no
 * NativeVideo do próprio Mosaico. Substitui a página de
 * emergência por quadra da beta201 como primeira reserva do
 * anti-robô: 4 WebViews no Fire Stick de 2 GB era o teto que
 * a beta140 tinha posto em uma página só, e a beta201 estourou
 * para todas rodarem. Página/HLS continuam o fallback exato
 * quando a ponte falha, demora ou não há login.
 *
 * Fila serial de pedidos das quadras (uma pergunta autenticada
 * por vez, como a fila única do visitante), mesmo vídeo
 * pedido por irmãs compartilha a resposta, prazo por pedido,
 * callback por id recolhido por poll curto só enquanto há
 * pedido ativo — nenhum JavascriptInterface novo. A página
 * nasce na primeira necessidade e fica: fechar nunca é por
 * sintonia; só processo morto, saída da página, troca de
 * Activity ou página que nunca fica pronta derrubam o
 * singleton, e o próximo pedido recria.
 */
final class MeeTubeSabrBridge {
    interface Callback {
        void onResult(JSONObject payload);
        void onError(String status, String reason);
        /** Pedido ainda querido (quadra viva, mesma geração):
         * o que ninguém quer mais não ocupa a fila. */
        default boolean wanted() { return true; }
    }

    /** Prazo de um pedido, página fria incluída (carregar a
     * página, script do player, Onesie, askSigned): depois
     * disso a quadra cai na página/HLS de sempre em vez de
     * esperar presa atrás da ponte. */
    static final long REQUEST_TIMEOUT_MS = 30_000L;
    private static final long POLL_MS = 250L;
    /** Recusa definitiva (sem login, protegido, sem SABR):
     * reperguntar a cada quadra só atrasa o fallback — a
     * ponte cala por este tempo e o erro volta na hora. Quem
     * logar na página do MeeTube espera no máximo isto para a
     * ponte voltar a tentar. */
    static final long SUPPRESS_MS = 120_000L;
    private static final Pattern VIDEO_ID =
            Pattern.compile("[A-Za-z0-9_-]{6,20}");

    private static final MeeTubeSabrBridge INSTANCE =
            new MeeTubeSabrBridge();
    private static final AtomicLong NEXT_ID = new AtomicLong(1);

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ArrayDeque<Request> queue = new ArrayDeque<>();
    private MeeTubeView view;
    private Activity hostActivity;
    private Request active;
    private boolean pageReady;
    private int consecutiveTimeouts;
    private long suppressedUntilMs;
    private String suppressedStatus = "";
    private String suppressedReason = "";

    private static final class Request {
        final String videoId;
        final boolean fresh;
        final long id = NEXT_ID.getAndIncrement();
        final List<Callback> callbacks = new ArrayList<>();
        long deadlineMs;
        boolean dispatched;

        Request(String videoId, boolean fresh, Callback callback) {
            this.videoId = videoId;
            this.fresh = fresh;
            callbacks.add(callback);
        }

        boolean wanted() {
            for (Callback callback : callbacks)
                if (callback.wanted()) return true;
            return false;
        }
    }

    private MeeTubeSabrBridge() {}

    /**
     * Pede a resolução SABR da live à página única. fresh =
     * sessão nova (renovação de sessão vencida: a página
     * esquece a resolução guardada antes de pedir, como o
     * renewInPlace dela). Callback sempre na main thread.
     */
    static void resolve(Activity activity, String videoId,
                        boolean fresh, Callback callback) {
        INSTANCE.enqueue(activity, videoId, fresh, callback);
    }

    private void enqueue(Activity activity, String videoId,
                         boolean fresh, Callback callback) {
        if (Looper.myLooper() != Looper.getMainLooper()) {
            main.post(() -> enqueue(activity, videoId, fresh,
                    callback));
            return;
        }
        if (activity == null || videoId == null
                || !VIDEO_ID.matcher(videoId).matches()) {
            callback.onError("NO_VIDEO", "live sem id válido");
            return;
        }
        long now = System.currentTimeMillis();
        if (now < suppressedUntilMs) {
            callback.onError(suppressedStatus, suppressedReason);
            return;
        }
        ensureView(activity);
        if (view == null) {
            callback.onError("NO_PAGE",
                    "página da ponte não nasceu");
            return;
        }
        // Irmãs pedindo a mesma live compartilham a resposta:
        // pedido fresco satisfaz quem não pediu fresco, nunca
        // o contrário (renovação precisa de sessão nova).
        if (active != null && active.videoId.equals(videoId)
                && (active.fresh || !fresh)) {
            active.callbacks.add(callback);
            return;
        }
        for (Request queued : queue) {
            if (queued.videoId.equals(videoId)
                    && (queued.fresh || !fresh)) {
                queued.callbacks.add(callback);
                return;
            }
        }
        queue.addLast(new Request(videoId, fresh, callback));
        dispatchNext();
    }

    /** A página única, ancorada 1x1 invisível no conteúdo da
     * Activity: anexada para a WebView viver (timers/fetch da
     * página), nunca visível, nunca focável, nunca por cima
     * das quadras. Troca de Activity recria do zero. */
    private void ensureView(Activity activity) {
        if (view != null && hostActivity == activity
                && !activity.isFinishing()
                && !activity.isDestroyed())
            return;
        destroyView("bridge-restart",
                "página da ponte recriada");
        if (activity.isFinishing() || activity.isDestroyed())
            return;
        hostActivity = activity;
        pageReady = false;
        consecutiveTimeouts = 0;
        // Holder: as lambdas de saída/falha precisam comparar a
        // identidade da página criada, mas capturar a variável
        // sendo inicializada não compila (created ainda não
        // inicializado nas linhas do construtor).
        MeeTubeView[] createdRef = new MeeTubeView[1];
        MeeTubeView created = new MeeTubeView(activity,
                () -> main.post(() -> {
                    if (view == createdRef[0])
                        destroyView("page-exit",
                                "página da ponte saiu");
                }),
                reason -> main.post(() -> {
                    if (view == createdRef[0])
                        destroyView(reason,
                                "página da ponte falhou");
                }),
                "", true);
        createdRef[0] = created;
        created.setBridgeMode(true);
        created.setVisibility(View.INVISIBLE);
        created.setFocusable(false);
        created.setDescendantFocusability(
                ViewGroup.FOCUS_BLOCK_DESCENDANTS);
        View content = activity.findViewById(android.R.id.content);
        if (!(content instanceof ViewGroup)) {
            created.close();
            hostActivity = null;
            return;
        }
        FrameLayout.LayoutParams params =
                new FrameLayout.LayoutParams(1, 1);
        ((ViewGroup) content).addView(created, params);
        view = created;
        created.start();
    }

    /** Derruba a página e falha o que esperava nela: quem
     * chamou cai no fallback de sempre, e o próximo pedido
     * recria a página em vez de reusar uma morta. */
    private void destroyView(String status, String reason) {
        MeeTubeView dead = view;
        view = null;
        hostActivity = null;
        pageReady = false;
        Request failedActive = active;
        active = null;
        List<Request> failedQueue = new ArrayList<>(queue);
        queue.clear();
        if (dead != null) {
            ViewGroup parent = (ViewGroup) dead.getParent();
            if (parent != null) parent.removeView(dead);
            dead.close();
        }
        if (failedActive != null)
            deliverError(failedActive, status, reason);
        for (Request queued : failedQueue)
            deliverError(queued, status, reason);
    }

    private void dispatchNext() {
        if (active != null || view == null) return;
        Request next;
        while ((next = queue.pollFirst()) != null) {
            if (next.wanted()) break;
        }
        if (next == null) return;
        active = next;
        next.deadlineMs = System.currentTimeMillis()
                + REQUEST_TIMEOUT_MS;
        // Vigia do prazo: se nem o callback do
        // evaluateJavascript voltar (página travada), a fila
        // não fica presa atrás deste pedido para sempre.
        Request watched = next;
        main.postDelayed(() -> {
            if (active == watched) timeout(watched);
        }, REQUEST_TIMEOUT_MS + 500L);
        dispatch(next);
    }

    private void dispatch(Request request) {
        if (active != request || view == null) return;
        if (!request.wanted()) {
            finish(request, null, "cancelled", "");
            return;
        }
        if (System.currentTimeMillis() > request.deadlineMs) {
            timeout(request);
            return;
        }
        // Muda qualquer vídeo que a página oculta tente tocar
        // (prévia da home dela) junto do pedido: a ponte não
        // decodifica nada, só resolve.
        String script = "(function(){"
                + "try{document.querySelectorAll('video')"
                + ".forEach(function(v){v.muted=true;"
                + "if(!v.paused)v.pause();});}"
                + "catch(e){}"
                + "if(typeof window.meetubeSabrResolve"
                + "!=='function')return 'not-ready';"
                + "return window.meetubeSabrResolve("
                + JSONObject.quote(request.videoId) + ","
                + request.id + "," + request.fresh + ");})()";
        view.evaluateBridge(script, value -> {
            if (active != request) return;
            String answer = MeeTubeSabrPayload.unquote(value);
            if ("started".equals(answer)) {
                pageReady = true;
                request.dispatched = true;
                poll(request);
            } else if ("not-ready".equals(answer)) {
                main.postDelayed(() -> dispatch(request),
                        POLL_MS);
            } else {
                // Página sem a função da ponte (app.js velho em
                // cache da WebView, página errada): esperar o
                // prazo inteiro não conserta — falha e recria.
                destroyView("NO_BRIDGE",
                        "página sem a ponte SABR");
            }
        });
    }

    private void poll(Request request) {
        if (active != request || view == null) return;
        if (!request.wanted()) {
            finish(request, null, "cancelled", "");
            return;
        }
        if (System.currentTimeMillis() > request.deadlineMs) {
            timeout(request);
            return;
        }
        String script = "window.meetubeSabrTake"
                + "?window.meetubeSabrTake(" + request.id + ")"
                + ":null";
        view.evaluateBridge(script, value -> {
            if (active != request) return;
            String answer = MeeTubeSabrPayload.unquote(value);
            if (answer == null) {
                main.postDelayed(() -> poll(request), POLL_MS);
                return;
            }
            try {
                JSONObject payload = new JSONObject(answer);
                if (payload.optBoolean("ok", false)) {
                    consecutiveTimeouts = 0;
                    finish(request, payload, null, null);
                } else {
                    String status = payload.optString("status");
                    String reason = payload.optString("reason");
                    suppressIfDefinitive(status, reason);
                    finish(request, null, status, reason);
                }
            } catch (Exception e) {
                finish(request, null, "BAD_PAYLOAD",
                        String.valueOf(e.getMessage()));
            }
        });
    }

    /** Prazo estourado: página que nunca ficou pronta ou
     * segunda espera seguida é página travada — derruba e
     * falha a fila na hora (fallback), em vez de cada quadra
     * esperar 30 s atrás da irmã. Uma espera isolada com a
     * página pronta pode ser só rede lenta: a fila segue. */
    private void timeout(Request request) {
        consecutiveTimeouts++;
        if (!pageReady || consecutiveTimeouts >= 2) {
            destroyView("timeout",
                    "ponte SABR sem resposta no prazo");
            return;
        }
        finish(request, null, "timeout",
                "ponte SABR sem resposta no prazo");
    }

    private void suppressIfDefinitive(String status,
                                      String reason) {
        if ("NO_SIGN_IN".equals(status)
                || "LOGIN_REQUIRED".equals(status)
                || "PROTECTED".equals(status)
                || "NO_SABR".equals(status)) {
            suppressedUntilMs = System.currentTimeMillis()
                    + SUPPRESS_MS;
            suppressedStatus = status;
            suppressedReason = reason == null ? "" : reason;
        }
    }

    private void finish(Request request, JSONObject payload,
                        String status, String reason) {
        if (active == request) active = null;
        if (payload != null) {
            for (Callback callback :
                    new ArrayList<>(request.callbacks))
                if (callback.wanted())
                    callback.onResult(payload);
        } else if (!"cancelled".equals(status)) {
            deliverError(request, status, reason);
        }
        dispatchNext();
    }

    private void deliverError(Request request, String status,
                              String reason) {
        for (Callback callback :
                new ArrayList<>(request.callbacks))
            if (callback.wanted())
                callback.onError(status == null ? "ERROR" : status,
                        reason == null ? "" : reason);
    }
}
