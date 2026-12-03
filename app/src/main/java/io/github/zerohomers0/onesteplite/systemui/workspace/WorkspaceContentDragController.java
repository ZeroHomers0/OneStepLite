package io.github.zerohomers0.onesteplite;

import android.content.ClipDescription;
import android.content.Context;
import android.graphics.PixelFormat;
import android.view.DragEvent;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;

/** Routes content drags to live workspace tasks and owns the hover target. */
final class WorkspaceContentDragController {
    private final WorkspacePorts.ScenePort scenes;
    private final WorkspacePorts.SlotPort slots;
    private final WorkspacePorts.FramePort frames;
    private final WorkspacePorts.PresentationPort presentation;
    private final WorkspacePorts.TopPort top;
    private final WorkspacePorts.TaskPort tasks;
    private Slot contentDropSlot;
    private String contentDropIdentity;
    private final DropTargetHighlight contentDropHighlight=new DropTargetHighlight();
    private String dragHoverDropPackage,dragHoverDropSource;
    private long dragHoverDropScene;
    private int dragHoverDropUser;
    private int[] dragHoverDropTarget;
    private LiveTask dragHoverDropTask;
    private boolean wechatImageDrag;
    private View promotedDropReceiver;
    private final Runnable dropReceiverExpiry=this::closePromotedDropReceiver;

    WorkspaceContentDragController(WorkspacePorts.ScenePort scenes,WorkspacePorts.SlotPort slots,
            WorkspacePorts.FramePort frames,WorkspacePorts.PresentationPort presentation,WorkspacePorts.TopPort top,
            WorkspacePorts.TaskPort tasks) {
        this.scenes=scenes;this.slots=slots;this.frames=frames;
        this.presentation=presentation;this.top=top;this.tasks=tasks;
    }

    String contentHoverKeyFor(String pkg) {
        if(pkg==null || scenes.scene()!=WorkspaceHost.ACTIVE || tasks.promotion()!=null || tasks.transferBusy() || !scenes.screenOn() || scenes.keyguardLocked() || scenes.taskCellsCovered()){
            return null;
        }
        Slot slot=contentDropSlot;
        return slot!=null && pkg.equals(slot.pkg)?contentDropKey(slot):null;
    }

    private void clearDragHoverDrop() {
        closePromotedDropReceiver();
        dragHoverDropPackage=null;dragHoverDropSource=null;dragHoverDropTarget=null;
        dragHoverDropTask=null;
        dragHoverDropScene=0L;dragHoverDropUser=-1;
    }

    private boolean dragHoverDropCurrent() {
        return DragHoverDropPolicy.current(dragHoverDropPackage!=null,dragHoverDropScene,
                scenes.sceneEpoch(),dragHoverDropUser,slots.slotRegistry().currentUserId());
    }

    private boolean overDragHoverTarget(float x, float y) {
        int[] rect=dragHoverDropTarget;
        return rect!=null && x>=rect[0] && x<rect[2] && y>=rect[1] && y<rect[3];
    }

    private int[] dragHoverTargetBounds(boolean hadMain) {
        if(frames.layout()==null)return null;
        boolean right=frames.layout().tabletLandscape || !hadMain
                ?frames.layout().mainOnRight:presentation.options().mainOnRightAfterSwap(frames.layout().mainOnRight);
        return frames.windowLayout().makeAdaptiveLayout(right).mainBounds();
    }

    private String contentDropKey(Slot slot) {
        if(!slots.slotRegistry().isActive(slot) || !slot.occupied || slot.parked || slot.frozen || slot.carrier
                || slot.launching || slot.promoting || slot.closing || slot.pkg==null
                || slot.taskId<0 || slot.taskToken==null || slot.windowMode!=6
                || !slots.slotRegistry().controllerOwns(slot,slot.taskId,slot.taskToken) || !tasks.scales().mayWriteSideSurface(slot)
                || slot.view==null || !slot.view.isShown())return null;
        return slot.pkg+"\n"+slot.taskId+":"+slot.taskEpoch+":"+scenes.sceneEpoch()+":"+slots.slotRegistry().currentUserId();
    }

    void promoteContentHover(String key) {
        int split=key==null?-1:key.indexOf('\n');if(split<1)return;
        String pkg=key.substring(0,split);
        if(!key.equals(contentHoverKeyFor(pkg)))return;
        // The cell is about to be rebound to the previous main. Capture the source
        // package and predicted main bounds while the hovered task still owns the cell.
        LiveTask main=null;
        try{main=slots.slotRegistry().findMainTask();}catch(Exception unavailable){/* Home/main identity is optional. */}
        int[] target=dragHoverTargetBounds(main!=null);
        String source=main==null?null:main.pkg;
        contentDropHighlight.close();
        LiveTask targetTask=new LiveTask(contentDropSlot);
        if(WorkspaceMainLaunchController.promoteForNotification(pkg,slots.slotRegistry().currentUserId(),
                ()->settlePromotedDropReceiver(targetTask))){
            tasks.promotion().dragHover=true;
            dragHoverDropPackage=pkg;dragHoverDropSource=source;
            dragHoverDropScene=scenes.sceneEpoch();dragHoverDropUser=slots.slotRegistry().currentUserId();dragHoverDropTarget=target;
            dragHoverDropTask=targetTask;
            if(wechatImageDrag)openPromotedDropReceiver(target);
        }
    }

