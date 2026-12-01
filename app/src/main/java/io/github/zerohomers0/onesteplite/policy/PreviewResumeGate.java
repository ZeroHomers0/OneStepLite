package io.github.zerohomers0.onesteplite;

/**
 * Tracks one paused-preview resume attempt. A frozen preview is removed only
 * after both the organizer has reported the TaskView visible and the host has
 * committed a frame, so a late visibility callback cannot expose an empty cell.
 */
final class PreviewResumeGate {
    private final long bindingEpoch;
    private boolean visibilityObserved;
    private boolean frameObserved;
    private boolean released;

    PreviewResumeGate(long bindingEpoch) {
        this.bindingEpoch = bindingEpoch;
    }

    boolean matches(long bindingEpoch) {
        return bindingEpoch == this.bindingEpoch;
    }

    boolean onVisibility(long bindingEpoch) {
        if (!matches(bindingEpoch) || released) return false;
        visibilityObserved = true;
        return isReady();
    }

    boolean onFrame(long bindingEpoch) {
        if (!matches(bindingEpoch) || released) return false;
        frameObserved = true;
        return isReady();
    }

    boolean isReady() {
        return !released && visibilityObserved && frameObserved;
    }

    boolean release() {
        if (!isReady()) return false;
        released = true;
        return true;
    }

    boolean releaseAfterTimeout() {
        if (released || !visibilityObserved) return false;
        released = true;
        return true;
    }

    boolean visibilityObserved() {
        return visibilityObserved;
    }

    boolean frameObserved() {
        return frameObserved;
    }

    boolean isReleased() {
        return released;
    }

    void cancel() {
        released = true;
    }
}