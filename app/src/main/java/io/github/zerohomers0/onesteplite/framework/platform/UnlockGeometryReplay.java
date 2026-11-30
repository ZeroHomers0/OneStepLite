package io.github.zerohomers0.onesteplite;

import android.os.Parcel;
import android.view.SurfaceControl;

/** A reusable copy of the authenticated WM geometry, only for this unlock's native finish. */
final class UnlockGeometryReplay {
    enum Result {
        APPLIED,
        STALE_GEOMETRY,
        NO_SNAPSHOT,
        STALE_SCENE;

        boolean applied() { return this == APPLIED || this == STALE_GEOMETRY; }
    }

    private Parcel snapshot;
    private long epoch;
    private float scale, x, y;

    synchronized void capture(SurfaceControl.Transaction source, long scene, float s, float ox, float oy) {
        clear();
        Parcel copy = Parcel.obtain();
        try {
            source.writeToParcel(copy, 0);
            snapshot = copy;
            epoch = scene; scale = s; x = ox; y = oy;
        } catch (RuntimeException | Error failure) {
            copy.recycle();
            throw failure;
        }
    }

    synchronized Result appendDetailed(SurfaceControl.Transaction target, long scene,
            float s, float ox, float oy) {
        if (snapshot == null) return Result.NO_SNAPSHOT;
        if (scene != epoch) return Result.STALE_SCENE;
        boolean staleGeometry = s != scale || ox != x || oy != y;
        snapshot.setDataPosition(0);
        // merge consumes its source. Decode a fresh native transaction for each
        // marked finish, rather than reusing the already-applied acknowledgement.
        try (SurfaceControl.Transaction replay = SurfaceControl.Transaction.CREATOR.createFromParcel(snapshot)) {
            target.merge(replay);
        }
        // A layout race must not fall back to an identity/fullscreen task. The
        // authenticated native snapshot is repaired to the current layout after
        // reveal; identity is visually worse and can expose the full-screen frame.
        return staleGeometry ? Result.STALE_GEOMETRY : Result.APPLIED;
    }

    synchronized boolean append(SurfaceControl.Transaction target, long scene, float s, float ox, float oy) {
        return appendDetailed(target, scene, s, ox, oy).applied();
    }

    synchronized void clear() {
        if (snapshot != null) snapshot.recycle();
        snapshot = null;
    }
}
