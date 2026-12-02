package io.github.zerohomers0.onesteplite;

import android.content.Context;
import android.text.TextUtils;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Native file row shared by the workspace and offline component screenshot harness. */
final class RecentFileRow extends LinearLayout {
    RecentFileRow(Context context,ContentEntry entry) {
        super(context);setOrientation(HORIZONTAL);setGravity(Gravity.CENTER_VERTICAL);
        setPadding(dp(9),dp(4),dp(9),dp(4));ContentRowStyle.apply(this);
        String type=RecentFilePolicy.type(entry.label,entry.mime);
        LinearLayout lines=new LinearLayout(context);lines.setOrientation(VERTICAL);
        addView(lines,new LayoutParams(-1,-2));
        lines.addView(new FileName(context,entry.label),new LayoutParams(-1,-2));
        String time=entry.addedAt<=0?"":RecentFilePolicy.age(entry.addedAt,System.currentTimeMillis());
        TextView metadata=new TextView(context);metadata.setText(metadata(type,entry.bytes,time));metadata.setTextSize(10);
        metadata.setTextColor(HyperOsStyle.textSecondary(context));metadata.setPadding(0,dp(2),0,0);metadata.setIncludeFontPadding(false);
        metadata.setMaxLines(1);metadata.setEllipsize(android.text.TextUtils.TruncateAt.END);lines.addView(metadata);
        setContentDescription(entry.label+"，"+metadata.getText()+"，长按拖曳分享");
    }
    private static final class FileName extends TextView {
        private final String stem,extension;

        FileName(Context context,String label) {
            super(context);
            int suffix=label.lastIndexOf('.');
            boolean hasExtension=suffix>0 && suffix<label.length()-1;
            stem=hasExtension?label.substring(0,suffix):label;
            extension=hasExtension?label.substring(suffix):"";
            setTextSize(12);
            setTextColor(HyperOsStyle.textPrimary(context));
            setSingleLine(true);
            setIncludeFontPadding(false);
        }

        @Override protected void onMeasure(int widthSpec,int heightSpec) {
            float width=MeasureSpec.getMode(widthSpec)==MeasureSpec.UNSPECIFIED
                    ?Float.MAX_VALUE:Math.max(0,MeasureSpec.getSize(widthSpec)-getCompoundPaddingLeft()-getCompoundPaddingRight());
            String shown=TextUtils.ellipsize(stem,getPaint(),Math.max(0,width-getPaint().measureText(extension)),
                    TextUtils.TruncateAt.END).toString()+extension;
            if(!TextUtils.equals(getText(),shown))setText(shown);
            super.onMeasure(widthSpec,heightSpec);
        }
    }
    private static String metadata(String type,long bytes,String time) {
        return type+" · "+RecentFilePolicy.size(bytes)+(time.isEmpty()?"":" · "+time);
    }
    private int dp(int value){return Math.round(HyperOsStyle.dp(getContext(),value));}
}
