"""Replay the production compositor-coordinate lease against a borrowed transaction."""
from pathlib import Path
import os, subprocess, sys
import sys as _sys, pathlib as _pathlib; _sys.path.insert(0, str(_pathlib.Path(__file__).resolve().parents[1])); from source_paths import package_dir
root=Path(__file__).resolve().parents[2];out=Path(sys.argv[1]);out.mkdir(parents=True,exist_ok=True)
hooks=(package_dir(root)/'SystemServerHooks.java').read_text(encoding='utf-8')
opening=hooks[hooks.index('    private static Object openingPassBlurShade('):
              hooks.index('    private static boolean ownsPanelSampling(')]
departing=hooks[hooks.index('    private static boolean departingPassBlurPanelShown('):
                hooks.index('    private static boolean isPassBlurNotificationShade(')]
panel_surface=hooks[hooks.index('    private static boolean passBlurPanelHasSurface('):
                    hooks.index('    private static boolean departingPassBlurPanelShown(')]
files={
'android/view/SurfaceControl.java':r"""package android.view;
public class SurfaceControl {
 public boolean valid=true;public static int built;public String name;public boolean hidden,container;
 public boolean isValid(){return valid;}
 public static class Builder{
  SurfaceControl s=new SurfaceControl();
  public Builder setName(String v){s.name=v;return this;}
  public Builder setContainerLayer(){s.container=true;return this;}
  public Builder setHidden(boolean v){s.hidden=v;return this;}
  public SurfaceControl build(){built++;return s;}
 }
}""",
'de/robv/android/xposed/XposedHelpers.java':r"""package de.robv.android.xposed;
public class XposedHelpers {
 public static Object getObjectField(Object o,String name){
  try{return o.getClass().getField(name).get(o);}catch(Exception e){throw new RuntimeException(e);}
 }
 public static boolean getBooleanField(Object o,String name){return (Boolean)getObjectField(o,name);}
 public static Object newInstance(Class<?> c,Object...args){try{return c.getConstructor().newInstance();}catch(Exception e){throw new RuntimeException(e);}}
 public static Object callMethod(Object o,String name,Object...args){
  for(var m:o.getClass().getMethods())if(m.getName().equals(name)&&m.getParameterCount()==args.length)
   try{return m.invoke(o,args);}catch(Exception e){throw new RuntimeException(e);}
  throw new IllegalArgumentException(name);
 }
}""",
'io/github/zerohomers0/onesteplite/PassBlurCoordinatesRegression.java':r"""package io.github.zerohomers0.onesteplite;
import android.view.SurfaceControl;
public class PassBlurCoordinatesRegression {
 __OPENING__
 __DEPARTING__
 __PANEL_SURFACE__
 static boolean isPassBlurNotificationShade(Object window){return window instanceof Shade;}
 static boolean physicalPassBlurPanel(Object window,boolean fullWidth){return fullWidth && window instanceof Panel;}
 static class RetainedWindow {static boolean surfaceShown(Object animator){return (Boolean)animator;}}
 public static class Panel {public Boolean mWinAnimator=true;public boolean mHasSurface=true;}
 public static class Shade {boolean visible;public boolean isVisible(){return visible;}}
 public static class Policy {final Shade shade=new Shade();public Object getNotificationShade(){return shade;}}
 static int checks;static void ok(boolean v,String why){checks++;if(!v)throw new AssertionError(why);}
 public static class Display{int id;final Policy policy=new Policy();Display(int id){this.id=id;}public int getDisplayId(){return id;}public Policy getDisplayPolicy(){return policy;}}
 public static class Tx {
  SurfaceControl surface;float scale,x,y;int matrix,position;
  public void setMatrix(SurfaceControl s,float a,float b,float c,float d){surface=s;scale=a;matrix++;ok(a==d&&b==0&&c==0,"uniform coordinates");}
  public void setPosition(SurfaceControl s,float a,float b){ok(s==surface,"same owned layer");x=a;y=b;position++;}
  // No apply/close/reparent/show methods: production must borrow this transaction.
 }
 public static void main(String[]args){
  var lease=new PassBlurCoordinates();var d=new Display(0);var tx=new Tx();
  ok(!lease.stage(d,tx,1,0,0,true)&&SurfaceControl.built==0,"inactive does not allocate");
  ok(!lease.stage(new Display(2),tx,.747f,0,622,true),"other displays excluded");
  ok(!lease.stage(null,tx,.747f,0,622,true),"missing owner");
  ok(!lease.stage(d,null,.747f,0,622,true),"missing transaction");
  for(float v:new float[]{Float.NaN,Float.POSITIVE_INFINITY,0,-1,1.1f})ok(!lease.stage(d,tx,v,0,622,true),"invalid scale rejected");
  ok(!lease.stage(d,tx,.747f,Float.NaN,622,true),"invalid x rejected");
  ok(!lease.stage(d,tx,.747f,0,Float.NaN,true),"invalid y rejected");
  ok(lease.stage(d,tx,.747f,0,622,true),"workspace coordinates staged");
  var first=tx.surface;ok(first.hidden&&first.container&&first.name.equals("OneStepLite/FullscreenMagnification:0/AppZoomOut:0"),"native recognition on hidden empty owner");
  ok(tx.scale==.747f&&tx.x==0&&tx.y==622,"actual tuple");
  var next=new Tx();ok(lease.stage(d,next,.7f,273,606,true),"updated side and geometry");
  ok(next.surface==first&&SurfaceControl.built==1&&next.x==273,"one owned layer reused");
  ok(!lease.stage(new Display(0),new Tx(),.7f,0,606,true),"different display identity refused");
  ok(!lease.stage(d,next,1,0,1,true),"malformed reset refused");
  ok(openingPassBlurShade(d)==null,"hidden unfocused shade does not change the hint");
  d.policy.shade.visible=true;
  var shade=openingPassBlurShade(d);var panel=new Tx();
  ok(shade==d.policy.shade,"visible shade is found before focus changes");
  ok(lease.updatePanel(d,shade,false)&&lease.stage(d,panel,.7f,273,606,true)
      &&panel.scale==1&&panel.x==0&&panel.y==0,"shade publishes identity without changing the input tuple");
  ok(!lease.updatePanel(d,null,true)&&lease.panel(d)==shade&&lease.stage(d,panel,.75f,38,83,true)
      &&panel.scale==1,"focus can leave before the shade surface");
  ok(lease.stage(d,panel,.75f,38,83,false)&&panel.scale==.75f&&panel.x==38&&panel.y==83
      &&lease.panel(d)==shade,"main mode uses workspace coordinates even while the outgoing full-width shade is tracked");
  ok(lease.updatePanel(d,null,false)&&lease.stage(d,panel,.75f,38,83,true)
      &&panel.scale==.75f&&panel.x==38&&panel.y==83,"restore latest hint after surface retirement");
  var center=new Panel();
  ok(passBlurPanelHasSurface(center,true),"a presented panel can use physical coordinates");
  ok(lease.updatePanel(d,center,false),"control center owns the hint on entry");
  ok(!lease.updatePanel(d,null,departingPassBlurPanelShown(center))
      &&lease.stage(d,panel,.75f,38,83,true)&&panel.scale==1,"control center retains identity after losing focus while shown");
  lease.setPanelClosed(d,true);
  ok(lease.stage(d,panel,.747f,0,673,true)&&panel.scale==.747f&&panel.y==673
      &&lease.panel(d)==center,"restore before last panel buffer retires");
  ok(lease.stage(d,panel,.72f,35,610,true)&&panel.scale==.72f&&panel.x==35&&panel.y==610,
      "zoom reapply cannot reinstate a closing panel hint");
  lease.setPanelClosed(d,false);
  ok(lease.stage(d,panel,.72f,35,610,true)&&panel.scale==1&&panel.x==0&&panel.y==0,
      "interrupted close immediately returns to physical sampling");
  center.mHasSurface=false;
  ok(!passBlurPanelHasSurface(center,true),"stale panel focus cannot keep physical coordinates after surface removal");
  ok(lease.updatePanel(d,null,departingPassBlurPanelShown(center))
      &&lease.stage(d,panel,.75f,38,83,true)&&panel.scale==.75f&&panel.x==38&&panel.y==83,
      "control center restores workspace coordinates when its surface retires");
  lease.queuePanelRestore(d);
  ok(!lease.takePanelRestore(new Display(0)),"another display cannot consume the restore");
  var replay=new Tx();
  ok(lease.takePanelRestore(d)&&lease.stage(d,replay,.76f,40,85,true)
      &&replay.scale==.76f&&replay.x==40&&replay.y==85,
      "next traversal can republish the current workspace geometry");
  ok(!lease.takePanelRestore(d),"restore is consumed once");
  var reset=new Tx();ok(lease.stage(d,reset,1,0,0,true),"exit staged in caller transaction");
  ok(reset.surface==first&&reset.scale==1&&reset.x==0&&reset.y==0&&first.valid,"reset retained until native commit");
  first.valid=false;ok(!lease.stage(d,new Tx(),.7f,0,606,true),"invalid handle cannot publish");
  System.out.println("production passblur coordinate checks="+checks+" passed");
 }
}""".replace('__OPENING__',opening.replace('XposedHelpers.', 'de.robv.android.xposed.XposedHelpers.'))
    .replace('__DEPARTING__',departing.replace('XposedHelpers.', 'de.robv.android.xposed.XposedHelpers.'))
    .replace('__PANEL_SURFACE__',panel_surface.replace('XposedHelpers.', 'de.robv.android.xposed.XposedHelpers.'))}
for n,text in files.items():
 p=out/n;p.parent.mkdir(parents=True,exist_ok=True);p.write_text(text,encoding='utf-8')
production=package_dir(root)/'PassBlurCoordinates.java'
jdk=Path(os.environ['ONESTEPLITE_JAVA_BIN']);java=[str(out/n) for n in files]+[str(production)]
subprocess.run([str(jdk/'javac.exe'),'-encoding','UTF-8','--release','17','-d',str(out),*java],check=True)
subprocess.run([str(jdk/'java.exe'),'-cp',str(out),'io.github.zerohomers0.onesteplite.PassBlurCoordinatesRegression'],check=True)
