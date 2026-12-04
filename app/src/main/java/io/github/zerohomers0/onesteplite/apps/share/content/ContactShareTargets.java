package io.github.zerohomers0.onesteplite;

import android.content.ClipDescription;
import android.content.Context;
import android.content.Intent;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;

/** Adds drag targets for the same contacts selected for the top bar. */
final class ContactShareTargets {
    private ContactShareTargets(){}

    static List<ShareTarget> wechatText(Context context,Iterable<ShareTarget> available) {
        var matched=new java.util.HashSet<String>();
        for(ShareTarget target:available) {
            if(!DesktopContactShortcuts.PACKAGE.equals(target.component.getPackageName()))continue;
            String id=ShareRoutes.shortcutId(target.component);
            if(id!=null)matched.add(DesktopContactShortcuts.key(id));
        }
        var missing=QuickAppOrder.decode(ShortcutSettingsClient.read(context,ShortcutSettingsClient.CONTACTS))
                .stream().filter(DesktopContactShortcuts::isWechatKey).filter(key->!matched.contains(key))
                .limit(SettingsProtocol.MAX_CONTACT_SHORTCUTS).toList();
        var keys=new java.util.LinkedHashSet<>(missing);
        keys.addAll(QuickAppOrder.decode(ShortcutSettingsClient.read(context,ShortcutSettingsClient.MINI_PROGRAMS))
                .stream().filter(DesktopContactShortcuts::isWechatKey).filter(key->!matched.contains(key))
                .limit(SettingsProtocol.MAX_CONTACT_SHORTCUTS).toList());
        if(keys.isEmpty())return List.of();
        var stored=DesktopContactShortcuts.read(context,List.copyOf(keys));
        if(stored==null)return List.of();
        var rows=new ArrayList<ShareTarget>();
        for(var entry:stored) {
            if(!missing.contains(entry.key()) && !entry.wechatContact())continue;
            String key=ShareTarget.wechatTextKey(entry.key());
            var component=new android.content.ComponentName(DesktopContactShortcuts.PACKAGE,key);
            rows.add(new ShareTarget(component,entry.label(),
                    DesktopContactShortcuts.contactIcon(context,entry.icon(),null,entry.label()),true,
                    "松手将文字交给微信",key));
        }
        return rows;
    }

    static List<ShareTarget> load(Context context,ClipDescription content,int count) {
        try {
            List<String> selected=QuickAppOrder.decode(ShortcutSettingsClient.read(context,ShortcutSettingsClient.CONTACTS))
                    .stream().limit(SettingsProtocol.MAX_CONTACT_SHORTCUTS).toList();
            if(selected.isEmpty())return List.of();
            var indexed=new LinkedHashMap<String,ShareTarget>();
            var published=selected.stream().anyMatch(DesktopContactShortcuts::isWechatKey)
                    ?ConversationShareCompat.load(context,content,count,false):List.<ShareTarget>of();
            for(ShareTarget target:published){
                String pkg=target.component.getPackageName();
                if(!DesktopContactShortcuts.PACKAGE.equals(pkg))continue;
                String id=ShareRoutes.shortcutId(target.component);
                if(id!=null && target.enabled)indexed.putIfAbsent(DesktopContactShortcuts.key(id),target);
            }
            var entries=new ArrayList<ShareTarget>();
            var icons=new LinkedHashMap<String,DesktopContactShortcuts.Entry>();
            if(selected.stream().anyMatch(indexed::containsKey)){
                var shortcuts=DesktopContactShortcuts.read(context,selected);
                if(shortcuts!=null)for(var entry:shortcuts)icons.put(entry.key(),entry);
            }
            for(String key:selected){
                ContactAddress address=ContactAddress.fromKey(key);
                if(address!=null){
                    ShareTarget target=sms(context,content,count,address);
                    if(target!=null)entries.add(target);
                    continue;
                }
                ShareTarget target=indexed.get(key);
                if(target==null)continue;
                var icon=icons.get(key);
                entries.add(new ShareTarget(target.component,target.label,
                        DesktopContactShortcuts.contactIcon(context,icon==null?null:icon.icon(),null,target.label),true));
            }
            return entries;
        }catch(RuntimeException unavailable){return List.of();}
    }

    private static ShareTarget sms(Context context,ClipDescription content,int count,ContactAddress address) {
        boolean image=content.hasMimeType("image/*");
        if(image?count!=1:!content.hasMimeType("text/plain"))return null;
        Intent preview=address.compose();
        if(image){
            String sms=android.provider.Telephony.Sms.getDefaultSmsPackage(context);
            if(sms==null)return null;
            preview=new Intent(Intent.ACTION_SEND).setPackage(sms).setType(ShareTargetCatalog.contentMime(content));
        }
        if(context.getPackageManager().queryIntentActivities(preview,0).isEmpty())return null;
        var target=ShareRoutes.conversation(ShareActions.component(ShareActions.SMS_CONTACT),address.address());
        return new ShareTarget(target,address.label()+" · 短信",DesktopContactShortcuts.contactIcon(context,DesktopContactShortcuts.smsAvatar(context,address.key()),address,address.label()),true);
    }
}
