# 手机管家

## 应用简介

本地运行的 Android 手机管理工具，简体中文界面，不申请网络权限，无广告、无统计、无账号。提供存储概览、存储分析与清理、应用管理和权限引导。

当前版本：0.1.0。

## 主要功能

- **首页概览**：共享存储总量 / 已用 / 可用空间、运行内存占用、电池电量与充电状态、已安装应用数量。
- **存储分析**：
  - 按类别统计图片、视频、音频、文档、安装包与其他，可进入类别按目录查看文件。
  - 大文件列表：列出 50 MB 及以上文件并查看详情；删除前二次确认，删除后自动重新扫描。
  - 缓存清理建议：识别名称含 `cache` / `temp` / `tmp` / `thumbnails` / `log(s)` 的目录以及本应用自身缓存，确认后仅清空目录内容。
  - 空文件夹清理建议：列出空目录，按由深到浅顺序删除，删除前再次确认。
- **应用管理**：已安装应用列表（占用大小、版本、目标 SDK、安装时间、系统 / 第三方标识），支持按大小 / 名称 / 安装时间排序与全部 / 第三方 / 系统筛选；可跳转系统应用详情页或唤起系统卸载确认框。
- **权限引导**：分步骤说明权限用途；Android 11+ 跳转「所有文件访问权限」设置页，旧系统通过运行时弹窗申请，支持返回后自动检查授权。
- **设置**：深浅色模式（跟随系统 / 浅色 / 深色）、存储与使用情况访问权限状态、隐私说明与关于。

## 系统要求

- Android 8.0（API 26）及以上，targetSdk 36

## 安装与构建

需要 JDK 17 与 Android SDK 36。依赖本地共享库 zenkit-common，构建前需先将其发布到本地 Maven 仓库或按项目配置传入其路径（`-PzenkitCommonPath`）。

```bash
./gradlew :app:assembleDebug
```

调试包输出在 `app/build/outputs/apk/debug/app-debug.apk`，版本号由 `gradle.properties` 的 `VERSION_NAME` / `VERSION_CODE` 管理。

## 权限与隐私

| 权限 | 用途 |
| --- | --- |
| `MANAGE_EXTERNAL_STORAGE` | Android 11+ 扫描与清理共享存储，需在系统设置页手动开启 |
| `READ_EXTERNAL_STORAGE`（maxSdkVersion=32） | Android 8.0–10 读取共享存储 |
| `WRITE_EXTERNAL_STORAGE`（maxSdkVersion=29） | Android 8.0–9 删除 / 清理共享存储文件 |
| `QUERY_ALL_PACKAGES` | 读取已安装应用列表、版本与安装时间 |
| `PACKAGE_USAGE_STATS` | 通过「使用情况访问」读取应用精确大小，未授权时降级为安装包体积估算 |
| `REQUEST_DELETE_PACKAGES` | 唤起系统卸载确认框卸载第三方应用 |

- 不声明 `INTERNET` 权限，无联网代码；`allowBackup=false`，不参与系统云备份。
- 设置只保存在本机 SharedPreferences；文件路径、大小与应用列表仅在本机读取，不上传。
- 清理与删除操作均需用户确认，删除前会再次弹窗确认。

## 已知限制

- Android 11+ 无法读取 `Android/data`、`Android/obb` 等受保护目录，扫描时跳过顶层的 `Android/`、`.android_secure/`、`LOST.DIR/`；其他应用的私有缓存没有公开 API 可直接清理。
- 扫描设有上限（最多 80,000 个文件、100 个大文件、30 条缓存建议、50 条空目录建议），超出时提示「扫描结果已截断」。
- 应用精确大小依赖「使用情况访问」权限，未授权时只显示安装包体积估算。
- 卸载与打开系统应用详情通过系统页面完成，本应用不会静默卸载。
- 无云同步、无账号，设置不随系统备份迁移。

## 许可证

本项目采用 [Apache License 2.0](LICENSE)。

Copyright 2026 H1S97X
