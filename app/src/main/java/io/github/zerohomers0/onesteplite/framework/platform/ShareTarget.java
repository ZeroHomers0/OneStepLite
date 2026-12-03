package io.github.zerohomers0.onesteplite;

import android.content.ComponentName;
import android.graphics.drawable.Drawable;

/** Worker-loaded share metadata keeps package lookups and icon decoding off pointer callbacks. */
final class ShareTarget {
    // Preserve existing share-bar selections.
    private static final String WECHAT_TEXT_KEY="unavailable-wechat-contact:";
    final ComponentName component;
    final String label;
    final Drawable icon;
    final boolean enabled;
    final String unavailableReason;
    private final String key;

    ShareTarget(ComponentName component,String label,Drawable icon,boolean enabled) {
        this(component,label,icon,enabled,"");
    }
    ShareTarget(ComponentName component,String label,Drawable icon,boolean enabled,String reason) {
        this(component,label,icon,enabled,reason,component.flattenToString());
    }
    ShareTarget(ComponentName component,String label,Drawable icon,boolean enabled,String reason,String key) {
        this.component=component;this.label=label;this.icon=icon;this.enabled=enabled;unavailableReason=reason;
        this.key=key;
    }
    String key(){return key;}
    static String wechatTextKey(String shortcutKey){return WECHAT_TEXT_KEY+shortcutKey;}
    static boolean isWechatTextKey(String key){return key.startsWith(WECHAT_TEXT_KEY);}
    static String wechatTextShortcut(ComponentName target){
        String route=target.getClassName();
        return "com.tencent.mm".equals(target.getPackageName()) && isWechatTextKey(route)
                ?route.substring(WECHAT_TEXT_KEY.length()):null;
    }
}
