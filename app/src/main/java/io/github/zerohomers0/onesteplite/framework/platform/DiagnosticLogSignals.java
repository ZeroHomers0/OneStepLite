package io.github.zerohomers0.onesteplite;

import android.os.SystemClock;

/** Converts existing fixed lifecycle logs into bounded diagnostic events without retaining log text. */
final class DiagnosticLogSignals {
    record Signal(DiagnosticsProtocol.Stage stage, DiagnosticsProtocol.Result result,
            DiagnosticsProtocol.Code code) {}

    private static final Object OPERATION_LOCK = new Object();
    private static final long[] ACTIVE_OPERATIONS =
            new long[DiagnosticsProtocol.Stage.values().length];
    private static final long[] ACTIVE_STARTS =
            new long[DiagnosticsProtocol.Stage.values().length];

    private DiagnosticLogSignals() {}

    static void observe(String scope, String message, boolean abnormalHint) {
        if (!DiagnosticRuntime.isEnabled()) return;
        Signal signal = classify(scope, message, abnormalHint);
        if (signal == null) return;
        long now = SystemClock.uptimeMillis();
        long operation;
        int duration = 0;
        synchronized (OPERATION_LOCK) {
            int index = signal.stage().ordinal();
            if (signal.result() == DiagnosticsProtocol.Result.STARTED
                    || signal.result() == DiagnosticsProtocol.Result.RETRY) {
                if (ACTIVE_OPERATIONS[index] == 0) {
                    ACTIVE_OPERATIONS[index] = DiagnosticRuntime.begin();
                    ACTIVE_STARTS[index] = now;
                }
                operation = ACTIVE_OPERATIONS[index];
            } else {
                operation = ACTIVE_OPERATIONS[index] == 0
                        ? DiagnosticRuntime.begin() : ACTIVE_OPERATIONS[index];
                if (ACTIVE_STARTS[index] > 0 && now >= ACTIVE_STARTS[index]) {
                    duration = (int) Math.min(Integer.MAX_VALUE, now - ACTIVE_STARTS[index]);
                }
                if (signal.result() != DiagnosticsProtocol.Result.RETRY) {
                    ACTIVE_OPERATIONS[index] = 0;
                    ACTIVE_STARTS[index] = 0;
                }
            }
        }
        if (signal.result() == DiagnosticsProtocol.Result.STARTED
                && (signal.stage() == DiagnosticsProtocol.Stage.WORKSPACE_OPEN
                || signal.stage() == DiagnosticsProtocol.Stage.WORKSPACE_CLOSE)) {
            DiagnosticRuntime.bumpSceneGeneration();
        }
        DiagnosticRuntime.event(operation, signal.stage(), signal.result(), duration, signal.code(),
                diagnosticComponent(scope, message, signal.stage()),
                diagnosticSite(scope, message, signal.stage()));
        if (frameWorthy(signal.stage())) DiagnosticRuntime.requestFrameBurst();
        if (signal.result() == DiagnosticsProtocol.Result.OK && publishes(signal.stage())) {
            DiagnosticRuntime.requestNormalPublish();
        }
    }

    static Signal classify(String scope, String message, boolean abnormalHint) {
        if (message == null) return null;
        DiagnosticsProtocol.Stage stage = messageStage(message);
        if (stage == null) stage = scopeStage(scope);
        if (stage == null && !abnormalHint) return null;
        if (stage == null) stage = DiagnosticsProtocol.Stage.SYSTEM;
        DiagnosticsProtocol.Result result = result(message);
        if (abnormalHint && !result.abnormal()
                && result != DiagnosticsProtocol.Result.CANCELLED) {
            result = DiagnosticsProtocol.Result.FAILED;
        }
        return new Signal(stage, result, code(message, stage, result));
    }

