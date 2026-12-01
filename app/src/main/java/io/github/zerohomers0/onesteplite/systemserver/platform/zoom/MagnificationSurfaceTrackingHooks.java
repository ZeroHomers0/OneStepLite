package io.github.zerohomers0.onesteplite;

import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedHelpers;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.Consumer;

/** Tracks WM magnification surface identities without taking state ownership from the host. */
final class MagnificationSurfaceTrackingHooks {
    private static final ThreadLocal<FrameClearPass> frameClearPass = new ThreadLocal<>();

    private MagnificationSurfaceTrackingHooks() {}

    private static final class FrameClearPass {
        final Object display;
        final Object transaction;
        final FrameClearPass previous;
        final IdentityHashMap<Object, Boolean> cleared = new IdentityHashMap<>();
        boolean usable = true;

        FrameClearPass(Object display, Object transaction, FrameClearPass previous) {
            this.display = display;
            this.transaction = transaction;
            this.previous = previous;
        }

        void magnified(Object container) {
            try {
                // A later clear of this container or any ancestor must see the new spec.
                for (Object cursor = container; cursor != null;
                        cursor = XposedHelpers.callMethod(cursor, "getParent")) {
                    cleared.remove(cursor);
                    if (cursor == display) break;
                }
            } catch (Throwable unavailable) {
                usable = false;
            }
        }
    }

    interface State {
        boolean zoomed();
        Object displayContent();
        ZoomTarget zoomTarget();
        boolean finalSnapshot();
        Object finishInfo();
    }

    interface Surfaces {
        Object routeNativeFreeform(Object container, Object display, Object transaction,
                boolean finalSnapshot);
        Object routeLiveSwap(Object container, Object display, Object transaction,
                boolean finalSnapshot);
        Map<Object, Object> trackedSurfaces();
        void remember(Object container, Object spec);
        void stagePassBlur(Object display, Object transaction, Object spec);
    }

    interface Host {
        State state();
        Surfaces surfaces();
    }

