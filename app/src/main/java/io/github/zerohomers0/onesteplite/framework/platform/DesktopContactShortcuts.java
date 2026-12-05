package io.github.zerohomers0.onesteplite;

import android.app.ActivityOptions;
import android.content.Context;
import android.content.Intent;
import android.content.pm.LauncherApps;
import android.content.pm.ShortcutInfo;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.IBinder;
import android.os.Process;
import android.util.Base64;
import de.robv.android.xposed.XposedHelpers;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Reads and launches shortcuts published for the current Android user. */
final class DesktopContactShortcuts {
    static final String PACKAGE = "com.tencent.mm";
    private static final String WECHAT_CONTACT_ACTION = "com.tencent.mm.action.BIZSHORTCUT";
    private static final String WECHAT_CONTACT_USER = "LauncherUI.Shortcut.Username";
    private static final String WECHAT_CONTACT_ORIGIN = "LauncherUI.From.Biz.Shortcut";
    private static final int MAX_ROWS = 32;
    private static final int ICON_SIZE = 48;
    private static final int MAX_SNAPSHOT_BYTES = 64 * 1024;
    private static final Uri URI = Uri.parse(ContentProtocol.ROOT_URI);

    private DesktopContactShortcuts() {}

    record Entry(String key, String label, Bitmap icon, boolean wechatContact) {
        Entry(String key, String label, Bitmap icon) { this(key,label,icon,false); }
    }

    static boolean isWechatKey(String key) {
        return key!=null && key.length()<=ContentProtocol.MAX_DESKTOP_SHORTCUT_ID_LENGTH*4 && key.matches("[A-Za-z0-9_-]+={0,2}");
    }

    static boolean validWechatText(CharSequence text) {
        return text!=null && text.length()>0 && text.length()<=ContentProtocol.MAX_WECHAT_TEXT_LENGTH;
    }

    static String key(String id) {
        return Base64.encodeToString(id.getBytes(StandardCharsets.UTF_8),
                Base64.NO_WRAP|Base64.URL_SAFE);
    }

    static String publisher(String key) {
        if(isWechatKey(key))return PACKAGE;
        if(key==null || !key.startsWith("desktop:"))return null;
        int end=key.indexOf(':',8);
        if(end<9 || end>263 || !isWechatKey(key.substring(end+1)))return null;
        String pkg=key.substring(8,end);
        return pkg.matches("[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+")?pkg:null;
    }

    private static String shortcutKey(ShortcutInfo shortcut) {
        String id=key(shortcut.getId());
        return PACKAGE.equals(shortcut.getPackage())?id:"desktop:"+shortcut.getPackage()+":"+id;
    }

    private static String shortcutId(String key) {
        return new String(Base64.decode(key.substring(key.lastIndexOf(':')+1),Base64.URL_SAFE),
                StandardCharsets.UTF_8);
    }

    static List<Entry> read(Context context,java.util.Collection<String> keys) {
        return read(context,keys,false);
    }

    static List<Entry> readWechatDesktop(Context context) {
        return read(context,null,true);
    }

    private static List<Entry> read(Context context,java.util.Collection<String> keys,boolean wechatOnly) {
        var selected=new ArrayList<String>();
        if(keys!=null)for(String key:keys)if(publisher(key)!=null)selected.add(key);
        Bundle input=new Bundle();
        if(wechatOnly)input.putBoolean(ContentProtocol.EXTRA_WECHAT_ONLY,true);
        if(keys!=null)input.putStringArrayList("keys",selected);
        try {
            Bundle reply = context.getContentResolver().call(URI, ContentProtocol.WECHAT_SHORTCUTS, null, input);
            if (reply == null) return null;
            List<Bundle> rows = reply.getParcelableArrayList("rows", Bundle.class);
            if (rows == null) return null;
            if(wechatOnly && rows.size()>=MAX_ROWS)return null;
            List<Entry> result = new ArrayList<>(rows.size());
            for (Bundle row : rows) {
                result.add(new Entry(row.getString("key"), row.getString("label"),
                        row.getParcelable("icon", Bitmap.class),row.getBoolean("wechatContact")));
            }
            return result;
        } catch (RuntimeException unavailable) { return null; }
    }