    private static DiagnosticsProtocol.Code code(String message, DiagnosticsProtocol.Stage stage,
            DiagnosticsProtocol.Result result) {
        // Stage-specific codes come first. A video handoff timeout must remain a
        // video timeout even if the log also mentions "handoff" or "swap".
        if (stage == DiagnosticsProtocol.Stage.VIDEO) {
            if (contains(message, "timeout", "timed out"))
                return DiagnosticsProtocol.Code.VIDEO_TIMEOUT;
            if (contains(message, "unavailable", "unsupported", "missing", "no method"))
                return DiagnosticsProtocol.Code.VIDEO_UNAVAILABLE;
        }
        if (stage == DiagnosticsProtocol.Stage.UNLOCK) {
            if (contains(message, "unlock geometry", "authenticated main geometry")) {
                if (contains(message, "appended", "applied")) return DiagnosticsProtocol.Code.UNLOCK_GEOMETRY_APPLIED;
                if (contains(message, "no snapshot")) return DiagnosticsProtocol.Code.UNLOCK_GEOMETRY_NO_SNAPSHOT;
                if (contains(message, "stale scene", "scene changed")) return DiagnosticsProtocol.Code.UNLOCK_GEOMETRY_STALE_SCENE;
                if (contains(message, "tuple", "geometry changed", "unavailable"))
                    return DiagnosticsProtocol.Code.UNLOCK_GEOMETRY_TUPLE_CHANGED;
            }
            if (contains(message, "commit listener unavailable", "commit unavailable"))
                return DiagnosticsProtocol.Code.UNLOCK_COMMIT_UNAVAILABLE;
        }
        if (contains(message, "workspace or native transition still animating"))
            return DiagnosticsProtocol.Code.SWAP_NOT_IDLE;
        if (stage == DiagnosticsProtocol.Stage.TASK_SWAP
                || contains(message, "swap", "promotion", "handoff", "flip", "promote", "preflight")) {
            if (contains(message, "single native swap unconfirmed", "live Home promotion unconfirmed")
                    || contains(message, "unconfirmed"))
                return DiagnosticsProtocol.Code.SWAP_ROLE_UNCONFIRMED;
            if (contains(message, "swap backfill failed")) return DiagnosticsProtocol.Code.SWAP_BACKFILL_FAILED;
            if (contains(message, "timeout", "timed out"))
                return DiagnosticsProtocol.Code.SWAP_COMMIT_TIMEOUT;
            if (contains(message, "refused", "rejected", "failed"))
                return DiagnosticsProtocol.Code.SWAP_REFUSED;
        }
        if (contains(message, "lock window update failed")) return DiagnosticsProtocol.Code.LOCK_WINDOW_FAILED;
        if (contains(message, "wallpaper")) {
            if (contains(message, "blur failed", "parent rejected", "wallpaper unavailable"))
                return DiagnosticsProtocol.Code.WALLPAPER_RESOURCE_FAILED;
            if (contains(message, "timeout", "timed out", "deadline reached", "retained", "unavailable"))
                return DiagnosticsProtocol.Code.WALLPAPER_RESOURCE_FALLBACK;
        }
        if (contains(message, "host window resize refresh failed"))
            return DiagnosticsProtocol.Code.WINDOW_RESOURCE_FAILED;
        if (contains(message, "overlay refresh failed"))
            return DiagnosticsProtocol.Code.OVERLAY_RESOURCE_FAILED;
        if (contains(message, "surface", "leash", "taskview")
                && contains(message, "unavailable", "failed", "missing"))
            return DiagnosticsProtocol.Code.SURFACE_UNAVAILABLE;
        if (contains(message, "frame") && contains(message, "timeout", "timed out"))
            return DiagnosticsProtocol.Code.FRAME_TIMEOUT;
        if (contains(message, "hook") && contains(message, "unavailable", "missing"))
            return DiagnosticsProtocol.Code.HOOK_UNAVAILABLE;
        if (contains(message, "scene changed", "binding changed"))
            return DiagnosticsProtocol.Code.SCENE_CHANGED;
        if (contains(message, "capacity", "cap;", "cap "))
            return DiagnosticsProtocol.Code.CAPACITY_LIMIT;
        if (contains(message, "retained", "rollback"))
            return DiagnosticsProtocol.Code.RECOVERY_RETAINED;
        if (contains(message, "timeout", "timed out")) return DiagnosticsProtocol.Code.GENERAL_TIMEOUT;
        if (contains(message, "unavailable", "unsupported", "no method", "missing"))
            return DiagnosticsProtocol.Code.CAPABILITY_UNAVAILABLE;
        if (result.abnormal()) return DiagnosticsProtocol.Code.GENERAL_FAILURE;
        return DiagnosticsProtocol.Code.NONE;
    }

