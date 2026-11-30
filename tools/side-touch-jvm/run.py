"""Execute real side-cell gesture arbitration and the scoped TaskView insets hook."""
import os
import sys as _sys, pathlib as _pathlib; _sys.path.insert(0, str(_pathlib.Path(__file__).resolve().parents[1])); from source_paths import package_dir
from pathlib import Path
import subprocess,sys
root=Path(__file__).resolve().parents[2];src=package_dir(root)
out=Path(sys.argv[1]);out.mkdir(parents=True,exist_ok=True)
host = (src/'WorkspaceSideInteraction.java').read_text(encoding='utf8')
def method(signature):
    a=host.index(signature);b=host.index('{',a);n=1;i=b+1
    while n:
        n+=(host[i]=='{')-(host[i]=='}');i+=1
    return host[a:i]
methods='\n'.join(method(s) for s in ['    boolean onSlotTouch(', '    static void recycleBuffered(']).replace('host.', '').replace('slotRegistry.','').replace('sideRows.','').replace('windowPresentation.','').replace('liveGeometry.','').replace('liveHandoff.','').replace('promotionController.','').replace('topPresentationHost.','').replace('topAdmission.','').replace('taskTransfer.','').replace('keyguard.','').replace('resumes.','').replace('carriers.','').replace('retainedSurfaces.','').replace('chrome.','').replace('mainTaskActions.','').replace('taskStates.','').replace('slotLifecycle.','').replace('sideInteraction.','').replace('displays.','').replace('wallpapers.','').replace('memory.','').replace('debug.','').replace('scales.','').replace('cells.','').replace('exits.','').replace('mainLaunch.','').replace('transitionWindow.','').replace('contentDrag.','').replace('sideCloses.','').replace('WorkspaceHost.SLOT_MAIN', 'SLOT_MAIN').replace('WorkspaceHost.ACTIVE', 'ACTIVE').replace('WorkspaceHost.log', 'log').replace('slotRegistry.','').replace('cells.','').replace('motion()','cells.motion()').replace('pending()','cells.pending()')
native_hooks=(src/'WorkspaceNativeHooks.java').read_text(encoding='utf8')
methods += '\n' + '\n'.join(method(s) for s in ['    void armSideActions(', '    boolean finishSideActions(']).replace('host.', '').replace('sideRows.', '').replace('WorkspaceHost.ACTIVE', 'ACTIVE')
start=native_hooks.index('        installed.add(XposedHelpers.findAndHookMethod(view, "onComputeInternalInsets",')
end=native_hooks.index('        }));',start)+len('        }));')
hook=native_hooks[start:end].replace('WorkspaceHost h', 'SideTouchRegression h').replace('WorkspaceHost.currentInstance()', 'sInstance').replace('h.slotRegistry.','h.')
text='''package io.github.zerohomers0.onesteplite;import java.util.*;
public class SideTouchRegression {
 static int checks;static void check(boolean v,String m){checks++;if(!v)throw new AssertionError(m);}
 static class MotionEvent {static final int ACTION_DOWN=0,ACTION_UP=1,ACTION_MOVE=2,ACTION_CANCEL=3,ACTION_POINTER_DOWN=5,ACTION_POINTER_UP=6;int a;float x,y;long time;boolean recycled;MotionEvent(int a,float x,float y){this.a=a;this.x=x;this.y=y;}static MotionEvent obtain(MotionEvent e){MotionEvent copy=new MotionEvent(e.a,e.x,e.y);copy.time=e.time;return copy;}int getPointerCount(){return 1;}int getPointerId(int i){return 0;}int getActionMasked(){return a;}float getRawX(){return x;}float getRawY(){return y;}float getX(){return x;}float getY(){return y;}long getEventTime(){return time;}long getDownTime(){return time;}void recycle(){recycled=true;}}
 static class ViewConfiguration {static ViewConfiguration get(Object c){return new ViewConfiguration();}int getScaledTouchSlop(){return 8;}static int getLongPressTimeout(){return 500;}}
 static class View {}static class Slot {int touchAxis;boolean promoting,launching,closing,frozen,parked,occupied=true,injecting;View view=new View();int[]rect={0,0,100,200};long taskEpoch,touchTaskEpoch,touchSceneEpoch;MotionEvent bufferedDown;}
 static class XC_MethodHook {static class MethodHookParam {Object thisObject;boolean returned;void setResult(Object result){returned=true;}}protected void beforeHookedMethod(MethodHookParam p){}}
 static class XposedHelpers {static XC_MethodHook hook;static Class<?>findClass(String n,ClassLoader cl){return Object.class;}static Object findAndHookMethod(Class<?>c,String n,Object...args){hook=(XC_MethodHook)args[args.length-1];return hook;}}
 static SideTouchRegression sInstance;static final int SLOT_MAIN=0,SLOT_COUNT=4,CELL_SLOT_COUNT=4;Slot[]slots={new Slot(),new Slot(),new Slot(),new Slot()};static class Context{Context getResources(){return this;}Context getDisplayMetrics(){return this;}float density=1;}Context ctx=new Context();int taps,transfers,compactions;boolean compactPending;
 static class Dismiss{void follow(float dx){}void settle(boolean done){}}Dismiss sideDismiss;Object promotion,cellMotion;Slot sideDismissSlot; final class Cells { Object motion(){return cellMotion;} boolean pending(){return compactPending;} void compactCells(){SideTouchRegression.this.compactCells();} } Cells cells=new Cells();boolean transferBusy,taskCellsCovered,mainOnRight=true;long sceneEpoch=1;
 boolean followSideDismiss(Slot s,MotionEvent e){return true;}
 boolean beginSideDismiss(Slot s,MotionEvent e){return false;}
 int reorders, menus;
 Runnable pendingHold, hold;
 Slot heldMenuSlot;
 static final int ACTIVE=1; int scene=ACTIVE; boolean keyguardLocked,screenOn=true;
 final class Handler {void postDelayed(Runnable r,long delay){hold=r;} void removeCallbacks(Runnable r){if(hold==r)hold=null;}}
 Handler main=new Handler();
 static class Actions {boolean open;boolean menuOpen(){return open;}void closeMenu(){open=false;}}
 Actions sideActions=new Actions();
 boolean isCaptured(){return false;}
 boolean isReorderableSide(Slot s){return s.occupied;}
 void startSideReorder(Slot s){reorders++;}
 void showSideActions(Slot s){menus++;sideActions.open=true;}
 boolean resumeSideAction(Slot s){return false;}
 void refreshFrameRateHint(Slot s){}
 void dismissSideToBackground(Slot s){}void log(String s){}void onSlotTapped(int i){taps++;}void compactCells(){compactions++;}void transferTouchToTask(Slot s,long t){transfers++;}
 boolean ownsViewOrController(Object v){for(Slot s:slots)if(s.view==v)return true;return false;}
 void install(){Class<?>view=View.class;ClassLoader cl=getClass().getClassLoader();List<Object>installed=new ArrayList<>();
 HOOK
 }
 METHODS
 void event(int a,float y){onSlotTouch(1,new MotionEvent(a,10,y));}
 void event(int a,float y,long time){MotionEvent e=new MotionEvent(a,10,y);e.time=time;onSlotTouch(1,e);}
 public static void main(String[]args){
  var h=new SideTouchRegression();h.event(0,10);h.event(1,10);check(h.taps==1&&h.transfers==0,"tap promotes exactly once");check(h.slots[1].bufferedDown==null&&!h.slots[1].injecting,"tap releases gesture ownership");
  h=new SideTouchRegression();h.taskCellsCovered=true;h.event(0,10);h.event(1,10);
  check(h.taps==0&&h.slots[1].bufferedDown==null,"covered native cells cannot receive taps through transparent control space");
  h=new SideTouchRegression();h.compactPending=true;h.event(0,100);h.event(2,30);h.event(2,10);h.event(1,10);check(h.transfers==0&&h.taps==0,"vertical drag neither scrolls real side app nor promotes");check(h.compactions==1&&h.slots[1].bufferedDown==null&&!h.slots[1].injecting,"drag completion releases pending compaction");
  h=new SideTouchRegression();h.event(0,10);h.event(2,14);h.event(1,14);check(h.taps==1&&h.transfers==0,"small finger jitter remains a tap");
  h=new SideTouchRegression();h.event(0,10);h.event(3,10);check(h.taps==0&&h.slots[1].bufferedDown==null,"cancel cannot promote");
  h=new SideTouchRegression();h.event(0,10,0);h.event(2,13,550);h.event(1,13,580);
  check(h.menus==1&&h.reorders==0&&h.taps==0,"stationary long press opens only the action menu");
  h=new SideTouchRegression();h.event(0,10,0);h.hold.run();
  check(h.menus==1&&h.taps==0,"hold opens the menu before UP");
  h.event(1,10,580);check(h.menus==1&&h.taps==0,"releasing a held menu keeps it open without reopening it");
  h=new SideTouchRegression();h.event(0,10,0);h.event(3,10,420);
  check(h.hold==null&&h.menus==0,"cancelling a press removes the pending menu callback");
  h=new SideTouchRegression();h.event(0,10,0);h.event(2,31,550);h.event(2,42,570);h.event(1,42,590);
  check(h.reorders==1&&h.menus==0&&h.taps==0,"long press and movement start a single reorder");
  h=new SideTouchRegression();h.event(0,10,0);h.event(2,31,120);h.event(1,31,590);
  check(h.reorders==0&&h.menus==0,"movement before long press cannot open the menu or reorder");
  h=new SideTouchRegression();h.slots[1].promoting=true;h.event(0,10);h.event(1,10);check(h.taps==0,"already promoting task cannot accept another gesture");
  h=new SideTouchRegression();check(!h.onSlotTouch(0,new MotionEvent(0,0,0)),"system main remains outside side arbitration");h.slots[1].occupied=false;check(!h.onSlotTouch(1,new MotionEvent(0,0,0)),"empty cell keeps its own click affordance");
  sInstance=h;h.install();var p=new XC_MethodHook.MethodHookParam();p.thisObject=h.slots[2].view;XposedHelpers.hook.beforeHookedMethod(p);check(p.returned,"owned empty/moved TaskView cannot punch a hole in Host side region");
  p=new XC_MethodHook.MethodHookParam();p.thisObject=new View();XposedHelpers.hook.beforeHookedMethod(p);check(!p.returned,"foreign TaskView input remains native");
  sInstance=null;p=new XC_MethodHook.MethodHookParam();p.thisObject=h.slots[2].view;XposedHelpers.hook.beforeHookedMethod(p);check(!p.returned,"inactive Host cannot intercept another scene");
  System.out.println("actual side gesture/insets checks="+checks+" passed");
 }
}'''.replace('HOOK',hook).replace('METHODS',methods)
path=out/'SideTouchRegression.java';path.write_text(text,encoding='utf8')
jdk=Path(os.environ["ONESTEPLITE_JAVA_BIN"])
subprocess.run([str(jdk/'javac.exe'),'-encoding','UTF-8','--release','17','-d',str(out),str(path),str(src/'SideDismissGesture.java'),str(src/'SideGestureAxis.java')],check=True)
subprocess.run([str(jdk/'java.exe'),'-cp',str(out),'io.github.zerohomers0.onesteplite.SideTouchRegression'],check=True)