    private void settlePromotedDropReceiver(LiveTask target) {
        if(dragHoverDropTask!=target || !dragHoverDropCurrent() || !wechatImageDrag
                || frames.layout()==null)return;
        if(!promotedTaskIsMain()){
            clearDragHoverDrop();
            return;
        }
        int[] actual=frames.layout().mainBounds();
        if(!java.util.Arrays.equals(dragHoverDropTarget,actual)){
            dragHoverDropTarget=actual;
            openPromotedDropReceiver(actual);
        }
    }

    private boolean promotedTaskIsMain() {
        LiveTask target=dragHoverDropTask;
        if(target==null)return false;
        try {
            LiveTask main=slots.slotRegistry().findMainTask();
            return main!=null && DragHoverDropPolicy.sameTask(target.id,target.token,main.id,main.token);
        }catch(Exception unavailable){return false;}
    }

    @android.annotation.SuppressLint("RtlHardcoded") // The target rectangle uses physical coordinates.
    private void openPromotedDropReceiver(int[] rect) {
        View root=presentation.root();
        if(root==null || root.getDisplay()==null || rect==null)return;
        closePromotedDropReceiver();
        try {
            Context context=root.getContext().createDisplayContext(root.getDisplay())
                    .createWindowContext(WindowTypes.SYSTEM_UI_DIALOG,null);
            View receiver=new View(context);
            receiver.setOnDragListener((view,event)->{
                if(view!=promotedDropReceiver)return false;
                if(event.getAction()==DragEvent.ACTION_DRAG_ENDED){
                    closePromotedDropReceiver();
                    return true;
                }
                if(event.getAction()==DragEvent.ACTION_DROP && tasks.promotion()==null && !promotedTaskIsMain())
                    return false;
                return onTransitionDrop(view,event);
            });
            receiver.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            int[] origin=new int[2];root.getLocationOnScreen(origin);
            WindowManager.LayoutParams attrs=new WindowManager.LayoutParams(rect[2]-rect[0],rect[3]-rect[1],
                    WindowTypes.SYSTEM_UI_DIALOG,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
                    |WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL|WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                    PixelFormat.TRANSLUCENT);
            attrs.gravity=Gravity.TOP|Gravity.LEFT;attrs.x=rect[0]+origin[0];attrs.y=rect[1]+origin[1];
            attrs.setFitInsetsTypes(0);
            attrs.layoutInDisplayCutoutMode=WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS;
            attrs.setTitle(WindowIdentity.SHARE_RECEIVER_TITLE);
            HostWindowPolicy.configure(attrs);
            context.getSystemService(WindowManager.class).addView(receiver,attrs);
            promotedDropReceiver=receiver;
            root.postDelayed(dropReceiverExpiry,60_000L);
        }catch(RuntimeException unavailable){WorkspaceHost.log("promoted drop receiver unavailable: "+unavailable);}
    }

    private void closePromotedDropReceiver() {
        View root=presentation.root();
        if(root!=null)root.removeCallbacks(dropReceiverExpiry);
        View receiver=promotedDropReceiver;promotedDropReceiver=null;
        if(receiver!=null)try{
            receiver.getContext().getSystemService(WindowManager.class).removeViewImmediate(receiver);
        }catch(RuntimeException unavailable){WorkspaceHost.log("promoted drop receiver release: "+unavailable);}
    }

    private static boolean liftedWechatImage(ClipDescription clip) {
        return clip!=null && clip.hasMimeType("image/*") && ContentDragShadow.offset(clip)>0
                && clip.getExtras()!=null && DesktopContactShortcuts.PACKAGE.equals(
                        clip.getExtras().getString("onesteplite_source_package"));
    }

