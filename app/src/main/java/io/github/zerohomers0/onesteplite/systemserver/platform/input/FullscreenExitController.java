package io.github.zerohomers0.onesteplite;

import android.content.Context;
import android.content.Intent;
import android.os.Bundle;
import android.os.IBinder;
import android.os.SystemClock;
import android.view.InputDevice;
import android.view.KeyEvent;
import de.robv.android.xposed.XposedHelpers;
import java.util.function.Consumer;

/** Injects one BACK only for the exact TOP task that requested fullscreen exit. */
final class FullscreenExitController {
    private static long lastTaskId = -1;
    private static long lastInjectedAt;

    private FullscreenExitController() {}

    static void request(Context context, Object service, Intent intent, Consumer<String> log) {
        Bundle state = intent == null ? null : intent.getBundleExtra("state");
        IBinder token = state == null ? null : state.getBinder("token");
        int taskId = state == null ? -1 : state.getInt("taskId", -1);
        int userId = state == null ? -1 : state.getInt("userId", -1);
        if (token == null || taskId < 0 || userId < 0) return;
        Object task = validatedTask(service, token, taskId, userId);
        if (task == null) return;
        long now = SystemClock.uptimeMillis();
        synchronized (FullscreenExitController.class) {
            if (lastTaskId == taskId && now >= lastInjectedAt && now - lastInjectedAt < 1500L) return;
            lastTaskId = taskId;
            lastInjectedAt = now;
        }
        try {
            Object manager = XposedHelpers.callStaticMethod(XposedHelpers.findClass(
                    "android.hardware.input.InputManagerGlobal", null), "getInstance");
            long downTime = SystemClock.uptimeMillis();
            for (int action : new int[]{KeyEvent.ACTION_DOWN, KeyEvent.ACTION_UP}) {
                KeyEvent event = new KeyEvent(downTime, SystemClock.uptimeMillis(), action,
                        KeyEvent.KEYCODE_BACK, 0);
                XposedHelpers.callMethod(event, "setDisplayId", 0);
                event.setSource(InputDevice.SOURCE_KEYBOARD);
                XposedHelpers.callMethod(manager, "injectInputEvent", event, 2,
                        android.os.Process.SYSTEM_UID);
            }
            log.accept("fullscreen exit injected task=" + taskId);
        } catch (Throwable unavailable) {
            log.accept("fullscreen exit injection unavailable: " + unavailable);
        }
    }

    private static Object validatedTask(Object service, IBinder token, int taskId, int userId) {
        try {
            synchronized (XposedHelpers.getObjectField(service, "mGlobalLock")) {
                Class<?> container = XposedHelpers.findClass(
                        "com.android.server.wm.WindowContainer", service.getClass().getClassLoader());
                Object task = XposedHelpers.callStaticMethod(container, "fromBinder", token);
                if (task == null || XposedHelpers.getIntField(task, "mTaskId") != taskId
                        || !Integer.valueOf(6).equals(XposedHelpers.callMethod(task, "getWindowingMode")))
                    return null;
                Object info = XposedHelpers.callMethod(task, "getTaskInfo");
                if (info == null || XposedHelpers.getIntField(info, "userId") != userId) return null;
                Object display = XposedHelpers.callMethod(task, "getDisplayContent");
                if (display == null || !Integer.valueOf(0).equals(
                        XposedHelpers.callMethod(display, "getDisplayId"))) return null;
                Object focus = XposedHelpers.getObjectField(display, "mCurrentFocus");
                if (focus == null || XposedHelpers.callMethod(focus, "getTask") != task) return null;
                return task;
            }
        } catch (Throwable unavailable) {
            return null;
        }
    }
}