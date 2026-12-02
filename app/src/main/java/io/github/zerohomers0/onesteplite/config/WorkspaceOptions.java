package io.github.zerohomers0.onesteplite;

/** User choices independent of the fixed workspace toolbar. */
final class WorkspaceOptions {
    static final int GROW_IN_PLACE = 0;
    static final int FIXED_MAIN = 1;
    static final int STATUS_BAR_INWARD = 0;
    static final int BOTTOM_CENTER_OUTWARD = 1;
    // Stored values from the original landscape choices.
    static final int VIDEO_TURNED = 1;
    static final int VIDEO_FULLSCREEN = 2;
    static final int THEME_SYSTEM = 0;
    static final int THEME_LIGHT = 1;
    static final int THEME_DARK = 2;
    static final WorkspaceOptions DEFAULT = new WorkspaceOptions(0, 0, 0, false, false, true);

    final int swapMode, entryGesture, landscapeVideo, themeMode;
    final boolean keepOnLock, scrollSideTasks, showLunar, showTime, showDate, hideSideRecents;
    final boolean parkMainOnLaunch, deleteSharedImages, followTopBarSide, dragShareEnabled;
    final boolean fullWidthKeyboard, fullWidthSystemBars;

    // The first argument is retained for existing internal geometry callers;
    // legacy button visibility is intentionally ignored and is no longer persisted.
    WorkspaceOptions(int legacy, int swap) {this(legacy, swap, 0, false, false, true);}
    WorkspaceOptions(int legacy, int swap, int entry) {this(legacy, swap, entry, false, false, true);}
    WorkspaceOptions(int legacy, int swap, int entry, boolean keep) {this(legacy, swap, entry, keep, false, true);}
    WorkspaceOptions(int legacy, int swap, int entry, boolean keep, boolean scroll) {this(legacy, swap, entry, keep, scroll, true);}
    WorkspaceOptions(int legacy, int swap, int entry, boolean keep, boolean scroll, boolean lunar) {
        this(legacy, swap, entry, keep, scroll, lunar, VIDEO_TURNED);
    }
    WorkspaceOptions(int legacy, int swap, int entry, boolean keep, boolean scroll, boolean lunar, int video) {
        this(legacy, swap, entry, keep, scroll, lunar, video, false);
    }
    WorkspaceOptions(int legacy, int swap, int entry, boolean keep, boolean scroll, boolean lunar, int video, boolean hide) {
        this(legacy, swap, entry, keep, scroll, lunar, video, hide, false);
    }
    WorkspaceOptions(int legacy, int swap, int entry, boolean keep, boolean scroll, boolean lunar, int video, boolean hide, boolean park) {
        this(legacy, swap, entry, keep, scroll, lunar, video, hide, park, false);
    }
    WorkspaceOptions(int legacy, int swap, int entry, boolean keep, boolean scroll, boolean lunar, int video, boolean hide, boolean park, boolean delete) {
        this(legacy, swap, entry, keep, scroll, lunar, video, hide, park, delete, THEME_SYSTEM);
    }
    WorkspaceOptions(int legacy, int swap, int entry, boolean keep, boolean scroll, boolean lunar, int video,
            boolean hide, boolean park, boolean delete, int theme) {
        this(legacy, swap, entry, keep, scroll, lunar, video, hide, park, delete, theme, true);
    }
    WorkspaceOptions(int legacy, int swap, int entry, boolean keep, boolean scroll, boolean lunar, int video,
            boolean hide, boolean park, boolean delete, int theme, boolean follow) {
        this(legacy, swap, entry, keep, scroll, lunar, video, hide, park, delete, theme, follow, true);
    }
    WorkspaceOptions(int legacy, int swap, int entry, boolean keep, boolean scroll, boolean lunar, int video,
            boolean hide, boolean park, boolean delete, int theme, boolean follow, boolean dragShare) {
        this(legacy, swap, entry, keep, scroll, lunar, video, hide, park, delete, theme, follow, dragShare, true, true);
    }
    WorkspaceOptions(int legacy, int swap, int entry, boolean keep, boolean scroll, boolean lunar, int video,
            boolean hide, boolean park, boolean delete, int theme, boolean follow, boolean dragShare,
            boolean showTime, boolean showDate) {
        this(legacy, swap, entry, keep, scroll, lunar, video, hide, park, delete, theme, follow, dragShare,
                showTime, showDate, false);
    }
    WorkspaceOptions(int legacy, int swap, int entry, boolean keep, boolean scroll, boolean lunar, int video,
            boolean hide, boolean park, boolean delete, int theme, boolean follow, boolean dragShare,
            boolean showTime, boolean showDate, boolean fullWidthKeyboard) {
        this(legacy,swap,entry,keep,scroll,lunar,video,hide,park,delete,theme,follow,dragShare,
                showTime,showDate,fullWidthKeyboard,false);
    }

