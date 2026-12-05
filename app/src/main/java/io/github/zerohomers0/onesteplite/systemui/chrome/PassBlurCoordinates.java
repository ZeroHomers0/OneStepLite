package io.github.zerohomers0.onesteplite;

import android.view.SurfaceControl;
import de.robv.android.xposed.XposedHelpers;

/** Publish the workspace sampling coordinates to the OEM compositor. */
final class PassBlurCoordinates {
    private Object display;
    private SurfaceControl surface;
    private Object panelDisplay;
    private Object panel;
    private Object panelRestoreDisplay;
    private Object closedPanelDisplay;

    void setPanelClosed(Object owner, boolean closed) {
        closedPanelDisplay = closed ? owner : null;
        if (closed) queuePanelRestore(owner);
    }

    boolean panelClosed(Object owner) {
        return closedPanelDisplay == owner;
    }

    Object panel(Object owner) {
        return panelDisplay == owner ? panel : null;
    }

    boolean updatePanel(Object owner, Object focusedPanel, boolean departingPanelShown) {
        Object previous = panel(owner);
        panel = focusedPanel != null ? focusedPanel : departingPanelShown ? previous : null;
        panelDisplay = panel == null ? null : owner;
        return (previous == null) != (panel == null);
    }

    void queuePanelRestore(Object owner) {
        panelRestoreDisplay = owner;
    }

    boolean takePanelRestore(Object owner) {
        if (panelRestoreDisplay != owner) return false;
        panelRestoreDisplay = null;
        return true;
    }

    boolean stage(Object owner, Object transaction, float scale, float x, float y, boolean fullWidth) {
        if (owner == null || transaction == null || !Float.isFinite(scale)
                || scale <= 0f || scale > 1f || !Float.isFinite(x) || !Float.isFinite(y)
                || (scale == 1f && (x != 0f || y != 0f))
                || !Integer.valueOf(0).equals(XposedHelpers.callMethod(owner, "getDisplayId")))
            return false;
        if (surface == null) {
            if (scale == 1f) return false;
            Object builder = XposedHelpers.newInstance(SurfaceControl.Builder.class);
            // OS2 recognizes FullscreenMagnification:0; OS3 recognizes AppZoomOut:0.
            // Both exact shipped compositor branches consume the same coordinate hint.
            // Actual RequestedLayerState::merge recognizes its native substring
            // before setMagnifyPos/Scale. This hidden, unparented container carries
            // no content and never replaces or reparents an application layer.
            XposedHelpers.callMethod(builder, "setName", "OneStepLite/FullscreenMagnification:0/AppZoomOut:0");
            XposedHelpers.callMethod(builder, "setContainerLayer");
            XposedHelpers.callMethod(builder, "setHidden", true);
            surface = (SurfaceControl) XposedHelpers.callMethod(builder, "build");
            display = owner;
        }
        if (display != owner || surface == null
                || !Boolean.TRUE.equals(XposedHelpers.callMethod(surface, "isValid"))) return false;
        // Magnification can reapply while the display traversal still remembers the previous mode.
        boolean physical = fullWidth && panel(owner) != null && !launcherBelowPanel(owner);
        float hintScale = physical ? 1f : scale;
        XposedHelpers.callMethod(transaction, "setMatrix", surface, hintScale, 0f, 0f, hintScale);
        XposedHelpers.callMethod(transaction, "setPosition", surface, physical ? 0f : x, physical ? 0f : y);
        // Keep this process-owned handle at identity after exit. Releasing it
        // before the borrowed transaction commits can discard the final reset.
        // System-server death releases the handle with its compositor client.
        return true;
    }

    private static boolean launcherBelowPanel(Object display) {
        try {
            // Panel focus moves to SystemUI, while the underlying activity stays focused for WM.
            Object app = XposedHelpers.getObjectField(display, "mFocusedApp");
            return app != null && Packages.LAUNCHER.equals(XposedHelpers.getObjectField(app, "packageName"));
        } catch (RuntimeException | LinkageError unavailable) {
            return false;
        }
    }
}
