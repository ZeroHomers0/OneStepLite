package io.github.zerohomers0.onesteplite;

/** User choices independent of the fixed workspace toolbar. */
final class WorkspaceOptions {
    static final int GROW_IN_PLACE = 0;
    static final int FIXED_MAIN = 1;
    static final int STATUS_BAR_INWARD = 0;
    static final int BOTTOM_CENTER_OUTWARD = 1;
    private static final int LEGACY_BOTTOM_CORNER_INWARD = 2;

    static int normalizeEntryGesture(int mode) {
        return mode == BOTTOM_CENTER_OUTWARD || mode == LEGACY_BOTTOM_CORNER_INWARD
                ? BOTTOM_CENTER_OUTWARD : STATUS_BAR_INWARD;
    }
    // Stored values from the original landscape choices.
    static final int VIDEO_TURNED = 1;
    static final int VIDEO_FULLSCREEN = 2;
    static final int THEME_SYSTEM = 0;
    static final int THEME_LIGHT = 1;
    static final int THEME_DARK = 2;
    static final WorkspaceOptions DEFAULT = new Builder().build();

    final int swapMode, entryGesture, landscapeVideo, themeMode;
    final boolean keepOnLock, scrollSideTasks, showLunar, showTime, showDate, hideSideRecents;
    final boolean parkMainOnLaunch, followTopBarSide, dragShareEnabled;
    final boolean fullWidthKeyboard, fullWidthSystemBars;

    private WorkspaceOptions(Builder b) {
        swapMode = b.swapMode == FIXED_MAIN ? FIXED_MAIN : GROW_IN_PLACE;
        entryGesture = normalizeEntryGesture(b.entryGesture);
        keepOnLock = b.keepOnLock;
        scrollSideTasks = b.scrollSideTasks;
        showLunar = b.showLunar;
        landscapeVideo = b.landscapeVideo == VIDEO_FULLSCREEN ? VIDEO_FULLSCREEN : VIDEO_TURNED;
        hideSideRecents = b.hideSideRecents;
        parkMainOnLaunch = b.parkMainOnLaunch;
        themeMode = b.themeMode == THEME_LIGHT || b.themeMode == THEME_DARK ? b.themeMode : THEME_SYSTEM;
        followTopBarSide = b.followTopBarSide;
        dragShareEnabled = b.dragShareEnabled;
        showTime = b.showTime;
        showDate = b.showDate;
        fullWidthKeyboard = b.fullWidthKeyboard;
        fullWidthSystemBars = b.fullWidthSystemBars;
    }

    Builder toBuilder() { return new Builder(this); }

    static final class Builder {
        int swapMode;
        int entryGesture;
        boolean keepOnLock;
        boolean scrollSideTasks;
        boolean showLunar = true;
        int landscapeVideo = VIDEO_TURNED;
        boolean hideSideRecents;
        boolean parkMainOnLaunch;
        int themeMode;
        boolean followTopBarSide = true;
        boolean dragShareEnabled = true;
        boolean showTime = true;
        boolean showDate = true;
        boolean fullWidthKeyboard;
        boolean fullWidthSystemBars;

        Builder() {}

        private Builder(WorkspaceOptions source) {
            swapMode = source.swapMode;
            entryGesture = source.entryGesture;
            keepOnLock = source.keepOnLock;
            scrollSideTasks = source.scrollSideTasks;
            showLunar = source.showLunar;
            landscapeVideo = source.landscapeVideo;
            hideSideRecents = source.hideSideRecents;
            parkMainOnLaunch = source.parkMainOnLaunch;
            themeMode = source.themeMode;
            followTopBarSide = source.followTopBarSide;
            dragShareEnabled = source.dragShareEnabled;
            showTime = source.showTime;
            showDate = source.showDate;
            fullWidthKeyboard = source.fullWidthKeyboard;
            fullWidthSystemBars = source.fullWidthSystemBars;
        }

        WorkspaceOptions build() { return new WorkspaceOptions(this); }
    }

    WorkspaceOptions withSwapMode(int value) { Builder b = toBuilder(); b.swapMode = value; return b.build(); }
    WorkspaceOptions withEntryGesture(int value) { Builder b = toBuilder(); b.entryGesture = value; return b.build(); }
    WorkspaceOptions withKeepOnLock(boolean value) { Builder b = toBuilder(); b.keepOnLock = value; return b.build(); }
    WorkspaceOptions withScrollSideTasks(boolean value) { Builder b = toBuilder(); b.scrollSideTasks = value; return b.build(); }
    WorkspaceOptions withShowLunar(boolean value) { Builder b = toBuilder(); b.showLunar = value; return b.build(); }
    WorkspaceOptions withLandscapeVideo(int value) { Builder b = toBuilder(); b.landscapeVideo = value; return b.build(); }
    WorkspaceOptions withHideSideRecents(boolean value) { Builder b = toBuilder(); b.hideSideRecents = value; return b.build(); }
    WorkspaceOptions withParkMainOnLaunch(boolean value) { Builder b = toBuilder(); b.parkMainOnLaunch = value; return b.build(); }
    WorkspaceOptions withThemeMode(int value) { Builder b = toBuilder(); b.themeMode = value; return b.build(); }
    WorkspaceOptions withFollowTopBarSide(boolean value) { Builder b = toBuilder(); b.followTopBarSide = value; return b.build(); }
    WorkspaceOptions withDragShareEnabled(boolean value) { Builder b = toBuilder(); b.dragShareEnabled = value; return b.build(); }
    WorkspaceOptions withShowTime(boolean value) { Builder b = toBuilder(); b.showTime = value; return b.build(); }
    WorkspaceOptions withShowDate(boolean value) { Builder b = toBuilder(); b.showDate = value; return b.build(); }
    WorkspaceOptions withFullWidthKeyboard(boolean value) { Builder b = toBuilder(); b.fullWidthKeyboard = value; return b.build(); }
    WorkspaceOptions withFullWidthSystemBars(boolean value) { Builder b = toBuilder(); b.fullWidthSystemBars = value; return b.build(); }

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
