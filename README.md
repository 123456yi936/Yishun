# 人脸闹钟（Face Alarm）

安卓端「人脸验证停铃」闹钟。创建闹钟时录入本人人脸；闹铃响起后需再次现场验证，**相似度 ≥80% 才停铃**，
响铃累计满 **5 分钟** 后才可选择「放弃本次唤醒」。

## 硬约束（不可在运行时调整）

| 约束 | 位置 |
|------|------|
| 停铃相似度阈值 80% | `domain/.../policy/VerificationPolicy.kt`（`const val`） |
| 强制关闭门槛 300000 ms | 同上；UI / 通知 / 数据库 CHECK 三层校验 |
| 单人脸单模板 | `face_template` 表 `CHECK(id = 1)` + `UNIQUE(singleton)` |
| 人脸不出本机 | 无 `INTERNET` 权限；模板 AES-GCM 加密，密钥在 Android Keystore |
| 记录 90 天不可篡改 | 仓储无 update 方法；`RetentionWorker` 每日清理 |

## 模块结构

```
:domain   纯 Kotlin JVM —— 阈值、状态机、计时、相似度、活体、质量门控、用例（无 Android 依赖）
:data     Android Library —— SQLiteOpenHelper、加密模板存储、仓储、事件日志、留存任务
:platform Android Library —— AlarmManager 调度、前台服务、通知、音频、CameraX、ML Kit、TFLite
:app      Android Application —— Compose 页面、主题、导航、依赖装配
```

依赖单向：`app → platform/data → domain`。

## 构建方式（路径 B：云端出包）

本机不要求 JDK / Android SDK：

1. 配置 4 个签名 secrets（见 [`.github/workflows/README.md`](.github/workflows/README.md)）。
2. `Settings → Pages → Source` 选择 **GitHub Actions**。
3. 发布：

```bash
git tag v1.0.0
git push origin v1.0.0
```

产出：Release 资产 `face-alarm-v1.0.0.apk`、`face-alarm.apk`、`face-alarm.apk.sha256`，
固定下载地址 `https://github.com/<owner>/<repo>/releases/latest/download/face-alarm.apk`。

本地可选（需 JDK 17 + Android SDK 35 + Gradle 8.9）：

```bash
gradle :domain:test :data:testDebugUnitTest :app:assembleDebug
```

无签名配置时 `assembleRelease` 产出 unsigned APK，CI 会退回 debug 并在 summary 标记 `unsigned-fallback`。

## 人脸引擎

- 主路径：bundled ML Kit 人脸检测 + `app/src/main/assets/models/mobilefacenet_int8.tflite` 深度特征。
- **回退路径**：未打包模型时使用几何纹理特征（演示模式），仍走完整的质量门控 → 活体 → 相似度 → 80% 判定，
  不会跳过验证；准确度有限，正式发布建议放入模型。
- 活体：ML Kit 眼开合概率 + 头部偏转 + 多帧视差 + 高光/摩尔纹否决。

## 文档

- [安装与下载](docs/INSTALL.md)
- [隐私说明](docs/PRIVACY.md)
- [发布与签名](docs/RELEASE.md)
- [评审与交付](docs/DELIVERY.md)
- [更新日志](CHANGELOG.md)

## 已知限制

- 不抵御 3D 面具与深度伪造。
- 未打包深度模型时准确度有限（界面会标注演示模式）。
- 需授予精确闹钟与全屏通知权限，否则响铃可靠性下降。
- 真机性能与活体验收需 Android 10 与 Android 14 设备各一台（CI 无法完成）。