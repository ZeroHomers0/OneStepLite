package io.github.zerohomers0.onesteplite;

import android.os.Bundle;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import static io.github.zerohomers0.onesteplite.SettingsNavigation.*;

/** Owns pending imports and only publishes to the page that requested them. */
final class DesktopShortcutPage {
    private static final java.util.concurrent.Executor WORKER=BackgroundExecutor.single("OneStepLite-wechat-shortcuts");
    private final WorkspaceSettingsPage page;
    private final SettingsActivity activity;
    Bundle pendingWechatImport;

    DesktopShortcutPage(WorkspaceSettingsPage page) {
        this.page=page;
        activity=page.activity;
    }

    void render() {
        LinearLayout actions=page.card();
        page.menu(actions,"添加快捷方式",null,()->page.showChoiceDialog("添加快捷方式",
                java.util.List.of("从桌面导入","添加微信联系人","添加微信小程序","添加短信联系人"),-1,index->{
                    switch(index){
                        case 0 -> pickDesktopShortcut();
                        case 1 -> importWechatShortcut(SettingsProtocol.KEY_KIND_CONTACT_SHORTCUTS);
                        case 2 -> importWechatShortcut(SettingsProtocol.KEY_KIND_MINI_PROGRAMS);
                        case 3 -> activity.pickContactAddress();
                        default -> { }
                    }
                }));
        page.divider(actions);
        page.menu(actions,"排列快捷应用","调整导入条目在顶栏中的顺序",()->page.show(APPS,true));
        page.divider(actions);
        page.menu(actions,"排列分享入口","调整支持拖曳分享的联系人在分享栏中的顺序",()->page.show(SHARE,true));
        page.add(actions,0,12);
        wechatOptions(true);
        wechatOptions(false);
    }

    private void wechatOptions(boolean contacts) {
        String kind=contacts?SettingsProtocol.KEY_KIND_CONTACT_SHORTCUTS:SettingsProtocol.KEY_KIND_MINI_PROGRAMS;
        page.section(contacts?"联系人快捷方式":"应用快捷方式");
        LinearLayout group=page.card();page.add(group,0,0);
        ScrollView owner=page.scroll;
        WORKER.execute(()->{

            java.util.LinkedHashSet<String> selected;
            try {
                selected=new java.util.LinkedHashSet<>(QuickAppOrder.decode(ShortcutSettingsClient.read(activity,kind)));
                selected.removeIf(key->contacts
                        ?!DesktopContactShortcuts.isWechatKey(key) && ContactAddress.fromKey(key)==null
                        :DesktopContactShortcuts.publisher(key)==null);
            } catch(RuntimeException unavailable) {
                activity.runOnUiThread(()->{if(page.scroll==owner)page.menu(group,"无法读取设置","点此重试",()->page.show(page.screen,false));});
                return;
            }
            var available=new java.util.ArrayList<DesktopContactShortcuts.Entry>();
            if(selected.stream().anyMatch(key->DesktopContactShortcuts.publisher(key)!=null)){
                var rows=DesktopContactShortcuts.read(activity,selected);
                if(rows!=null)available.addAll(rows);
            }
            if(contacts)for(String key:selected){
                ContactAddress address=ContactAddress.fromKey(key);
                if(address!=null)available.add(new DesktopContactShortcuts.Entry(key,address.label(),
                        DesktopContactShortcuts.smsAvatar(activity,key)));
            }
            activity.runOnUiThread(()->{
                if(page.scroll!=owner || !page.isAttachedToWindow())return;
                populateWechatOptions(group,kind,available,selected,contacts);
            });
        });
    }

    private void pickDesktopShortcut() {
        ScrollView owner=page.scroll;
        WORKER.execute(()->{
            var entries=DesktopContactShortcuts.read(activity,null);
            activity.runOnUiThread(()->{
                if(page.scroll!=owner || !page.isAttachedToWindow())return;
                if(entries==null || entries.isEmpty()){
                    Toast.makeText(activity,"没有可导入的桌面快捷方式",Toast.LENGTH_SHORT).show();return;
                }
                var labels=entries.stream().map(DesktopContactShortcuts.Entry::label).toList();
                page.showChoiceDialog("选择桌面快捷方式",labels,-1,index->{
                    var entry=entries.get(index);
                    addDesktopShortcut(entry.wechatContact()?SettingsProtocol.KEY_KIND_CONTACT_SHORTCUTS
                            :SettingsProtocol.KEY_KIND_MINI_PROGRAMS,entry.key());
                });
            });
        });
    }

