"""Actual target handoff order, transaction identity, reentrancy and failure release."""
from pathlib import Path
import os
import subprocess
import sys
import sys as _sys, pathlib as _pathlib; _sys.path.insert(0, str(_pathlib.Path(__file__).resolve().parents[1])); from source_paths import package_dir

root = Path(__file__).resolve().parents[2]
out = Path(sys.argv[1]); out.mkdir(parents=True, exist_ok=True)
files = {
'android/view/WindowInsets.java': """package android.view;
public class WindowInsets {public static class Type {public static int ime(){return 8;}}}""",
'android/graphics/Insets.java': """package android.graphics;
public class Insets {
 public final int left,top,right,bottom;
 private Insets(int l,int t,int r,int b){left=l;top=t;right=r;bottom=b;}
 public static Insets of(int l,int t,int r,int b){return new Insets(l,t,r,b);}
}""",
'de/robv/android/xposed/XC_MethodHook.java': """package de.robv.android.xposed;
public class XC_MethodHook {
 protected void afterHookedMethod(MethodHookParam p){}
 public static class MethodHookParam {
  public Object[] args;public Object thisObject;
  public boolean hasThrowable(){return false;}
  public Object getResult(){return null;}
  public void setResult(Object v){}
 }
}""",
'de/robv/android/xposed/XposedBridge.java': "package de.robv.android.xposed;public class XposedBridge {}",
'io/github/zerohomers0/onesteplite/HookGuard.java': """package io.github.zerohomers0.onesteplite;
import de.robv.android.xposed.XC_MethodHook;
class HookGuard {
 interface Body {void install(Session session)throws Throwable;}
 static boolean install(String n,ClassLoader c,java.util.function.Consumer<String> l,Body b){return false;}
 static class Session {
  Class<?> findClass(String name){throw new AssertionError();}
  void hookMethod(java.lang.reflect.Method m,XC_MethodHook h){}
  void tryHookAllMethods(Class<?> c,String n,XC_MethodHook h){}
 }
}""",
'de/robv/android/xposed/XposedHelpers.java': '''package de.robv.android.xposed;
public class XposedHelpers {
 public static Class<?> findClass(String n,ClassLoader l){throw new AssertionError();}
 public static Object callStaticMethod(Class<?> c,String n,Object...a){throw new AssertionError();}
 public static Object newInstance(Class<?> c,Object a){try{return c.getConstructor(c).newInstance(a);}catch(Exception e){throw new RuntimeException(e);}}
 public static void setObjectField(Object o,String n,Object v){try{o.getClass().getField(n).set(o,v);}catch(Exception e){throw new RuntimeException(e);}}
 public static void setIntField(Object o,String n,int v){setObjectField(o,n,v);}
 public static int getIntField(Object o,String n){return (Integer)getObjectField(o,n);}
 public static Object getObjectField(Object o,String n){try{return o.getClass().getField(n).get(o);}catch(Exception e){throw new RuntimeException(e);}}
 public static Object callMethod(Object o,String n,Object...args){try{for(var m:o.getClass().getMethods())if(m.getName().equals(n)&&m.getParameterCount()==args.length)return m.invoke(o,args);throw new NoSuchMethodException(n);}catch(Exception e){throw new RuntimeException(e);}}
}''',
'io/github/zerohomers0/onesteplite/ImeViewport.java': '''package io.github.zerohomers0.onesteplite;import java.util.function.Predicate;
class ImeViewport {static void refreshLayering(Object o,Predicate<Object> p){((ImeTargetRegression.Display)o).steps.add("layering");}}''',
'io/github/zerohomers0/onesteplite/TopRotation.java': '''package io.github.zerohomers0.onesteplite;class TopRotation {static boolean phone(Object o){return ((ImeTargetRegression.Display)o).phone;}}''',
'io/github/zerohomers0/onesteplite/ShellCompat.java': '''package io.github.zerohomers0.onesteplite;class ShellCompat {static boolean hasMethod(Class<?> c,String n,Class<?>... a){try{c.getDeclaredMethod(n,a);return true;}catch(NoSuchMethodException e){return false;}}static boolean hasMethod(Class<?> c,String n,int count){for(var m:c.getMethods())if(m.getName().equals(n)&&m.getParameterCount()==count)return true;return false;}static Object call(Object o,String n,Object...a){return de.robv.android.xposed.XposedHelpers.callMethod(o,n,a);}}''',
'io/github/zerohomers0/onesteplite/ImeTargetRegression.java': '''package io.github.zerohomers0.onesteplite;import java.util.*;
public class ImeTargetRegression {
 public static class Surface {public boolean isValid(){return true;}}
 public static class Transaction {Object surface; int layer; public void setLayer(Object s,int z){surface=s;layer=z;}}
 public static class Container {boolean organized;public Object mLastRelativeToLayer=new Object();public int mLastLayer=1;Surface surface=new Surface();public Surface getSurfaceControl(){return surface;}public boolean isOrganized(){return organized;}}
 public static class Source {
  private android.graphics.Rect frame,visibleFrame;
  boolean visible=true;
  Source(int top,int bottom){setFrame(0,top,1440,bottom);}
  public Source(Source s){this(s.frame.top,s.frame.bottom);visible=s.visible;visibleFrame=s.visibleFrame;}
  public void setFrame(int l,int t,int r,int b){frame=new android.graphics.Rect(l,t,r,b);}
  public android.graphics.Rect getFrame(){return frame;}
  public android.graphics.Rect getVisibleFrame(){return visibleFrame;}
  public void setVisibleFrame(android.graphics.Rect v){visibleFrame=v;}
  public int getType(){return 8;}
  public boolean isVisible(){return visible;}
 }
 public static class State {
  Source source;
  State(Source source){this.source=source;}
  public int sourceSize(){return 1;}
  public Source sourceAt(int i){return source;}
 }
 public static class Control {
  public android.graphics.Insets mInsetsHint=android.graphics.Insets.of(1,2,3,1200);
  Control(){}
  public Control(Control old){mInsetsHint=old.mInsetsHint;}
  public android.graphics.Insets getInsetsHint(){return mInsetsHint;}
  public int getType(){return 8;}
 }
 public static class Controls {
  Control[] controls={new Control()};
  public Control[] get(){return controls;}
  public void set(Control[] replacement,boolean copy){controls=replacement;}
 }
 static int checks;static void check(boolean b,String m){checks++;if(!b)throw new AssertionError(m);}
 public static class Window {public Object mActivityRecord=new Activity();int mode=1;public int getWindowingMode(){return mode;}Object display;Window(Object d){display=d;}public Object getDisplayContent(){return display;}public void notifyInsetsChanged(){((Display)display).steps.add("insets");}}
 public static class Activity {boolean fixed;public boolean hasFixedRotationTransform(){return fixed;}}
 public static class Display {
  final Container mImeContainer=new Container();
  public Container getImeContainer(){return mImeContainer;}
  boolean phone=true;public int orientation=1;Window target=new Window(this);
  public Display getConfiguration(){return this;}public Display getImeInputTarget(){return this;}public Window getWindowState(){return target;}
  public Object mInputMethodWindow=new Window(this);Transaction tx=new Transaction();List<String> steps=new ArrayList<>();Runnable parent;
  public Object getPendingTransaction(){steps.add("pending");return tx;}
  public void reapplyMagnificationSpec(Object t){check(t==tx,"uses the native pending WM transaction");steps.add("magnification");}
  public void assignWindowLayers(boolean layout){steps.add("layers");}
  public void updateImeParent(){steps.add("parent");if(parent!=null)parent.run();}
 }
 public static class Modern {public Object ime=new Window(this);public Object getImeWindow(){return ime;}}
 public static void main(String[]a){
  var modern=new Modern();check(ImeWindow.current(modern)==modern.ime,"getter-only display without old field");modern.ime=null;check(ImeWindow.current(modern)==null,"getter null is valid and does not probe missing legacy field");modern.ime=new Window(new Modern());try{ImeWindow.current(modern);throw new AssertionError("foreign display IME accepted");}catch(IllegalStateException expected){checks++;}
  var h=new ImeTargetRefresh();var d=new Display();
  h.update(d,t->true,w->{check(w==d.mInputMethodWindow,"actual IME window");d.steps.add("viewport/process");});
  check(d.steps.equals(List.of("layering","viewport/process","pending","magnification","parent")),"new viewport precedes matrix and parent in the native transaction");
  d.steps.clear();d.parent=()->h.update(d,t->true,w->{throw new AssertionError("recursive target refresh");});
  h.update(d,t->true,w->d.steps.add("viewport/process"));check(d.steps.size()==5,"native parent recursion is bounded");
  d.steps.clear();d.mInputMethodWindow=null;h.update(d,t->true,w->{throw new AssertionError("missing IME");});check(d.steps.equals(List.of("layering")),"absent IME keeps native behavior");
  d.mInputMethodWindow=new Window(d);d.steps.clear();
  try{h.update(d,t->true,w->{throw new IllegalStateException("configuration failed");});throw new AssertionError("failure lost");}catch(IllegalStateException expected){}
  check(d.steps.equals(List.of("layering")),"no stale matrix or parent after failed configuration");
  d.steps.clear();h.update(d,t->true,w->d.steps.add("viewport/process"));check(d.steps.size()==5,"failure releases recursion guard");
  h.update(null,t->true,w->{throw new AssertionError("null display");});
  var portrait=new Display();
  check(!ImeTargetRefresh.usesDisplayParent(portrait),"default keeps native keyboard scaling");
  check(ImeTargetRefresh.setFullWidthKeyboard(true),"setting enables the display path");
  check(!ImeTargetRefresh.setFullWidthKeyboard(true),"same setting skips repeat refresh");
  ImeTargetRefresh.refreshFullWidthKeyboard(portrait,m->{throw new AssertionError(m);});
  check(portrait.steps.equals(List.of("parent","pending","magnification","layers","insets")),
        "setting refresh publishes parent and matrix in the native transaction");
  check(ImeTargetRefresh.usesDisplayParent(portrait),"portrait phone fullscreen editor uses display parent");
  check(ImeTargetRefresh.usePlainDisplayLayer(portrait,portrait.tx),"IME adopts the display placeholder layer");
  check(portrait.tx.surface==portrait.mImeContainer.surface && portrait.tx.layer==0,
        "only the IME container is layered in the native transaction");
  check(portrait.mImeContainer.mLastRelativeToLayer==null && portrait.mImeContainer.mLastLayer==0,
        "WM layer cache supports restoring native ownership");
  portrait.mImeContainer.organized=true;
  check(!ImeTargetRefresh.usePlainDisplayLayer(portrait,portrait.tx),"vendor-organized IME keeps its native layer");
  ((Activity)portrait.target.mActivityRecord).fixed=true;
  check(!ImeTargetRefresh.usesDisplayParent(portrait),"fixed-rotation editor keeps native rotation path");
  ((Activity)portrait.target.mActivityRecord).fixed=false;portrait.target.mode=6;
  check(!ImeTargetRefresh.usesDisplayParent(portrait),"embedded TOP keeps its native path");
  portrait.target.mode=1;portrait.phone=false;
  check(!ImeTargetRefresh.usesDisplayParent(portrait),"tablet retains its viewport path");
  portrait.phone=true;portrait.orientation=2;
  check(!ImeTargetRefresh.usesDisplayParent(portrait),"landscape phone keeps native rotation path");
  portrait.orientation=1;portrait.target=new Window(new Display());
  check(!ImeTargetRefresh.usesDisplayParent(portrait),"foreign display editor is ignored");
  portrait.target=new Window(portrait);
  check(ImeTargetRefresh.setFullWidthKeyboard(false) && !ImeTargetRefresh.usesDisplayParent(portrait),
        "switch off restores native keyboard scaling");
  check(FullWidthImeInsetsHooks.logicalBottomInset(1200,3200,.75f,800)==1600,
        "physical keyboard is converted to logical app coordinates");
  check(FullWidthImeInsetsHooks.logicalBottomInset(1200,3200,.75f,600)==1334,
        "bottom gap is subtracted before scaling, with safe rounding");
  check(FullWidthImeInsetsHooks.logicalBottomInset(1200,3200,.75f,0)==1200
        && FullWidthImeInsetsHooks.logicalBottomInset(1200,3200,1f,0)==1200,
        "keep native inset when compensation would shrink it or zoom is inactive");
  var source=new Source(2000,3200);
  source.setVisibleFrame(new android.graphics.Rect(0,2000,1440,3200));
  var adjusted=(Source)FullWidthImeInsetsHooks.adjustedSource(new State(source),3200,.75f,800);
  check(adjusted!=source && adjusted.getFrame().top==1600 && source.getFrame().top==2000,
        "dispatch gets a larger inset from an independent source copy");
  check(adjusted.getVisibleFrame().top==1600 && source.getVisibleFrame().top==2000,
        "visible insets also compensate without mutating the shared frame");
  source.visible=false;
  check(FullWidthImeInsetsHooks.adjustedSource(new State(source),3200,.75f,800)==null,
        "hidden keyboard does not cause layout avoidance");
  var controls=new Controls();var original=controls.controls;
  FullWidthImeInsetsHooks.adjustControls(controls,3200,.75f,800);
  check(original!=controls.controls && original[0].getInsetsHint().bottom==1200
        && controls.controls[0].getInsetsHint().bottom==1600 && controls.controls[0].getInsetsHint().right==3,
        "animation hint matches layout; shared array and controls are preserved");
  System.out.println("actual IME target handoff checks="+checks+" passed");
 }
}'''
}
paths = []
for name, text in files.items():
    p = out/name; p.parent.mkdir(parents=True, exist_ok=True); p.write_text(text, encoding='utf-8'); paths.append(str(p))
paths.extend(str(package_dir(root)/n) for n in ['ImeTargetRefresh.java','ImeWindow.java','FullWidthImeInsetsHooks.java'])
paths.append(str(root / "tools/test-stubs/android/graphics/Rect.java"))
jdk = Path(os.environ['ONESTEPLITE_JAVA_BIN'])
subprocess.run([str(jdk/'javac.exe'), '-encoding', 'UTF-8', '--release', '17', '-d', str(out), *paths], check=True)
subprocess.run([str(jdk/'java.exe'), '-cp', str(out), 'io.github.zerohomers0.onesteplite.ImeTargetRegression'], check=True)
