package io.github.zerohomers0.onesteplite;

import android.content.Context;
import java.util.List;

/** Shared module-owned pins with a read fallback for existing per-user secure settings. */
final class QuickAppPins {
    private static final String KEY = ShortcutSettingsClient.LEGACY_APPS;
    private QuickAppPins() {}

    static int user() { return CurrentUser.id(); }

    static List<String> read(Context context, int user) {
        QuickAppOrder.Configuration order = configuration(context, user);
        return order.mode() == QuickAppOrder.Mode.MANUAL ? order.manual() : order.pinned();
    }

    private static QuickAppOrder.Configuration configuration(Context context, int user) {
        if (user < 0 || user!=user()) throw new IllegalStateException("current user unavailable");
        try {
            String pins=ShortcutSettingsClient.readForUser(context,ShortcutSettingsClient.APPS,user);
            if(pins!=null)return QuickAppOrder.Configuration.read(pins,null,true);
        } catch(RuntimeException unavailable) { /* Keep legacy pins until the provider is available. */ }
        return QuickAppOrder.Configuration.read(null,SecureSettingsCompat.legacyStringForUser(context,KEY,user),true);
    }

    static List<QuickApp> arrange(Context context, List<QuickApp> apps) {
        try {
            int current=user();
            List<QuickApp> showing=visible(apps,configuration(context,current));
            try {
                String order=ShortcutSettingsClient.readForUser(context,ShortcutSettingsClient.RAIL_ORDER,current);
                return QuickAppOrder.arrange(showing,QuickAppOrder.decode(order),QuickApp::key);
            } catch(RuntimeException unavailable){return showing;}
        } catch (Throwable unavailable) { return visible(apps,QuickAppOrder.Configuration.read(null,null,true)); }
    }

    static List<QuickApp> visible(List<QuickApp> apps,QuickAppOrder.Configuration order) {
        java.util.List<QuickApp> regular=new java.util.ArrayList<>(), shortcuts=new java.util.ArrayList<>();
        for(QuickApp app:apps)(app.isDesktopShortcut()?shortcuts:regular).add(app);
        java.util.List<QuickApp> showing=new java.util.ArrayList<>(QuickAppOrder.visibleLimit(order.apply(regular,QuickApp::key)));
        showing.addAll(shortcuts);
        return showing;
    }
}