    private void addDesktopShortcut(String kind,String key) {
        ScrollView owner=page.scroll;
        WORKER.execute(()->{
            boolean retained=DesktopContactShortcuts.retain(activity,key);
            boolean saved=false;
            try {
                var keys=new java.util.LinkedHashSet<>(QuickAppOrder.decode(ShortcutSettingsClient.read(activity,kind)));
                keys.add(key);
                saved=retained && Boolean.TRUE.equals(ShortcutSettingsClient.write(activity,kind,QuickAppOrder.encode(keys)));
            }catch(RuntimeException unavailable){ /* Preserve existing entries. */ }
            boolean complete=saved;
            activity.runOnUiThread(()->{
                if(page.scroll!=owner || !page.isAttachedToWindow())return;
                if(complete){
                    page.show(page.screen,false);
                }
                else Toast.makeText(activity,retained?"无法导入，最多添加 5 项":"无法保存独立启动记录，请保留桌面图标后重试",Toast.LENGTH_LONG).show();
            });
        });
    }

    private void importWechatShortcut(String kind) {
        var launch=activity.getPackageManager().getLaunchIntentForPackage(DesktopContactShortcuts.PACKAGE);
        if(launch==null){Toast.makeText(activity,"无法打开微信",Toast.LENGTH_SHORT).show();return;}
        ScrollView original=page.scroll;
        WORKER.execute(()->{
            var desktop=DesktopContactShortcuts.readWechatDesktop(activity);
            activity.runOnUiThread(()->{
                if(page.scroll!=original || !page.isAttachedToWindow() || activity.isFinishing())return;
                startWechatImport(kind,launch,desktop);
            });
        });
    }

    private void startWechatImport(String kind,android.content.Intent launch,
            java.util.List<DesktopContactShortcuts.Entry> desktop) {
        Bundle armed=ShortcutSettingsClient.contactImport(activity,SettingsProtocol.ARM_CONTACT_IMPORT,kind);
        if(armed!=null && armed.getBoolean(SettingsProtocol.EXTRA_LIMIT_REACHED)){
            Toast.makeText(activity,"最多添加 5 个，请先删除一个",Toast.LENGTH_SHORT).show();return;
        }
        if(armed==null){
            Toast.makeText(activity,"无法开始导入，请重试",Toast.LENGTH_SHORT).show();return;
        }
        pendingWechatImport=null;
        if(desktop!=null){
            pendingWechatImport=new Bundle();
            pendingWechatImport.putString("kind",kind);
            pendingWechatImport.putLong("deadline",android.os.SystemClock.elapsedRealtime()+SettingsProtocol.CONTACT_IMPORT_TIMEOUT_MS);
            pendingWechatImport.putStringArrayList("keys",new java.util.ArrayList<>(
                    desktop.stream().map(DesktopContactShortcuts.Entry::key).toList()));
        }
        Toast.makeText(activity,"在微信内选择「添加到桌面」",Toast.LENGTH_LONG).show();
        try{activity.startActivity(launch);}
        catch(android.content.ActivityNotFoundException unavailable){
            pendingWechatImport=null;
            Toast.makeText(activity,"无法打开微信",Toast.LENGTH_SHORT).show();
        }
    }

    void refreshContactShortcuts() {
        if(page.screen==CONTACTS)page.show(page.screen,false);
        Bundle pending=pendingWechatImport;
        pendingWechatImport=null;
        if(pending==null || android.os.SystemClock.elapsedRealtime()>=pending.getLong("deadline"))return;
        ScrollView original=page.scroll;
        WORKER.execute(()->{
            var desktop=DesktopContactShortcuts.readWechatDesktop(activity);
            var previous=pending.getStringArrayList("keys");
            if(desktop==null || previous==null)return;
            String kind=pending.getString("kind",SettingsProtocol.KEY_KIND_CONTACT_SHORTCUTS);
            var added=desktop.stream().filter(entry->!previous.contains(entry.key())).limit(2).toList();
            java.util.List<String> selected;
            try{selected=QuickAppOrder.decode(ShortcutSettingsClient.read(activity,kind));}
            catch(RuntimeException unavailable){return;}
            boolean contacts=SettingsProtocol.KEY_KIND_CONTACT_SHORTCUTS.equals(kind);
            var available=desktop.stream()
                    .filter(entry->entry.wechatContact()==contacts && !selected.contains(entry.key())).toList();
            activity.runOnUiThread(()->{
                if(page.scroll!=original || !page.isAttachedToWindow() || activity.isFinishing())return;
                if(added.size()==1 && added.get(0).wechatContact()==contacts){
                    if(!selected.contains(added.get(0).key()))addDesktopShortcut(kind,added.get(0).key());
                }else if(!available.isEmpty()){
                    page.showChoiceDialog("选择微信快捷方式",
                            available.stream().map(DesktopContactShortcuts.Entry::label).toList(),-1,
                            index->addDesktopShortcut(kind,available.get(index).key()));
                }
            });
        });
    }

