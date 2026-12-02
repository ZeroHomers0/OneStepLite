package io.github.zerohomers0.onesteplite;

import android.content.Context;
import android.view.Gravity;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** A compact clipboard item; the complete payload stays in ContentEntry, never in the label. */
final class ClipboardRow extends LinearLayout {
    private IconButton copy;

    ClipboardRow(Context context,ContentEntry entry) {
        super(context);setOrientation(HORIZONTAL);setGravity(Gravity.CENTER_VERTICAL);
        setPadding(dp(10),dp(7),dp(10),dp(7));ContentRowStyle.apply(this);
        if(entry.thumbnail!=null) {
            ImageView image=new ImageView(context);image.setImageBitmap(entry.thumbnail);image.setScaleType(ImageView.ScaleType.CENTER_CROP);
            addView(image,new LayoutParams(dp(30),dp(36)));
        } else if(entry.text==null) {
            TextView icon=new TextView(context);icon.setText("文件");icon.setTextSize(11);
            icon.setTextColor(HyperOsStyle.CONTROL_ACCENT);icon.setGravity(Gravity.CENTER);
            icon.setBackground(HyperOsStyle.controlButton(context,false,8));addView(icon,new LayoutParams(dp(30),dp(36)));
        }
        TextView text=new TextView(context);text.setText(entry.label);text.setTextSize(WorkspacePopupStyle.BODY_SP);
        text.setTextColor(HyperOsStyle.textPrimary(context));text.setMaxLines(2);text.setIncludeFontPadding(false);
        text.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout body=new LinearLayout(context);body.setOrientation(VERTICAL);body.addView(text);
        if(entry.addedAt>0) {
            TextView time=new TextView(context);
            time.setText(RecentFilePolicy.age(entry.addedAt,System.currentTimeMillis()));
            time.setTextColor(HyperOsStyle.textSecondary(context));time.setTextSize(WorkspacePopupStyle.META_SP);
            time.setIncludeFontPadding(false);body.addView(time);
        }
        LayoutParams label=new LayoutParams(0,-2,1);
        if(entry.thumbnail!=null || entry.text==null)label.setMarginStart(dp(10));
        addView(body,label);
    }

    void setCopyAction(Runnable action) {
        copy=new IconButton(getContext(),IconButton.COPY,"复制全文");
        copy.setTooltipText("复制全文");
        copy.setIconColor(HyperOsStyle.textSecondary(getContext()));
        android.util.TypedValue background=new android.util.TypedValue();
        if(getContext().getTheme().resolveAttribute(android.R.attr.selectableItemBackground,background,true))
            copy.setBackgroundResource(background.resourceId);
        copy.setOnClickListener(v->action.run());
        LayoutParams size=new LayoutParams(dp(44),dp(44));size.setMarginStart(dp(4));
        addView(copy,size);
    }

    void setSelecting(boolean selecting) {
        if(copy!=null)copy.setVisibility(selecting?GONE:VISIBLE);
    }
    private int dp(int value){return HyperOsStyle.dp(getContext(),value);}
}