    private static DiagnosticsProtocol.Stage messageStage(String message) {
        if (contains(message, "video", "playback", "media watch", "wide video"))
            return DiagnosticsProtocol.Stage.VIDEO;
        if (contains(message, "screenshot", "screen capture", "capture page", "crop page"))
            return DiagnosticsProtocol.Stage.SCREENSHOT;
        if (contains(message, "host start", "queued host start", "gesture rejected",
                "startinternal", "startInternal", "host ready", "host already started"))
            return DiagnosticsProtocol.Stage.WORKSPACE_OPEN;
        if (contains(message, "suspend", "host hidden", "host suspended", "park", "exit"))
            return DiagnosticsProtocol.Stage.WORKSPACE_CLOSE;
        if (contains(message, "unlock", "biometric"))
            return DiagnosticsProtocol.Stage.UNLOCK;
        if (contains(message, "keyguard", "screen off", "lock-entry", "lock exit"))
            return DiagnosticsProtocol.Stage.LOCK;
        if (contains(message, "rotation", "landscape", "orientation", "configuration",
                "geometry", "viewport", "inset"))
            return DiagnosticsProtocol.Stage.ROTATE;
        if (contains(message, "ime", "focus", "input", "touch", "gesture", "pointer"))
            return DiagnosticsProtocol.Stage.FOCUS;
        if (contains(message, "host frame", "frame not", "frame and", "frame timed",
                "frame admission", "frame cluster", "final frame", "commit signal", "reveal",
                "alpha", "fade", "flash", "black frame", "white frame", "placeholder", "backdrop"))
            return DiagnosticsProtocol.Stage.FRAME;
        if (contains(message, "host resumed", "resume", "reopen"))
            return DiagnosticsProtocol.Stage.WORKSPACE_OPEN;
        if (contains(message, "extract", "word select", "selection", "lift candidate", "long press"))
            return DiagnosticsProtocol.Stage.EXTRACT;
        if (contains(message, "image encode", "image store", "image decode", "mime", "jpeg", "png"))
            return DiagnosticsProtocol.Stage.IMAGE;
        if (contains(message, "drag", "drop", "portal"))
            return DiagnosticsProtocol.Stage.DRAG;
        if (contains(message, "delivery", "deliver", "copy", "share target", "share rail"))
            return DiagnosticsProtocol.Stage.DELIVERY;
        if (contains(message, "share"))
            return DiagnosticsProtocol.Stage.SHARE;
        if (contains(message, "settings", "options", "preference"))
            return DiagnosticsProtocol.Stage.SETTINGS;
        if (contains(message, "memory", "trim", "cache", "recycle", "release", "warmup",
                "listener", "taskview", "surface", "capacity", "idle", "dormant"))
            return DiagnosticsProtocol.Stage.RESOURCE;
        if (contains(message, "swap", "promotion", "handoff", "collect", "reorder", "replace",
                "flip", "promote", "preflight"))
            return DiagnosticsProtocol.Stage.TASK_SWAP;
        if (contains(message, "adopt", "bind", "launch", "return task", "retained task",
                "task token", "task profile"))
            return DiagnosticsProtocol.Stage.TASK_BIND;
        if (contains(message, "hooks installed", "hooks unavailable", "rollback", "attached to",
                "runtime marker", "hook armed"))
            return DiagnosticsProtocol.Stage.MODULE_LOAD;
        return null;
    }

    private static DiagnosticsProtocol.Stage scopeStage(String scope) {
        if (scope == null) return null;
        if (scope.contains("video")) return DiagnosticsProtocol.Stage.VIDEO;
        if (scope.contains("keyguard") || scope.contains("unlock") || scope.contains("lock"))
            return DiagnosticsProtocol.Stage.LOCK;
        if (scope.contains("rotation")) return DiagnosticsProtocol.Stage.ROTATE;
        if (scope.contains("focus") || scope.contains("input") || scope.contains("ime"))
            return DiagnosticsProtocol.Stage.FOCUS;
        if (scope.contains("drag") || scope.contains("share") || scope.contains("portal"))
            return DiagnosticsProtocol.Stage.SHARE;
        if (scope.contains("workspace") || scope.contains("surface"))
            return DiagnosticsProtocol.Stage.RESOURCE;
        if (scope.equals("entry")) return DiagnosticsProtocol.Stage.MODULE_LOAD;
        return null;
    }

    private static DiagnosticsProtocol.Result result(String message) {
        if (contains(message, "timeout", "timed out")) return DiagnosticsProtocol.Result.TIMEOUT;
        if (contains(message, "unsupported", "unavailable", "no shell", "no method",
                "not found", "missing", "unable", "mismatch", "no session",
                "no content", "unconfirmed")) return DiagnosticsProtocol.Result.UNSUPPORTED;
        if (contains(message, "rejected", "refused", "blocked", "denied", "not allowed"))
            return DiagnosticsProtocol.Result.REJECTED;
        if (contains(message, "cancelled", "canceled", "skipped", "ignored"))
            return DiagnosticsProtocol.Result.CANCELLED;
        if (contains(message, "failed", "failure", "error", "stopped", "incomplete",
                "unresolved", "rolled back", "rollback", "not committed", "not ready",
                "not available", "invalid")) return DiagnosticsProtocol.Result.FAILED;
        if (contains(message, "host already started")) return DiagnosticsProtocol.Result.OK;
        if (contains(message, "queued", "deferred", "retrying", "retry"))
            return DiagnosticsProtocol.Result.RETRY;
        if (contains(message, "begin", "started", "start ", "requested", "requesting",
                "waiting", "arming", "preparing", "admission"))
            return DiagnosticsProtocol.Result.STARTED;
        return DiagnosticsProtocol.Result.OK;
    }

