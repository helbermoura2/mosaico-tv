package br.com.mosaicotv;

import android.app.Activity;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.Window;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.net.URI;

final class CobaltHomeBack implements InvocationHandler {
    private static final String WEB_CONTENTS = "org.chromium.content_public.browser.WebContents";
    private static final String JS_CALLBACK = "org.chromium.content_public.browser.JavaScriptCallback";
    private static final int PAGE_CHECK_TIMEOUT_MS = 250;
    private static final int LONG_BACK_MS = 900;
    private static final String CAN_LEAVE_HOME = """
            (() => {
                const route = location.hash;
                if (route !== '#/' && route !== '#/home' && route !== '#/home/') return false;
                if (document.hidden || document.readyState === 'loading') return false;
                if (document.querySelector('input:focus, textarea:focus, [contenteditable=true]:focus')) return false;
                const layers = document.querySelectorAll(
                    'ytlr-overlay-section-renderer, [role=dialog], [aria-modal=true]');
                return !Array.from(layers).some(layer => {
                    if (layer.closest('[aria-hidden=true], [hidden]')) return false;
                    const style = getComputedStyle(layer);
                    return style.visibility === 'visible' && style.display !== 'none'
                        && layer.getClientRects().length > 0;
                });
            })()
            """;

    private final Activity activity;
    private final Window.Callback original;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Method activeContents;
    private final Method visibleUrl;
    private final Method urlSpec;
    private final Method evaluate;
    private final Class<?> callbackType;

    private PendingBack pending;

    private static final class PendingBack {
        final KeyEvent down;
        KeyEvent up;
        boolean confirmed;

        PendingBack(KeyEvent down) {
            this.down = down;
        }
    }

    private CobaltHomeBack(Activity activity, Window.Callback original) throws ReflectiveOperationException {
        this.activity = activity;
        this.original = original;
        ClassLoader loader = activity.getClass().getClassLoader();
        Class<?> contents = Class.forName(WEB_CONTENTS, false, loader);
        callbackType = Class.forName(JS_CALLBACK, false, loader);
        activeContents = activity.getClass().getMethod("getActiveWebContents");
        visibleUrl = contents.getMethod("getVisibleUrl");
        urlSpec = visibleUrl.getReturnType().getMethod("getSpec");
        evaluate = contents.getMethod("evaluateJavaScript", String.class, callbackType);
    }

    static void install(Activity activity) {
        Window window = activity.getWindow();
        try {
            CobaltHomeBack gesture = new CobaltHomeBack(activity, window.getCallback());
            Window.Callback callback = (Window.Callback) Proxy.newProxyInstance(
                    Window.Callback.class.getClassLoader(), new Class<?>[]{Window.Callback.class}, gesture);
            window.setCallback(callback);
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            // An incompatible Cobalt build keeps its normal Back handling.
        }
    }

    @Override public Object invoke(Object proxy, Method method, Object[] args) throws Throwable {
        if ("dispatchKeyEvent".equals(method.getName()) && args[0] instanceof KeyEvent
                && intercept((KeyEvent) args[0])) {
            return true;
        }
        try {
            return method.invoke(original, args);
        } catch (InvocationTargetException error) {
            throw error.getCause();
        }
    }

    private boolean intercept(KeyEvent event) {
        if (event.getKeyCode() != KeyEvent.KEYCODE_BACK) {
            if (pending != null) forward(pending);
            return false;
        }
        if (pending != null && pending.down.getDownTime() == event.getDownTime()) {
            if (event.getAction() == KeyEvent.ACTION_UP) {
                PendingBack gesture = pending;
                gesture.up = event;
                if (event.isCanceled() || event.getEventTime() - event.getDownTime() >= LONG_BACK_MS) {
                    forward(gesture);
                } else if (gesture.confirmed) {
                    complete(gesture);
                }
            }
            return true;
        }
        if (event.getAction() != KeyEvent.ACTION_DOWN || event.getRepeatCount() != 0) return false;
        if (pending != null) forward(pending);
        Object contents = homeContents();
        if (contents == null) return false;

        PendingBack gesture = new PendingBack(event);
        pending = gesture;
        try {
            Object callback = Proxy.newProxyInstance(callbackType.getClassLoader(), new Class<?>[]{callbackType},
                    (proxy, method, args) -> {
                        if ("handleJavaScriptResult".equals(method.getName())) {
                            boolean clear = "true".equals(args[0]);
                            handler.post(() -> onPageResult(gesture, clear));
                        }
                        return null;
                    });
            evaluate.invoke(contents, CAN_LEAVE_HOME, callback);
            handler.postDelayed(() -> {
                if (pending == gesture && !gesture.confirmed) forward(gesture);
            }, PAGE_CHECK_TIMEOUT_MS);
            return true;
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            pending = null;
            return false;
        }
    }

    private Object homeContents() {
        try {
            Object contents = activeContents.invoke(activity);
            Object url = contents == null ? null : visibleUrl.invoke(contents);
            return url != null && isHomeUrl((String) urlSpec.invoke(url)) ? contents : null;
        } catch (ReflectiveOperationException | RuntimeException ignored) {
            return null;
        }
    }

    static boolean isHomeUrl(String address) {
        URI url = URI.create(address);
        String hash = url.getFragment();
        return "https".equals(url.getScheme()) && "www.youtube.com".equals(url.getHost())
                && ("/tv".equals(url.getPath()) || "/tv/".equals(url.getPath()))
                && ("/".equals(hash) || "/home".equals(hash) || "/home/".equals(hash));
    }

    private void onPageResult(PendingBack gesture, boolean clear) {
        if (pending != gesture) return;
        if (!clear || !activity.hasWindowFocus()) {
            forward(gesture);
            return;
        }
        gesture.confirmed = true;
        if (gesture.up != null) complete(gesture);
    }

    private void complete(PendingBack gesture) {
        if (!activity.hasWindowFocus() || homeContents() == null) {
            forward(gesture);
            return;
        }
        pending = null;
        String packageName = activity.getPackageName();
        Intent home = new Intent().setClassName(packageName, packageName + ".MainActivity");
        home.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        activity.startActivity(home);
        activity.finish();
    }

    private void forward(PendingBack gesture) {
        pending = null;
        original.dispatchKeyEvent(gesture.down);
        if (gesture.up != null) original.dispatchKeyEvent(gesture.up);
    }
}
