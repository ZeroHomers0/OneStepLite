package io.github.zerohomers0.onesteplite;

/** Process-local handoff from fixed share codes to the unified diagnostics adapter. */
final class ShareDiagnosticSink {
    interface Sink {
        void event(ShareDiagnostics.Stage stage, ShareDiagnostics.Code code);
    }

    private static volatile Sink sink;

    private ShareDiagnosticSink() {}

    static void install(Sink next) {
        sink = next;
    }

    static void event(ShareDiagnostics.Stage stage, ShareDiagnostics.Code code) {
        Sink current = sink;
        if (current == null) return;
        try {
            current.event(stage, code);
        } catch (RuntimeException ignored) {
            // Diagnostics must not change the share operation being observed.
        }
    }
}
