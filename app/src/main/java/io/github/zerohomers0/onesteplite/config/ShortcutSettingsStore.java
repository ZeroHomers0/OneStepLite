package io.github.zerohomers0.onesteplite;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Keeps app and share pin drafts separate; only explicit saves become authoritative. */
final class ShortcutSettingsStore {
    private static final String SHARE_HISTORY="share_history";
    private static final long HISTORY_WINDOW=7L*24*60*60*1000;
    private static final int MAX_EVENTS=512;
    private ShortcutSettingsStore(){}
    static Bundle call(Context context,String method,String kind,Bundle data) {
        if(!ShortcutSettingsClient.APPS.equals(kind) && !ShortcutSettingsClient.SHARE.equals(kind))
            throw new IllegalArgumentException("Unknown shortcut kind");
        SharedPreferences preferences=context.createDeviceProtectedStorageContext()
                .getSharedPreferences("workspace_shortcuts",Context.MODE_PRIVATE);
        Bundle result=new Bundle();result.putInt(WorkspaceContract.EXTRA_PROTOCOL_VERSION,ProtocolVersion.CURRENT);
        if(SettingsProtocol.READ_SHORTCUTS.equals(method)){
            result.putString(SettingsProtocol.EXTRA_PINS,preferences.getString(kind,null));
            if(ShortcutSettingsClient.SHARE.equals(kind) && data!=null && data.getBoolean(SettingsProtocol.EXTRA_SHARE_USAGE))
                result.putString(SettingsProtocol.EXTRA_SHARE_USAGE,rank(preferences,System.currentTimeMillis()));
            if(ShortcutSettingsClient.APPS.equals(kind) && data!=null && data.getBoolean(SettingsProtocol.EXTRA_APP_ORDER))
                result.putString(SettingsProtocol.EXTRA_APP_ORDER,preferences.getString(SettingsProtocol.EXTRA_APP_ORDER,null));
            return result;
        }
        if(SettingsProtocol.WRITE_APP_ORDER.equals(method)){
            String order=data==null?null:data.getString(SettingsProtocol.EXTRA_APP_ORDER);
            if(!ShortcutSettingsClient.APPS.equals(kind) || order==null || order.length()>131072)
                throw new IllegalArgumentException("Invalid app order");
            if(!order.equals(preferences.getString(SettingsProtocol.EXTRA_APP_ORDER,null)))
                preferences.edit().putString(SettingsProtocol.EXTRA_APP_ORDER,order).apply();
            return result;
        }
        if(!SettingsProtocol.WRITE_SHORTCUTS.equals(method))throw new UnsupportedOperationException("Unknown shortcut operation");
        String pins=data==null?null:data.getString(SettingsProtocol.EXTRA_PINS);
        if(!valid(pins))
            throw new IllegalArgumentException("Invalid shortcut selection");
        boolean saved=preferences.edit().putString(kind,pins).commit();result.putBoolean(SettingsProtocol.EXTRA_SAVED,saved);
        if(saved){context.getContentResolver().notifyChange(ShortcutSettingsClient.URI,null);
            context.getContentResolver().notifyChange(WorkspaceSettingsStore.URI,null);}
        return result;
    }

    private static boolean valid(String saved) {
        if(saved==null || saved.length()>65580)return false;
        String[] parts=saved.startsWith("order:")?saved.split("\n--\n",-1):new String[]{saved};
        if(saved.startsWith("order:") && (parts.length!=3
                || !List.of("order:MANUAL","order:AUTOMATIC","order:PINNED").contains(parts[0])))return false;
        for(String part:parts)if(part.length()>32768 || part.split("\n").length>256)return false;
        return true;
    }

    static synchronized void recordShare(Context context,String key) {
        if(key==null || key.isEmpty() || key.length()>768 || key.contains("\t") || key.contains("\n"))return;
        try {
            SharedPreferences preferences=context.createDeviceProtectedStorageContext()
                    .getSharedPreferences("workspace_shortcuts",Context.MODE_PRIVATE);
            long now=System.currentTimeMillis();
            List<Use> recent=recent(preferences,now);
            if(recent.size()>=MAX_EVENTS)recent.subList(0,recent.size()-MAX_EVENTS+1).clear();
            recent.add(new Use(now,key));
            StringBuilder saved=new StringBuilder();
            for(Use use:recent)saved.append(use.time()).append('\t').append(use.key()).append('\n');
            preferences.edit().putString(SHARE_HISTORY,saved.toString()).apply();
        } catch(RuntimeException unavailable) { /* Ranking must not interrupt delivery. */ }
    }

    private record Use(long time,String key) {}
    private record Rank(int count,long last) {}

    private static List<Use> recent(SharedPreferences preferences,long now) {
        List<Use> result=new ArrayList<>();
        for(String line:preferences.getString(SHARE_HISTORY,"").split("\n")){
            int tab=line.indexOf('\t');
            if(tab<1 || tab==line.length()-1)continue;
            try {
                long time=Long.parseLong(line.substring(0,tab));
                if(time>=now-HISTORY_WINDOW && time<=now)result.add(new Use(time,line.substring(tab+1)));
            } catch(NumberFormatException ignored) { /* Skip malformed history rows. */ }
        }
        return result;
    }

    private static String rank(SharedPreferences preferences,long now) {
        Map<String,Rank> usage=new HashMap<>();
        for(Use use:recent(preferences,now)){
            usage.merge(use.key(),new Rank(1,use.time()),
                    (left,right)->new Rank(left.count()+1,Math.max(left.last(),right.last())));
        }
        List<String> keys=new ArrayList<>(usage.keySet());
        keys.sort(Comparator.<String>comparingInt(key->usage.get(key).count()).reversed()
                .thenComparing(Comparator.<String>comparingLong(key->usage.get(key).last()).reversed())
                .thenComparing(Comparator.naturalOrder()));
        return String.join("\n",keys);
    }
}