    WorkspaceOptions(int legacy,int swap,int entry,boolean keep,boolean scroll,boolean lunar,int video,
            boolean hide,boolean park,boolean delete,int theme,boolean follow,boolean dragShare,
            boolean showTime,boolean showDate,boolean fullWidthKeyboard,boolean fullWidthSystemBars) {
        this.fullWidthSystemBars=fullWidthSystemBars;
        this.fullWidthKeyboard = fullWidthKeyboard;
        followTopBarSide = follow;
        dragShareEnabled = dragShare;
        themeMode = theme == THEME_LIGHT || theme == THEME_DARK ? theme : THEME_SYSTEM;
        swapMode = swap == FIXED_MAIN ? FIXED_MAIN : GROW_IN_PLACE;
        entryGesture = entry == BOTTOM_CENTER_OUTWARD ? BOTTOM_CENTER_OUTWARD : STATUS_BAR_INWARD;
        hideSideRecents = hide;
        keepOnLock = keep;
        scrollSideTasks = scroll;
        showLunar = lunar;
        this.showTime = showTime;
        this.showDate = showDate;
        parkMainOnLaunch = park;
        deleteSharedImages = delete;
        landscapeVideo = video == VIDEO_FULLSCREEN ? VIDEO_FULLSCREEN : VIDEO_TURNED;
    }

