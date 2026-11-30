package io.github.zerohomers0.onesteplite;

import io.github.libxposed.api.XposedModule;
import java.util.HashSet;
import java.util.Set;

public final class ModernEntry extends XposedModule {
    private final Set<String> installed = new HashSet<>();
    private HostEntry host;

    @Override
    public void onModuleLoaded(ModuleLoadedParam param) {
        ModernHooks.attach(this);
        host = new HostEntry();
    }

    @Override
    public synchronized void onSystemServerStarting(SystemServerStartingParam param) {
        host.installSystemServer(param.getClassLoader());
    }

    @Override
    public synchronized void onPackageReady(PackageReadyParam param) {
        String name = param.getPackageName();
        if (!"android".equals(name) && installed.add(name)) {
            host.installPackage(name, param.getClassLoader(), param.getApplicationInfo().uid);
        }
    }
}
