package io.github.zerohomers0.onesteplite;

/** One bounded diagnostic record. It contains codes and timings, never user content. */
record DiagnosticEvent(long sequence, long uptimeMillis, long processGeneration,
        long sceneGeneration, long operation, DiagnosticsProtocol.Stage stage,
        DiagnosticsProtocol.Result result, int durationMillis, int repeatCount) {
    DiagnosticEvent {
        if (sequence < 1 || uptimeMillis < 0 || processGeneration < 0 || sceneGeneration < 0
                || operation < 0 || stage == null || result == null || durationMillis < 0
                || repeatCount < 1) {
            throw new IllegalArgumentException("Invalid diagnostic event");
        }
    }

    boolean abnormal() {
        return result.abnormal();
    }

    DiagnosticEvent repeated(long latestUptime, int latestDuration) {
        return new DiagnosticEvent(sequence, latestUptime, processGeneration, sceneGeneration,
                operation, stage, result, Math.max(durationMillis, latestDuration), repeatCount + 1);
    }
}