    boolean onWindowContentDrag(android.view.DragEvent event) {
        if(presentation.root()==null)return false;
        int action=event.getAction();
        if(action==android.view.DragEvent.ACTION_DRAG_ENDED
                || action==android.view.DragEvent.ACTION_DRAG_EXITED) {
            setContentDropSlot(null);contentDropIdentity=null;contentDropHighlight.close();presentation.sideInteraction().showQuickDrop(presentation.root(),null);
            boolean accepted=top.topBar()!=null && top.topBar().onWindowContentDrag(event,null);
            if(action==android.view.DragEvent.ACTION_DRAG_ENDED){wechatImageDrag=false;clearDragHoverDrop();}
            return accepted;
        }
        boolean hoverDrop=dragHoverDropCurrent();
        boolean promotionBlocks=tasks.promotion()!=null && !DragHoverDropPolicy.keepPromotionDrag(hoverDrop,
                action==android.view.DragEvent.ACTION_DRAG_STARTED,
                action==android.view.DragEvent.ACTION_DRAG_LOCATION,
                action==android.view.DragEvent.ACTION_DROP);
        if(top.topBar()==null || !presentation.options().dragShareEnabled || scenes.scene()!=WorkspaceHost.ACTIVE || !scenes.screenOn() || scenes.keyguardLocked()
                || tasks.transferBusy() || scenes.taskCellsCovered() || promotionBlocks) {
            setContentDropSlot(null);contentDropIdentity=null;contentDropHighlight.close();presentation.sideInteraction().showQuickDrop(presentation.root(),null);
            if(promotionBlocks || !hoverDrop)clearDragHoverDrop();
            return false;
        }
        if(action==android.view.DragEvent.ACTION_DRAG_STARTED){
            wechatImageDrag=liftedWechatImage(event.getClipDescription());
            if(!hoverDrop)clearDragHoverDrop();
            setContentDropSlot(null);contentDropIdentity=null;contentDropHighlight.close();
            if(tasks.promotion()!=null)return true;
            return top.topBar().onWindowContentDrag(event,null);
        }
        Slot hit=null;String identity=null;
        for(int index=1;index<slots.cellSlotCount();index++) {
            Slot slot=slots.slots()[index];int[] rect=slot.rect;
            if(rect==null || event.getX()<rect[0] || event.getX()>=rect[2]
                    || event.getY()<rect[1] || event.getY()>=rect[3])continue;
            identity=contentDropKey(slot);if(identity!=null)hit=slot;
            break;
        }
        if(action==android.view.DragEvent.ACTION_DRAG_LOCATION){
            if(tasks.promotion()!=null){
                // The hovered cell has moved into the main area. Keep this drag session
                // alive without pretending the empty old cell is still the target.
                setContentDropSlot(null);contentDropIdentity=null;
                return hoverDrop;
            }
            setContentDropSlot(hit);contentDropIdentity=identity;
            boolean accepted=top.topBar().onWindowContentDrag(event,hit==null?null:hit.pkg);
            contentDropHighlight.show(accepted && hit!=null?hit.view:null);
            return accepted;
        }
        if(action!=android.view.DragEvent.ACTION_DROP)return false;
        boolean sameSourceHit=hit!=null && dragHoverDropSource!=null
                && dragHoverDropSource.equals(hit.pkg);
        String target=hit!=null && !sameSourceHit && hit==contentDropSlot
                && identity!=null && identity.equals(contentDropIdentity)?hit.pkg:null;
        boolean sameSource=hoverDrop && dragHoverDropSource!=null
                && dragHoverDropPackage.equals(dragHoverDropSource);
        // The side cell is gone after hover promotion. If the host still owns the DROP,
        // keep the task the user aimed at instead of silently cancelling the session.
        boolean promoted=DragHoverDropPolicy.usePromotedTarget(hoverDrop,hit!=null,
                overDragHoverTarget(event.getX(),event.getY()),sameSource);
        setContentDropSlot(null);contentDropIdentity=null;contentDropHighlight.close();presentation.sideInteraction().showQuickDrop(presentation.root(),null);
        if(promoted)return top.topBar().onPromotedContentDrop(event,dragHoverDropPackage,
                DragHoverDropPolicy.deferUntilReady(tasks.promotion()!=null));
        return top.topBar().onWindowContentDrag(event,target);
    }
    void clearHighlight() {
        wechatImageDrag=false;
        clearDragHoverDrop();
        setContentDropSlot(null);
        contentDropIdentity = null;
        contentDropHighlight.close();
    }

    private void setContentDropSlot(Slot next) {
        Slot previous = contentDropSlot;
        contentDropSlot = next;
        if (previous != null && previous != next) {
            previous.dragRefreshTaskEpoch = -1L;
            tasks.scales().refreshFrameRateHint(previous);
        }
        if (next != null && next.dragRefreshTaskEpoch != next.taskEpoch) {
            next.dragRefreshTaskEpoch = next.taskEpoch;
            tasks.scales().refreshFrameRateHint(next);
        }
    }

    boolean onTransitionDrop(android.view.View receiver, android.view.DragEvent event) {
        if (top.topBar() == null || scenes.scene() != WorkspaceHost.ACTIVE || !scenes.screenOn()
                || scenes.keyguardLocked() || !presentation.options().dragShareEnabled || !dragHoverDropCurrent()
                || dragHoverDropPackage.equals(dragHoverDropSource)) return false;
        android.content.ClipDescription clip = event.getClipDescription();
        if (clip == null || !clip.hasMimeType("image/*")) return false;
        if (event.getAction() == android.view.DragEvent.ACTION_DRAG_STARTED) return true;
        if (event.getAction() != android.view.DragEvent.ACTION_DROP || presentation.root() == null) return false;
        // DragEvent coordinates belong to the sibling input window, while the target is Host-local.
        int[] receiverOrigin = new int[2], hostOrigin = new int[2];
        receiver.getLocationOnScreen(receiverOrigin);
        presentation.root().getLocationOnScreen(hostOrigin);
        if (!overDragHoverTarget(WindowCoordinates.translate(event.getX(), receiverOrigin[0], hostOrigin[0]),
                WindowCoordinates.translate(event.getY(), receiverOrigin[1], hostOrigin[1]))) return false;
        return top.topBar().onPromotedContentDrop(event, dragHoverDropPackage, tasks.promotion() != null);
    }

}
