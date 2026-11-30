package io.github.zerohomers0.onesteplite;

import android.content.Context;
import android.graphics.Rect;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

/** One dismissible overlay with the same icon controls as the top exit plate. */
final class SideActionMenu extends FrameLayout {
    private static final int TOUCH_DP = 48;
    private static final int PLATE_DP = 28;
    private static final float GLYPH_DP = 17f;
    private final View shade;
    private final LinearLayout buttons;

    SideActionMenu(Context context, int[] slot, int width, int height, int top,
            boolean paused, boolean muted, boolean audioAvailable,
            Runnable pause, Runnable mute, Runnable close) {
        super(context);
        setClickable(true);
        setOnClickListener(view -> close.run());
        setFocusableInTouchMode(true);
        setOnKeyListener((view, code, event) -> {
            if (code != KeyEvent.KEYCODE_BACK) return false;
            if (event.getAction() == KeyEvent.ACTION_UP) close.run();
            return true;
        });
        int size = HyperOsStyle.dp(context, TOUCH_DP);
        shade = shade(context, slot, width, height, top);
        buttons = new LinearLayout(context);
        buttons.setOrientation(LinearLayout.VERTICAL);
        IconButton playback = IconButton.topControl(context, paused ? IconButton.PLAY : IconButton.PAUSE,
                paused ? "继续小窗" : "暂停小窗", TOUCH_DP, PLATE_DP, GLYPH_DP, pause);
        IconButton audio = IconButton.topControl(context, muted ? IconButton.SOUND : IconButton.MUTE,
                muted ? "解除小窗静音" : audioAvailable ? "小窗静音" : "当前小窗音频不可单独控制",
                TOUCH_DP, PLATE_DP, GLYPH_DP, mute);
        audio.setEnabled(audioAvailable || muted);
        if (!audio.isEnabled()) audio.setAlpha(.45f);
        buttons.addView(playback, new LinearLayout.LayoutParams(size, size));
        buttons.addView(audio, new LinearLayout.LayoutParams(size, size));
        int x = (slot[0] + slot[2] - size) / 2;
        int centerY = (Math.max(top, slot[1]) + Math.min(height, slot[3])) / 2;
        LayoutParams position = new LayoutParams(size, 2 * size, android.view.Gravity.TOP | android.view.Gravity.LEFT);
        position.leftMargin = Math.max(0, Math.min(width - size, x));
        position.topMargin = Math.max(top, Math.min(height - 2 * size, centerY - size));
        addView(buttons, position);
        requestFocus();
    }

    private View shade(Context context, int[] slot, int width, int height, int top) {
        View dim = new View(context);
        GradientDrawable background = new GradientDrawable();
        background.setColor(0x33000000);
        background.setCornerRadius(HyperOsStyle.dp(context, 14));
        dim.setBackground(background);
        dim.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        int slotWidth = Math.max(0, slot[2] - slot[0]), slotHeight = Math.max(0, slot[3] - slot[1]);
        LayoutParams position = new LayoutParams(slotWidth, slotHeight, Gravity.TOP | Gravity.LEFT);
        position.leftMargin = slot[0];
        position.topMargin = slot[1];
        Rect clip = new Rect(Math.max(0, -slot[0]), Math.max(0, top - slot[1]),
                Math.min(slotWidth, width - slot[0]), Math.min(slotHeight, height - slot[1]));
        if (clip.isEmpty()) clip.setEmpty();
        dim.setClipBounds(clip);
        dim.setAlpha(0);
        addView(dim, position);
        dim.animate().alpha(1).setDuration(OverlayMotionSpec.RELEASE_MS).start();
        return dim;
    }

    void fadeOut(Runnable finished) {
        setOnClickListener(null);
        setClickable(false);
        setOnKeyListener(null);
        setFocusable(false);
        buttons.setVisibility(INVISIBLE);
        cancelFade();
        shade.animate().alpha(0).setDuration(OverlayMotionSpec.RELEASE_MS).withEndAction(finished).start();
    }

    void cancelFade() {
        shade.animate().withEndAction(null).cancel();
    }
}
