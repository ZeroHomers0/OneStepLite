package io.github.zerohomers0.onesteplite;

import de.robv.android.xposed.IXposedHookLoadPackage;
import de.robv.android.xposed.callbacks.XC_LoadPackage;

/** Translates legacy package callbacks into host initialization. */
public final class LegacyEntry implements IXposedHookLoadPackage {
    private final HostEntry host = new HostEntry();

    @Override
    public void handleLoadPackage(XC_LoadPackage.LoadPackageParam param) {
        if ("android".equals(param.packageName)) {
            host.installSystemServer(param.classLoader);
        } else {
            host.installPackage(param.packageName, param.classLoader,
                    param.appInfo == null ? -1 : param.appInfo.uid);
        }
    }
}
