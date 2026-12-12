package io.github.zerohomers0.onesteplite;

import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.Switch;
import android.widget.TextView;

/** Shared settings rows, dialogs and theme resources. */
abstract class SettingsComponents extends FrameLayout {
    static final int BLUE = HyperOsStyle.CONTROL_ACCENT;
    final SettingsActivity activity;
    final boolean dark;
    final int primary, secondary, surface;
    LinearLayout content;
    final int dividerColor, radius;

    SettingsComponents(SettingsActivity activity) {
        super(activity);
        this.activity = activity;
        dark = HyperOsStyle.dark(activity);
        primary = activity.settingsColor("miuix_preference_primary_text_color_" + (dark ? "dark" : "light"),
                dark ? 0xfff4f5f8 : 0xff000000);
        secondary = activity.settingsColor("miuix_preference_secondary_text_color_" + (dark ? "dark" : "light"),
                dark ? 0xffb3b8c5 : 0xff626873);
        surface = dark ? 0xff1b1d23 : 0xffffffff;
        radius = activity.settingsDimension("miuix_theme_radius_common", 16);
        dividerColor = dark ? 0x16ffffff : 0x0e000000;
    }

    void switchOption(LinearLayout group, String label, String detail, boolean checked,
            java.util.function.Consumer<Boolean> save) {
        group.addView(switchRow(label, detail, checked, save));
    }

    LinearLayout switchRow(String label, String detail, boolean checked,
            java.util.function.Consumer<Boolean> save) {
        LinearLayout item=row(), labels=optionLabels(label,detail);
        if (detail != null) item.setMinimumHeight(dp(68));
        LinearLayout.LayoutParams textBounds=new LinearLayout.LayoutParams(0,-2,1);
        textBounds.setMarginEnd(dp(16));item.addView(labels,textBounds);
        Switch toggle=WorkspaceSwitch.create(activity,label,checked);
        item.addView(toggle,new LinearLayout.LayoutParams(-2,-2));
        final String description=label+"，"+(detail==null?"":detail+"，");
        item.setContentDescription(description+(checked?"已开启":"已关闭"));
        toggle.setOnCheckedChangeListener((button,value)->{
            item.setContentDescription(description+(value?"已开启":"已关闭"));
            save.accept(value);
        });
        item.setOnClickListener(v->toggle.toggle());
        return item;
    }

    LinearLayout optionLabels(String label,String detail) {
        return optionLabels(label, detail == null ? null : text(detail,WorkspacePopupStyle.SUPPORT_SP,secondary));
    }

    private LinearLayout optionLabels(String label,TextView detail) {
        LinearLayout labels=new LinearLayout(activity);labels.setOrientation(LinearLayout.VERTICAL);
        TextView title=text(label,WorkspacePopupStyle.TITLE_SP,primary);title.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        labels.addView(title);
        if(detail!=null) {
            LinearLayout.LayoutParams bounds=new LinearLayout.LayoutParams(-1,-2);bounds.topMargin=dp(4);
            labels.addView(detail,bounds);
        }
        return labels;
    }

    /** All selection pages share the system indicator, spacing, labels and click target. */
    void choiceOption(LinearLayout group,String label,String detail,boolean checked,
            boolean enabled,Runnable select) {
        LinearLayout item=row();
        if (detail != null) item.setMinimumHeight(dp(68));
        LinearLayout labels=optionLabels(label,detail);
        LinearLayout.LayoutParams labelBounds=new LinearLayout.LayoutParams(0,-2,1);
        labelBounds.setMarginEnd(dp(16));item.addView(labels,labelBounds);
        RadioButton radio=new RadioButton(activity);
        Drawable indicator=activity.settingsDrawable("miuix_appcompat_btn_radio_"+(dark?"dark":"light"));
        if(indicator!=null) {radio.setButtonDrawable(indicator);radio.setButtonTintList(null);}
        else radio.setButtonTintList(ColorStateList.valueOf(checked?BLUE:secondary));
        radio.setChecked(checked);radio.setEnabled(enabled);
        radio.setContentDescription(detail==null?label:label+"，"+detail);
        item.addView(radio,new LinearLayout.LayoutParams(-2,-2));
        item.setEnabled(enabled);item.setAlpha(enabled?1f:.45f);
        if(enabled) {item.setOnClickListener(v->select.run());radio.setOnClickListener(v->select.run());}
        group.addView(item);
    }

    void diagramOption(String title,String detail,boolean selected,boolean enabled,View diagram,Runnable select) {
        LinearLayout group=card();
        choiceOption(group,title,detail,selected,enabled,select);
        addDiagram(group,diagram,enabled);
        if(enabled) {group.setOnClickListener(v->select.run());diagram.setOnClickListener(v->select.run());}
        add(group,0,14);
    }

    void addDiagram(LinearLayout group,View diagram,boolean enabled) {
        LinearLayout.LayoutParams preview=new LinearLayout.LayoutParams(-1,dp(206));
        preview.leftMargin=preview.rightMargin=dp(12);preview.bottomMargin=dp(12);
        diagram.setAlpha(enabled?1f:.45f);group.addView(diagram,preview);
    }

