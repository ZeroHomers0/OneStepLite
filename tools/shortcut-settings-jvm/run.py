"""Exercise real shortcut provider ownership, persistence, and client failure handling."""
import os
from pathlib import Path
import subprocess
import sys

sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from source_paths import package_dir

root = Path(__file__).resolve().parents[2]
src = package_dir(root)
out = Path(sys.argv[1])
out.mkdir(parents=True, exist_ok=True)
files = {
    'io/github/zerohomers0/onesteplite/DesktopContactShortcuts.java': '''package io.github.zerohomers0.onesteplite;
class DesktopContactShortcuts {
 static String retained;
 static boolean retain(android.content.Context c,String key){retained=key;return true;}
 static String publisher(String key){return key==null?null:key.startsWith("desktop:")?"other.app":"com.tencent.mm";}
 static boolean isWechatKey(String key){return "com.tencent.mm".equals(publisher(key));}
 static boolean validWechatText(CharSequence text){return text!=null && text.length()>0 && text.length()<=ContentProtocol.MAX_WECHAT_TEXT_LENGTH;}
 static boolean saveSnapshot(android.content.Context c,String key,android.os.Bundle row){
  if(row==null)return false;c.getSharedPreferences("saved",0).edit().putString("snapshot:"+key,row.getString("label")).commit();return true;
 }
 static android.os.Bundle readSnapshot(android.content.Context c,String key){
  String label=c.getSharedPreferences("saved",0).getString("snapshot:"+key,null);if(label==null)return null;
  var result=new android.os.Bundle();result.putString("label",label);result.putString("key",key);return result;
 }
}''',
    'io/github/zerohomers0/onesteplite/BackgroundExecutor.java': '''package io.github.zerohomers0.onesteplite;
class BackgroundExecutor {static void execute(Runnable task){task.run();}}''',
'android/net/Uri.java': 'package android.net;public record Uri(String value) {public static Uri parse(String value){return new Uri(value);}}',
'android/os/ParcelFileDescriptor.java': 'package android.os;public class ParcelFileDescriptor {}',
'android/os/Bundle.java': '''package android.os;import java.util.*;public class Bundle {
private final Map<String,Object> data=new HashMap<>();public Bundle(){}public void putString(String k,String v){data.put(k,v);}public void putInt(String k,int v){data.put(k,v);}public int getInt(String k,int fallback){return (Integer)data.getOrDefault(k,fallback);}
public String getString(String k){return (String)data.get(k);}public void putBoolean(String k,boolean v){data.put(k,v);}
public boolean containsKey(String k){return data.containsKey(k);}
public void putBundle(String k,Bundle b){data.put(k,b);}public Bundle getBundle(String k){return (Bundle)data.get(k);}
public void putParcelable(String k,Object v){data.put(k,v);}public <T>T getParcelable(String k,Class<T> c){return c.cast(data.get(k));}
public void putStringArrayList(String k,ArrayList<String> v){data.put(k,v);}public ArrayList<String> getStringArrayList(String k){return (ArrayList<String>)data.get(k);}
public void putParcelableArrayList(String k,ArrayList<Bundle> v){data.put(k,v);}public <T>ArrayList<T> getParcelableArrayList(String k,Class<T> c){return (ArrayList<T>)data.get(k);}
public boolean getBoolean(String k){return Boolean.TRUE.equals(data.get(k));}}''',
'android/graphics/Bitmap.java':'package android.graphics; public class Bitmap {}',
'android/os/Binder.java': 'package android.os;public class Binder {public static int uid=12345;public static int getCallingUid(){return uid;}public static long clearCallingIdentity(){int old=uid;uid=12345;return old;}public static void restoreCallingIdentity(long old){uid=(int)old;}}',
'android/os/Process.java': 'package android.os;public class Process {public static final int SYSTEM_UID=1000;public static int myUid(){return 12345;}}',
'android/os/SystemClock.java': 'package android.os;public class SystemClock {public static long now=100;public static long elapsedRealtime(){return now;}}',
'android/database/Cursor.java': 'package android.database;public interface Cursor {}',
'android/content/ContentValues.java': 'package android.content;public class ContentValues {}',
'android/content/pm/PackageManager.java': '''package android.content.pm;public class PackageManager {
public String[] getPackagesForUid(int uid){return uid==10043||uid==110043?new String[]{"com.miui.home"}:uid==10042||uid==110042?new String[]{"com.android.systemui"}:new String[]{"untrusted"};}}''',
'android/content/SharedPreferences.java': '''package android.content;import java.util.*;public class SharedPreferences {
public Map<String,String> data=new HashMap<>();public boolean commit=true;public String getString(String k,String fallback){return data.getOrDefault(k,fallback);}
public Editor edit(){return new Editor();}public class Editor {
private final Map<String,String> writes=new HashMap<>();private final Set<String> removed=new HashSet<>();
public Editor putString(String k,String v){writes.put(k,v);return this;}public Editor remove(String k){removed.add(k);return this;}
public boolean commit(){if(commit){removed.forEach(data::remove);data.putAll(writes);}return commit;}public void apply(){commit();}}}''',
'android/content/ContentResolver.java': '''package android.content;public class ContentResolver {
public io.github.zerohomers0.onesteplite.WorkspaceSettingsProvider provider;public int notifications;
public android.os.Bundle call(android.net.Uri uri,String method,String arg,android.os.Bundle data){return provider.call(method,arg,data);}
public void notifyChange(android.net.Uri uri,Object observer){notifications++;}}''',
'android/content/Context.java': '''package android.content;public class Context {
public static final int MODE_PRIVATE=0;public SharedPreferences prefs=new SharedPreferences();public ContentResolver resolver=new ContentResolver();
public Context createDeviceProtectedStorageContext(){return this;}public SharedPreferences getSharedPreferences(String name,int mode){return prefs;}
public ContentResolver getContentResolver(){return resolver;}public android.content.pm.PackageManager getPackageManager(){return new android.content.pm.PackageManager();}}''',
'android/content/ContentProvider.java': '''package android.content;public abstract class ContentProvider {
public Context context;public Context getContext(){return context;}public abstract boolean onCreate();
public android.os.Bundle call(String m,String a,android.os.Bundle b){return null;}
public android.os.ParcelFileDescriptor openFile(android.net.Uri u,String mode)throws java.io.FileNotFoundException{return null;}
public abstract String getType(android.net.Uri uri);public abstract android.database.Cursor query(android.net.Uri u,String[] p,String s,String[] a,String o);
public abstract android.net.Uri insert(android.net.Uri u,ContentValues v);public abstract int delete(android.net.Uri u,String s,String[] a);
public abstract int update(android.net.Uri u,ContentValues v,String s,String[] a);}''',
'io/github/zerohomers0/onesteplite/Packages.java': 'package io.github.zerohomers0.onesteplite;class Packages {static final String SYSTEM_UI="com.android.systemui",LAUNCHER="com.miui.home";}',
'io/github/zerohomers0/onesteplite/WorkspaceBackground.java': '''package io.github.zerohomers0.onesteplite;class WorkspaceBackground {
static final android.net.Uri URI=android.net.Uri.parse("background");
static android.os.ParcelFileDescriptor open(android.content.Context c){return new android.os.ParcelFileDescriptor();}}''',
'io/github/zerohomers0/onesteplite/ShareActions.java': 'package io.github.zerohomers0.onesteplite;class ShareActions {static android.os.Bundle settings(android.content.Context c){return new android.os.Bundle();}}',
'io/github/zerohomers0/onesteplite/WorkspaceSettingsStore.java': '''package io.github.zerohomers0.onesteplite;class WorkspaceSettingsStore {
static final String READ="read";static final android.net.Uri URI=android.net.Uri.parse("options");
static Object read(android.content.Context c){return null;}static android.os.Bundle bundle(Object options){return new android.os.Bundle();}}''',
'io/github/zerohomers0/onesteplite/ShortcutSettingsRegression.java': '''package io.github.zerohomers0.onesteplite;
import android.content.*;import android.os.*;
public class ShortcutSettingsRegression {
static int checks;static void check(boolean ok,String message){checks++;if(!ok)throw new AssertionError(message);}
static void denied(Runnable call,String message){boolean rejected=false;try{call.run();}catch(RuntimeException expected){rejected=true;}check(rejected,message);}
static void rejectedFile(WorkspaceSettingsProvider p,int uid,android.net.Uri uri,String mode){
Binder.uid=uid;boolean rejected=false;try{p.openFile(uri,mode);}catch(SecurityException|java.io.FileNotFoundException expected){rejected=true;}
check(rejected,"unexpected background access "+uid+" "+mode);}
public static void main(String[] args)throws Exception{
Context context=new Context();WorkspaceSettingsProvider provider=new WorkspaceSettingsProvider();provider.context=context;context.resolver.provider=provider;
check(provider.onCreate(),"provider initializes");
Binder.uid=10042;check(provider.openFile(WorkspaceBackground.URI,"r")!=null,"same-user SystemUI can read background");
rejectedFile(provider,10042,WorkspaceBackground.URI,"rw");
rejectedFile(provider,110042,WorkspaceBackground.URI,"r");
rejectedFile(provider,12346,WorkspaceBackground.URI,"r");
rejectedFile(provider,12345,android.net.Uri.parse("options"),"r");
Binder.uid=12345;
check(ShortcutSettingsClient.read(context,"apps")==null,"missing app override preserves legacy lookup");
check(ShortcutSettingsClient.read(context,"share")==null,"missing share override preserves legacy lookup");
check(ShortcutSettingsClient.readForUser(context,"apps",10)==null,"foreign-user quick pins retain their legacy lookup");
check(Boolean.TRUE.equals(ShortcutSettingsClient.write(context,"apps","a/A\\nb/B")),"module can save app selection");
check("a/A\\nb/B".equals(ShortcutSettingsClient.read(context,"apps")),"app order persists exactly");
check(context.resolver.notifications==2,"successful save notifies shortcut and Host channels once");
check(ShortcutSettingsClient.read(context,"share")==null,"app save never changes share selection");
check(Boolean.TRUE.equals(ShortcutSettingsClient.write(context,"share","s/S")),"module can save share selection");
Binder.uid=10042;
check(ShortcutSettingsClient.write(context,"share","other/S")==null,"same-user SystemUI reads but cannot edit the module selection");
check("s/S".equals(ShortcutSettingsClient.read(context,"share")),"settings and SystemUI read the same share value");
check("a/A\\nb/B".equals(ShortcutSettingsClient.read(context,"apps")),"share save never changes app order");
Binder.uid=android.os.Process.myUid();
check(Boolean.TRUE.equals(ShortcutSettingsClient.write(context,"apps","")),"explicit empty selection is valid");
check("".equals(ShortcutSettingsClient.read(context,"apps")),"empty override remains distinct from absent legacy override");
context.prefs.commit=false;int notifications=context.resolver.notifications;
check(Boolean.FALSE.equals(ShortcutSettingsClient.write(context,"apps","lost/A")),"commit failure reaches caller");
check("".equals(ShortcutSettingsClient.read(context,"apps")),"failed commit preserves saved selection");
check(context.resolver.notifications==notifications,"failed commit never notifies Host");context.prefs.commit=true;
denied(()->ShortcutSettingsClient.read(context,"other"),"unknown shortcut kind rejected");
check(ShortcutSettingsClient.write(context,"apps","x".repeat(32769))==null,"oversized payload rejected");
check(ShortcutSettingsClient.write(context,"apps",("a/A\\n").repeat(257))==null,"oversized entry count rejected");
Binder.uid=2000;denied(()->ShortcutSettingsClient.read(context,"apps"),"untrusted caller cannot read pins");
check(ShortcutSettingsClient.write(context,"share","bad/A")==null,"untrusted caller cannot overwrite pins");
Binder.uid=110042;denied(()->ShortcutSettingsClient.read(context,"share"),"another user's SystemUI cannot read this user's pins");
check(ShortcutSettingsClient.write(context,"share","bad/A")==null,"another user's SystemUI cannot overwrite pins");
Binder.uid=1000;check("s/S".equals(ShortcutSettingsClient.read(context,"share")),"same-user system identity remains supported");
Binder.uid=12345;denied(()->provider.call("write_options",null,null),"existing options remain read only over IPC");
ShortcutSettingsStore.recordShare(context,"b/Share");
ShortcutSettingsStore.recordShare(context,"a/Share");
ShortcutSettingsStore.recordShare(context,"b/Share");
check("b/Share\\na/Share".equals(ShortcutSettingsClient.shareUsage(context)),"share usage ranks by successful delivery frequency");
context.prefs.data.put("share_history",(System.currentTimeMillis()-8L*86400000)+"\\told/Share\\n"+context.prefs.data.get("share_history"));
check(!ShortcutSettingsClient.shareUsage(context).contains("old/Share"),"eight-day-old events do not rank");
Bundle order=new Bundle();order.putString(SettingsProtocol.EXTRA_APP_ORDER,"b/B\\na/A");
Binder.uid=110042;
denied(()->provider.call(SettingsProtocol.WRITE_APP_ORDER,"apps",order),"another user's SystemUI cannot publish ranking");
Binder.uid=12345;
denied(()->provider.call(SettingsProtocol.WRITE_APP_ORDER,"apps",order),"settings UI cannot spoof SystemUI ranking");
Binder.uid=10042;ShortcutSettingsClient.publishAppOrder(context,"b/B\\na/A");
Binder.uid=12345;
check("b/B\\na/A".equals(ShortcutSettingsClient.appOrder(context)),"app preview reads the cached same-user SystemUI ranking");
String modes="order:PINNED\\n--\\na/A\\n--\\nb/B";
check(Boolean.TRUE.equals(ShortcutSettingsClient.write(context,"apps",modes))
        && modes.equals(ShortcutSettingsClient.read(context,"apps")),"mode and both selections save atomically");
check(Boolean.TRUE.equals(ShortcutSettingsClient.write(context,ShortcutSettingsClient.CONTACTS,"contact"))
        && Boolean.TRUE.equals(ShortcutSettingsClient.write(context,ShortcutSettingsClient.MINI_PROGRAMS,"mini")),
        "both desktop shortcut categories can be saved");
Binder.uid=10042;
check("contact".equals(ShortcutSettingsClient.read(context,ShortcutSettingsClient.CONTACTS))
        && "mini".equals(ShortcutSettingsClient.read(context,ShortcutSettingsClient.MINI_PROGRAMS))
        && modes.equals(ShortcutSettingsClient.read(context,"apps")),
        "SystemUI reads independent category selections without modifying the applications order");
Binder.uid=10043;
check(provider.call(SettingsProtocol.CLAIM_CONTACT_IMPORT,"newContact",null)==null,"launcher cannot import before explicit arming");
denied(()->provider.call(SettingsProtocol.ARM_CONTACT_IMPORT,null,null),"launcher cannot arm import");
Binder.uid=12345;provider.call(SettingsProtocol.ARM_CONTACT_IMPORT,null,null);
Binder.uid=110043;denied(()->provider.call(SettingsProtocol.CLAIM_CONTACT_IMPORT,"newContact",null),"another user's launcher cannot claim an import");
Binder.uid=10043;Bundle claim=provider.call(SettingsProtocol.CLAIM_CONTACT_IMPORT,"newContact",null);
check(claim!=null && provider.call(SettingsProtocol.CLAIM_CONTACT_IMPORT,"differentContact",null)==null,"only the first shortcut can claim the armed import");
check(provider.call(SettingsProtocol.FINISH_CONTACT_IMPORT,"invalid",null)==null,"incorrect import token cannot write");
check(provider.call(SettingsProtocol.FINISH_CONTACT_IMPORT,claim.getString("token"),null).getBoolean(SettingsProtocol.EXTRA_SAVED)
        && "newContact".equals(DesktopContactShortcuts.retained)
        && provider.call(SettingsProtocol.FINISH_CONTACT_IMPORT,claim.getString("token"),null)==null,"authorized completion persists and requests retention once");
Binder.uid=12345;check("contact\\nnewContact".equals(ShortcutSettingsClient.read(context,ShortcutSettingsClient.CONTACTS)),"import preserves previous contacts");
provider.call(SettingsProtocol.ARM_CONTACT_IMPORT,null,null);
android.os.SystemClock.now+=120000;
Binder.uid=10043;check(provider.call(SettingsProtocol.CLAIM_CONTACT_IMPORT,"expired",null)==null,"unused import expires");
for(int i=0;i<2;i++){
 Binder.uid=12345;provider.call(SettingsProtocol.ARM_CONTACT_IMPORT,ShortcutSettingsClient.MINI_PROGRAMS,null);
 Binder.uid=10043;Bundle miniClaim=provider.call(SettingsProtocol.CLAIM_CONTACT_IMPORT,"newMini",null);
 check(provider.call(SettingsProtocol.FINISH_CONTACT_IMPORT,miniClaim.getString("token"),null).getBoolean(SettingsProtocol.EXTRA_SAVED),"mini program capture completes");
}
Binder.uid=12345;check("mini\\nnewMini".equals(ShortcutSettingsClient.read(context,ShortcutSettingsClient.MINI_PROGRAMS))
        && "contact\\nnewContact".equals(ShortcutSettingsClient.read(context,ShortcutSettingsClient.CONTACTS)),"repeat capture is deduplicated in the intended category");
check(ShortcutSettingsClient.remove(context,ShortcutSettingsClient.MINI_PROGRAMS,"newMini")
        && "mini".equals(ShortcutSettingsClient.read(context,ShortcutSettingsClient.MINI_PROGRAMS)),"delete removes only the chosen mini program");
provider.call(SettingsProtocol.ARM_CONTACT_IMPORT,ShortcutSettingsClient.MINI_PROGRAMS,null);
Binder.uid=10043;Bundle again=provider.call(SettingsProtocol.CLAIM_CONTACT_IMPORT,"newMini",null);
check(provider.call(SettingsProtocol.FINISH_CONTACT_IMPORT,again.getString("token"),null).getBoolean(SettingsProtocol.EXTRA_SAVED),"a deleted mini program can be imported again");
Binder.uid=12345;check(ShortcutSettingsClient.addSmsContact(context,"sms:MTIz:QQ","image").getBoolean(SettingsProtocol.EXTRA_SAVED)
        && ShortcutSettingsClient.addSmsContact(context,"sms:MTIz:Qg",null).getBoolean(SettingsProtocol.EXTRA_SAVED),"adding a renamed SMS contact replaces the same phone number");
check(!ShortcutSettingsClient.read(context,ShortcutSettingsClient.CONTACTS).contains("sms:MTIz:QQ")
        && "image".equals(ShortcutSettingsClient.contactAvatar(context,"sms:MTIz:Qg")),"dedup preserves the contact photo with the new label");
Binder.uid=10042;check(!ShortcutSettingsClient.remove(context,ShortcutSettingsClient.CONTACTS,"sms:MTIz:Qg"),"SystemUI cannot delete contacts");
Binder.uid=12345;check(ShortcutSettingsClient.remove(context,ShortcutSettingsClient.CONTACTS,"sms:MTIz:Qg")
        && ShortcutSettingsClient.contactAvatar(context,"sms:MTIz:Qg")==null,"deletion clears the thumbnail");
String twenty=java.util.stream.IntStream.range(0,20).mapToObj(n->"app"+n+"/Main").collect(java.util.stream.Collectors.joining("\\n"));
check(Boolean.TRUE.equals(ShortcutSettingsClient.write(context,"apps",twenty))
        && Boolean.FALSE.equals(ShortcutSettingsClient.write(context,"apps",twenty+"\\nexcess/Main")),"manual app cap is enforced when saving");
check(Boolean.TRUE.equals(ShortcutSettingsClient.write(context,"share",twenty))
        && Boolean.FALSE.equals(ShortcutSettingsClient.write(context,"share","order:PINNED\\n--\\n\\n--\\n"+twenty+"\\nexcess/Share")),"share pin cap is enforced when saving");
String five="one\\ntwo\\nthree\\nfour\\nfive";
check(Boolean.TRUE.equals(ShortcutSettingsClient.write(context,ShortcutSettingsClient.MINI_PROGRAMS,five))
        && provider.call(SettingsProtocol.ARM_CONTACT_IMPORT,ShortcutSettingsClient.MINI_PROGRAMS,null).getBoolean(SettingsProtocol.EXTRA_LIMIT_REACHED),"a full mini program category cannot arm another import");
check(Boolean.TRUE.equals(ShortcutSettingsClient.write(context,ShortcutSettingsClient.CONTACTS,five))
        && ShortcutSettingsClient.addSmsContact(context,"sms:MTIz:QQ",null).getBoolean(SettingsProtocol.EXTRA_LIMIT_REACHED),"a full contact category rejects new SMS entries");
System.out.println("Production shortcut settings checks="+checks+" passed");
}}''',
}
provider_source = (src / 'ContentInboxProvider.java').read_text(encoding='utf-8')
def member(signature):
    start = provider_source.index(signature)
    stop = provider_source.index('{', start) + 1
    depth = 1
    while depth:
        depth += (provider_source[stop] == '{') - (provider_source[stop] == '}')
        stop += 1
    return provider_source[start:stop]

