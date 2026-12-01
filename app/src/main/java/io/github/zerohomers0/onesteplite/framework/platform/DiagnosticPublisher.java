package io.github.zerohomers0.onesteplite;

import android.content.Context;
import android.net.Uri;
import android.os.Bundle;
import java.lang.ref.WeakReference;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/** Publishes bounded diagnostics snapshots to the module-owned provider off the hot path. */
final class DiagnosticPublisher {
    private static final AtomicBoolean PENDING = new AtomicBoolean();
    private static final AtomicLong NEXT_NORMAL = new AtomicLong();
    private static final long NORMAL_INTERVAL_MS = 120_000L;
    private static final long FOLLOW_UP_DELAY_MS = 1_000L;
    private static final AtomicLong LAST_PUBLISHED_REVISION = new AtomicLong();
    private static final AtomicBoolean REPUBLISH = new AtomicBoolean();
    private static final AtomicLong FOLLOW_UP_GENERATION = new AtomicLong();
    private static volatile ScheduledFuture<?> followUp;
    private static volatile WeakReference<Context> context = new WeakReference<>(null);
    private static volatile DiagnosticsProtocol.Role role = DiagnosticsProtocol.Role.APPLICATION;

    private DiagnosticPublisher() {}

    static synchronized void attach(Context source, DiagnosticsProtocol.Role processRole) {
        if (source == null || processRole == null) return;
        Context application = source.getApplicationContext();
        context = new WeakReference<>(application == null ? source : application);
        role = processRole;
        DiagnosticRuntime.configure(processRole);
        ShareDiagnosticSink.install(DiagnosticPublisher::shareEvent);
        DiagnosticRuntime.installNormalSink(DiagnosticPublisher::requestPublishIfDue);
        if (processRole == DiagnosticsProtocol.Role.SYSTEM_UI
                || processRole == DiagnosticsProtocol.Role.SYSTEM_SERVER) {
            DiagnosticRuntime.installAbnormalSink(DiagnosticPublisher::onAbnormal);
        }
    }

    static void requestPublishIfDue() {
        if (DiagnosticRuntime.revision() <= LAST_PUBLISHED_REVISION.get()) return;
        long now = android.os.SystemClock.uptimeMillis();
        long next = NEXT_NORMAL.get();
        if (now < next) return;
        if (!NEXT_NORMAL.compareAndSet(next, now + NORMAL_INTERVAL_MS)) return;
        requestPublish();
    }

    static void requestPublish() {
        if (!PENDING.compareAndSet(false, true)) {
            REPUBLISH.set(true);
            return;
        }
        try {
            BackgroundExecutor.execute(DiagnosticPublisher::publish);
        } catch (RuntimeException rejected) {
            finishPublish();
        }
    }

    private static void onAbnormal() {
        requestPublish();
        scheduleFollowUp();
    }

    private static synchronized void scheduleFollowUp() {
        long generation = FOLLOW_UP_GENERATION.incrementAndGet();
        ScheduledFuture<?> previous = followUp;
        if (previous != null) previous.cancel(false);
        try {
            followUp = BackgroundExecutor.schedule(() -> {
                if (generation == FOLLOW_UP_GENERATION.get()) requestPublish();
            }, FOLLOW_UP_DELAY_MS);
        } catch (RuntimeException ignored) {
            followUp = null;
        }
    }

    private static void shareEvent(ShareDiagnostics.Stage stage, ShareDiagnostics.Code code) {
        DiagnosticRuntime.event(0L, shareStage(stage), shareResult(code), 0);
    }

    private static DiagnosticsProtocol.Stage shareStage(ShareDiagnostics.Stage stage) {
        switch (stage) {
            case EXTRACT: return DiagnosticsProtocol.Stage.EXTRACT;
            case IMAGE_ENCODE:
            case IMAGE_STORE: return DiagnosticsProtocol.Stage.IMAGE;
            case IMAGE_LIFT: return DiagnosticsProtocol.Stage.EXTRACT;
            case POINTER:
            case DRAG: return DiagnosticsProtocol.Stage.DRAG;
            case COPY:
            case DELIVERY: return DiagnosticsProtocol.Stage.DELIVERY;
            case READ: return DiagnosticsProtocol.Stage.READ;
            default: return DiagnosticsProtocol.Stage.SHARE;
        }
    }

    private static DiagnosticsProtocol.Result shareResult(ShareDiagnostics.Code code) {
        switch (code) {
            case FAILED: return DiagnosticsProtocol.Result.FAILED;
            case TIMEOUT: return DiagnosticsProtocol.Result.TIMEOUT;
            case UNSUPPORTED: return DiagnosticsProtocol.Result.UNSUPPORTED;
            case REJECTED:
            case CAPACITY:
            case NO_SESSION: return DiagnosticsProtocol.Result.REJECTED;
            case CANCELLED: return DiagnosticsProtocol.Result.CANCELLED;
            case STARTED: return DiagnosticsProtocol.Result.STARTED;
            case NO_CONTENT: return DiagnosticsProtocol.Result.UNKNOWN;
            default: return DiagnosticsProtocol.Result.OK;
        }
    }

    private static void publish() {
        try {
            Context current = context.get();
            if (current == null || role == DiagnosticsProtocol.Role.APPLICATION
                    || role == DiagnosticsProtocol.Role.MODULE) return;
            long revision = DiagnosticRuntime.revision();
            String snapshot = DiagnosticJson.snapshotString(DiagnosticRuntime.snapshot());
            Bundle request = new Bundle();
            request.putInt(DiagnosticsProtocol.EXTRA_PROTOCOL_VERSION, ProtocolVersion.CURRENT);
            request.putString(DiagnosticsProtocol.EXTRA_SNAPSHOT, snapshot);
            Bundle reply = current.getContentResolver().call(Uri.parse(ContentProtocol.ROOT_URI),
                    DiagnosticsProtocol.CALL_APPEND, null, request);
            boolean saved = reply != null
                    && reply.getBoolean(DiagnosticsProtocol.EXTRA_SAVED, false);
            if (saved) LAST_PUBLISHED_REVISION.accumulateAndGet(revision, Math::max);
            else android.util.Log.w(Tags.PROBE, "runtime diagnostics snapshot was not accepted");
        } catch (Throwable unavailable) {
            android.util.Log.w(Tags.PROBE, "runtime diagnostics publish deferred: "
                    + unavailable.getClass().getSimpleName());
        } finally {
            finishPublish();
        }
    }

    private static void finishPublish() {
        PENDING.set(false);
        if (REPUBLISH.getAndSet(false)) requestPublish();
    }
}
