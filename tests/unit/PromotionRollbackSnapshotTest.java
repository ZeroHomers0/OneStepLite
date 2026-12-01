package io.github.zerohomers0.onesteplite;

public final class PromotionRollbackSnapshotTest {
    private static int checks;

    public static void main(String[] args) {
        Object token = new Object();
        Slot slot = new Slot(1);
        slot.taskId = 42;
        slot.taskToken = token;
        slot.layoutSnapshot = TaskLayoutSnapshot.capture(
                42, token, 0, 0, 0, 0, 1080, 2460, 420, 6, 1);
        Promotion promotion = new Promotion(slot, new Slot[]{slot});
        check(promotion.rollbackBounds != null, "matching slot layout is captured for rollback");
        check(promotion.rollbackBounds[0] == 0 && promotion.rollbackBounds[1] == 0
                        && promotion.rollbackBounds[2] == 1080 && promotion.rollbackBounds[3] == 2460,
                "rollback bounds preserve captured dimensions");

        Slot stale = new Slot(1);
        stale.taskId = 42;
        stale.taskToken = new Object();
        stale.layoutSnapshot = TaskLayoutSnapshot.capture(
                42, token, 0, 0, 0, 0, 1080, 2460, 420, 6, 1);
        Promotion rejected = new Promotion(stale, new Slot[]{stale});
        check(rejected.rollbackBounds == null, "replacement token cannot reuse a stale snapshot");

        Slot absent = new Slot(1);
        absent.taskId = 42;
        absent.taskToken = token;
        Promotion fallback = new Promotion(absent, new Slot[]{absent});
        check(fallback.rollbackBounds == null, "missing snapshot falls back to the live slot bounds");
        System.out.println("PromotionRollbackSnapshot checks=" + checks + " passed");
    }

    private static void check(boolean value, String message) {
        checks++;
        if (!value) throw new AssertionError(message);
    }
}