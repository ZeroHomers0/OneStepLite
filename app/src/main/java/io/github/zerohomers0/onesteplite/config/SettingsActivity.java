package io.github.zerohomers0.onesteplite;

import android.app.Activity;
import android.content.Intent;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Workspace settings opened by the native system Settings entry. */
public final class SettingsActivity extends Activity {
    private static final int PICK_WORKSPACE_BACKGROUND = 41;
    private static final int CREATE_DIAGNOSTICS = 42;
    private static final int PICK_CONTACT_SMS = 44;
    private static SettingsWrites edits;
    private static java.lang.ref.WeakReference<SettingsActivity> visible = new java.lang.ref.WeakReference<>(null);
    private WorkspaceSettingsPage settings;

    WorkspaceOptions options() {
        if (edits == null) {
            android.content.Context app = getApplicationContext();
            edits = new SettingsWrites(WorkspaceSettingsStore.read(app),
                    BackgroundExecutor.single("OneStepLite-preferences"), app.getMainExecutor(),
                    snapshot -> WorkspaceSettingsStore.write(app, snapshot), SettingsActivity::restoreOptions);
        }
        return edits.current();
    }

    void saveOptions(WorkspaceOptions options) { edits.save(options); }

    private static void restoreOptions(WorkspaceOptions saved) {
        SettingsActivity page = visible.get();
        if (page == null || page.isDestroyed() || page.isFinishing()) return;
        page.releaseMessage("未能保存，已恢复上次设置");
        if (page.renderedTheme != saved.themeMode) page.recreate();
        else page.settings.refreshLayout();
    }

    private int renderedTheme;
    private TextView pageTitle;
    private Resources systemSettingsResources;
    private boolean updatingBackground;
    private boolean showingDiagnostics;
    private boolean checkingRelease;
    private String installedVersion = "";
    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        DiagnosticRuntime.configure(DiagnosticsProtocol.Role.MODULE);
        DiagnosticRuntime.event(DiagnosticsProtocol.Stage.MODULE_LOAD, DiagnosticsProtocol.Result.OK);
        try {
            String version = getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
            if (version != null) installedVersion = version;
        } catch (android.content.pm.PackageManager.NameNotFoundException ignored) { }
        try {
            systemSettingsResources = createPackageContext(Packages.SETTINGS, 0)
                    .createConfigurationContext(getResources().getConfiguration()).getResources();
        } catch (android.content.pm.PackageManager.NameNotFoundException ignored) { }

        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        renderedTheme = options().themeMode;
        HyperOsStyle.theme(renderedTheme);
        boolean dark=HyperOsStyle.dark(this);
        int pageBackground = dark ? 0xff14151a : 0xfff2f2f2;
        page.setBackgroundColor(pageBackground);
        getWindow().setBackgroundDrawable(new ColorDrawable(pageBackground));

        int barHeight = settingsDimension("miuix_appcompat_action_bar_default_height", 56);
        FrameLayout titleBar = new FrameLayout(this);
        pageTitle = new TextView(this);
        pageTitle.setTextSize(WorkspacePopupStyle.TITLE_SP);
        pageTitle.setTypeface(Typeface.create(pageTitle.getTypeface(), Typeface.BOLD));
        pageTitle.setTextColor(settingsColor("miuix_preference_primary_text_color_" + (dark ? "dark" : "light"),
                dark ? 0xfff4f5f8 : 0xff000000));
        pageTitle.setGravity(Gravity.CENTER);
        pageTitle.setSingleLine(true);
        pageTitle.setEllipsize(android.text.TextUtils.TruncateAt.END);
        pageTitle.setAccessibilityHeading(true);
        FrameLayout.LayoutParams titleBounds = new FrameLayout.LayoutParams(-1, -1);
        titleBounds.leftMargin = titleBounds.rightMargin = barHeight;
        titleBar.addView(pageTitle, titleBounds);
        titleBar.addView(WorkspacePopupStyle.backButton(this,pageTitle.getCurrentTextColor(),this::navigateBack),
                new FrameLayout.LayoutParams(barHeight,barHeight,Gravity.START|Gravity.CENTER_VERTICAL));
        page.addView(titleBar, new LinearLayout.LayoutParams(-1, barHeight));
        setContentView(page);

