package io.github.zerohomers0.onesteplite;

import java.util.List;

public final class DiagnosticJournalTest {
    private static int checks;
    private static void check(boolean value, String name) {
        if (!value) throw new AssertionError(name);
        checks++;
    }

    public static void main(String[] args) {
        DiagnosticJournal coalesced = new DiagnosticJournal();
        coalesced.record(1000L, 1L, 2L, 0L, DiagnosticsProtocol.Stage.FRAME,
                DiagnosticsProtocol.Result.OK, DiagnosticsProtocol.Code.NONE, 4);
        DiagnosticEvent merged = coalesced.record(1500L, 1L, 2L, 0L,
                DiagnosticsProtocol.Stage.FRAME, DiagnosticsProtocol.Result.OK,
                DiagnosticsProtocol.Code.NONE, 9);
        check(coalesced.events().size() == 1, "normal high-frequency event coalesces");
        check(merged.repeatCount() == 2 && merged.durationMillis() == 9,
                "coalesced event preserves count and maximum duration");

        DiagnosticJournal issue = new DiagnosticJournal();
        issue.record(2000L, 2L, 8L, 7L, DiagnosticsProtocol.Stage.TASK_SWAP,
                DiagnosticsProtocol.Result.TIMEOUT,
                DiagnosticsProtocol.Code.SWAP_COMMIT_TIMEOUT, 3500);
        issue.record(2100L, 2L, 8L, 7L, DiagnosticsProtocol.Stage.TASK_SWAP,
                DiagnosticsProtocol.Result.OK, DiagnosticsProtocol.Code.NONE, 120);
        DiagnosticSnapshot snapshot = issue.snapshot(DiagnosticsProtocol.Role.SYSTEM_UI,
                99, 2L, 5000L, 8L, 2100L, List.of("runtime test"));
        check(snapshot.abnormalCount() == 1, "timeout is counted as abnormal");
        check(snapshot.runtimeFacts().equals(List.of("runtime test")),
                "runtime facts survive snapshot construction");
        check(snapshot.issueEvents().size() >= 2,
                "issue snapshot includes the following context window");
        check(snapshot.abnormalEvents().size() == 1
                        && snapshot.abnormalEvents().get(0).code()
                        == DiagnosticsProtocol.Code.SWAP_COMMIT_TIMEOUT,
                "abnormal-only history preserves the actionable failure code");
        check(snapshot.generatedAtUptimeMillis() == 2100L,
                "snapshot captures its own uptime for cross-process ageing");
        check(snapshot.events().get(0).result() == DiagnosticsProtocol.Result.TIMEOUT,
                "abnormal result remains in the recent window");

        DiagnosticJournal identity = new DiagnosticJournal();
        identity.record(2200L, 6L, 9L, 44L, DiagnosticsProtocol.Stage.RESOURCE,
                DiagnosticsProtocol.Result.FAILED, DiagnosticsProtocol.Code.GENERAL_FAILURE,
                DiagnosticsProtocol.Component.SURFACE, DiagnosticsProtocol.Site.SIDE_REASSERT,
                1796091234567L, 7);
        identity.record(2300L, 6L, 9L, 45L, DiagnosticsProtocol.Stage.RESOURCE,
                DiagnosticsProtocol.Result.FAILED, DiagnosticsProtocol.Code.GENERAL_FAILURE,
                DiagnosticsProtocol.Component.SURFACE, DiagnosticsProtocol.Site.SIDE_REASSERT,
                1796091234568L, 8);
        snapshot = identity.snapshot(DiagnosticsProtocol.Role.SYSTEM_UI, 103, 6L, 9000L, 9L,
                2300L, List.of());
        check(snapshot.events().size() == 2,
                "different correlations do not coalesce");
        check(snapshot.events().get(0).component() == DiagnosticsProtocol.Component.SURFACE
                        && snapshot.events().get(0).site() == DiagnosticsProtocol.Site.SIDE_REASSERT,
                "event component and site survive snapshot construction");
        check(snapshot.events().get(0).correlationId() == 1796091234567L,
                "event correlation id survives snapshot construction");

        DiagnosticJournal bounded = new DiagnosticJournal();
        for (int i = 0; i < DiagnosticsProtocol.MAX_EVENTS + 10; i++) {
            bounded.record(3000L + i, 3L, i, 0L, DiagnosticsProtocol.Stage.RESOURCE,
                    DiagnosticsProtocol.Result.OK, DiagnosticsProtocol.Code.NONE, 0);
        }
        snapshot = bounded.snapshot(DiagnosticsProtocol.Role.SYSTEM_SERVER, 100, 3L, 6000L, 0L,
                3000L + DiagnosticsProtocol.MAX_EVENTS + 10L, List.of());
        check(snapshot.events().size() == DiagnosticsProtocol.MAX_EVENTS,
                "event ring stays at the fixed capacity");
        check(snapshot.droppedCount() == 10, "evictions are counted");
        check(snapshot.events().get(0).sequence() == 11,
                "oldest overflow event is discarded without renumbering");

        DiagnosticJournal stale = new DiagnosticJournal();
        stale.record(1000L, 4L, 1L, 0L, DiagnosticsProtocol.Stage.SYSTEM,
                DiagnosticsProtocol.Result.OK, DiagnosticsProtocol.Code.NONE, 0);
        snapshot = stale.snapshot(DiagnosticsProtocol.Role.MODULE, 101, 4L, 7000L, 1L,
                1000L + DiagnosticJournal.MAX_AGE_MS + 1L, List.of());
        check(snapshot.events().isEmpty(), "events expire after the in-memory retention window");

        DiagnosticJournal abnormalAge = new DiagnosticJournal();
        abnormalAge.record(1000L, 5L, 0L, 0L, DiagnosticsProtocol.Stage.UNLOCK,
                DiagnosticsProtocol.Result.FAILED,
                DiagnosticsProtocol.Code.UNLOCK_GEOMETRY_TUPLE_CHANGED, 0);
        snapshot = abnormalAge.snapshot(DiagnosticsProtocol.Role.SYSTEM_UI, 102, 5L,
                9000L, 0L, 1000L + DiagnosticJournal.MAX_AGE_MS + 1L, List.of());
        check(snapshot.events().isEmpty(), "normal ring still expires after ten minutes");
        check(snapshot.abnormalEvents().size() == 1,
                "abnormal-only history outlives the normal event ring");
        snapshot = abnormalAge.snapshot(DiagnosticsProtocol.Role.SYSTEM_UI, 102, 5L,
                20000L, 0L, 1000L + DiagnosticJournal.MAX_ABNORMAL_AGE_MS + 1L, List.of());
        check(snapshot.abnormalEvents().isEmpty(), "abnormal-only history has a bounded day lifetime");

        ShareDiagnostics.Stage[] delivered = new ShareDiagnostics.Stage[1];
        ShareDiagnosticSink.install((stage, code) -> delivered[0] = stage);
        ShareDiagnosticSink.event(ShareDiagnostics.Stage.READ, ShareDiagnostics.Code.FAILED);
        check(delivered[0] == ShareDiagnostics.Stage.READ, "share codes reach the unified sink");
        ShareDiagnosticSink.install(null);
        ShareDiagnosticSink.event(ShareDiagnostics.Stage.READ, ShareDiagnostics.Code.FAILED);
        check(delivered[0] == ShareDiagnostics.Stage.READ, "missing sink is a no-op");

        check(DiagnosticsProtocol.Result.FAILED.abnormal(), "failure is abnormal");
        check(DiagnosticsProtocol.Result.REJECTED.abnormal(), "rejection is abnormal");
        check(DiagnosticsProtocol.Result.TIMEOUT.abnormal(), "timeout is abnormal");
        check(!DiagnosticsProtocol.Result.CANCELLED.abnormal(), "expected cancellation is not abnormal");
        System.out.println("DiagnosticJournal checks=" + checks + " passed");
    }
}