    private void populateWechatOptions(LinearLayout group,String kind,java.util.List<DesktopContactShortcuts.Entry> available,
            java.util.LinkedHashSet<String> selected,boolean contacts) {
        var byKey=new java.util.HashMap<String,DesktopContactShortcuts.Entry>();
        for(var entry:available)byKey.putIfAbsent(entry.key(),entry);
        for(String key:selected){
            if(group.getChildCount()>0)page.divider(group);
            ContactAddress address=ContactAddress.fromKey(key);
            String label=address==null?"快捷方式已失效":address.label();
            var entry=byKey.getOrDefault(key,new DesktopContactShortcuts.Entry(key,label,null));
            wechatRow(group,kind,entry,contacts);
        }
        if(group.getChildCount()==0)
            page.previewNote(contacts?"暂无联系人快捷方式":"暂无应用快捷方式");
    }

    void addContactAddress(android.net.Uri uri) {
        WORKER.execute(()->{
            ContactAddress address=ContactAddress.read(activity,uri);
            Bundle result=address==null?null:ShortcutSettingsClient.addSmsContact(activity,address.key(),address.avatar());
            boolean complete=result!=null && result.getBoolean(SettingsProtocol.EXTRA_SAVED);
            boolean full=result!=null && result.getBoolean(SettingsProtocol.EXTRA_LIMIT_REACHED);
            activity.runOnUiThread(()->{
                if(activity.isDestroyed() || activity.isFinishing())return;
                if(!complete)Toast.makeText(activity,address==null?"无法读取所选号码":full?"最多添加 5 个联系人":"保存失败，请重试",Toast.LENGTH_SHORT).show();
                else if(page.screen==CONTACTS)page.show(CONTACTS,false);
            });
        });
    }

    private void wechatRow(LinearLayout group,String kind,DesktopContactShortcuts.Entry entry,boolean contacts) {
        LinearLayout item=page.row();
        android.widget.ImageView icon=new android.widget.ImageView(activity);
        ContactAddress address=ContactAddress.fromKey(entry.key());
        if(contacts)icon.setImageDrawable(DesktopContactShortcuts.contactIcon(activity,entry.icon(),address,entry.label()));
        else icon.setImageDrawable(DesktopContactShortcuts.shortcutIcon(activity,entry));
        LinearLayout.LayoutParams iconBounds=new LinearLayout.LayoutParams(page.dp(36),page.dp(36));
        iconBounds.setMarginEnd(page.dp(12));item.addView(icon,iconBounds);
        String publisher=DesktopContactShortcuts.publisher(entry.key());
        String type=address!=null?address.typeLabel():DesktopContactShortcuts.PACKAGE.equals(publisher)?"微信":
                publisher==null?"应用快捷方式":publisher;
        item.addView(page.optionLabels(entry.label(),address==null?type:type+" · "+address.address()),
                new LinearLayout.LayoutParams(0,-2,1));
        TextView remove=new TextView(activity);
        remove.setText("删除");remove.setTextSize(12);remove.setTextColor(page.secondary);
        remove.setContentDescription("删除"+entry.label());remove.setGravity(Gravity.CENTER);
        remove.setOnClickListener(view->{
            remove.setEnabled(false);ScrollView owner=page.scroll;
            WORKER.execute(()->{
                boolean saved=ShortcutSettingsClient.remove(activity,kind,entry.key());
                if(saved)DesktopContactShortcuts.requestRetention(activity,entry.key(),false);
                activity.runOnUiThread(()->{
                    if(page.scroll!=owner || !page.isAttachedToWindow())return;
                    if(saved)page.show(page.screen,false);
                    else {remove.setEnabled(true);Toast.makeText(activity,"删除失败，请重试",Toast.LENGTH_SHORT).show();}
                });
            });
        });
        item.addView(remove,new LinearLayout.LayoutParams(page.dp(48),page.dp(48)));
        group.addView(item);
    }

}
