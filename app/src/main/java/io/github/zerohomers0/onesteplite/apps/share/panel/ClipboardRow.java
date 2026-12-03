package io.github.zerohomers0.onesteplite;

import android.content.Context;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** A compact clipboard item; the complete payload stays in ContentEntry, never in the label. */
final class ClipboardRow extends LinearLayout {
    ClipboardRow(Context context,ContentEntry entry) {
        super(context);setOrientation(HORIZONTAL);setGravity(Gravity.CENTER_VERTICAL);
        setPadding(dp(9),dp(4),dp(9),dp(4));ContentRowStyle.apply(this);
        if(entry.thumbnail!=null) {
            ImageView image=new ImageView(context);image.setImageBitmap(entry.thumbnail);image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            addView(image,new LayoutParams(dp(30),dp(36)));
        } else if(entry.text==null) {
            TextView icon=new TextView(context);icon.setText("文件");icon.setTextSize(11);
            icon.setTextColor(HyperOsStyle.CONTROL_ACCENT);icon.setGravity(Gravity.CENTER);
            icon.setBackground(HyperOsStyle.controlButton(context,false,8));addView(icon,new LayoutParams(dp(30),dp(36)));
        }
        TextView text=new TextView(context);text.setText(entry.label);text.setTextSize(12);
        text.setTextColor(HyperOsStyle.textPrimary(context));text.setSingleLine(true);text.setIncludeFontPadding(false);
        text.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout body=new LinearLayout(context);body.setOrientation(VERTICAL);body.addView(text);
        LayoutParams label=new LayoutParams(0,-2,1);
        if(entry.thumbnail!=null || entry.text==null)label.setMarginStart(dp(10));
        addView(body,label);
    }

    void setActions(java.util.function.BooleanSupplier available,Runnable split,Runnable delete) {
        LinearLayout actions=new LinearLayout(getContext());
        actions.setGravity(Gravity.CENTER_VERTICAL);
        if(split!=null)actions.addView(action("分词",split));
        actions.addView(action("删除",delete));
        actions.setVisibility(GONE);
        TextView more=new TextView(getContext());
        more.setText("⋮");
        more.setTextSize(20);
        more.setTextColor(HyperOsStyle.textSecondary(getContext()));
        more.setGravity(Gravity.CENTER);
        more.setContentDescription("剪贴板条目操作");
        more.setOnClickListener(view->{
            if(available.getAsBoolean())actions.setVisibility(actions.getVisibility()==VISIBLE?GONE:VISIBLE);
        });
        addView(more,new LayoutParams(dp(44),dp(44)));
        addView(actions,new LayoutParams(-2,-1));
    }

    private TextView action(String label,Runnable callback) {
        TextView button=WorkspacePopupStyle.action(getContext(),label,false,callback);
        button.setMinimumWidth(dp(48));
        return button;
    }

    private int dp(int value){return HyperOsStyle.dp(getContext(),value);}
}
