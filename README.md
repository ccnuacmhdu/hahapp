# 闪球（Shanqiu）

一个用 Kotlin + Jetpack Compose 写的**极简但上头**的 Android 小游戏：
- 拖动蓝球躲避下落红球
- **第 1 关 30 秒通关**
- **第 2 关地狱模式（更快、更密）**
- 最高分本地保存

## 预览（Screenshots）

> 图片在 `output/` 目录下（你可以替换为自己的截图）

- `output/shanqiu01.png`
- `output/shangqiu02.png`
- `output/shangqiu03.png`

## 已打包文件（APK）

- **Debug APK**：`output/app-debug.apk`

> Debug 包适合测试，不适合上架商店。上架需要签名的 Release 包（见下文）。

## 项目结构

- `android/`：Android Studio 工程
  - `app/`：主模块
- `output/`：你放的截图与打包产物（APK）

## 如何运行（Android Studio）

1. 用 Android Studio 打开 `android/`
2. 等待 **Gradle Sync** 完成（第一次会下载 Gradle/依赖/SDK，比较慢是正常的）
3. 准备设备（二选一）：
   - **模拟器**：`Tools → Device Manager → Create device`
   - **真机**：连接 USB（开启开发者选项与 USB 调试）
4. 右上角选择运行配置 `app`，点 **Run ▶**

## Gradle Sync 到底在干啥？

`Sync Project with Gradle Files` 会：
- 读取 `build.gradle.kts` / `settings.gradle.kts`
- 下载 Gradle、Android Gradle Plugin、三方依赖
- 生成 IDE 需要的工程模型（这样才能 Run、识别资源、代码补全等）

所以**第一次很慢**，后面会快很多。

## 如何打包 APK

### 方式 A：Android Studio 一键打包（推荐新手）

- Debug APK（可直接安装测试）：
  - `Build → Build Bundle(s) / APK(s) → Build APK(s)`
- Release APK（用于发布/上架前的签名包）：
  - `Build → Generate Signed Bundle / APK…`
  - 选择 `APK`，创建/选择 keystore（务必备份）

生成的 APK 通常在：
- `android/app/build/outputs/apk/debug/app-debug.apk`
- `android/app/build/outputs/apk/release/app-release.apk`

### 方式 B：命令行打包

在 `android/` 目录执行：
- `./gradlew assembleDebug`
- `./gradlew assembleRelease`

## 如何安装到手机

### 安装 Debug/Release APK

1. 把 APK 传到手机（AirDrop/微信文件/网盘均可）
2. 在手机上点开 APK 安装
3. 若提示“禁止安装未知来源应用”，按系统提示到设置里允许该来源

## 常见问题（Troubleshooting）

### 1) 下载很慢 / 连接被重置

- Gradle 分发包与依赖下载可能会受网络影响
- 如果遇到 `Connection reset`，优先换网络或配置代理

### 2) 模拟器镜像下载很慢

- 选更小的系统镜像（例如 API 34，尽量不选 Google Play 版本）
- 或优先用真机测试（速度通常更快）

