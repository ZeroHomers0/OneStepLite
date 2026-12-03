package io.github.zerohomers0.onesteplite;

public final class InputMagnificationPolicyTest {
    private static int checks;

    private static void expect(boolean expected, int type, int flags) {
        checks++;
        boolean actual = InputMagnificationPolicy.shouldForceMagnification(type, flags);
        if (actual != expected) {
            throw new AssertionError("type=" + type + " flags=" + flags
                    + " expected=" + expected + " actual=" + actual);
        }
    }

    public static void main(String[] args) {
        expect(true, 2011, 0);
        expect(true, 2012, 0);
        expect(true, 2019, 0);
        expect(true, 1, 0x08000000);
        expect(false, 1, 0);
        expect(false, 2024, 0);
        expect(false, 2024, 0x08000000);
        expect(false, 2027, 0x08000000);
        expect(false, 2039, 0x08000000);
        check(InputMagnificationPolicy.shouldForceMagnification(2017, 554696704,
                "com.android.systemui", "FlaresView"), "entire native permission window admitted");
        check(!InputMagnificationPolicy.shouldForceMagnification(2017, 554696704,
                "other.app", "FlaresView"), "same title in another package excluded");
        check(!InputMagnificationPolicy.shouldForceMagnification(2017, 554696704,
                "com.android.systemui", "OtherWindow"), "other status panels retain native policy");
        check(!InputMagnificationPolicy.shouldForceMagnification(2024, 554696704,
                "com.android.systemui", "FlaresView"), "excluded magnification overlay retained");
        check(!InputMagnificationPolicy.shouldForceMagnification(2017, 0,
                null, null), "missing identity is not admitted");
        for (int flags : new int[]{0, 0x08000000}) {
            check(InputMagnificationPolicy.shouldForceMagnification(2027, flags,
                    "com.android.systemui", "MiuiBubbles"), "pin window admitted with native input");
            check(!InputMagnificationPolicy.shouldForceMagnification(2027, flags,
                    "another.app", "MiuiBubbles"), "foreign pin title excluded");
            for (CharSequence title : new CharSequence[]{null, "MiuiBubbles-copy", "miui-gesture"})
                check(!InputMagnificationPolicy.shouldForceMagnification(2027, flags,
                        "com.android.systemui", title), "other gesture windows untouched");
        }
        check(!InputMagnificationPolicy.shouldForceMagnification(2024, 0,
                "com.android.systemui", "MiuiBubbles"), "wrong pin type untouched");
        for (String title : new String[]{"gxzw_icon", "gxzw_touch"})
            check(InputMagnificationPolicy.shouldExcludeFromMagnification(2018,
                    "com.android.systemui", title), "physical FOD window excluded");
        check(InputMagnificationPolicy.shouldExcludeFromMagnification(2021,
                "com.android.systemui", "hbm_overlay"), "full-screen HBM layer excluded");
        check(!InputMagnificationPolicy.shouldForceMagnification(2018, 0x08000000,
                "com.android.systemui", "gxzw_touch"), "FOD exclusion precedes force rules");
        check(!InputMagnificationPolicy.shouldExcludeFromMagnification(2018,
                "other.app", "gxzw_touch"), "same title in another package unchanged");
        check(!InputMagnificationPolicy.shouldExcludeFromMagnification(2019,
                "com.android.systemui", "gxzw_touch"), "other window type unchanged");
        check(!InputMagnificationPolicy.shouldExcludeFromMagnification(2018,
                "com.android.systemui", "gxzw_touch-copy"), "similar title unchanged");
        check(InputMagnificationPolicy.shouldExcludeFromMagnification(2015,
                "com.android.systemui", "gxzw_anim"), "native FOD animation stays physical");
        check(!InputMagnificationPolicy.shouldForceMagnification(2015, 0x08000000,
                "com.android.systemui", "gxzw_anim"), "animation exclusion precedes force");
        check(!InputMagnificationPolicy.shouldExcludeFromMagnification(2015,
                "other.app", "gxzw_anim"), "foreign animation title unchanged");
        check(!InputMagnificationPolicy.shouldExcludeFromMagnification(2018,
                "com.android.systemui", "gxzw_anim"), "wrong animation type unchanged");
        check(!InputMagnificationPolicy.shouldExcludeFromMagnification(2015,
                "com.android.systemui", "gxzw_anim-copy"), "similar animation title unchanged");
        check(InputMagnificationPolicy.shouldExcludeFromMagnification(2009,
                "com.android.systemui", "OneStepLiteNativeBiometricPrompt"),
                "tagged native biometric container stays physical");
        check(!InputMagnificationPolicy.shouldExcludeFromMagnification(2009,
                "com.android.systemui", "com.android.systemui"),
                "generic keyguard dialogs are not broadly excluded");
        check(!InputMagnificationPolicy.shouldExcludeFromMagnification(2009,
                "other.app", "OneStepLiteNativeBiometricPrompt"), "foreign tagged dialog unchanged");
        check(!InputMagnificationPolicy.shouldExcludeFromMagnification(2017,
                "com.android.systemui", "OneStepLiteNativeBiometricPrompt"), "wrong dialog type unchanged");
        check(InputMagnificationPolicy.shouldForceMagnification(2026,0,
                "com.miui.securitycenter","DockAssistantView"),"native sidebar animation inherits main magnification");
        for(String pkg:new String[]{null,"another.app"})
            check(!InputMagnificationPolicy.shouldForceMagnification(2026,0,pkg,"DockAssistantView"),"foreign sidebar title stays native");
        for(String title:new String[]{null,"DockAssistantView-copy","other"})
            check(!InputMagnificationPolicy.shouldForceMagnification(2026,0,"com.miui.securitycenter",title),"only the exact sidebar handle is admitted");
        check(!InputMagnificationPolicy.shouldForceMagnification(2038,0,
                "com.miui.securitycenter","DockAssistantView"),"other security overlays keep native magnification");
        check(InputMagnificationPolicy.workspaceSystemBar(WindowTypes.STATUS_BAR,Packages.SYSTEM_UI,"StatusBar")
                && InputMagnificationPolicy.workspaceSystemBar(WindowTypes.NOTIFICATION_SHADE,Packages.SYSTEM_UI,"NotificationShade")
                && InputMagnificationPolicy.workspaceSystemBar(2009,Packages.SYSTEM_UI,"DynamicIslandWindow")
                && !InputMagnificationPolicy.workspaceSystemBar(2009,"other.app","DynamicIslandWindow")
                && InputMagnificationPolicy.workspaceSystemBar(WindowTypes.SYSTEM_UI_PANEL,Packages.SYSTEM_UI,"ControlCenterWindow")
                && !InputMagnificationPolicy.workspaceSystemBar(WindowTypes.SYSTEM_UI_DIALOG,Packages.SYSTEM_UI,"OneStepLiteContentPanel")
                && !InputMagnificationPolicy.workspaceSystemBar(WindowTypes.STATUS_BAR,"other.app","StatusBar"),
                "system bars share one mode without including module panels or other apps");
        check(InputMagnificationPolicy.hyperOs4Island("OS4.0.1.0",2009,"miui.systemui.plugin","DynamicIslandWindow")
                && !InputMagnificationPolicy.hyperOs4Island("OS3.0.1.0",2009,"miui.systemui.plugin","DynamicIslandWindow")
                && !InputMagnificationPolicy.hyperOs4Island("OS4.0.1.0",2017,"miui.systemui.plugin","DynamicIslandWindow")
                && !InputMagnificationPolicy.hyperOs4Island("OS4.0.1.0",2009,"miui.systemui.plugin","OtherWindow"),
                "only the HyperOS 4 plug-in island is eligible for the new full-width override");
        check(InputMagnificationPolicy.physicalPanelSampling("OS4.0.1.0",true,2040,
                    Packages.SYSTEM_UI,"NotificationShade")
                && InputMagnificationPolicy.physicalPanelSampling("OS4.0.1.0",true,2020,
                    "miui.systemui.plugin","ControlCenterWindow")
                && !InputMagnificationPolicy.physicalPanelSampling("OS3.0.1.0",true,2040,
                    Packages.SYSTEM_UI,"NotificationShade")
                && InputMagnificationPolicy.physicalPanelSampling("OS4.0.1.0",false,2040,
                    Packages.SYSTEM_UI,"NotificationShade")
                && !InputMagnificationPolicy.physicalPanelSampling("OS4.0.1.0",false,2020,
                    "miui.systemui.plugin","ControlCenterWindow")
                && !InputMagnificationPolicy.physicalPanelSampling("OS4.0.1.0",true,2040,
                    "other.app","NotificationShade"),
                "HyperOS 4 shade supports either mode; control center keeps its full-width gate");
        check(InputMagnificationPolicy.temporaryStatusBarParent("ab12 StatusBar#301","TempStatusBarLeash#302")
                && !InputMagnificationPolicy.temporaryStatusBarParent("NotificationShade#301","TempStatusBarLeash#302")
                && !InputMagnificationPolicy.temporaryStatusBarParent("StatusBar#301","Task#302")
                && InputMagnificationPolicy.fakeSwitchStatusBar("Miui Fake StatusBar#303")
                && !InputMagnificationPolicy.fakeSwitchStatusBar("Miui Fake StatusBar Overlay"),
                "only the native switch status bar and its exact fake are matched");
        System.out.println("InputMagnificationPolicy: " + checks + " checks passed");
    }

    private static void check(boolean value, String message) {
        checks++; if (!value) throw new AssertionError(message);
    }
}
