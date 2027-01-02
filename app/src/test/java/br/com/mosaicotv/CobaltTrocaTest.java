package br.com.mosaicotv;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import org.junit.Test;

/**
 * Troca MeeTube -> Cobalt (beta220/beta22, ordem do Helber
 * em 2027-01-01: "Troca tudo"): sem módulo :meetube, sem
 * classe MeeTube*, sem ponte SABR; botão YouTube abre o
 * Cobalt embutido sem segundo ícone nem debuggable; quadra
 * toca o HLS da mesma live no Media3 com teto 720p30; L
 * sobre a activity do Cobalt na mesma fila serial.
 */
public class CobaltTrocaTest {

    private static String read(String path) throws Exception {
        File file = new File(path);
        if (!file.isFile()) file = new File("..", path);
        if (!file.isFile()) file = new File("app", path);
        return new String(Files.readAllBytes(file.toPath()),
                StandardCharsets.UTF_8);
    }

    private static boolean exists(String path) {
        return new File(path).exists()
                || new File("..", path).exists();
    }

    @Test public void meetubeModuleAndSabrAreGone()
            throws Exception {
        assertFalse(exists("meetube/build.gradle"));
        String settings = read("settings.gradle");
        assertFalse(settings.contains(":meetube"));
        assertTrue(settings.contains(":cobalt"));
        assertFalse(exists("app/src/main/java/br/com/"
                + "mosaicotv/MeeTubeSabrBridge.java"));
        assertFalse(exists("app/src/main/java/br/com/"
                + "mosaicotv/MeeTubeEnginePlayer.java"));
        assertFalse(exists("app/src/main/java/br/com/"
                + "mosaicotv/MeeTubeEmbeddedPlayer.java"));
    }

    @Test public void cobaltBinaryPinnedBySha256()
            throws Exception {
        String build = read("cobalt/build.gradle");
        assertTrue(build.contains(
                "ff90c6e85c37246b809cca80282910509782c1384"
                        + "eccfbb6066da3b497dd9fd2"));
        assertTrue(build.contains(
                "0e8a9cffc77a08cd116d38e262c3e9d7f261ba2093"
                        + "b5b2d2ef905f509c99133c"));
        assertTrue(build.contains("reisxd/TizenTubeCobalt"));
        assertTrue(build.contains("v2.0.2"));
    }

    @Test public void cobaltActivityNoLauncherNoDebuggable()
            throws Exception {
        String manifest = read(
                "cobalt/src/main/AndroidManifest.xml");
        assertFalse(manifest.contains("intent.category.LAUNCHER"));
        assertFalse(manifest.contains("android:debuggable"));
        assertFalse(manifest.contains("android:profileable"));
        assertFalse(manifest.contains(
                "android.permission.QUERY_ALL_PACKAGES"));
        assertFalse(manifest.contains("android.permission.CAMERA"));
        String app = read("app/src/main/AndroidManifest.xml");
        assertTrue(app.contains("CobaltYouTubeActivity"));
        assertTrue(app.contains("MosaicoApplication"));
        // Só a MainActivity do Mosaico tem launcher.
        assertEquals(2, app.split("LAUNCHER").length - 1);
    }

    @Test public void tileHlsCap720p30() {
        assertEquals(1280,
                YouTubeHlsPlayer.capWidthForHeight(720));
        assertEquals(30,
                YouTubeChannelRoute.fpsCapForHeight(720));
        assertTrue(YouTubeChannelRoute
                .shouldOpenCobaltFallback(true, false, true));
        assertFalse(YouTubeChannelRoute
                .shouldOpenCobaltFallback(false, false, true));
    }