    void previewNote(String value) {
        TextView note=text(value,12,secondary);
        note.setPadding(dp(16),dp(2),dp(16),0);add(note,0,0);
    }


    LinearLayout card() {
        LinearLayout group = new LinearLayout(activity);
        group.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable material = new GradientDrawable();
        material.setColor(surface);
        material.setCornerRadius(radius);
        group.setBackground(material);
        group.setClipToOutline(true);
        return group;
    }

    LinearLayout row() {
        LinearLayout row = new LinearLayout(activity);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(Math.max(dp(56), activity.settingsDimension("miuix_preference_item_min_height", 56)));
        row.setPadding(dp(20), dp(12), dp(20), dp(12));
        row.setBackground(new RippleDrawable(ColorStateList.valueOf(dark ? 0x18ffffff : 0x0b000000),
                null, shape(0xffffffff, 0)));
        return row;
    }

    LinearLayout menu(LinearLayout group, String title, String summary, Runnable action) {
        return menuRow(group,title,summary==null?null:text(summary,12,secondary),v -> action.run());
    }

    LinearLayout menuRow(LinearLayout group,String title,TextView summary,View.OnClickListener action) {
        LinearLayout row = row();
        if (summary != null) row.setMinimumHeight(dp(68));
        LinearLayout labels = optionLabels(title, summary);
        row.addView(labels, new LinearLayout.LayoutParams(0, -2, 1));
        View arrow = new View(activity);
        arrow.setBackground(new Chevron());
        arrow.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.addView(arrow, new LinearLayout.LayoutParams(dp(22), dp(22)));
        row.setContentDescription(summary == null ? title : title+"，"+summary.getText());
        row.setOnClickListener(action);
        group.addView(row);
        return row;
    }

    void divider(LinearLayout group) {
        View divider = new View(activity);
        divider.setBackgroundColor(dividerColor);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(.5f));
        lp.leftMargin = lp.rightMargin = dp(20);
        group.addView(divider, lp);
    }

    void section(String title) {
        TextView section = text(title, 13, secondary);
        section.setPadding(dp(16), dp(8), dp(16), 0);
        section.setAccessibilityHeading(true);
        add(section, 0, 8);
    }

    android.app.Dialog showChoiceDialog(String title,java.util.List<String> labels,int current,
            java.util.function.IntConsumer select) {
        return showChoiceDialog(title, labels, current, false, select);
    }

    android.app.Dialog showChoiceDialog(String title,java.util.List<String> labels,int current,
            boolean allowReselect, java.util.function.IntConsumer select) {
        android.app.Dialog dialog=new android.app.Dialog(activity);
        dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        LinearLayout body=new LinearLayout(activity);body.setOrientation(LinearLayout.VERTICAL);
        WorkspacePopupStyle.decorate(body,null);
        WorkspacePopupStyle.heading(body,title,dialog::dismiss);
        LinearLayout choices=card();
        for(int index=0;index<labels.size();index++){
            int choice=index;
            if(index>0)divider(choices);
            choiceOption(choices,labels.get(index),null,current==index,true,()->{
                dialog.dismiss();
                if(allowReselect || choice!=current)select.accept(choice);
            });
        }
        android.widget.ScrollView list = new android.widget.ScrollView(activity);
        list.addView(choices);
        body.addView(list,new LinearLayout.LayoutParams(-1,-2));
        dialog.setContentView(body);dialog.show();
        android.view.Window window=dialog.getWindow();
        if(window!=null){WorkspacePopupStyle.size(window,activity);window.setLayout(WorkspacePopupStyle.width(activity),-2);}
        return dialog;
    }

    TextView text(String value, int size, int color) {
        TextView text = new TextView(activity);
        text.setText(value); text.setTextSize(size); text.setTextColor(color);
        text.setIncludeFontPadding(false);
        text.setLineSpacing(dp(2), 1f);
        return text;
    }

    void add(View view, int top, int bottom) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(top); lp.bottomMargin = dp(bottom);
        content.addView(view, lp);
    }

    GradientDrawable shape(int color, float radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color); shape.setCornerRadius(dp(radius));
        return shape;
    }

    int dp(float value) { return Math.max(value > 0 ? 1 : 0, Math.round(value * getResources().getDisplayMetrics().density)); }

    private final class Chevron extends Drawable {
        final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
        @Override public void draw(Canvas canvas) {
            paint.setColor(secondary); paint.setStrokeWidth(dp(1.6f)); paint.setStrokeCap(Paint.Cap.ROUND);
            float x = getBounds().exactCenterX(), y = getBounds().exactCenterY();
            canvas.drawLine(x - dp(2), y - dp(4), x + dp(2), y, paint);
            canvas.drawLine(x + dp(2), y, x - dp(2), y + dp(4), paint);
        }
        @Override public void setAlpha(int alpha) { paint.setAlpha(alpha); }
        @Override public void setColorFilter(ColorFilter filter) { paint.setColorFilter(filter); }
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
