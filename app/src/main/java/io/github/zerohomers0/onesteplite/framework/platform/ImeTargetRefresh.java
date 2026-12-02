package io.github.zerohomers0.onesteplite;

import java.util.function.Consumer;
import java.util.function.Predicate;
import de.robv.android.xposed.XposedHelpers;

/** Publish viewport, magnification and parent together on native input-target changes. */
final class ImeTargetRefresh {
    private static final int DISPLAY_LAYER = 0;

    private static volatile boolean fullWidthKeyboard;
    private boolean updating;

    static boolean setFullWidthKeyboard(boolean enabled) {
        if (fullWidthKeyboard == enabled) return false;
        fullWidthKeyboard = enabled;
        return true;
    }

    static void refreshFullWidthKeyboard(Object display, Consumer<String> log) {
        try {
            if (ImeWindow.current(display) == null) return;
            XposedHelpers.callMethod(display, "updateImeParent");
            ShellCompat.call(display, "reapplyMagnificationSpec",
                    XposedHelpers.callMethod(display, "getPendingTransaction"));
            XposedHelpers.callMethod(display, "assignWindowLayers", false);
            Object target = ImeWindow.inputTarget(display);
            if (target != null && XposedHelpers.callMethod(target, "getDisplayContent") == display)
                XposedHelpers.callMethod(target, "notifyInsetsChanged");
        } catch (Throwable error) {
            log.accept("workspace keyboard setting refresh unavailable: " + error);
        }
    }

    static boolean usesDisplayParent(Object display) {
        if (!fullWidthKeyboard || !TopRotation.phone(display)
                || XposedHelpers.getIntField(XposedHelpers.callMethod(display, "getConfiguration"),
                        "orientation") != 1) return false;
        Object window = ImeWindow.inputTarget(display);
        if (window == null || XposedHelpers.callMethod(window, "getDisplayContent") != display)
            return false;
        Object activity = XposedHelpers.getObjectField(window, "mActivityRecord");
        return activity != null
                && Integer.valueOf(1).equals(XposedHelpers.callMethod(window, "getWindowingMode"))
                && !Boolean.TRUE.equals(XposedHelpers.callMethod(activity, "hasFixedRotationTransform"));
    }

    static void refreshParent(Object display, Consumer<String> log) {
        if (!fullWidthKeyboard) return;
        try {
            if (ImeWindow.current(display) != null)
                XposedHelpers.callMethod(display, "updateImeParent");
        } catch (Throwable error) {
            log.accept("workspace IME parent refresh unavailable: " + error);
        }
    }

    static boolean usePlainDisplayLayer(Object display, Object transaction) {
        if (!usesDisplayParent(display) || ImeWindow.current(display) == null) return false;
        Object container = imeContainer(display);
        if (container == null || Boolean.TRUE.equals(XposedHelpers.callMethod(container, "isOrganized")))
            return false;
        Object surface = XposedHelpers.callMethod(container, "getSurfaceControl");
        if (!validSurface(surface)) return false;
        // The IME placeholder is above the magnification area in the display hierarchy.
        // A relative layer anchored to the focused app would put the keyboard back below the host.
        XposedHelpers.callMethod(transaction, "setLayer", surface, DISPLAY_LAYER);
        XposedHelpers.setObjectField(container, "mLastRelativeToLayer", null);
        XposedHelpers.setIntField(container, "mLastLayer", DISPLAY_LAYER);
        return true;
    }

    private static Object imeContainer(Object display) {
        if (ShellCompat.hasMethod(display.getClass(), "getImeContainer", 0)) {
            Object container = XposedHelpers.callMethod(display, "getImeContainer");
            if (container != null) return container;
        }
        Object container = optionalField(display, "mImeWindowsContainer");
        return container == null ? optionalField(display, "mImeContainer") : container;
    }

    private static Object optionalField(Object display, String name) {
        try { return XposedHelpers.getObjectField(display, name); }
        catch (NoSuchFieldError missing) { return null; }
    }

    private static boolean validSurface(Object surface) {
        return surface != null && Boolean.TRUE.equals(XposedHelpers.callMethod(surface, "isValid"));
    }

    void update(Object display, Predicate<Object> lease, Consumer<Object> configure) {
        if (updating || display == null) return;
        updating = true;
        try {
            ImeViewport.refreshLayering(display, lease);
            Object ime = ImeWindow.current(display);
            if (ime == null) return;
            configure.accept(ime);
            ShellCompat.call(display, "reapplyMagnificationSpec",
                    XposedHelpers.callMethod(display, "getPendingTransaction"));
            XposedHelpers.callMethod(display, "updateImeParent");
        } finally { updating = false; }
    }
}
