package io.github.zerohomers0.onesteplite;

/** Locks diagnostic wire names and empty-state classification. */
public final class DiagnosticsProtocolTest {
    private static int checks;
    private static void check(boolean value, String name) {
        if (!value) throw new AssertionError(name);
        checks++;
    }

    public static void main(String[] args) {
        check(DiagnosticsProtocol.SCHEMA_VERSION == 4, "diagnostic schema includes event identity v4");
        check(DiagnosticsProtocol.MAX_EVENTS == 192, "event ring capacity stays bounded");
        check("append_diagnostics".equals(DiagnosticsProtocol.CALL_APPEND),
                "append call remains wire compatible");
        check("run_diagnostics".equals(DiagnosticsProtocol.CALL_REPORT),
                "report call remains wire compatible");
        check("protocolVersion".equals(DiagnosticsProtocol.EXTRA_PROTOCOL_VERSION),
                "diagnostic protocol version uses the shared key");
        check(DiagnosticsProtocol.Role.SYSTEM_UI.name().equals("SYSTEM_UI"),
                "SystemUI role is stable");
        check(DiagnosticsProtocol.Role.SYSTEM_SERVER.name().equals("SYSTEM_SERVER"),
                "system_server role is stable");
        check(DiagnosticsProtocol.Component.SURFACE.name().equals("SURFACE"),
                "surface component is stable");
        check(DiagnosticsProtocol.Site.SIDE_REASSERT.name().equals("SIDE_REASSERT"),
                "side reassert site is stable");
        check(DiagnosticsProtocol.Stage.TASK_SWAP.name().equals("TASK_SWAP"),
                "task swap stage is stable");
        check(DiagnosticsProtocol.Stage.INPUT.name().equals("INPUT"),
                "input stage is stable");
        check(DiagnosticsProtocol.Stage.SCREENSHOT_CROP_TOKEN.name().equals("SCREENSHOT_CROP_TOKEN"),
                "crop window token stage is stable");
        check(DiagnosticsProtocol.Result.TIMEOUT.name().equals("TIMEOUT"),
                "timeout result is stable");
        check(DiagnosticsProtocol.Code.SWAP_ROLE_UNCONFIRMED.name()
                        .equals("SWAP_ROLE_UNCONFIRMED"), "swap failure code is stable");
        check(DiagnosticsProtocol.Code.UNLOCK_GEOMETRY_TUPLE_CHANGED.name()
                        .equals("UNLOCK_GEOMETRY_TUPLE_CHANGED"), "unlock geometry code is stable");
        check(DiagnosticsProtocol.Code.WALLPAPER_RESOURCE_FAILED.name()
                        .equals("WALLPAPER_RESOURCE_FAILED"), "wallpaper failure code is stable");
        check(DiagnosticsProtocol.Code.OVERLAY_RESOURCE_FAILED.name()
                        .equals("OVERLAY_RESOURCE_FAILED"), "overlay failure code is stable");
        System.out.println("DiagnosticsProtocol checks=" + checks + " passed");
    }
}