    static void install(ClassLoader loader, Host host, Consumer<String> log) {
        try {
            Class<?> container = XposedHelpers.findClass(
                    "com.android.server.wm.WindowContainer", loader);
            Class<?> transaction = XposedHelpers.findClass(
                    "android.view.SurfaceControl$Transaction", loader);
            Class<?> spec = XposedHelpers.findClass("android.view.MagnificationSpec", loader);
            XposedHelpers.findAndHookMethod(container, "applyMagnificationSpec", transaction,
                    spec, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam p) {
                    ZoomTarget target = host.state().zoomTarget();
                    if (!host.state().zoomed() || target == null || target.display != host.state().displayContent()
                            || !Thread.holdsLock(target.globalLock)) return;
                    try {
                        boolean finalSnapshot = host.state().finalSnapshot();
                        boolean homeFinish = finalSnapshot && HomeTransitionMagnification.hasInfo(
                                host.state().finishInfo());
                        if (!homeFinish && HomeTransitionMagnification.owns(
                                p.thisObject, target.display)) {
                            p.setObjectExtra("onesteplite.sideMagnification", Boolean.TRUE);
                            p.setResult(null);
                            return;
                        }
                        if (SideMagnification.ownsGeometry(p.thisObject, target.display)) {
                            p.setObjectExtra("onesteplite.sideMagnification", Boolean.TRUE);
                            p.setResult(null);
                            return;
                        }
                        p.args[0] = host.surfaces().routeNativeFreeform(
                                p.thisObject, target.display, p.args[0], host.state().finalSnapshot());
                        p.args[0] = host.surfaces().routeLiveSwap(
                                p.thisObject, target.display, p.args[0], host.state().finalSnapshot());
                        Map<Object, Object> tracked = host.surfaces().trackedSurfaces();
                        if (!homeFinish && HomeTransitionMagnification.activeOn(target.display)) {
                            tracked = new java.util.IdentityHashMap<>(tracked);
                            tracked.entrySet().removeIf(entry ->
                                    HomeTransitionMagnification.owns(entry.getKey(), target.display));
                        }
                        MagnificationTree.prepare(p.thisObject, target.display,
                                p.args[0], p.args[1], tracked);
                        if (HostEntry.sZoomFrameApply && p.thisObject == target.display) {
                            FrameClearPass previous = frameClearPass.get();
                            // Reentrant root work may change geometry independently.
                            if (previous != null) previous.usable = false;
                            FrameClearPass pass = new FrameClearPass(target.display, p.args[0], previous);
                            p.setObjectExtra("onesteplite.frameClearPass", pass);
                            frameClearPass.set(pass);
                        }
                    } catch (Throwable error) {
                        log.accept("magnification replay surface cleanup skipped: " + error);
                    }
                }
                @Override protected void afterHookedMethod(MethodHookParam p) {
                    FrameClearPass opened = (FrameClearPass) p.getObjectExtra("onesteplite.frameClearPass");
                    try {
                        if (p.hasThrowable()) return;
                        if (!Boolean.TRUE.equals(p.getObjectExtra("onesteplite.sideMagnification"))) {
                            host.surfaces().remember(p.thisObject, p.args[1]);
                            FrameClearPass pass = frameClearPass.get();
                            if (pass != null && pass.usable && pass.transaction == p.args[0]
                                    && p.thisObject != pass.display) {
                                try {
                                    if (p.args[1] != null && XposedHelpers.getObjectField(
                                            p.thisObject, "mLastMagnificationSpec") == p.args[1])
                                        pass.magnified(p.thisObject);
                                } catch (Throwable unavailable) {
                                    pass.usable = false;
                                }
                            }
                        }
                        host.surfaces().stagePassBlur(p.thisObject, p.args[0], p.args[1]);
                    } finally {
                        if (opened != null) {
                            if (opened.previous == null) frameClearPass.remove();
                            else frameClearPass.set(opened.previous);
                        }
                    }
                }
            });
            installClearHook(container, transaction, host, log);
            log.accept("WM magnification surface identities tracked for exit reconciliation");
        } catch (Throwable error) {
            log.accept("WM magnification surface tracking unavailable: " + error);
        }
    }

    private static void installClearHook(Class<?> container, Class<?> transaction,
            Host host, Consumer<String> log) {
        XposedHelpers.findAndHookMethod(container, "clearMagnificationSpec", transaction,
                new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam p) {
                ZoomTarget target = host.state().zoomTarget();
                if (!host.state().zoomed() || target == null || target.display != host.state().displayContent()
                        || !Thread.holdsLock(target.globalLock)) return;
                try {
                    // Native clear recurses before apply. Skipping apply alone lets
                    // an older WM spec reset the TaskView leash to identity first.
                    boolean homeFinish = host.state().finalSnapshot()
                            && HomeTransitionMagnification.hasInfo(host.state().finishInfo());
                    if (!homeFinish
                            && HomeTransitionMagnification.owns(p.thisObject, target.display)) {
                        p.setObjectExtra("onesteplite.clearProtected", Boolean.TRUE);
                        p.setResult(null);
                        return;
                    }
                    if (SideMagnification.ownsGeometry(p.thisObject, target.display)) {
                        p.setObjectExtra("onesteplite.clearProtected", Boolean.TRUE);
                        p.setResult(null);
                        return;
                    }
                    FrameClearPass pass = frameClearPass.get();
                    if (pass != null && pass.usable && pass.transaction == p.args[0]) {
                        // Native apply clears an ancestor recursively before it descends.
                        // A second clear in the same transaction can reuse that result.
                        if (pass.cleared.containsKey(p.thisObject)) p.setResult(null);
                    }
                } catch (Throwable error) {
                    log.accept("side magnification clear guard unavailable: " + error);
                }
            }
            @Override protected void afterHookedMethod(MethodHookParam p) {
                if (!p.hasThrowable()) {
                    FrameClearPass pass = frameClearPass.get();
                    if (pass != null && pass.usable && pass.transaction == p.args[0]
                            && !Boolean.TRUE.equals(p.getObjectExtra("onesteplite.clearProtected")))
                        pass.cleared.put(p.thisObject, Boolean.TRUE);
                    host.surfaces().stagePassBlur(p.thisObject, p.args[0], null);
                }
            }
        });
    }

}
