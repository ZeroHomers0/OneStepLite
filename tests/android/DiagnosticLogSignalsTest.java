package io.github.zerohomers0.onesteplite;

public final class DiagnosticLogSignalsTest {
    private static int checks;

    private static void signal(String scope, String message, DiagnosticsProtocol.Stage stage,
            DiagnosticsProtocol.Result result) {
        DiagnosticLogSignals.Signal value = DiagnosticLogSignals.classify(scope, message, false);
        checks++;
        if (value == null || value.stage() != stage || value.result() != result) {
            throw new AssertionError(scope + ": " + message + " -> " + value);
        }
    }

    private static void code(String message, DiagnosticsProtocol.Code expected) {
        DiagnosticLogSignals.Signal value = DiagnosticLogSignals.classify("workspace", message, false);
        checks++;
        if (value == null || value.code() != expected) {
            throw new AssertionError("diagnostic code missing: " + message + " -> " + value);
        }
    }

    public static void main(String[] args) {
        signal("entry", "systemui status bar hooks installed", DiagnosticsProtocol.Stage.MODULE_LOAD,
                DiagnosticsProtocol.Result.OK);
        signal("workspace", "suspend begin; retain live task identities: exit",
                DiagnosticsProtocol.Stage.WORKSPACE_CLOSE, DiagnosticsProtocol.Result.STARTED);
        signal("workspace", "host suspended; all side tasks returned alive",
                DiagnosticsProtocol.Stage.WORKSPACE_CLOSE, DiagnosticsProtocol.Result.OK);
        signal("workspace", "suspend stopped; unresolved owned candidate retained",
                DiagnosticsProtocol.Stage.WORKSPACE_CLOSE, DiagnosticsProtocol.Result.FAILED);
        signal("workspace", "host resumed with retained task bindings",
                DiagnosticsProtocol.Stage.WORKSPACE_OPEN, DiagnosticsProtocol.Result.OK);
        signal("workspace", "startInternal FAILED: invalid geometry",
                DiagnosticsProtocol.Stage.WORKSPACE_OPEN, DiagnosticsProtocol.Result.FAILED);
        signal("workspace", "single native swap unconfirmed; original side retained",
                DiagnosticsProtocol.Stage.TASK_SWAP, DiagnosticsProtocol.Result.UNSUPPORTED);
        signal("workspace", "promotion failed for side task",
                DiagnosticsProtocol.Stage.TASK_SWAP, DiagnosticsProtocol.Result.FAILED);
        signal("workspace", "64 preflight refused: controller already active",
                DiagnosticsProtocol.Stage.TASK_SWAP, DiagnosticsProtocol.Result.REJECTED);
        signal("workspace", "adoption confirmed same task slot=2",
                DiagnosticsProtocol.Stage.TASK_BIND, DiagnosticsProtocol.Result.OK);
        signal("workspace", "keyguard privacy cleared",
                DiagnosticsProtocol.Stage.LOCK, DiagnosticsProtocol.Result.OK);
        signal("workspace", "retained unlock waiting for WMS commit and Host frame",
                DiagnosticsProtocol.Stage.UNLOCK, DiagnosticsProtocol.Result.STARTED);
        signal("workspace", "landscape configuration applied",
                DiagnosticsProtocol.Stage.ROTATE, DiagnosticsProtocol.Result.OK);
        signal("workspace", "upper default main focus task=4",
                DiagnosticsProtocol.Stage.FOCUS, DiagnosticsProtocol.Result.OK);
        signal("workspace", "desktop side reveal frame not committed",
                DiagnosticsProtocol.Stage.FRAME, DiagnosticsProtocol.Result.FAILED);
        signal("workspace", "video docking restored source surface",
                DiagnosticsProtocol.Stage.VIDEO, DiagnosticsProtocol.Result.OK);
        signal("workspace", "dormant memory trimmed level=5",
                DiagnosticsProtocol.Stage.RESOURCE, DiagnosticsProtocol.Result.OK);
        signal("workspace", "screenshot capture page ready",
                DiagnosticsProtocol.Stage.SCREENSHOT, DiagnosticsProtocol.Result.OK);
        signal("workspace", "image encode completed", DiagnosticsProtocol.Stage.IMAGE,
                DiagnosticsProtocol.Result.OK);
        code("single native swap unconfirmed; original side retained",
                DiagnosticsProtocol.Code.SWAP_ROLE_UNCONFIRMED);
        code("video handoff playback timed out", DiagnosticsProtocol.Code.VIDEO_TIMEOUT);
        code("video host isolation unavailable", DiagnosticsProtocol.Code.VIDEO_UNAVAILABLE);
        code("wallpaper blur failed: decoder", DiagnosticsProtocol.Code.WALLPAPER_RESOURCE_FAILED);
        code("workspace wallpaper parent timeout", DiagnosticsProtocol.Code.WALLPAPER_RESOURCE_FALLBACK);
        code("host window resize refresh failed: sampler", DiagnosticsProtocol.Code.WINDOW_RESOURCE_FAILED);
        code("overlay refresh failed: transaction", DiagnosticsProtocol.Code.OVERLAY_RESOURCE_FAILED);
        code("64 preflight refused: controller already active",
                DiagnosticsProtocol.Code.SWAP_REFUSED);
        code("unlock geometry replay tuple changed; applying authenticated snapshot",
                DiagnosticsProtocol.Code.UNLOCK_GEOMETRY_TUPLE_CHANGED);
        code("video playback timed out", DiagnosticsProtocol.Code.VIDEO_TIMEOUT);
        code("retained surface skipped task=4: failed",
                DiagnosticsProtocol.Code.SURFACE_UNAVAILABLE);
        signal("workspace", "portal drag started", DiagnosticsProtocol.Stage.DRAG,
                DiagnosticsProtocol.Result.STARTED);
        signal("workspace", "share target delivery launched", DiagnosticsProtocol.Stage.DELIVERY,
                DiagnosticsProtocol.Result.OK);
        signal("workspace", "workspace settings applied swap=1",
                DiagnosticsProtocol.Stage.SETTINGS, DiagnosticsProtocol.Result.OK);
        signal("workspace", "side frame-rate hint unavailable",
                DiagnosticsProtocol.Stage.RESOURCE, DiagnosticsProtocol.Result.UNSUPPORTED);

        DiagnosticLogSignals.Signal hinted = DiagnosticLogSignals.classify(
                "workspace", "side row ready", true);
        checks++;
        if (hinted == null || hinted.result() != DiagnosticsProtocol.Result.FAILED) {
            throw new AssertionError("warning hint must become failure");
        }
        checks++;
        if (DiagnosticLogSignals.classify("other", "ordinary routine message", false) != null) {
            throw new AssertionError("unrecognized routine message should not create an event");
        }
        System.out.println("DiagnosticLogSignals checks=" + checks + " passed");
    }
}
