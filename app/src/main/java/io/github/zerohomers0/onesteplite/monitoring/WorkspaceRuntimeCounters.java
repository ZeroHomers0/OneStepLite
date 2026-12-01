package io.github.zerohomers0.onesteplite;

import java.util.concurrent.atomic.AtomicLong;

/** Low-cost lifetime counters used only when diagnostics are requested. */
final class WorkspaceRuntimeCounters {
    static final AtomicLong TOP_APP_REFRESHES = new AtomicLong();
    static final AtomicLong MEDIA_WATCHDOG_POLLS = new AtomicLong();
    static final AtomicLong MEDIA_STATE_REFRESHES = new AtomicLong();
    static final AtomicLong MEDIA_STATE_CHANGES = new AtomicLong();
    static final AtomicLong TASK_VIEWS_CREATED = new AtomicLong();
    static final AtomicLong EMPTY_ROW_TASK_VIEWS_RELEASED = new AtomicLong();
    static final AtomicLong SURFACE_TRANSFORMS = new AtomicLong();
    static final AtomicLong SCALE_REPAIRS_SCHEDULED = new AtomicLong();
    static final AtomicLong SCALE_REPAIRS_EXECUTED = new AtomicLong();
    static final AtomicLong SCALE_REPAIRS_COALESCED = new AtomicLong();
    static final AtomicLong SCALE_REPAIRS_SKIPPED = new AtomicLong();
    static final AtomicLong FRAME_RATE_HINTS_SET = new AtomicLong();
    static final AtomicLong FRAME_RATE_HINTS_SKIPPED = new AtomicLong();
    static final AtomicLong FRAME_RATE_HINTS_CLEARED = new AtomicLong();
    static final AtomicLong TASK_LOOKUPS = new AtomicLong();
    static final AtomicLong SIDE_ROWS_TRIMMED = new AtomicLong();
    static final AtomicLong OWNED_TASKS = new AtomicLong();
    static final AtomicLong TASK_STATES = new AtomicLong();
    static final AtomicLong PREVIEW_RESUME_VISIBLE = new AtomicLong();
    static final AtomicLong PREVIEW_RESUME_FRAME = new AtomicLong();
    static final AtomicLong PREVIEW_RESUME_TIMEOUT = new AtomicLong();
    static final AtomicLong PREVIEW_RESUME_WAITING = new AtomicLong();

    private WorkspaceRuntimeCounters() {}

    static String snapshot() {
        return "topRefresh=" + TOP_APP_REFRESHES.get()
                + " mediaPoll=" + MEDIA_WATCHDOG_POLLS.get()
                + " mediaStateRefresh=" + MEDIA_STATE_REFRESHES.get()
                + " mediaStateChange=" + MEDIA_STATE_CHANGES.get()
                + " taskViewCreated=" + TASK_VIEWS_CREATED.get()
                + " emptyRowTaskViewsReleased=" + EMPTY_ROW_TASK_VIEWS_RELEASED.get()
                + " surfaceTransform=" + SURFACE_TRANSFORMS.get()
                + " scaleRepairScheduled=" + SCALE_REPAIRS_SCHEDULED.get()
                + " scaleRepairExecuted=" + SCALE_REPAIRS_EXECUTED.get()
                + " scaleRepairCoalesced=" + SCALE_REPAIRS_COALESCED.get()
                + " scaleRepairSkipped=" + SCALE_REPAIRS_SKIPPED.get()
                + " frameRateSet=" + FRAME_RATE_HINTS_SET.get()
                + " frameRateSkipped=" + FRAME_RATE_HINTS_SKIPPED.get()
                + " frameRateCleared=" + FRAME_RATE_HINTS_CLEARED.get()
                + " taskLookup=" + TASK_LOOKUPS.get()
                + " rowsTrimmed=" + SIDE_ROWS_TRIMMED.get()
                + " ownedTasks=" + OWNED_TASKS.get()
                + " taskStates=" + TASK_STATES.get()
                + " previewResumeVisible=" + PREVIEW_RESUME_VISIBLE.get()
                + " previewResumeFrame=" + PREVIEW_RESUME_FRAME.get()
                + " previewResumeTimeout=" + PREVIEW_RESUME_TIMEOUT.get()
                + " previewResumeWaiting=" + PREVIEW_RESUME_WAITING.get();
    }
}
