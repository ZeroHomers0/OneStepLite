package io.github.zerohomers0.onesteplite;

import android.graphics.Bitmap;
import android.hardware.HardwareBuffer;
import android.view.SurfaceControl;
import de.robv.android.xposed.XposedHelpers;

final class NativeSideTaskControl {
    private NativeSideTaskControl() {}

    static Bitmap capture(Object leash) {
        Bitmap source = null;
        HardwareBuffer buffer = null;
        try {
            ClassLoader loader = SurfaceControl.class.getClassLoader();
            Class<?> capture = XposedHelpers.findClassIfExists("android.window.ScreenCaptureInternal", loader);
            if (capture == null) capture = XposedHelpers.findClass("android.window.ScreenCapture", loader);
            Class<?> builder = XposedHelpers.findClass(capture.getName() + "$LayerCaptureArgs$Builder", loader);
            Object args = XposedHelpers.newInstance(builder, leash);
            XposedHelpers.callMethod(args, "setFrameScale", .5f);
            Object result = XposedHelpers.callStaticMethod(capture, "captureLayers", XposedHelpers.callMethod(args, "build"));
            if (result == null) return null;
            buffer = (HardwareBuffer) XposedHelpers.callMethod(result, "getHardwareBuffer");
            if (Boolean.TRUE.equals(XposedHelpers.callMethod(result, "containsSecureLayers"))) return null;
            source = (Bitmap) XposedHelpers.callMethod(result, "asBitmap");
            if (source == null || (long) source.getWidth() * source.getHeight() > 2_000_000) return null;
            return source.copy(Bitmap.Config.ARGB_8888, false);
        } catch (Throwable unsupported) {
            return null;
        } finally {
            if (source != null) source.recycle();
            if (buffer != null) buffer.close();
        }
    }

    static boolean setHidden(Object token, boolean hidden) {
        try {
            Object wct = TransactionCompat.newWindowTransaction();
            XposedHelpers.callMethod(wct, "setHidden", token, hidden);
            return WorkspaceNativeHooks.applyWct(hidden ? "pause-side-task" : "resume-side-task", wct);
        } catch (Throwable unsupported) {
            return false;
        }
    }
}