    private static DiagnosticsProtocol.Component diagnosticComponent(String scope, String message,
            DiagnosticsProtocol.Stage stage) {
        String value = ((scope == null ? "" : scope) + " " + message).toLowerCase(java.util.Locale.ROOT);
        if (contains(value, "zoom")) return DiagnosticsProtocol.Component.ZOOM;
        if (contains(value, "side reassert", "side parent reassert", "taskview", "surface", "leash",
                "reparent")) return DiagnosticsProtocol.Component.SURFACE;
        if (contains(value, "gesture", "input", "pointer", "touch", "pilfer")) return DiagnosticsProtocol.Component.INPUT;
        if (contains(value, "frame")) return DiagnosticsProtocol.Component.FRAME;
        if (contains(value, "wallpaper")) return DiagnosticsProtocol.Component.WALLPAPER;
        if (contains(value, "video", "playback", "media watch")) return DiagnosticsProtocol.Component.VIDEO;
        if (contains(value, "share", "drag", "drop", "portal", "delivery", "extract")) return DiagnosticsProtocol.Component.SHARE;
        if (contains(value, "task", "adopt", "bind", "swap", "promotion", "handoff")) return DiagnosticsProtocol.Component.TASK;
        if (contains(value, "workspace", "host ", "suspend", "resume", "retained")) return DiagnosticsProtocol.Component.WORKSPACE;
        return DiagnosticRuntime.componentForStage(stage);
    }

    private static DiagnosticsProtocol.Site diagnosticSite(String scope, String message,
            DiagnosticsProtocol.Stage stage) {
        String value = ((scope == null ? "" : scope) + " " + message).toLowerCase(java.util.Locale.ROOT);
        if (contains(value, "zoom broadcast", "zoom trigger", "zoom settings", "zoom lease")) return DiagnosticsProtocol.Site.ZOOM_PUBLISH;
        if (contains(value, "side reassert", "side parent reassert", "taskview reassert")) return DiagnosticsProtocol.Site.SIDE_REASSERT;
        if (contains(value, "adopt", "bind", "swap", "promotion", "handoff")) return DiagnosticsProtocol.Site.TASK_TRANSFER;
        if (contains(value, "host resumed", "host start", "workspace open", "resume retained", "entry commit")) return DiagnosticsProtocol.Site.WORKSPACE_ENTRY;
        if (contains(value, "suspend", "host hidden", "workspace close", "exit")) return DiagnosticsProtocol.Site.WORKSPACE_EXIT;
        if (contains(value, "frame")) return DiagnosticsProtocol.Site.FRAME_BURST;
        if (contains(value, "gesture", "input", "pointer", "touch", "pilfer")) return DiagnosticsProtocol.Site.INPUT_MONITOR;
        if (contains(value, "export")) return DiagnosticsProtocol.Site.EXPORT;
        if (contains(value, "hooks installed", "hooks unavailable", "attached to")) return DiagnosticsProtocol.Site.MODULE_LOAD;
        return DiagnosticRuntime.siteForStage(stage);
    }

    private static boolean frameWorthy(DiagnosticsProtocol.Stage stage) {
        switch (stage) {
            case WORKSPACE_OPEN:
            case WORKSPACE_CLOSE:
            case TASK_BIND:
            case TASK_SWAP:
            case LOCK:
            case UNLOCK:
            case ROTATE:
            case FOCUS:
            case VIDEO:
            case SCREENSHOT:
            case DRAG:
            case DELIVERY:
                return true;
            default:
                return false;
        }
    }

    private static boolean publishes(DiagnosticsProtocol.Stage stage) {
        switch (stage) {
            case MODULE_LOAD:
            case WORKSPACE_OPEN:
            case WORKSPACE_CLOSE:
            case TASK_BIND:
            case TASK_SWAP:
            case LOCK:
            case UNLOCK:
            case ROTATE:
            case VIDEO:
                return true;
            default:
                return false;
        }
    }

    private static boolean contains(String value, String... terms) {
        for (String term : terms) {
            if (value.contains(term)) return true;
        }
        return false;
    }
}
