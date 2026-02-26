# hahapp
## 闪球（Shanqiu）— 从 0 到 1 的 Android 极简小游戏

这是一个从零搭出来、可直接运行的 Android 小游戏 MVP：**拖动蓝色小球，躲开下落的红球，活得越久分越高**。

### 为什么它“简单但有商业价值”

- **超低上手成本**：单手拖动即可玩，适合碎片时间。
- **强对比与挑战性**：速度随时间递增，天然促发“再来一局”。
- **容易商业化**：
  - 激励视频：复活一次 / 翻倍结算
  - 皮肤：球体皮肤、拖尾、背景主题
  - 排行榜（后续）：好友/地区榜提升留存

### 这个仓库包含什么

- `android/`：Android 工程（Kotlin + Jetpack Compose）
  - **单屏游戏**：Canvas 绘制 + `withFrameNanos` 游戏循环
  - **计分**：按生存秒数计分
  - **最高分**：本地保存（SharedPreferences）
  - **UI**：开始 / 暂停 / 结束弹层

### 如何运行（Android Studio）

1. 用 Android Studio 打开 `android/`
2. 等待 Gradle Sync（会自动下载依赖）
3. 运行 `app`

> 说明：为了避免在仓库里提交二进制文件，本项目可能不包含 `gradle-wrapper.jar`。  
> 直接用 Android Studio 打开工程即可正常 Sync/Build。

