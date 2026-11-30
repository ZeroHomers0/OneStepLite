package io.github.zerohomers0.onesteplite;

import android.graphics.Rect;
import android.os.SystemClock;
import android.view.SurfaceControl;
import java.util.List;
import java.util.WeakHashMap;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedHelpers;

/** Keeps native app-page transitions square inside the fullscreen workspace pane. */
final class WorkspaceTaskCornerHooks {
    private record Mark(WorkspaceHost host, long scene, long expires) {}
    private final WeakHashMap<SurfaceControl, Mark> surfaces = new WeakHashMap<>();

    @android.annotation.SuppressLint("SoonBlockedPrivateApi")
    static void install(ClassLoader loader) {
        WorkspaceTaskCornerHooks corners = new WorkspaceTaskCornerHooks();
        HookGuard.install("workspace task corners", loader, WorkspaceHost::log, hooks -> {
            Class<?> transitions = hooks.findClass("com.android.wm.shell.transition.Transitions");
            hooks.hookAllMethods(transitions, "dispatchReady", new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam call) {
                    WorkspaceHost host = WorkspaceHost.currentInstance();
                    if (active(host) && call.args.length == 1 && call.args[0] != null)
                        corners.mark(host, XposedHelpers.getObjectField(call.args[0], "mInfo"));
                }
            });
            Class<?> transaction = SurfaceControl.Transaction.class;
            hooks.hookMethod(transaction.getDeclaredMethod("setCornerRadius", SurfaceControl.class, float.class),
                    new XC_MethodHook() {
                        @Override protected void beforeHookedMethod(MethodHookParam call) {
                            if ((float) call.args[1] > 0f && corners.square(call.args[0])) call.args[1] = 0f;
                        }
                    });
        });
    }

    private synchronized void mark(WorkspaceHost host, Object info) {
        if (info == null) return;
        int type = (int) XposedHelpers.callMethod(info, "getType");
        List<?> changes = (List<?>) XposedHelpers.callMethod(info, "getChanges");
        if (changes == null) return;
        for (Object change : changes) surfaces.remove(XposedHelpers.callMethod(change, "getLeash"));
        // Ordinary app opens and closes. The launcher and recents own their animations.
        if (type != 1 && type != 2) return;
        for (Object change : changes) {
            Object task = XposedHelpers.callMethod(change, "getTaskInfo");
            if (task != null && !Integer.valueOf(1).equals(XposedHelpers.callMethod(task, "getActivityType")))
                return;
        }
        Mark mark = new Mark(host, host.sceneEpoch, SystemClock.uptimeMillis() + 1800L);
        for (Object change : changes) {
            Object task = XposedHelpers.callMethod(change, "getTaskInfo");
            int mode = (int) XposedHelpers.callMethod(change, "getMode");
            boolean closing = mode == 2 || mode == 4;
            if (task == null || !fullscreenTask(host, task, change, closing)) continue;
            Rect bounds = (Rect) XposedHelpers.callMethod(change,
                    closing ? "getStartAbsBounds" : "getEndAbsBounds");
            if (bounds == null || bounds.left != 0 || bounds.top != 0
                    || bounds.right != host.screenW || bounds.bottom != host.screenH) continue;
            Object leash = XposedHelpers.callMethod(change, "getLeash");
            if (leash instanceof SurfaceControl surface) surfaces.put(surface, mark);
        }
    }

    private static boolean fullscreenTask(WorkspaceHost host, Object task, Object change, boolean closing) {
        if (host.slotRegistry.isSideToken(XposedHelpers.getObjectField(task, "token"))) return false;
        if (host.slotRegistry.ordinaryRoot(task, 1)) return true;
        // A finishing root can already have lost its base activity or display.
        return closing && Integer.valueOf(0).equals(XposedHelpers.callMethod(change, "getStartDisplayId"))
                && host.slotRegistry.supportsTaskUser(XposedHelpers.getIntField(task, "userId"))
                && Boolean.FALSE.equals(XposedHelpers.callMethod(task, "hasParentTask"))
                && Integer.valueOf(1).equals(XposedHelpers.callMethod(task, "getWindowingMode"))
                && Integer.valueOf(1).equals(XposedHelpers.callMethod(task, "getActivityType"));
    }

    private synchronized boolean square(Object surface) {
        Mark mark = surfaces.get(surface);
        if (mark == null) return false;
        WorkspaceHost host = mark.host();
        if (active(host) && host.sceneEpoch == mark.scene() && SystemClock.uptimeMillis() <= mark.expires())
            return true;
        surfaces.remove(surface);
        return false;
    }

    private static boolean active(WorkspaceHost host) {
        return host != null && host.scene == WorkspaceHost.ACTIVE && host.screenOn
                && !host.keyguardLocked && !host.suspendRequested;
    }
}
