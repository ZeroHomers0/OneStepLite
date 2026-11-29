from pathlib import Path
import os, subprocess, sys
sys.path.insert(0, str(Path(__file__).resolve().parents[1]))
from source_paths import package_dir

root = Path(__file__).resolve().parents[2]
src = package_dir(root)
out = Path(sys.argv[1]); out.mkdir(parents=True, exist_ok=True)
text = (src/'WorkspaceSlotLifecycle.java').read_text(encoding='utf-8-sig').replace('host.', '').replace('slotRegistry.','').replace('sideRows.','').replace('windowPresentation.','').replace('liveGeometry.','').replace('liveHandoff.','').replace('promotionController.','').replace('topPresentationHost.','').replace('topAdmission.','').replace('taskTransfer.','').replace('keyguard.','').replace('resumes.','').replace('carriers.','').replace('retainedSurfaces.','').replace('chrome.','').replace('mainTaskActions.','').replace('taskStates.','').replace('slotLifecycle.','').replace('sideInteraction.','').replace('displays.','').replace('wallpapers.','').replace('memory.','').replace('debug.','').replace('scales.','').replace('cells.','').replace('exits.','').replace('mainLaunch.','').replace('transitionWindow.','').replace('contentDrag.','').replace('sideCloses.','').replace('WorkspaceHost.', '')

def member(sig):
    start=text.index(sig); brace=text.index('{',start); depth=1; end=brace+1
    while depth:
        depth += (text[end]=='{')-(text[end]=='}'); end+=1
    return text[start:end]

body='''package io.github.zerohomers0.onesteplite;
import java.util.*;
import java.util.concurrent.Executor;
import java.util.function.Consumer;
public class SlotCreationRegression {
 static int checks;static void check(boolean v,String why){checks++;if(!v)throw new AssertionError(why);}
 static final class WorkspaceLayout {int cellCount;}
 static final class Slot {final int index;Object view;Slot(int i){index=i;}}
 static final class View {}
 static final class Configuration {
  final int version;Configuration(int version){this.version=version;}Configuration(Configuration c){this(c.version);}
  public boolean equals(Object value){return value instanceof Configuration c&&version==c.version;}
 }
 static final class Context {
  Configuration configuration=new Configuration(1);
  Context getResources(){return this;}Configuration getConfiguration(){return configuration;}
 }
 static final class TaskViewWarmup {static Object take(Object a,Object b){return null;}}
 static final class ShellCompat {
  static final List<Object> released=new ArrayList<>();
  static Consumer<Object> pending;static boolean defer;
  static void createTaskView(Object f,Object c,Executor e,Consumer<Object> cb){if(defer)pending=cb;else cb.accept(new Object());}
  static void releaseTaskView(Object view){released.add(view);}
 }
 static final class Main {void post(Runnable r){r.run();}}
 final List<Integer> created=new ArrayList<>();boolean configured,compacted; final class Cells { void requestCompaction(){SlotCreationRegression.this.requestCompaction();} } Cells cells=new Cells();
 static final int SLOT_TOP=5,SLOT_COUNT=6;
 int CELL_SLOT_COUNT;Slot[] slots=new Slot[SLOT_COUNT];WorkspaceLayout layout=new WorkspaceLayout();Main main=new Main();
 Context ctx=new Context();Object factory=new Object();View root=new View();Executor executor=Runnable::run;
 SlotCreationRegression(int cells){CELL_SLOT_COUNT=cells+1;layout.cellCount=cells;for(int i=0;i<slots.length;i++)slots[i]=new Slot(i);}
 void configureTabletTools(){configured=true;}static void log(String s){}void requestCompaction(){compacted=true;}
 int currentUserId(){return 1;}boolean isActive(Slot slot){return root!=null&&slots[slot.index]==slot;}
 void taskViewCreated(){}
 void onTaskViewCreated(Slot slot,Object view,boolean next){slot.view=view;created.add(slot.index);if(next)createNext(slot.index+1);}
__CREATE_NEXT__
__REQUEST_TASKVIEW__
 public static void main(String[] args){
  SlotCreationRegression phone=new SlotCreationRegression(3);phone.createNext(1);
  check(phone.created.equals(List.of(1,2,3,5))&&phone.configured&&phone.compacted,
        "phone skips the unused fourth-cell slot but still creates TOP");
  SlotCreationRegression tablet=new SlotCreationRegression(4);tablet.createNext(1);
  check(tablet.created.equals(List.of(1,2,3,4,5)),"tablet retains all four cells and TOP");
  ShellCompat.defer=true;
  SlotCreationRegression stale=new SlotCreationRegression(3);stale.createNext(1);
  stale.root=new View();Object detached=new Object();ShellCompat.pending.accept(detached);
  check(stale.created.isEmpty()&&ShellCompat.released.contains(detached),"old root cannot claim a late view");
  SlotCreationRegression changed=new SlotCreationRegression(3);
  changed.requestTaskView(changed.slots[1],false,null);
  Consumer<Object> original=ShellCompat.pending;changed.ctx.configuration=new Configuration(2);
  Object outdated=new Object();original.accept(outdated);
  check(ShellCompat.pending!=original&&ShellCompat.released.contains(outdated),"configuration changes recreate the detached view");
  Object live=new Object();Consumer<Object> retry=ShellCompat.pending;retry.accept(live);retry.accept(live);
  check(changed.created.equals(List.of(1))&&!ShellCompat.released.contains(live),"duplicate delivery preserves the attached view");
  System.out.println("SlotCreation checks="+checks+" passed");
 }
}
'''.replace('__CREATE_NEXT__', member('    void createNext(final int index) {')).replace(
    '__REQUEST_TASKVIEW__', (member('    void requestTaskView(') + '\n' +
                             member('    private void releaseDetachedTaskView(')).replace(
                                 'android.content.res.Configuration', 'Configuration').replace(
                                 'root = root', 'root = this.root').replace(
                                 'root != root', 'root != this.root').replace(
                                 'factory = factory', 'factory = this.factory').replace(
                                 'factory != factory', 'factory != this.factory'))
p=out/'io/github/zerohomers0/onesteplite/SlotCreationRegression.java';p.parent.mkdir(parents=True,exist_ok=True);p.write_text(body,encoding='utf-8')
jdk=Path(os.environ['ONESTEPLITE_JAVA_BIN'])
subprocess.run([str(jdk/'javac.exe'),'-encoding','UTF-8','--release','17','-d',str(out),str(p)],check=True)
subprocess.run([str(jdk/'java.exe'),'-cp',str(out),'io.github.zerohomers0.onesteplite.SlotCreationRegression'],check=True)
