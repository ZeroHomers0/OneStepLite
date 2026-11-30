package io.github.zerohomers0.onesteplite;

import android.app.Application;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Point;
import android.hardware.display.DisplayManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.view.Display;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import java.io.FileInputStream;
import java.io.File;
import java.security.MessageDigest;

/** Gives the inspected launcher native animation a live, authenticated workspace lease. */
final class LauncherCorners extends BroadcastReceiver {
    private static final String UI_LIBRARY = "/system_ext/lib64/libhyper_os_ui_public.so";
    private static final String GUI_LIBRARY = "/system/lib64/libgui.so";
    private static final String APP_LIBRARY = "/system_ext/lib64/libhyper_os_app_public.so";
    private final Handler main = new Handler(Looper.getMainLooper());
    private IBinder owner;
    private IBinder.DeathRecipient death;
    private int width, height;
    private boolean nativeLoaded;
    private JavaLauncherCorners javaCorners;

    static void install(ClassLoader loader) {
        HookGuard.install("launcher corners", loader, LauncherCorners::log, hooks ->
                hooks.hookMethod(Application.class.getDeclaredMethod("attach", Context.class),
                        new XC_MethodHook() {
                            @Override protected void afterHookedMethod(MethodHookParam p) {
                                if (!p.hasThrowable() && Packages.LAUNCHER.equals(Application.getProcessName())) {
                                    LauncherCorners corners = new LauncherCorners();
                                    corners.start((Context) p.thisObject);
                                }
                            }
                        }));
    }

    private void start(Context context) {
        try {
            context.registerReceiver(this, new IntentFilter(Actions.WORKSPACE_CORNERS),
                    ZoomProtocol.PERMISSION, main, Context.RECEIVER_EXPORTED);
            if (new File(UI_LIBRARY).isFile()) {
                BackgroundExecutor.execute(() -> loadNative(context));
            } else {
                javaCorners = new JavaLauncherCorners();
                javaCorners.install(context.getClassLoader());
            }
        } catch (Throwable failure) {
            log("launcher corner receiver unavailable: " + failure);
        }
    }

    private void loadNative(Context context) {
        try {
            if (!matches(UI_LIBRARY, "a3420bb72de275a7fcd9623256e0e1022da9f92e30fb93e76534f48ef3e08df7")
                    || !matches(GUI_LIBRARY, "f2aabdd6abeac740aba0dfde78d060a47463c22d36fcc3950dfec489574a0dfa")
                    || !matches(APP_LIBRARY, "08d0cded1a8e2a8fa6cca38e90db20655b50172716c86f718dbb4474d08a7e77")) {
                log("launcher corner profile unavailable");
                main.post(() -> { release(); context.unregisterReceiver(this); });
                return;
            }
            System.loadLibrary("onesteplite_raw");
            main.post(() -> {
                nativeLoaded = true;
                if (owner != null && owner.isBinderAlive() && EntryGuard.canOpen(context)) {
                    updateNative();
                }
            });
        } catch (Throwable failure) {
            main.post(() -> { release(); context.unregisterReceiver(this); });
            log("launcher corner native load unavailable: " + failure);
        }
    }

    private static boolean matches(String path, String sha256) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        try (FileInputStream input = new FileInputStream(path)) {
            byte[] chunk = new byte[16 * 1024];
            for (int size; (size = input.read(chunk)) > 0;) digest.update(chunk, 0, size);
        }
        byte[] bytes = digest.digest();
        for (int i = 0; i < bytes.length; i++) {
            if ((bytes[i] & 255) != Integer.parseInt(sha256.substring(i * 2, i * 2 + 2), 16)) return false;
        }
        return true;
    }

    @Override public void onReceive(Context context, Intent intent) {
        if (!Actions.WORKSPACE_CORNERS.equals(intent.getAction())
                || !Packages.SYSTEM_UI.equals(getSentFromPackage())) return;
        Bundle state = intent.getBundleExtra(WorkspaceContract.EXTRA_STATE);
        IBinder next = state == null ? null : state.getBinder("host");
        if (next == null || !next.isBinderAlive() || !EntryGuard.canOpen(context)) {
            release();
            return;
        }
        DisplayManager displays = context.getSystemService(DisplayManager.class);
        Display display = displays == null ? null : displays.getDisplay(Display.DEFAULT_DISPLAY);
        if (display == null) { release(); return; }
        Point size = new Point();
        display.getRealSize(size);
        if (!adopt(next)) return;
        width = size.x;
        height = size.y;
        if (javaCorners != null) javaCorners.setViewport(width, height);
        updateNative();
    }

    private boolean adopt(IBinder next) {
        if (owner == next) return true;
        release();
        IBinder.DeathRecipient recipient = () -> main.post(() -> {
            if (owner == next) release();
        });
        try {
            next.linkToDeath(recipient, 0);
            owner = next;
            death = recipient;
            return true;
        } catch (Exception ended) {
            return false;
        }
    }

    private void release() {
        if (owner != null && death != null) owner.unlinkToDeath(death, 0);
        owner = null;
        death = null;
        width = height = 0;
        if (javaCorners != null) javaCorners.setViewport(0, 0);
        updateNative();
    }

    private void updateNative() {
        if (!nativeLoaded) return;
        try {
            configureNative(width, height);
        } catch (LinkageError unavailable) {
            nativeLoaded = false;
            log("launcher corner JNI unavailable: " + unavailable);
        }
    }

    private static native boolean configureNative(int width, int height);

    private static void log(String message) {
        XposedBridge.log("OneStepLiteProbe: " + message);
    }
}
