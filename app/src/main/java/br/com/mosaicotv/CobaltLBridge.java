package br.com.mosaicotv;

import android.graphics.Color;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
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
 *
 * Beta223/beta24 (Helber, 2027-01-01: "no cobalt o L entra,
 * mas a tela nao encolhe, entao a imagem fica cortada. No
 * mosaico o L funciona normalmente"): reparentar o painel
 * por cima em tela cheia só cobria a imagem — a coluna e a
 * tarja tapavam a direita e a faixa de baixo do vídeo, que
 * continuava em tela cheia atrás. No host, o L funciona
 * porque a grade recolhe para o retângulo topo-esquerdo
 * (MainActivity.applyArgosFraction: mesma escala em largura
 * e altura, ArgosEventPanel.videoScale) e o painel ocupa a
 * coluna e a faixa que sobram. Aqui vale o mesmo
 * squeeze-back: enquanto o L está visível sobre o Cobalt, a
 * área de conteúdo da janela dele (android.R.id.content,
 * onde a superfície do Chromium mora em MATCH_PARENT) é
 * redimensionada para esse mesmo retângulo topo-esquerdo,
 * com a mesma geometria do host, e restaurada ao tamanho
 * original quando o L sai ou o Cobalt sai de primeiro
 * plano. É resize de layout de verdade — a superfície
 * recebe o tamanho novo, a interface do YouTube TV reflui
 * para a viewport menor e o vídeo inteiro continua visível
 * sem corte e sem distorção (nada de scale/translation, que
 * só esticaria o quadro pronto). A hierarquia não muda:
 * nenhuma view é reparentada, removida ou desfocada, então
 * fila, miniplayer, Voltar e foco seguem os nativos do
 * Cobalt, e nenhuma tecla é consumida pelo L.
 */
final class CobaltLBridge {
    private static WeakReference<ViewGroup> cobaltDecor;
    private static final List<WeakReference<View>> lViews =
            new ArrayList<>();
    private static final List<WeakReference<ViewGroup>> lHomes =
            new ArrayList<>();
    private static boolean foreground;
    private static Runnable hostGoneCallback;
    /** Grau do L (maior de squeeze/reveal, como a grade do
     * host recolhe): guardado mesmo com o Cobalt fora de
     * primeiro plano, para o conteúdo já nascer recolhido se
     * o Cobalt abrir com o L na tela, e restaurado quando o
     * host avisa grau zero. */
    private static float degree;
    /** Conteúdo da janela do Cobalt sendo recolhido e os
     * parâmetros originais dele, para restaurar exato. */
    private static WeakReference<View> contentView;
    private static int savedWidth;
    private static int savedHeight;
    private static int savedGravity;     private static int savedPadLeft;     private static int savedPadTop;     private static int savedPadRight;     private static int savedPadBottom;
    private static boolean contentTracked;
    private static View.OnLayoutChangeListener decorListener;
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

    /**
     * Grau do recolhimento em passos de 1/4, igual à grade
     * do mosaico (MainActivity.mosaicSqueezeStep): a
     * animação do L interpola 600 ms e redimensionar a
     * superfície do Chromium a cada frame disputaria a
     * thread principal no Stick de 2 GB; em passos, o
     * conteúdo muda de tamanho no máximo 4 vezes por
     * entrada/saída e a coluna/tarja continuam suaves pelo
     * grau cru no painel, como no host.
     */
    static float steppedDegree(float value) {
        float clamped = Math.max(0f, Math.min(1f, value));
        return Math.round(clamped * 4f) / 4f;
    }

    /**
     * Tamanho do retângulo topo-esquerdo do conteúdo para o
     * grau dado: a mesma conta da grade do host (fração
     * 1-(1-videoScale)*grau, mesma escala em largura e
     * altura para preservar a proporção, medida par como a
     * geometria de superfície do host). Grau zero devolve a
     * tela inteira; grau um, em 1920x1080, devolve 1472x828
     * (coluna de 448 à direita e faixa de 252 embaixo, a
     * tarja oficial 960x126 em largura total).
     */
    static int[] contentSize(int width, int height,
                             float degreeValue) {
        if (width <= 0 || height <= 0) {
            return new int[]{width, height};
        }
        float scale = ArgosEventPanel.videoScale(width, height);
        float fraction = 1f - (1f - scale)
                * steppedDegree(degreeValue);
        return new int[]{
                evenPixels(Math.round(width * fraction)),
                evenPixels(Math.round(height * fraction))};
    }

    /** Maior par <= value (mínimo 2 se value > 0), igual ao
     * host: geometria de superfície sempre par. */
    private static int evenPixels(int value) {
        if (value <= 0) return value;
        return Math.max(2, value & ~1);
    }

    /**
     * Host avisa o grau do L a cada fração da animação (o
     * mesmo applyArgosFraction que recolhe a grade dele):
     * o conteúdo do Cobalt recolhe junto, no mesmo passo, e
     * volta ao tamanho original no grau zero. Sem Cobalt em
     * primeiro plano só guarda o grau.
     */
    static synchronized void applyDegree(float squeeze,
                                         float reveal) {
        degree = Math.max(0f, Math.min(1f,
                Math.max(squeeze, reveal)));
        applyContentSizeLocked();
    }

    /** L removido pelo host: conteúdo de volta à tela
     * cheia, mesmo se a animação de saída foi cortada. */
    static synchronized void restoreContent() {
        degree = 0f;
        applyContentSizeLocked();
    }

    /** Cobalt entrou em primeiro plano: guarda a janela dele
     * e traz o L para cima dela, se ele já existir. */
    static synchronized void cobaltStarted(ViewGroup decor) {
        cobaltDecor = new WeakReference<>(decor);
        foreground = true;
        attachLocked();
        watchDecorLocked(decor);
        applyContentSizeLocked();
    }

    /** Cobalt saiu: o L volta para a casa dele no Mosaico e o
     * host volta a julgar primeiro plano pelo ciclo dele. O
     * conteúdo do Cobalt volta ao tamanho original (o grau
     * fica guardado: se ele reabrir com o L ainda na tela,
     * recolhe de novo na entrada). */
    static synchronized void cobaltStopped() {
        foreground = false;
        MAIN.removeCallbacks(HOST_GONE_CHECK);
        MAIN.postDelayed(HOST_GONE_CHECK, 700L);
        restoreContentLocked();
        unwatchDecorLocked();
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
        // Painel que nasce com o Cobalt na frente e o L já
        // aberto: o conteúdo recolhe na mesma conferência,
        // sem esperar a próxima fração da animação do host.
        applyContentSizeLocked();
    }

    /**
     * A janela do Cobalt pode nascer sem tamanho medido
     * (onStart antes do primeiro layout) e pode mudar de
     * tamanho com o L aberto (rotação no celular): o
     * listener reaplica o recolhimento com o tamanho real,
     * sem laço — aplicar só mexe nos parâmetros quando o
     * tamanho alvo difere do atual.
     */
    private static void watchDecorLocked(ViewGroup decor) {
        unwatchDecorLocked();
        decorListener = (view, left, top, right, bottom,
                         oldLeft, oldTop, oldRight, oldBottom) -> {
            synchronized (CobaltLBridge.class) {
                if (foreground) {
                    applyContentSizeLocked();
                }
            }
        };
        decor.addOnLayoutChangeListener(decorListener);
    }

    private static void unwatchDecorLocked() {
        ViewGroup decor = cobaltDecor == null
                ? null : cobaltDecor.get();
        if (decor != null && decorListener != null) {
            decor.removeOnLayoutChangeListener(decorListener);
        }
        decorListener = null;
    }

    /** Área de conteúdo da janela do Cobalt: o
     * android.R.id.content que o PhoneWindow cria e onde o
     * setContentView do Cobalt põe a superfície em
     * MATCH_PARENT. Sem ele (janela atípica), o primeiro
     * filho do decor que não é view do L. */
    private static View findContentLocked(ViewGroup decor) {
        View content = decor.findViewById(
                android.R.id.content);
        if (content != null && !isLViewLocked(content)) {
            return content;
        }
        for (int i = 0; i < decor.getChildCount(); i++) {
            View child = decor.getChildAt(i);
            if (!isLViewLocked(child)) return child;
        }
        return null;
    }

    private static boolean isLViewLocked(View view) {
        for (WeakReference<View> ref : lViews) {
            if (ref.get() == view) return true;
        }
        return false;
    }

    /**
     * Recolhe (ou restaura) o conteúdo conforme o grau
     * guardado. Só os parâmetros de layout do conteúdo
     * mudam — largura/altura explícitas e gravidade
     * topo-esquerda enquanto recolhido, originais ao
     * restaurar — sem tocar em margens, foco, visibilidade
     * ou hierarquia. A área que sobra à direita e embaixo é
     * a coluna e a tarja do painel, sobre o preto OLED do
     * decor quando ele não tem fundo próprio.
     */
    private static void applyContentSizeLocked() {
        if (!foreground) return;
        ViewGroup decor = cobaltDecor == null
                ? null : cobaltDecor.get();
        if (decor == null) return;
        View content = findContentLocked(decor);
        if (content == null) return;
        View tracked = contentView == null
                ? null : contentView.get();
        if (tracked != content) {
            // Conteúdo trocou (setContentView novo): o antigo
            // volta ao original antes de guardar o novo, para
            // nenhum resíduo de recolhimento ficar para trás.
            restoreContentLocked();
            ViewGroup.LayoutParams params =
                    content.getLayoutParams();
            if (params == null) return;
            contentView = new WeakReference<>(content);
            savedWidth = params.width;
            savedHeight = params.height;
            savedGravity = params instanceof
                    FrameLayout.LayoutParams
                    ? ((FrameLayout.LayoutParams) params).gravity
                    : Gravity.NO_GRAVITY;
            savedPadLeft = content.getPaddingLeft(); savedPadTop = content.getPaddingTop(); savedPadRight = content.getPaddingRight(); savedPadBottom = content.getPaddingBottom(); contentTracked = true;
        }
        int width = decor.getWidth();
        int height = decor.getHeight();
        if (width <= 0 || height <= 0) return;
        int targetWidth;
        int targetHeight;
        int targetGravity;
        float eff = degree; for (WeakReference<View> ref : lViews) { View v = ref.get(); if (v != null && v.getParent() == decor && v.getVisibility() == View.VISIBLE) eff = 1f; } if (eff <= 0f) {
            targetWidth = savedWidth;
            targetHeight = savedHeight;
            targetGravity = savedGravity;
        } else {
            int[] size = contentSize(width, height, eff);
            targetWidth = size[0];
            targetHeight = size[1];
            targetGravity = Gravity.TOP | Gravity.START;
            if (decor.getBackground() == null) {
                decor.setBackgroundColor(Color.BLACK);
            }
        }
        ViewGroup.LayoutParams params =
                content.getLayoutParams();
        if (params == null) return;
        boolean gravityChanged = params instanceof
                FrameLayout.LayoutParams
                && ((FrameLayout.LayoutParams) params).gravity
                        != targetGravity;
        if (params.width == targetWidth
                && params.height == targetHeight
                && !gravityChanged && content.getPaddingRight() >= (eff <= 0f ? savedPadRight : width - targetWidth) && content.getPaddingBottom() >= (eff <= 0f ? savedPadBottom : height - targetHeight)) {
            return;
        }
        content.setPadding(savedPadLeft, savedPadTop, eff <= 0f ? savedPadRight : Math.max(savedPadRight, width - targetWidth), eff <= 0f ? savedPadBottom : Math.max(savedPadBottom, height - targetHeight)); params.width = targetWidth;
        params.height = targetHeight;
        if (params instanceof FrameLayout.LayoutParams) {
            ((FrameLayout.LayoutParams) params).gravity =
                    targetGravity;
        }
        content.setLayoutParams(params);
    }

    /** Restaura o conteúdo rastreado aos parâmetros
     * originais, sem apagar o grau guardado. */
    private static void restoreContentLocked() {
        View tracked = contentView == null
                ? null : contentView.get();
        if (tracked != null && contentTracked) {
            ViewGroup.LayoutParams params =
                    tracked.getLayoutParams();
            if (params != null
                    && (params.width != savedWidth
                            || params.height != savedHeight || tracked.getPaddingRight() != savedPadRight || tracked.getPaddingBottom() != savedPadBottom)) {
                tracked.setPadding(savedPadLeft, savedPadTop, savedPadRight, savedPadBottom); params.width = savedWidth;
                params.height = savedHeight;
                if (params instanceof
                        FrameLayout.LayoutParams) {
                    ((FrameLayout.LayoutParams) params)
                            .gravity = savedGravity;
                }
                tracked.setLayoutParams(params);
            }
        }
        contentView = null;
        contentTracked = false;
    }
}
