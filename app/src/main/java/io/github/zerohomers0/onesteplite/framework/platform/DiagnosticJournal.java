package io.github.zerohomers0.onesteplite;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Thread-safe bounded event ring with coalescing, timeout retention and abnormal post-window capture. */
final class DiagnosticJournal {
    static final long MAX_AGE_MS = 10L * 60L * 1000L;
    static final long MAX_ABNORMAL_AGE_MS = 24L * 60L * 60L * 1000L;
    private static final long NORMAL_COALESCE_MS = 1_000L;
    private static final long ABNORMAL_COALESCE_MS = 30_000L;
    private static final long ISSUE_WINDOW_MS = 5_000L;

    private final ArrayDeque<DiagnosticEvent> events = new ArrayDeque<>();
    private final ArrayDeque<DiagnosticEvent> abnormalEvents = new ArrayDeque<>();
    private List<DiagnosticEvent> issueEvents = Collections.emptyList();
    private long issueWindowUntil;
    private long sequence;
    private long abnormalCount;
    private long droppedCount;

    synchronized DiagnosticEvent record(long uptimeMillis, long processGeneration,
            long sceneGeneration, long operation, DiagnosticsProtocol.Stage stage,
            DiagnosticsProtocol.Result result, DiagnosticsProtocol.Code code, int durationMillis) {
        return record(uptimeMillis, processGeneration, sceneGeneration, operation, stage, result,
                code, DiagnosticsProtocol.Component.NONE, DiagnosticsProtocol.Site.NONE, 0L,
                durationMillis);
    }

    synchronized DiagnosticEvent record(long uptimeMillis, long processGeneration,
            long sceneGeneration, long operation, DiagnosticsProtocol.Stage stage,
            DiagnosticsProtocol.Result result, DiagnosticsProtocol.Code code,
            DiagnosticsProtocol.Component component, DiagnosticsProtocol.Site site,
            long correlationId, int durationMillis) {
        DiagnosticEvent incoming = new DiagnosticEvent(++sequence, uptimeMillis, processGeneration,
                sceneGeneration, operation, stage, result, code == null
                        ? DiagnosticsProtocol.Code.NONE : code, component, site, correlationId,
                durationMillis, 1);
        if (result.abnormal()) {
            abnormalCount++;
            appendAbnormal(incoming, uptimeMillis);
            issueWindowUntil = Math.max(issueWindowUntil, uptimeMillis + ISSUE_WINDOW_MS);
        }
        prune(uptimeMillis);

        DiagnosticEvent last = events.peekLast();
        if (last != null && mergeable(last, incoming, uptimeMillis)) {
            events.removeLast();
            events.addLast(last.repeated(uptimeMillis, durationMillis));
        } else {
            events.addLast(incoming);
            if (events.size() > DiagnosticsProtocol.MAX_EVENTS) {
                events.removeFirst();
                droppedCount++;
            }
        }
        if (uptimeMillis <= issueWindowUntil) issueEvents = tailCopy(events, DiagnosticsProtocol.MAX_ISSUE_CONTEXT);
        return events.peekLast();
    }

    synchronized DiagnosticSnapshot snapshot(DiagnosticsProtocol.Role role, int pid,
            long processGeneration, long generatedAtWallMillis, long sceneGeneration,
            long nowUptimeMillis, List<String> runtimeFacts) {
        long cutoff = cutoff(nowUptimeMillis);
        List<DiagnosticEvent> recent = pruneCopy(events, cutoff);
        List<DiagnosticEvent> issue = pruneCopy(issueEvents, cutoff);
        List<DiagnosticEvent> abnormal = pruneCopy(abnormalEvents,
                Math.max(0L, nowUptimeMillis - MAX_ABNORMAL_AGE_MS));
        return new DiagnosticSnapshot(DiagnosticsProtocol.SCHEMA_VERSION, role, pid,
                processGeneration, generatedAtWallMillis, nowUptimeMillis, sceneGeneration,
                abnormalCount, droppedCount, runtimeFacts, recent, issue, abnormal);
    }

    synchronized long revision() {
        return sequence;
    }

    synchronized List<DiagnosticEvent> events() {
        return List.copyOf(events);
    }

    private void prune(long nowUptimeMillis) {
        long cutoff = cutoff(nowUptimeMillis);
        while (!events.isEmpty() && events.peekFirst().uptimeMillis() < cutoff) {
            events.removeFirst();
        }
        if (!issueEvents.isEmpty() && issueEvents.get(issueEvents.size() - 1).uptimeMillis() < cutoff) {
            issueEvents = Collections.emptyList();
        }
        long abnormalCutoff = Math.max(0L, nowUptimeMillis - MAX_ABNORMAL_AGE_MS);
        while (!abnormalEvents.isEmpty() && abnormalEvents.peekFirst().uptimeMillis() < abnormalCutoff) {
            abnormalEvents.removeFirst();
        }
    }

    private void appendAbnormal(DiagnosticEvent incoming, long nowUptimeMillis) {
        DiagnosticEvent last = abnormalEvents.peekLast();
        if (last != null && mergeable(last, incoming, nowUptimeMillis)) {
            abnormalEvents.removeLast();
            abnormalEvents.addLast(last.repeated(incoming.uptimeMillis(), incoming.durationMillis()));
        } else {
            abnormalEvents.addLast(incoming);
        }
        while (abnormalEvents.size() > DiagnosticsProtocol.MAX_ABNORMAL_EVENTS) {
            abnormalEvents.removeFirst();
        }
    }

    private static List<DiagnosticEvent> pruneCopy(Iterable<DiagnosticEvent> source, long cutoff) {
        List<DiagnosticEvent> retained = new ArrayList<>();
        for (DiagnosticEvent event : source) {
            if (event.uptimeMillis() >= cutoff) retained.add(event);
        }
        return retained;
    }

    private static long cutoff(long nowUptimeMillis) {
        return Math.max(0L, nowUptimeMillis - MAX_AGE_MS);
    }

    private static List<DiagnosticEvent> tailCopy(ArrayDeque<DiagnosticEvent> source, int limit) {
        if (source.size() <= limit) return List.copyOf(source);
        List<DiagnosticEvent> retained = new ArrayList<>(limit);
        int skip = source.size() - limit;
        for (DiagnosticEvent event : source) {
            if (skip-- > 0) continue;
            retained.add(event);
        }
        return retained;
    }

    private static boolean mergeable(DiagnosticEvent previous, DiagnosticEvent next, long now) {
        if (previous.stage() != next.stage() || previous.result() != next.result()
                || previous.code() != next.code()
                || previous.sceneGeneration() != next.sceneGeneration()
                || previous.component() != next.component() || previous.site() != next.site()
                || previous.correlationId() != next.correlationId()) return false;
        if (previous.operation() != 0 && next.operation() != 0
                && previous.operation() != next.operation()) return false;
        long window = next.abnormal() ? ABNORMAL_COALESCE_MS : NORMAL_COALESCE_MS;
        return now >= previous.uptimeMillis() && now - previous.uptimeMillis() <= window;
    }
}
