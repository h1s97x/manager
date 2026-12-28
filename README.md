# ZenKit 手机管家（ZenKit Manager）

面向国内使用习惯的 Android 原生「手机管家」，全简体中文界面，纯本地离线运行，**不申请 `INTERNET` 权限**，无广告、无统计、无账号，是 ZenKit 工具套件的一员。

当前版本：`0.1.0`（MVP）。

## 功能

- **首页概览**：共享存储总量 / 已用 / 可用与进度条；运行内存占用；电池电量与充电状态；已安装应用数量，点击卡片可进入对应页面。
- **存储分析**（Android 11+ 需「所有文件访问权限」，Android 8.0–10 使用传统存储权限）：
  - 按类别统计：图片、视频、音频、文档、安装包、其他，展示体积、文件数与占比，可进入类别详情按目录查看文件。
  - 大文件列表：列出 50 MB 及以上文件（最多 100 个），可跳转文件详情；删除前弹出二次确认对话框，删除后自动重新扫描。
  - 缓存清理建议：识别名称以 `cache` / `temp` / `tmp` / `thumbnails` / `log(s)`（含点号前缀）命名的目录，以及本应用自身的外部 / 内部缓存；确认后仅清空缓存目录内的内容并保留目录本身。
  - 空文件夹清理建议：列出扫描范围内的空目录（最多 50 个），按由深到浅顺序删除，删除前再次确认。
- **应用管理**：已安装应用列表（占用大小、版本、目标 SDK、安装时间、系统/第三方标识），支持按大小 / 名称 / 安装时间排序，按全部 / 第三方 / 系统筛选；点击进入应用详情，可跳转系统应用详情页、调用系统卸载确认框（系统应用明确标注不可直接卸载）。
- **权限引导**：分步骤说明权限用途，Android 11+ 跳转「所有文件访问权限」设置页并支持返回后自动检查、自动开始扫描；旧系统通过运行时权限弹窗申请；提供「重新检查授权」按钮。
- **设置**：主题（跟随系统 / 浅色 / 深色，持久化保存）、存储权限状态、使用情况访问权限状态（用于精确应用大小）、隐私说明与关于信息。
- **主题与动效**：基于 Material 3 的浅色 / 深色调色板与分类配色，按压回弹、列表错峰入场、进度条弹性动画、页面切换过渡、底部导航选中态过渡。
- 应用内所有图标均为 Canvas 自绘（`ManagerGlyph`），不引入扩展图标库。

## 技术栈

- Kotlin `2.4.21`，AGP `9.4.1`（app 模块启用 `com.android.application` 与 `compose.compiler`），Gradle Wrapper `9.8.2`，JVM 目标 17
- Jetpack Compose + Material 3，`minSdk 26`，`compileSdk / targetSdk 36`
- 共享 `com.zenkit:common`（通过 `-PzenkitCommonPath=...` 的 `includeBuild` 接入；本仓库未修改 `zenkit-common` 与其他仓库）
- 架构：纯 Kotlin `domain`（模型、规则、格式化、权限策略） + `data`（扫描 / 清理 / 应用查询 / 设备状态 / 设置存储） + `ui`（StateFlow 状态机、Compose 页面、主题、通用组件）
- 手动依赖注入 `AppContainer`；设置保存在 `SharedPreferences`（`manager_settings`），带版本化文本编解码，损坏时回退默认值

## 工程结构

```
app/src/main/kotlin/com/zenkit/manager/
├── ManagerApplication.kt / MainActivity.kt
├── data/
│   ├── Contracts.kt                    数据层接口
│   ├── AppContainer.kt                 手动依赖注入
│   ├── AndroidDeviceStatusProvider.kt  StatFs / ActivityManager / BatteryManager
│   ├── AndroidStorageScanner.kt        共享存储扫描、分类、大文件、缓存与空目录建议
│   ├── AndroidStorageCleaner.kt        带路径校验的删除、缓存与空目录清理
│   ├── AndroidAppRepository.kt         应用列表、StorageStatsManager 精确大小或安装包估算
│   ├── StorageAccess.kt                存储权限 / 使用情况访问 / 系统页面跳转
│   └── PreferencesSettingsStore.kt     KeyValueStore 与 SharedPreferences 实现
├── domain/
│   ├── Formatters.kt                   体积 / 时间 / 百分比格式化
│   ├── PermissionPolicy.kt             按 Android 版本选择权限模式
│   ├── StorageRules.kt (package model) 分类规则、受保护目录、大文件阈值、目录分组
│   └── model/                          Settings、StorageModels、AppModels、DeviceModels
└── ui/
    ├── ManagerApp.kt                   根页面、底部导航、Snackbar、返回处理
    ├── ManagerUiState.kt / ManagerViewModel.kt
    ├── theme/                          ManagerTheme、ManagerMotion、ManagerIcons
    ├── components/                     ManagerCard、ManagerTopBar、对话框、进度条等
    └── screen/                         首页、设置、权限引导、存储分析、文件/类别详情、应用列表与详情
app/src/test/kotlin/com/zenkit/manager/
├── data/PreferencesManagerSettingsStoreTest.kt
├── domain/ FileClassifierTest、FormattersTest、StorageRulesTest、AppSorterTest、PermissionPolicyTest
└── ui/ManagerViewModelTest.kt
```

## 构建与测试

需要 JDK 17 及以上（本次验证使用 JDK 22）与 Android SDK 36，并准备好同级的 `zenkit-common` 仓库。Gradle 缓存放在 `F:/gradle`，避免占用 C 盘：

```bash
cd F:/code/h1s97x/manager
GRADLE_USER_HOME=F:/gradle ./gradlew testDebugUnitTest assembleDebug \
  -PzenkitCommonPath=F:/code/h1s97x/zenkit-common --offline
```

