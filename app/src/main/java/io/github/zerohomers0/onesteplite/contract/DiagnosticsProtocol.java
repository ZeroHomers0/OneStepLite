package io.github.zerohomers0.onesteplite;

/** Stable, Android-free vocabulary for bounded runtime diagnostics. */
final class DiagnosticsProtocol {
    static final int SCHEMA_VERSION = 4;
    static final int MAX_EVENTS = 192;
    static final int MAX_RUNTIME_FACTS = 16;
    static final int MAX_RUNTIME_FACT_CHARS = 240;
    static final int MAX_ABNORMAL_EVENTS = 32;
    static final int MAX_ISSUE_CONTEXT = 32;
    static final int MAX_SNAPSHOT_CHARS = 112 * 1024;
    static final String CALL_APPEND = "append_diagnostics";
    static final String CALL_REPORT = "run_diagnostics";
    static final String EXTRA_SNAPSHOT = "snapshot";
    static final String EXTRA_REPORT = "report";
    static final String EXTRA_SAVED = "saved";
    static final String EXTRA_PROTOCOL_VERSION = "protocolVersion";

    enum Role {
        MODULE, SYSTEM_UI, SYSTEM_SERVER, APPLICATION
    }

    enum Component {
        NONE,
        MODULE,
        WORKSPACE,
        TASK,
        SURFACE,
        ZOOM,
        INPUT,
        FRAME,
        WALLPAPER,
        VIDEO,
        SHARE,
        SYSTEM
    }

    enum Site {
        NONE,
        MODULE_LOAD,
        WORKSPACE_ENTRY,
        WORKSPACE_EXIT,
        WORKSPACE_STATE,
        TASK_TRANSFER,
        SIDE_REASSERT,
        ZOOM_PUBLISH,
        ZOOM_DISPATCH,
        INPUT_MONITOR,
        INPUT_CALLBACK,
        FRAME_BURST,
        SHARE_FLOW,
        EXPORT,
        EVENT_CLASSIFIER
    }

    enum Stage {
        MODULE_LOAD,
        INPUT,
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

    /** Stable diagnostic codes: enough to identify the failing branch, never log text. */
    enum Code {
        NONE,
        GENERAL_FAILURE,
        GENERAL_TIMEOUT,
        CAPABILITY_UNAVAILABLE,
        HOOK_UNAVAILABLE,
        INPUT_MONITOR_UNAVAILABLE,
        INPUT_CALLBACK_SLOW,
        SURFACE_UNAVAILABLE,
        FRAME_TIMEOUT,
        SCENE_CHANGED,
        CAPACITY_LIMIT,
        RECOVERY_RETAINED,
        SWAP_REFUSED,
        SWAP_NOT_IDLE,
        SWAP_ROLE_UNCONFIRMED,
        SWAP_BACKFILL_FAILED,
        SWAP_COMMIT_TIMEOUT,
        UNLOCK_GEOMETRY_APPLIED,
        UNLOCK_GEOMETRY_NO_SNAPSHOT,
        UNLOCK_GEOMETRY_STALE_SCENE,
        UNLOCK_GEOMETRY_TUPLE_CHANGED,
        UNLOCK_COMMIT_UNAVAILABLE,
        LOCK_WINDOW_FAILED,
        VIDEO_UNAVAILABLE,
        VIDEO_TIMEOUT,
        WALLPAPER_RESOURCE_FAILED,
        WALLPAPER_RESOURCE_FALLBACK,
        WINDOW_RESOURCE_FAILED,
        OVERLAY_RESOURCE_FAILED,
        RESOURCE_RETRY_EXHAUSTED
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
