package io.github.zerohomers0.onesteplite;

import android.content.Context;
import android.view.View;

/** Shared card shape and touch height for files and clipboard entries. */
final class ContentRowStyle {
    private ContentRowStyle(){}
    static int height(Context context) {
        return Math.max(HyperOsStyle.dp(context,48),Math.round(36*context.getResources().getDisplayMetrics().scaledDensity)+HyperOsStyle.dp(context,12));
    }
    static void apply(View view) {
        Context context=view.getContext();view.setMinimumHeight(height(context));
        android.graphics.drawable.GradientDrawable fill=new android.graphics.drawable.GradientDrawable();
        fill.setColor(HyperOsStyle.controlFill(context,false));
        fill.setCornerRadius(HyperOsStyle.dp(context,12));
        view.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x183482ff),fill,null));
    }
}