    static boolean launch(Context context, String key) {
        return launch(context,key,null);
    }

    static boolean launch(Context context,String key,String text) {
        Bundle input = new Bundle();
        input.putString("key", key);
        if(text!=null)input.putString(ContentProtocol.EXTRA_WECHAT_TEXT,text);
        Bundle result = context.getContentResolver().call(URI, ContentProtocol.OPEN_WECHAT_SHORTCUT, null, input);
        return result != null && result.getBoolean("opened");
    }

    static boolean retain(Context context,String key) {
        Bundle input=new Bundle();
        input.putString("key",key);
        input.putBoolean(ContentProtocol.EXTRA_SNAPSHOT_ONLY,true);
        try {
            Bundle reply=context.getContentResolver().call(URI,ContentProtocol.RETAIN_DESKTOP_SHORTCUT,null,input);
            return reply!=null && reply.getBoolean("retained");
        }catch(RuntimeException unavailable){return false;}
    }

    static boolean requestRetention(Context context,String key,boolean retain) {
        if(publisher(key)==null)return false;
        Bundle input=new Bundle();
        input.putString("key",key);
        try {
            Bundle reply=context.getContentResolver().call(URI,retain?ContentProtocol.RETAIN_DESKTOP_SHORTCUT:
                    ContentProtocol.RELEASE_DESKTOP_SHORTCUT,null,input);
            return reply!=null && reply.getBoolean(retain?"retained":"released");
        }catch(RuntimeException unavailable){return false;}
    }

    static synchronized Bundle updateRetention(Context context,Bundle input,boolean retain) {
        Bundle reply=new Bundle();
        String key=input==null?null:input.getString("key");
        String pkg=publisher(key);
        if(pkg==null)return reply;
        try {
            String id=shortcutId(key);
            LauncherApps launcher=context.getSystemService(LauncherApps.class);
            if(retain){
                Bundle saved=snapshot(context,launcher,key,pkg,id);
                if(saved!=null)reply.putBundle(ContentProtocol.EXTRA_SHORTCUT_SNAPSHOT,saved);
                if(input.getBoolean(ContentProtocol.EXTRA_SNAPSHOT_ONLY))return reply;
            }
            int ownedFlag=LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED;
            var owned=pinned(launcher,pkg,null,ownedFlag);
            if(owned==null)return reply;
            var ids=new java.util.LinkedHashSet<String>();
            for(ShortcutInfo row:owned)ids.add(row.getId());
            boolean created=retain && !ids.contains(id);
            if(created){
                var candidates=pinned(launcher,pkg,id,LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED_BY_ANY_LAUNCHER);
                if(ids.size()>=MAX_ROWS || candidates==null
                        || candidates.stream().noneMatch(row->eligible(row) && id.equals(row.getId())))return reply;
                if(!retainExistingPin(context,pkg,id)){
                    ids.add(id);
                    launcher.pinShortcuts(pkg,List.copyOf(ids),Process.myUserHandle());
                }
            }else if(!retain && ids.remove(id)){
                launcher.pinShortcuts(pkg,List.copyOf(ids),Process.myUserHandle());
            }
            var verified=pinned(launcher,pkg,id,ownedFlag);
            if(verified!=null){
                boolean pinned=verified.stream().anyMatch(row->id.equals(row.getId()));
                reply.putBoolean("retained",retain && pinned);
                reply.putBoolean("created",created && pinned);
                reply.putBoolean("released",!retain && !pinned);
            }
        }catch(RuntimeException unavailable){ /* The ROM can reject retaining another desktop's pin. */ }
        return reply;
    }

