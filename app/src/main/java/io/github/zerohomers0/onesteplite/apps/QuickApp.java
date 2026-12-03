package io.github.zerohomers0.onesteplite;

import android.app.usage.UsageStats;
import android.app.usage.UsageStatsManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.LauncherApps;
import android.content.pm.LauncherActivityInfo;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.os.Process;
import android.os.UserHandle;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** A launcher entry used only by the HyperOS-style top shortcut rail. */
final class QuickApp {
    final String label;
    final ComponentName component;
    final Drawable icon;
    final UserHandle profile;
    final String desktopKey;

    private QuickApp(String label, ComponentName component, Drawable icon) {
        this(label,component,icon,null);
    }

    private QuickApp(String label,ComponentName component,Drawable icon,UserHandle profile) {
        this(label,component,icon,profile,null);
    }

    private QuickApp(String label,ComponentName component,Drawable icon,UserHandle profile,String desktopKey) {
        this.label = label;
        this.component = component;
        this.icon = icon;
        this.profile = profile;
        this.desktopKey = desktopKey;
    }

    static QuickApp shortcut(String label,ComponentName component,Drawable icon) {
        return new QuickApp(label,component,icon);
    }

    static String key(ComponentName component,UserHandle profile) {
        return (profile==null?"":profile.toString()+":")+component.flattenToString();
    }

    String key(){return isDesktopShortcut()?"contact-shortcut:"+desktopKey:key(component,profile);}

    QuickApp withIcon(Drawable replacement) {
        return new QuickApp(label,component,replacement,profile,desktopKey);
    }

    static List<QuickApp> load(Context ctx, int user) {
        QuickAppIconCache cache = null;
        try { cache = new QuickAppIconCache(ctx, user); }
        catch (RuntimeException unavailable) { /* Use PackageManager if storage is unavailable. */ }
        return refreshUsage(ctx,user,launcherEntries(ctx,cache));
    }

    static List<QuickApp> loadByUsage(Context ctx) {
        List<QuickApp> apps=sortByUsage(ctx,launcherEntries(ctx,null));
        appendDesktopShortcuts(ctx,apps);
        List<String> ranked=QuickAppOrder.decode(ShortcutSettingsClient.appOrder(ctx));
        return ranked.isEmpty()?apps:QuickAppOrder.arrange(apps,ranked,QuickApp::key);
    }

    static List<QuickApp> refreshUsage(Context context,int user,List<QuickApp> apps) {
        List<QuickApp> ranked=new ArrayList<>(apps);
        ranked.removeIf(QuickApp::isDesktopShortcut);
        sortByUsage(context,ranked);
        if(user==android.os.Process.myUid()/100000){
            List<String> keys=new ArrayList<>(ranked.size());
            for(QuickApp app:ranked)keys.add(app.key());
            ShortcutSettingsClient.publishAppOrder(context,QuickAppOrder.encode(keys));
            appendDesktopShortcuts(context,ranked);
        }
        return List.copyOf(ranked);
    }

    static void appendDesktopShortcuts(Context context,List<QuickApp> entries) {
        try {
            var contacts=new java.util.LinkedHashSet<>(QuickAppOrder.decode(
                    ShortcutSettingsClient.read(context,ShortcutSettingsClient.CONTACTS)).stream()
                    .limit(ShortcutSettingsClient.MAX_CONTACT_SHORTCUTS).toList());
            var selected=new java.util.LinkedHashSet<>(contacts);
            selected.addAll(QuickAppOrder.decode(ShortcutSettingsClient.read(context,ShortcutSettingsClient.MINI_PROGRAMS))
                    .stream().limit(ShortcutSettingsClient.MAX_CONTACT_SHORTCUTS).toList());
            if(selected.isEmpty())return;
            Map<String,DesktopContactShortcuts.Entry> byKey=new HashMap<>();
            if(selected.stream().anyMatch(key->DesktopContactShortcuts.publisher(key)!=null)){
                List<DesktopContactShortcuts.Entry> available=DesktopContactShortcuts.read(context,selected);
                if(available!=null)for(var entry:available)byKey.put(entry.key(),entry);
            }
            for(String key:selected) {
                ContactAddress address=ContactAddress.fromKey(key);
                if(address!=null){
                    entries.add(new QuickApp(address.label()+" · "+address.typeLabel(),new ComponentName(context.getPackageName(),""),
                            DesktopContactShortcuts.contactIcon(context,DesktopContactShortcuts.smsAvatar(context,key),address,address.label()),null,key));
                    continue;
                }
                var entry=byKey.get(key);
                if(entry==null)continue;
                String pkg=DesktopContactShortcuts.publisher(key);
                if(pkg==null)continue;
                Drawable icon=contacts.contains(key)?DesktopContactShortcuts.contactIcon(context,entry.icon(),null,entry.label())
                        :entry.icon()==null?DesktopContactShortcuts.publisherIcon(context,pkg)
                        :new android.graphics.drawable.BitmapDrawable(context.getResources(),entry.icon());
                entries.add(new QuickApp(entry.label(),new ComponentName(pkg,""),icon,null,key));
            }
        } catch(RuntimeException unavailable) { /* Ordinary apps stay available. */ }
    }

