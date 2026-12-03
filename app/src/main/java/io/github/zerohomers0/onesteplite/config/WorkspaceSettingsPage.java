package io.github.zerohomers0.onesteplite;

import android.content.res.ColorStateList;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.Paint;
import android.graphics.PixelFormat;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

/** Settings use the installed system Settings resources and layout proportions. */
final class WorkspaceSettingsPage extends FrameLayout {
    private static final int HOME = 0, SWAP = 3, GESTURE = 5, LANDSCAPE = 6, APPS = 7, SHARE = 8;
    private static final int ABOUT = 10, WINDOWS = 11, TOP_BAR = 12, APPEARANCE = 13, SHARING = 14;
    private static final int CONTACTS = 15, LEGACY_MINI_PROGRAMS_PAGE = 16;
    private static final java.util.concurrent.Executor WECHAT_WORKER=BackgroundExecutor.single("OneStepLite-wechat-shortcuts");
    private static final int BLUE = HyperOsStyle.CONTROL_ACCENT;
    private final SettingsActivity activity;
    private final boolean dark;
    private final int primary, secondary, surface;
    private final int[] scrollPositions = new int[CONTACTS + 1];
    private View releaseDot;
    private LinearLayout releaseRow;
    private ShortcutManagementPage shortcutPage;
    private final ShortcutManagementPage.Warmup shortcutWarmup=new ShortcutManagementPage.Warmup();
    private Bundle shortcutDraft;
    private Bundle pendingWechatImport;
    private final android.database.ContentObserver gestureObserver =
            new android.database.ContentObserver(new android.os.Handler(android.os.Looper.getMainLooper())) {
        @Override public void onChange(boolean selfChange) {
            if (screen == HOME || screen == GESTURE) show(screen, false);
        }
    };
    private boolean gestureObserverRegistered;
    private int screen;
    private ScrollView scroll;
    private LinearLayout content;

    WorkspaceSettingsPage(SettingsActivity activity, Bundle state) {
        super(activity);
        this.activity = activity;
        dark = HyperOsStyle.dark(activity);
        primary = activity.settingsColor("miuix_preference_primary_text_color_" + (dark ? "dark" : "light"),
                dark ? 0xfff4f5f8 : 0xff000000);
        secondary = activity.settingsColor("miuix_preference_secondary_text_color_" + (dark ? "dark" : "light"),
                dark ? 0xff999ca7 : 0xff999999);
        surface = dark ? 0xff1b1d23 : 0xffffffff;
        if (state != null) {
            int[] saved = state.getIntArray("settings_scroll");
            if (saved != null)
                System.arraycopy(saved, 0, scrollPositions, 0, Math.min(saved.length, scrollPositions.length));
        }
        int restored = state == null ? HOME : state.getInt("settings_page", HOME);
        shortcutDraft=state==null?null:state.getBundle("shortcuts");
        pendingWechatImport=state==null?null:state.getBundle("pending_wechat_import");
        show(switch (restored) {
            case SWAP, GESTURE, LANDSCAPE, APPS, SHARE, ABOUT,
                    WINDOWS, TOP_BAR, APPEARANCE, SHARING, CONTACTS -> restored;
            case LEGACY_MINI_PROGRAMS_PAGE -> CONTACTS;
            default -> HOME;
        }, false);
    }

    void save(Bundle state) {
        if(scroll!=null)scrollPositions[screen] = scroll.getScrollY();
        if(shortcutPage!=null){Bundle draft=new Bundle();shortcutPage.saveDraft(draft);state.putBundle("shortcuts",draft);}
        state.putInt("settings_page", screen);
        state.putIntArray("settings_scroll", scrollPositions);
        if(pendingWechatImport!=null)state.putBundle("pending_wechat_import",pendingWechatImport);
    }

    void refreshLayout() {
        show(screen, false);
    }

    boolean goBack() {
        if (screen == HOME) return false;
        show(switch (screen) {
            case LANDSCAPE -> WINDOWS;
            case APPS, SHARE, CONTACTS -> TOP_BAR;
            default -> HOME;
        }, true);
        return true;
    }