    private static boolean retainExistingPin(Context context,String pkg,String id) {
        try {
            IBinder service=shortcutService();
            if(service==null)return false;
            Object lock=shortcutServiceLock(service);
            String owner=context.getPackageName();
            int user=Process.myUid()/100000;
            synchronized(lock){
                if(publishedShortcut(context,pkg,id)==null)return false;
                Object launcher=XposedHelpers.callMethod(service,"getLauncherShortcutsLocked",owner,user,user);
                Object existing=XposedHelpers.callMethod(launcher,"getPinnedShortcutIds",pkg,user);
                if(existing instanceof java.util.Set<?> ids && (ids.contains(id) || ids.size()>=MAX_ROWS))return false;
                // The public launcher API ignores floating shortcuts pinned only by another launcher.
                XposedHelpers.callMethod(launcher,"addPinnedShortcut",pkg,user,id,true);
                XposedHelpers.callMethod(launcher,"scheduleSave");
                return true;
            }
        }catch(ReflectiveOperationException | RuntimeException | LinkageError unavailable){
            return false;
        }
    }

    private static IBinder shortcutService() throws ClassNotFoundException {
        Object binder=XposedHelpers.callStaticMethod(Class.forName("android.os.ServiceManager"),"getService","shortcut");
        if(!(binder instanceof IBinder service))return null;
        Class<?> type=Class.forName("com.android.server.pm.ShortcutService",false,service.getClass().getClassLoader());
        return type.isInstance(service)?service:null;
    }

    private static Object shortcutServiceLock(IBinder service) {
        try {
            return XposedHelpers.getObjectField(service,"mServiceLock");
        }catch(NoSuchFieldError olderFramework){
            return XposedHelpers.getObjectField(service,"mLock");
        }
    }

    private static ShortcutInfo publishedShortcut(Context context,String pkg,String id) {
        try {
            IBinder service=shortcutService();
            if(service==null)return null;
            int user=Process.myUid()/100000;
            synchronized(shortcutServiceLock(service)){
                Object candidate=null;
                try {
                    Object userState=XposedHelpers.callMethod(service,"getUserShortcutsLocked",user);
                    Object packageState;
                    try { packageState=XposedHelpers.callMethod(userState,"getPackageShortcutsIfExists",pkg); }
                    catch(NoSuchMethodError unavailable) {
                        packageState=XposedHelpers.callMethod(userState,"getPackageShortcuts",pkg);
                    }
                    if(packageState!=null)candidate=XposedHelpers.callMethod(packageState,"findShortcutById",id);
                }catch(RuntimeException | LinkageError unavailable){ /* Try the service-level accessor. */ }
                if(candidate==null)candidate=XposedHelpers.callMethod(service,"getShortcutInfoLocked",
                        user,context.getPackageName(),pkg,id,user,true);
                if(!(candidate instanceof ShortcutInfo row) || !eligible(row) || !row.isPinned()
                        || !pkg.equals(row.getPackage()) || !id.equals(row.getId()))return null;
                return row;
            }
        }catch(ReflectiveOperationException | RuntimeException | LinkageError unavailable){return null;}
    }

    private static Bundle snapshot(Context context,LauncherApps launcher,String key,String pkg,String id) {
        ShortcutInfo row=publishedShortcut(context,pkg,id);
        if(row==null){
            android.util.Log.i(Tags.PROBE,"desktop shortcut snapshot unavailable: publication");
            return null;
        }
        Intent[] launches=packageIntents(pkg,row.getIntents());
        String signer=signer(context,pkg);
        if(launches==null || signer==null){
            android.util.Log.i(Tags.PROBE,"desktop shortcut snapshot unavailable: "
                    +(launches==null?"launch intents":"publisher signature"));
            return null;
        }
        Bundle saved=description(launcher,row,key);
        saved.putBoolean("wechatContact",PACKAGE.equals(pkg) && isWechatContact(launches));
        saved.putString("signer",signer);
        saved.putParcelableArray("intents",launches);
        return saved;
    }

    private static Intent[] packageIntents(String pkg,android.os.Parcelable[] intents) {
        if(intents==null || intents.length==0 || intents.length>8)return null;
        Intent[] launches=new Intent[intents.length];
        for(int i=0;i<intents.length;i++){
            if(!(intents[i] instanceof Intent intent) || intent.getSelector()!=null)return null;
            String target=intent.getComponent()==null?intent.getPackage():intent.getComponent().getPackageName();
            if(target!=null && !pkg.equals(target))return null;
            launches[i]=new Intent(intent).setPackage(pkg);
            launches[i].setClipData(null);
            launches[i].removeFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
        }
        return launches;
    }