    WorkspaceOptions withSwapMode(int mode) {
        return new WorkspaceOptions(0, mode, entryGesture, keepOnLock, scrollSideTasks, showLunar,
                landscapeVideo, hideSideRecents, parkMainOnLaunch, deleteSharedImages, themeMode,
                followTopBarSide, dragShareEnabled, showTime, showDate, fullWidthKeyboard, fullWidthSystemBars);
    }
    WorkspaceOptions withEntryGesture(int mode) {
        return new WorkspaceOptions(0, swapMode, mode, keepOnLock, scrollSideTasks, showLunar,
                landscapeVideo, hideSideRecents, parkMainOnLaunch, deleteSharedImages, themeMode,
                followTopBarSide, dragShareEnabled, showTime, showDate, fullWidthKeyboard, fullWidthSystemBars);
    }
    WorkspaceOptions withKeepOnLock(boolean keep) {
        return new WorkspaceOptions(0, swapMode, entryGesture, keep, scrollSideTasks, showLunar,
                landscapeVideo, hideSideRecents, parkMainOnLaunch, deleteSharedImages, themeMode,
                followTopBarSide, dragShareEnabled, showTime, showDate, fullWidthKeyboard, fullWidthSystemBars);
    }
    WorkspaceOptions withScrollSideTasks(boolean scroll) {
        return new WorkspaceOptions(0, swapMode, entryGesture, keepOnLock, scroll, showLunar,
                landscapeVideo, hideSideRecents, parkMainOnLaunch, deleteSharedImages, themeMode,
                followTopBarSide, dragShareEnabled, showTime, showDate, fullWidthKeyboard, fullWidthSystemBars);
    }
    WorkspaceOptions withShowLunar(boolean lunar) {
        return new WorkspaceOptions(0, swapMode, entryGesture, keepOnLock, scrollSideTasks, lunar,
                landscapeVideo, hideSideRecents, parkMainOnLaunch, deleteSharedImages, themeMode,
                followTopBarSide, dragShareEnabled, showTime, showDate, fullWidthKeyboard, fullWidthSystemBars);
    }
    WorkspaceOptions withShowTime(boolean show) {
        return new WorkspaceOptions(0, swapMode, entryGesture, keepOnLock, scrollSideTasks, showLunar,
                landscapeVideo, hideSideRecents, parkMainOnLaunch, deleteSharedImages, themeMode,
                followTopBarSide, dragShareEnabled, show, showDate, fullWidthKeyboard, fullWidthSystemBars);
    }
    WorkspaceOptions withShowDate(boolean show) {
        return new WorkspaceOptions(0, swapMode, entryGesture, keepOnLock, scrollSideTasks, showLunar,
                landscapeVideo, hideSideRecents, parkMainOnLaunch, deleteSharedImages, themeMode,
                followTopBarSide, dragShareEnabled, showTime, show, fullWidthKeyboard, fullWidthSystemBars);
    }
    WorkspaceOptions withLandscapeVideo(int video) {
        return new WorkspaceOptions(0, swapMode, entryGesture, keepOnLock, scrollSideTasks, showLunar,
                video, hideSideRecents, parkMainOnLaunch, deleteSharedImages, themeMode,
                followTopBarSide, dragShareEnabled, showTime, showDate, fullWidthKeyboard, fullWidthSystemBars);
    }
    WorkspaceOptions withHideSideRecents(boolean hide) {
        return new WorkspaceOptions(0, swapMode, entryGesture, keepOnLock, scrollSideTasks, showLunar,
                landscapeVideo, hide, parkMainOnLaunch, deleteSharedImages, themeMode,
                followTopBarSide, dragShareEnabled, showTime, showDate, fullWidthKeyboard, fullWidthSystemBars);
    }
    WorkspaceOptions withParkMainOnLaunch(boolean allow) {
        return new WorkspaceOptions(0, swapMode, entryGesture, keepOnLock, scrollSideTasks, showLunar,
                landscapeVideo, hideSideRecents, allow, deleteSharedImages, themeMode,
                followTopBarSide, dragShareEnabled, showTime, showDate, fullWidthKeyboard, fullWidthSystemBars);
    }
    WorkspaceOptions withDeleteSharedImages(boolean delete) {
        return new WorkspaceOptions(0, swapMode, entryGesture, keepOnLock, scrollSideTasks, showLunar,
                landscapeVideo, hideSideRecents, parkMainOnLaunch, delete, themeMode,
                followTopBarSide, dragShareEnabled, showTime, showDate, fullWidthKeyboard, fullWidthSystemBars);
    }
    WorkspaceOptions withThemeMode(int theme) {
        return new WorkspaceOptions(0, swapMode, entryGesture, keepOnLock, scrollSideTasks, showLunar,
                landscapeVideo, hideSideRecents, parkMainOnLaunch, deleteSharedImages, theme,
                followTopBarSide, dragShareEnabled, showTime, showDate, fullWidthKeyboard, fullWidthSystemBars);
    }
    WorkspaceOptions withFollowTopBarSide(boolean follow) {
        return new WorkspaceOptions(0, swapMode, entryGesture, keepOnLock, scrollSideTasks, showLunar,
                landscapeVideo, hideSideRecents, parkMainOnLaunch, deleteSharedImages, themeMode,
                follow, dragShareEnabled, showTime, showDate, fullWidthKeyboard, fullWidthSystemBars);
    }
    WorkspaceOptions withDragShareEnabled(boolean enabled) {
        return new WorkspaceOptions(0, swapMode, entryGesture, keepOnLock, scrollSideTasks, showLunar,
                landscapeVideo, hideSideRecents, parkMainOnLaunch, deleteSharedImages, themeMode,
                followTopBarSide, enabled, showTime, showDate, fullWidthKeyboard, fullWidthSystemBars);
    }
    WorkspaceOptions withFullWidthKeyboard(boolean enabled) {
        return new WorkspaceOptions(0, swapMode, entryGesture, keepOnLock, scrollSideTasks, showLunar,
                landscapeVideo, hideSideRecents, parkMainOnLaunch, deleteSharedImages, themeMode,
                followTopBarSide, dragShareEnabled, showTime, showDate, enabled, fullWidthSystemBars);
    }

    WorkspaceOptions withFullWidthSystemBars(boolean enabled) {
        return new WorkspaceOptions(0,swapMode,entryGesture,keepOnLock,scrollSideTasks,showLunar,
                landscapeVideo,hideSideRecents,parkMainOnLaunch,deleteSharedImages,themeMode,
                followTopBarSide,dragShareEnabled,showTime,showDate,fullWidthKeyboard,enabled);
    }

    static String themeLabel(int mode) {
        return mode == THEME_LIGHT ? "浅色" : mode == THEME_DARK ? "深色" : "跟随系统";
    }

    static String landscapeLabel(int video) {
        return video == VIDEO_FULLSCREEN ? "退出工作区，全屏显示" : "在主窗中显示";
    }

    boolean mainOnRightAfterSwap(boolean currentRight) {
        return swapMode == FIXED_MAIN ? currentRight : !currentRight;
    }

    static String modeLabel(int mode) {
        return mode == FIXED_MAIN ? "保持主窗位置" : "随应用切换位置";
    }
}
