package io.github.zerohomers0.onesteplite;

/** Short retries for rendering readiness, capped at four nominal frame intervals. */
final class FrameRetryDelay {
    private FrameRetryDelay() {}

    static int millis(int attempt) {
        return 16 << Math.min(attempt, 2);
    }
}
