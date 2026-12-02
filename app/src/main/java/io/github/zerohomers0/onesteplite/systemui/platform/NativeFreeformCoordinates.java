package io.github.zerohomers0.onesteplite;

import android.os.Build;
import android.view.MotionEvent;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/** Keeps OEM freeform coordinates in OneStepLite's main-region coordinate space. */
final class NativeFreeformCoordinates {
    private static final ThreadLocal<MotionEvent> velocityEvent = new ThreadLocal<>();
    private static final ThreadLocal<float[]> handlerTransform = new ThreadLocal<>();
    static void install(ClassLoader cl) {
        try {
            Class<?> touchState = XposedHelpers.findClass(
                    "com.android.wm.shell.multitasking.miuifreeform.MiuiFreeformModeTouchState", cl);
            Class<?> velocity = XposedHelpers.findClass(
                    "com.android.wm.shell.multitasking.common.MultiTaskingVelocityMonitor", cl);
            XposedHelpers.findAndHookMethod(velocity, "update", float[].class, new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam p) {
                    MotionEvent event = velocityEvent.get();
                    if (event == null || !(p.args[0] instanceof float[])
                            || ((float[]) p.args[0]).length != 2) return;
                    // MultiTaskSwitch's transformed spy already supplies logical getX/Y.
                    // TouchState alone samples getRawX/Y; never invert the event a second time.
                    p.args[0] = new float[]{event.getX(), event.getY()};
                }
            });
            XposedBridge.hookAllMethods(touchState, "handleMotionEvents", new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam p) {
                    p.setObjectExtra("onesteplitePreviousVelocityEvent", velocityEvent.get());
                    velocityEvent.remove();
                    if (p.args.length < 2 || !(p.args[0] instanceof MotionEvent)
                            || p.args[1] == null) return;
                    MotionEvent event = (MotionEvent) p.args[0];
                    if (!Integer.valueOf(0).equals(XposedHelpers.callMethod(event, "getDisplayId"))) return;
                    velocityEvent.set(event);
                    if (event.getActionMasked() == MotionEvent.ACTION_DOWN)
                        XposedBridge.log("OneStepLiteProbe: native freeform pointer logical="
                                + event.getX() + "," + event.getY() + " raw="
                                + event.getRawX() + "," + event.getRawY());
                }

                @Override protected void afterHookedMethod(MethodHookParam p) {
                    MotionEvent previous = (MotionEvent) p.getObjectExtra("onesteplitePreviousVelocityEvent");
                    if (previous == null) velocityEvent.remove();
                    else velocityEvent.set(previous);
                }
            });
            XposedBridge.log("OneStepLiteProbe: native freeform velocity uses monitor logical coordinates");
        } catch (Throwable error) {
            XposedBridge.log("OneStepLiteProbe: native freeform velocity mapping unavailable: " + error);
        }
        // HyperOS 2 requires the physical-to-logical mapping for the scaled main pane.
        if (Build.VERSION.INCREMENTAL.startsWith("OS2.")) {
            try {
                installPhysicalHandlerMapping(cl);
            } catch (Throwable error) {
                XposedBridge.log("OneStepLiteProbe: native freeform handler mapping unavailable: " + error);
            }
        }
    }

    private static void installPhysicalHandlerMapping(ClassLoader cl) {
        Class<?> handler = XposedHelpers.findClass(
                "com.android.wm.shell.multitasking.miuifreeform.MiuiFreeformModeGestureHandler", cl);
        XposedBridge.hookAllMethods(handler, "handleMotionEvents", new XC_MethodHook() {
            @Override protected void beforeHookedMethod(MethodHookParam p) {
                if (p.args.length < 1 || !(p.args[0] instanceof MotionEvent original)
                        || !Integer.valueOf(0).equals(XposedHelpers.callMethod(original, "getDisplayId"))
                        || !original.isFromSource(android.view.InputDevice.SOURCE_TOUCHSCREEN)) return;
                if (original.getActionMasked() == MotionEvent.ACTION_DOWN) {
                    handlerTransform.remove();
                    float[] active = WorkspaceWindowLayout.activeMainTransform();
                    android.graphics.Rect main = WorkspaceWindowLayout.activeMainBounds();
                    if (active != null && active.length == 3 && main != null
                            && active[0] > 0f && active[0] < 1f
                            && main.contains((int) original.getRawX(), (int) original.getRawY()))
                        handlerTransform.set(active);
                }
                float[] transform = handlerTransform.get();
                if (transform == null || transform.length != 3
                        || !Float.isFinite(transform[0]) || transform[0] <= 0f || transform[0] >= 1f
                        || !Float.isFinite(transform[1]) || !Float.isFinite(transform[2])) return;
                MotionEvent mapped = MotionEvent.obtain(original);
                mapped.offsetLocation(-transform[2], -transform[1]);
                XposedHelpers.callMethod(mapped, "scale", 1f / transform[0]);
                p.args[0] = mapped;
                p.setObjectExtra("onestepliteMappedFreeformEvent", mapped);
                if (original.getActionMasked() == MotionEvent.ACTION_DOWN)
                    XposedBridge.log("OneStepLiteProbe: native freeform handler mapped raw="
                            + original.getRawX() + "," + original.getRawY() + " to="
                            + mapped.getX() + "," + mapped.getY() + "/" + mapped.getRawX()
                            + "," + mapped.getRawY());
            }
            @Override protected void afterHookedMethod(MethodHookParam p) {
                Object mapped = p.getObjectExtra("onestepliteMappedFreeformEvent");
                if (mapped instanceof MotionEvent event) {
                    int action = event.getActionMasked();
                    event.recycle();
                    if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL)
                        handlerTransform.remove();
                }
            }
        });
    }
}
