package io.github.zerohomers0.onesteplite;

import android.graphics.Bitmap;
import android.graphics.ColorMatrix;
import android.graphics.ColorMatrixColorFilter;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.Toast;
import java.util.IdentityHashMap;
import java.util.Map;

final class WorkspaceSideActions {
    private final WorkspaceHost host;
    private final Map<Slot, Pause> pauses = new IdentityHashMap<>();
    private final Map<Slot, PreviewResumeGate> resumeGates = new IdentityHashMap<>();
    private final NativeSideAudioMute audio;
    private SideActionMenu menu;
    private SideActionMenu fadingMenu;

    private record Pause(long binding, Object token, FrameLayout plate, ImageView image, View owner,
                         View.OnLayoutChangeListener layout) {}

    WorkspaceSideActions(WorkspaceHost host) {
        this.host = host;
        audio = new NativeSideAudioMute(host);
    }

    void show(Slot slot) {
        closeMenu();
        FrameLayout root = host.root;
        if (root == null || slot.rect == null || host.layout == null || host.keyguardLocked) return;
        long scene = host.sceneEpoch, binding = slot.taskEpoch;
        menu = new SideActionMenu(host.ctx, slot.rect, root.getWidth(), root.getHeight(), host.layout.topStrip,
                slot.userPaused, audio.isMuted(slot), audio.canMute(slot),
                () -> {
                    dismissMenu();
                    if (current(slot, binding, scene)) togglePause(slot);
                }, () -> {
                    dismissMenu();
                    if (current(slot, binding, scene) && !audio.toggle(slot)) message("当前小窗音频不可单独控制");
                }, this::dismissMenu);
        root.addView(menu, new FrameLayout.LayoutParams(-1, -1));
        menu.bringToFront();
        menu.requestFocus();
    }

    private boolean current(Slot slot, long binding, long scene) {
        return host.scene == WorkspaceHost.ACTIVE && !host.keyguardLocked && host.screenOn
                && host.root != null && slot.occupied && slot.index > WorkspaceHost.SLOT_MAIN
                && host.slotRegistry.isActive(slot) && host.sceneEpoch == scene && slot.taskEpoch == binding;
    }

    void closeMenu() {
        removeMenu(menu);
        menu = null;
        removeMenu(fadingMenu);
        fadingMenu = null;
    }

    private void dismissMenu() {
        if (menu == null) return;
        SideActionMenu closing = menu;
        menu = null;
        fadingMenu = closing;
        closing.fadeOut(() -> {
            remove(closing);
            if (fadingMenu == closing) fadingMenu = null;
        });
    }

    private static void removeMenu(SideActionMenu old) {
        if (old == null) return;
        old.cancelFade();
        remove(old);
    }

    boolean menuOpen() { return menu != null; }

    boolean resumeIfPaused(Slot slot) {
        Pause pause = pauses.get(slot);
        if (pause == null) return false;
        if (!slot.userPaused) return true;
        if (!setHidden(pause.token, false)) {
            message("暂时无法继续小窗");
            return true;
        }
        slot.userPaused = false;
        host.retainedSurfaces.scheduleSideVisibilityRepair(slot);
        startResumeGate(slot, pause);
        return true;
    }

    private void startResumeGate(Slot slot, Pause pause) {
        PreviewResumeGate gate = new PreviewResumeGate(pause.binding);
        PreviewResumeGate previous = resumeGates.put(slot, gate);
        if (previous != null) previous.cancel();
        View root = host.root;
        if (root == null) {
            settleResumeGate(slot, pause, gate);
            return;
        }
        HostFrameWait.await(root, host.main, 500, root::invalidate,
                () -> observeResumeFrame(slot, pause, gate),
                () -> settleResumeGate(slot, pause, gate),
                error -> settleResumeGate(slot, pause, gate));
        host.main.postDelayed(() -> settleResumeGate(slot, pause, gate), 800L);
        if (slot.taskVisible) observeResumeVisibility(slot, pause, gate);
    }

    void onVisibility(Slot slot, boolean visible) {
        Pause pause = pauses.get(slot);
        if (!visible || pause == null || slot.userPaused || pause.binding != slot.taskEpoch) return;
        PreviewResumeGate gate = resumeGates.get(slot);
        if (gate != null) observeResumeVisibility(slot, pause, gate);
    }

    private void observeResumeVisibility(Slot slot, Pause pause, PreviewResumeGate gate) {
        if (!resumeGateCurrent(slot, pause, gate)) return;
        if (!gate.visibilityObserved()) WorkspaceRuntimeCounters.PREVIEW_RESUME_VISIBLE.incrementAndGet();
        if (gate.onVisibility(pause.binding)) releaseResumeGate(slot, pause, gate);
    }

    private void observeResumeFrame(Slot slot, Pause pause, PreviewResumeGate gate) {
        if (!resumeGateCurrent(slot, pause, gate)) return;
        if (!gate.frameObserved()) WorkspaceRuntimeCounters.PREVIEW_RESUME_FRAME.incrementAndGet();
        if (gate.onFrame(pause.binding)) releaseResumeGate(slot, pause, gate);
    }

