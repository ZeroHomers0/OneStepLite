package io.github.zerohomers0.onesteplite;

/** Stable module-provider identity used by content hooks and the module app. */
final class ContentProtocol {
    static final String MODULE = "io.github.zerohomers0.onesteplite";
    static final String AUTHORITY = MODULE + ".content";
    static final String ROOT_URI = "content://" + AUTHORITY;
    static final String RECOGNITION_USED = "recognize_used";
    static final String WECHAT_SHORTCUTS = "wechat_shortcuts";
    static final String OPEN_WECHAT_SHORTCUT = "open_wechat_shortcut";
    static final String RETAIN_DESKTOP_SHORTCUT = "retain_desktop_shortcut";
    static final String RELEASE_DESKTOP_SHORTCUT = "release_desktop_shortcut";

    private ContentProtocol() {}
}
