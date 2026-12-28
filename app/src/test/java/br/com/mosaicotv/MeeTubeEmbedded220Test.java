package br.com.mosaicotv;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.fail;

import android.webkit.JavascriptInterface;

import org.junit.Test;

import java.lang.reflect.Method;

import io.yash.meetube.tv.MeeTubeView;

/**
 * MeeTube embutido 2.1.6 standard (beta189, volta da 2.2.0 que matou botoes/canais): a pagina nao checa
 * versao nova sozinha (quem atualiza e o Mosaico; a tela morta de
 * update da 2.1.1 nao volta) e downloads offline ficam fora do
 * recorte sem ponte, entao a pagina esconde a opcao em vez de
 * mostrar botao morto. A pagina so liga essas rotas se a ponte
 * existir (hasVersionCheck/hasDownloads no upstream).
 */
public class MeeTubeEmbedded220Test {

    @Test public void pageHasNoUpdateOrDownloadsBridge() {
        for (Class<?> inner : MeeTubeView.class.getDeclaredClasses()) {
            for (Method m : inner.getDeclaredMethods()) {
                if (!m.isAnnotationPresent(JavascriptInterface.class)) {
                    continue;
                }
                String name = m.getName();
                assertFalse("ponte de update exposta: " + name,
                        name.equals("update"));
                assertFalse("ponte de downloads exposta: " + name,
                        name.equals("download")
                                || name.equals("downloads")
                                || name.equals("removeDownload"));
            }
        }
    }

    @Test public void shellStillExposesPageBridge() {
        // Sanidade: a ponte da pagina continua existindo (kind/abi),
        // o teste acima nao passa por vacuo se o Shell sumir.
        boolean found = false;
        for (Class<?> inner : MeeTubeView.class.getDeclaredClasses()) {
            for (Method m : inner.getDeclaredMethods()) {
                if (m.isAnnotationPresent(JavascriptInterface.class)
                        && m.getName().equals("kind") || m.getName().equals("playsSound")) {
                    found = true;
                }
            }
        }
        if (!found) {
            fail("ponte kind() do Shell sumiu");
        }
    }
}
