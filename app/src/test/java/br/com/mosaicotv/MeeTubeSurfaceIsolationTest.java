package br.com.mosaicotv;

import static org.junit.Assert.assertTrue;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import org.junit.Test;

/**
 * Beta206 (fotos do Helber na beta205: quadros 3 e 4 congelados do mosaico
 * vazando sobre o MeeTube com Argos L e dentro do mini player):
 * os VideoSurface dos quadros nativos ficavam anexados à mosaicGrid em
 * coordenadas antigas de 1920x1080 e o ExoPlayer dava release sem soltar a
 * superfície. Ao abrir o MeeTube todos os quadros são destacados da grade
 * (SurfaceView destruído pelo SurfaceFlinger) e o ExoPlayer limpa a superfície
 * antes do release; startPlayer nunca dispara atrás do MeeTube.
 */
public class MeeTubeSurfaceIsolationTest {

    private static String read(String path) throws Exception {
        File file = new File(path);
        if (!file.isFile()) {
            file = new File("app", path);
        }
        return new String(Files.readAllBytes(file.toPath()),
                StandardCharsets.UTF_8);
    }

    @Test
    public void livePlaybackClearsVideoSurfaceBeforeRelease() throws Exception {
        String livePlayback = read(
                "src/main/java/br/com/mosaicotv/LivePlayback.java");
        int closeStart = livePlayback.indexOf("void close()");
        assertTrue("close() presente", closeStart >= 0);
        String body = livePlayback.substring(closeStart);
        int clearIdx = body.indexOf("player.clearVideoSurface();");
        int releaseIdx = body.indexOf("player.release();");
        assertTrue("clearVideoSurface antes de release",
                clearIdx > 0 && releaseIdx > clearIdx);
    }

    @Test
    public void nativeTileReleaseClearsSurfaceViewBeforeRelease() throws Exception {
        String main = read(
                "src/main/java/br/com/mosaicotv/MainActivity.java");
        int start = main.indexOf("private void releaseNativePlayer(Tile tile)");
        assertTrue("releaseNativePlayer presente", start >= 0);
        int end = main.indexOf("private void releasePagePlayer(Tile tile)", start);
        String body = main.substring(start, end);
        int clearIdx = body.indexOf("tile.player.clearVideoSurfaceView(tile.surface);");
        int closeIdx = body.indexOf("tile.playback.close();");
        assertTrue("clearVideoSurfaceView antes de close/release",
                clearIdx > 0 && closeIdx > clearIdx);
    }

    @Test
    public void meetubeDetachesAllMosaicTilesAndRestoresOnDestroy() throws Exception {
        String main = read(
                "src/main/java/br/com/mosaicotv/MainActivity.java");
        int openStart = main.indexOf("private void openMeeTubeEmbedded(String channelVideoId");
        int detachStart = main.indexOf("private void detachTilesForMeeTube()");
        int restoreStart = main.indexOf("private void restoreTilesToMosaicGrid()");
        int destroyStart = main.indexOf("private void destroyMeeTube()");
        assertTrue(openStart > 0 && detachStart > openStart
                && restoreStart > detachStart && destroyStart > restoreStart);

        String openBody = main.substring(openStart, detachStart);
        assertTrue("openMeeTubeEmbedded chama detachTilesForMeeTube",
                openBody.contains("detachTilesForMeeTube();"));

        String detachBody = main.substring(detachStart, restoreStart);
        assertTrue("detachTilesForMeeTube esconde surface com GONE",
                detachBody.contains("tile.surface.setVisibility(View.GONE);"));
        assertTrue("detachTilesForMeeTube remove tile.frame do pai",
                detachBody.contains("parent.removeView(tile.frame);"));

        String destroyBody = main.substring(destroyStart,
                main.indexOf("private void exitMeeTube()", destroyStart));
        assertTrue("destroyMeeTube chama restoreTilesToMosaicGrid",
                destroyBody.contains("restoreTilesToMosaicGrid();"));
    }

    @Test
    public void startPlayerGuardsAgainstRunningBehindMeeTube() throws Exception {
        String main = read(
                "src/main/java/br/com/mosaicotv/MainActivity.java");
        int start = main.indexOf("private void startPlayer(Tile tile)");
        int end = main.indexOf("private static String embeddedProvider", start);
        assertTrue(start > 0 && end > start);
        String body = main.substring(start, end);
        assertTrue("startPlayer retorna cedo com meetubePlayer ativo",
                body.contains("if (meetubePlayer != null) return;"));
        assertTrue("callback assíncrono do catálogo checa meetubePlayer == null",
                body.contains("&& meetubePlayer == null"));
    }
}
