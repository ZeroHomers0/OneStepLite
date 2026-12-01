package io.github.zerohomers0.onesteplite;

import android.content.ComponentName;
import android.graphics.Rect;
import android.os.SystemClock;
import android.view.SurfaceControl;
import java.lang.ref.WeakReference;
import java.lang.reflect.Method;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/** Adapts native task and activity corner radii to the workspace main pane. */
final class WorkspaceTaskCornerHooks {
    private enum Path { PAGE, UNLOCK, MAXIMIZE }
    private static final long TRANSITION_LIMIT_MS = 1800L;
    private static volatile WorkspaceTaskCornerHooks installed;

    private static final class Mark {
        final WeakReference<WorkspaceHost> host;
        final long scene;
        final long expires;
        final Path path;
        final String unlockTask;
        float factor;
        Method radiusMethod;
        Object[] radiusArguments;
        boolean reported;

        Mark(WorkspaceHost host, Path path, String unlockTask) {
            this.host = new WeakReference<>(host);
            this.scene = host.sceneEpoch;
            this.expires = SystemClock.uptimeMillis() + TRANSITION_LIMIT_MS;
            this.path = path;
            this.unlockTask = unlockTask;
            factor = path == Path.MAXIMIZE ? 1f : 0f;
        }
    }

    private final Map<Integer, Mark> surfaces = new LinkedHashMap<>();
    private final Map<Object, Mark> pageTokens = new LinkedHashMap<>();

