package io.github.zerohomers0.onesteplite;

import java.util.List;

/** Immutable process snapshot with recent context and a bounded abnormal-only history. */
record DiagnosticSnapshot(int schemaVersion, DiagnosticsProtocol.Role role, int pid,
        long processGeneration, long generatedAtWallMillis, long generatedAtUptimeMillis,
        long sceneGeneration, long abnormalCount, long droppedCount, List<String> runtimeFacts,
        List<DiagnosticEvent> events, List<DiagnosticEvent> issueEvents,
        List<DiagnosticEvent> abnormalEvents) {
    DiagnosticSnapshot {
        if (schemaVersion != DiagnosticsProtocol.SCHEMA_VERSION || role == null || pid < 0
                || processGeneration < 0 || generatedAtWallMillis < 0 || generatedAtUptimeMillis < 0
                || sceneGeneration < 0 || abnormalCount < 0 || droppedCount < 0 || runtimeFacts == null
                || runtimeFacts.size() > DiagnosticsProtocol.MAX_RUNTIME_FACTS
                || events == null || issueEvents == null || abnormalEvents == null) {
            throw new IllegalArgumentException("Invalid diagnostic snapshot");
        }
        for (String fact : runtimeFacts) {
            if (fact == null || fact.isBlank()
                    || fact.length() > DiagnosticsProtocol.MAX_RUNTIME_FACT_CHARS) {
                throw new IllegalArgumentException("Invalid runtime fact");
            }
        }
        runtimeFacts = List.copyOf(runtimeFacts);
        events = List.copyOf(events);
        issueEvents = List.copyOf(issueEvents);
        abnormalEvents = List.copyOf(abnormalEvents);
    }
}