    @Test public void cobaltHyphenClassesAndServicesFixed()
            throws Exception {
        // Beta221/beta23, prova do Helber na beta220/beta22:
        // o botao YouTube da home fechava o APK. O dex2jar
        // renomeia a definicao das classes com hifen
        // (Foo-IA -> Foo_IA) sem reescrever as referencias,
        // e os META-INF/services do APK oficial nao estao em
        // nenhum dex. Sem as duas correcoes o Cobalt morre
        // ao abrir; este teste trava as duas na extracao.
        String build = read("cobalt/build.gradle");
        assertTrue(build.contains("fixCobaltClass"));
        assertTrue(build.contains("fixInternalName"));
        assertTrue(build.contains("ClassRemapper"));
        assertTrue(build.contains("META-INF/services/"));
        assertTrue(build.contains("MainDispatcherFactory"));
        assertTrue(build.contains(".properties"));
        String manifest = read(
                "cobalt/src/main/AndroidManifest.xml");
        assertTrue(manifest.contains(
                "${applicationId}.fileprovider"));
        assertTrue(manifest.contains("RECORD_AUDIO"));
        assertTrue(manifest.contains("GET_ACCOUNTS"));
        assertFalse(manifest.contains(
                "dev.cobalt.app.MainActivity"));
        String appBuild = read("app/build.gradle");
        assertTrue(appBuild.contains(
                "noCompress 'dat', 'pak', 'txt'"));
        String mobileBuild = read("mobile/build.gradle");
        assertTrue(mobileBuild.contains(
                "noCompress 'dat', 'pak', 'txt'"));
    }

    @Test public void lBridgeReparentsPanelOverCobalt()
            throws Exception {
        String bridge = read("app/src/main/java/br/com/"
                + "mosaicotv/CobaltLBridge.java");
        assertTrue(bridge.contains("cobaltStarted"));
        assertTrue(bridge.contains("attachIfCobalt"));
        String main = read("app/src/main/java/br/com/"
                + "mosaicotv/MainActivity.java");
        assertTrue(main.contains(
                "CobaltLBridge.registerL(argosPanel, screen)"));
        assertTrue(main.contains("argosQueue.offer"));
    }

    @Test public void lSqueezeBackShrinksCobaltContent()
            throws Exception {
        // Beta223/beta24, relato do Helber na beta222: o L
        // entrava sobre o Cobalt mas a tela nao encolhia e a
        // imagem ficava cortada. A ponte recolhe o conteudo
        // da janela do Cobalt pelo grau do L (mesma geometria
        // da grade do host) e restaura ao sair; TV e celular
        // avisam o grau no mesmo applyArgosFraction que
        // recolhe a grade deles. O comportamento em si esta
        // provado em CobaltLSqueezeTest.
        String bridge = read("app/src/main/java/br/com/"
                + "mosaicotv/CobaltLBridge.java");
        assertTrue(bridge.contains("applyDegree"));
        assertTrue(bridge.contains("contentSize"));
        assertTrue(bridge.contains("android.R.id.content"));
        assertTrue(bridge.contains("restoreContent")); assertTrue(bridge.contains("eff = 1f")); assertTrue(bridge.contains("content.setPadding"));
        assertTrue(bridge.contains(
                "ArgosEventPanel.videoScale"));
        String main = read("app/src/main/java/br/com/"
                + "mosaicotv/MainActivity.java");
        assertTrue(main.contains(
                "CobaltLBridge.applyDegree(squeeze, reveal)"));
        assertTrue(main.contains(
                "CobaltLBridge.restoreContent()"));
        String mobile = read("mobile/src/main/java/br/com/"
                + "mosaicotv/mobile/MobileMainActivity.java");
        assertTrue(mobile.contains(
                "TvYouTubeBridge.applyCobaltDegree"
                        + "(squeeze, reveal)"));
        assertTrue(mobile.contains(
                "TvYouTubeBridge.restoreCobaltContent()"));
        String tvBridge = read("mobile/src/tvCatalog/java/"
                + "br/com/mosaicotv/TvYouTubeBridge.java");
        assertTrue(tvBridge.contains(
                "CobaltLBridge.applyDegree(squeeze, reveal)"));
        String appBuild = read("app/build.gradle");
        assertTrue(appBuild.contains("versionCode 271"));
        assertTrue(appBuild.contains("beta229"));
        String mobileBuild = read("mobile/build.gradle");
        assertTrue(mobileBuild.contains("versionCode 30"));
        assertTrue(mobileBuild.contains("beta30")); assertTrue(read("src/main/java/br/com/mosaicotv/IolLive.java").contains("URLEncoder.encode")); assertTrue(read("src/main/java/br/com/mosaicotv/LivePlayback.java").contains("iol_token_failed")); assertTrue(read("src/main/java/br/com/mosaicotv/CobaltYouTubeActivity.java").contains("!isTv() && exitButton == null")); assertTrue(read("src/main/java/br/com/mosaicotv/MainActivity.java").contains("root.post(() -> applyArgosFraction(s, r))"));
    }
}
