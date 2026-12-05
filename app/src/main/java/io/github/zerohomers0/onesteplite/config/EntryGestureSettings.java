package io.github.zerohomers0.onesteplite;

import android.content.Context;
import android.provider.Settings;

/** Adjusts the bottom start band to include the visible system gesture line. */
final class EntryGestureSettings {
    static final float MAX_BOTTOM_EDGE_DP = 16f;
    private EntryGestureSettings() {}

    static int bottomEdgePx(Context context, float density) {
        boolean hidden = false;
        try {
            hidden = Settings.Global.getInt(context.getContentResolver(), "hide_gesture_line", 0) == 1;
        } catch (RuntimeException unavailable) {
            // Treat an unavailable flag as a visible gesture line.
        }
        return Math.round((hidden ? 8f : MAX_BOTTOM_EDGE_DP) * density);
    }
}