    private static String signer(Context context,String pkg) {
        try{
            var info=context.getPackageManager().getPackageInfo(pkg,android.content.pm.PackageManager.GET_SIGNING_CERTIFICATES);
            if(info.signingInfo==null)return null;
            var certificates=info.signingInfo.getApkContentsSigners();
            if(certificates==null || certificates.length==0)return null;
            var digest=java.security.MessageDigest.getInstance("SHA-256");
            var hashes=new ArrayList<String>();
            for(var certificate:certificates)hashes.add(Base64.encodeToString(digest.digest(certificate.toByteArray()),Base64.NO_WRAP));
            java.util.Collections.sort(hashes);
            return String.join(":",hashes);
        }catch(Exception unavailable){return null;}
    }

    private static boolean startPublished(Context context,String key,String pkg,String id,String text,Bundle saved) {
        if(text!=null && (!PACKAGE.equals(pkg) || !validWechatText(text)))return false;
        try {
            String installedSigner=signer(context,pkg);
            Intent[] launches=saved!=null && installedSigner!=null && key.equals(saved.getString("key"))
                    && installedSigner.equals(saved.getString("signer"))
                    ?packageIntents(pkg,saved.getParcelableArray("intents",Intent.class)):null;
            if(launches==null){
                ShortcutInfo row=publishedShortcut(context,pkg,id);
                launches=row==null?null:packageIntents(pkg,row.getIntents());
            }
            if(launches==null){
                android.util.Log.i(Tags.PROBE,"desktop shortcut launch unavailable: launch record");
                return false;
            }
            launches[0].addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            if(text!=null && !isWechatContact(launches))return false;
            int user=Process.myUid()/100000;
            IBinder service=shortcutService();
            if(service==null)return false;
            ClassLoader loader=service.getClass().getClassLoader();
            Class<?> atm=XposedHelpers.findClass("com.android.server.wm.ActivityTaskManagerInternal",loader);
            Class<?> locals=XposedHelpers.findClass("com.android.server.LocalServices",loader);
            Object manager=XposedHelpers.callStaticMethod(locals,"getService",atm);
            Bundle options=ActivityOptions.makeBasic().setPendingIntentBackgroundActivityStartMode(
                    ActivityOptions.MODE_BACKGROUND_ACTIVITY_START_ALLOWED).toBundle();
            int result;
            try {
                result=(Integer)atm.getMethod("startActivitiesAsPackage",IBinder.class,String.class,
                        String.class,int.class,Intent[].class,Bundle.class)
                        .invoke(manager,null,pkg,null,user,launches,options);
            }catch(NoSuchMethodException olderFramework){
                result=(Integer)atm.getMethod("startActivitiesAsPackage",String.class,String.class,
                        int.class,Intent[].class,Bundle.class).invoke(manager,pkg,null,user,launches,options);
            }
            boolean opened=Boolean.TRUE.equals(XposedHelpers.callStaticMethod(android.app.ActivityManager.class,
                    "isStartResultSuccessful",result));
            if(!opened)android.util.Log.i(Tags.PROBE,"desktop shortcut launch rejected: "+result);
            if(opened && text!=null){
                // The pinned WeChat entry opens the conversation without a message payload.
                context.getSystemService(android.content.ClipboardManager.class).setPrimaryClip(
                        android.content.ClipData.newPlainText("微信分享",text));
            }
            return opened;
        }catch(ReflectiveOperationException | RuntimeException | LinkageError unavailable){
            Throwable cause=unavailable.getCause();
            android.util.Log.i(Tags.PROBE,"desktop shortcut launch unavailable: "+unavailable.getClass().getSimpleName()
                    +(cause==null?"":" / "+cause.getClass().getSimpleName()));
            return false;
        }
    }

    private static List<ShortcutInfo> pinned(LauncherApps launcher,String pkg,String id,int flags) {
        LauncherApps.ShortcutQuery query=new LauncherApps.ShortcutQuery().setQueryFlags(flags);
        if(pkg!=null)query.setPackage(pkg);
        if (id != null) query.setShortcutIds(List.of(id));
        return launcher.getShortcuts(query, Process.myUserHandle());
    }

