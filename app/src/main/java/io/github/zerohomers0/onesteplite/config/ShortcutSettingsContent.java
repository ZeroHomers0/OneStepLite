package io.github.zerohomers0.onesteplite;

import android.app.Dialog;
import android.content.Context;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.Switch;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

/** Full-page shortcut preferences share the outer Settings spacing, cards and typography. */
final class ShortcutSettingsContent extends LinearLayout {
    private static final List<String> MODE_LABELS=List.of("手动","按常用排序","自动＋置顶");
    private final LinkedHashSet<String> chosen=new LinkedHashSet<>();
    private final LinkedHashSet<String> preview=new LinkedHashSet<>();
    private final List<ShareTarget> targets;
    private final java.util.Map<ShareTarget,Integer> rank=new java.util.IdentityHashMap<>();
    private List<String> manual,pins;
    private QuickAppOrder.Mode mode;
    private final List<ShareTarget> rows;
    private final TextView count;
    private final TextView help,modeLabel;
    private final View modeRow;
    private Dialog choiceDialog;
    private final PinnedAppEditor pinned;
    private final Runnable persist;
    private final int primary,secondary,surface,dividerColor,radius;
    private final BaseAdapter adapter;
    private int category;
    private String query="";

    ShortcutSettingsContent(Context context,List<ShareTarget> targets,QuickAppOrder.Configuration configuration,
            boolean applications,Runnable persist,WorkspaceSettingsPage settings) {
        super(context);this.targets=targets;this.persist=persist;rows=new ArrayList<>(targets);
        for(int index=0;index<targets.size();index++)rank.put(targets.get(index),index);
        primary=settings.primary; secondary=settings.secondary; surface=settings.surface;
        dividerColor=settings.dividerColor; radius=settings.radius;
        setOrientation(VERTICAL);
        mode=configuration.mode();
        manual=QuickAppOrder.visibleLimit(configuration.manual());pins=QuickAppOrder.visibleLimit(configuration.pinned());
        loadSelection();

        LinearLayout header=new LinearLayout(context);header.setOrientation(VERTICAL);
        LinearLayout modeCard=settings.card();
        modeLabel=text("",12,secondary);
        modeRow=settings.menuRow(modeCard,"排序方式",modeLabel,v -> openModeDialog(settings));
        header.addView(modeCard,new LayoutParams(-1,-2));
        help=text("",12,secondary);help.setPadding(dp(16),dp(10),dp(16),0);header.addView(help);
        count=heading("",16);header.addView(count);
        java.util.Map<String,QuickApp> apps=new java.util.LinkedHashMap<>();
        for(ShareTarget target:targets)apps.put(target.key(),QuickApp.shortcut(target.label,target.component,target.icon));
        pinned=new PinnedAppEditor(context,apps,chosen,this::changed);addPreview(header,pinned);
        pinned.setAutomatic(preview);
        EditText search=addSearch(header,applications);
        header.addView(categoryHeading(settings,applications));

        ListView list=new ListView(context);list.setDivider(null);list.setVerticalScrollBarEnabled(false);
        list.setItemsCanFocus(true);
        list.addHeaderView(header,null,false);
        adapter=createAdapter();list.setAdapter(adapter);addView(list,new LayoutParams(-1,0,1));
        updateMode();
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int before,int after){}
            public void afterTextChanged(Editable s){}
            public void onTextChanged(CharSequence s,int start,int before,int count){
                query=s.toString().toLowerCase(java.util.Locale.ROOT);
                filterRows(applications);
            }
        });
    }

    private View categoryHeading(WorkspaceSettingsPage settings,boolean applications) {
        List<String> categories=applications?List.of("全部","普通应用","已导入快捷方式"):
                List.of("全部","联系人","应用分享","内置操作");
        LinearLayout bar=new LinearLayout(getContext());
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(16),0,dp(4),0);
        LayoutParams bounds=new LayoutParams(-1,dp(48));
        bounds.topMargin=dp(8);
        bar.setLayoutParams(bounds);
        TextView title=text(applications?"全部应用":"全部分享入口",13,secondary);
        title.setAccessibilityHeading(true);
        bar.addView(title,new LayoutParams(0,-2,1));
        FilterButton filter=new FilterButton(getContext());
        filter.setFocusable(true);
        filter.setTint(secondary);
        filter.setContentDescription("筛选类型，全部");
        filter.setTooltipText("筛选类型");
        android.util.TypedValue ripple=new android.util.TypedValue();
        if(getContext().getTheme().resolveAttribute(android.R.attr.selectableItemBackgroundBorderless,ripple,true))
            filter.setBackgroundResource(ripple.resourceId);
        filter.setOnClickListener(view->showChoice(settings,"筛选类型",categories,category,index->{
                category=index;
                filter.setTint(index==0?secondary:HyperOsStyle.CONTROL_ACCENT);
                filter.setContentDescription("筛选类型，"+categories.get(index));
                filter.setTooltipText("筛选类型 · "+categories.get(index));
                filterRows(applications);
        }));
        bar.addView(filter,new LayoutParams(dp(48),dp(48)));
        return bar;
    }

    private static final class FilterButton extends View {
        private final android.graphics.Paint paint = new android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG);
        private final android.graphics.Path funnel = new android.graphics.Path();

        FilterButton(Context context) {
            super(context);
            paint.setStyle(android.graphics.Paint.Style.STROKE);
            paint.setStrokeJoin(android.graphics.Paint.Join.ROUND);
            paint.setStrokeWidth(1.8f);
            funnel.moveTo(4,5);
            funnel.lineTo(20,5);
            funnel.lineTo(14,12);
            funnel.lineTo(14,18);
            funnel.lineTo(10,20);
            funnel.lineTo(10,12);
            funnel.close();
        }

        void setTint(int color) {
            paint.setColor(color);
            invalidate();
        }

        @Override protected void onDraw(android.graphics.Canvas canvas) {
            super.onDraw(canvas);
            float size=HyperOsStyle.dp(getContext(),22);
            int save=canvas.save();
            canvas.translate((getWidth()-size)/2,(getHeight()-size)/2);
            canvas.scale(size/24,size/24);
            canvas.drawPath(funnel,paint);
            canvas.restoreToCount(save);
        }
    }

    private void filterRows(boolean applications) {
        rows.clear();
        for(ShareTarget target:targets) {
            int type;
            if(applications)type=target.key().startsWith("contact-shortcut:")?2:1;
            else if(ShareTarget.isWechatTextKey(target.key())
                    || target.component.getClassName().contains("#conversation:"))type=1;
            else type=ContentProtocol.MODULE.equals(target.component.getPackageName())?3:2;
            if((category==0 || type==category) && target.label.toLowerCase(java.util.Locale.ROOT).contains(query))
                rows.add(target);
        }
        adapter.notifyDataSetChanged();
    }

    private void openModeDialog(WorkspaceSettingsPage settings) {
        showChoice(settings,"排序方式",MODE_LABELS,mode.ordinal(),
                index->switchMode(QuickAppOrder.Mode.values()[index]));
    }

    private void showChoice(WorkspaceSettingsPage settings,String title,List<String> choices,int selected,
            java.util.function.IntConsumer action) {
        if(choiceDialog!=null && choiceDialog.isShowing())return;
        choiceDialog=settings.showChoiceDialog(title,choices,selected,action);
        choiceDialog.setOnDismissListener(dialog->{if(choiceDialog==dialog)choiceDialog=null;});
    }

    @Override protected void onDetachedFromWindow() {
        if(choiceDialog!=null){choiceDialog.dismiss();choiceDialog=null;}
        super.onDetachedFromWindow();
    }

    private EditText addSearch(LinearLayout header,boolean applications) {
        EditText search=new EditText(getContext());WorkspacePopupStyle.styleSearch(search);
        search.setHint(applications?"搜索应用":"搜索分享入口");search.setPadding(dp(20),0,dp(20),0);
        search.setBackground(card());LayoutParams searchBounds=new LayoutParams(-1,dp(52));
        searchBounds.topMargin=dp(16);header.addView(search,searchBounds);
        return search;
    }

    private void addPreview(LinearLayout header,PinnedAppEditor rail) {
        rail.setPadding(dp(8),dp(4),dp(8),dp(4));rail.setBackground(card());
        header.addView(rail,new LayoutParams(-1,dp(64)));
    }

    private TextView heading(String label,int top) {
        TextView heading=text(label,13,secondary);heading.setPadding(dp(16),dp(top),dp(16),dp(8));
        return heading;
    }

    QuickAppOrder.Configuration configuration() {
        return new QuickAppOrder.Configuration(mode,mode==QuickAppOrder.Mode.MANUAL?new ArrayList<>(chosen):manual,
                mode==QuickAppOrder.Mode.PINNED?new ArrayList<>(chosen):pins);
    }

    private void switchMode(QuickAppOrder.Mode next) {
        if(next==mode)return;
        var current=configuration();manual=current.manual();pins=current.pinned();mode=next;
        loadSelection();updateMode();persist.run();
    }

    private void loadSelection() {
        chosen.clear();
        if(mode==QuickAppOrder.Mode.MANUAL)chosen.addAll(QuickAppOrder.visibleLimit(manual));
        if(mode==QuickAppOrder.Mode.PINNED)chosen.addAll(QuickAppOrder.visibleLimit(pins));
    }

    private void updateMode() {
        String current=MODE_LABELS.get(mode.ordinal());
        modeLabel.setText(current);
        modeRow.setContentDescription("排序方式，"+current);
        help.setText(switch(mode){
            case MANUAL->"勾选要显示的项目，长按图标调整顺序";
            case AUTOMATIC->"按近期使用情况显示，最多 20 项";
            case PINNED->"长按调整置顶顺序，其余项目按常用补足，合计最多 20 项";
        });
        pinned.setEmptyLabel(mode==QuickAppOrder.Mode.AUTOMATIC?"暂无可用项":
                mode==QuickAppOrder.Mode.PINNED?"从下方列表选择置顶项":"从下方列表选择要显示的项目");
        refreshOrder();
    }

    private BaseAdapter createAdapter(){return new BaseAdapter(){
        public int getCount(){return rows.size();}public Object getItem(int p){return rows.get(p);}public long getItemId(int p){return p;}
        public View getView(int p, View old, ViewGroup parent) {
            TargetRow holder = old instanceof TargetRow recycled ? recycled : new TargetRow();
            holder.bind(rows.get(p), p == 0, p == rows.size() - 1);
            return holder;
        }
        @Override public void notifyDataSetChanged(){
            java.util.Map<String,Integer> order=new java.util.HashMap<>();int i=0;for(String key:chosen)order.put(key,i++);
            rows.sort(java.util.Comparator.<ShareTarget>comparingInt(item->order.getOrDefault(item.key(),Integer.MAX_VALUE))
                    .thenComparingInt(rank::get));
            super.notifyDataSetChanged();
        }
    };}

    private final class TargetRow extends LinearLayout {
        final LinearLayout row = new LinearLayout(getContext());
        final ImageView icon = new ImageView(getContext());
        final TextView name = text("",16,primary);
        final TextView detail = text("",12,secondary);
        final Switch toggle = WorkspaceSwitch.create(getContext(),"",false);
        final View line = new View(getContext());
        final GradientDrawable background = new GradientDrawable();
        private ShareTarget target;
        private boolean binding;

        TargetRow() {
            super(ShortcutSettingsContent.this.getContext());
            setOrientation(VERTICAL);
            background.setColor(surface);
            setBackground(background);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(20),dp(8),dp(20),dp(8));
            row.addView(icon,new LayoutParams(dp(36),dp(36)));
            LinearLayout labels = new LinearLayout(getContext());
            labels.setOrientation(VERTICAL);
            name.setMaxLines(2);
            name.setEllipsize(android.text.TextUtils.TruncateAt.END);
            labels.addView(name);
            detail.setPadding(0,dp(4),0,0);
            labels.addView(detail);
            LayoutParams bounds = new LayoutParams(0,-2,1);
            bounds.setMarginStart(dp(12));
            bounds.setMarginEnd(dp(16));
            row.addView(labels,bounds);
            row.addView(toggle,new LayoutParams(-2,dp(48)));
            row.setOnClickListener(v -> toggle.toggle());
            toggle.setOnCheckedChangeListener((button,checked) -> select(checked));
            addView(row,new LayoutParams(-1,-2));
            line.setBackgroundColor(dividerColor);
            line.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
            LayoutParams inset = new LayoutParams(-1,Math.max(1,dp(1)/2));
            inset.setMarginStart(dp(68));
            inset.setMarginEnd(dp(20));
            addView(line,inset);
        }

        void bind(ShareTarget item, boolean first, boolean last) {
            target=item;
            float top=first?radius:0,bottom=last?radius:0;
            background.setCornerRadii(new float[]{top,top,top,top,bottom,bottom,bottom,bottom});
            line.setVisibility(last?GONE:VISIBLE);
            icon.setImageDrawable(item.icon);
            name.setText(item.label);
            boolean reason=!item.unavailableReason.isEmpty();
            detail.setText(item.unavailableReason);
            detail.setVisibility(reason?VISIBLE:GONE);
            row.setMinimumHeight(dp(reason?68:60));
            boolean manual=mode!=QuickAppOrder.Mode.AUTOMATIC;
            boolean selected=chosen.contains(item.key());
            boolean enabled=item.enabled || (manual && selected);
            boolean pinned=mode==QuickAppOrder.Mode.PINNED;
            binding=true;
            toggle.setChecked(selected);
            toggle.jumpDrawablesToCurrentState();
            binding=false;
            toggle.setVisibility(manual?VISIBLE:GONE);
            toggle.setEnabled(manual && enabled);
            toggle.setContentDescription(item.label+(pinned?"，置顶":"，显示"));
            row.setEnabled(enabled);
            row.setClickable(manual && enabled);
            row.setAlpha(enabled?1f:.58f);
            icon.setAlpha(item.enabled || !manual?1f:.4f);
            String state=pinned?(selected?"已置顶":"未置顶"):(selected?"已显示":"已隐藏");
            row.setContentDescription(manual?item.label+"，"+(reason?item.unavailableReason+"，":"")+state:null);
        }

        private void select(boolean checked) {
            if (binding || mode==QuickAppOrder.Mode.AUTOMATIC || target==null) return;
            if (checked && chosen.size()>=QuickAppOrder.MAX_VISIBLE) {
                binding=true;
                toggle.setChecked(false);
                binding=false;
                android.widget.Toast.makeText(getContext(),"最多选择 20 项",android.widget.Toast.LENGTH_SHORT).show();
                return;
            }
            if (checked) chosen.add(target.key()); else chosen.remove(target.key());
            changed();
        }
    }

    private void changed(){refreshOrder();persist.run();}
    private void refreshOrder() {
        preview.clear();
        if(mode!=QuickAppOrder.Mode.MANUAL){
            for(ShareTarget target:targets) {
                if(preview.size()+chosen.size()>=QuickAppOrder.MAX_VISIBLE)break;
                if(target.enabled && !chosen.contains(target.key()))preview.add(target.key());
            }
        }
        updateCount();pinned.refresh();
        adapter.notifyDataSetChanged();
    }
    @android.annotation.SuppressLint("SetTextI18n") // Workspace settings use the project's Chinese-only copy.
    private void updateCount(){count.setText("显示预览 · "+(chosen.size()+preview.size())
            +(mode==QuickAppOrder.Mode.PINNED?"（置顶 "+chosen.size()+" 项）":""));}
    private TextView text(String value,int size,int color){TextView view=new TextView(getContext());view.setText(value);view.setTextSize(size);
        view.setTextColor(color);view.setIncludeFontPadding(false);return view;}
    private GradientDrawable card(){GradientDrawable shape=new GradientDrawable();shape.setColor(surface);shape.setCornerRadius(radius);return shape;}
    private int dp(int value){return HyperOsStyle.dp(getContext(),value);}
}
