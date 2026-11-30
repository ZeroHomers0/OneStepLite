package io.github.zerohomers0.onesteplite;

/** Logging-layer bridge for low-level hook capability results. */
final class DiagnosticHookSignals {
    private DiagnosticHookSignals() {}

    static void focusReady() {
        DiagnosticRuntime.event(DiagnosticsProtocol.Stage.FOCUS, DiagnosticsProtocol.Result.OK);
    }

    static void focusUnsupported() {
        DiagnosticRuntime.event(DiagnosticsProtocol.Stage.FOCUS,
                DiagnosticsProtocol.Result.UNSUPPORTED);
    }
}
