package io.github.zerohomers0.onesteplite;

import android.content.Context;
import android.os.Binder;
import android.os.Parcel;
import java.util.Arrays;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedBridge;
import de.robv.android.xposed.XposedHelpers;

/** Read-only workspace state for the primary native launcher. */
final class LauncherCornerState {
    private static final int QUERY = 0x004f5343;
    private static final String INTERFACE = "android.view.IWindowManager";

    static void install(ClassLoader loader) {
        try {
            Class<?> stub = XposedHelpers.findClass(INTERFACE + "$Stub", loader);
            XposedBridge.hookAllMethods(stub, "onTransact", new XC_MethodHook() {
                @Override protected void beforeHookedMethod(MethodHookParam call) {
                    if ((int) call.args[0] != QUERY) return;
                    call.setResult(true);
                    Parcel reply = (Parcel) call.args[2];
                    if (reply == null) return;
                    try {
                        ((Parcel) call.args[1]).enforceInterface(INTERFACE);
                        reply.writeLong(dimensions());
                    } catch (RuntimeException failure) {
                        reply.writeLong(0);
                    }
                }
            });
        } catch (Throwable unavailable) {
            XposedBridge.log("OneStepLiteProbe: launcher corner state unavailable: " + unavailable);
        }
    }

    private static long dimensions() {
        Context context = HostEntry.sWmsContext;
        Object display = HostEntry.sDisplayContent;
        float scale = HostEntry.sZoomScale;
        int caller = Binder.getCallingUid();
        if (context == null || display == null || caller < 10000 || caller >= 20000
                || !(scale > 0f && scale < 1f) || HostEntry.sKeyguardZoom.sleeping()
                || !HostEntry.sZoomHostLease.alive()) return 0;
        String[] names = context.getPackageManager().getPackagesForUid(caller);
        if (names == null || !Arrays.asList(names).contains(Packages.LAUNCHER)) return 0;
        Object info = XposedHelpers.callMethod(display, "getDisplayInfo");
        int width = XposedHelpers.getIntField(info, "logicalWidth");
        int height = XposedHelpers.getIntField(info, "logicalHeight");
        return width > 0 && height > 0 ? ((long) width << 32) | height : 0;
    }
}
