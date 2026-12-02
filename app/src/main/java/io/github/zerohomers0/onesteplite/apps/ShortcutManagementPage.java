package io.github.zerohomers0.onesteplite;

import android.content.ClipDescription;
import android.content.ComponentName;
import android.content.Context;
import android.os.Bundle;
import android.provider.Settings;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Full settings page: cancel stale loads, serialize each selection's persistence without leaving. */
final class ShortcutManagementPage extends FrameLayout {
    private static final ExecutorService APP_WORKER=BackgroundExecutor.single("OneStepLite-shortcuts-apps");
    private static final ExecutorService SHARE_WORKER=BackgroundExecutor.single("OneStepLite-shortcuts-share");
    private final boolean applications;
    private final Bundle restored;
    private final Warmup warmup;
    private final WorkspaceSettingsPage settings;
    private ShortcutSettingsContent editor;
    private int generation;

    ShortcutManagementPage(Context context,boolean applications,Bundle restored,Warmup warmup,
            WorkspaceSettingsPage settings) {
        super(context);this.applications=applications;this.restored=restored;this.warmup=warmup;this.settings=settings;
        setPadding(dp(20),dp(4),dp(20),dp(32));
    }

    @Override protected void onAttachedToWindow(){super.onAttachedToWindow();load();}
    @Override protected void onDetachedFromWindow(){generation++;super.onDetachedFromWindow();}

    void saveDraft(Bundle state) {
        if(editor!=null)state.putString("shortcut_draft",editor.configuration().encode());
    }

    private void load() {
        final int token=++generation;
        CompletableFuture<Snapshot> pending=warmup.take(getContext(),applications);
        if(!pending.isDone())postDelayed(()->{
            if(token==generation && isAttachedToWindow() && !pending.isDone())status("正在读取…");
        },300);
        pending.whenComplete((snapshot,failure)->post(()->{
            if(token!=generation || !isAttachedToWindow())return;
            if(failure!=null){status("无法读取配置，请返回后重试");return;}
            String draft=restored==null?null:restored.getString("shortcut_draft");
            showEditor(snapshot.targets,draft==null?snapshot.order:QuickAppOrder.Configuration.read(draft,null,applications));
        }));
    }

    private record Snapshot(List<ShareTarget> targets,QuickAppOrder.Configuration order) {}

    static final class Warmup {
        private static final long MAX_AGE_MS=10_000;
        private record Entry(long started,CompletableFuture<Snapshot> result) {}
        private final Entry[] entries=new Entry[2];

        void prepare(Context context) {
            prepare(context,true);
            prepare(context,false);
        }

        private Entry prepare(Context context,boolean applications) {
            int index=applications?0:1;
            long now=android.os.SystemClock.uptimeMillis();
            Entry entry=entries[index];
            if(entry!=null && now-entry.started<MAX_AGE_MS && !entry.result.isCompletedExceptionally())return entry;
            Context app=context.getApplicationContext();
            Entry next=new Entry(now,CompletableFuture.supplyAsync(()->read(app,applications),worker(applications)));
            entries[index]=next;
            return next;
        }

        CompletableFuture<Snapshot> take(Context context,boolean applications) {
            Entry entry=prepare(context,applications);
            entries[applications?0:1]=null;
            return entry.result;
        }
    }

    private static Snapshot read(Context context,boolean applications) {
        String saved=ShortcutSettingsClient.read(context,kind(applications));
        String legacy=saved==null?Settings.Secure.getString(context.getContentResolver(),applications
                ?ShortcutSettingsClient.LEGACY_APPS:ShortcutSettingsClient.LEGACY_SHARE):null;
        if(!applications){
            var order=ShareTargetCatalog.configuration(saved==null?legacy:saved);
            return new Snapshot(ShareTargetCatalog.loadEditor(context,new ClipDescription("内容",new String[]{"*/*"}),order),order);
        }
        var order=QuickAppOrder.Configuration.read(saved,legacy,true);
        List<ShareTarget> targets=new ArrayList<>();
        LinkedHashSet<String> missing=new LinkedHashSet<>(order.manual());missing.addAll(order.pinned());
        for(QuickApp app:QuickApp.loadByUsage(context)) {
            targets.add(new ShareTarget(app.component,app.label,app.icon,true,"",app.key()));
            missing.remove(app.key());
        }
        for(String key:missing) {
            ComponentName component=ComponentName.unflattenFromString(key.substring(key.indexOf(':')+1));
            if(component!=null)targets.add(new ShareTarget(component,component.getPackageName(),
                    context.getDrawable(android.R.drawable.sym_def_app_icon),false,"应用未安装或入口已失效",key));
        }
        return new Snapshot(targets,order);
    }

    private void showEditor(List<ShareTarget> targets,QuickAppOrder.Configuration initial) {
        removeAllViews();
        editor=new ShortcutSettingsContent(getContext(),targets,initial,applications,this::persist,settings);
        int width=getResources().getDisplayMetrics().widthPixels;
        addView(editor,new LayoutParams(Math.min(width-dp(40),dp(640)),-1,Gravity.TOP|Gravity.CENTER_HORIZONTAL));
    }

    private void persist() {
        if(editor==null)return;
        String pins=editor.configuration().encode();int token=generation;
        worker(applications).execute(()->{
            Boolean saved=ShortcutSettingsClient.write(getContext(),kind(applications),pins);
            post(()->{
                if(token!=generation || !isAttachedToWindow())return;
                if(!Boolean.TRUE.equals(saved))Toast.makeText(getContext(),"保存失败，请重新切换后重试",Toast.LENGTH_SHORT).show();
            });
        });
    }

    private static ExecutorService worker(boolean applications){return applications?APP_WORKER:SHARE_WORKER;}
    private static String kind(boolean applications){return applications?ShortcutSettingsClient.APPS:ShortcutSettingsClient.SHARE;}
    private void status(String value){removeAllViews();TextView text=new TextView(getContext());text.setText(value);text.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        text.setTextSize(14);text.setTextColor(HyperOsStyle.textSecondary(getContext()));text.setGravity(Gravity.CENTER);
        addView(text,new LayoutParams(-1,-1));}
    private int dp(int value){return Math.round(HyperOsStyle.dp(getContext(),value));}
}
