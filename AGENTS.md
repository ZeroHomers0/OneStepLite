# OneStepLite 项目约定

## 开发前必须阅读

- [README.md](README.md)：产品能力、安装启用、构建与测试入口。
- [docs/plans/项目结构与代码规范.md](docs/plans/项目结构与代码规范.md)：目录职责、分层边界、命名与代码风格、等价性约束（本地计划，不进入仓库）。
- 界面改动另读 [docs/界面与交互规范.md](docs/界面与交互规范.md)：组件复用、视觉、文案、动画与界面验收。
- 任务、窗口、输入或生命周期改动另读 [docs/系统与平台规范.md](docs/系统与平台规范.md)：进程、所有权、事务、通信与性能。

本项目是 Android/LSPosed 模块，没有独立 Web 前后端；分别以「界面层」与「系统层」描述职责。README 面向使用者，保持简洁；工程细节写入对应规范，避免在首页重复实现说明。

新增能力先检查同类代码与公共组件，不自行重设计。改动必须保持行为等价：`./gradlew :app:stageRelease` 通过、`test.ps1` 全绿、`checks=` 计数无意外变化。临时脚本放 `build/`（已忽略），不得提交 `build/`、`dist/`、`.gradle/`、`local.properties`、签名私钥、设备日志或个人截图。保留用户未提交的改动；提交、推送、发布分别按授权执行。

## 硬性约束

1. **类型名不带项目名。** 项目名只出现在包名、`AndroidManifest`、资源名与用户可见文案里。
2. **所有源码共用一个包名** `io.github.zerohomers0.onesteplite`，只按目录划分功能。不要拆真实子包，原因见规范第 7 节。
3. **不要在被 `tools/` 切片的方法里新增私有辅助方法**，切片只带走方法体，套件会编译失败。
4. **新增生产类若被某个套件编译到，必须逐个套件显式加入其 javac 源文件列表**，不要写批量替换脚本。
5. **`policy/` 不得 import `android.*`**，反射集中在 `platform/`。
6. **CI 与本地跑同一套检查。** `.github/workflows/build.yml` 的 `apk` 作业执行 `:app:lintRelease :app:stageRelease`（含 `verifyApk`），`tests` 作业执行 `test.ps1`。改动构建脚本时两边都要能跑通；`tools/assert_module_apk.py` 是唯一的包校验实现，不要再加 PowerShell 版本。
7. **Lint 基线只增不改。** `app/lint.xml` 只关掉对 LSPosed 模块不适用的检查；`app/lint-baseline.xml` 记录历史问题。新增代码不得往基线里加条目，确认旧条目失效时用 `./gradlew :app:updateLintBaseline` 重新生成并检查 diff。
8. **单个方法不超过 100 行。** 超长方法按「一件事」在类内拆成私有方法，不移动成员、不改可见性，避免影响 `tools/` 切片。
9. **版本号只有 `version.json` 一处。** `app/build.gradle.kts` 与 `build.ps1` 都从它读取 `name`/`code`/`runtimeMarker`；不要在任何脚本里再写死版本号。

## 生命周期、性能与发布

- 开机预热只做一次性资源准备；不得自动显示工作区、启动其他应用、创建真实应用任务或开启缩放续租。顶栏与 TaskView 预建由主线程一次性 IdleHandler 调度；缓存顶栏复用前绑定真实 Context 与监听器。离屏 TaskView 不添加到窗口，按用户、配置和工厂身份校验后复用；构造前记录开机尝试，同次开机的 SystemUI 重启不得触发循环重试。
- 未呼出工作区时不新增周期性媒体查询、渲染或心跳。显示时优先事件回调并合并刷新，隐藏、锁屏、detach 或 Binder 死亡时撤销对应调度与监听。
- 调整兜底频率前检查租约、超时与动画所有权；不能为减少调用破坏失联恢复、视频输入隔离或解锁提交门槛。调度次数下降不等同于已测得续航提升。
- 每次正式发布递增版本码。构建身份由 `tools/generate_build_identity.py` 从 `version.json` 生成，不在 Java 中复制版本或运行标记；Gradle 配置缓存必须跟踪版本文件。
- 正式发布使用仓库签名 CI，核对 tag、提交、APK 版本、签名证书与 SHA-256。本地未签名构建通过不代表正式 APK 已验收。
- 发布说明如实区分离线测试、既有版本真机验证与待重载验证。设备安装、重启和数据清理按用户授权单独执行。

## 任务进度通知（Beacon 推送）

`beacon` MCP 已注册为全局连接（`json-beacon`，stdio，`D:\code\beacon\mcp\beacon.mjs`），工具为
`mcp__beacon__push_notification` / `mcp__beacon__beacon_status` / `mcp__beacon__beacon_apps`。

在以下三种时机主动调用 `push_notification`，不要在每个提问里等用户说明，也不要每轮回复都推：

1. **里程碑达成**：构建通过、测试全绿、部署成功、迁移完成、重构收尾等可交付阶段。
2. **需要用户决策**：出现分叉且无法从代码、需求或惯例中确定；或即将执行难以撤销、影响外部的操作。
3. **任务结束或失败**：整轮任务完成，或失败、被阻塞、放弃某条路径。

不要推送：日常问答、单文件小改、只读查询、用户就在终端前看着的短交互；也不要在循环里高频推送，同一件事只推一条。

推送要求：

- `title` 用短名词短语（如「构建通过」「需要你选方案」「迁移失败」）。
- `body` 用 Markdown，结论先行，给关键数字（文件数、测试数、耗时、错误码）和下一步。
- 失败或需决策用 `priority: 8`，里程碑完成用 `5`，仅供参考用 `0`–`1`（仅保存）。
- 只推摘要，大段报告用 `body_file` 指向本机文件；不要包含密钥、令牌或真实消息正文。

Beacon 只能下发通知，不能读手机状态；服务端返回成功只表示已排队投递，省电模式下可能有分钟级延迟。

> 去重：`~/.dsh/AGENTS.md` 与 `D:\code\beacon\AGENTS.md` 里有同一套规则，三处视为同一条，只推一条。
