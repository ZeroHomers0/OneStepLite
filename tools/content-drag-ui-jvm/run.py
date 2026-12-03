"""Replay real drag-window hiding/restoration and fixed physical drag aim without Android rendering."""
import os
from pathlib import Path
import subprocess
import sys
sys.path.insert(0,str(Path(__file__).resolve().parents[1]))
from source_paths import package_dir
src=package_dir(Path(__file__).resolve().parents[2]);out=Path(sys.argv[1]);out.mkdir(parents=True,exist_ok=True)
source=(src/'ContentPanel.java').read_text(encoding='utf-8-sig')
def member(signature):
    start=source.index(signature);end=source.index('{',start)+1;depth=1
    while depth:
        depth+=(source[end]=='{')-(source[end]=='}');end+=1
    return source[start:end]
methods='\n'.join(member(s) for s in ['    private record RetrySelection(', '    void delivery(', '    void reposition(','    void positionPanel(','    private void setDragWindow(','    void dragEnded('])
style=(src/'WorkspacePopupStyle.java').read_text(encoding='utf-8-sig')
start=style.index('    static void dragWindow(');end=style.index('{',start)+1;depth=1
while depth:
    depth+=(style[end]=='{')-(style[end]=='}');end+=1
window_style=style[start:end]
files={
'android/graphics/Rect.java':'package android.graphics;public class Rect{public int left,top,right,bottom;public Rect(int l,int t,int r,int b){left=l;top=t;right=r;bottom=b;}public boolean isEmpty(){return right<=left||bottom<=top;}public int centerX(){return (left+right)/2;}}',
'android/os/SystemClock.java':'package android.os;public class SystemClock{public static long now=1000;public static long uptimeMillis(){return now;}}',
'android/os/PersistableBundle.java':'package android.os;public class PersistableBundle{public String getString(String k){return "test-geometry";}public int getInt(String k,int d){return 321;}}',
'android/content/ClipDescription.java':'package android.content;public class ClipDescription{public android.os.PersistableBundle getExtras(){return new android.os.PersistableBundle();}}',
'android/os/Looper.java':'package android.os;public class Looper{public static Looper getMainLooper(){return new Looper();}}',
'android/os/Handler.java':'''package android.os;public class Handler{public static java.util.List<Runnable> jobs=new java.util.ArrayList<>();public Handler(Looper l){}
public void postDelayed(Runnable r,long delay){if(delay!=60000&&delay!=350)throw new AssertionError("bound");jobs.add(r);}public void removeCallbacks(Runnable r){jobs.remove(r);}}''',
'android/view/MotionEvent.java':'''package android.view;public record MotionEvent(int action,float y){public static final int ACTION_DOWN=0,ACTION_UP=1,ACTION_MOVE=2,ACTION_CANCEL=3,ACTION_POINTER_DOWN=5,ACTION_POINTER_UP=6;
public int getActionMasked(){return action;}public int getActionIndex(){return 0;}public long getDownTime(){return 1L;}
public int getPointerId(int index){return index;}public int findPointerIndex(int id){return id==0?0:-1;}
public float getRawX(int index){return 0;}public float getRawY(int index){return y;}}''',
'android/view/View.java':'''package android.view;public class View{public int updates;public boolean attached=true;public void getLocationOnScreen(int[] xy){xy[1]=80;}public int getHeight(){return 60;}public void updateDragShadow(Object s){updates++;}
public boolean isAttachedToWindow(){return attached;}public boolean isShown(){return attached;}public Resources getResources(){return new Resources();}public static class Resources{public Metrics getDisplayMetrics(){return new Metrics();}}
public static class Metrics{public float density=1;public int heightPixels=1000;}}''',
'android/view/WindowManager.java':'package android.view;public class WindowManager{public static class LayoutParams{public static final int FLAG_NOT_TOUCHABLE=16;public float alpha=1;public int x,y,width=320,height=600;}}',
'android/view/WindowInsets.java':'package android.view;public class WindowInsets{public static class Type{public static int systemBars(){return 1;}public static int displayCutout(){return 2;}}}',
'android/view/Window.java':'''package android.view;public class Window{public WindowManager.LayoutParams attrs=new WindowManager.LayoutParams();public int radius=28,flags;
public Window getContext(){return this;}public Window getSystemService(Class<?> cls){return this;}public Window getMaximumWindowMetrics(){return this;}
public android.graphics.Rect getBounds(){return new android.graphics.Rect(0,0,1000,1000);}public Window getWindowInsets(){return this;}
public android.graphics.Rect getInsetsIgnoringVisibility(int mask){return new android.graphics.Rect(0,24,0,16);}
public WindowManager.LayoutParams getAttributes(){return attrs;}public void setAttributes(WindowManager.LayoutParams a){attrs=a;}public void setBackgroundBlurRadius(int v){radius=v;}
public void clearFlags(int f){flags&=~f;}public void addFlags(int f){flags|=f;}public Decor getDecorView(){return new Decor();}public static class Decor{public void setAlpha(float v){}}}''',
'io/github/zerohomers0/onesteplite/ContentDragUiRegression.java':'''package io.github.zerohomers0.onesteplite;
import android.view.*;
class WorkspacePopupStyle{__STYLE__}
class ContentPanelLayout{static final int INSET_DP=10;}
class CurrentUser{static int id(){return 0;}}
class ContentDragShadow{boolean recycled;static int offset(android.content.ClipDescription d){return 312;}
void recycleThumbnail(){recycled=true;}}
public class ContentDragUiRegression{
static int checks;static void check(boolean ok,String why){checks++;if(!ok)throw new AssertionError(why);}
static class Dialog{Window window=new Window();Window getWindow(){return window;}}
static class Panel{boolean dragging=true,selecting;Dialog dialog=new Dialog(),preview=new Dialog();int closes,contentWidth,imageSize,tab,owner;
record Scroll(int getScrollY){} Scroll scroll=new Scroll(88);RetrySelection retrySelection;ContentSelection selection=new ContentSelection();
int dp(int v){return v;}void close(){closes++;dialog=null;selecting=false;selection.clearSelections();retrySelection=null;}void load(){}void open(){dialog=new Dialog();retrySelection=null;}
View anchor=new View();android.graphics.Rect mainBounds=new android.graphics.Rect(0,100,700,1000);
java.util.function.Supplier<android.graphics.Rect> bounds=()->mainBounds;
__METHODS__
}
public static void main(String[] args){Panel panel=new Panel();Window main=panel.dialog.window,secondary=panel.preview.window;
panel.setDragWindow(main,false);panel.setDragWindow(secondary,false);
check(main.attrs.alpha==0&&main.radius==0,"main window blur hidden with content");
check(secondary.attrs.alpha==0&&secondary.radius==0,"secondary window blur hidden too");
panel.reposition();check(main.attrs.x==0,"side updates do not move a hidden drag window");
main.flags=secondary.flags=16;panel.dragEnded(false);
check(main.attrs.x==280&&main.attrs.y==144&&main.attrs.width==440,"cancelled drag restores the display-centered panel");
panel.mainBounds=new android.graphics.Rect(300,100,1000,1000);panel.reposition();
check(main.attrs.x==280&&main.attrs.y==144,"open popup stays centered when the main window swaps sides");
check(main.attrs.alpha==1&&main.radius==28&&main.flags==0,"cancel restores main material and input");
check(secondary.attrs.alpha==1&&secondary.radius==28&&secondary.flags==0,"cancel restores secondary material");
panel.dragging=true;panel.dragEnded(true);check(panel.closes==1&&!panel.dragging,"accepted drop closes popup once");
panel.dragEnded(true);check(panel.closes==1,"duplicate end ignored");
panel.open();panel.tab=1;panel.selecting=true;panel.selection.toggle(1,"one");panel.selection.toggle(1,"two");
panel.dragging=true;panel.dragEnded(true);panel.delivery(false,true);
check(panel.dialog!=null&&panel.tab==1&&panel.selecting&&panel.selection.position(1)==88
    &&panel.selection.keys(1).equals(java.util.List.of("one","two")),"failed delivery restores tab, position and ordered selection");
panel.dragging=true;panel.dragEnded(true);panel.close();panel.delivery(false,true);
check(panel.dialog==null,"explicit close invalidates stale delivery retry");
View view=new View();ContentDragShadow card=new ContentDragShadow();ContentDragMotion.stage(view,card);
check(android.os.Handler.jobs.size()==1,"one bounded cleanup owned by drag");
ContentDragMotion.motion(new MotionEvent(2,850));
ContentDragMotion.motion(new MotionEvent(2,995));
check(view.updates==0,"moving to screen bottom never redraws or flips the owned shadow");
ContentDragMotion.motion(new MotionEvent(1,790));check(card.recycled&&android.os.Handler.jobs.isEmpty(),"release frees owned preview and timer");
ContentDragMotion.motion(new MotionEvent(2,990));check(view.updates==0,"idle input never redraws");
card=new ContentDragShadow();ContentDragMotion.stage(view,card);view.attached=false;ContentDragMotion.motion(new MotionEvent(2,990));
check(card.recycled&&android.os.Handler.jobs.isEmpty(),"detached source cannot retain shadow");
view.attached=true;android.content.ClipDescription description=new android.content.ClipDescription();
ContentDragMotion.managed(view,description);float[] tip=new float[2];
check(!ContentDragMotion.physicalTip(description,tip),"unobserved motion uses the event fallback");
ContentDragMotion.motion(new MotionEvent(2,800));
check(ContentDragMotion.physicalTip(description,tip)&&tip[1]==488,"uses the physical arrow point");
ContentDragMotion.motion(new MotionEvent(2,990));
check(ContentDragMotion.physicalTip(description,tip)&&tip[1]==678,"the arrow retains one offset at the screen bottom");
ContentDragMotion.motion(new MotionEvent(1,820));
check(ContentDragMotion.physicalTip(description,tip)&&tip[1]==508,"release keeps the final physical arrow point through drop");
android.os.SystemClock.now+=351;
check(!ContentDragMotion.physicalTip(description,tip),"stale physical sample expires");
ContentDragMotion.close();
System.out.println("Production content drag UI checks="+checks+" passed");}}
'''.replace('__METHODS__',methods).replace('__STYLE__',window_style)
}
paths=[]
for name,body in files.items():
    p=out/name;p.parent.mkdir(parents=True,exist_ok=True);p.write_text(body,encoding='utf-8');paths.append(str(p))
paths.extend(str(src/name) for name in ('ContentDragMotion.java','ContentSelection.java','ContentSharePolicy.java'));jdk=Path(os.environ['ONESTEPLITE_JAVA_BIN'])
subprocess.run([str(jdk/'javac.exe'),'-encoding','UTF-8','--release','17','-d',str(out),*paths],check=True)
subprocess.run([str(jdk/'java.exe'),'-cp',str(out),'io.github.zerohomers0.onesteplite.ContentDragUiRegression'],check=True)
