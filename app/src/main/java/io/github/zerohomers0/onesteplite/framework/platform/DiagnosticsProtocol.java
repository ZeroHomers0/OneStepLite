package io.github.zerohomers0.onesteplite;

/** Stable, Android-free vocabulary for bounded runtime diagnostics. */
final class DiagnosticsProtocol {
    static final int SCHEMA_VERSION = 1;
    static final int MAX_EVENTS = 192;
    static final int MAX_SNAPSHOT_CHARS = 96 * 1024;
    static final String CALL_APPEND = "append_diagnostics";
    static final String CALL_REPORT = "run_diagnostics";
    static final String EXTRA_SNAPSHOT = "snapshot";
    static final String EXTRA_REPORT = "report";
    static final String EXTRA_SAVED = "saved";
    static final String EXTRA_PROTOCOL_VERSION = "protocolVersion";

    enum Role {
        MODULE, SYSTEM_UI, SYSTEM_SERVER, APPLICATION
    }

    enum Stage {
        MODULE_LOAD,
        WORKSPACE_OPEN,
        WORKSPACE_CLOSE,
        TASK_BIND,
        TASK_SWAP,
        LOCK,
        UNLOCK,
        ROTATE,
        FOCUS,
        FRAME,
        RESOURCE,
        VIDEO,
        SCREENSHOT,
        SCREENSHOT_CROP_WINDOW,
        SCREENSHOT_CROP_TOKEN,
        SCREENSHOT_CROP_GEOMETRY,
        EXTRACT,
        IMAGE,
        DRAG,
        DELIVERY,
        READ,
        SETTINGS,
        SHARE,
        EXPORT,
        SYSTEM
    }

    enum Result {
        OK,
        STARTED,
        CANCELLED,
        FAILED,
        TIMEOUT,
        UNSUPPORTED,
        REJECTED,
        RETRY,
        UNKNOWN;

        boolean abnormal() {
            return this == FAILED || this == TIMEOUT || this == UNSUPPORTED
                    || this == REJECTED || this == UNKNOWN;
        }
    }

    private DiagnosticsProtocol() {}
}