    @android.annotation.SuppressLint("SoonBlockedPrivateApi")
    static void install(ClassLoader loader) {
        WorkspaceTaskCornerHooks corners = new WorkspaceTaskCornerHooks();
        HookGuard.install("workspace task corners", loader, WorkspaceHost::log, hooks -> {
            corners.installTransactionHooks(hooks);
            Class<?> transitions = hooks.findClass("com.android.wm.shell.transition.Transitions");
            hooks.tryHookAllMethods(transitions, "dispatchReady", new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam call) {
                    WorkspaceHost host = WorkspaceHost.currentInstance();
                    if (host != null && call.args.length == 1 && call.args[0] != null)
                        onTransitionReady(host, XposedHelpers.getObjectField(call.args[0], "mInfo"));
                }
            });
            installed = corners;
        });
        HookGuard.run("workspace app window corners", WorkspaceHost::log,
                () -> corners.installPageWindowCorners(loader));
        HookGuard.run("workspace unlock animation corners", WorkspaceHost::log,
                () -> corners.installUnlockCorners(loader));
    }

    static void onTransitionReady(WorkspaceHost host, Object info) {
        WorkspaceTaskCornerHooks corners = installed;
        if (corners == null) return;
        try {
            corners.mark(host, info);
        } catch (Throwable unavailable) {
            WorkspaceHost.log("workspace task corners unavailable: " + unavailable);
        }
    }

    @android.annotation.SuppressLint({"SoonBlockedPrivateApi", "DiscouragedPrivateApi"})
    private void installTransactionHooks(HookGuard.Session hooks) throws ReflectiveOperationException {
        Class<?> transaction = SurfaceControl.Transaction.class;
        XC_MethodHook radius = new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam call) {
                rewriteRadius(call);
            }
        };
        hooks.hookAllMethods(transaction, "setCornerRadius", radius);
        hooks.tryHookAllMethods(transaction, "setMiCornerRadii", radius);
        hooks.hookMethod(transaction.getDeclaredMethod("setMatrix", SurfaceControl.class,
                float.class, float.class, float.class, float.class), new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam call) throws Throwable {
                if (!call.hasThrowable())
                    updateMaximizeRadius(call, (float) Math.hypot((float) call.args[1], (float) call.args[3]));
            }
        });
        hooks.tryHookAllMethods(transaction, "setScale", new XC_MethodHook() {
            @Override protected void afterHookedMethod(MethodHookParam call) throws Throwable {
                if (!call.hasThrowable() && call.args.length == 3 && call.args[1] instanceof Float x)
                    updateMaximizeRadius(call, Math.abs(x));
            }
        });
    }

    private void installPageWindowCorners(ClassLoader loader) {
        HookGuard.install("workspace app window corners", loader, WorkspaceHost::log, hooks -> {
            Class<?> util = hooks.findClass("com.android.wm.shell.common.transition.MiuiTransitionHandlerUtil");
            hooks.hookAllMethods(util, "setRoundedCorners", new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam call) {
                    squarePageWindow(call);
                }
            });
        });
    }

    private synchronized void squarePageWindow(XC_MethodHook.MethodHookParam call) {
        if (call.args.length != 6 || !(call.args[5] instanceof Float radius) || radius <= 0f) return;
        Mark mark = current(call.args[1]);
        if (mark == null && call.args[2] != null) mark = pageTokens.get(call.args[2]);
        if (mark == null || mark.path != Path.PAGE || !live(mark)) return;
        // The organizer branch forwards the radius to the app renderer via WCT.
        // Use the existing surface-only branch so no app override needs restoring.
        call.args[2] = null;
        call.args[5] = 0f;
        report(mark, "workspace page radius cleared before app-window dispatch");
    }

    private void installUnlockCorners(ClassLoader loader) {
        HookGuard.install("workspace unlock target", loader, WorkspaceHost::log, hooks -> {
            Class<?> util = hooks.findClass("com.android.wm.shell.shared.TransitionUtil");
            hooks.hookAllMethods(util, "newTarget", new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam call) {
                    if (!call.hasThrowable()) rememberUnlockTarget(call);
                }
            });
        });
        installUnlockListener(loader, "com.android.keyguard.ext.KeyguardUnlockAnimationControllerExtKt",
                13, 5, 9, 10);
        installUnlockListener(loader, "com.android.systemui.keyguard.KeyguardUnlockAnimationController",
                9, 3, 1, 4);
    }

    private void installUnlockListener(ClassLoader loader, String owner, int count, int leash,
            int bounds, int radii) {
        Class<?> listener = XposedHelpers.findClassIfExists(owner + "$doUnLockAppAnima$animConfig$1", loader);
        if (listener == null) return;
        HookGuard.install("workspace unlock animation radii", loader, WorkspaceHost::log, hooks -> {
            hooks.hookAllConstructors(listener, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam call) {
                    if (call.args.length == count) squareUnlockAnimation(call.args, leash, bounds, radii);
                }
            });
        });
    }

    private synchronized void rememberUnlockTarget(XC_MethodHook.MethodHookParam call) {
        if (call.args.length < 5 || call.args[0] == null || call.getResult() == null || surfaces.isEmpty())
            return;
        if (!"android.window.TransitionInfo$Change".equals(call.args[0].getClass().getName())) return;
        Mark mark = current(invoke(call.args[0], "getLeash"));
        if (mark == null || mark.path != Path.UNLOCK) return;
        int layer = layerId(XposedHelpers.getObjectField(call.getResult(), "leash"));
        if (layer >= 0) remember(layer, mark);
    }

    private synchronized void squareUnlockAnimation(Object[] args, int leash, int bounds, int radii) {
        if (!(args[leash] instanceof SurfaceControl) || !(args[bounds] instanceof Rect)
                || !(args[radii] instanceof Float) || !(args[radii + 1] instanceof Float)) return;
        Mark mark = current(args[leash]);
        if (mark == null) mark = findUnlockLeash(args[leash]);
        if (mark == null || mark.path != Path.UNLOCK) return;
        args[radii] = 0f;
        args[radii + 1] = 0f;
        report(mark, "workspace unlock app animation radii cleared");
    }

    private static void report(Mark mark, String message) {
        if (mark.reported) return;
        mark.reported = true;
        WorkspaceHost.log(message);
    }

    private synchronized void mark(WorkspaceHost host, Object info) {
        if (info == null) return;
        boolean unlock = ((int) invoke(info, "getFlags") & KeyguardTransition.KEYGUARD_GOING_AWAY) != 0;
        if (unlock ? !unlockActive(host) : !active(host)) return;
        int type = (int) invoke(info, "getType");
        List<?> changes = (List<?>) invoke(info, "getChanges");
        if (changes == null) return;
        boolean page = !unlock && (type == 1 || type == 2) && ordinaryChanges(changes);
        for (Object change : changes) {
            Object token = invoke(change, "getContainer");
            if (token != null) pageTokens.remove(token);
            Object leash = invoke(change, "getLeash");
            int layer = layerId(leash);
            if (layer < 0) continue;
            surfaces.remove(layer);
            Path path = pathForChange(host, change, page, unlock);
            if (path != null) {
                String name = path == Path.UNLOCK ? (String) optional(leash, "getName") : null;
                Mark mark = new Mark(host, path, name);
                remember(layer, mark);
                if (path == Path.PAGE && token != null) {
                    if (pageTokens.size() >= 32) pageTokens.remove(pageTokens.keySet().iterator().next());
                    pageTokens.put(token, mark);
                }
                if (path != Path.PAGE) WorkspaceHost.log("workspace task corner transition " + path);
            }
        }
    }

    private static boolean ordinaryChanges(List<?> changes) {
        for (Object change : changes) {
            Object task = invoke(change, "getTaskInfo");
            if (task != null && !Integer.valueOf(1).equals(invoke(task, "getActivityType"))) return false;
        }
        return true;
    }

    private static Path pathForChange(WorkspaceHost host, Object change, boolean page, boolean unlock) {
        Object task = invoke(change, "getTaskInfo");
        int mode = (int) invoke(change, "getMode");
        boolean closing = mode == 2 || mode == 4;
        if (unlock) return task != null && (mode == 1 || mode == 3)
                && unlockTask(host, task, change) ? Path.UNLOCK : null;
        if (task != null && !fullscreenTask(host, task, change, closing)) return null;
        if (task != null && mode == 6 && fullscreenBounds(host, change, false)
                && Integer.valueOf(5).equals(optional(change, "getStartWindowMode"))) return Path.MAXIMIZE;
        if (!page || !fullscreenBounds(host, change, closing)) return null;
        if (task != null) return Path.PAGE;
        // A transition within a task may contain only activity changes.
        return optional(change, "getActivityComponent") instanceof ComponentName component
                && !"com.miui.home".equals(component.getPackageName())
                && Integer.valueOf(1).equals(optional(change,
                        closing ? "getStartWindowMode" : "getEndWindowMode")) ? Path.PAGE : null;
    }

    private static boolean unlockTask(WorkspaceHost host, Object task, Object change) {
        return Integer.valueOf(0).equals(invoke(change, "getEndDisplayId"))
                && host.slotRegistry.supportsTaskUser(XposedHelpers.getIntField(task, "userId"))
                && !host.slotRegistry.isSideToken(XposedHelpers.getObjectField(task, "token"))
                && Integer.valueOf(1).equals(invoke(task, "getActivityType"))
                && Integer.valueOf(1).equals(invoke(task, "getWindowingMode"))
                && Boolean.FALSE.equals(invoke(task, "hasParentTask"));
    }

    private static boolean fullscreenBounds(WorkspaceHost host, Object change, boolean start) {
        Rect bounds = (Rect) invoke(change, start ? "getStartAbsBounds" : "getEndAbsBounds");
        return Integer.valueOf(0).equals(invoke(change, start ? "getStartDisplayId" : "getEndDisplayId"))
                && bounds != null && bounds.left == 0 && bounds.top == 0
                && bounds.right == host.screenW && bounds.bottom == host.screenH;
    }

    private void remember(int layer, Mark mark) {
        if (surfaces.size() >= 32 && !surfaces.containsKey(layer))
            surfaces.remove(surfaces.keySet().iterator().next());
        surfaces.put(layer, mark);
    }

    private synchronized void rewriteRadius(XC_MethodHook.MethodHookParam call) {
        if (call.args.length < 2 || !(call.args[1] instanceof Float || call.args[1] instanceof float[])) return;
        Mark mark = current(call.args[0]);
        if (mark == null) mark = findUnlockLeash(call.args[0]);
        if (mark == null) return;
        if (mark.path == Path.MAXIMIZE) {
            mark.radiusMethod = (Method) call.method;
            mark.radiusArguments = call.args.clone();
            scaleRadii(mark.radiusArguments, 1f);
        }
        if (mark.factor != 1f) scaleRadii(call.args, mark.factor);
    }

    private Mark findUnlockLeash(Object surface) {
        if (surfaces.isEmpty() || !(surface instanceof SurfaceControl)
                || !(optional(surface, "getName") instanceof String name)
                || !name.endsWith("_transition-leash")) return null;
        for (Mark mark : surfaces.values()) {
            if (mark.path == Path.UNLOCK && mark.unlockTask != null && live(mark)
                    && (name.startsWith("Surface(name=" + mark.unlockTask + "#")
                    || name.startsWith("Surface(name=" + mark.unlockTask + ")"))) return mark;
        }
        return null;
    }

    private synchronized void updateMaximizeRadius(XC_MethodHook.MethodHookParam call, float scale) throws Throwable {
        Mark mark = current(call.args[0]);
        if (mark == null || mark.path != Path.MAXIMIZE) return;
        if (!Float.isFinite(scale) || scale <= 0f) return;
        float t = Math.max(0f, Math.min(1f, (scale - .85f) / .14f));
        float factor = 1f - t * t * (3f - 2f * t);
        if (mark.factor == factor) return;
        mark.factor = factor;
        if (mark.radiusMethod != null) {
            Object[] args = mark.radiusArguments.clone();
            args[0] = call.args[0];
            scaleRadii(args, factor);
            XposedBridge.invokeOriginalMethod(mark.radiusMethod, call.thisObject, args);
        }
    }

    private static void scaleRadii(Object[] args, float factor) {
        for (int i = 1; i < args.length; i++) {
            if (args[i] instanceof Float radius && radius >= 0f) {
                args[i] = radius * factor;
            } else if (args[i] instanceof float[] source) {
                float[] radii = source.clone();
                for (int j = 0; j < radii.length; j++) if (radii[j] >= 0f) radii[j] *= factor;
                args[i] = radii;
            }
        }
    }

    private static Object invoke(Object target, String method) {
        return XposedHelpers.callMethod(target, method);
    }

    private static Object optional(Object target, String method) {
        try {
            return invoke(target, method);
        } catch (NoSuchMethodError unavailable) {
            return null;
        }
    }

    private static int layerId(Object target) {
        return target instanceof SurfaceControl surface && surface.isValid()
                && optional(surface, "getLayerId") instanceof Integer id ? id : -1;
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

    private Mark current(Object surface) {
        if (surfaces.isEmpty()) return null;
        int layer = layerId(surface);
        Mark mark = surfaces.get(layer);
        if (mark == null) return null;
        if (live(mark)) return mark;
        surfaces.remove(layer);
        return null;
    }

    private static boolean live(Mark mark) {
        WorkspaceHost host = mark.host.get();
        return host != null && host.sceneEpoch == mark.scene && SystemClock.uptimeMillis() <= mark.expires
                && (mark.path == Path.UNLOCK ? unlockActive(host) : active(host));
    }

    private static boolean unlockActive(WorkspaceHost host) {
        return (host.scene == WorkspaceHost.ACTIVE || host.scene == WorkspaceHost.RESUMING)
                && host.workspaceOptions.keepOnLock && (host.retainedForLock
                || (host.unlockGeometryGraceEpoch == host.sceneEpoch
                && SystemClock.uptimeMillis() < host.unlockGeometryGraceUntil));
    }

    private static boolean active(WorkspaceHost host) {
        return host != null && host.scene == WorkspaceHost.ACTIVE && host.screenOn
                && !host.keyguardLocked && !host.suspendRequested;
    }
}
