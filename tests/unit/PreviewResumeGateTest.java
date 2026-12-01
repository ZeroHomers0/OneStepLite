package io.github.zerohomers0.onesteplite;

public final class PreviewResumeGateTest {
    private static int checks;

    public static void main(String[] args) {
        PreviewResumeGate gate = new PreviewResumeGate(7L);
        check(!gate.onVisibility(6L), "stale visibility cannot arm the gate");
        check(!gate.onFrame(8L), "stale frame cannot arm the gate");
        check(!gate.isReady(), "mismatched callbacks leave the gate closed");
        check(!gate.release(), "a closed gate cannot release the preview");

        check(!gate.onVisibility(7L), "visibility alone does not release the preview");
        check(gate.visibilityObserved() && !gate.frameObserved(), "visibility is recorded independently");
        check(gate.onFrame(7L), "visibility plus frame closes the gate");
        check(gate.isReady(), "both prerequisites make the gate ready");
        check(gate.release(), "a ready gate releases once");
        check(gate.isReleased(), "released gate reports final state");
        check(!gate.release(), "release is idempotent");
        check(!gate.onFrame(7L), "late frames cannot reopen a released gate");

        PreviewResumeGate cancelled = new PreviewResumeGate(11L);
        cancelled.cancel();
        check(!cancelled.onVisibility(11L), "cancelled gate ignores visibility");
        check(!cancelled.onFrame(11L), "cancelled gate ignores frames");
        check(!cancelled.isReady() && !cancelled.release(), "cancelled gate cannot release");

        PreviewResumeGate timeout = new PreviewResumeGate(13L);
        check(!timeout.releaseAfterTimeout(), "timeout cannot release without visibility");
        timeout.onVisibility(13L);
        check(timeout.visibilityObserved() && !timeout.frameObserved(), "visibility is recorded before timeout release");
        check(timeout.releaseAfterTimeout(), "timeout releases after visibility even without a frame");
        check(!timeout.releaseAfterTimeout(), "timeout release is idempotent");

        PreviewResumeGate frameFirst = new PreviewResumeGate(12L);
        check(!frameFirst.onFrame(12L), "frame alone does not release the preview");
        check(frameFirst.frameObserved() && !frameFirst.visibilityObserved(), "frame is recorded independently");
        check(frameFirst.onVisibility(12L), "late visibility can complete a frame-first resume");
        System.out.println("PreviewResumeGate checks=" + checks + " passed");
    }

    private static void check(boolean value, String message) {
        checks++;
        if (!value) throw new AssertionError(message);
    }
}