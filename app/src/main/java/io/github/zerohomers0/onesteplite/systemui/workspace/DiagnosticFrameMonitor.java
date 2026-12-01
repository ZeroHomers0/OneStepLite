package io.github.zerohomers0.onesteplite;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;
import android.view.Choreographer;
import android.view.Display;

/** Samples Host frame pacing in short event-triggered bursts, never continuously while idle. */
final class DiagnosticFrameMonitor {
    private static final long BURST_MS = 4_000L;
    private static final long ISSUE_COALESCE_MS = 1_000L;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final Choreographer.FrameCallback CALLBACK = DiagnosticFrameMonitor::frame;
    private static volatile boolean visible;
    private static volatile boolean sampling;
    private static boolean callbackPosted;
    private static volatile float refreshRate = 60f;
    private static long samplingUntil;
    private static long lastFrameNanos;
    private static volatile long frames;
    private static volatile long maxIntervalMillis;
    private static volatile long bursts;
    private static volatile long lastFrames;
    private static volatile long lastMaxIntervalMillis;
    private static int slowStreak;
    private static boolean windowSlow;
    private static long lastIssueAt;

    private DiagnosticFrameMonitor() {}

    static void configure(Context context) {
        if (context == null) return;
        try {
            Display display = context.getDisplay();
            if (display != null) {
                float measured = display.getRefreshRate();
                if (measured >= 30f && measured <= 240f) refreshRate = measured;
            }
        } catch (RuntimeException ignored) {
            // The fallback is a conservative 60 Hz budget.
        }
        DiagnosticRuntime.installFrameBurstSink(DiagnosticFrameMonitor::requestBurst);
    }

    static void onScene(int scene) {
        boolean nextVisible = scene == WorkspaceHost.ACTIVE || scene == WorkspaceHost.SUSPENDING
                || scene == WorkspaceHost.RESUMING;
        Runnable update = () -> {
            visible = nextVisible;
            WorkspaceDebugController.refreshRuntimeFactsSoon();
            if (nextVisible) requestBurstOnMain();
            else stopSampling(true);
        };
        if (Looper.myLooper() == Looper.getMainLooper()) update.run();
        else MAIN.post(update);
    }

    static void requestBurst() {
        if (Looper.myLooper() == Looper.getMainLooper()) requestBurstOnMain();
        else MAIN.post(DiagnosticFrameMonitor::requestBurstOnMain);
    }

    private static void requestBurstOnMain() {
        if (!visible) return;
        WorkspaceHost host = WorkspaceHost.currentInstance();
        if (host == null || !host.screenOn || host.keyguardLocked
                || host.scene == WorkspaceHost.SUSPENDED) return;
        samplingUntil = android.os.SystemClock.uptimeMillis() + BURST_MS;
        if (sampling) return;
        sampling = true;
        resetWindow();
        lastFrameNanos = 0L;
        postNext();
    }

    private static void postNext() {
        if (!sampling || callbackPosted) return;
        callbackPosted = true;
        Choreographer.getInstance().postFrameCallback(CALLBACK);
    }

    private static void frame(long frameTimeNanos) {
        callbackPosted = false;
        if (!sampling) return;
        WorkspaceHost host = WorkspaceHost.currentInstance();
        long now = android.os.SystemClock.uptimeMillis();
        if (!visible || now >= samplingUntil || host == null || !host.screenOn || host.keyguardLocked
                || host.scene == WorkspaceHost.SUSPENDED) {
            finishBurst();
            return;
        }
        if (lastFrameNanos != 0L && frameTimeNanos > lastFrameNanos) {
            long interval = (frameTimeNanos - lastFrameNanos) / 1_000_000L;
            maxIntervalMillis = Math.max(maxIntervalMillis, interval);
            long budget = Math.max(8L, Math.round(1_000f / refreshRate));
            if (interval >= Math.max(24L, Math.round(budget * 1.75f))) {
                slowStreak++;
                windowSlow = true;
                if (slowStreak >= 3 && (lastIssueAt == 0L || now - lastIssueAt >= ISSUE_COALESCE_MS)) {
                    lastIssueAt = now;
                    DiagnosticRuntime.event(0L, DiagnosticsProtocol.Stage.FRAME,
                            DiagnosticsProtocol.Result.TIMEOUT,
                            (int) Math.min(Integer.MAX_VALUE, interval),
                            DiagnosticsProtocol.Code.FRAME_TIMEOUT,
                            DiagnosticsProtocol.Component.FRAME,
                            DiagnosticsProtocol.Site.FRAME_BURST);
                    slowStreak = 0;
                }
            } else {
                slowStreak = 0;
            }
        }
        lastFrameNanos = frameTimeNanos;
        frames++;
        postNext();
    }

    private static void finishBurst() {
        if (frames > 0) {
            bursts++;
            lastFrames = frames;
            lastMaxIntervalMillis = maxIntervalMillis;
            DiagnosticRuntime.event(0L, DiagnosticsProtocol.Stage.FRAME,
                    windowSlow ? DiagnosticsProtocol.Result.TIMEOUT : DiagnosticsProtocol.Result.OK,
                    (int) Math.min(Integer.MAX_VALUE, maxIntervalMillis),
                    windowSlow ? DiagnosticsProtocol.Code.FRAME_TIMEOUT
                            : DiagnosticsProtocol.Code.NONE,
                    DiagnosticsProtocol.Component.FRAME,
                    DiagnosticsProtocol.Site.FRAME_BURST);
            DiagnosticRuntime.requestNormalPublish();
        }
        stopSampling(false);
    }

    static String diagnosticSnapshot() {
        return "frame visible=" + visible + " sampling=" + sampling
                + " refreshHz=" + refreshRate + " bursts=" + bursts
                + " lastFrames=" + lastFrames + " lastMaxIntervalMs=" + lastMaxIntervalMillis
                + " currentFrames=" + frames + " currentMaxIntervalMs=" + maxIntervalMillis;
    }

    private static void stopSampling(boolean report) {
        if (report) finishBurst();
        else {
            sampling = false;
            samplingUntil = 0L;
            if (callbackPosted) {
                Choreographer.getInstance().removeFrameCallback(CALLBACK);
                callbackPosted = false;
            }
            resetWindow();
            lastFrameNanos = 0L;
        }
    }

    private static void resetWindow() {
        frames = 0L;
        maxIntervalMillis = 0L;
        slowStreak = 0;
        windowSlow = false;
    }
}
