package io.github.zerohomers0.onesteplite;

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
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.Switch;
import android.widget.TextView;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

/** Full-page shortcut preferences share the outer Settings spacing, cards and typography. */
final class ShortcutSettingsContent extends LinearLayout {
    private final LinkedHashSet<String> chosen=new LinkedHashSet<>();
    private final LinkedHashSet<String> preview=new LinkedHashSet<>();
    private final List<ShareTarget> targets;
    private final java.util.Map<ShareTarget,Integer> rank=new java.util.IdentityHashMap<>();
    private List<String> manual,pins;
    private QuickAppOrder.Mode mode;
    private final List<ShareTarget> rows;
    private final TextView count;
    private final TextView help,previewHeading;
    private final PinnedAppEditor pinned,automatic;
    private final Runnable persist;
    private final int primary,secondary,surface;
    private final BaseAdapter adapter;

    ShortcutSettingsContent(Context context,List<ShareTarget> targets,QuickAppOrder.Configuration configuration,
            boolean applications,Runnable persist) {
        super(context);this.targets=targets;this.persist=persist;rows=new ArrayList<>(targets);
        for(int index=0;index<targets.size();index++)rank.put(targets.get(index),index);
        boolean dark=HyperOsStyle.dark(context);primary=dark?0xfff4f5f8:0xff000000;
        secondary=dark?0xff999ca7:0xff999999;surface=dark?0xff1b1d23:0xffffffff;
        setOrientation(VERTICAL);
        mode=configuration.mode();manual=configuration.manual();pins=configuration.pinned();
        loadSelection();

        LinearLayout header=new LinearLayout(context);header.setOrientation(VERTICAL);
        header.addView(heading("排序方式",8));
        header.addView(modePicker());
        help=text("",12,secondary);help.setPadding(dp(16),dp(10),dp(16),0);header.addView(help);
        count=heading("",16);header.addView(count);
        List<QuickApp> apps=new ArrayList<>();
        for(ShareTarget target:targets)apps.add(QuickApp.shortcut(target.label,target.component,target.icon));
        pinned=new PinnedAppEditor(context,apps,chosen,this::changed);addPreview(header,pinned);
        previewHeading=heading("自动排序预览",16);header.addView(previewHeading);
        automatic=new PinnedAppEditor(context,apps,preview,()->{},false);
        automatic.setEmptyLabel("暂无可用项");addPreview(header,automatic);
        EditText search=addSearch(header,applications);

        ListView list=new ListView(context);list.setDivider(null);list.setVerticalScrollBarEnabled(false);
        list.setItemsCanFocus(true);
        list.addHeaderView(header,null,false);
        adapter=createAdapter();list.setAdapter(adapter);addView(list,new LayoutParams(-1,0,1));
        updateMode();
        search.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int start,int before,int after){}
            public void afterTextChanged(Editable s){}
            public void onTextChanged(CharSequence s,int start,int before,int count){
                String query=s.toString().toLowerCase(java.util.Locale.ROOT);rows.clear();
                for(ShareTarget target:targets)if(target.label.toLowerCase(java.util.Locale.ROOT).contains(query))rows.add(target);
                adapter.notifyDataSetChanged();
            }
        });
    }

    private RadioGroup modePicker() {
        RadioGroup picker=new RadioGroup(getContext());
        picker.setOrientation(VERTICAL);picker.setBackground(card());
        picker.setPadding(dp(12),dp(4),dp(12),dp(4));
        addMode(picker,QuickAppOrder.Mode.MANUAL,"手动");
        addMode(picker,QuickAppOrder.Mode.AUTOMATIC,"按常用排序");
        addMode(picker,QuickAppOrder.Mode.PINNED,"自动＋置顶");
        picker.check(mode.ordinal()+1);
        picker.setOnCheckedChangeListener((group,id)->{if(id>0)switchMode(QuickAppOrder.Mode.values()[id-1]);});
        return picker;
    }

    private void addMode(RadioGroup picker,QuickAppOrder.Mode value,String label) {
        RadioButton button=new RadioButton(getContext());
        button.setId(value.ordinal()+1);button.setText(label);button.setTextSize(16);button.setTextColor(primary);
        button.setMinHeight(dp(48));
        picker.addView(button,new RadioGroup.LayoutParams(-1,-2));
    }

    private EditText addSearch(LinearLayout header,boolean applications) {
        EditText search=new EditText(getContext());WorkspacePopupStyle.styleSearch(search);
        search.setHint(applications?"搜索应用":"搜索分享入口");search.setPadding(dp(20),0,dp(20),0);
        search.setBackground(card());LayoutParams searchBounds=new LayoutParams(-1,dp(52));
        searchBounds.topMargin=dp(16);header.addView(search,searchBounds);
        header.addView(heading(applications?"全部应用":"全部分享入口",20));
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
        if(mode==QuickAppOrder.Mode.MANUAL)chosen.addAll(manual);
        if(mode==QuickAppOrder.Mode.PINNED)chosen.addAll(pins);
    }

    private void updateMode() {
        boolean editable=mode!=QuickAppOrder.Mode.AUTOMATIC;
        boolean auto=mode!=QuickAppOrder.Mode.MANUAL;
        count.setVisibility(editable?VISIBLE:GONE);pinned.setVisibility(editable?VISIBLE:GONE);
        previewHeading.setVisibility(auto?VISIBLE:GONE);automatic.setVisibility(auto?VISIBLE:GONE);
        help.setText(switch(mode){
            case MANUAL->"勾选要显示的项目，长按图标调整顺序";
            case AUTOMATIC->"按近期使用情况排列所有可用项目";
            case PINNED->"长按调整置顶顺序，其余项目按常用排列";
        });
        pinned.setEmptyLabel(mode==QuickAppOrder.Mode.PINNED?"从下方列表选择置顶项":"从下方列表选择要显示的项目");
        refreshOrder();
    }

    private BaseAdapter createAdapter(){return new BaseAdapter(){
        public int getCount(){return rows.size();}public Object getItem(int p){return rows.get(p);}public long getItemId(int p){return p;}
        public View getView(int p,View old,ViewGroup parent){return row(rows.get(p));}
        @Override public void notifyDataSetChanged(){
            java.util.Map<String,Integer> order=new java.util.HashMap<>();int i=0;for(String key:chosen)order.put(key,i++);
            rows.sort(java.util.Comparator.<ShareTarget>comparingInt(item->order.getOrDefault(item.key(),Integer.MAX_VALUE))
                    .thenComparingInt(rank::get));
            super.notifyDataSetChanged();
        }
    };}
    private View row(ShareTarget target){
        LinearLayout row=new LinearLayout(getContext());row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(20),dp(12),dp(20),dp(12));
        row.setBackground(card());row.setMinimumHeight(dp(72));ImageView icon=new ImageView(getContext());icon.setImageDrawable(target.icon);
        row.addView(icon,new LayoutParams(dp(36),dp(36)));LinearLayout labels=new LinearLayout(getContext());labels.setOrientation(VERTICAL);
        TextView name=text(target.label,16,primary);name.setMaxLines(2);name.setEllipsize(android.text.TextUtils.TruncateAt.END);labels.addView(name);
        if(!target.unavailableReason.isEmpty()){TextView detail=text(target.unavailableReason,12,secondary);detail.setMaxLines(2);
            detail.setPadding(0,dp(3),0,0);labels.addView(detail);}
        LayoutParams bounds=new LayoutParams(0,-2,1);bounds.setMarginStart(dp(12));bounds.setMarginEnd(dp(16));row.addView(labels,bounds);
        if(mode==QuickAppOrder.Mode.AUTOMATIC){
            row.setAlpha(target.enabled?1f:.58f);
            return row;
        }
        boolean pinMode=mode==QuickAppOrder.Mode.PINNED;
        String selected=pinMode?"已置顶":"已显示",unselected=pinMode?"未置顶":"已隐藏";
        Switch toggle=WorkspaceSwitch.create(getContext(),target.label+(pinMode?"，置顶":"，显示"),chosen.contains(target.key()));
        row.addView(toggle,new LayoutParams(-2,dp(46)));
        boolean enabled=target.enabled || chosen.contains(target.key());
        toggle.setEnabled(enabled);if(!target.enabled)icon.setAlpha(.4f);
        String detail=target.unavailableReason.isEmpty()?"":target.unavailableReason+"，";
        row.setContentDescription(target.label+"，" + detail + (chosen.contains(target.key())?selected:unselected));
        row.setEnabled(enabled);row.setAlpha(enabled?1f:.58f);
        toggle.setOnCheckedChangeListener((button,checked)->{
            if(checked && chosen.size()>=256){
                android.widget.Toast.makeText(getContext(),"最多选择 256 项",android.widget.Toast.LENGTH_SHORT).show();
                adapter.notifyDataSetChanged();
                return;
            }
            if(checked)chosen.add(target.key());else chosen.remove(target.key());
            row.setContentDescription(target.label+"，" + detail + (checked?selected:unselected));
            changed();
        });
        if(enabled)row.setOnClickListener(v->toggle.toggle());
        return row;
    }
    private void changed(){refreshOrder();persist.run();}
    private void refreshOrder() {
        updateCount();pinned.refresh();
        if(mode!=QuickAppOrder.Mode.MANUAL){
            preview.clear();
            for(ShareTarget target:targets)if(target.enabled && !chosen.contains(target.key()))preview.add(target.key());
            automatic.refresh();
        }
        adapter.notifyDataSetChanged();
    }
    @android.annotation.SuppressLint("SetTextI18n") // Workspace settings use the project's Chinese-only copy.
    private void updateCount(){count.setText((mode==QuickAppOrder.Mode.PINNED?"已置顶 · ":"已显示 · ")+chosen.size());}
    private TextView text(String value,int size,int color){TextView view=new TextView(getContext());view.setText(value);view.setTextSize(size);
        view.setTextColor(color);view.setIncludeFontPadding(false);return view;}
    private GradientDrawable card(){GradientDrawable shape=new GradientDrawable();shape.setColor(surface);shape.setCornerRadius(dp(16));return shape;}
    private int dp(int value){return HyperOsStyle.dp(getContext(),value);}
}
