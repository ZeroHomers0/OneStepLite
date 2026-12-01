package io.github.zerohomers0.onesteplite;

/**
 * Immutable task-layout identity used by handoff and rollback paths. Keeping the
 * snapshot free of Android types lets the same checks run in the JVM suites.
 */
final class TaskLayoutSnapshot {
    final int taskId;
    final Object token;
    final int userId;
    final int displayId;
    final int left;
    final int top;
    final int right;
    final int bottom;
    final int densityDpi;
    final int windowingMode;
    final int resizeMode;

    private TaskLayoutSnapshot(int taskId, Object token, int userId, int displayId,
            int left, int top, int right, int bottom, int densityDpi,
            int windowingMode, int resizeMode) {
        this.taskId = taskId;
        this.token = token;
        this.userId = userId;
        this.displayId = displayId;
        this.left = left;
        this.top = top;
        this.right = right;
        this.bottom = bottom;
        this.densityDpi = densityDpi;
        this.windowingMode = windowingMode;
        this.resizeMode = resizeMode;
    }

    static TaskLayoutSnapshot capture(int taskId, Object token, int userId, int displayId,
            int left, int top, int right, int bottom, int densityDpi,
            int windowingMode, int resizeMode) {
        return new TaskLayoutSnapshot(taskId, token, userId, displayId, left, top,
                right, bottom, densityDpi, windowingMode, resizeMode);
    }

    boolean sameBinding(TaskLayoutSnapshot other) {
        return other != null && taskId == other.taskId
                && token != null && token.equals(other.token)
                && userId == other.userId && displayId == other.displayId;
    }

    boolean sameLayout(TaskLayoutSnapshot other) {
        return other != null && left == other.left && top == other.top
                && right == other.right && bottom == other.bottom
                && densityDpi == other.densityDpi
                && windowingMode == other.windowingMode
                && resizeMode == other.resizeMode;
    }

    boolean restoreRequired(TaskLayoutSnapshot current) {
        return !sameBinding(current) || !sameLayout(current);
    }

    boolean isValid() {
        return taskId >= 0 && token != null && userId >= 0 && displayId >= 0
                && right >= left && bottom >= top && densityDpi >= 0
                && windowingMode >= -1 && resizeMode >= -1;
    }

    int width() {
        return Math.max(0, right - left);
    }

    int height() {
        return Math.max(0, bottom - top);
    }

    String describe() {
        return "task=" + taskId + " user=" + userId + " display=" + displayId
                + " bounds=" + left + ',' + top + ',' + right + ',' + bottom
                + " density=" + densityDpi + " mode=" + windowingMode
                + " resize=" + resizeMode;
    }
}