    private void settleResumeGate(Slot slot, Pause pause, PreviewResumeGate gate) {
        if (!resumeGateCurrent(slot, pause, gate)) return;
        if (gate.releaseAfterTimeout()) {
            WorkspaceRuntimeCounters.PREVIEW_RESUME_TIMEOUT.incrementAndGet();
            releaseResumeGate(slot, pause, gate);
            return;
        }
        WorkspaceRuntimeCounters.PREVIEW_RESUME_WAITING.incrementAndGet();
        // Visibility was not observed. Keep the frozen frame instead of exposing
        // an empty TaskView and let the existing side-visibility repair retry.
        host.retainedSurfaces.scheduleSideVisibilityRepair(slot);
        WorkspaceHost.log("side preview resume waiting for visibility slot=" + slot.index);
    }

    private void releaseResumeGate(Slot slot, Pause pause, PreviewResumeGate gate) {
        if (!resumeGateCurrent(slot, pause, gate)) return;
        resumeGates.remove(slot);
        removePreview(slot, pause);
        WorkspaceHost.log("side preview resumed slot=" + slot.index
                + " visible=" + gate.visibilityObserved() + " frame=" + gate.frameObserved());
    }

    private boolean resumeGateCurrent(Slot slot, Pause pause, PreviewResumeGate gate) {
        return host.scene == WorkspaceHost.ACTIVE && resumeGates.get(slot) == gate
                && pauses.get(slot) == pause && !slot.userPaused
                && slot.taskEpoch == pause.binding && slot.occupied && !slot.parked;
    }

    private void togglePause(Slot slot) {
        if (resumeIfPaused(slot)) return;
        Object leash = WorkspaceNativeHooks.taskViewLeash(slot.controller);
        if (leash == null || slot.rect == null) {
            message("此小窗暂不支持暂停");
            return;
        }
        long binding = slot.taskEpoch, scene = host.sceneEpoch;
        BackgroundExecutor.execute(() -> {
            Bitmap bitmap = NativeSideTaskControl.capture(leash);
            host.main.post(() -> {
                if (!current(slot, binding, scene) || host.transferBusy || slot.promoting || slot.userPaused) {
                    if (bitmap != null) bitmap.recycle();
                    return;
                }
                if (bitmap == null) {
                    message("无法取得小窗画面");
                    return;
                }
                pause(slot, bitmap, binding);
            });
        });
    }

    private void pause(Slot slot, Bitmap bitmap, long binding) {
        ImageView image = new ImageView(host.ctx);
        image.setBackgroundColor(0xff333333);
        image.setScaleType(ImageView.ScaleType.FIT_XY);
        image.setImageBitmap(bitmap);
        ColorMatrix gray = new ColorMatrix();
        gray.setSaturation(0);
        image.setColorFilter(new ColorMatrixColorFilter(gray));
        image.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        FrameLayout plate = new FrameLayout(host.ctx);
        plate.setContentDescription("小窗已暂停");
        plate.addView(image, new FrameLayout.LayoutParams(-1, -1));
        View owner = slot.view;
        View.OnLayoutChangeListener layout = (view, left, top, right, bottom, oldLeft, oldTop,
                oldRight, oldBottom) -> place(slot);
        PreviewResumeGate previousGate = resumeGates.remove(slot);
        if (previousGate != null) previousGate.cancel();
        Pause pause = new Pause(binding, slot.taskToken, plate, image, owner, layout);
        slot.userPaused = true;
        slot.pausedPreview = plate;
        pauses.put(slot, pause);
        host.root.addView(plate);
        if (owner != null) owner.addOnLayoutChangeListener(layout);
        place(slot);
        if (!setHidden(pause.token, true)) {
            slot.userPaused = false;
            removePreview(slot, pause);
            message("暂时无法暂停小窗");
        }
    }

    void place(Slot slot) {
        Pause pause = pauses.get(slot);
        if (pause == null || slot.rect == null) return;
        int[] r = slot.rect;
        FrameLayout.LayoutParams position = new FrameLayout.LayoutParams(r[2] - r[0], r[3] - r[1],
                android.view.Gravity.TOP | android.view.Gravity.LEFT);
        position.leftMargin = r[0];
        position.topMargin = r[1];
        pause.plate.setLayoutParams(position);
        pause.plate.setClipBounds(slot.view == null ? null : slot.view.getClipBounds());
        pause.plate.setVisibility(slot.view != null && slot.view.isShown() ? View.VISIBLE : View.INVISIBLE);
        if (menu != null) menu.bringToFront();
    }

    void release(Slot slot) {
        closeMenu();
        audio.release(slot);
        clearPause(slot);
    }

    void clearPause(Slot slot) {
        Pause pause = pauses.get(slot);
        if (pause == null) return;
        if (slot.userPaused) setHidden(pause.token, false);
        slot.userPaused = false;
        removePreview(slot, pause);
    }

    void releaseAll() {
        closeMenu();
        for (Slot slot : host.slots) if (slot != null) release(slot);
    }

    private void removePreview(Slot slot, Pause pause) {
        if (!pauses.remove(slot, pause)) return;
        PreviewResumeGate gate = resumeGates.remove(slot);
        if (gate != null) gate.cancel();
        if (slot.pausedPreview == pause.plate) slot.pausedPreview = null;
        if (pause.owner != null) pause.owner.removeOnLayoutChangeListener(pause.layout);
        remove(pause.plate);
        pause.image.setImageDrawable(null);
    }

    private boolean setHidden(Object token, boolean hidden) {
        if (token == null) return false;
        return NativeSideTaskControl.setHidden(token, hidden);
    }

    private void message(String text) { Toast.makeText(host.ctx, text, Toast.LENGTH_SHORT).show(); }

    private static void remove(View view) {
        if (view != null && view.getParent() instanceof ViewGroup parent) parent.removeView(view);
    }
}
