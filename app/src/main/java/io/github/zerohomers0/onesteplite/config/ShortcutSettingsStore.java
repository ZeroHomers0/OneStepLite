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
    private static long contactImportDeadline;
    private static String contactImportKey,contactImportToken,contactImportKind;
    private ShortcutSettingsStore(){}
    static synchronized Bundle call(Context context,String method,String kind,Bundle data) {
        if(!ShortcutSettingsClient.APPS.equals(kind) && !ShortcutSettingsClient.SHARE.equals(kind)
                && !SettingsProtocol.KEY_KIND_CONTACT_SHORTCUTS.equals(kind) && !SettingsProtocol.KEY_KIND_MINI_PROGRAMS.equals(kind)
                && !ShortcutSettingsClient.RAIL_ORDER.equals(kind))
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
        if(SettingsProtocol.READ_CONTACT_AVATAR.equals(method)){
            String key=data==null?null:data.getString(SettingsProtocol.EXTRA_PINS);
            if(key!=null && key.startsWith("sms:") && key.length()<1600)
                result.putString(SettingsProtocol.EXTRA_AVATAR,preferences.getString("avatar:"+smsIdentity(key),null));
            return result;
        }
        if(SettingsProtocol.ADD_SMS_CONTACT.equals(method)){
            return addSms(preferences,context,kind,data);
        }
        if(SettingsProtocol.REMOVE_CONTACT_SHORTCUT.equals(method)){
            String key=data==null?null:data.getString(SettingsProtocol.EXTRA_PINS);
            if(!shortcutKind(kind) || key==null || key.isEmpty() || key.length()>1600 || key.contains("\n"))
                throw new IllegalArgumentException("Invalid shortcut removal");
            var entries=new java.util.LinkedHashSet<>(List.of(preferences.getString(kind,"").split("\n")));
            entries.remove("");entries.remove(key);
            var editor=preferences.edit().putString(kind,String.join("\n",entries));
            if(key.startsWith("sms:"))editor.remove("avatar:"+smsIdentity(key));
            return saveContact(editor,context);
        }
        if(!SettingsProtocol.WRITE_SHORTCUTS.equals(method))throw new UnsupportedOperationException("Unknown shortcut operation");
        String pins=data==null?null:data.getString(SettingsProtocol.EXTRA_PINS);
        if(!(ShortcutSettingsClient.RAIL_ORDER.equals(kind)?validRailOrder(pins):valid(pins)))
            throw new IllegalArgumentException("Invalid shortcut selection");
        int maximum=shortcutKind(kind)?SettingsProtocol.MAX_CONTACT_SHORTCUTS:QuickAppOrder.MAX_VISIBLE;
        if(!ShortcutSettingsClient.RAIL_ORDER.equals(kind) && !withinLimit(pins,maximum))return limited();
        boolean saved=preferences.edit().putString(kind,pins).commit();result.putBoolean(SettingsProtocol.EXTRA_SAVED,saved);
        if(saved){context.getContentResolver().notifyChange(ShortcutSettingsClient.URI,null);
            context.getContentResolver().notifyChange(WorkspaceSettingsStore.URI,null);}
        return result;
    }

    static synchronized Bundle armContactImport(Context context,String kind) {
        if(kind==null)kind=ShortcutSettingsClient.CONTACTS;
        if(!shortcutKind(kind))return null;
        String saved=call(context,SettingsProtocol.READ_SHORTCUTS,kind,null).getString(SettingsProtocol.EXTRA_PINS);
        if(saved!=null && !withinLimit(saved,SettingsProtocol.MAX_CONTACT_SHORTCUTS-1)){
            contactImportDeadline=0;contactImportKey=null;contactImportToken=null;contactImportKind=null;
            return limited();
        }
        contactImportKind=kind;
        contactImportDeadline=android.os.SystemClock.elapsedRealtime()+SettingsProtocol.CONTACT_IMPORT_TIMEOUT_MS;
        contactImportKey=null;contactImportToken=null;
        return new Bundle();
    }

    static synchronized Bundle claimContactImport(String key) {
        if(android.os.SystemClock.elapsedRealtime()>=contactImportDeadline || contactImportToken!=null
                || key==null || !key.matches("[A-Za-z0-9_=-]{1,1600}"))return null;
        contactImportKey=key;contactImportToken=java.util.UUID.randomUUID().toString();
        Bundle reply=new Bundle();reply.putString("token",contactImportToken);
        return reply;
    }

    static synchronized Bundle finishContactImport(Context context,String token) {
        if(token==null || !token.equals(contactImportToken) || android.os.SystemClock.elapsedRealtime()>=contactImportDeadline)
            return null;
        String key=contactImportKey;
        contactImportKey=null;contactImportToken=null;contactImportDeadline=0;
        String kind=contactImportKind;contactImportKind=null;
        if(!DesktopContactShortcuts.retain(context,key)){
            Bundle failure=new Bundle();
            failure.putBoolean("retained",false);
            return failure;
        }
        String saved=call(context,SettingsProtocol.READ_SHORTCUTS,kind,null).getString(SettingsProtocol.EXTRA_PINS);
        var entries=new java.util.LinkedHashSet<String>();
        if(saved!=null && !saved.isEmpty())entries.addAll(List.of(saved.split("\n")));
        entries.add(key);
        Bundle data=new Bundle();data.putString(SettingsProtocol.EXTRA_PINS,String.join("\n",entries));
        Bundle result=call(context,SettingsProtocol.WRITE_SHORTCUTS,kind,data);
        result.putBoolean("retained",true);
        if(result.getBoolean(SettingsProtocol.EXTRA_SAVED))result.putString(SettingsProtocol.EXTRA_IMPORTED_SHORTCUT,key);
        return result;
    }

    private static Bundle addSms(SharedPreferences prefs,Context context,String kind,Bundle data) {
        String key=data==null?null:data.getString(SettingsProtocol.EXTRA_PINS);
        String avatar=data==null?null:data.getString(SettingsProtocol.EXTRA_AVATAR);
        if(key==null || !key.matches("sms:[A-Za-z0-9_=-]+:[A-Za-z0-9_=-]+") || key.length()>1600
                || avatar!=null && avatar.length()>65_536)throw new IllegalArgumentException("Invalid SMS contact");
        var entries=new java.util.LinkedHashSet<>(List.of(prefs.getString(kind,"").split("\n")));
        String identity=smsIdentity(key);
        entries.removeIf(item->item.isEmpty() || identity.equals(smsIdentity(item)));
        entries.add(key);
        String encoded=String.join("\n",entries);
        if(!valid(encoded))throw new IllegalArgumentException("Invalid shortcut selection");
        if(!withinLimit(encoded,SettingsProtocol.MAX_CONTACT_SHORTCUTS))return limited();
        var editor=prefs.edit().putString(kind,encoded);
        if(avatar!=null)editor.putString("avatar:"+identity,avatar);
        return saveContact(editor,context);
    }

    private static String smsIdentity(String key) {
        return key.startsWith("sms:") && key.indexOf(':',4)>4?key.substring(0,key.indexOf(':',4)):"";
    }

    private static Bundle saveContact(SharedPreferences.Editor editor,Context context) {
        boolean saved=editor.commit();
        Bundle result=new Bundle();result.putBoolean(SettingsProtocol.EXTRA_SAVED,saved);
        if(saved){
            context.getContentResolver().notifyChange(ShortcutSettingsClient.URI,null);
            context.getContentResolver().notifyChange(WorkspaceSettingsStore.URI,null);
        }
        return result;
    }

    private static boolean shortcutKind(String kind) {
        return SettingsProtocol.KEY_KIND_CONTACT_SHORTCUTS.equals(kind)
                || SettingsProtocol.KEY_KIND_MINI_PROGRAMS.equals(kind);
    }

    private static boolean withinLimit(String saved,int count) {
        if(saved.startsWith("order:")) {
            String[] sections=saved.split("\n--\n",-1);
            if(sections.length!=3)return false;
            return withinLimit(sections[1],count) && withinLimit(sections[2],count);
        }
        return java.util.Arrays.stream(saved.split("\n")).filter(key->!key.isBlank()).distinct().count()<=count;
    }

    private static Bundle limited() {
        Bundle result=new Bundle();result.putBoolean(SettingsProtocol.EXTRA_LIMIT_REACHED,true);return result;
    }

    private static boolean validRailOrder(String saved) {
        return saved!=null && saved.length()<=131072 && saved.split("\n").length<=1024;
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