    private static boolean eligible(ShortcutInfo shortcut) {
        String id = shortcut.getId();
        return Process.myUserHandle().equals(shortcut.getUserHandle())
                && shortcut.isEnabled() && id != null && !id.isEmpty() && id.length() <= ContentProtocol.MAX_DESKTOP_SHORTCUT_ID_LENGTH;
    }

    static Bundle query(Context context,Bundle input) {
        var keys=input==null?null:input.getStringArrayList("keys");
        var selected=keys==null?null:new java.util.HashSet<>(keys);
        LauncherApps launcher=context.getSystemService(LauncherApps.class);
        if(launcher==null)return null;
        List<ShortcutInfo> items;
        String pkg=input!=null && input.getBoolean(ContentProtocol.EXTRA_WECHAT_ONLY)?PACKAGE:null;
        try{items=pinned(launcher,pkg,null,LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED_BY_ANY_LAUNCHER);}
        catch(RuntimeException unavailable){return null;}
        if(items==null)return null;
        ArrayList<Bundle> rows=new ArrayList<>();
        for (ShortcutInfo shortcut : items) {
            if(!eligible(shortcut))continue;
            String key=shortcutKey(shortcut);
            if(publisher(key)==null || selected!=null && !selected.contains(key))continue;
            Bundle row=description(launcher,shortcut,key);
            if(PACKAGE.equals(shortcut.getPackage())){
                ShortcutInfo published=publishedShortcut(context,PACKAGE,shortcut.getId());
                if(published!=null)row.putBoolean("wechatContact",isWechatContact(published.getIntents()));
            }
            rows.add(row);
            if (rows.size() == MAX_ROWS) break;
        }
        Bundle reply=new Bundle();
        reply.putParcelableArrayList("rows", rows);
        return reply;
    }

    private static boolean isWechatContact(Intent[] intents) {
        if(intents==null || intents.length==0)return false;
        Intent intent=intents[intents.length-1];
        if(intent==null || !WECHAT_CONTACT_ACTION.equals(intent.getAction())
                || !intent.getBooleanExtra(WECHAT_CONTACT_ORIGIN,false))return false;
        String username=intent.getStringExtra(WECHAT_CONTACT_USER);
        return username!=null && !username.isBlank();
    }

    private static Bundle description(LauncherApps launcher,ShortcutInfo shortcut,String key) {
        Bundle row=new Bundle();
        row.putString("key",key);
        CharSequence label=shortcut.getShortLabel();
        row.putString("label",label==null?shortcut.getPackage():label.subSequence(0,Math.min(128,label.length())).toString());
        Bitmap bitmap=icon(launcher,shortcut);
        if(bitmap!=null)row.putParcelable("icon",bitmap);
        return row;
    }

    static boolean saveSnapshot(Context context,String key,Bundle saved) {
        if(saved==null || !key.equals(saved.getString("key")))return false;
        android.os.Parcel parcel=android.os.Parcel.obtain();
        try {
            // A Bitmap received over Binder may be backed by shared memory.
            // Store encoded pixels so the launch record never depends on that handle.
            Bundle stored=new Bundle(saved);
            Bitmap icon=stored.getParcelable("icon",Bitmap.class);
            stored.remove("icon");
            if(icon!=null){
                try{
                    var bytes=new java.io.ByteArrayOutputStream();
                    if(icon.compress(Bitmap.CompressFormat.PNG,100,bytes) && bytes.size()<=16*1024)
                        stored.putByteArray("icon_png",bytes.toByteArray());
                }catch(RuntimeException unavailable){ /* The app icon can stand in for the avatar. */ }
            }
            String pkg=publisher(key);
            if(pkg==null || stored.getString("signer")==null
                    || packageIntents(pkg,stored.getParcelableArray("intents",Intent.class))==null)return false;
            parcel.writeBundle(stored);
            if(parcel.dataSize()>MAX_SNAPSHOT_BYTES || parcel.hasFileDescriptors())return false;
            byte[] encoded=parcel.marshall();
            if(decodeSnapshot(key,encoded)==null)return false;
            return snapshots(context).edit().putString(key,Base64.encodeToString(encoded,Base64.NO_WRAP)).commit();
        }catch(RuntimeException unavailable){return false;}
        finally{parcel.recycle();}
    }

