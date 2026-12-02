package io.github.zerohomers0.onesteplite;

import android.content.Context;
import android.view.View;

/** Equal-height content rows use a thin divider and a pressed background. */
final class ContentRowStyle {
    private ContentRowStyle(){}
    static int height(Context context) {
        return Math.max(HyperOsStyle.dp(context,68),Math.round(44*context.getResources().getDisplayMetrics().scaledDensity)+HyperOsStyle.dp(context,24));
    }
    static void apply(View view) {
        Context context=view.getContext();view.setMinimumHeight(height(context));
        android.graphics.drawable.GradientDrawable fill=new android.graphics.drawable.GradientDrawable();
        fill.setColor(HyperOsStyle.controlFill(context,false));
        android.graphics.drawable.LayerDrawable divider=new android.graphics.drawable.LayerDrawable(
                new android.graphics.drawable.Drawable[]{fill});
        divider.setLayerHeight(0,HyperOsStyle.dp(context,1));
        divider.setLayerGravity(0,android.view.Gravity.BOTTOM);
        view.setBackground(new android.graphics.drawable.RippleDrawable(
                android.content.res.ColorStateList.valueOf(0x183482ff),divider,
                new android.graphics.drawable.ColorDrawable(android.graphics.Color.WHITE)));
    }
}
