# Changelog

All notable changes to ZenKit Manager will be documented in this file.

The format is based on Keep a Changelog.

## [0.1.0] - 2026-12-29

### Added

- ZenKit 原生 Android「手机管家」MVP 工程骨架（Kotlin 2.4.21、AGP 9.4.1、Gradle 9.8.2、Compose + Material 3、`zenkit-common` 通过 `-PzenkitCommonPath` 接入）。
- 纯 Kotlin 领域层：存储分类规则（图片/视频/音频/文档/安装包/其他）、受保护目录与缓存目录识别、大文件阈值（50 MB）、目录分组、空目录与清理建议模型、格式化工具、设置编解码、应用排序与筛选、按 Android 版本选择存储权限策略；附单元测试。
- 数据层：设备状态（StatFs / ActivityManager / BatteryManager）、共享存储扫描器、安全清理器（规范路径校验、拒绝符号链接与上级目录穿越、缓存清空保留目录、空目录由深到浅删除）、应用列表读取（`StorageStatsManager` 精确大小或安装包估算降级）、存储权限引导与系统页面跳转、`SharedPreferences` 设置持久化。
- UI 层：浅色 / 深色调色板与分类配色、自绘 Canvas 图标、按压回弹 / 错峰入场 / 弹性进度条等动效、通用卡片/顶栏/对话框/按钮组件。
- 首页概览（存储进度、内存、电池、应用数量与快捷入口）、设置页（主题跟随系统/浅色/深色、权限状态、隐私说明）、权限引导页（Android 11+ 所有文件访问权限与传统存储权限）、存储分析页（分类统计、类别详情、大文件列表与文件详情、删除二次确认、缓存与空目录清理建议及确认）、应用管理页（列表、排序筛选、应用详情、系统详情与卸载入口及确认）。
- `ManagerViewModel` 状态机与 18 个 JVM 单测，覆盖初始化加载、权限授予后自动扫描、扫描失败、删除文件、缓存与空目录清理、排序筛选、主题持久化、消息去重等流程。
- 接入 ZenKit 图标包（`zenkit-app-icons-v2`）的 `manager` 正式启动图标：橄榄绿 `#738A2E`，三档滑杆 + 镂空隔离环 + 圆形旋钮；自适应前景 / 背景 PNG 原样复制，5 档密度传统图标由 1024px 主图缩放，替换早期占位矢量图标。
- README、CHANGELOG、TODO、Apache-2.0 LICENSE。
- API 36 模拟器实测主要页面，实测与未验清单记录于 `TODO.md`。

### Fixed

- 补充 `REQUEST_DELETE_PACKAGES` 权限，修复在 Android 14+ 上点击「去卸载」后系统卸载确认框无法弹出的问题。
- 修复 `ManagerCard` 在传入多个直接子项时（应用管理顶部统计卡片）内容垂直重叠的问题，卡片内容容器改为纵向排列。
- 修复类别详情中共享存储根目录分组标题显示为「0」的问题，现显示为「根目录 / 共享存储根目录」。
- 新增 `values-night` 主题与窗口背景色（深色 `#0E1118` / 浅色 `#F4F6FB`），修复深色系统模式下启动窗口为白底的闪屏问题。
