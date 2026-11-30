package io.github.zerohomers0.onesteplite;

import java.util.List;

/** Immutable process snapshot and the last abnormal window retained by the journal. */
record DiagnosticSnapshot(int schemaVersion, DiagnosticsProtocol.Role role, int pid,
        long processGeneration, long generatedAtWallMillis, long sceneGeneration,
        long abnormalCount, long droppedCount, List<DiagnosticEvent> events,
        List<DiagnosticEvent> issueEvents) {
    DiagnosticSnapshot {
        if (schemaVersion != DiagnosticsProtocol.SCHEMA_VERSION || role == null || pid < 0
                || processGeneration < 0 || generatedAtWallMillis < 0 || sceneGeneration < 0
                || abnormalCount < 0 || droppedCount < 0 || events == null || issueEvents == null) {
            throw new IllegalArgumentException("Invalid diagnostic snapshot");
        }
        events = List.copyOf(events);
        issueEvents = List.copyOf(issueEvents);
    }
}