    boolean isDesktopShortcut(){return desktopKey!=null;}

    private static List<QuickApp> launcherEntries(Context ctx, QuickAppIconCache cache) {
        PackageManager pm = ctx.getPackageManager();
        Intent main = new Intent(Intent.ACTION_MAIN);
        main.addCategory(Intent.CATEGORY_LAUNCHER);
        List<ResolveInfo> infos = pm.queryIntentActivities(main, 0);
        List<QuickApp> list = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        String self = ctx.getPackageName();
        for (ResolveInfo ri : infos) {
            if (ri.activityInfo == null) continue;
            String pkg = ri.activityInfo.packageName;
            if (pkg == null || pkg.equals(self)) continue;
            ComponentName component = new ComponentName(pkg, ri.activityInfo.name);
            String key = component.flattenToShortString();
            if (!seen.add(key)) continue;
            CharSequence label = ri.loadLabel(pm);
            Drawable icon;
            try {
                int index = list.size();
                android.util.AtomicFile entry = cache == null || index >= QuickAppIconCache.LIMIT
                        ? null : cache.entry(component, ri.getIconResource(), index);
                icon = entry == null ? null : cache.read(entry);
                if (icon == null) {
                    icon = ri.loadIcon(pm);
                    if (entry != null) cache.write(entry, icon, index);
                }
            } catch (Throwable error) {
                icon = null;
            }
            list.add(new QuickApp(label == null ? pkg : label.toString(), component, icon));
        }
        appendProfileApps(ctx,list);
        return list;
    }

    private static void appendProfileApps(Context context,List<QuickApp> entries) {
        LauncherApps launcher=context.getSystemService(LauncherApps.class);
        if(launcher==null)return;
        List<UserHandle> profiles;
        try {profiles=launcher.getProfiles();}
        catch(RuntimeException unavailable){return;}
        Set<String> seen=new HashSet<>();
        for(UserHandle profile:profiles){
            if(Process.myUserHandle().equals(profile))continue;
            try {
                for(LauncherActivityInfo activity:launcher.getActivityList(null,profile)){
                    ComponentName component=activity.getComponentName();
                    if(context.getPackageName().equals(component.getPackageName()) || !seen.add(key(component,profile)))continue;
                    CharSequence label=activity.getLabel();
                    CharSequence name=label==null?component.getPackageName():label;
                    CharSequence badged=context.getPackageManager().getUserBadgedLabel(name,profile);
                    entries.add(new QuickApp(name.toString().contentEquals(badged)?name+"（其他资料）":badged.toString(),
                            component,activity.getBadgedIcon(0),profile));
                }
            } catch(RuntimeException unavailable){ /* A profile can become unavailable during enumeration. */ }
        }
    }

    void start(Context context,Intent intent) {
        if(isDesktopShortcut()) {
            ContactAddress address=ContactAddress.fromKey(desktopKey);
            if(address!=null)context.startActivity(address.compose());
            else if(!DesktopContactShortcuts.launch(context,desktopKey))throw new android.content.ActivityNotFoundException();
        } else if(profile==null)context.startActivity(intent);
        else context.getSystemService(LauncherApps.class).startMainActivity(component,profile,null,null);
    }

    private static List<QuickApp> sortByUsage(Context ctx,List<QuickApp> list) {
        Map<String, UsageStats> usage = Collections.emptyMap();
        try {
            UsageStatsManager stats = (UsageStatsManager) ctx.getSystemService(Context.USAGE_STATS_SERVICE);
            if (stats != null) {
                long now = System.currentTimeMillis();
                List<UsageStats> daily = stats.queryUsageStats(UsageStatsManager.INTERVAL_DAILY,
                        now - 7L * 86400000L, now);
                if (daily != null) {
                    Map<String, UsageStats> result = new HashMap<>();
                    for (UsageStats record : daily) {
                        if (record == null || record.getPackageName() == null) continue;
                        UsageStats previous = result.get(record.getPackageName());
                        if (previous == null) result.put(record.getPackageName(), new UsageStats(record));
                        else previous.add(record);
                    }
                    usage = result;
                }
            }
        } catch (RuntimeException ignored) { /* Keep the rail usable when usage access is denied. */ }
        final Map<String, UsageStats> recentUsage = usage;
        Collections.sort(list, (a, b) -> {
            UsageStats left = a.profile==null?recentUsage.get(a.component.getPackageName()):null;
            UsageStats right = b.profile==null?recentUsage.get(b.component.getPackageName()):null;
            return QuickAppUsageOrder.compare(
                    left == null ? 0L : left.getTotalTimeInForeground(),
                    left == null ? 0L : left.getLastTimeUsed(), a.label, a.component.flattenToString(),
                    right == null ? 0L : right.getTotalTimeInForeground(),
                    right == null ? 0L : right.getLastTimeUsed(), b.label, b.component.flattenToString());
        });
        return list;
    }
}