Debug APK 输出在 `app/build/outputs/apk/debug/app-debug.apk`。版本号由根目录 `gradle.properties` 的 `VERSION_NAME` / `VERSION_CODE` 管理。

## 权限与隐私

| 权限 | 用途 | 说明 |
| --- | --- | --- |
| `MANAGE_EXTERNAL_STORAGE` | Android 11+ 扫描与清理共享存储 | 需用户在系统设置页手动开启 |
| `READ_EXTERNAL_STORAGE`（`maxSdkVersion=32`） | Android 8.0–10 读取共享存储 | 运行时申请 |
| `WRITE_EXTERNAL_STORAGE`（`maxSdkVersion=29`） | Android 8.0–9 删除 / 清理共享存储文件 | 运行时申请 |
| `QUERY_ALL_PACKAGES` | 读取已安装应用列表、版本与安装时间 | 仅本机读取 |
| `PACKAGE_USAGE_STATS` | 申请「使用情况访问」后用 `StorageStatsManager` 读取应用精确大小 | 未授权时自动降级为安装包体积估算并在界面标注 |
| `REQUEST_DELETE_PACKAGES` | 唤起系统卸载确认框卸载第三方应用 | 安装时自动授予，无运行时弹窗；实际卸载仍由系统确认框完成 |

- **不申请 `INTERNET` 网络权限**，无联网代码。
- `allowBackup=false`，不参与系统云备份。
- 设置只保存在本机 `SharedPreferences`；文件路径、大小、应用列表等只在本机读取与展示，不上传。
- 清理操作必须经用户确认；删除文件前会再次弹窗确认。

## 开源思路参考声明

动手前查阅了以下公开资料，仅借鉴产品交互与工程思路，**未复制任何上游代码或资源**：

- DiskUsage（F-Droid / GitHub 开源存储占用分析器）：按存储树扫描并用 `MANAGE_EXTERNAL_STORAGE` / `PACKAGE_USAGE_STATS` 获取信息的思路；
- SD Maid 公开 FAQ / Wiki：先扫描后由用户确认清理、普通应用无法直接清除其他应用私有缓存（需无障碍 / Shizuku / Root 等额外能力或跳转系统设置）的边界说明；
- AOSP「设置」存储页面的公开设计（分类展示存储占用）。

本项目全部代码为独立编写的 Kotlin / Jetpack Compose 实现，采用 Apache-2.0 许可；未引入上述项目的 GPL 或专有代码（包括 Dart / Java 源码与图标资源）。

## 应用图标说明

已接入 ZenKit 图标包（`F:/code/h1s97x/zenkit-app-icons-v2`，v2.1 补全的 `manager` 资产）的正式启动图标：橄榄绿 `#738A2E` 主色，图案为三条带圆形旋钮的滑杆与镂空隔离环。

- 自适应图标前景 `mipmap-xxxhdpi/ic_launcher_foreground.png`、背景 `mipmap-xxxhdpi/ic_launcher_background.png` 自图标包原样复制（与源文件 SHA-256 一致），由 `mipmap-anydpi-v26/ic_launcher.xml` 与 `ic_launcher_round.xml` 引用；
- 传统图标 `mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher.png` 由 1024px 主图按 LANCZOS 缩放为 48 / 72 / 96 / 144 / 192px，`ic_launcher_round.png` 与同密度 `ic_launcher.png` 相同；
- 早期自绘占位矢量图标已删除；未修改图标包仓库与其他应用仓库。

## 已知限制

详见 [TODO.md](TODO.md)。要点：

- Android 11+ 无法读取 `Android/data`、`Android/obb` 等受保护目录，扫描时会跳过顶层 `Android/`、`.android_secure/`、`LOST.DIR/`，并在页面说明；其他应用的私有缓存没有公开 API 可直接清理，本工具只清理共享存储中的缓存目录和自身缓存。
- 扫描设置上限：最多统计 80,000 个文件、保留 20,000 条文件记录、100 个大文件、30 条缓存建议、50 条空目录建议，最大目录深度 24；超出时界面提示「扫描结果已截断」。
- 应用精确大小依赖「使用情况访问」权限；未授权时只统计 APK 安装包体积并明确标注「安装包估算」。
- 卸载与打开系统应用详情通过系统页面完成，本应用不静默卸载。
- 缓存目录（名称形如 `cache` / `temp` / `tmp` / `thumbnails` / `log(s)`）中的文件会计入分类统计的总量与大文件判定，同时该目录也会作为缓存清理建议单独列出；嵌套在已识别缓存目录内的子目录不会重复生成建议。

## 验证

- JVM 单元测试：51 个用例全部通过（领域规则、格式化、设置编解码、存储、权限策略与 ViewModel 状态机）。
- `aapt2 dump permissions` 校验 APK 权限：不包含 `INTERNET`，仅包含存储、应用列表、使用情况统计与系统卸载入口相关权限。
- `aapt2 dump badging` 确认应用图标指向 `mipmap-anydpi-v26/ic_launcher.xml`，APK 内含 5 档密度 `ic_launcher.png` / `ic_launcher_round.png` 及 xxxhdpi 自适应前景 / 背景 PNG。
- API 36 模拟器实测首页、权限引导、存储分析（分类 / 类别详情 / 文件详情 / 删除 / 缓存清理 / 空目录清理）、应用管理（列表 / 详情 / 系统卸载确认框）、设置与主题切换持久化，详细记录见 [TODO.md](TODO.md)。

## 许可证

本项目采用 [Apache License 2.0](LICENSE)。

Copyright 2026 H1S97X
