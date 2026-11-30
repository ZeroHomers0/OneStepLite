package io.github.zerohomers0.onesteplite;

import android.view.MotionEvent;
import android.view.View;
import android.view.ViewTreeObserver;
import java.util.function.Consumer;

/** Own input while real task surfaces are borrowed; release on the final Host frame. */
final class TransitionInput {
    private static final long FINAL_FRAME_TIMEOUT_MS = 1000L;
    private final View root;
    private final Consumer<Boolean> changed;
    private final Consumer<String> log;
    private final Runnable acquireWindow, releaseWindow;
    private long generation;
    private boolean blocked, gesture;
    private ViewTreeObserver releaseObserver;
    private Runnable releaseFrame, releaseTimeout;

    TransitionInput(View root, Runnable acquireWindow, Runnable releaseWindow,
            Consumer<Boolean> changed, Consumer<String> log) {
        this.root = root; this.changed = changed; this.log = log;
        this.acquireWindow = acquireWindow; this.releaseWindow = releaseWindow;
        root.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View view) {}
            @Override public void onViewDetachedFromWindow(View view) {
                releaseNow(); gesture = false;
            }
        });
    }

    boolean block() {
        generation++;
        cancelFrameRelease();
        if (blocked) return true;
        try { acquireWindow.run(); set(true); return true; }
        catch (Throwable error) {
            releaseWindow.run(); log.accept("live input ownership unavailable: " + error); return false;
        }
    }

    void releaseAfterFrame() {
        final long expected = ++generation;
        cancelFrameRelease();
        Runnable release = () -> {
            if (generation != expected) return;
            cancelFrameRelease();
            set(false);
        };
        if (!root.isAttachedToWindow() || !root.isHardwareAccelerated()) { release.run(); return; }
        try {
            releaseObserver = root.getViewTreeObserver();
            releaseFrame = () -> root.post(release);
            releaseTimeout = () -> {
                log.accept("live input final Host frame timed out");
                release.run();
            };
            releaseObserver.registerFrameCommitCallback(releaseFrame);
            root.postDelayed(releaseTimeout, FINAL_FRAME_TIMEOUT_MS);
            root.invalidate();
        } catch (Throwable error) {
            log.accept("live input final frame unavailable: " + error); release.run();
        }
    }

    /** Drag-hover drops must reach the promoted main window before the finger lifts. */
    void releaseNow() {
        generation++;
        cancelFrameRelease();
        set(false);
    }

    private void cancelFrameRelease() {
        if (releaseTimeout != null) root.removeCallbacks(releaseTimeout);
        if (releaseObserver != null && releaseObserver.isAlive() && releaseFrame != null)
            releaseObserver.unregisterFrameCommitCallback(releaseFrame);
        releaseFrame = releaseTimeout = null;
        releaseObserver = null;
    }

    boolean consume(int action) {
        if (action == MotionEvent.ACTION_DOWN) gesture = blocked;
        boolean consume = blocked || gesture;
        if (action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) gesture = false;
        return consume;
    }

    private void set(boolean value) {
        if (blocked == value) return;
        if (!value) releaseWindow.run();
        blocked = value; changed.accept(value);
    }
}
