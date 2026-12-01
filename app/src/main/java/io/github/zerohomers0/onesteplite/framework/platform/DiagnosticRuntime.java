package io.github.zerohomers0.onesteplite;

import android.os.Process;
import android.os.SystemClock;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import java.util.function.Supplier;

/** Process-local diagnostics facade. Normal calls only append to an in-memory bounded ring. */
final class DiagnosticRuntime {
    private static final DiagnosticJournal JOURNAL = new DiagnosticJournal();
    private static final AtomicLong SCENE = new AtomicLong();
    private static final AtomicLong OPERATION = new AtomicLong();
    private static final long PROCESS_GENERATION = System.nanoTime() & Long.MAX_VALUE;
    private static volatile DiagnosticsProtocol.Role role = DiagnosticsProtocol.Role.MODULE;
    private static volatile Consumer<DiagnosticSnapshot> abnormalSink;
    private static volatile Runnable normalSink;
    private static volatile Runnable frameBurstSink;
    private static volatile Supplier<List<String>> runtimeFactsSupplier = () -> List.of();
    private static volatile boolean enabled;

    private DiagnosticRuntime() {}

    static void configure(DiagnosticsProtocol.Role nextRole) {
        enabled = true;
        if (nextRole != null) role = nextRole;
    }

    static boolean isEnabled() {
        return enabled;
    }

    static DiagnosticsProtocol.Role role() {
        return role;
    }

    static long begin() {
        return OPERATION.incrementAndGet();
    }

    static void setSceneGeneration(long generation) {
        if (generation < 0) return;
        SCENE.accumulateAndGet(generation, Math::max);
    }

    static void bumpSceneGeneration() {
        SCENE.incrementAndGet();
    }

    static void event(DiagnosticsProtocol.Stage stage, DiagnosticsProtocol.Result result) {
        event(0L, stage, result, 0, DiagnosticsProtocol.Code.NONE);
    }

    static void event(DiagnosticsProtocol.Stage stage, DiagnosticsProtocol.Result result,
            DiagnosticsProtocol.Code code) {
        event(0L, stage, result, 0, code);
    }

    static void event(DiagnosticsProtocol.Stage stage, DiagnosticsProtocol.Result result,
            int durationMillis) {
        event(0L, stage, result, durationMillis, DiagnosticsProtocol.Code.NONE);
    }

    static void event(long operation, DiagnosticsProtocol.Stage stage,
            DiagnosticsProtocol.Result result, int durationMillis) {
        event(operation, stage, result, durationMillis, DiagnosticsProtocol.Code.NONE);
    }

    static void event(long operation, DiagnosticsProtocol.Stage stage,
            DiagnosticsProtocol.Result result, int durationMillis, DiagnosticsProtocol.Code code) {
        if (!enabled || stage == null || result == null) return;
        long uptime = SystemClock.uptimeMillis();
        long scene = SCENE.get();
        DiagnosticEvent event = JOURNAL.record(uptime, PROCESS_GENERATION, scene, operation,
                stage, result, code == null ? DiagnosticsProtocol.Code.NONE : code,
                Math.max(0, durationMillis));
        if (event.abnormal()) publish(JOURNAL.snapshot(role, Process.myPid(),
                PROCESS_GENERATION, System.currentTimeMillis(), scene, uptime, runtimeFacts(uptime)));
    }

    static DiagnosticSnapshot snapshot() {
        long now = SystemClock.uptimeMillis();
        return JOURNAL.snapshot(role, Process.myPid(), PROCESS_GENERATION,
                System.currentTimeMillis(), SCENE.get(), now, runtimeFacts(now));
    }

    static void installRuntimeFacts(Supplier<List<String>> supplier) {
        runtimeFactsSupplier = supplier == null ? () -> List.of() : supplier;
    }

    private static List<String> runtimeFacts(long now) {
        List<String> facts = new ArrayList<>();
        java.lang.Runtime runtime = java.lang.Runtime.getRuntime();
        facts.add("process role=" + role.name() + " pid=" + Process.myPid()
                + " uptimeMs=" + now
                + " heapUsedKb=" + ((runtime.totalMemory() - runtime.freeMemory()) / 1024L)
                + " heapMaxKb=" + (runtime.maxMemory() / 1024L)
                + " threads=" + Thread.activeCount());
        try {
            List<String> supplied = runtimeFactsSupplier.get();
            if (supplied != null) {
                for (String fact : supplied) {
                    if (fact == null || fact.isBlank()) continue;
                    facts.add(fact.length() > DiagnosticsProtocol.MAX_RUNTIME_FACT_CHARS
                            ? fact.substring(0, DiagnosticsProtocol.MAX_RUNTIME_FACT_CHARS) : fact);
                    if (facts.size() >= DiagnosticsProtocol.MAX_RUNTIME_FACTS) break;
                }
            }
        } catch (Throwable unavailable) {
            facts.add("runtimeFacts=UNAVAILABLE");
        }
        if (facts.size() > DiagnosticsProtocol.MAX_RUNTIME_FACTS)
            facts = new ArrayList<>(facts.subList(0, DiagnosticsProtocol.MAX_RUNTIME_FACTS));
        return List.copyOf(facts);
    }

    static long revision() {
        return JOURNAL.revision();
    }

    static void installAbnormalSink(Consumer<DiagnosticSnapshot> sink) {
        abnormalSink = sink;
    }

    static void installNormalSink(Runnable sink) {
        normalSink = sink;
    }

    static void installFrameBurstSink(Runnable sink) {
        frameBurstSink = sink;
    }

    static void requestNormalPublish() {
        Runnable sink = normalSink;
        if (sink == null) return;
        try {
            sink.run();
        } catch (RuntimeException ignored) {
            // Diagnostics must never change the operation being observed.
        }
    }

    static void requestFrameBurst() {
        Runnable sink = frameBurstSink;
        if (sink == null) return;
        try {
            sink.run();
        } catch (RuntimeException ignored) {
            // Diagnostics must never change the operation being observed.
        }
    }

    private static void publish(DiagnosticSnapshot snapshot) {
        Consumer<DiagnosticSnapshot> sink = abnormalSink;
        if (sink == null) return;
        try {
            sink.accept(snapshot);
        } catch (RuntimeException ignored) {
            // Diagnostics must never change the operation being observed.
        }
    }
}
