# Folio

极简、现代化的第三方微博 Android 客户端（包名：`com.folio.android`）。

- **当前版本**：`0.6.3-M5`（`versionCode = 15`）
- **平台兼容**：Android 16 (API 36) 合规（`minSdk = 28`、`targetSdk = 36`、`compileSdk = 36`），支持 16 KB 页面对齐、Edge-to-Edge、预测性返回（Predictive Back）以及平板/大屏双栏自适应布局。

## 模块结构

- `app/` — 主应用壳与入口（`:app`）
- `core/` — 基础核心模块：
  - `:core:ui`
  - `:core:network`
  - `:core:database`
- `feature/` — 业务功能模块：
  - `:feature:auth`
  - `:feature:timeline`
  - `:feature:media`
  - `:feature:composer`
  - `:feature:discovery`
  - `:feature:settings`

## 构建与测试

构建前请确保本机已配置 **JDK 17+** 与 **Android SDK 36**（`compileSdk = 36`），然后在仓库根目录执行：

- **Windows**:
  ```powershell
  .\gradlew.bat testDebugUnitTest :app:assembleDebug
  ```
- **macOS / Linux**:
  ```bash
  ./gradlew testDebugUnitTest :app:assembleDebug
  ```

## 说明

本项目为独立第三方开源客户端，与新浪微博官方无任何隶属或合作关系。
