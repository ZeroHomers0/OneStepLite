package io.github.zerohomers0.onesteplite;

import android.graphics.Insets;
import android.graphics.Rect;
import android.view.WindowInsets;
import java.lang.reflect.Method;
import java.util.function.Consumer;
import java.util.function.DoubleSupplier;
import java.util.function.Supplier;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/** Converts the physical keyboard overlap to the focused main window's layout coordinates. */
final class FullWidthImeInsetsHooks {
    private static final int IME_TYPE = WindowInsets.Type.ime();

    private FullWidthImeInsetsHooks() {}

    static void install(ClassLoader loader, Supplier<Object> activeDisplay, DoubleSupplier zoomScale,
            DoubleSupplier zoomOffsetY, Consumer<String> log) {
        boolean installed = HookGuard.install("full-width IME insets", loader, log, hooks -> {
            Class<?> window = hooks.findClass("com.android.server.wm.WindowState");
            Class<?> state = hooks.findClass("android.view.InsetsState");
            if (ShellCompat.hasMethod(window, "fillInsetsState", state, boolean.class)) {
                hooks.hookMethod(window.getDeclaredMethod("fillInsetsState", state, boolean.class),
                        callback(log, true, activeDisplay, zoomScale, zoomOffsetY));
            } else {
                hooks.hookMethod(window.getDeclaredMethod("getCompatInsetsState"), callback(log, false, activeDisplay, zoomScale, zoomOffsetY));
            }
            hooks.tryHookAllMethods(window, "fillInsetsSourceControls", new XC_MethodHook() {
                private boolean reportedFailure;

                @Override protected void afterHookedMethod(MethodHookParam p) {
                    if (p.hasThrowable() || p.args.length != 2 || p.args[0] == null) return;
                    try {
                        float scale = (float) zoomScale.getAsDouble();
                        Rect screen = targetScreen(p.thisObject, activeDisplay.get(), scale);
                        if (screen != null) adjustControls(p.args[0], screen.height(), scale,
                                (float) zoomOffsetY.getAsDouble());
                    } catch (Throwable failure) {
                        if (!reportedFailure) log.accept("full-width IME hint unavailable: " + failure);
                        reportedFailure = true;
                    }
                }
            });
        });
        if (installed) deoptimizeDispatch(loader, log);
    }

    private static void deoptimizeDispatch(ClassLoader loader, Consumer<String> log) {
        try {
            Class<?> window = XposedHelpers.findClass("com.android.server.wm.WindowState", loader);
            for (Method method : window.getDeclaredMethods()) {
                String name = method.getName();
                if ("reportResized".equals(name) || "notifyInsetsControlChanged".equals(name))
                    XposedHelpers.callStaticMethod(XposedBridge.class, "deoptimizeMethod", method);
            }
        } catch (Throwable unavailable) {
            log.accept("full-width IME dispatch deoptimization unavailable: " + unavailable);
        }
    }

    private static XC_MethodHook callback(Consumer<String> log, boolean fillsState,
            Supplier<Object> activeDisplay, DoubleSupplier zoomScale, DoubleSupplier zoomOffsetY) {
        return new XC_MethodHook() {
            private boolean reportedFailure;
            private boolean reportedAdjustment;

            @Override protected void afterHookedMethod(MethodHookParam p) {
                if (p.hasThrowable()) return;
                Object state = fillsState ? p.args[0] : p.getResult();
                if (state == null) return;
                try {
                    float scale = (float) zoomScale.getAsDouble();
                    Rect screen = targetScreen(p.thisObject, activeDisplay.get(), scale);
                    if (screen == null) return;
                    Object source = adjustedSource(state, screen.height(), scale,
                            (float) zoomOffsetY.getAsDouble());
                    if (source == null) return;
                    Object output = fillsState ? state : XposedHelpers.newInstance(state.getClass(), state);
                    XposedHelpers.callMethod(output, "addSource", source);
                    if (!fillsState) p.setResult(output);
                    if (!reportedAdjustment) {
                        log.accept("full-width IME resize compensation active");
                        reportedAdjustment = true;
                    }
                } catch (Throwable failure) {
                    if (!reportedFailure) log.accept("full-width IME insets unavailable: " + failure);
                    reportedFailure = true;
                }
            }
        };
    }