    static Bundle readSnapshot(Context context,String key) {
        String encoded=snapshots(context).getString(key,null);
        if(encoded==null || encoded.length()>MAX_SNAPSHOT_BYTES*2)return null;
        try{return decodeSnapshot(key,Base64.decode(encoded,Base64.NO_WRAP));}
        catch(IllegalArgumentException invalid){return null;}
    }

    private static Bundle decodeSnapshot(String key,byte[] bytes) {
        if(bytes.length>MAX_SNAPSHOT_BYTES)return null;
        android.os.Parcel parcel=android.os.Parcel.obtain();
        try {
            parcel.unmarshall(bytes,0,bytes.length);
            parcel.setDataPosition(0);
            Bundle saved=parcel.readBundle(Intent.class.getClassLoader());
            String pkg=publisher(key);
            if(saved==null || pkg==null || !key.equals(saved.getString("key"))
                    || saved.getString("signer")==null
                    || packageIntents(pkg,saved.getParcelableArray("intents",Intent.class))==null)return null;
            if(!saved.containsKey("wechatContact"))
                saved.putBoolean("wechatContact",PACKAGE.equals(pkg)
                        && isWechatContact(saved.getParcelableArray("intents",Intent.class)));
            byte[] icon=saved.getByteArray("icon_png");
            if(icon!=null && icon.length<=16*1024)
                saved.putParcelable("icon",android.graphics.BitmapFactory.decodeByteArray(icon,0,icon.length));
            saved.remove("icon_png");
            return saved;
        }catch(RuntimeException unavailable){return null;}
        finally{parcel.recycle();}
    }

    static void removeSnapshot(Context context,String key) {
        snapshots(context).edit().remove(key).apply();
    }

    private static android.content.SharedPreferences snapshots(Context context) {
        return context.getSharedPreferences("imported_desktop_shortcuts",Context.MODE_PRIVATE);
    }

    private static Bitmap icon(LauncherApps launcher, ShortcutInfo shortcut) {
        try {
            Drawable icon = launcher.getShortcutIconDrawable(shortcut, 0);
            if (icon == null) return null;
            Bitmap bitmap = Bitmap.createBitmap(ICON_SIZE, ICON_SIZE, Bitmap.Config.ARGB_8888);
            icon.setBounds(0, 0, ICON_SIZE, ICON_SIZE);
            icon.draw(new Canvas(bitmap));
            return bitmap;
        } catch (RuntimeException unavailable) { return null; }
    }

    static Drawable sourceIcon(Context context,ContactAddress address) {
        String source=address==null?PACKAGE:android.provider.Telephony.Sms.getDefaultSmsPackage(context);
        try {
            if(source!=null)return context.getPackageManager().getApplicationIcon(source);
        }catch(android.content.pm.PackageManager.NameNotFoundException unavailable){ /* Use the fallback glyph. */ }
        return context.getDrawable(address==null?android.R.drawable.sym_def_app_icon:address.iconResource());
    }

    static Drawable shortcutIcon(Context context,Entry entry) {
        Bitmap artwork=entry.icon();
        if(artwork==null){
            String pkg=publisher(entry.key());
            Drawable source=null;
            if(pkg!=null)try{source=context.getPackageManager().getApplicationIcon(pkg);}
            catch(android.content.pm.PackageManager.NameNotFoundException unavailable){ /* Use the default glyph. */ }
            if(source==null)source=context.getDrawable(android.R.drawable.sym_def_app_icon);
            if(source!=null){
                artwork=Bitmap.createBitmap(96,96,Bitmap.Config.ARGB_8888);
                source.setBounds(0,0,96,96);
                source.draw(new Canvas(artwork));
            }
        }
        try{return roundedIcon(context,artwork,entry.label(),null,false);}
        finally{if(artwork!=null && artwork!=entry.icon())artwork.recycle();}
    }

