'''Focused admission and real-hook scope checks; no Android device needed.'''
import os
import sys as _sys, pathlib as _pathlib; _sys.path.insert(0, str(_pathlib.Path(__file__).resolve().parents[1])); from source_paths import package_dir
from pathlib import Path
import subprocess, tempfile

root = Path(__file__).resolve().parents[2]
jdk = Path(os.environ["ONESTEPLITE_JAVA_BIN"])
sources = {
'android/os/Build.java': '''package android.os;
public class Build { public static class VERSION { public static String INCREMENTAL; } }''',
'android/graphics/Rect.java': '''package android.graphics;
public class Rect {
 public int left,top,right,bottom;
 public Rect(int l,int t,int r,int b){left=l;top=t;right=r;bottom=b;}
 public boolean contains(int x,int y){return x>=left&&x<right&&y>=top&&y<bottom;}
}''',
'android/view/InputDevice.java': '''package android.view;
public class InputDevice { public static final int SOURCE_TOUCHSCREEN=4098; }''',
'android/view/MotionEvent.java': '''package android.view;
public class MotionEvent {
 public static final int ACTION_DOWN=0,ACTION_UP=1,ACTION_CANCEL=3;
 public float x,y,rawX,rawY; public int display,action=2,source=InputDevice.SOURCE_TOUCHSCREEN;
 public boolean recycled;
 public MotionEvent(float x,float y,float rx,float ry,int d){this.x=x;this.y=y;rawX=rx;rawY=ry;display=d;}
 public static MotionEvent obtain(MotionEvent e){MotionEvent v=new MotionEvent(e.x,e.y,e.rawX,e.rawY,e.display);v.action=e.action;v.source=e.source;return v;}
 public float getX(){return x;} public float getY(){return y;}
 public float getRawX(){return rawX;} public float getRawY(){return rawY;}
 public int getDisplayId(){return display;} public int getActionMasked(){return action;}
 public boolean isFromSource(int s){return source==s;}
 public void offsetLocation(float dx,float dy){x+=dx;y+=dy;rawX+=dx;rawY+=dy;}
 public void scale(float f){x*=f;y*=f;rawX*=f;rawY*=f;}
 public void recycle(){recycled=true;}
}''',
'de/robv/android/xposed/XC_MethodHook.java': '''package de.robv.android.xposed;
public class XC_MethodHook {
 public static class MethodHookParam {
  public Object[] args; public Throwable throwable;
  private final java.util.Map<String,Object> extras=new java.util.HashMap<>();
  public MethodHookParam(Object... a){args=a;}
  public void setObjectExtra(String k,Object v){extras.put(k,v);}
  public Object getObjectExtra(String k){return extras.get(k);}
 }
 protected void beforeHookedMethod(MethodHookParam p) throws Throwable{}
 protected void afterHookedMethod(MethodHookParam p) throws Throwable{}
 public void before(MethodHookParam p)throws Throwable{beforeHookedMethod(p);}
 public void after(MethodHookParam p)throws Throwable{afterHookedMethod(p);}
}''',
'de/robv/android/xposed/XposedBridge.java': '''package de.robv.android.xposed;
public class XposedBridge {
 public static final java.util.Map<String,XC_MethodHook> hooks=new java.util.HashMap<>();
 public static void hookAllMethods(Class<?> c,String n,XC_MethodHook h){hooks.put(c.getName()+"#"+n,h);}
 public static void log(String s){if(s.contains("unavailable"))throw new AssertionError(s);}
}''',
'de/robv/android/xposed/XposedHelpers.java': '''package de.robv.android.xposed;
import io.github.zerohomers0.onesteplite.NativeFreeformCoordinatesTest;
public class XposedHelpers {
 public static Class<?> findClass(String n,ClassLoader cl){
  if(n.endsWith("MiuiFreeformModeTouchState"))return NativeFreeformCoordinatesTest.FakeTouchState.class;
  if(n.endsWith("MultiTaskingVelocityMonitor"))return NativeFreeformCoordinatesTest.FakeVelocity.class;
  if(n.endsWith("MiuiFreeformModeGestureHandler"))return NativeFreeformCoordinatesTest.FakeHandler.class;
  throw new AssertionError(n);
 }
 public static void findAndHookMethod(Class<?> c,String n,Object... a){XposedBridge.hooks.put(c.getName()+"#"+n,(XC_MethodHook)a[a.length-1]);}
 public static Object callMethod(Object o,String n,Object... a){try{for(var m:o.getClass().getMethods())if(m.getName().equals(n)&&m.getParameterCount()==a.length)return m.invoke(o,a);throw new NoSuchMethodException(n);}catch(Exception e){throw new RuntimeException(e);}}
}''',
'io/github/zerohomers0/onesteplite/WorkspaceWindowLayout.java': '''package io.github.zerohomers0.onesteplite;
public class WorkspaceWindowLayout {
 public static float[] transform; public static android.graphics.Rect bounds;
 public static float[] activeMainTransform(){return transform;}
 public static android.graphics.Rect activeMainBounds(){return bounds;}
}''',
'io/github/zerohomers0/onesteplite/NativeFreeformCoordinatesTest.java': '''package io.github.zerohomers0.onesteplite;
import android.view.MotionEvent;
import de.robv.android.xposed.*;
import de.robv.android.xposed.XC_MethodHook.MethodHookParam;
public class NativeFreeformCoordinatesTest {
 static int checks;
 static XC_MethodHook touch,velocity,handler;
 public static class FakeTouchState{}
 public static class FakeVelocity{}
 public static class FakeHandler{}
 static String key(Class<?> c,String n){return c.getName()+"#"+n;}
 static void check(boolean v,String why){checks++;if(!v)throw new AssertionError(why);}
 static void sample(float x,float y)throws Throwable{
  MethodHookParam p=new MethodHookParam((Object)new float[]{747,771});velocity.before(p);
  float[] a=(float[])p.args[0];if(a[0]!=x||a[1]!=y)throw new AssertionError("velocity space or scope leaked");checks++;
 }
 public static void main(String[] args)throws Throwable{
  ClassLoader loader=NativeFreeformCoordinatesTest.class.getClassLoader();
  android.os.Build.VERSION.INCREMENTAL="OS3.0.1.0";
  NativeFreeformCoordinates.install(loader);
  check(!XposedBridge.hooks.containsKey(key(FakeHandler.class,"handleMotionEvents")),
      "non-HyperOS 2 ROM had its handler coordinates remapped");
  touch=XposedBridge.hooks.get(key(FakeTouchState.class,"handleMotionEvents"));
  velocity=XposedBridge.hooks.get(key(FakeVelocity.class,"update"));
  sample(747,771);
  MotionEvent e=new MotionEvent(1000,200,747,771,0);
  MethodHookParam outer=new MethodHookParam(e,new Object(),new Object());touch.before(outer);
  sample(1000,200);e.x=1030;e.y=260;sample(1030,260);
  check(e.getRawX()==747&&e.getRawY()==771,"raw touchState event mutated");
  MethodHookParam other=new MethodHookParam(new MotionEvent(8,9,11,12,1),new Object(),new Object());
  touch.before(other);sample(747,771);touch.after(other);sample(1030,260);
  MethodHookParam nested=new MethodHookParam(new MotionEvent(55,66,77,88,0),new Object(),new Object());
  touch.before(nested);sample(55,66);nested.throwable=new RuntimeException("OEM failure");touch.after(nested);sample(1030,260);
  MethodHookParam noMonitor=new MethodHookParam(e,null,new Object());touch.before(noMonitor);sample(747,771);touch.after(noMonitor);
  MethodHookParam wide=new MethodHookParam((Object)new float[]{1,2,3});velocity.before(wide);
  check(((float[])wide.args[0])[0]==1,"unrelated velocity sample modified");
  touch.after(outer);sample(747,771);

  android.os.Build.VERSION.INCREMENTAL="OS2.0.1.0";
  NativeFreeformCoordinates.install(loader);
  handler=XposedBridge.hooks.get(key(FakeHandler.class,"handleMotionEvents"));
  check(handler!=null,"HyperOS 2 ROM lost its handler coordinate mapping");
  WorkspaceWindowLayout.transform=new float[]{.5f,100f,50f};WorkspaceWindowLayout.bounds=new android.graphics.Rect(0,0,1000,1000);
  MotionEvent physical=new MotionEvent(300,200,300,200,0);physical.action=MotionEvent.ACTION_DOWN;
  MethodHookParam mapped=new MethodHookParam(physical,new Object());
  handler.before(mapped);
  MotionEvent logical=(MotionEvent)mapped.args[0];
  check(logical!=physical,"handler did not receive a transformed copy");
  check(logical.getX()==500&&logical.getY()==200,"local coordinates not mapped to freeform space");
  check(logical.getRawX()==500&&logical.getRawY()==200,"raw coordinates not mapped to freeform space");
  check(physical.getX()==300&&physical.getRawX()==300,"original handler event mutated");
  handler.after(mapped);check(logical.recycled,"transformed handler event not recycled");
  MotionEvent outside=new MotionEvent(300,50,300,50,0);outside.action=MotionEvent.ACTION_DOWN;MethodHookParam outsideParam=new MethodHookParam(outside,new Object());
  WorkspaceWindowLayout.bounds=new android.graphics.Rect(0,0,100,100);handler.before(outsideParam);
  check(outsideParam.args[0]==outside,"event outside the physical main pane was remapped");handler.after(outsideParam);
  WorkspaceWindowLayout.transform=null;
  MotionEvent unchanged=new MotionEvent(90,130,90,130,0);MethodHookParam passthrough=new MethodHookParam(unchanged,new Object());
  handler.before(passthrough);check(passthrough.args[0]==unchanged,"inactive workspace event rewritten");handler.after(passthrough);

  MethodHookParam identity=new MethodHookParam(new MotionEvent(90,130,90,130,0),new Object(),new Object());
  touch.before(identity);sample(90,130);touch.after(identity);sample(747,771);
  System.out.println("NativeFreeformCoordinates real-hook checks="+checks+" passed");
 }
}'''
}
with tempfile.TemporaryDirectory(prefix='onesteplite-native-coordinates-') as folder:
    work = Path(folder)
    files = []
    for name, content in sources.items():
        file = work / name
        file.parent.mkdir(parents=True, exist_ok=True)
        file.write_text(content, encoding='utf-8')
        files.append(str(file))
    files += [str(package_dir(root) / (name + '.java'))
              for name in ('NativeFreeformPolicy', 'NativeFreeformCoordinates', 'Packages')]
    files.append(str(root / 'tests/android/NativeFreeformPolicyTest.java'))
    subprocess.run([str(jdk / 'javac.exe'), '-encoding', 'UTF-8', '--release', '17', '-d', str(work), *files], check=True)
    for name in ('NativeFreeformPolicyTest', 'NativeFreeformCoordinatesTest'):
        subprocess.run([str(jdk / 'java.exe'), '-cp', str(work), 'io.github.zerohomers0.onesteplite.' + name], check=True)