provider_methods = '\n'.join(member(name) for name in [
    '    private synchronized Bundle desktopShortcutRows(',
    '    private void saveLiveDesktopShortcut(',
    '    private synchronized Bundle openDesktopShortcut(',
    '    private boolean isVerifiedWechatContact('])
files['io/github/zerohomers0/onesteplite/DesktopSnapshotRegression.java'] = '''
package io.github.zerohomers0.onesteplite;
import android.content.Context;
import android.os.Bundle;
import java.util.*;
class ShareTarget {static String wechatTextKey(String key){return key;}}
class EditorPasteCompat {
 static Bundle live;
 static Bundle lastOpen;
 static Bundle relay(Context c,String method,Bundle request){
  if(ContentProtocol.WECHAT_SHORTCUTS.equals(method))return live;
  Bundle result=new Bundle();
  if(ContentProtocol.RETAIN_DESKTOP_SHORTCUT.equals(method)){
   var rows=live.getParcelableArrayList("rows",Bundle.class);
   for(Bundle row:rows)if(request.getString("key").equals(row.getString("key")))
    result.putBundle(ContentProtocol.EXTRA_SHORTCUT_SNAPSHOT,row);
  }else{lastOpen=request;result.putBoolean("opened",request.getBundle(ContentProtocol.EXTRA_SHORTCUT_SNAPSHOT)!=null);}
  return result;
 }
}
public class DesktopSnapshotRegression {
 final Context context;
 final String contact="contact",other="desktop:other.app:shortcut";
 DesktopSnapshotRegression(Context context){this.context=context;}
 Context getContext(){return context;}
 boolean selectedDesktopShortcut(String key){return contact.equals(key)||other.equals(key);}
 boolean selectedDesktopShortcut(String key,String kind){return contact.equals(key);}
 __METHODS__
 static Bundle row(String key,String label){Bundle b=new Bundle();b.putString("key",key);b.putString("label",label);return b;}
 static void check(boolean result,String why){if(!result)throw new AssertionError(why);}
 public static void main(String[] args){
  Context context=new Context();var first=new DesktopSnapshotRegression(context);
  Bundle query=new Bundle();
  query.putStringArrayList("keys",new ArrayList<>(List.of(first.contact,first.other)));
  EditorPasteCompat.live=new Bundle();
  EditorPasteCompat.live.putParcelableArrayList("rows",new ArrayList<>(List.of(row(first.contact,"Contact"),row(first.other,"Shortcut"))));
  first.desktopShortcutRows(query);
  EditorPasteCompat.live=null;
  var restarted=new DesktopSnapshotRegression(context);
  var rows=restarted.desktopShortcutRows(query).getParcelableArrayList("rows",Bundle.class);
  check(rows.size()==2 && "Shortcut".equals(rows.get(1).getString("label")),"desktop deletion leaves both imported entries visible");
  Bundle request=row(first.other,"");request.putBundle(ContentProtocol.EXTRA_SHORTCUT_SNAPSHOT,row(first.other,"Injected"));
  check(restarted.openDesktopShortcut(request).getBoolean("opened")
    && "Shortcut".equals(EditorPasteCompat.lastOpen.getBundle(ContentProtocol.EXTRA_SHORTCUT_SNAPSHOT).getString("label")),
    "open uses the privately saved record and discards caller-supplied snapshots");
  request.putString(ContentProtocol.EXTRA_WECHAT_TEXT,"message");
  check(restarted.openDesktopShortcut(request)==null,"generic shortcuts cannot receive WeChat text");
  request=row(first.contact,"");request.putString(ContentProtocol.EXTRA_WECHAT_TEXT,"message");
  check(restarted.openDesktopShortcut(request).getBoolean("opened")
    && "message".equals(EditorPasteCompat.lastOpen.getString(ContentProtocol.EXTRA_WECHAT_TEXT)),"WeChat text uses the same saved record");
  System.out.println("Desktop shortcut snapshot routing checks=4 passed");
 }
}
'''.replace('__METHODS__',provider_methods)
paths = []
for name, body in files.items():
    path = out / name
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(body, encoding='utf-8')
    paths.append(str(path))
paths += [str(src / 'WorkspaceSettingsProvider.java'), str(src / 'ShortcutSettingsStore.java'), str(src / 'WorkspaceContract.java'), str(src / 'Actions.java'), str(src / 'ProtocolVersion.java'), str(src / 'SettingsProtocol.java'),
          str(src / 'ShortcutSettingsClient.java'), str(src / 'QuickAppOrder.java'),str(src / 'ContentProtocol.java')]
jdk = Path(os.environ['ONESTEPLITE_JAVA_BIN'])
subprocess.run([str(jdk / 'javac.exe'), '-encoding', 'UTF-8', '--release', '17', '-d', str(out), *paths], check=True)
subprocess.run([str(jdk / 'java.exe'), '-cp', str(out), 'io.github.zerohomers0.onesteplite.ShortcutSettingsRegression'], check=True)
subprocess.run([str(jdk / 'java.exe'), '-cp', str(out), 'io.github.zerohomers0.onesteplite.DesktopSnapshotRegression'], check=True)
