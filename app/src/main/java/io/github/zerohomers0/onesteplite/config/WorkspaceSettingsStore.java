package io.github.zerohomers0.onesteplite;

import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import android.os.Bundle;

/** The module app owns persistence. SystemUI receives only a read-only snapshot. */
final class WorkspaceSettingsStore {
    static final Uri URI = Uri.parse(SettingsProtocol.OPTIONS_URI);
    static final String READ = SettingsProtocol.READ_OPTIONS, LUNAR = SettingsProtocol.KEY_LUNAR,
            TIME = SettingsProtocol.KEY_TIME, DATE = SettingsProtocol.KEY_DATE, SWAP = SettingsProtocol.KEY_SWAP,
            ENTRY_GESTURE = SettingsProtocol.KEY_ENTRY_GESTURE, KEEP_ON_LOCK = SettingsProtocol.KEY_KEEP_ON_LOCK,
            SCROLL_SIDE_TASKS = SettingsProtocol.KEY_SCROLL_SIDE_TASKS,
            LANDSCAPE_VIDEO = SettingsProtocol.KEY_LANDSCAPE_VIDEO,
            HIDE_RECENTS = SettingsProtocol.KEY_HIDE_RECENTS, PARK_MAIN = SettingsProtocol.KEY_PARK_MAIN;
    static final String DRAG_SHARE=SettingsProtocol.KEY_DRAG_SHARE;
    static final String FULL_WIDTH_SYSTEM_BARS=SettingsProtocol.KEY_FULL_WIDTH_SYSTEM_BARS;
    static final String FULL_WIDTH_KEYBOARD = SettingsProtocol.KEY_FULL_WIDTH_KEYBOARD;
    static final String THEME=SettingsProtocol.KEY_THEME;
    static final String FOLLOW_TOP_BAR_SIDE=SettingsProtocol.KEY_FOLLOW_TOP_BAR_SIDE;
    private WorkspaceSettingsStore() {}

    private static SharedPreferences preferences(Context context) {
        return context.createDeviceProtectedStorageContext()
                .getSharedPreferences("workspace_settings", Context.MODE_PRIVATE);
    }

    static WorkspaceOptions read(Context context) {
        SharedPreferences preferences = preferences(context);
        var options = new WorkspaceOptions.Builder();
        options.swapMode = preferences.getInt(SWAP, 0);
        options.entryGesture = preferences.getInt(ENTRY_GESTURE, WorkspaceOptions.STATUS_BAR_INWARD);
        options.keepOnLock = preferences.getBoolean(KEEP_ON_LOCK, false);
        options.scrollSideTasks = preferences.getBoolean(SCROLL_SIDE_TASKS, false);
        options.showLunar = preferences.getBoolean(LUNAR, true);
        options.landscapeVideo = preferences.getInt(LANDSCAPE_VIDEO, WorkspaceOptions.VIDEO_TURNED);
        options.hideSideRecents = preferences.getBoolean(HIDE_RECENTS, false);
        options.parkMainOnLaunch = preferences.getBoolean(PARK_MAIN, false);
        options.themeMode = preferences.getInt(THEME,0);
        options.followTopBarSide = preferences.getBoolean(FOLLOW_TOP_BAR_SIDE,true);
        options.dragShareEnabled = preferences.getBoolean(DRAG_SHARE,true);
        options.showTime = preferences.getBoolean(TIME,true);
        options.showDate = preferences.getBoolean(DATE,true);
        options.fullWidthKeyboard = preferences.getBoolean(FULL_WIDTH_KEYBOARD,false);
        options.fullWidthSystemBars = preferences.getBoolean(FULL_WIDTH_SYSTEM_BARS,false);
        return options.build();
    }

    static boolean write(Context context, WorkspaceOptions options) {
        boolean saved = preferences(context).edit().remove("hidden_buttons").putBoolean(LUNAR, options.showLunar)
                .putBoolean(TIME, options.showTime).putBoolean(DATE, options.showDate)
                .putInt(THEME,options.themeMode).putInt(SWAP, options.swapMode).putInt(ENTRY_GESTURE, options.entryGesture)
                .putBoolean(FOLLOW_TOP_BAR_SIDE,options.followTopBarSide).putBoolean(DRAG_SHARE,options.dragShareEnabled)
                .putBoolean(KEEP_ON_LOCK, options.keepOnLock)
                .putBoolean(FULL_WIDTH_KEYBOARD, options.fullWidthKeyboard)
                .putBoolean(FULL_WIDTH_SYSTEM_BARS,options.fullWidthSystemBars)
                .putBoolean(SCROLL_SIDE_TASKS, options.scrollSideTasks)
                .putInt(LANDSCAPE_VIDEO, options.landscapeVideo)
                .putBoolean(HIDE_RECENTS, options.hideSideRecents)
                .remove(SettingsProtocol.KEY_DELETE_SHARED_IMAGES).putBoolean(PARK_MAIN, options.parkMainOnLaunch).remove("allow_secure_capture").remove("rounded_windows").commit();
        if (saved) {
            context.getContentResolver().notifyChange(URI, null);
            // A wakeup only: receivers reread the authenticated provider, never extras.
            wakeSettingsClient(context, Packages.SYSTEM_UI);
            wakeSettingsClient(context, Packages.SYSTEM_SERVER);
        }
        return saved;
    }

