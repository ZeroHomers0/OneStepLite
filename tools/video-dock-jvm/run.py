"""Run the actual system-server video docking controller against native-surface ownership fixtures."""
import ast,os,subprocess,sys
from pathlib import Path
import sys as _sys, pathlib as _pathlib; _sys.path.insert(0, str(_pathlib.Path(__file__).resolve().parents[1])); from source_paths import package_dir
root=Path(__file__).resolve().parents[2];src=package_dir(root);out=Path(sys.argv[1]);out.mkdir(parents=True,exist_ok=True)
tree=ast.parse((root/'tools/desktop-route-jvm/run.py').read_text(encoding='utf-8-sig'))
shared=next(ast.literal_eval(n.value) for n in tree.body if isinstance(n,ast.Assign) and any(isinstance(t,ast.Name) and t.id=='files' for t in n.targets))
files={k:v for k,v in shared.items() if k in ['android/graphics/Rect.java','android/Manifest.java']}
files['android/graphics/Rect.java']=files['android/graphics/Rect.java'].replace('public int width()', 'public Rect(Rect r){this(r.left,r.top,r.right,r.bottom);}public int width()')
files.update({
'android/os/SystemClock.java':'package android.os;public class SystemClock {public static long now;public static long uptimeMillis(){return now;}}',
'android/os/Process.java':'package android.os;public class Process {public static int myPid(){return 1;}}',
'android/graphics/Point.java':'package android.graphics;public class Point {public int x,y;public Point(){}public Point(Point p){x=p.x;y=p.y;}public void offset(int dx,int dy){x+=dx;y+=dy;}}',
'android/os/RemoteException.java':'package android.os;public class RemoteException extends Exception {}',
'android/os/Parcelable.java':'package android.os;public interface Parcelable {}',
'android/os/IBinder.java':'''package android.os;public interface IBinder {int FIRST_CALL_TRANSACTION=1;boolean isBinderAlive();void linkToDeath(DeathRecipient d,int f)throws RemoteException;boolean unlinkToDeath(DeathRecipient d,int f);boolean transact(int c,Parcel d,Parcel r,int f)throws RemoteException;interface DeathRecipient{void binderDied();}}''',
'android/os/Binder.java':'''package android.os;public class Binder implements IBinder {public boolean alive=true;public static int uid=1000;public DeathRecipient death;public static int getCallingUid(){return uid;}public boolean isBinderAlive(){return alive;}public void linkToDeath(DeathRecipient d,int f)throws RemoteException{if(!alive)throw new RemoteException();death=d;}public boolean unlinkToDeath(DeathRecipient d,int f){death=null;return true;}protected boolean onTransact(int c,Parcel d,Parcel r,int f)throws RemoteException{return false;}public boolean transact(int c,Parcel d,Parcel r,int f)throws RemoteException{return onTransact(c,d,r,f);}}''',
'android/os/Parcel.java':'''package android.os;public class Parcel {String descriptor;IBinder binder;public static Parcel obtain(){return new Parcel();}public void writeInterfaceToken(String s){descriptor=s;}public void enforceInterface(String s){if(!s.equals(descriptor))throw new SecurityException();}public void writeStrongBinder(IBinder b){binder=b;}public IBinder readStrongBinder(){return binder;}public void writeNoException(){}public void readException(){}public void recycle(){}}''',
'android/os/Bundle.java':'''package android.os;import java.util.*;public class Bundle {public Map<String,Object> values=new HashMap<>();public void putBinder(String k,IBinder v){values.put(k,v);}public IBinder getBinder(String k){return (IBinder)values.get(k);}}''',
'android/os/HandlerThread.java':'package android.os;public class HandlerThread {public HandlerThread(String n){}public void start(){}public Object getLooper(){return this;}}',
'android/os/Handler.java':'''package android.os;import java.util.*;public class Handler {public long lastDelay;public List<Runnable> pending=new ArrayList<>(),delayed=new ArrayList<>();public Handler(Object l){}public boolean post(Runnable r){pending.add(r);return true;}public void removeCallbacks(Runnable r){pending.removeIf(x->x==r);delayed.removeIf(x->x==r);}public boolean postDelayed(Runnable r,long ms){lastDelay=ms;delayed.add(r);return true;}public void drain(){var work=new ArrayList<>(pending);pending.clear();for(var r:work)r.run();}}''',
'android/app/PendingIntent.java':'package android.app;public class PendingIntent {public String pkg="com.android.systemui";public int uid=1000;public String getCreatorPackage(){return pkg;}public int getCreatorUid(){return uid;}}',
'android/content/Intent.java':'''package android.content;import android.os.*;public class Intent {public String action,pkg;public Bundle extras=new Bundle();public Intent(String a){action=a;}public String getAction(){return action;}public Intent setPackage(String p){pkg=p;return this;}public Intent putExtra(String k,Object v){extras.values.put(k,v);return this;}public <T>T getParcelableExtra(String k,Class<T> c){return c.cast(extras.values.get(k));}public Bundle getExtras(){return extras;}public Bundle getBundleExtra(String k){return (Bundle)extras.values.get(k);}public String getStringExtra(String k){return (String)extras.values.get(k);}public long getLongExtra(String k,long d){Object v=extras.values.get(k);return v==null?d:((Number)v).longValue();}public int getIntExtra(String k,int d){Object v=extras.values.get(k);return v==null?d:((Number)v).intValue();}public boolean getBooleanExtra(String k,boolean d){Object v=extras.values.get(k);return v==null?d:(Boolean)v;}}''',
'android/content/IntentFilter.java':'package android.content;public class IntentFilter {public IntentFilter(String s){}public void addAction(String s){}}',
'android/content/BroadcastReceiver.java':'package android.content;public abstract class BroadcastReceiver {public abstract void onReceive(Context c,Intent i);}',
'android/content/pm/ApplicationInfo.java':'package android.content.pm;public class ApplicationInfo {public static final int CATEGORY_VIDEO=2;public int category=2,uid=1000;}',
'android/content/pm/PackageManager.java':'package android.content.pm;public class PackageManager {public ApplicationInfo getApplicationInfo(String p,int f){return new ApplicationInfo();}}',
'android/content/Context.java':'''package android.content;import java.util.*;import android.os.*;import android.media.session.*;import android.content.pm.*;public class Context {public static final int RECEIVER_EXPORTED=2;public BroadcastReceiver receiver;public List<Intent> sent=new ArrayList<>();public MediaSessionManager media=new MediaSessionManager();public PackageManager pm=new PackageManager();public void registerReceiver(BroadcastReceiver r,IntentFilter f,String p,Handler h,int flags){receiver=r;}public void sendBroadcast(Intent i,String permission){sent.add(i);}public <T>T getSystemService(Class<T> c){return c.cast(media);}public PackageManager getPackageManager(){return pm;}}''',
'android/media/session/PlaybackState.java':'package android.media.session;public class PlaybackState {public static final int STATE_PLAYING=3;public int state=3;public int getState(){return state;}}',
'android/media/session/MediaSession.java':'package android.media.session;public class MediaSession {public static class Token {}}',
'android/media/session/MediaController.java':'''package android.media.session;public class MediaController {public static class Callback {public void onPlaybackStateChanged(PlaybackState s){}public void onSessionDestroyed(){}}public Callback callback;public int registers,unregisters;public MediaSession.Token token=new MediaSession.Token();public MediaSession.Token getSessionToken(){return token;}public void registerCallback(Callback c,android.os.Handler h){callback=c;registers++;}public void unregisterCallback(Callback c){if(callback==c)callback=null;unregisters++;}public String pkg="tv.danmaku.bili";public PlaybackState state=new PlaybackState();public String getPackageName(){return pkg;}public PlaybackState getPlaybackState(){return state;}public Transport getTransportControls(){return new Transport();}public class Transport {public void play(){state.state=3;}public void pause(){state.state=2;}}}''',
'android/media/session/MediaSessionManager.java':'package android.media.session;import java.util.*;public class MediaSessionManager {public interface OnActiveSessionsChangedListener {void onActiveSessionsChanged(List<MediaController> c);}public OnActiveSessionsChangedListener listener;public int adds,removes,queries;public boolean fail;public List<MediaController> players=new ArrayList<>();public void addOnActiveSessionsChangedListener(OnActiveSessionsChangedListener l,Object c,android.os.Handler h){if(fail)throw new IllegalStateException();listener=l;adds++;}public void removeOnActiveSessionsChangedListener(OnActiveSessionsChangedListener l){if(listener==l)listener=null;removes++;}public List<MediaController> getActiveSessions(Object c){queries++;return players;}}',
'android/view/WindowManager.java':'''package android.view;import android.graphics.Rect;public class WindowManager {public static class LayoutParams {public static final int FLAG_SECURE=8192,TYPE_APPLICATION_OVERLAY=2038;public int flags,type=2038;public String packageName="tv.danmaku.bili";public Rect surfaceInsets=new Rect(0,0,0,0);}}''',
'android/view/SurfaceControl.java':'''package android.view;import android.graphics.*;public class SurfaceControl implements android.os.Parcelable {public SurfaceControl parent;public boolean valid=true;public int layer=42;public float scale=1,x,y;public Rect crop;public int input;public boolean isValid(){return valid;}public void release(){}public static class Builder {SurfaceControl parent;public Builder(){}public Builder setName(String n){return this;}public Builder setContainerLayer(){return this;}public Builder setParent(SurfaceControl p){parent=p;return this;}public SurfaceControl build(){SurfaceControl s=new SurfaceControl();s.parent=parent;return s;}}public static class Transaction {public int applies,writes;public Transaction reparent(SurfaceControl s,SurfaceControl p){s.parent=p;return this;}public Transaction setLayer(SurfaceControl s,int l){s.layer=l;return this;}public Transaction setMatrix(SurfaceControl s,float a,float b,float c,float d){if(a!=d||b!=0||c!=0)throw new AssertionError("distorted video");s.scale=a;return this;}public Transaction setPosition(SurfaceControl s,float x,float y){s.x=x;s.y=y;return this;}public Transaction setWindowCrop(SurfaceControl s,Rect r){writes++;s.crop=r;return this;}public Transaction show(SurfaceControl s){return this;}public Transaction remove(SurfaceControl s){s.valid=false;return this;}public void apply(){applies++;}public void setInputWindowInfo(SurfaceControl s,Object h){try{var f=h.getClass().getDeclaredField("inputConfig");f.setAccessible(true);s.input=f.getInt(h);}catch(Exception e){throw new RuntimeException(e);}}}}''',
'de/robv/android/xposed/XposedHelpers.java':'''package de.robv.android.xposed;public class XposedHelpers {public static Object getObjectField(Object o,String n){try{var f=o.getClass().getDeclaredField(n);f.setAccessible(true);return f.get(o);}catch(Exception e){throw new RuntimeException(e);}}public static void setIntField(Object o,String n,int v){try{var f=o.getClass().getDeclaredField(n);f.setAccessible(true);f.setInt(o,v);}catch(Exception e){throw new RuntimeException(e);}}public static Class<?> findClass(String n,ClassLoader l){return Object.class;}public static Object callMethod(Object o,String n,Object...args){try{for(var m:o.getClass().getDeclaredMethods())if(m.getName().equals(n)&&m.getParameterCount()==args.length){m.setAccessible(true);return m.invoke(o,args);}throw new NoSuchMethodException(n);}catch(Exception e){throw new RuntimeException(e);}}}''',
'de/robv/android/xposed/XC_MethodHook.java':'''package de.robv.android.xposed;public class XC_MethodHook {public static class Unhook {}protected void afterHookedMethod(MethodHookParam p){}public static class MethodHookParam {public Object[] args;public Object thisObject;public boolean hasThrowable(){return false;}}}''',
'android/util/Log.java':'package android.util;public class Log {public static final int INFO=4,WARN=5,ERROR=6;public static int i(String t,String m){return 0;}public static int w(String t,String m,Throwable e){return 0;}public static int e(String t,String m,Throwable e){return 0;}}',
'de/robv/android/xposed/XposedBridge.java':'package de.robv.android.xposed;public class XposedBridge {public static java.util.Set<XC_MethodHook.Unhook> hookAllMethods(Class<?> c,String n,XC_MethodHook h){return java.util.Set.of(new XC_MethodHook.Unhook());}public static void log(String s){}}',
'io/github/zerohomers0/onesteplite/EntryGuard.java':'package io.github.zerohomers0.onesteplite;public class EntryGuard {static boolean allowed=true;static boolean canOpen(Object c){return allowed;}}',
'io/github/zerohomers0/onesteplite/VideoDockRegression.java':'''package io.github.zerohomers0.onesteplite;
import android.content.*;import android.os.*;import android.app.*;import android.graphics.*;import android.view.*;import android.media.session.*;import java.util.*;import java.util.function.*;
public class VideoDockRegression {
 static int checks;static void check(boolean b,String m){checks++;if(!b)throw new AssertionError(m);}
 static Object field(Object o,String n)throws Exception{var f=o.getClass().getDeclaredField(n);f.setAccessible(true);return f.get(o);}
 static Object invoke(Object o,String n,Object...a)throws Exception{for(var m:o.getClass().getDeclaredMethods())if(m.getName().equals(n)&&m.getParameterCount()==a.length){m.setAccessible(true);return m.invoke(o,a);}throw new NoSuchMethodException(n);}
 static class Handle {int inputConfig=0;}static class Wrapper {Handle mHandle=new Handle();}
 static class Window {WindowManager.LayoutParams mAttrs=new WindowManager.LayoutParams();Wrapper mInputWindowHandle=new Wrapper();SurfaceControl surface=new SurfaceControl(),parent=new SurfaceControl();Point mLastSurfacePosition=new Point();int mLastLayer=42;boolean visible=true,transition;Rect frame=new Rect(50,80,370,260);
  boolean isVisible(){return visible;}boolean isVisibleRequested(){return visible;}Object getSurfaceControl(){return surface;}Object getParentSurfaceControl(){return parent;}Rect getFrame(){return frame;}boolean inTransition(){return transition;}Object getAnimationLeash(){return null;}void getRelativePosition(Point out){out.x=mLastSurfacePosition.x;out.y=mLastSurfacePosition.y;}void transformSurfaceInsetsPosition(Point p,Rect r){p.x=r.left;p.y=r.top;}}
 static class Task {int mode=2,mLastLayer=42;boolean visible=true,transition;Window window=new Window();SurfaceControl surface=new SurfaceControl(),parent=new SurfaceControl();Point mLastSurfacePosition=new Point();Rect rect=new Rect(600,500,920,680);
  Task(){window.mAttrs.type=1;surface.parent=parent;surface.scale=.92f;}
  int getWindowingMode(){return mode;}boolean isVisible(){return visible;}boolean isVisibleRequested(){return visible;}Object getSurfaceControl(){return surface;}Object getParentSurfaceControl(){return parent;}Rect getBounds(){return rect;}boolean inTransition(){return transition;}Object getAnimationLeash(){return null;}void forAllWindows(Consumer<Object> c,boolean top){c.accept(window);}}
 static class Monitor {int updates;void setUpdateInputWindowsNeededLw(){updates++;}void updateInputWindowsLw(boolean force){updates++;}}
 static class Display {List<Task> tasks=new ArrayList<>();List<Window> windows=new ArrayList<>();SurfaceControl.Transaction tx=new SurfaceControl.Transaction();Monitor mInputMonitor=new Monitor();void forAllTasks(Consumer<Object> c,boolean top){for(Task t:tasks)c.accept(t);}void forAllWindows(Consumer<Object> c,boolean top){for(Window w:windows)c.accept(w);}Object getPendingTransaction(){return tx;}void scheduleAnimation(){}Object getInputMonitor(){return mInputMonitor;}}
 static class Root {Display display=new Display();Object getDisplayContent(int id){return display;}}static class Wms {Object mGlobalLock=new Object();Root mRoot=new Root();}
 Wms wms=new Wms();Context context=new Context();Binder owner=new Binder();SurfaceControl host=new SurfaceControl();VideoDock dock;long seq=1;
 VideoDockRegression()throws Exception{var c=VideoDock.class.getDeclaredConstructors()[0];c.setAccessible(true);dock=(VideoDock)c.newInstance(wms,context,getClass().getClassLoader());}
 Intent message(String action){return new Intent(action).putExtra("owner",owner).putExtra("identity",new PendingIntent());}
 void open(){context.receiver.onReceive(context,message(VideoDock.HOST).putExtra("sequence",seq++).putExtra("surface",host).putExtra("width",1080).putExtra("height",600).putExtra("active",true));}
 void prepare()throws Exception{synchronized(wms.mGlobalLock){invoke(dock,"prepare");}}
 void frame()throws Exception{
  synchronized(wms.mGlobalLock){
   var frame=VideoDock.class.getDeclaredField("preparingFrame");frame.setAccessible(true);frame.setBoolean(dock,true);
   try{invoke(dock,"prepare");}finally{frame.setBoolean(dock,false);}
  }
 }
 boolean embedded()throws Exception{return field(dock,"source")!=null;}
 void command(String cmd)throws Exception{context.receiver.onReceive(context,message(VideoDock.COMMAND).putExtra("command",cmd).putExtra("source",(Long)field(dock,"sourceId")));}
 public static void main(String[]args)throws Exception{
  var discovery=new VideoDockRegression();discovery.open();
  discovery.wms.mRoot.display.tasks.add(new Task());discovery.frame();
  check(!discovery.embedded(),"empty discovery is not repeated on the next surface pass");
  android.os.SystemClock.now+=500;discovery.frame();
  check(discovery.embedded(),"a new source is discovered after the retry interval");
  int stableWrites=discovery.wms.mRoot.display.tx.writes;android.os.SystemClock.now+=100;discovery.frame();
  check(discovery.wms.mRoot.display.tx.writes==stableWrites,"unchanged video frame avoids duplicate Surface writes");
  android.os.SystemClock.now+=250;discovery.frame();
  check(discovery.wms.mRoot.display.tx.writes>stableWrites,"video geometry refreshes after the dedupe window");
  EntryGuard.allowed=false;discovery.frame();
  check(!discovery.embedded(),"an owned source still returns immediately on lock");
  EntryGuard.allowed=true;discovery.open();
  check(discovery.embedded(),"a host event discovers immediately during the frame cooldown");
  var media=new VideoDockRegression();var player=new MediaController();media.context.media.players.add(player);media.open();
  Handler worker=(Handler)field(media.dock,"handler");worker.drain();
  check(media.context.media.adds==1&&player.registers==1&&worker.lastDelay==30000L,"media observers replace fast polling with a 30 second watchdog");
  Runnable stablePoll=(Runnable)field(media.dock,"poll");
  stablePoll.run();stablePoll.run();stablePoll.run();
  check(worker.lastDelay==60000L,"stable media callbacks relax the watchdog to 60 seconds");
  int queries=media.context.media.queries;media.open();worker.drain();check(media.context.media.queries==queries,"geometry renewal does not enumerate sessions again");
  Runnable playback=(Runnable)field(media.dock,"playbackRefresh");
  player.state.state=2;for(int i=0;i<5;i++)player.callback.onPlaybackStateChanged(player.state);
  check(Collections.frequency(worker.delayed,playback)==1&&worker.lastDelay==40L,"playback callbacks share one short refresh");
  worker.delayed.remove(playback);playback.run();
  check(((Map<?,?>)field(media.dock,"playStates")).get(player.pkg).equals(2)&&media.context.media.queries==queries,"playback callback updates state without session enumeration");
  var second=new MediaController();media.context.media.listener.onActiveSessionsChanged(List.of(second));
  check(player.unregisters==1&&second.registers==1,"session replacement unregisters the retired controller");
  second.callback.onPlaybackStateChanged(second.state);
  media.context.receiver.onReceive(media.context,media.message(VideoDock.HOST).putExtra("sequence",media.seq++).putExtra("active",false));
  worker.drain();check(media.context.media.removes==1&&second.unregisters==1&&worker.delayed.isEmpty(),"hidden host unregisters observers and cancels its watchdog");
  media.open();worker.drain();check(media.context.media.adds==2,"reopening subscribes again");
  var fallback=new VideoDockRegression();fallback.context.media.fail=true;fallback.open();Handler fallbackWorker=(Handler)field(fallback.dock,"handler");fallbackWorker.drain();
  check(fallbackWorker.lastDelay==2000L,"unsupported callbacks retain bounded recovery polling");
  Runnable fallbackPoll=(Runnable)field(fallback.dock,"poll");
  fallbackPoll.run();check(fallbackWorker.lastDelay==4000L,"failed media callbacks back off after the first retry");
  fallbackPoll.run();check(fallbackWorker.lastDelay==8000L,"failed media callbacks continue backing off");
  fallbackPoll.run();fallbackPoll.run();check(fallbackWorker.lastDelay==10000L,"failed media callback polling stops at ten seconds");
  var h=new VideoDockRegression();var t=new Task();h.wms.mRoot.display.tasks.add(t);h.open();check(h.embedded(),"native PiP accepted");check(t.mode==2&&t.rect.equals(new Rect(600,500,920,680)),"source task mode and logical bounds unchanged");check(t.surface.scale==.92f,"native source matrix unchanged");check(t.surface.parent!=t.parent&&t.surface.parent.parent==h.host,"original video reparented only beneath temporary dock");
  h.command("release");check(!h.embedded()&&t.surface.parent==t.parent&&t.surface.layer==42,"native ownership and layer restored");h.prepare();check(!h.embedded(),"explicit return does not immediately recapture same PiP");
  for(int gate=0;gate<6;gate++){h=new VideoDockRegression();t=new Task();h.wms.mRoot.display.tasks.add(t);switch(gate){case 0:t.mode=1;break;case 1:t.mode=6;break;case 2:t.window.mAttrs.flags=8192;break;case 3:t.visible=false;break;case 4:t.transition=true;break;case 5:EntryGuard.allowed=false;break;}h.open();check(!h.embedded()&&t.surface.parent==t.parent,"ineligible/secure/locked source never moved "+gate);EntryGuard.allowed=true;}
  h=new VideoDockRegression();t=new Task();h.wms.mRoot.display.tasks.add(t);h.open();t.visible=false;h.prepare();check(!h.embedded()&&t.surface.parent==t.parent,"video disappearance restores header ownership");
  h=new VideoDockRegression();t=new Task();h.wms.mRoot.display.tasks.add(t);h.open();EntryGuard.allowed=false;h.prepare();check(!h.embedded()&&t.surface.parent==t.parent,"physical lock releases source before hiding carrier");EntryGuard.allowed=true;
  h=new VideoDockRegression();t=new Task();h.wms.mRoot.display.tasks.add(t);h.open();IBinder token=(IBinder)field(h.dock,"releaseToken");Parcel data=Parcel.obtain();data.writeInterfaceToken("io.github.zerohomers0.onesteplite.VideoRelease");data.writeStrongBinder(h.owner);token.transact(1,data,Parcel.obtain(),0);check(!h.embedded()&&t.surface.parent==t.parent&&h.wms.mRoot.display.tx.applies==1,"synchronous release queues reparent before UI Surface destruction");
  h=new VideoDockRegression();t=new Task();h.wms.mRoot.display.tasks.add(t);h.open();token=(IBinder)field(h.dock,"releaseToken");data=Parcel.obtain();data.writeInterfaceToken("io.github.zerohomers0.onesteplite.VideoRelease");data.writeStrongBinder(new Binder());try{token.transact(1,data,Parcel.obtain(),0);throw new AssertionError("foreign owner released video");}catch(SecurityException expected){}check(h.embedded(),"foreign session cannot release current video");
  h=new VideoDockRegression();t=new Task();h.wms.mRoot.display.tasks.add(t);h.open();SurfaceControl nativeParent=t.parent;t.parent=null;EntryGuard.allowed=false;h.prepare();check(h.embedded()&&t.surface.parent.valid,"missing native parent retains video ownership for retry");
  check(t.surface.parent.parent==null,"pending video return survives removal of the remote host");
  t.parent=nativeParent;((Runnable)field(h.dock,"returnRetry")).run();check(!h.embedded()&&t.surface.parent==nativeParent,"native parent recovery completes deferred return without another WM frame");EntryGuard.allowed=true;
  h=new VideoDockRegression();t=new Task();h.wms.mRoot.display.tasks.add(t);h.open();Binder oldOwner=h.owner;IBinder oldRelease=(IBinder)field(h.dock,"releaseToken");
  h.owner=new Binder();h.host=new SurfaceControl();h.open();SurfaceControl newDock=t.surface.parent;
  Parcel late=Parcel.obtain();late.writeInterfaceToken("io.github.zerohomers0.onesteplite.VideoRelease");late.writeStrongBinder(oldOwner);oldRelease.transact(1,late,Parcel.obtain(),0);
  check(h.embedded()&&t.surface.parent==newDock&&newDock.parent==h.host,"old return acknowledgement must not release a newer capture");
  h=new VideoDockRegression();var w=new Window();w.surface.parent=w.parent;h.wms.mRoot.display.windows.add(w);h.open();check(h.embedded(),"native application video overlay accepted");
  SurfaceControl wrapper=w.surface.parent;float fitted=wrapper.scale;h.command("fill");
  check(wrapper.scale>fitted&&h.host.crop.equals(new Rect(0,0,1080,600)),"fill preserves aspect ratio and crops at the owned host boundary");
  h.command("fit");check(wrapper.scale==fitted,"fit restores complete source visibility");
  h.command("release");check(w.surface.parent==w.parent,"video overlay returned without changing app window bounds");
  h=new VideoDockRegression();t=new Task();h.wms.mRoot.display.tasks.add(t);h.open();h.context.media.players.add(new MediaController());((Runnable)field(h.dock,"poll")).run();h.command("toggle");check(h.context.media.players.get(0).state.state==2,"host video pause uses source media session");
  Handle input=t.window.mInputWindowHandle.mHandle;SurfaceControl inputSurface=new SurfaceControl();var suppress=VideoDock.class.getDeclaredMethod("suppress",Object.class,Object.class,Object.class);suppress.setAccessible(true);suppress.invoke(null,h.wms.mRoot.display.tx,inputSurface,input);check(input.inputConfig==0&&(inputSurface.input&8)!=0,"native hit region suppressed without permanently mutating input handle");
  ((Map<Object,Object>)field(h.dock,"suppressedSurfaces")).put(input,inputSurface);
  h.owner.alive=false;h.prepare();check(!h.embedded()&&t.surface.parent==t.parent,"Host death cannot strand native video under dead carrier");check(inputSurface.input==0&&((Map<?,?>)field(h.dock,"suppressedSurfaces")).isEmpty(),"return resubmits original native input metadata even when WM wrapper is clean");
  h=new VideoDockRegression();t=new Task();h.wms.mRoot.display.tasks.add(t);Intent attack=h.message(VideoDock.HOST).putExtra("sequence",1).putExtra("surface",h.host).putExtra("width",1080).putExtra("height",600).putExtra("active",true);PendingIntent forged=new PendingIntent();forged.pkg="untrusted";attack.putExtra("identity",forged);h.context.receiver.onReceive(h.context,attack);check(!h.embedded(),"untrusted sender cannot dock surfaces");
  System.out.println("Production native video-only docking: "+checks+" checks passed");
 }
}'''
})
for name,body in files.items():
 p=out/name;p.parent.mkdir(parents=True,exist_ok=True);p.write_text(body,encoding='utf-8')
assert 'setWindowingMode' not in (src/'VideoDock.java').read_text(encoding='utf-8')
assert 'setScreenSizeDp' not in (src/'VideoDock.java').read_text(encoding='utf-8')
jdk=Path(os.environ['ONESTEPLITE_JAVA_BIN']);subprocess.run([str(jdk/'javac.exe'),'-encoding','UTF-8','--release','17','-d',str(out),*[str(out/n) for n in files],str(src/'VideoDock.java'),str(src/'Actions.java'),str(src/'Packages.java'),str(src/'Tags.java'),str(src/'PlaybackStateRefreshPolicy.java'),str(src/'WorkspaceRuntimeCounters.java'),str(src/'RoutineLog.java'),str(src/'ModuleLog.java'),str(src/'DiagnosticsProtocol.java'),str(src/'DiagnosticEvent.java'),str(src/'DiagnosticSnapshot.java'),str(src/'DiagnosticJournal.java'),str(src/'DiagnosticRuntime.java'),str(src/'DiagnosticLogSignals.java')],check=True)
subprocess.run([str(jdk/'java.exe'),'-cp',str(out),'io.github.zerohomers0.onesteplite.VideoDockRegression'],check=True)
