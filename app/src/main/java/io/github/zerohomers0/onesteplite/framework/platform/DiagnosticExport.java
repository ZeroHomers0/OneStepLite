package io.github.zerohomers0.onesteplite;

import android.content.Context;
import android.net.Uri;
import android.os.Bundle;
import android.os.SystemClock;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Views and exports user-initiated diagnostics without collecting content data. */
final class DiagnosticExport {
    record Summary(int events, long abnormal, int abnormalDetails, int runtimeFacts,
            int processes, String missingRoles, String latestEvent, long snapshotAgeSeconds) {}

    private DiagnosticExport() {}

    static Summary summary(Context context) throws IOException {
        try {
            JSONObject report = new JSONObject(collect(context, false));
            JSONArray processes = report.optJSONArray("processes");
            int events = 0;
            int abnormalDetails = 0;
            int runtimeFacts = 0;
            long abnormal = 0L;
            String latest = "none";
            long latestTime = -1L;
            long newestWallMillis = 0L;
            if (processes != null) {
                for (int i = 0; i < processes.length(); i++) {
                    JSONObject process = processes.optJSONObject(i);
                    if (process == null) continue;
                    abnormal += process.optLong("abnormalCount", 0L);
                    JSONArray abnormalRows = process.optJSONArray("abnormalEvents");
                    if (abnormalRows != null) abnormalDetails += abnormalRows.length();
                    JSONArray facts = process.optJSONArray("runtimeFacts");
                    if (facts != null) runtimeFacts += facts.length();
                    newestWallMillis = Math.max(newestWallMillis,
                            process.optLong("generatedAtWallMillis", 0L));
                    JSONArray rows = process.optJSONArray("events");
                    if (rows == null) continue;
                    events += rows.length();
                    for (int row = 0; row < rows.length(); row++) {
                        JSONObject event = rows.optJSONObject(row);
                        if (event == null) continue;
                        long time = event.optLong("uptimeMillis", 0L);
                        if (time >= latestTime) {
                            latestTime = time;
                            latest = event.optString("stage", "UNKNOWN") + "/"
                                    + event.optString("result", "UNKNOWN") + "/"
                                    + event.optString("code", "NONE");
                        }
                    }
                }
            }
            long ageSeconds = newestWallMillis <= 0L ? -1L
                    : Math.max(0L, (System.currentTimeMillis() - newestWallMillis) / 1000L);
            return new Summary(events, abnormal, abnormalDetails, runtimeFacts,
                    processes == null ? 0 : processes.length(),
                    report.optJSONArray("missingRoles") == null ? ""
                            : report.optJSONArray("missingRoles").join(","), latest, ageSeconds);
        } catch (JSONException invalid) {
            throw new IOException("Unable to read runtime diagnostics", invalid);
        }
    }

    static String createReport(Context context) throws IOException {
        return collect(context, true);
    }

    static void write(Context context, Uri destination, String report) throws IOException {
        if (destination == null) throw new IOException("No report destination");
        try (OutputStream output = context.getContentResolver().openOutputStream(destination, "wt")) {
            if (output == null) throw new IOException("Report destination unavailable");
            output.write(report.getBytes(StandardCharsets.UTF_8));
            output.flush();
        }
    }

    private static String collect(Context context, boolean recordExport) throws IOException {
        long operation = recordExport ? DiagnosticRuntime.begin() : 0L;
        if (recordExport) DiagnosticRuntime.event(operation, DiagnosticsProtocol.Stage.EXPORT,
                DiagnosticsProtocol.Result.STARTED, 0);
        String local = DiagnosticJson.snapshotString(DiagnosticRuntime.snapshot());
        try {
            Bundle request = new Bundle();
            request.putInt(DiagnosticsProtocol.EXTRA_PROTOCOL_VERSION, ProtocolVersion.CURRENT);
            Bundle reply = context.getContentResolver().call(Uri.parse(ContentProtocol.ROOT_URI),
                    DiagnosticsProtocol.CALL_REPORT, null, request);
            String report = reply == null ? null : reply.getString(DiagnosticsProtocol.EXTRA_REPORT);
            if (report == null || report.isEmpty()) report = localOnly(local);
            if (recordExport) DiagnosticRuntime.event(operation, DiagnosticsProtocol.Stage.EXPORT,
                    DiagnosticsProtocol.Result.OK, 0);
            return report;
        } catch (RuntimeException unavailable) {
            if (recordExport) DiagnosticRuntime.event(operation, DiagnosticsProtocol.Stage.EXPORT,
                    DiagnosticsProtocol.Result.FAILED, 0);
            throw new IOException("Unable to collect runtime diagnostics", unavailable);
        }
    }

    private static String localOnly(String localSnapshot) throws IOException {
        try {
            JSONObject report = new JSONObject();
            report.put("schemaVersion", DiagnosticsProtocol.SCHEMA_VERSION);
            report.put("generatedAtWallMillis", System.currentTimeMillis());
            report.put("generatedAtUptimeMillis", SystemClock.uptimeMillis());
            report.put("buildMarker", BuildIdentity.RUNTIME_MARKER);
            JSONArray processes = new JSONArray();
            processes.put(new JSONObject(localSnapshot));
            report.put("processes", processes);
            report.put("missingRoles", new JSONArray().put("SYSTEM_UI").put("SYSTEM_SERVER"));
            report.put("coverage", DiagnosticJson.coverage());
            return report.toString();
        } catch (JSONException invalid) {
            throw new IOException("Unable to build local diagnostic report", invalid);
        }
    }
}
