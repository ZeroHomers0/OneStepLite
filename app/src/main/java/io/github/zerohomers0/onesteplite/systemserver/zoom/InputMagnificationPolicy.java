package io.github.zerohomers0.onesteplite;

/** Decides which windows the magnification tree must force into the zoom path. */
final class InputMagnificationPolicy {
    private static final int PRIVATE_FLAG_EXCLUDE_FROM_MAGNIFICATION = 0x08000000;

    private InputMagnificationPolicy() {}

    static boolean shouldForceMagnification(int windowType, int privateFlags) {
        if (windowType == WindowTypes.MAGNIFICATION_OVERLAY || windowType == WindowTypes.BUBBLE_LAYER
                || windowType == WindowTypes.BRIGHTNESS_LAYER) return false;
        if (windowType == 2011 || windowType == 2012 || windowType == WindowTypes.GESTURE_NAVIGATION) return true;
        return (privateFlags & PRIVATE_FLAG_EXCLUDE_FROM_MAGNIFICATION) != 0;
    }

    static boolean shouldForceMagnification(int windowType, int privateFlags,
            String packageName, CharSequence title) {
        if (shouldExcludeFromMagnification(windowType, packageName, title)) return false;
        // A DISPLAY_OVERLAY is normally outside magnification. Its native slide
        // must share the main transform before the stationary token crop can work.
        if (windowType == WindowTypes.DISPLAY_OVERLAY && Packages.SECURITY_CENTER.equals(packageName)
                && title != null && "DockAssistantView".contentEquals(title)) return true;
        // OS4's real permission capsule, dot, RemoteViews and touch area share
        // this window. Admit the whole native window, without changing its state.
        if (windowType == WindowTypes.SYSTEM_UI_DIALOG && Packages.SYSTEM_UI.equals(packageName)
                && title != null && "FlaresView".contentEquals(title)) return true;
        // The independent pin icon window must share WM's visual and input
        // transform. Other bubble-layer gesture windows keep their native policy.
        if (windowType == WindowTypes.BUBBLE_LAYER && Packages.SYSTEM_UI.equals(packageName)
                && title != null && "MiuiBubbles".contentEquals(title)) return true;
        return shouldForceMagnification(windowType, privateFlags);
    }

    static boolean workspaceSystemBar(int type,String packageName,CharSequence title) {
        if(!Packages.SYSTEM_UI.equals(packageName))return false;
        if(type==WindowTypes.STATUS_BAR || type==WindowTypes.NOTIFICATION_SHADE)return true;
        if(title==null)return false;
        return "ControlCenter".contentEquals(title) || "ControlCenterWindow".contentEquals(title)
                || "DynamicIslandWindow".contentEquals(title)
                || type==WindowTypes.SYSTEM_UI_DIALOG && "FlaresView".contentEquals(title);
    }

    static boolean hyperOs4Island(String build,int type,String packageName,CharSequence title) {
        return build!=null && build.startsWith("OS4.") && type==2009
                && "miui.systemui.plugin".equals(packageName)
                && title!=null && "DynamicIslandWindow".contentEquals(title);
    }

    static boolean temporaryStatusBarParent(String child,String parent) {
        return parent.matches("TempStatusBarLeash(?:#[0-9]+)?")
                && child.matches("(?:[0-9a-f]+ )?StatusBar(?:#[0-9]+)?");
    }

    static boolean fakeSwitchStatusBar(String layer) {
        return layer.matches("Miui Fake StatusBar(?:#[0-9]+)?");
    }

    static boolean physicalPanelSampling(String build,boolean fullWidth,int type,String pkg,CharSequence title) {
        return fullWidth && build!=null && build.startsWith("OS4.") && title!=null
                && (notificationShade(type,pkg,title)
                    || (Packages.SYSTEM_UI.equals(pkg) || "miui.systemui.plugin".equals(pkg))
                    && ("ControlCenter".contentEquals(title) || "ControlCenterWindow".contentEquals(title)));
    }

    static boolean notificationShade(int type,String pkg,CharSequence title) {
        return type==WindowTypes.NOTIFICATION_SHADE && Packages.SYSTEM_UI.equals(pkg)
                && title!=null && "NotificationShade".contentEquals(title);
    }

    static boolean shouldExcludeFromMagnification(int windowType,
            String packageName, CharSequence title) {
        if (!Packages.SYSTEM_UI.equals(packageName) || title == null) return false;
        if (windowType == 2018)
            return "gxzw_icon".contentEquals(title) || "gxzw_touch".contentEquals(title);
        if (windowType == 2015) return "gxzw_anim".contentEquals(title);
        if (windowType == 2009) return "OneStepLiteNativeBiometricPrompt".contentEquals(title);
        return windowType == 2021 && "hbm_overlay".contentEquals(title);
    }
}
