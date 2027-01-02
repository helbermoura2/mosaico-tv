package br.com.mosaicotv;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.KeyEvent;
import android.view.ViewGroup;
import android.widget.Toast;

/**
 * YouTube sem propaganda dentro do Mosaico (beta220): a
 * activity do TizenTube Cobalt v2.0.2 embutido no módulo
 * :cobalt (binário oficial pinado por SHA-256), aberta pelo
 * botão YouTube da home e pela emergência em tela cheia.
 * Sem APK separado, sem segundo ícone no launcher e sem
 * debuggable: quem declara esta activity é o manifest do
 * Mosaico, sem filtro de launcher e sem disputar links do
 * YouTube no aparelho. Fila, miniplayer e Voltar curto são os
 * nativos da interface YouTube TV + TizenTube; segurar o
 * Voltar é a saída garantida do Mosaico (beta224: na raiz a
 * interface do YouTube não fecha a activity e o Helber ficou
 * preso nela sem voltar para a home). O L do Argos
 * entra por cima pela {@link CobaltLBridge}, na mesma fila
 * serial e no mesmo tempo do host.
 */
public final class CobaltYouTubeActivity
        extends dev.cobalt.app.MainActivity {

    public static final String EXTRA_VIDEO_ID =
            "br.com.mosaicotv.extra.COBALT_VIDEO_ID";

    /** Voltar segurado já fechou: a soltura não vaza. */
    private boolean exitFired;
    private long lastBackMs; /** beta229 TV: Voltar curto virou miniplayer; Play volta a tela cheia. */ private boolean miniPlayerActive;
    private android.widget.Button exitButton;

    /** Live pedida na abertura (emergência/botão YouTube). */
    private String videoId = "";
    private final Handler guardHandler =
            new Handler(Looper.getMainLooper());

    /**
     * Script de guarda (ver YouTubeChannelRoute
     * .cobaltGuardScript): semeia a config do TizenTube com
     * updater/boas-vindas/reload-home desligados, responde a
     * consulta de update com a própria versão para o modal
     * "Update Available" nunca nascer dentro do Mosaico e,
     * nas tentativas com navegação, leva a rota para
     * #/watch?v=<id>. Repete nos primeiros segundos porque a
     * página pode não ter carregado (ou o userscript pode
     * recarregar a home) entre uma tentativa e outra; a
     * navegação só entra nas duas primeiras janelas para não
     * arrancar o Helber de volta se ele sair da live de
     * propósito logo depois de abrir.
     */
    private final Runnable miniLoop = this::injectMiniplayer; private void injectMiniplayer() { evaluateJavaScript(CobaltMiniplayer.script()); guardHandler.postDelayed(miniLoop, 3000L); } @Override protected void onResume() { super.onResume(); guardHandler.removeCallbacks(miniLoop); guardHandler.postDelayed(miniLoop, 800L); } @Override protected void onPause() { guardHandler.removeCallbacks(miniLoop); super.onPause(); } private void scheduleGuard() {
        guardHandler.removeCallbacksAndMessages(null);
        long[] guardAtMs = {600L, 1600L, 2800L, 4500L, 7000L};
        for (long atMs : guardAtMs) {
            guardHandler.postDelayed(() ->
                    evaluateJavaScript(YouTubeChannelRoute
                            .cobaltGuardScript(videoId, false) + CobaltMiniplayer.script()),
                    atMs);
        }
        long[] navigateAtMs = {2200L, 5200L};
        for (long atMs : navigateAtMs) {
            guardHandler.postDelayed(() -> {
                if (!exitFired) {
                    evaluateJavaScript(YouTubeChannelRoute
                            .cobaltGuardScript(videoId, true));
                }
            }, atMs);
        }
    }

    private void readVideoId(Intent intent) {
        String extra = intent == null ? null
                : intent.getStringExtra(EXTRA_VIDEO_ID);
        videoId = YouTubeChannelRoute.isYouTubeVideoId(extra)
                ? extra : "";
    }

    @Override public void onCreate(Bundle savedInstanceState) {
        readVideoId(getIntent());
        super.onCreate(savedInstanceState);
        scheduleGuard();
        getWindow().addFlags(
                android.view.WindowManager.LayoutParams
                        .FLAG_KEEP_SCREEN_ON);
        // Saída clara desde a entrada: sem este aviso, segurar
        // o Voltar é um gesto escondido e a raiz da interface
        // do YouTube continua parecendo beco sem saída.
        Toast.makeText(this,
                "Voltar: miniplayer • Play: tela cheia • Segure Voltar: Mosaico",
                Toast.LENGTH_LONG).show();
    }

    /**
     * Voltar curto passa inteiro para a interface do Cobalt
     * (fila, miniplayer e histórico nativos intactos);
     * Voltar segurado fecha esta activity e devolve o
     * controle para o Mosaico, que pelo ciclo de vida volta
     * para a home, o mosaico ou Canais de onde o Cobalt foi
     * aberto. Nenhuma outra tecla é consumida aqui.
     */
    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getKeyCode() == KeyEvent.KEYCODE_BACK) {
            if (exitFired) return true;
            if (CobaltExitLogic.shouldExitOnLongBack(true,
                    event.getAction() == KeyEvent.ACTION_DOWN,
                    event.getRepeatCount(),
                    event.getDownTime(),
                    event.getEventTime())) {
                exitFired = true;
                finish();
                return true;
            }
        }
        if (CobaltExitLogic.shouldReturnFullscreen(miniPlayerActive, event.getKeyCode(), event.getAction())) { /* beta229: outro botao (Play/Play-Pause, como o comeBack do MeeTube) volta do miniplayer a tela cheia: seleciona o miniplayer focado via OK sintetizado. */ miniPlayerActive = false; long now = event.getEventTime(); super.dispatchKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_DPAD_CENTER, 0)); super.dispatchKeyEvent(new KeyEvent(now, now, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_DPAD_CENTER, 0)); return true; } if (event.getKeyCode() == KeyEvent.KEYCODE_DPAD_CENTER || event.getKeyCode() == KeyEvent.KEYCODE_ENTER) miniPlayerActive = false; return super.dispatchKeyEvent(event);
    }

    /** Gesto/botão Voltar do celular não repete tecla:
     * dois toques seguidos saem; um toque avisa. */
    @Override public void onBackPressed() {
        if (isTv()) { /* beta229: nao roubar o Voltar nativo do Cobalt — o duplo toque abaixo impedia o miniplayer na TV. Delega ao super (miniplayer/navegacao nativos); segurar Voltar continua saindo pelo dispatchKeyEvent, e Play volta a tela cheia. Celular mantem o duplo toque. */ miniPlayerActive = true; super.onBackPressed(); return; } long now = System.currentTimeMillis();
        if (now - lastBackMs < 2000L) {
            exitFired = true;
            finish();
            return;
        }
        lastBackMs = now;
        Toast.makeText(this,
                "Toque Voltar de novo para voltar ao Mosaico",
                Toast.LENGTH_SHORT).show();
    }

    private boolean isTv() { android.app.UiModeManager ui = (android.app.UiModeManager) getSystemService(UI_MODE_SERVICE); return (ui != null && ui.getCurrentModeType() == android.content.res.Configuration.UI_MODE_TYPE_TELEVISION) || getPackageManager().hasSystemFeature("android.software.leanback"); } @Override protected void onStart() {
        super.onStart();
        ViewGroup decor = (ViewGroup) getWindow().getDecorView();
        // Saída visível tocável (celular sem controle):
        // foto Helber preso na home do YouTube sem voltar.
        if (!isTv() && exitButton == null) {
            exitButton = new android.widget.Button(this);
            exitButton.setText("‹ Mosaico");
            exitButton.setAllCaps(false);
            exitButton.setOnClickListener(v -> {
                exitFired = true;
                finish();
            });
            android.widget.FrameLayout.LayoutParams lp =
                    new android.widget.FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.gravity = android.view.Gravity.TOP
                    | android.view.Gravity.START;
            decor.addView(exitButton, lp);
        }
        if (isTv() && exitButton != null) { decor.removeView(exitButton); exitButton = null; } if (exitButton != null) exitButton.bringToFront();
        CobaltLBridge.cobaltStarted(decor);
    }

    /** Warm start (singleTask, Cobalt já aberto): o super
     * entrega o deep link novo ao web app; a guarda roda de
     * novo com o id novo para a troca de canal cair na live
     * pedida, sem popup e sem home no meio. */
    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        readVideoId(intent);
        scheduleGuard();
    }

    @Override protected void onStop() {
        guardHandler.removeCallbacksAndMessages(null);
        CobaltLBridge.cobaltStopped();
        super.onStop();
    }
}