    private static void wakeSettingsClient(Context context, String hostPackage) {
        try {
            context.sendBroadcast(new android.content.Intent(Actions.SETTINGS_CHANGED).setPackage(hostPackage)
                            .putExtra(WorkspaceContract.EXTRA_PROTOCOL_VERSION,ProtocolVersion.CURRENT),
                    Actions.SETTINGS_WAKEUP_PERMISSION);
        } catch (RuntimeException unavailable) { /* The provider observer remains the primary channel. */ }
    }

    static Bundle bundle(WorkspaceOptions options) {
        Bundle result = new Bundle();
        result.putInt(WorkspaceContract.EXTRA_PROTOCOL_VERSION,ProtocolVersion.CURRENT);
        result.putInt(THEME,options.themeMode);result.putBoolean(LUNAR, options.showLunar);
        result.putBoolean(TIME,options.showTime);result.putBoolean(DATE,options.showDate);result.putInt(SWAP, options.swapMode);
        result.putInt(ENTRY_GESTURE, options.entryGesture);
        result.putBoolean(KEEP_ON_LOCK, options.keepOnLock);
        result.putBoolean(FULL_WIDTH_KEYBOARD, options.fullWidthKeyboard);
        result.putBoolean(FULL_WIDTH_SYSTEM_BARS,options.fullWidthSystemBars);
        result.putBoolean(SCROLL_SIDE_TASKS, options.scrollSideTasks);
        result.putInt(LANDSCAPE_VIDEO, options.landscapeVideo);
        result.putBoolean(HIDE_RECENTS, options.hideSideRecents);
        result.putBoolean(PARK_MAIN, options.parkMainOnLaunch);
        result.putBoolean(FOLLOW_TOP_BAR_SIDE,options.followTopBarSide);
        result.putBoolean(DRAG_SHARE,options.dragShareEnabled);
        return result;
    }

    static WorkspaceOptions decode(Bundle bundle) {
        if (bundle == null) throw new IllegalArgumentException("Settings provider returned no snapshot");
        int protocol=bundle.getInt(WorkspaceContract.EXTRA_PROTOCOL_VERSION,ProtocolVersion.CURRENT);
        if(!ProtocolVersion.compatible(protocol))throw new IllegalArgumentException("Unsupported settings protocol");
        var options = new WorkspaceOptions.Builder();
        options.swapMode = bundle.getInt(SWAP, 0);
        options.entryGesture = bundle.getInt(ENTRY_GESTURE, WorkspaceOptions.STATUS_BAR_INWARD);
        options.keepOnLock = bundle.getBoolean(KEEP_ON_LOCK, false);
        options.scrollSideTasks = bundle.getBoolean(SCROLL_SIDE_TASKS, false);
        options.showLunar = bundle.getBoolean(LUNAR, true);
        options.landscapeVideo = bundle.getInt(LANDSCAPE_VIDEO, WorkspaceOptions.VIDEO_TURNED);
        options.hideSideRecents = bundle.getBoolean(HIDE_RECENTS, false);
        options.parkMainOnLaunch = bundle.getBoolean(PARK_MAIN, false);
        options.themeMode = bundle.getInt(THEME,0);
        options.followTopBarSide = bundle.getBoolean(FOLLOW_TOP_BAR_SIDE,true);
        options.dragShareEnabled = bundle.getBoolean(DRAG_SHARE,true);
        options.showTime = bundle.getBoolean(TIME,true);
        options.showDate = bundle.getBoolean(DATE,true);
        options.fullWidthKeyboard = bundle.getBoolean(FULL_WIDTH_KEYBOARD,false);
        options.fullWidthSystemBars = bundle.getBoolean(FULL_WIDTH_SYSTEM_BARS,false);
        return options.build();
    }
}