        settings = new WorkspaceSettingsPage(this, savedInstanceState);
        page.addView(settings, new LinearLayout.LayoutParams(-1, 0, 1f));
        getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::navigateBack);

        page.setOnApplyWindowInsetsListener((view, insets) -> {
            android.graphics.Insets bars = insets.getInsets(
                    WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout());
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom);
            return insets;
        });
        page.requestApplyInsets();

        WindowInsetsController controller = getWindow().getInsetsController();
        if (controller != null) {
            int lightBars = WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS
                    | WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;
            controller.setSystemBarsAppearance(dark ? 0 : lightBars, lightBars);
        }
    }

    @Override
    public void onConfigurationChanged(Configuration configuration) {
        super.onConfigurationChanged(configuration);
        // These size/direction changes are handled by this Activity. Keep the
        // real Window and log controller while rebuilding the responsive page.
        if (settings != null) settings.refreshLayout();
    }

    void setPageTitle(String title) {
        pageTitle.setText(title);
    }

    String installedVersion() { return installedVersion; }


    void openAboutLink(String url) {
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, Uri.parse(url)));
        } catch (android.content.ActivityNotFoundException unavailable) {
            releaseMessage("无法打开链接");
        }
    }

    void checkForUpdate() {
        if (checkingRelease) {
            releaseMessage("正在检查更新");
            return;
        }
        checkingRelease = true;
        BackgroundExecutor.execute(() -> {
            String tag;
            try { tag = ReleaseUpdates.fetchTag(); }
            catch (Exception unavailable) { tag = null; }
            String result = tag;
            runOnUiThread(() -> completeReleaseCheck(result));
        });
    }

    private void completeReleaseCheck(String tag) {
        checkingRelease = false;
        if (isFinishing() || isDestroyed()) return;
        if (tag == null) {
            releaseMessage("检查更新失败，请稍后重试");
            return;
        }
        if (!settings.isAboutPage()) return;
        if (ReleaseUpdates.newer(tag, installedVersion)) openAboutLink(ReleaseUpdates.page(tag));
        else releaseMessage("已是最新正式版");
    }

    private void releaseMessage(String message) {
        android.widget.Toast.makeText(this, message, android.widget.Toast.LENGTH_SHORT).show();
    }

    void pickWorkspaceBackground() {
        if (updatingBackground) return;
        Intent picker = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("image/*");
        try {
            startActivityForResult(picker, PICK_WORKSPACE_BACKGROUND);
        } catch (android.content.ActivityNotFoundException unavailable) {
            android.widget.Toast.makeText(this, "无法打开图片选择器", android.widget.Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if(result==RESULT_OK && request==PICK_CONTACT_SMS && data!=null){
            android.net.Uri selected=data.getData();
            if(selected==null && data.getClipData()!=null && data.getClipData().getItemCount()==1)
                selected=data.getClipData().getItemAt(0).getUri();
            settings.desktop.addContactAddress(selected);
            return;
        }
        if (data == null || data.getData() == null) return;
        if (request == PICK_WORKSPACE_BACKGROUND && result == RESULT_OK) {
            updateWorkspaceBackground(data.getData());
        } else if (request == CREATE_DIAGNOSTICS && result == RESULT_OK) {
            writeDiagnosticReport(data.getData());

        }
    }

    void pickContactAddress() {
        try{startActivityForResult(ContactAddress.picker(),PICK_CONTACT_SMS);}
        catch(android.content.ActivityNotFoundException unavailable){releaseMessage("没有可用的系统联系人选择器");}
    }

    @Override protected void onResume() {
        super.onResume();
        visible = new java.lang.ref.WeakReference<>(this);
        if(settings!=null)settings.desktop.refreshContactShortcuts();
    }

    void showDiagnostics() {
        if (showingDiagnostics) return;
        showingDiagnostics = true;
        releaseMessage("正在读取运行诊断");
        android.content.Context application = getApplicationContext();
        BackgroundExecutor.execute(() -> {
            DiagnosticExport.Summary summary = null;
            try {
                summary = DiagnosticExport.summary(application);
            } catch (java.io.IOException | RuntimeException unavailable) {
                // The result is reported on the UI thread below.
            }
            final DiagnosticExport.Summary value = summary;
            runOnUiThread(() -> {
                if (isDestroyed() || isFinishing()) return;
                if (value == null) {
                    showingDiagnostics = false;
                    releaseMessage("无法读取运行诊断");
                    return;
                }
                String missing = value.missingRoles().isEmpty() ? "完整" : value.missingRoles().replace("\"", "");
                String age = value.snapshotAgeSeconds() < 0L ? "无"
                        : value.snapshotAgeSeconds() < 60L ? value.snapshotAgeSeconds() + " 秒"
                        : (value.snapshotAgeSeconds() / 60L) + " 分钟";
                String message = "最近事件：" + value.events()
                        + "\n异常事件：" + value.abnormal()
                        + "\n可追溯异常码：" + value.abnormalDetails()
                        + "\n运行事实：" + value.runtimeFacts()
                        + "\n进程来源：" + value.processes()
                        + "\n最近阶段：" + value.latestEvent()
                        + "\n缺失来源：" + missing
                        + "\n快照年龄：" + age
                        + "\n保留：常规事件 10 分钟，异常事件与跨进程快照 24 小时"
                        + "\n快照记录构建标记、墙钟与 uptime，便于对齐多进程时间线"
                        + "\n\n仅保存阶段、结果、诊断码、耗时和计数；不包含消息正文、"
                        + "任务标识、坐标或文件 URI。";
                android.app.AlertDialog dialog = new android.app.AlertDialog.Builder(this)
                        .setTitle("运行诊断")
                        .setMessage(message)
                        .setNegativeButton("关闭", null)
                        .setPositiveButton("导出", (ignored, which) -> exportDiagnostics())
                        .create();
                dialog.setOnDismissListener(ignored -> showingDiagnostics = false);
                dialog.show();
            });
        });
    }

    void exportDiagnostics() {
        Intent create = new Intent(Intent.ACTION_CREATE_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("application/json")
                .putExtra(Intent.EXTRA_TITLE,
                        "onesteplite-diagnostics-" + System.currentTimeMillis() + ".json");
        try {
            startActivityForResult(create, CREATE_DIAGNOSTICS);
        } catch (android.content.ActivityNotFoundException unavailable) {
            releaseMessage("无法打开诊断保存位置");
        }
    }

    private void writeDiagnosticReport(Uri destination) {
        releaseMessage("正在整理运行诊断");
        android.content.Context application = getApplicationContext();
        BackgroundExecutor.execute(() -> {
            boolean saved;
            try {
                String report = DiagnosticExport.createReport(application);
                DiagnosticExport.write(application, destination, report);
                saved = true;
            } catch (java.io.IOException | RuntimeException unavailable) {
                saved = false;
            }
            final boolean success = saved;
            runOnUiThread(() -> {
                if (isDestroyed() || isFinishing()) return;
                releaseMessage(success ? "运行诊断已保存" : "运行诊断导出失败");
            });
        });
    }

    void updateWorkspaceBackground(Uri uri) {
        if (updatingBackground) return;
        updatingBackground = true;
        android.content.Context application = getApplicationContext();
        BackgroundExecutor.execute(() -> {
            boolean saved;
            try {
                if (uri == null) WorkspaceBackground.reset(application);
                else WorkspaceBackground.save(application, uri);
                saved = true;
            } catch (java.io.IOException | RuntimeException unavailable) {
                saved = false;
            }
            final boolean success = saved;
            runOnUiThread(() -> {
                updatingBackground = false;
                if (isDestroyed() || isFinishing()) return;
                if (success) settings.refreshLayout();
                else android.widget.Toast.makeText(this, uri == null ? "恢复背景失败" : "无法读取这张图片",
                        android.widget.Toast.LENGTH_SHORT).show();
            });
        });
    }

    int settingsColor(String name, int fallback) {
        try {
            if (systemSettingsResources != null) {
                int id = systemSettingsResources.getIdentifier(name, "color", Packages.SETTINGS);
                if (id != 0) return systemSettingsResources.getColor(id, null);
            }
        } catch (RuntimeException ignored) { }
        return fallback;
    }

    int settingsDimension(String name, int fallbackDp) {
        try {
            if (systemSettingsResources != null) {
                int id = systemSettingsResources.getIdentifier(name, "dimen", Packages.SETTINGS);
                if (id != 0) return systemSettingsResources.getDimensionPixelSize(id);
            }
        } catch (RuntimeException ignored) { }
        return Math.round(fallbackDp * getResources().getDisplayMetrics().density);
    }

    Drawable settingsDrawable(String name) {
        try {
            if (systemSettingsResources != null) {
                int id = systemSettingsResources.getIdentifier(name, "drawable", Packages.SETTINGS);
                if (id != 0) return systemSettingsResources.getDrawable(id, null);
            }
        } catch (RuntimeException ignored) { }
        return null;
    }

    @Override
    protected void onSaveInstanceState(Bundle state) {
        settings.save(state);
        super.onSaveInstanceState(state);
    }

    private void navigateBack() {
        if (!settings.goBack()) finish();
    }
}