    static Bitmap smsAvatar(Context context,String key) {
        String saved=ShortcutSettingsClient.contactAvatar(context,key);
        if(saved!=null)try{
            byte[] bytes=Base64.decode(saved,Base64.DEFAULT);
            return android.graphics.BitmapFactory.decodeByteArray(bytes,0,bytes.length);
        }catch(IllegalArgumentException invalid){ /* Use an initial when the thumbnail is unavailable. */ }
        return null;
    }

    static Drawable contactIcon(Context context,Bitmap avatar,ContactAddress address,String label) {
        return roundedIcon(context,avatar,label,address,true);
    }

    private static Drawable roundedIcon(Context context,Bitmap avatar,String label,ContactAddress address,boolean badge) {
        final int size=96;
        Bitmap icon=Bitmap.createBitmap(size,size,Bitmap.Config.ARGB_8888);
        Canvas canvas=new Canvas(icon);
        android.graphics.Paint paint=new android.graphics.Paint(3);
        if(avatar!=null){
            android.graphics.BitmapShader shader=new android.graphics.BitmapShader(avatar,
                    android.graphics.Shader.TileMode.CLAMP,android.graphics.Shader.TileMode.CLAMP);
            float scale=(float)size/Math.min(avatar.getWidth(),avatar.getHeight());
            android.graphics.Matrix matrix=new android.graphics.Matrix();
            matrix.setScale(scale,scale);
            matrix.postTranslate((size-avatar.getWidth()*scale)/2,(size-avatar.getHeight()*scale)/2);
            shader.setLocalMatrix(matrix);paint.setShader(shader);
        }else paint.setColor(0xff476fa4);
        canvas.drawCircle(48,48,48,paint);paint.setShader(null);
        if(avatar==null && label!=null && !label.isBlank()){
            paint.setColor(0xffffffff);paint.setTextSize(42);paint.setTextAlign(android.graphics.Paint.Align.CENTER);
            float center=48-(paint.ascent()+paint.descent())/2;
            canvas.drawText(label.substring(0,label.offsetByCodePoints(0,1)),48,center,paint);
        }
        if(badge){
            paint.setColor(0xfff4f7fb);canvas.drawCircle(76,76,20,paint);
            Drawable source=sourceIcon(context,address);
            if(source!=null){
                int save=canvas.save();
                android.graphics.Path mask=new android.graphics.Path();
                mask.addCircle(76,76,16,android.graphics.Path.Direction.CW);
                canvas.clipPath(mask);source.setBounds(60,60,92,92);source.draw(canvas);canvas.restoreToCount(save);
            }
        }
        return new android.graphics.drawable.BitmapDrawable(context.getResources(),icon);
    }

    static Bundle open(Context context, Bundle input) {
        Bundle result = new Bundle();
        String key = input == null ? null : input.getString("key");
        String pkg=publisher(key);
        if(pkg==null)return result;
        try {
            String id=shortcutId(key);
            String text=input.getString(ContentProtocol.EXTRA_WECHAT_TEXT);
            Bundle saved=input.getBundle(ContentProtocol.EXTRA_SHORTCUT_SNAPSHOT);
            if(text!=null){
                result.putBoolean("opened",startPublished(context,key,pkg,id,text,saved));
                return result;
            }
            if(startLive(context,pkg,id) || startPublished(context,key,pkg,id,null,saved))
                result.putBoolean("opened",true);
        } catch (RuntimeException unavailable) { /* The launcher shortcut may have expired. */ }
        return result;
    }

    private static boolean startLive(Context context,String pkg,String id) {
        try {
            LauncherApps launcher=context.getSystemService(LauncherApps.class);
            List<ShortcutInfo> items=pinned(launcher,pkg,id,LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED_BY_ANY_LAUNCHER);
            if(items==null || items.stream().noneMatch(item->eligible(item) && id.equals(item.getId())))return false;
            launcher.startShortcut(pkg,id,null,null,Process.myUserHandle());
            return true;
        }catch(RuntimeException unavailable){return false;}
    }
}