    private void show(int next, boolean animate) {
        if (scroll != null) scrollPositions[screen] = scroll.getScrollY();
        if(shortcutPage!=null) {
            shortcutDraft=new Bundle();if(next==screen)shortcutPage.saveDraft(shortcutDraft);
            shortcutPage=null;
        }
        screen = next;
        releaseDot = null;
        releaseRow = null;
        removeAllViews();
        scroll=null;
        if(next==APPS || next==SHARE){showShortcuts(next);return;}
        shortcutDraft=null;
        scroll = new ScrollView(activity);
        scroll.setFillViewport(true);
        scroll.setClipToPadding(false);
        scroll.setVerticalScrollBarEnabled(false);
        FrameLayout centered = new FrameLayout(activity);
        content = new LinearLayout(activity);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20), dp(4), dp(20), dp(32));
        int width = getResources().getDisplayMetrics().widthPixels;
        centered.addView(content, new FrameLayout.LayoutParams(width > dp(680) ? dp(680) : -1,
                -2, Gravity.TOP | Gravity.CENTER_HORIZONTAL));
        scroll.addView(centered, new ScrollView.LayoutParams(-1, -1));
        addView(scroll, new FrameLayout.LayoutParams(-1, -1));
        activity.setPageTitle(switch (next) {
            case SWAP -> "主窗与小窗交换方式";
            case GESTURE -> "打开工作区的手势";
            case LANDSCAPE -> "横屏应用显示位置";
            case ABOUT -> "关于";
            case WINDOWS -> "窗口与操作";
            case TOP_BAR -> "顶栏";
            case APPEARANCE -> "外观";
            case SHARING -> "内容分享";
            case CONTACTS -> "管理桌面快捷方式";
            default -> "OneStepLite";
        });
        switch (next) {
            case SWAP -> swap();
            case GESTURE -> gesture();
            case LANDSCAPE -> landscape();
            case ABOUT -> about();
            case WINDOWS -> windowOptions();
            case TOP_BAR -> topBarOptions();
            case APPEARANCE -> appearanceOptions();
            case SHARING -> sharingOptions();
            case CONTACTS -> desktopShortcutOptions();
            default -> home();
        }
        ScrollView page = scroll;
        int restoreY = scrollPositions[next];
        page.post(() -> page.scrollTo(0, restoreY));
        if (animate && android.animation.ValueAnimator.areAnimatorsEnabled()) {
            content.setAlpha(0f);
            content.animate().alpha(1f).setDuration(OverlayMotionSpec.PAGE_MS).start();
        }
    }

    private void showShortcuts(int next) {
        activity.setPageTitle(next==APPS?"管理快捷应用":"管理分享入口");
        shortcutPage=new ShortcutManagementPage(activity,next==APPS,shortcutDraft,shortcutWarmup,this);
        addView(shortcutPage,new FrameLayout.LayoutParams(-1,-1));
    }

    private void home() {
        shortcutWarmup.prepare(activity);
        WorkspaceOptions options = WorkspaceSettingsStore.read(activity);
        section("常用");
        LinearLayout common = card();
        menu(common, "打开工作区的手势", gestureLabel(options.entryGesture)
                +(EntryGesturePolicy.canSelect(options.entryGesture,EntryGestureSettings.lineHidden(activity))?"":" · 暂用状态栏"), () -> show(GESTURE, true));
        divider(common);
        menu(common, "主窗与小窗交换", WorkspaceOptions.modeLabel(options.swapMode), () -> show(SWAP, true));
        add(common, 0, 12);

        section("分类");
        LinearLayout categories = card();
        menu(categories, "窗口与操作", "小窗、键盘、横屏与锁屏", () -> show(WINDOWS, true));
        divider(categories);
        menu(categories, "顶栏", "快捷应用、分享入口与控件", () -> show(TOP_BAR, true));
        divider(categories);
        menu(categories, "外观", "主题、背景与时间日期", () -> show(APPEARANCE, true));
        divider(categories);
        menu(categories, "内容分享", "拖曳分享设置", () -> show(SHARING, true));
        add(categories, 0, 12);

        section("其他");
        LinearLayout information = card();
        releaseMenu(information, "关于", () -> show(ABOUT, true));
        add(information, 0, 0);
    }

    private void windowOptions() {
        WorkspaceOptions options = WorkspaceSettingsStore.read(activity);
        section("小窗");
        LinearLayout interaction = card();
        switchOption(interaction, "滚动浏览小窗", "上下滑动查看其他小窗", options.scrollSideTasks,
                checked -> persist(WorkspaceSettingsStore.read(activity).withScrollSideTasks(checked)));
        divider(interaction);
        switchOption(interaction, "隐藏小窗最近任务", "仅在工作区内生效，不关闭应用", options.hideSideRecents,
                checked -> persist(WorkspaceSettingsStore.read(activity).withHideSideRecents(checked)));
        divider(interaction);
        switchOption(interaction, "切换时收纳主窗", "打开其他应用时收纳原主窗，无空位则直接切换",
                options.parkMainOnLaunch,
                checked -> persist(WorkspaceSettingsStore.read(activity).withParkMainOnLaunch(checked)));
        add(interaction, 0, 12);

        section("键盘");
        LinearLayout keyboard = card();
        switchOption(keyboard, "全宽显示键盘",
                "手机竖屏时，主窗的键盘使用屏幕宽度。关闭后随主窗缩放",
                options.fullWidthKeyboard,
                checked -> persist(WorkspaceSettingsStore.read(activity).withFullWidthKeyboard(checked)));
        add(keyboard, 0, 12);

        section("横屏");
        LinearLayout landscape = card();
        menu(landscape, "横屏应用显示位置", WorkspaceOptions.landscapeLabel(options.landscapeVideo),
                () -> show(LANDSCAPE, true));
        add(landscape, 0, 12);

        section("锁屏");
        LinearLayout lock = card();
        switchOption(lock, "解锁后恢复工作区", "保留窗口布局，解锁后继续使用", options.keepOnLock,
                checked -> persist(WorkspaceSettingsStore.read(activity).withKeepOnLock(checked)));
        add(lock, 0, 0);
    }

    private void topBarOptions() {
        WorkspaceOptions options = WorkspaceSettingsStore.read(activity);
        LinearLayout shortcuts=card();
        menu(shortcuts,"管理快捷应用","设置显示方式与应用顺序",()->show(APPS,true));
        divider(shortcuts);
        menu(shortcuts,"管理桌面快捷方式","应用快捷方式和联系人",()->show(CONTACTS,true));
        divider(shortcuts);
        menu(shortcuts,"管理分享入口","设置分享入口及顺序",()->show(SHARE,true));
        divider(shortcuts);
        switchOption(shortcuts,"顶栏控件随窗口换边","开启时，顶部操作按钮和前台、分享标记一起换边；关闭时按默认位置显示",
                options.followTopBarSide,value->persist(WorkspaceSettingsStore.read(activity).withFollowTopBarSide(value)));
        divider(shortcuts);
        menu(shortcuts,"系统栏显示范围",(options.fullWidthSystemBars?"全屏":"主窗")
                +" · 状态栏、灵动岛、通知栏和控制中心",this::chooseSystemBarScope);
        add(shortcuts, 0, 0);
    }

    private void chooseSystemBarScope() {
        WorkspaceOptions current=WorkspaceSettingsStore.read(activity);
        showChoiceDialog("系统栏显示范围",java.util.List.of("主窗","全屏"),current.fullWidthSystemBars?1:0,index->{
            if(persist(WorkspaceSettingsStore.read(activity).withFullWidthSystemBars(index==1)))
                show(TOP_BAR,false);
        });
    }

    private void desktopShortcutOptions() {
        LinearLayout actions=card();
        menu(actions,"添加快捷方式",null,()->showChoiceDialog("添加快捷方式",
                java.util.List.of("从桌面导入","添加微信联系人","添加微信小程序","添加短信联系人"),-1,index->{
                    switch(index){
                        case 0 -> pickDesktopShortcut();
                        case 1 -> importWechatShortcut(SettingsProtocol.KEY_KIND_CONTACT_SHORTCUTS);
                        case 2 -> importWechatShortcut(SettingsProtocol.KEY_KIND_MINI_PROGRAMS);
                        case 3 -> activity.pickContactAddress();
                        default -> { }
                    }
                }));
        divider(actions);
        menu(actions,"排列快捷应用","调整导入条目在顶栏中的顺序",()->show(APPS,true));
        divider(actions);
        menu(actions,"排列分享入口","调整支持拖曳分享的联系人在分享栏中的顺序",()->show(SHARE,true));
        add(actions,0,12);
        wechatOptions(true);
        wechatOptions(false);
    }

    private void wechatOptions(boolean contacts) {
        String kind=contacts?SettingsProtocol.KEY_KIND_CONTACT_SHORTCUTS:SettingsProtocol.KEY_KIND_MINI_PROGRAMS;
        section(contacts?"联系人快捷方式":"应用快捷方式");
        LinearLayout group=card();add(group,0,0);
        ScrollView owner=scroll;
        WECHAT_WORKER.execute(()->{

            java.util.LinkedHashSet<String> selected;
            try {
                selected=new java.util.LinkedHashSet<>(QuickAppOrder.decode(ShortcutSettingsClient.read(activity,kind)));
                selected.removeIf(key->contacts
                        ?!DesktopContactShortcuts.isWechatKey(key) && ContactAddress.fromKey(key)==null
                        :DesktopContactShortcuts.publisher(key)==null);
            } catch(RuntimeException unavailable) {
                activity.runOnUiThread(()->{if(scroll==owner)menu(group,"无法读取设置","点此重试",()->show(screen,false));});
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
                if(scroll!=owner || !isAttachedToWindow())return;
                populateWechatOptions(group,kind,available,selected,contacts);
            });
        });
    }

    private void pickDesktopShortcut() {
        ScrollView owner=scroll;
        WECHAT_WORKER.execute(()->{
            var entries=DesktopContactShortcuts.read(activity,null);
            activity.runOnUiThread(()->{
                if(scroll!=owner || !isAttachedToWindow())return;
                if(entries==null || entries.isEmpty()){
                    Toast.makeText(activity,"没有可导入的桌面快捷方式",Toast.LENGTH_SHORT).show();return;
                }
                var labels=entries.stream().map(DesktopContactShortcuts.Entry::label).toList();
                showChoiceDialog("选择桌面快捷方式",labels,-1,index->{
                    String key=entries.get(index).key();
                    if(DesktopContactShortcuts.isWechatKey(key))
                        showChoiceDialog("快捷方式用途",java.util.List.of("联系人","应用快捷方式"),-1,
                                type->addDesktopShortcut(type==0?SettingsProtocol.KEY_KIND_CONTACT_SHORTCUTS
                                        :SettingsProtocol.KEY_KIND_MINI_PROGRAMS,key));
                    else addDesktopShortcut(SettingsProtocol.KEY_KIND_MINI_PROGRAMS,key);
                });
            });
        });
    }

    private void addDesktopShortcut(String kind,String key) {
        ScrollView owner=scroll;
        WECHAT_WORKER.execute(()->{
            boolean saved=false;
            try {
                var keys=new java.util.LinkedHashSet<>(QuickAppOrder.decode(ShortcutSettingsClient.read(activity,kind)));
                keys.add(key);
                saved=Boolean.TRUE.equals(ShortcutSettingsClient.write(activity,kind,QuickAppOrder.encode(keys)));
            }catch(RuntimeException unavailable){ /* Preserve existing entries. */ }
            boolean complete=saved;
            boolean retained=saved && DesktopContactShortcuts.retain(activity,key);
            activity.runOnUiThread(()->{
                if(scroll!=owner || !isAttachedToWindow())return;
                if(complete){
                    show(screen,false);
                    if(!retained)Toast.makeText(activity,"已导入，但未能保存独立启动记录，请暂时保留桌面图标",Toast.LENGTH_LONG).show();
                }
                else Toast.makeText(activity,"无法导入，最多添加 5 项",Toast.LENGTH_SHORT).show();
            });
        });
    }

    private void importWechatShortcut(String kind) {
        var launch=activity.getPackageManager().getLaunchIntentForPackage(DesktopContactShortcuts.PACKAGE);
        if(launch==null){Toast.makeText(activity,"无法打开微信",Toast.LENGTH_SHORT).show();return;}
        ScrollView original=scroll;
        WECHAT_WORKER.execute(()->{
            var desktop=DesktopContactShortcuts.readWechatDesktop(activity);
            activity.runOnUiThread(()->{
                if(scroll!=original || !isAttachedToWindow() || activity.isFinishing())return;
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
        if(screen==CONTACTS)show(screen,false);
        Bundle pending=pendingWechatImport;
        pendingWechatImport=null;
        if(pending==null || android.os.SystemClock.elapsedRealtime()>=pending.getLong("deadline"))return;
        ScrollView original=scroll;
        WECHAT_WORKER.execute(()->{
            var desktop=DesktopContactShortcuts.readWechatDesktop(activity);
            var previous=pending.getStringArrayList("keys");
            if(desktop==null || previous==null)return;
            var added=desktop.stream().map(DesktopContactShortcuts.Entry::key)
                    .filter(DesktopContactShortcuts::isWechatKey).filter(key->!previous.contains(key)).limit(2).toList();
            if(added.size()!=1)return;
            activity.runOnUiThread(()->{
                if(scroll==original && isAttachedToWindow() && !activity.isFinishing())
                    addDesktopShortcut(pending.getString("kind"),added.get(0));
            });
        });
    }

    private void populateWechatOptions(LinearLayout group,String kind,java.util.List<DesktopContactShortcuts.Entry> available,
            java.util.LinkedHashSet<String> selected,boolean contacts) {
        var byKey=new java.util.HashMap<String,DesktopContactShortcuts.Entry>();
        for(var entry:available)byKey.putIfAbsent(entry.key(),entry);
        for(String key:selected){
            if(group.getChildCount()>0)divider(group);
            ContactAddress address=ContactAddress.fromKey(key);
            String label=address==null?"快捷方式已失效":address.label();
            var entry=byKey.getOrDefault(key,new DesktopContactShortcuts.Entry(key,label,null));
            wechatRow(group,kind,entry,contacts);
        }
        if(group.getChildCount()==0)
            previewNote(contacts?"暂无联系人快捷方式":"暂无应用快捷方式");
    }

    void addContactAddress(android.net.Uri uri) {
        WECHAT_WORKER.execute(()->{
            ContactAddress address=ContactAddress.read(activity,uri);
            Bundle result=address==null?null:ShortcutSettingsClient.addSmsContact(activity,address.key(),address.avatar());
            boolean complete=result!=null && result.getBoolean(SettingsProtocol.EXTRA_SAVED);
            boolean full=result!=null && result.getBoolean(SettingsProtocol.EXTRA_LIMIT_REACHED);
            activity.runOnUiThread(()->{
                if(activity.isDestroyed() || activity.isFinishing())return;
                if(!complete)Toast.makeText(activity,address==null?"无法读取所选号码":full?"最多添加 5 个联系人":"保存失败，请重试",Toast.LENGTH_SHORT).show();
                else if(screen==CONTACTS)show(CONTACTS,false);
            });
        });
    }

    private void wechatRow(LinearLayout group,String kind,DesktopContactShortcuts.Entry entry,boolean contacts) {
        LinearLayout item=row();
        android.widget.ImageView icon=new android.widget.ImageView(activity);
        ContactAddress address=ContactAddress.fromKey(entry.key());
        if(contacts)icon.setImageDrawable(DesktopContactShortcuts.contactIcon(activity,entry.icon(),address,entry.label()));
        else icon.setImageDrawable(DesktopContactShortcuts.shortcutIcon(activity,entry));
        LinearLayout.LayoutParams iconBounds=new LinearLayout.LayoutParams(dp(36),dp(36));
        iconBounds.setMarginEnd(dp(12));item.addView(icon,iconBounds);
        String publisher=DesktopContactShortcuts.publisher(entry.key());
        String type=address!=null?address.typeLabel():DesktopContactShortcuts.PACKAGE.equals(publisher)?"微信":
                publisher==null?"应用快捷方式":publisher;
        item.addView(optionLabels(entry.label(),address==null?type:type+" · "+address.address()),
                new LinearLayout.LayoutParams(0,-2,1));
        TextView remove=new TextView(activity);
        remove.setText("删除");remove.setTextSize(12);remove.setTextColor(secondary);
        remove.setContentDescription("删除"+entry.label());remove.setGravity(Gravity.CENTER);
        remove.setOnClickListener(view->{
            remove.setEnabled(false);ScrollView owner=scroll;
            WECHAT_WORKER.execute(()->{
                boolean saved=ShortcutSettingsClient.remove(activity,kind,entry.key());
                if(saved)DesktopContactShortcuts.requestRetention(activity,entry.key(),false);
                activity.runOnUiThread(()->{
                    if(scroll!=owner || !isAttachedToWindow())return;
                    if(saved)show(screen,false);
                    else {remove.setEnabled(true);Toast.makeText(activity,"删除失败，请重试",Toast.LENGTH_SHORT).show();}
                });
            });
        });
        item.addView(remove,new LinearLayout.LayoutParams(dp(48),dp(48)));
        group.addView(item);
    }

    private void appearanceOptions() {
        WorkspaceOptions options = WorkspaceSettingsStore.read(activity);
        section("主题与背景");
        LinearLayout appearance = card();
        menu(appearance,"主题模式",WorkspaceOptions.themeLabel(options.themeMode),this::chooseTheme);
        divider(appearance);
        menu(appearance, "工作区背景", WorkspaceBackground.selected(activity) ? "自定义图片" : "系统壁纸",
                this::chooseWorkspaceBackground);
        add(appearance, 0, 12);

        section("时间与日期");
        LinearLayout clock = card();
        switchOption(clock, "显示时间", "顶栏左侧显示当前时间", options.showTime,
                checked -> persist(WorkspaceSettingsStore.read(activity).withShowTime(checked)));
        divider(clock);
        switchOption(clock, "显示日期", "时间右侧显示日期；关闭后日期和农历一起隐藏", options.showDate,
                checked -> persist(WorkspaceSettingsStore.read(activity).withShowDate(checked)));
        divider(clock);
        switchOption(clock, "显示农历", "日期下方显示农历", options.showLunar,
                checked -> persist(WorkspaceSettingsStore.read(activity).withShowLunar(checked)));
        add(clock, 0, 0);
    }

    private void sharingOptions() {
        WorkspaceOptions options = WorkspaceSettingsStore.read(activity);
        LinearLayout sharing=card();
        switchOption(sharing,"拖曳分享","将文字、图片和文件拖到分享栏或小窗；关闭后隐藏顶栏内容和截图入口",
                options.dragShareEnabled,checked->persist(WorkspaceSettingsStore.read(activity).withDragShareEnabled(checked)));
        add(sharing,0,0);
    }

    private void about() {
        android.widget.ImageView icon = new android.widget.ImageView(activity);
        icon.setImageDrawable(activity.getApplicationInfo().loadIcon(activity.getPackageManager()));
        icon.setBackground(shape(surface, dp(20)));
        icon.setClipToOutline(true);
        icon.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams iconBounds = new LinearLayout.LayoutParams(dp(88), dp(88));
        iconBounds.gravity = Gravity.CENTER_HORIZONTAL;
        iconBounds.topMargin = dp(24);
        content.addView(icon, iconBounds);

        TextView name = text("OneStepLite", 22, primary);
        name.setGravity(Gravity.CENTER);
        name.setTypeface(name.getTypeface(), android.graphics.Typeface.BOLD);
        add(name, 12, 4);
        TextView description = text("面向小米 HyperOS 的多任务工作区\n支持实时小窗、任务切换和跨应用拖曳分享", 14, secondary);
        description.setGravity(Gravity.CENTER);
        add(description, 0, 8);
        if (!activity.installedVersion().isEmpty()) {
            TextView version = text("版本 " + activity.installedVersion(), 12, secondary);
            version.setGravity(Gravity.CENTER);
            add(version, 0, 4);
        }

        LinearLayout links = card();
        menu(links, "源码地址", null, () -> activity.openAboutLink(ReleaseUpdates.REPOSITORY));
        divider(links);
        releaseMenu(links, "检查更新", activity::checkForUpdate);
        divider(links);
        menu(links, "运行诊断", "查看最近事件并导出，不含消息正文", activity::showDiagnostics);
        add(links, 24, 0);
    }

    boolean isAboutPage() { return screen == ABOUT; }

    private void releaseMenu(LinearLayout group, String title, Runnable action) {
        releaseRow = menu(group, title, null, action);
        releaseDot = new View(activity);
        releaseDot.setBackground(shape(0xffff453a, dp(4)));
        releaseDot.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams bounds = new LinearLayout.LayoutParams(dp(8), dp(8));
        bounds.setMarginEnd(dp(8));
        releaseRow.addView(releaseDot, releaseRow.getChildCount() - 1, bounds);
        refreshReleaseBadge();
    }

    void refreshReleaseBadge() {
        if (releaseDot == null || releaseRow == null) return;
        boolean update = activity.hasReleaseUpdate();
        releaseDot.setVisibility(update ? View.VISIBLE : View.GONE);
        releaseRow.setStateDescription(update ? "有可用正式版更新" : null);
    }

    private void switchOption(LinearLayout group, String label, String detail, boolean checked,
            java.util.function.Predicate<Boolean> save) {
        LinearLayout item=row(), labels=optionLabels(label,detail);
        LinearLayout.LayoutParams textBounds=new LinearLayout.LayoutParams(0,-2,1);
        textBounds.rightMargin=dp(16);item.addView(labels,textBounds);
        Switch toggle=settingsSwitch(label,checked);
        item.addView(toggle,new LinearLayout.LayoutParams(-2,-2));
        final boolean[] reverting={false};
        final String description=label+"，"+(detail==null?"":detail+"，");
        item.setContentDescription(description+(checked?"已开启":"已关闭"));
        toggle.setOnCheckedChangeListener((button,value)->{
            if(reverting[0])return;
            item.setContentDescription(description+(value?"已开启":"已关闭"));
            if(!save.test(value)) {reverting[0]=true;button.setChecked(!value);reverting[0]=false;}
        });
        item.setOnClickListener(v->toggle.toggle());group.addView(item);
    }

    private LinearLayout optionLabels(String label,String detail) {
        LinearLayout labels=new LinearLayout(activity);labels.setOrientation(LinearLayout.VERTICAL);
        TextView title=text(label,WorkspacePopupStyle.TITLE_SP,primary);title.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        labels.addView(title);
        if(detail!=null) {
            TextView description=text(detail,WorkspacePopupStyle.SUPPORT_SP,secondary);
            LinearLayout.LayoutParams bounds=new LinearLayout.LayoutParams(-1,-2);bounds.topMargin=dp(4);
            labels.addView(description,bounds);
        }
        return labels;
    }

    /** All selection pages share the system indicator, spacing, labels and click target. */
    private void choiceOption(LinearLayout group,String label,String detail,boolean checked,
            boolean enabled,Runnable select) {
        LinearLayout item=row();
        LinearLayout labels=optionLabels(label,detail);
        LinearLayout.LayoutParams labelBounds=new LinearLayout.LayoutParams(0,-2,1);
        labelBounds.rightMargin=dp(8);item.addView(labels,labelBounds);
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

    private void landscape() {
        int[] modes={WorkspaceOptions.VIDEO_TURNED,WorkspaceOptions.VIDEO_FULLSCREEN};
        String[] detail={"横屏显示在主窗，小窗保持可用","退出工作区，使用原生全屏"};
        int selected=WorkspaceSettingsStore.read(activity).landscapeVideo;
        for(int i=0;i<modes.length;i++) {
            final int choice=modes[i];
            diagramOption(WorkspaceOptions.landscapeLabel(choice),detail[i],choice==selected,true,
                    new VideoModeDiagram(activity,choice,secondary,dark?0xff353840:0xffe9e9e9,BLUE),()->{
                        if(persist(WorkspaceSettingsStore.read(activity).withLandscapeVideo(choice)))show(LANDSCAPE,false);
                    });
        }
        previewNote("下次进入横屏时生效");
    }

    private void diagramOption(String title,String detail,boolean selected,boolean enabled,View diagram,Runnable select) {
        LinearLayout group=card();
        choiceOption(group,title,detail,selected,enabled,select);
        addDiagram(group,diagram,enabled);
        if(enabled) {group.setOnClickListener(v->select.run());diagram.setOnClickListener(v->select.run());}
        add(group,0,14);
    }

    private void addDiagram(LinearLayout group,View diagram,boolean enabled) {
        LinearLayout.LayoutParams preview=new LinearLayout.LayoutParams(-1,dp(206));
        preview.leftMargin=preview.rightMargin=dp(12);preview.bottomMargin=dp(12);
        diagram.setAlpha(enabled?1f:.45f);group.addView(diagram,preview);
    }

    private void previewNote(String value) {
        TextView note=text(value,12,secondary);
        note.setPadding(dp(16),dp(2),dp(16),0);add(note,0,0);
    }

    private Switch settingsSwitch(String label, boolean checked) {
        return WorkspaceSwitch.create(activity,label,checked);
    }

    private void swap() {
        int selected=WorkspaceSettingsStore.read(activity).swapMode;
        for(int mode=0;mode<2;mode++) {
            final int choice=mode;
            diagramOption(WorkspaceOptions.modeLabel(mode),mode==WorkspaceOptions.FIXED_MAIN
                    ?"B 进入原主窗，A 收入右侧小窗":"B 在原侧放大，A 收入左侧小窗",mode==selected,true,
                    new SwapModeDiagram(activity,mode,secondary,dark?0xff353840:0xffe9e9e9,BLUE),()->{
                        if(persist(WorkspaceSettingsStore.read(activity).withSwapMode(choice)))show(SWAP,false);
                    });
        }
        previewNote("下次交换主窗与小窗时生效");
    }

    private String gestureLabel(int mode) {
        return switch(mode){
            case WorkspaceOptions.BOTTOM_CENTER_OUTWARD -> "底部向外滑";
            case WorkspaceOptions.BOTTOM_CORNER_INWARD -> "底角斜向上滑";
            default -> "状态栏向内滑";
        };
    }

    private void gesture() {
        WorkspaceOptions options = WorkspaceSettingsStore.read(activity);
        boolean lineHidden = EntryGestureSettings.lineHidden(activity);
        int selected = options.entryGesture;
        entryGestureOption(WorkspaceOptions.STATUS_BAR_INWARD,
                "状态栏向内滑", "从状态栏左侧或右侧向屏幕中间滑动", selected, true);
        entryGestureOption(WorkspaceOptions.BOTTOM_CORNER_INWARD,
                "底角斜向上滑", "从屏幕左下角或右下角斜向内上滑，支持保留系统手势提示线", selected, true);
        String detail = lineHidden ? "从屏幕底部任意位置向左或向右滑动"
                : "需先在系统设置中关闭手势提示线";
        entryGestureOption(WorkspaceOptions.BOTTOM_CENTER_OUTWARD,
                "底部向外滑", detail, selected, lineHidden);
        previewNote("选择后自动保存。工作区打开后，再做一次当前手势即可退出。");
    }

    private void entryGestureOption(int mode,String label,String detail,int selectedMode,boolean enabled) {
        diagramOption(label,detail,selectedMode==mode,enabled,
                new EntryGestureDiagram(activity,mode,secondary,dark?0xff353840:0xffe9e9e9,BLUE),()->{
                    if(!EntryGesturePolicy.canSelect(mode,EntryGestureSettings.lineHidden(activity)))
                        Toast.makeText(activity,"请先关闭系统手势提示线",Toast.LENGTH_SHORT).show();
                    else persist(WorkspaceSettingsStore.read(activity).withEntryGesture(mode));
                    show(GESTURE,false);
                });
    }

    @Override protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        try {
            activity.getContentResolver().registerContentObserver(
                    android.provider.Settings.Global.getUriFor(EntryGestureSettings.HIDE_GESTURE_LINE),
                    false, gestureObserver);
            gestureObserverRegistered=true;
        } catch (RuntimeException unavailable) { /* Selection and runtime still check live state. */ }
    }

    @Override protected void onDetachedFromWindow() {
        if(gestureObserverRegistered)try{
            activity.getContentResolver().unregisterContentObserver(gestureObserver);
        }catch(RuntimeException unavailable){ /* The resolver may already be gone during teardown. */}
        gestureObserverRegistered=false;
        super.onDetachedFromWindow();
    }

    private boolean persist(WorkspaceOptions options) {
        if (WorkspaceSettingsStore.write(activity, options)) return true;
        Toast.makeText(activity, "未能保存，请重试", Toast.LENGTH_SHORT).show();
        return false;
    }

    LinearLayout card() {
        LinearLayout group = new LinearLayout(activity);
        group.setOrientation(LinearLayout.VERTICAL);
        GradientDrawable material = new GradientDrawable();
        material.setColor(surface);
        material.setCornerRadius(activity.settingsDimension("miuix_theme_radius_common", 16));
        group.setBackground(material);
        group.setClipToOutline(true);
        return group;
    }

    private LinearLayout row() {
        LinearLayout row = new LinearLayout(activity);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(activity.settingsDimension("miuix_preference_item_min_height", 56));
        row.setPadding(dp(16), dp(12), dp(16), dp(12));
        row.setBackground(new RippleDrawable(ColorStateList.valueOf(dark ? 0x18ffffff : 0x0b000000),
                null, shape(0xffffffff, 0)));
        return row;
    }

    private LinearLayout menu(LinearLayout group, String title, String summary, Runnable action) {
        return menuRow(group,title,summary==null?null:text(summary,12,secondary),action);
    }

    LinearLayout menuRow(LinearLayout group,String title,TextView summary,Runnable action) {
        LinearLayout row = row();
        LinearLayout labels = new LinearLayout(activity);
        labels.setOrientation(LinearLayout.VERTICAL);
        labels.addView(text(title, 16, primary));
        if (summary != null) {
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
            lp.topMargin = dp(3);
            labels.addView(summary, lp);
        }
        row.addView(labels, new LinearLayout.LayoutParams(0, -2, 1));
        View arrow = new View(activity);
        arrow.setBackground(new Chevron());
        arrow.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        row.addView(arrow, new LinearLayout.LayoutParams(dp(22), dp(22)));
        row.setContentDescription(summary == null ? title : title+"，"+summary.getText());
        row.setOnClickListener(v -> action.run());
        group.addView(row);
        return row;
    }

    private void divider(LinearLayout group) {
        View divider = new View(activity);
        divider.setBackgroundColor(dark ? 0x08ffffff : 0x04000000);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, dp(.5f));
        lp.leftMargin = lp.rightMargin = dp(20);
        group.addView(divider, lp);
    }

    private void section(String title) {
        TextView section = text(title, 13, secondary);
        section.setPadding(dp(16), dp(8), dp(16), 0);
        section.setAccessibilityHeading(true);
        add(section, 0, 8);
    }

    private void chooseTheme() {
        int current=WorkspaceSettingsStore.read(activity).themeMode;
        java.util.List<String> labels=new java.util.ArrayList<>();
        for(int mode=WorkspaceOptions.THEME_SYSTEM;mode<=WorkspaceOptions.THEME_DARK;mode++)
            labels.add(WorkspaceOptions.themeLabel(mode));
        showChoiceDialog("主题模式",labels,current-WorkspaceOptions.THEME_SYSTEM,index->{
            int choice=index+WorkspaceOptions.THEME_SYSTEM;
            if(persist(WorkspaceSettingsStore.read(activity).withThemeMode(choice)))activity.recreate();
        });
    }

    android.app.Dialog showChoiceDialog(String title,java.util.List<String> labels,int current,
            java.util.function.IntConsumer select) {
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
                if(choice!=current)select.accept(choice);
            });
        }
        body.addView(choices,new LinearLayout.LayoutParams(-1,-2));
        dialog.setContentView(body);dialog.show();
        android.view.Window window=dialog.getWindow();
        if(window!=null){WorkspacePopupStyle.size(window,activity);window.setLayout(WorkspacePopupStyle.width(activity),-2);}
        return dialog;
    }

    private void chooseWorkspaceBackground() {
        boolean custom = WorkspaceBackground.selected(activity);
        android.app.Dialog dialog = new android.app.Dialog(activity);
        dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE);
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);
        WorkspacePopupStyle.decorate(body, null);
        WorkspacePopupStyle.heading(body, "工作区背景", dialog::dismiss);
        LinearLayout choices = card();
        choiceOption(choices, "系统壁纸", null, !custom, true, () -> {
            dialog.dismiss();
            if (custom) activity.updateWorkspaceBackground(null);
        });
        divider(choices);
        choiceOption(choices, "自定义图片", custom ? "点击更换图片" : null, custom, true, () -> {
            dialog.dismiss();
            activity.pickWorkspaceBackground();
        });
        body.addView(choices, new LinearLayout.LayoutParams(-1, -2));
        dialog.setContentView(body);
        dialog.show();
        android.view.Window window = dialog.getWindow();
        if (window != null) {
            WorkspacePopupStyle.size(window, activity);
            window.setLayout(WorkspacePopupStyle.width(activity), -2);
        }
    }

    private TextView text(String value, int size, int color) {
        TextView text = new TextView(activity);
        text.setText(value); text.setTextSize(size); text.setTextColor(color);
        text.setIncludeFontPadding(false);
        text.setLineSpacing(dp(2), 1f);
        return text;
    }

    private void add(View view, int top, int bottom) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.topMargin = dp(top); lp.bottomMargin = dp(bottom);
        content.addView(view, lp);
    }

    private GradientDrawable shape(int color, float radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color); shape.setCornerRadius(dp(radius));
        return shape;
    }

    private int dp(float value) { return Math.max(value > 0 ? 1 : 0, Math.round(value * getResources().getDisplayMetrics().density)); }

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
