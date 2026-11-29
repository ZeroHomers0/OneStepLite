package io.github.zerohomers0.onesteplite;

import android.graphics.Rect;
import de.robv.android.xposed.XposedHelpers;

/** Adds task geometry to the caller's existing SurfaceControl transaction. */
final class TaskSurfaceGeometry {
    private TaskSurfaceGeometry() {}

    static void appendUniformScale(Object tx, Object leash, float scale) {
        XposedHelpers.callMethod(tx, "setMatrix", leash, scale, 0f, 0f, scale);
    }

    static void appendPositionAndScale(Object tx, Object leash, float x, float y, float sx, float sy) {
        XposedHelpers.callMethod(tx, "setPosition", leash, x, y);
        XposedHelpers.callMethod(tx, "setMatrix", leash, sx, 0f, 0f, sy);
    }

    static void appendOriginScale(Object tx, Object leash, float scale) {
        appendUniformScale(tx, leash, scale);
        XposedHelpers.callMethod(tx, "setPosition", leash, 0f, 0f);
    }

    static void appendOriginGeometry(Object tx, Object leash, float scale, Rect crop) {
        appendOriginScale(tx, leash, scale);
        XposedHelpers.callMethod(tx, "setWindowCrop", leash, crop);
    }

    static void appendSideParent(Object tx, Object leash, Object parent, Rect crop) {
        XposedHelpers.callMethod(tx, "reparent", leash, parent);
        XposedHelpers.callMethod(tx, "setLayer", leash, 0);
        XposedHelpers.callMethod(tx, "setPosition", leash, 0f, 0f);
        XposedHelpers.callMethod(tx, "setWindowCrop", leash, crop);
    }
}
