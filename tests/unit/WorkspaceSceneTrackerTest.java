package io.github.zerohomers0.onesteplite;

public final class WorkspaceSceneTrackerTest {
    private static int checks;
    private static void check(boolean value, String name) {
        if (!value) throw new AssertionError(name);
        checks++;
    }
    public static void main(String[] args) {
        check(WorkspaceSceneTracker.allowed(0, 1), "active may suspend");
        check(WorkspaceSceneTracker.allowed(3, 0), "resuming may become active");
        check(!WorkspaceSceneTracker.allowed(2, 1), "suspended cannot jump into suspending");
        WorkspaceSceneTracker tracker = new WorkspaceSceneTracker();
        int[] observed = {-1, -1};
        WorkspaceSceneTracker.installObserver(scene -> observed[0] = scene);
        check(tracker.observe(0) == null, "first observation establishes scene");
        check(observed[0] == 0, "scene observer receives the active transition");
        check(tracker.observe(2) != null, "invalid jump is reported");
        check(observed[0] == 2, "scene observer receives later transitions");
        WorkspaceSceneTracker.installObserver(null);
        check(tracker.snapshot().contains("SUSPENDED"), "snapshot exposes current scene");
        System.out.println("WorkspaceSceneTracker checks=" + checks + " passed");
    }
}
