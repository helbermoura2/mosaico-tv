package br.com.mosaicotv;

import android.app.Activity;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import org.json.JSONObject;

/**
 * Ponte do token do login (beta187): o login do MeeTube embutido
 * é OAuth de TV por código e guarda access/refresh token no
 * localStorage da origem youtube.com — não gera cookie SAPISID,
 * por isso a beta186 nunca autenticou o motor. WebView oculta na
 * mesma origem (robots.txt, como o iframe oculto da página) lê
 * as duas chaves leanback e entrega ao resolvedor, que pergunta
 * como TVHTML5 com Bearer. Token nunca é logado nem sai do app.
 */
final class MeeTubeTokenBridge {
    private static volatile long lastAt;
    private static volatile boolean running;

    private MeeTubeTokenBridge() {}

    static void refresh(Activity activity) {
        long now = System.currentTimeMillis();
        if (activity == null || running || now - lastAt < 30000) return;
        lastAt = now;
        running = true;
        activity.runOnUiThread(() -> {
            try {
                WebView web = new WebView(activity);
                web.getSettings().setJavaScriptEnabled(true);
                web.getSettings().setDomStorageEnabled(true);
                web.setWebViewClient(new WebViewClient() {
                    @Override public void onPageFinished(WebView view, String url) {
                        view.evaluateJavascript(
                            "(function(){try{return JSON.stringify({"
                            + "cached:localStorage.getItem('yt.leanback.default::cached-access-tokens'),"
                            + "last:localStorage.getItem('yt.leanback.default::last-identity-used')});"
                            + "}catch(e){return null;}})()",
                            value -> {
                                running = false;
                                try {
                                    if (value != null && !"null".equals(value)) {
                                        String json = new JSONObject("{\"v\":" + value + "}").optString("v");
                                        JSONObject outer = new JSONObject(json);
                                        MeeTubeStreamResolver.parseTokens(
                                                outer.optString("cached"),
                                                outer.optString("last"));
                                    }
                                } catch (Exception ignored) {}
                                view.destroy();
                            });
                    }

                    @Override public void onReceivedError(WebView view, int code,
                                                          String desc, String url) {
                        running = false;
                        view.destroy();
                    }
                });
                web.loadUrl("https://www.youtube.com/robots.txt");
            } catch (Exception e) {
                running = false;
            }
        });
    }
}