    private static Rect targetScreen(Object window, Object display, float scale) {
        if (display == null || !(scale > 0f && scale < 1f)
                || !ImeTargetRefresh.usesDisplayParent(display) || ImeWindow.inputTarget(display) != window)
            return null;
        Object task = XposedHelpers.callMethod(window, "getTask");
        if (task == null) return null;
        Rect screen = (Rect) XposedHelpers.callMethod(display, "getBounds");
        return screen.equals(XposedHelpers.callMethod(task, "getBounds")) ? screen : null;
    }

    static Object adjustedSource(Object state, int height, float scale, float offsetY) {
        int count = (int) XposedHelpers.callMethod(state, "sourceSize");
        for (int i = 0; i < count; i++) {
            Object source = XposedHelpers.callMethod(state, "sourceAt", i);
            if (!Integer.valueOf(IME_TYPE).equals(XposedHelpers.callMethod(source, "getType"))
                    || !Boolean.TRUE.equals(XposedHelpers.callMethod(source, "isVisible"))) continue;
            Rect frame = (Rect) XposedHelpers.callMethod(source, "getFrame");
            Rect visible = visibleFrame(source);
            int top = adjustedTop(frame, height, scale, offsetY);
            int visibleTop = adjustedTop(visible, height, scale, offsetY);
            if (top == frame.top && (visible == null || visibleTop == visible.top)) continue;
            Object copy = XposedHelpers.newInstance(source.getClass(), source);
            if (top != frame.top)
                XposedHelpers.callMethod(copy, "setFrame", frame.left, top, frame.right, frame.bottom);
            if (visible != null && visibleTop != visible.top)
                XposedHelpers.callMethod(copy, "setVisibleFrame",
                        new Rect(visible.left, visibleTop, visible.right, visible.bottom));
            return copy;
        }
        return null;
    }

    private static Rect visibleFrame(Object source) {
        try { return (Rect) XposedHelpers.callMethod(source, "getVisibleFrame"); }
        catch (NoSuchMethodError unavailable) { return null; }
    }

    private static int adjustedTop(Rect frame, int height, float scale, float offsetY) {
        if (frame == null) return 0;
        if (frame.isEmpty() || frame.top <= 0) return frame.top;
        int inset = logicalBottomInset(frame.height(), height, scale, offsetY);
        return Math.max(0, frame.bottom - inset);
    }

    static void adjustControls(Object output, int height, float scale, float offsetY) {
        Object[] controls = (Object[]) XposedHelpers.callMethod(output, "get");
        if (controls == null) return;
        for (int i = 0; i < controls.length; i++) {
            Object control = controls[i];
            if (control == null || !Integer.valueOf(IME_TYPE).equals(
                    XposedHelpers.callMethod(control, "getType"))) continue;
            Insets hint = (Insets) XposedHelpers.callMethod(control, "getInsetsHint");
            if (hint == null) continue;
            int bottom = logicalBottomInset(hint.bottom, height, scale, offsetY);
            if (bottom <= hint.bottom) continue;
            Object copy = XposedHelpers.newInstance(control.getClass(), control);
            XposedHelpers.setObjectField(copy, "mInsetsHint",
                    Insets.of(hint.left, hint.top, hint.right, bottom));
            Object[] adjusted = controls.clone();
            adjusted[i] = copy;
            XposedHelpers.callMethod(output, "set", adjusted, false);
            return;
        }
    }

    static int logicalBottomInset(int inset, int height, float scale, float offsetY) {
        if (inset <= 0 || height <= 0 || !(scale > 0f && scale < 1f) || !Float.isFinite(offsetY)) return inset;
        float bottomGap = height - (offsetY + height * scale);
        int overlap = (int) Math.ceil((inset - bottomGap) / scale);
        return Math.max(inset, Math.min(height, overlap));
    }
}
