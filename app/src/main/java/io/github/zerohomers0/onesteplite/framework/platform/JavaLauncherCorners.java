package io.github.zerohomers0.onesteplite;

import android.graphics.Rect;
import android.view.SurfaceControl;
import java.lang.reflect.Method;
import java.util.LinkedHashMap;
import java.util.Map;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/** Adapts the Java launcher's fullscreen task animation transactions. */
final class JavaLauncherCorners {
    private static final float MAXIMIZE_START_SCALE = 0.74f;
    private static final float MAXIMIZE_SCALE_RANGE = 0.25f;
    private record Viewport(int width, int height) {}
    private static final class Frame {
        float factor = 1f;
        Object[] radius;
        Method method;
    }

    private final Map<Integer, Frame> frames = new LinkedHashMap<>();
    private volatile Viewport viewport;

    // LSPosed resolves and hooks this hidden method in the launcher process.
    @android.annotation.SuppressLint({"SoonBlockedPrivateApi", "DiscouragedPrivateApi"})
    void install(ClassLoader loader) {
        HookGuard.install("Java launcher corners", loader, XposedBridge::log, hooks -> {
            Class<?> target = hooks.findClass("android.view.RemoteAnimationTarget");
            Class<?> tx = SurfaceControl.Transaction.class;
            hooks.hookAllConstructors(target, new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam call) {
                    if (!call.hasThrowable() && viewport != null) track(call.thisObject);
                }
            });
            XC_MethodHook radius = new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam call) {
                    if (viewport != null) setRadius(call);
                }
            };
            hooks.hookAllMethods(tx, "setCornerRadius", radius);
            hooks.tryHookAllMethods(tx, "setMiCornerRadii", radius);
            hooks.hookMethod(tx.getDeclaredMethod("setMatrix", SurfaceControl.class,
                    float.class, float.class, float.class, float.class), new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam call) throws Throwable {
                    if (!call.hasThrowable() && viewport != null) {
                        float x = (float) Math.hypot((float) call.args[1], (float) call.args[3]);
                        float y = (float) Math.hypot((float) call.args[2], (float) call.args[4]);
                        updateScale(call, Math.min(x, y));
                    }
                }
            });
            hooks.tryHookAllMethods(tx, "setScale", new XC_MethodHook() {
                @Override protected void afterHookedMethod(MethodHookParam call) throws Throwable {
                    if (!call.hasThrowable() && viewport != null && call.args.length == 3
                            && call.args[1] instanceof Float x && call.args[2] instanceof Float y)
                        updateScale(call, Math.min(Math.abs(x), Math.abs(y)));
                }
            });
        });
    }

    synchronized void setViewport(int width, int height) {
        Viewport next = width > 0 && height > 0 ? new Viewport(width, height) : null;
        if (java.util.Objects.equals(next, viewport)) return;
        frames.clear();
        viewport = next;
    }

    private synchronized void track(Object target) {
        Viewport current = viewport;
        if (current == null) return;
        int mode = XposedHelpers.getIntField(target, "mode");
        if ((mode != 0 && mode != 1) || XposedHelpers.getIntField(target, "taskId") <= 0) return;
        Object config = XposedHelpers.getObjectField(target, "windowConfiguration");
        if (config == null || !Integer.valueOf(1).equals(XposedHelpers.callMethod(config, "getActivityType"))
                || !Integer.valueOf(1).equals(XposedHelpers.callMethod(config, "getWindowingMode"))) return;
        Rect bounds = (Rect) XposedHelpers.getObjectField(target, "screenSpaceBounds");
        if (bounds == null || bounds.left != 0 || bounds.top != 0
                || bounds.right != current.width() || bounds.bottom != current.height()) return;
        Object leash = XposedHelpers.getObjectField(target, "leash");
        if (!(leash instanceof SurfaceControl surface) || !surface.isValid()) return;
        int id = (int) XposedHelpers.callMethod(surface, "getLayerId");
        if (id < 0 || frames.containsKey(id)) return;
        if (frames.size() == 32) frames.remove(frames.keySet().iterator().next());
        frames.put(id, new Frame());
    }

    private synchronized void setRadius(XC_MethodHook.MethodHookParam call) {
        if (call.args.length < 2) return;
        Object radii = call.args[1];
        if (!(radii instanceof Float) && !(radii instanceof float[])) return;
        Frame frame = find(call.args[0]);
        if (frame == null) return;
        frame.method = (Method) call.method;
        frame.radius = call.args.clone();
        frame.radius[0] = null;
        CornerRadii.scaleRadii(frame.radius, 1f);
        if (frame.factor != 1f) CornerRadii.scaleRadii(call.args, frame.factor);
    }

    private void updateScale(XC_MethodHook.MethodHookParam call, float scale) throws Throwable {
        if (!Float.isFinite(scale) || scale <= 0f) return;
        float progress = Math.max(0f, Math.min(1f, (scale - MAXIMIZE_START_SCALE) / MAXIMIZE_SCALE_RANGE));
        float factor = 1f - progress * progress * (3f - 2f * progress);
        Method method;
        Object[] radius;
        synchronized (this) {
            Frame frame = find(call.args[0]);
            if (frame == null || frame.factor == factor) return;
            frame.factor = factor;
            if (frame.radius == null) return;
            method = frame.method;
            radius = frame.radius.clone();
            radius[0] = call.args[0];
            CornerRadii.scaleRadii(radius, factor);
        }
        XposedBridge.invokeOriginalMethod(method, call.thisObject, radius);
    }

    private Frame find(Object leash) {
        if (viewport == null || frames.isEmpty() || !(leash instanceof SurfaceControl surface)
                || !surface.isValid()) return null;
        return frames.get((int) XposedHelpers.callMethod(surface, "getLayerId"));
    }
}
