package io.github.zerohomers0.onesteplite;

import android.os.Bundle;
import static io.github.zerohomers0.onesteplite.SettingsNavigation.*;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** Settings use the installed system Settings resources and layout proportions. */
final class WorkspaceSettingsPage extends SettingsComponents {
    private final int[] scrollPositions = new int[ADVANCED + 1];
    private final SettingsNavigation navigation;
    private ShortcutManagementPage shortcutPage;
    private final ShortcutManagementPage.Warmup shortcutWarmup=new ShortcutManagementPage.Warmup();
    private Bundle shortcutDraft;
    final DesktopShortcutPage desktop = new DesktopShortcutPage(this);
    int screen;
    ScrollView scroll;

    WorkspaceSettingsPage(SettingsActivity activity, Bundle state) {
        super(activity);
        navigation = new SettingsNavigation(state == null ? SHORTCUTS : state.getInt("editor_origin", SHORTCUTS));
        if (state != null) {
            int[] saved = state.getIntArray("settings_scroll");
            if (saved != null)
                System.arraycopy(saved, 0, scrollPositions, 0, Math.min(saved.length, scrollPositions.length));
        }
        int restored = state == null ? HOME : state.getInt("settings_page", HOME);
        shortcutDraft=state==null?null:state.getBundle("shortcuts");
        desktop.pendingWechatImport=state==null?null:state.getBundle("pending_wechat_import");
        show(switch (restored) {
            case SWAP, GESTURE, LANDSCAPE, APPS, SHARE, ABOUT,
                    WINDOWS, TOP_BAR, APPEARANCE, SHARING, CONTACTS, SHORTCUTS, ADVANCED -> restored;
            case LEGACY_MINI_PROGRAMS_PAGE -> CONTACTS;
            default -> HOME;
        }, false);
    }

    void save(Bundle state) {
        if(scroll!=null)scrollPositions[screen] = scroll.getScrollY();
        if(shortcutPage!=null){Bundle draft=new Bundle();shortcutPage.saveDraft(draft);state.putBundle("shortcuts",draft);}
        state.putInt("editor_origin", navigation.origin());
        state.putInt("settings_page", screen);
        state.putIntArray("settings_scroll", scrollPositions);
        if(desktop.pendingWechatImport!=null)state.putBundle("pending_wechat_import",desktop.pendingWechatImport);
    }

    void refreshLayout() {
        show(screen, false);
    }

    boolean goBack() {
        if (screen == HOME) return false;
        show(navigation.parent(screen), true);
        return true;
    }

