package br.com.mosaicotv;

import android.app.Activity;
import android.app.AppComponentFactory;
import android.app.Application;
import android.content.Intent;
import android.content.pm.ApplicationInfo;
import android.os.Build;
import android.os.Bundle;
import android.os.Process;
import android.view.KeyEvent;
import android.view.Window;

import dalvik.system.InMemoryDexClassLoader;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/** Keeps the Chromium runtime and the Mosaico libraries in separate class loaders. */
public final class CobaltComponentFactory extends AppComponentFactory {
    private static final String PACKAGE = "br.com.mosaicotv";
    private static final String COBALT_BROWSER = PACKAGE + ".cobalt_browser";
    private static final String COBALT_ACTIVITY = "dev.cobalt.app.MainActivity";
    private static final long EXIT_HOLD_MS = 3000;
    private static final String DEX_PREFIX = "assets/mosaico-cobalt/";

    @Override
    public ClassLoader instantiateClassLoader(ClassLoader base, ApplicationInfo info) {
        if (PACKAGE.equals(Application.getProcessName())) {
            return base;
        }

        List<ByteBuffer> dex = new ArrayList<>();
        try (ZipFile apk = new ZipFile(info.sourceDir)) {
            for (int index = 1; ; index++) {
                String name = index == 1 ? "classes.dex" : "classes" + index + ".dex";
                ZipEntry entry = apk.getEntry(DEX_PREFIX + name);
                if (entry == null) {
                    break;
                }
                try (InputStream input = apk.getInputStream(entry)) {
                    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                    byte[] buffer = new byte[64 * 1024];
                    int count;
                    while ((count = input.read(buffer)) != -1) {
                        bytes.write(buffer, 0, count);
                    }
                    dex.add(ByteBuffer.wrap(bytes.toByteArray()));
                }
            }
        } catch (IOException error) {
            throw new IllegalStateException("Falha ao ler o código do Cobalt", error);
        }
        if (dex.isEmpty()) {
            throw new IllegalStateException("Código do Cobalt ausente no APK integrado");
        }

        List<String> libraries = new ArrayList<>();
        if (info.nativeLibraryDir != null) {
            libraries.add(info.nativeLibraryDir);
        }
        String[] abis = Process.is64Bit() ? Build.SUPPORTED_64_BIT_ABIS : Build.SUPPORTED_32_BIT_ABIS;
        for (String abi : abis) {
            libraries.add(info.sourceDir + "!/lib/" + abi);
        }
        return new InMemoryDexClassLoader(dex.toArray(new ByteBuffer[0]),
                String.join(File.pathSeparator, libraries), base.getParent());
    }

    @Override
    public Application instantiateApplication(ClassLoader loader, String className)
            throws InstantiationException, IllegalAccessException, ClassNotFoundException {
        if (PACKAGE.equals(Application.getProcessName())) {
            return super.instantiateApplication(loader, Application.class.getName());
        }
        Application application = super.instantiateApplication(loader, className);
        if (COBALT_BROWSER.equals(Application.getProcessName())) {
            application.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
                @Override public void onActivityCreated(Activity activity, Bundle state) {
                    if (COBALT_ACTIVITY.equals(activity.getClass().getName())) {
                        installReturnGesture(activity);
                    }
                }

                @Override public void onActivityStarted(Activity activity) {}
                @Override public void onActivityResumed(Activity activity) {}
                @Override public void onActivityPaused(Activity activity) {}
                @Override public void onActivityStopped(Activity activity) {}
                @Override public void onActivitySaveInstanceState(Activity activity, Bundle state) {}
                @Override public void onActivityDestroyed(Activity activity) {}
            });
        }
        return application;
    }

    private static void installReturnGesture(Activity activity) {
        Window window = activity.getWindow();
        Window.Callback original = window.getCallback();
        window.setCallback((Window.Callback) Proxy.newProxyInstance(
                Window.Callback.class.getClassLoader(), new Class<?>[]{Window.Callback.class},
                (proxy, method, args) -> {
                    if ("dispatchKeyEvent".equals(method.getName()) && args[0] instanceof KeyEvent) {
                        KeyEvent event = (KeyEvent) args[0];
                        if (event.getKeyCode() == KeyEvent.KEYCODE_BACK
                                && event.getAction() == KeyEvent.ACTION_UP && !event.isCanceled()
                                && event.getDownTime() > 0
                                && event.getEventTime() - event.getDownTime() >= EXIT_HOLD_MS) {
                            Intent intent = new Intent().setClassName(PACKAGE, PACKAGE + ".MainActivity");
                            intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
                            activity.startActivity(intent);
                            activity.finish();
                            return true;
                        }
                    }
                    try {
                        return method.invoke(original, args);
                    } catch (InvocationTargetException error) {
                        throw error.getCause();
                    }
                }));
    }
}
