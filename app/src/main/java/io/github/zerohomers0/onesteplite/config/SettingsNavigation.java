package io.github.zerohomers0.onesteplite;

/** Keeps shortcut links tied to the page that opened them, including after rotation. */
final class SettingsNavigation {
    static final int HOME = 0, SWAP = 3, GESTURE = 5, LANDSCAPE = 6, APPS = 7, SHARE = 8;
    static final int ABOUT = 10, WINDOWS = 11, TOP_BAR = 12, APPEARANCE = 13, SHARING = 14;
    static final int CONTACTS = 15, LEGACY_MINI_PROGRAMS_PAGE = 16;
    static final int SHORTCUTS = 17, ADVANCED = 18;
    private int editorOrigin;

    SettingsNavigation(int origin) {
        editorOrigin = origin == CONTACTS ? CONTACTS : origin == SHARING ? SHARING : SHORTCUTS;
    }

    int origin() { return editorOrigin; }

    void entering(int from, int to) {
        if (to == APPS || to == SHARE) {
            if (from == CONTACTS || from == SHORTCUTS || from == SHARING) editorOrigin = from;
        }
    }

    int parent(int screen) {
        return switch (screen) {
            case LANDSCAPE -> WINDOWS;
            case CONTACTS -> SHORTCUTS;
            case APPS, SHARE -> editorOrigin;
            default -> HOME;
        };
    }
}
