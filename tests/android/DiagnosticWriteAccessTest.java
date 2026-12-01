package io.github.zerohomers0.onesteplite;

import android.os.Process;

/** Locks diagnostic provider role checks for shared system UIDs used by HyperOS. */
public final class DiagnosticWriteAccessTest {
    private static int checks;

    private static void check(boolean value, String name) {
        if (!value) throw new AssertionError(name);
        checks++;
    }

    public static void main(String[] args) {
        int moduleUid = 10050;
        int systemUid = Process.SYSTEM_UID;
        int systemUiUid = 10002;
        check(DiagnosticReportStore.callerRoleAllowed(moduleUid, moduleUid, systemUid,
                        false, DiagnosticsProtocol.Role.MODULE),
                "module may write its own snapshot");
        check(!DiagnosticReportStore.callerRoleAllowed(moduleUid, moduleUid, systemUid,
                        true, DiagnosticsProtocol.Role.SYSTEM_UI),
                "module may not impersonate SystemUI");
        check(DiagnosticReportStore.callerRoleAllowed(systemUid, moduleUid, systemUid,
                        true, DiagnosticsProtocol.Role.SYSTEM_UI),
                "shared system UID may write SystemUI snapshot when package identity matches");
        check(DiagnosticReportStore.callerRoleAllowed(systemUid, moduleUid, systemUid,
                        true, DiagnosticsProtocol.Role.SYSTEM_SERVER),
                "shared system UID may still write system_server snapshot");
        check(!DiagnosticReportStore.callerRoleAllowed(systemUid, moduleUid, systemUid,
                        false, DiagnosticsProtocol.Role.SYSTEM_UI),
                "system UID without SystemUI package may not write SystemUI snapshot");
        check(DiagnosticReportStore.callerRoleAllowed(systemUiUid, moduleUid, systemUid,
                        true, DiagnosticsProtocol.Role.SYSTEM_UI),
                "ordinary SystemUI package UID may write SystemUI snapshot");
        check(!DiagnosticReportStore.callerRoleAllowed(10123, moduleUid, systemUid,
                        false, DiagnosticsProtocol.Role.SYSTEM_UI),
                "unrelated package UID may not write diagnostics");
        check(!DiagnosticReportStore.callerRoleAllowed(systemUid, 1010050, systemUid,
                        true, DiagnosticsProtocol.Role.SYSTEM_UI),
                "callers from another Android user are rejected");
        System.out.println("DiagnosticWriteAccess checks=" + checks + " passed");
    }
}