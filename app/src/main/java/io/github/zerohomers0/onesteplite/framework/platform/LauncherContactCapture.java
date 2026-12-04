package io.github.zerohomers0.onesteplite;

import android.content.Context;
import android.content.pm.LauncherApps;
import android.content.pm.ShortcutInfo;
import android.os.Bundle;
import android.os.Process;
import de.robv.android.xposed.XC_MethodHook;
import de.robv.android.xposed.XposedHelpers;

/** Imports the next explicitly requested WeChat shortcut before Xiaomi Home adds its tile. */
final class LauncherContactCapture {
    private LauncherContactCapture(){}

    static void install(ClassLoader loader) {
        HookGuard.install("contact shortcut capture",loader,message->android.util.Log.i(Tags.PROBE,message),session->{
            Class<?> receiver=session.findClass("com.miui.home.launcher.InstallShortcutReceiver");
            Class<?> request=session.findClass("com.miui.launcher.common.PinItemRequestCompat");
            XC_MethodHook callback=new XC_MethodHook(){
                @Override protected void beforeHookedMethod(MethodHookParam call) {
                    try {
                        if(capture((Context)call.args[0],call.args[1]))call.setResult(null);
                    }catch(RuntimeException unavailable){android.util.Log.w(Tags.PROBE,"WeChat shortcut capture unavailable",unavailable);}
                }
            };
            int hooks=0;
            for(var method:receiver.getDeclaredMethods()){
                Class<?>[] args=method.getParameterTypes();
                if(method.getName().equals("checkToAddShortcut") && method.getReturnType()==void.class
                        && args.length>=2 && args[0]==Context.class && args[1]==request){
                    session.hookMethod(method,callback);hooks++;
                }
            }
            if(hooks==0)throw new NoSuchMethodException("Missing launcher shortcut callback");
        });
    }

    private static boolean capture(Context context,Object request) {
        if(context==null || request==null || !Integer.valueOf(LauncherApps.PinItemRequest.REQUEST_TYPE_SHORTCUT)
                .equals(XposedHelpers.callMethod(request,"getRequestType")))return false;
        Object info=XposedHelpers.callMethod(request,"getShortcutInfo");
        if(!(info instanceof ShortcutInfo shortcut) || !shortcut.isEnabled()
                || !DesktopContactShortcuts.PACKAGE.equals(shortcut.getPackage())
                || !Process.myUserHandle().equals(shortcut.getUserHandle()))return false;
        String id=shortcut.getId();
        if(id==null || id.isEmpty() || id.length()>ContentProtocol.MAX_DESKTOP_SHORTCUT_ID_LENGTH)return false;
        String key=DesktopContactShortcuts.key(id);
        Bundle claim=ShortcutSettingsClient.contactImport(context,SettingsProtocol.CLAIM_CONTACT_IMPORT,key);
        if(claim==null)return false;
        String token=claim.getString("token");
        if(token==null || !Boolean.TRUE.equals(XposedHelpers.callMethod(request,"accept",new Bundle())))return false;
        Bundle result=ShortcutSettingsClient.contactImport(context,SettingsProtocol.FINISH_CONTACT_IMPORT,token);
        if(result==null || !result.getBoolean(SettingsProtocol.EXTRA_SAVED))
            android.util.Log.w(Tags.PROBE,"WeChat shortcut selection could not be saved");
        if(result!=null && !result.getBoolean("retained")){
            new android.os.Handler(android.os.Looper.getMainLooper()).post(()->
                    android.widget.Toast.makeText(context,"未能保存独立启动记录，请重新导入微信快捷方式",
                            android.widget.Toast.LENGTH_SHORT).show());
        }
        return true;
    }
}
