package io.github.zerohomers0.onesteplite;

import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Whitelisted JSON wire format shared by the reporter and provider store. */
final class DiagnosticJson {
    private DiagnosticJson() {}

    static String snapshotString(DiagnosticSnapshot snapshot) {
        try {
            return snapshot(snapshot).toString();
        } catch (JSONException impossible) {
            throw new IllegalStateException("Diagnostic snapshot serialization failed", impossible);
        }
    }

    static JSONObject sanitize(String value) throws JSONException {
        if (value == null || value.isEmpty()
                || value.length() > DiagnosticsProtocol.MAX_SNAPSHOT_CHARS) return null;
        JSONObject incoming = new JSONObject(value);
        DiagnosticSnapshot parsed = fromJson(incoming);
        return snapshot(parsed);
    }

    static JSONObject coverage() throws JSONException {
        JSONObject coverage = new JSONObject();
        coverage.put("frameSignal", "HOST_CHOREOGRAPHER");
        coverage.put("frameSampling", "EVENT_BURST_VISIBLE_UNLOCKED");
        coverage.put("excludedDetails", "APP_IME_SURFACEFLINGER");
        coverage.put("retentionHours", 24);
        coverage.put("memoryRetentionMinutes", 10);
        coverage.put("abnormalRetentionHours", 24);
        coverage.put("abnormalEventCapacity", DiagnosticsProtocol.MAX_ABNORMAL_EVENTS);
        coverage.put("clockModel", "WALL_AND_UPTIME_PER_SNAPSHOT");
        coverage.put("historyModel", "LATEST_SNAPSHOT_PER_PROCESS_WITH_ABNORMAL_HISTORY");
        coverage.put("runtimeFacts", "COUNT_ONLY_NO_USER_DATA");
        coverage.put("inputSignal", "GESTURE_MONITOR_CALLBACK_STATS");
        coverage.put("eventIdentity", "COMPONENT_SITE_CORRELATION");
        coverage.put("abnormalFollowUp", "ONE_SHOT_1000MS");
        return coverage;
    }

    static DiagnosticSnapshot fromJson(JSONObject value) throws JSONException {
        int schema = value.getInt("schemaVersion");
        if (schema < 3 || schema > DiagnosticsProtocol.SCHEMA_VERSION) throw new JSONException("Unsupported schema");
        DiagnosticsProtocol.Role role = DiagnosticsProtocol.Role.valueOf(value.getString("role"));
        List<DiagnosticEvent> events = events(value.getJSONArray("events"));
        JSONArray issueArray = value.optJSONArray("issueEvents");
        JSONArray abnormalArray = value.optJSONArray("abnormalEvents");
        List<String> runtimeFacts = facts(value.optJSONArray("runtimeFacts"));
        List<DiagnosticEvent> issue = issueArray == null ? List.of() : events(issueArray);
        List<DiagnosticEvent> abnormal = abnormalArray == null ? List.of() : events(abnormalArray);
        return new DiagnosticSnapshot(DiagnosticsProtocol.SCHEMA_VERSION, role, value.getInt("pid"),
                value.getLong("processGeneration"), value.getLong("generatedAtWallMillis"),
                value.optLong("generatedAtUptimeMillis", 0L), value.getLong("sceneGeneration"),
                value.optLong("abnormalCount", 0L), value.optLong("droppedCount", 0L),
                runtimeFacts, events, issue, abnormal);
    }

    static JSONObject snapshot(DiagnosticSnapshot value) throws JSONException {
        JSONObject out = new JSONObject();
        out.put("schemaVersion", value.schemaVersion());
        out.put("role", value.role().name());
        out.put("pid", value.pid());
        out.put("processGeneration", value.processGeneration());
        out.put("generatedAtWallMillis", value.generatedAtWallMillis());
        out.put("generatedAtUptimeMillis", value.generatedAtUptimeMillis());
        out.put("sceneGeneration", value.sceneGeneration());
        out.put("abnormalCount", value.abnormalCount());
        out.put("droppedCount", value.droppedCount());
        JSONArray runtimeFacts = new JSONArray();
        for (String fact : value.runtimeFacts()) runtimeFacts.put(fact);
        out.put("runtimeFacts", runtimeFacts);
        out.put("events", events(value.events()));
        out.put("issueEvents", events(value.issueEvents()));
        out.put("abnormalEvents", events(value.abnormalEvents()));
        return out;
    }

    private static List<String> facts(JSONArray values) throws JSONException {
        if (values == null) return List.of();
        if (values.length() > DiagnosticsProtocol.MAX_RUNTIME_FACTS)
            throw new JSONException("Too many runtime facts");
        List<String> facts = new ArrayList<>(values.length());
        for (int i = 0; i < values.length(); i++) {
            String fact = values.getString(i);
            if (fact == null || fact.isBlank()
                    || fact.length() > DiagnosticsProtocol.MAX_RUNTIME_FACT_CHARS)
                throw new JSONException("Invalid runtime fact");
            facts.add(fact);
        }
        return facts;
    }

    private static List<DiagnosticEvent> events(JSONArray values) throws JSONException {
        if (values.length() > DiagnosticsProtocol.MAX_EVENTS) {
            throw new JSONException("Too many diagnostic events");
        }
        List<DiagnosticEvent> events = new ArrayList<>(values.length());
        for (int i = 0; i < values.length(); i++) {
            JSONObject event = values.getJSONObject(i);
            events.add(new DiagnosticEvent(event.getLong("sequence"), event.getLong("uptimeMillis"),
                    event.getLong("processGeneration"), event.getLong("sceneGeneration"),
                    event.optLong("operation", 0L),
                    DiagnosticsProtocol.Stage.valueOf(event.getString("stage")),
                    DiagnosticsProtocol.Result.valueOf(event.getString("result")),
                    DiagnosticsProtocol.Code.valueOf(event.optString("code", "NONE")),
                    DiagnosticsProtocol.Component.valueOf(event.optString("component", "NONE")),
                    DiagnosticsProtocol.Site.valueOf(event.optString("site", "NONE")),
                    Math.max(0L, event.optLong("correlationId", 0L)),
                    event.optInt("durationMillis", 0), Math.max(1, event.optInt("repeatCount", 1))));
        }
        return events;
    }

    private static JSONArray events(List<DiagnosticEvent> values) throws JSONException {
        JSONArray out = new JSONArray();
        for (DiagnosticEvent event : values) {
            JSONObject row = new JSONObject();
            row.put("sequence", event.sequence());
            row.put("uptimeMillis", event.uptimeMillis());
            row.put("processGeneration", event.processGeneration());
            row.put("sceneGeneration", event.sceneGeneration());
            row.put("operation", event.operation());
            row.put("stage", event.stage().name());
            row.put("result", event.result().name());
            row.put("code", event.code().name());
            row.put("component", event.component().name());
            row.put("site", event.site().name());
            row.put("correlationId", event.correlationId());
            row.put("durationMillis", event.durationMillis());
            row.put("repeatCount", event.repeatCount());
            out.put(row);
        }
        return out;
    }
}