    void show(int next, boolean animate) {
        if (scroll != null) scrollPositions[screen] = scroll.getScrollY();
        if(shortcutPage!=null) {
            shortcutDraft=new Bundle();if(next==screen)shortcutPage.saveDraft(shortcutDraft);
            shortcutPage=null;
        }
        boolean returning = next != screen && navigation.parent(screen) == next;
        navigation.entering(screen, next);
        screen = next;
        removeAllViews();
        scroll=null;
        if(next==APPS || next==SHARE){showShortcuts(next);enter(shortcutPage, animate, returning);return;}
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
            case TOP_BAR -> "顶栏与系统栏";
            case SHORTCUTS -> "快捷应用与联系人";
            case ADVANCED -> "高级设置";
            case APPEARANCE -> "外观";
            case SHARING -> "内容与分享";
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
            case SHORTCUTS -> shortcutOptions();
            case ADVANCED -> advanced();
            case APPEARANCE -> appearanceOptions();
            case SHARING -> sharingOptions();
            case CONTACTS -> desktop.render();
            default -> home();
        }
        ScrollView page = scroll;
        int restoreY = scrollPositions[next];
        page.post(() -> page.scrollTo(0, restoreY));
        enter(content, animate, returning);
    }

    private void enter(View page, boolean animate, boolean returning) {
        if (!animate || !android.animation.ValueAnimator.areAnimatorsEnabled()) return;
        boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
        page.setTranslationX((returning ^ rtl ? -1 : 1) * dp(28));
        page.setAlpha(0f);
        page.animate().translationX(0).alpha(1f).setDuration(OverlayMotionSpec.PAGE_MS).start();
    }

    private void showShortcuts(int next) {
        activity.setPageTitle(next==APPS?"管理快捷应用":"管理分享入口");
        shortcutPage=new ShortcutManagementPage(activity,next==APPS,shortcutDraft,shortcutWarmup,this);
        addView(shortcutPage,new FrameLayout.LayoutParams(-1,-1));
    }

    private void home() {
        shortcutWarmup.prepare(activity);
        WorkspaceOptions options = activity.options();
        LinearLayout preview = card();
        preview.addView(new SettingsPreview(activity, options, dark), new LinearLayout.LayoutParams(-1, dp(122)));
        TextView summary = text(WorkspaceOptions.modeLabel(options.swapMode) + " · " + gestureLabel(options.entryGesture), 13, secondary);
        summary.setGravity(Gravity.CENTER);
        summary.setPadding(dp(16), 0, dp(16), dp(16));
        preview.addView(summary);
        add(preview, 8, 12);
        section("常用");
        LinearLayout common = card();
        menu(common, "打开工作区的手势", gestureLabel(options.entryGesture), () -> show(GESTURE, true));
        divider(common);
        menu(common, "主窗与小窗交换", WorkspaceOptions.modeLabel(options.swapMode), () -> show(SWAP, true));
        add(common, 0, 12);

        section("工作区");
        LinearLayout categories = card();
        menu(categories, "窗口与操作", "小窗、键盘、横屏与锁屏", () -> show(WINDOWS, true));
        divider(categories);
        menu(categories, "顶栏与系统栏", "控件位置、通知栏与控制中心", () -> show(TOP_BAR, true));
        divider(categories);
        menu(categories, "快捷应用与联系人", "应用排序、桌面快捷方式与联系人", () -> show(SHORTCUTS, true));
        divider(categories);
        menu(categories, "外观", "主题、背景与时间日期", () -> show(APPEARANCE, true));
        divider(categories);
        menu(categories, "内容与分享", "拖曳分享与分享入口排序", () -> show(SHARING, true));
        add(categories, 0, 12);

        section("其他");
        LinearLayout information = card();
        menu(information, "高级设置", "运行诊断与日志导出", () -> show(ADVANCED, true));
        divider(information);
        menu(information, "关于", activity.installedVersion(), () -> show(ABOUT, true));
        add(information, 0, 0);
    }

    private void windowOptions() {
        WorkspaceOptions options = activity.options();
        section("小窗");
        LinearLayout interaction = card();
        switchOption(interaction, "滚动浏览小窗", "上下滑动查看其他小窗", options.scrollSideTasks,
                checked -> activity.saveOptions(activity.options().withScrollSideTasks(checked)));
        divider(interaction);
        switchOption(interaction, "隐藏小窗最近任务", "仅在工作区内生效，不关闭应用", options.hideSideRecents,
                checked -> activity.saveOptions(activity.options().withHideSideRecents(checked)));
        divider(interaction);
        switchOption(interaction, "切换时收纳主窗", "打开其他应用时收纳原主窗，无空位则直接切换",
                options.parkMainOnLaunch,
                checked -> activity.saveOptions(activity.options().withParkMainOnLaunch(checked)));
        add(interaction, 0, 12);

        section("键盘");
        LinearLayout keyboard = card();
        switchOption(keyboard, "全宽显示键盘",
                "竖屏时让主窗键盘铺满屏幕宽度",
                options.fullWidthKeyboard,
                checked -> activity.saveOptions(activity.options().withFullWidthKeyboard(checked)));
        add(keyboard, 0, 12);

        section("横屏");
        LinearLayout landscape = card();
        menu(landscape, "横屏应用显示位置", WorkspaceOptions.landscapeLabel(options.landscapeVideo),
                () -> show(LANDSCAPE, true));
        add(landscape, 0, 12);

        section("锁屏");
        LinearLayout lock = card();
        switchOption(lock, "解锁后恢复工作区", "保留窗口布局，解锁后继续使用", options.keepOnLock,
                checked -> activity.saveOptions(activity.options().withKeepOnLock(checked)));
        add(lock, 0, 0);
    }

    private void topBarOptions() {
        WorkspaceOptions options = activity.options();
        LinearLayout shortcuts=card();
        switchOption(shortcuts,"顶栏控件随窗口换边","操作按钮和应用标记跟随主窗换边",
                options.followTopBarSide,value->activity.saveOptions(activity.options().withFollowTopBarSide(value)));
        divider(shortcuts);
        TextView scope=text(scopeLabel(options),12,secondary);
        menuRow(shortcuts,"系统栏显示范围",scope,row -> chooseSystemBarScope(row, scope));
        add(shortcuts, 0, 0);
    }

    private String scopeLabel(WorkspaceOptions options) {
        return (options.fullWidthSystemBars?"全屏":"主窗")+" · 状态栏、灵动岛、通知栏和控制中心";
    }

    private void chooseSystemBarScope(View row, TextView scope) {
        WorkspaceOptions current=activity.options();
        showChoiceDialog("系统栏显示范围",java.util.List.of("主窗","全屏"),current.fullWidthSystemBars?1:0,index->{
            activity.saveOptions(activity.options().withFullWidthSystemBars(index==1));
            scope.setText(scopeLabel(activity.options()));
            row.setContentDescription("系统栏显示范围，" + scope.getText());
        });
    }

    private void appearanceOptions() {
        WorkspaceOptions options = activity.options();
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
                checked -> activity.saveOptions(activity.options().withShowTime(checked)));
        divider(clock);
        LinearLayout lunar = switchRow("显示农历", "随日期一起显示", options.showLunar,
                checked -> activity.saveOptions(activity.options().withShowLunar(checked)));
        setLunarEnabled(lunar, options.showDate);
        switchOption(clock, "显示日期", "关闭时同时隐藏农历", options.showDate, checked -> {
            activity.saveOptions(activity.options().withShowDate(checked));
            setLunarEnabled(lunar, checked);
        });
        divider(clock);
        clock.addView(lunar);
        add(clock, 0, 0);
    }

    private void setLunarEnabled(LinearLayout row, boolean enabled) {
        row.setEnabled(enabled);
        row.setAlpha(enabled ? 1f : .5f);
        for (int i=0; i<row.getChildCount(); i++) row.getChildAt(i).setEnabled(enabled);
    }

    private void shortcutOptions() {
        LinearLayout shortcuts=card();
        menu(shortcuts,"管理快捷应用","显示方式与应用顺序",()->show(APPS,true));
        divider(shortcuts);
        menu(shortcuts,"管理桌面快捷方式","添加应用快捷方式和联系人",()->show(CONTACTS,true));
        add(shortcuts,0,0);
    }

    private void advanced() {
        LinearLayout group=card();
        menu(group,"运行诊断","查看和导出最近事件，不含消息正文",activity::showDiagnostics);
        add(group,0,0);
    }

    private void sharingOptions() {
        WorkspaceOptions options = activity.options();
        LinearLayout sharing=card();
        switchOption(sharing,"拖曳分享","将文字、图片和文件拖到分享栏或小窗；关闭后隐藏顶栏内容和截图入口",
                options.dragShareEnabled,checked->activity.saveOptions(activity.options().withDragShareEnabled(checked)));
        divider(sharing);
        menu(sharing,"管理分享入口","选择分享目标并调整顺序",()->show(SHARE,true));
        add(sharing,0,0);
    }

    private void about() {
        android.widget.ImageView icon = new android.widget.ImageView(activity);
        icon.setImageDrawable(activity.getApplicationInfo().loadIcon(activity.getPackageManager()));
        icon.setBackground(shape(surface, 20));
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
        TextView description = text("面向小米 HyperOS 的多任务工作区\n项目已停止维护，源码和历史版本仍可下载", 14, secondary);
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
        menu(links, "检查更新", "仅在点击时访问 GitHub", activity::checkForUpdate);
        add(links, 24, 0);
    }

    boolean isAboutPage() { return screen == ABOUT; }

    private void landscape() {
        int[] modes={WorkspaceOptions.VIDEO_TURNED,WorkspaceOptions.VIDEO_FULLSCREEN};
        String[] detail={"横屏显示在主窗，小窗保持可用","退出工作区，使用原生全屏"};
        int selected=activity.options().landscapeVideo;
        for(int i=0;i<modes.length;i++) {
            final int choice=modes[i];
            diagramOption(WorkspaceOptions.landscapeLabel(choice),detail[i],choice==selected,true,
                    new VideoModeDiagram(activity,choice,secondary,dark?0xff353840:0xffe9e9e9,BLUE),()->{
                        activity.saveOptions(activity.options().withLandscapeVideo(choice));show(LANDSCAPE,false);
                    });
        }
        previewNote("下次进入横屏时生效");
    }

    private void swap() {
        int selected=activity.options().swapMode;
        for(int mode=0;mode<2;mode++) {
            final int choice=mode;
            diagramOption(WorkspaceOptions.modeLabel(mode),mode==WorkspaceOptions.FIXED_MAIN
                    ?"B 进入原主窗，A 收入右侧小窗":"B 在原侧放大，A 收入左侧小窗",mode==selected,true,
                    new SwapModeDiagram(activity,mode,secondary,dark?0xff353840:0xffe9e9e9,BLUE),()->{
                        activity.saveOptions(activity.options().withSwapMode(choice));show(SWAP,false);
                    });
        }
        previewNote("下次交换主窗与小窗时生效");
    }

    private String gestureLabel(int mode) {
        return mode==WorkspaceOptions.BOTTOM_CENTER_OUTWARD?"底部向外滑":"状态栏向内滑";
    }

    private void gesture() {
        int selected=activity.options().entryGesture;
        entryGestureOption(WorkspaceOptions.STATUS_BAR_INWARD,
                "状态栏向内滑", "从状态栏左侧或右侧向屏幕中间滑动", selected);
        entryGestureOption(WorkspaceOptions.BOTTOM_CENTER_OUTWARD,
                "底部向外滑", "从屏幕底部向左或向右滑动，手势提示线可显示或隐藏", selected);
        previewNote("选择后自动保存。工作区打开后，再做一次当前手势即可退出。");
    }

    private void entryGestureOption(int mode,String label,String detail,int selectedMode) {
        diagramOption(label,detail,selectedMode==mode,true,
                new EntryGestureDiagram(activity,mode,secondary,dark?0xff353840:0xffe9e9e9,BLUE),()->{
                    activity.saveOptions(activity.options().withEntryGesture(mode));
                    show(GESTURE,false);
                });
    }

    private void chooseTheme() {
        int current=activity.options().themeMode;
        java.util.List<String> labels=new java.util.ArrayList<>();
        for(int mode=WorkspaceOptions.THEME_SYSTEM;mode<=WorkspaceOptions.THEME_DARK;mode++)
            labels.add(WorkspaceOptions.themeLabel(mode));
        showChoiceDialog("主题模式",labels,current-WorkspaceOptions.THEME_SYSTEM,index->{
            int choice=index+WorkspaceOptions.THEME_SYSTEM;
            activity.saveOptions(activity.options().withThemeMode(choice));
            activity.recreate();
        });
    }

    private void chooseWorkspaceBackground() {
        boolean custom = WorkspaceBackground.selected(activity);
        showChoiceDialog("工作区背景", java.util.List.of("系统壁纸", custom ? "更换自定义图片" : "自定义图片"),
                custom ? 1 : 0, true, index -> {
                    if (index == 1) activity.pickWorkspaceBackground();
                    else if (custom) activity.updateWorkspaceBackground(null);
                });
    }
}
