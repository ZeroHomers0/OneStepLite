package io.github.zerohomers0.onesteplite;

import android.content.Context;
import android.net.Uri;
import android.os.Bundle;

/** Module-owned shortcut preferences with read access for SystemUI. */
final class ShortcutSettingsClient {
    static final Uri URI=Uri.parse(SettingsProtocol.SHORTCUTS_URI);
    static final String APPS=SettingsProtocol.KEY_KIND_APPS,SHARE=SettingsProtocol.KEY_KIND_SHARE;
    static final String CONTACTS=SettingsProtocol.KEY_KIND_CONTACT_SHORTCUTS,MINI_PROGRAMS=SettingsProtocol.KEY_KIND_MINI_PROGRAMS;
    static final int MAX_CONTACT_SHORTCUTS=SettingsProtocol.MAX_CONTACT_SHORTCUTS;
    static final String RAIL_ORDER="rail_order";
    static final String LEGACY_APPS=SettingsProtocol.LEGACY_APPS,LEGACY_SHARE=SettingsProtocol.LEGACY_SHARE;
    private ShortcutSettingsClient(){}

    static String readForUser(Context context,String kind,int user) {
        return user==android.os.Process.myUid()/100000?read(context,kind):null;
    }

    static String read(Context context,String kind) {
        return read(context,kind,null).getString(SettingsProtocol.EXTRA_PINS);
    }

    static String shareUsage(Context context) {
        try { return read(context,SHARE,SettingsProtocol.EXTRA_SHARE_USAGE).getString(SettingsProtocol.EXTRA_SHARE_USAGE); }
        catch (RuntimeException unavailable) { return null; }
    }

    static String appOrder(Context context) {
        try { return read(context,APPS,SettingsProtocol.EXTRA_APP_ORDER).getString(SettingsProtocol.EXTRA_APP_ORDER); }
        catch (RuntimeException unavailable) { return null; }
    }

    static void publishAppOrder(Context context,String keys) {
        try {
            Bundle data=new Bundle();data.putString(SettingsProtocol.EXTRA_APP_ORDER,keys);
            data.putInt(WorkspaceContract.EXTRA_PROTOCOL_VERSION,ProtocolVersion.CURRENT);
            context.getContentResolver().call(URI,SettingsProtocol.WRITE_APP_ORDER,APPS,data);
        } catch(RuntimeException unavailable) { /* The active rail already has the ranking. */ }
    }

    private static Bundle read(Context context,String kind,String extra) {
        Bundle request=new Bundle();request.putInt(WorkspaceContract.EXTRA_PROTOCOL_VERSION,ProtocolVersion.CURRENT);
        if(extra!=null)request.putBoolean(extra,true);
        Bundle result=context.getContentResolver().call(URI,SettingsProtocol.READ_SHORTCUTS,kind,request);
        if(result==null)throw new IllegalStateException("Shortcut settings unavailable");
        return result;
    }

    static Boolean write(Context context,String kind,String pins) {
        try {
            Bundle data=new Bundle();data.putString(SettingsProtocol.EXTRA_PINS,pins);
            data.putInt(WorkspaceContract.EXTRA_PROTOCOL_VERSION,ProtocolVersion.CURRENT);
            Bundle result=context.getContentResolver().call(URI,SettingsProtocol.WRITE_SHORTCUTS,kind,data);
            return result==null?null:result.getBoolean(SettingsProtocol.EXTRA_SAVED);
        } catch(RuntimeException unavailable){return null;}
    }

    static Bundle addSmsContact(Context context,String key,String avatar) {
        return contactCall(context,SettingsProtocol.ADD_SMS_CONTACT,CONTACTS,key,avatar);
    }

    static String contactAvatar(Context context,String key) {
        Bundle result=contactCall(context,SettingsProtocol.READ_CONTACT_AVATAR,CONTACTS,key,null);
        return result==null?null:result.getString(SettingsProtocol.EXTRA_AVATAR);
    }

    static boolean remove(Context context,String kind,String key) {
        Bundle result=contactCall(context,SettingsProtocol.REMOVE_CONTACT_SHORTCUT,kind,key,null);
        return result!=null && result.getBoolean(SettingsProtocol.EXTRA_SAVED);
    }

    private static Bundle contactCall(Context context,String method,String kind,String key,String avatar) {
        try {
            Bundle data=new Bundle();data.putString(SettingsProtocol.EXTRA_PINS,key);
            if(avatar!=null)data.putString(SettingsProtocol.EXTRA_AVATAR,avatar);
            data.putInt(WorkspaceContract.EXTRA_PROTOCOL_VERSION,ProtocolVersion.CURRENT);
            return context.getContentResolver().call(URI,method,kind,data);
        }catch(RuntimeException unavailable){return null;}
    }

    static Bundle contactImport(Context context,String method,String value) {
        try {
            Bundle data=new Bundle();
            data.putInt(WorkspaceContract.EXTRA_PROTOCOL_VERSION,ProtocolVersion.CURRENT);
            return context.getContentResolver().call(URI,method,value,data);
        }catch(RuntimeException unavailable){return null;}
    }
}
