package io.github.zerohomers0.onesteplite;

import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.AudioPlaybackConfiguration;
import android.media.VolumeShaper;
import de.robv.android.xposed.XposedHelpers;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/** Media-only gain leases. Never modifies the global stream or another UID. */
final class NativeSideAudioMute {
    private static final int SHAPER_ID = 0x4f53;
    private final WorkspaceHost host;
    private final Map<Slot, Mute> muted = new IdentityHashMap<>();
    private AudioManager manager;
    private VolumeShaper.Configuration silencer;
    private Object restoreShape;
    private final AudioManager.AudioPlaybackCallback playback = new AudioManager.AudioPlaybackCallback() {
        @Override public void onPlaybackConfigChanged(List<AudioPlaybackConfiguration> players) {
            for (Slot slot : List.copyOf(muted.keySet())) {
                Mute lease = muted.get(slot);
                if (slot.taskEpoch != lease.binding || !exclusive(slot) || !apply(lease, players)) release(slot);
            }
        }
    };

    private record Mute(long binding, int uid, Map<Integer, Object> players) {}

    NativeSideAudioMute(WorkspaceHost host) { this.host = host; }

    boolean isMuted(Slot slot) { return muted.containsKey(slot); }

    boolean canMute(Slot slot) {
        Context context = host.ctx;
        if (slot.taskUid < 10000 || slot.pkg == null || context.checkSelfPermission(
                "android.permission.MODIFY_AUDIO_ROUTING") != PackageManager.PERMISSION_GRANTED) return false;
        String[] packages = context.getPackageManager().getPackagesForUid(slot.taskUid);
        if (packages == null || packages.length != 1 || !slot.pkg.equals(packages[0])) return false;
        for (Slot peer : host.slots) {
            if (peer != null && peer != slot && peer.occupied && peer.taskUid == slot.taskUid) return false;
        }
        return true;
    }

    private boolean exclusive(Slot slot) {
        if (!canMute(slot)) return false;
        try {
            int matches = 0;
            for (Object info : host.slotRegistry.rootInfos()) {
                ComponentName component = (ComponentName) XposedHelpers.getObjectField(info, "baseActivity");
                if (component == null || !slot.pkg.equals(component.getPackageName())) continue;
                if (XposedHelpers.getIntField(info, "userId") != slot.taskUid / 100000) continue;
                if (XposedHelpers.getIntField(info, "taskId") != slot.taskId) return false;
                matches++;
            }
            return matches == 1;
        } catch (Throwable unavailable) { return false; }
    }

    boolean toggle(Slot slot) {
        if (isMuted(slot)) {
            release(slot);
            return true;
        }
        if (!exclusive(slot)) return false;
        try {
            if (manager == null) manager = host.ctx.getSystemService(AudioManager.class);
            if (manager == null) return false;
            if (restoreShape == null) {
                VolumeShaper.Configuration.Builder builder = new VolumeShaper.Configuration.Builder()
                        .setDuration(30).setCurve(new float[]{0f, 1f}, new float[]{1f, 0f});
                XposedHelpers.callMethod(builder, "setId", SHAPER_ID);
                silencer = builder.build();
                restoreShape = XposedHelpers.newInstance(VolumeShaper.Configuration.class, SHAPER_ID);
            }
            if (muted.isEmpty()) manager.registerAudioPlaybackCallback(playback, host.main);
            Mute lease = new Mute(slot.taskEpoch, slot.taskUid, new HashMap<>());
            muted.put(slot, lease);
            if (apply(lease, manager.getActivePlaybackConfigurations()) && !lease.players.isEmpty()) return true;
        } catch (Throwable unavailable) {
            WorkspaceHost.log("side audio gain unavailable");
        }
        release(slot);
        return false;
    }

    private boolean apply(Mute lease, List<AudioPlaybackConfiguration> configurations) {
        try {
            Map<Integer, Object> current = new HashMap<>();
            for (AudioPlaybackConfiguration config : configurations) {
                if ((Integer) XposedHelpers.callMethod(config, "getClientUid") != lease.uid
                        || config.getAudioAttributes().getUsage() != AudioAttributes.USAGE_MEDIA) continue;
                int id = (Integer) XposedHelpers.callMethod(config, "getPlayerInterfaceId");
                Object player = XposedHelpers.callMethod(config, "getPlayerProxy");
                if (player == null) return false;
                current.put(id, player);
                if (!lease.players.containsKey(id)) {
                    XposedHelpers.callMethod(player, "applyVolumeShaper", silencer, VolumeShaper.Operation.PLAY);
                    lease.players.put(id, player);
                }
            }
            for (Integer id : List.copyOf(lease.players.keySet())) {
                if (!current.containsKey(id)) reverse(lease.players.remove(id));
            }
            return true;
        } catch (Throwable unavailable) { return false; }
    }

    void release(Slot slot) {
        Mute lease = muted.remove(slot);
        if (lease == null) return;
        for (Object player : lease.players.values()) reverse(player);
        if (muted.isEmpty()) {
            try { manager.unregisterAudioPlaybackCallback(playback); }
            catch (RuntimeException unavailable) { WorkspaceHost.log("side audio callback release unavailable"); }
        }
    }

    private void reverse(Object player) {
        try { XposedHelpers.callMethod(player, "applyVolumeShaper", restoreShape, VolumeShaper.Operation.REVERSE); }
        catch (Throwable unavailable) { WorkspaceHost.log("side audio gain release unavailable"); }
    }
}
