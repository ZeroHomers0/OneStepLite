package io.github.zerohomers0.onesteplite;

import android.content.Context;
import android.os.Bundle;
import android.os.Process;
import android.os.SystemClock;
import android.util.AtomicFile;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/** Provider-owned bounded store for abnormal summaries, merged with the module-local snapshot on export. */
final class DiagnosticReportStore {
    private static final String FILE_NAME = "run-diagnostics.json";
    private static final long RETENTION_MS = 24L * 60L * 60L * 1000L;
    private static final int MAX_FILE_BYTES = 512 * 1024;
    private static final Object LOCK = new Object();

    private DiagnosticReportStore() {}

    static boolean append(Context context, Bundle request, int callerUid) {
        if (context == null || request == null) return false;
        int protocol = request.getInt(DiagnosticsProtocol.EXTRA_PROTOCOL_VERSION, -1);
        if (!ProtocolVersion.compatible(protocol)) return false;
        try {
            JSONObject sanitized = DiagnosticJson.sanitize(
                    request.getString(DiagnosticsProtocol.EXTRA_SNAPSHOT));
            if (sanitized == null || !callerMayWrite(callerUid, context,
                    DiagnosticsProtocol.Role.valueOf(sanitized.getString("role")))) return false;
            synchronized (LOCK) {
                JSONObject root = read(context);
                JSONObject processes = root.optJSONObject("processes");
                if (processes == null) {
                    processes = new JSONObject();
                    root.put("processes", processes);
                }
                JSONObject entry = new JSONObject();
                entry.put("receivedAtWallMillis", System.currentTimeMillis());
                entry.put("snapshot", sanitized);
                processes.put(sanitized.getString("role"), entry);
                root.put("schemaVersion", DiagnosticsProtocol.SCHEMA_VERSION);
                write(context, root);
                return true;
            }
        } catch (JSONException | RuntimeException unavailable) {
            android.util.Log.w(Tags.PROBE, "runtime diagnostics snapshot rejected: "
                    + unavailable.getClass().getSimpleName());
            return false;
        }
    }

    static String report(Context context, String localSnapshot) {
        try {
            JSONObject local = DiagnosticJson.sanitize(localSnapshot);
            JSONObject stored = context == null ? new JSONObject() : load(context);
            JSONArray processes = new JSONArray();
            List<String> missing = new ArrayList<>();
            for (DiagnosticsProtocol.Role role : DiagnosticsProtocol.Role.values()) {
                JSONObject snapshot = local != null && local.getString("role").equals(role.name())
                        ? local : stored.optJSONObject(role.name());
                if (snapshot == null) {
                    if (role == DiagnosticsProtocol.Role.MODULE
                            || role == DiagnosticsProtocol.Role.SYSTEM_UI
                            || role == DiagnosticsProtocol.Role.SYSTEM_SERVER) missing.add(role.name());
                } else {
                    processes.put(snapshot);
                }
            }
            JSONObject report = new JSONObject();
            report.put("schemaVersion", DiagnosticsProtocol.SCHEMA_VERSION);
            report.put("generatedAtWallMillis", System.currentTimeMillis());
            report.put("generatedAtUptimeMillis", SystemClock.uptimeMillis());
            report.put("buildMarker", BuildIdentity.RUNTIME_MARKER);
            report.put("processes", processes);
            report.put("missingRoles", new JSONArray(missing));
            report.put("coverage", DiagnosticJson.coverage());
            return report.toString();
        } catch (JSONException invalid) {
            return "{\"schemaVersion\":" + DiagnosticsProtocol.SCHEMA_VERSION
                    + ",\"processes\":[],\"missingRoles\":[\"ALL\"]}";
        }
    }

    private static JSONObject load(Context context) throws JSONException {
        JSONObject root = read(context);
        JSONObject source = root.optJSONObject("processes");
        JSONObject valid = new JSONObject();
        if (source == null) return valid;
        long cutoff = System.currentTimeMillis() - RETENTION_MS;
        for (DiagnosticsProtocol.Role role : DiagnosticsProtocol.Role.values()) {
            JSONObject entry = source.optJSONObject(role.name());
            if (entry == null || entry.optLong("receivedAtWallMillis", 0L) < cutoff) continue;
            try {
                JSONObject snapshot = DiagnosticJson.sanitize(entry.optString("snapshot", ""));
                if (snapshot != null && role.name().equals(snapshot.getString("role"))) {
                    valid.put(role.name(), snapshot);
                }
            } catch (JSONException ignored) {
                // A malformed process snapshot is omitted without discarding other sources.
            }
        }
        return valid;
    }

    private static JSONObject read(Context context) throws JSONException {
        AtomicFile file = file(context);
        if (!file.getBaseFile().isFile()) return new JSONObject();
        try (FileInputStream input = file.openRead()) {
            if (input.getChannel().size() > MAX_FILE_BYTES) return new JSONObject();
            byte[] bytes = input.readNBytes(MAX_FILE_BYTES + 1);
            if (bytes.length > MAX_FILE_BYTES) return new JSONObject();
            return new JSONObject(new String(bytes, StandardCharsets.UTF_8));
        } catch (java.io.IOException | JSONException unavailable) {
            return new JSONObject();
        }
    }

    private static void write(Context context, JSONObject root) throws JSONException {
        byte[] bytes = root.toString().getBytes(StandardCharsets.UTF_8);
        if (bytes.length > MAX_FILE_BYTES) throw new JSONException("Diagnostic store is full");
        AtomicFile file = file(context);
        FileOutputStream output = null;
        try {
            output = file.startWrite();
            output.write(bytes);
            file.finishWrite(output);
        } catch (java.io.IOException failure) {
            if (output != null) file.failWrite(output);
            throw new JSONException(failure);
        }
    }

    private static AtomicFile file(Context context) {
        return new AtomicFile(new File(context.getFilesDir(), FILE_NAME));
    }

    private static boolean callerMayWrite(int uid, Context context, DiagnosticsProtocol.Role role) {
        if (uid / 100000 != Process.myUid() / 100000) return false;
        if (uid == Process.myUid()) return role == DiagnosticsProtocol.Role.MODULE;
        boolean systemUiPackage = false;
        String[] packages = context.getPackageManager().getPackagesForUid(uid);
        if (packages != null) for (String name : packages) {
            if (Packages.SYSTEM_UI.equals(name)) {
                systemUiPackage = true;
                break;
            }
        }
        return callerRoleAllowed(uid, Process.myUid(), Process.SYSTEM_UID,
                systemUiPackage, role);
    }

    static boolean callerRoleAllowed(int uid, int moduleUid, int systemUid,
            boolean systemUiPackage, DiagnosticsProtocol.Role role) {
        if (uid / 100000 != moduleUid / 100000) return false;
        if (uid == moduleUid) return role == DiagnosticsProtocol.Role.MODULE;
        // HyperOS may run SystemUI under the shared system UID instead of its own package UID.
        if (uid == systemUid) {
            return role == DiagnosticsProtocol.Role.SYSTEM_SERVER
                    || (systemUiPackage && role == DiagnosticsProtocol.Role.SYSTEM_UI);
        }
        return systemUiPackage && role == DiagnosticsProtocol.Role.SYSTEM_UI;
    }
}
