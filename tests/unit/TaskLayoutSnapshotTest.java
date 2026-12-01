package io.github.zerohomers0.onesteplite;

public final class TaskLayoutSnapshotTest {
    private static int checks;

    public static void main(String[] args) {
        Object token = new Object();
        TaskLayoutSnapshot saved = TaskLayoutSnapshot.capture(
                41, token, 0, 0, 0, 0, 1080, 2460, 420, 6, 1);
        TaskLayoutSnapshot same = TaskLayoutSnapshot.capture(
                41, token, 0, 0, 0, 0, 1080, 2460, 420, 6, 1);
        TaskLayoutSnapshot moved = TaskLayoutSnapshot.capture(
                41, token, 0, 0, 0, 0, 1080, 2460, 420, 1, 1);

        check(saved.isValid(), "valid layout snapshot is accepted");
        check(saved.width() == 1080 && saved.height() == 2460, "snapshot keeps dimensions");
        check(saved.sameBinding(same), "same task/user/display/token keeps binding identity");
        check(saved.sameLayout(same), "identical layout compares equal");
        check(!saved.restoreRequired(same), "identical layout needs no restore");
        check(saved.sameBinding(moved), "windowing change keeps binding identity");
        check(!saved.sameLayout(moved), "windowing change is a layout change");
        check(saved.restoreRequired(moved), "changed layout requires restore");

        Object replacement = new Object();
        TaskLayoutSnapshot retoken = TaskLayoutSnapshot.capture(
                41, replacement, 0, 0, 0, 0, 1080, 2460, 420, 6, 1);
        check(!saved.sameBinding(retoken), "replacement token is a different binding");
        check(saved.restoreRequired(retoken), "missing binding cannot reuse saved layout");

        TaskLayoutSnapshot cloneUser = TaskLayoutSnapshot.capture(
                41, token, 999, 0, 0, 0, 1080, 2460, 420, 6, 1);
        check(!saved.sameBinding(cloneUser), "clone user is a different binding");
        TaskLayoutSnapshot otherDisplay = TaskLayoutSnapshot.capture(
                41, token, 0, 3, 0, 0, 1080, 2460, 420, 6, 1);
        check(!saved.sameBinding(otherDisplay), "display ownership is part of binding identity");

        check(!TaskLayoutSnapshot.capture(-1, token, 0, 0, 0, 0, 1, 1, 420, 6, 1).isValid(),
                "missing task id is rejected");
        check(!TaskLayoutSnapshot.capture(1, null, 0, 0, 0, 0, 1, 1, 420, 6, 1).isValid(),
                "missing token is rejected");
        check(!TaskLayoutSnapshot.capture(1, token, 0, 0, 10, 0, 5, 1, 420, 6, 1).isValid(),
                "inverted bounds are rejected");

        TaskLayoutSnapshot empty = TaskLayoutSnapshot.capture(
                1, token, 0, 0, 0, 0, 0, 0, 0, 0, 0);
        check(empty.isValid() && empty.width() == 0 && empty.height() == 0,
                "empty fullscreen bounds remain representable");
        TaskLayoutSnapshot unknownResize = TaskLayoutSnapshot.capture(
                2, token, 0, 0, 0, 0, 1, 1, 420, 6, -1);
        check(unknownResize.isValid() && unknownResize.describe().contains("resize=-1"),
                "unknown resize mode remains representable for partial ROM task info");
        System.out.println("TaskLayoutSnapshot checks=" + checks + " passed");
    }

    private static void check(boolean value, String message) {
        checks++;
        if (!value) throw new AssertionError(message);
    }
}