package br.com.mosaicotv;

import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.List;

/**
 * Ponte do L do Argos sobre a activity do Cobalt embutido
 * (beta220): o Cobalt é uma activity própria em tela cheia,
 * então o painel do L desenhado na MainActivity do Mosaico
 * não aparece sobre ele. A mesma view do painel (mesma fila
 * serial, mesmo tempo, sem contato com o controle — a fila e
 * o relógio continuam no host) é reparentada para a janela
 * do Cobalt enquanto ele está em primeiro plano e volta para
 * a casa dela no Mosaico quando o Cobalt sai. Nada é
 * redesenhado nem duplicado: é a tarja pronta de sempre,
 * desenhada por cima do Cobalt.
 */
final class CobaltLBridge {
    private static WeakReference<ViewGroup> cobaltDecor;
    private static final List<WeakReference<View>> lViews =
            new ArrayList<>();
    private static final List<WeakReference<ViewGroup>> lHomes =
            new ArrayList<>();
    private static boolean foreground;
    private static Runnable hostGoneCallback;
    private static final Handler MAIN =
            new Handler(Looper.getMainLooper());
    private static final Runnable HOST_GONE_CHECK = () -> {
        Runnable callback;
        synchronized (CobaltLBridge.class) {
            if (foreground) return;
            callback = hostGoneCallback;
        }
        if (callback != null) callback.run();
    };

    /** Host registra o que fazer se o Cobalt sair sem voltar
     * para ele (Home no Cobalt): drenar a fila do L com
     * REASON_HIDDEN para o Argos cobrir pelo overlay dele,
     * igual à saída de primeiro plano de sempre. Voltar do
     * Cobalt para o host cancela a conferência. */
    static synchronized void registerHostGone(Runnable callback) {
        hostGoneCallback = callback;
    }

    static void hostResumed() {
        MAIN.removeCallbacks(HOST_GONE_CHECK);
    }

    private CobaltLBridge() {}

    static synchronized boolean foreground() {
        return foreground;
    }

    /** Cobalt entrou em primeiro plano: guarda a janela dele
     * e traz o L para cima dela, se ele já existir. */
    static synchronized void cobaltStarted(ViewGroup decor) {
        cobaltDecor = new WeakReference<>(decor);
        foreground = true;
        attachLocked();
    }

    /** Cobalt saiu: o L volta para a casa dele no Mosaico e o
     * host volta a julgar primeiro plano pelo ciclo dele. */
    static synchronized void cobaltStopped() {
        foreground = false;
        MAIN.removeCallbacks(HOST_GONE_CHECK);
        MAIN.postDelayed(HOST_GONE_CHECK, 700L);
        for (int i = 0; i < lViews.size(); i++) {
            View view = lViews.get(i).get();
            ViewGroup home = i < lHomes.size()
                    ? lHomes.get(i).get() : null;
            if (view != null && home != null
                    && view.getParent() != home) {
                ViewGroup parent =
                        (ViewGroup) view.getParent();
                if (parent != null) parent.removeView(view);
                home.addView(view,
                        new FrameLayout.LayoutParams(
                                FrameLayout.LayoutParams
                                        .MATCH_PARENT,
                                FrameLayout.LayoutParams
                                        .MATCH_PARENT));
                view.bringToFront();
            }
        }
        cobaltDecor = null;
    }

    /** Host registra a view do L e a casa dela; se o Cobalt
     * já está na frente, o painel nasce sobre ele. */
    static synchronized void registerL(View view,
                                       ViewGroup home) {
        if (view == null) return;
        for (int i = 0; i < lViews.size(); i++) {
            if (lViews.get(i).get() == view) {
                if (home != null) {
                    lHomes.set(i,
                            new WeakReference<>(home));
                }
                attachLocked();
                return;
            }
        }
        lViews.add(new WeakReference<>(view));
        lHomes.add(new WeakReference<>(home));
        attachLocked();
    }

    /** Conferência barata a cada exibição do L: painel criado
     * com o Cobalt na frente entra sobre ele, não atrás. */
    static synchronized void attachIfCobalt(View view) {
        if (view == null) return;
        for (WeakReference<View> ref : lViews) {
            if (ref.get() == view) {
                attachLocked();
                return;
            }
        }
        registerL(view, (ViewGroup) view.getParent());
    }

    private static void attachLocked() {
        if (!foreground) return;
        ViewGroup decor = cobaltDecor == null
                ? null : cobaltDecor.get();
        if (decor == null) return;
        for (int i = 0; i < lViews.size(); i++) {
            View view = lViews.get(i).get();
            if (view == null) continue;
            if (view.getParent() == decor) {
                view.bringToFront();
                continue;
            }
            ViewGroup parent = (ViewGroup) view.getParent();
            if (parent != null
                    && lHomes.get(i).get() == null) {
                lHomes.set(i, new WeakReference<>(parent));
            }
            if (parent != null) parent.removeView(view);
            decor.addView(view, new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT,
                    FrameLayout.LayoutParams.MATCH_PARENT));
            view.bringToFront();
        }
    }
}
