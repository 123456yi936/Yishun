# 评审与交付

## 一、五项硬约束自检

| 项 | 证据 | 状态 |
|----|------|------|
| 阈值 80% 为编译期常量且无运行时覆盖 | `domain/.../policy/VerificationPolicy.kt` `const val STOP_SIMILARITY_THRESHOLD_PERCENT = 80`；`SimilarityScorer.isPass` 双条件；`RingingSessionMachine.canVerify` | 通过 |
| 未满 300000 ms 时 UI 与通知均无终止入口 | `RingingVerifyScreen` 仅在 `unlocked` 时渲染 `LowEmphasisAction`；`RingingNotificationGateway.build(unlocked=false)` 不调用 `addAction`；`VerificationRecordRepositoryImpl.append` 拒绝 <300000 的 FORCED_CLOSE；数据库 CHECK 兜底 | 通过 |
| 模板单行且无第二份入口 | `face_template` `CHECK(id = 1)` + `UNIQUE(singleton)`；`FaceTemplateRepository` 仅 `save/clear/current` | 通过 |
| 无网络权限与上传代码 | `app/src/main/AndroidManifest.xml` 未声明 INTERNET/ACCESS_NETWORK_STATE；`ci.yml` 有 grep 门禁 | 通过 |
| 记录无 update 路径 | `VerificationRecordRepository` 仅 `append/delete/purgeOlderThan/observeRecent/count` | 通过 |

## 二、设计偏差记录

| 设计项 | 实际实现 | 原因 |
|--------|---------|------|
| Room + KSP | 手写 `SQLiteOpenHelper` + 显式 SQL | 规避 KSP 与 Kotlin 2.0 的注解处理风险，保证无本地 SDK 时的云端构建成功率 |
| Hilt | `AppContainer` 手工装配 + `PlatformGraph` | 少一个注解处理器依赖，服务/广播跨模块取值更直接 |
| Tink | Android Keystore + AES/GCM 手写封装 | 减少依赖；密钥仍不可导出 |
| ViewModel 层 | Compose 状态 + 协程 | 控制代码体量；状态随组合重建 |
| 深度模型强制 | 模型缺失时回退几何纹理 + 界面标注演示模式 | 缺少模型二进制时仍可交付可运行 APK；验证流程不跳过 |
| Room 破坏性迁移禁令 | `FaceAlarmDatabase.onUpgrade` 直接抛异常 | 未配置迁移即失败，避免静默丢数据 |

## 三、验证状态

已在当前环境完成：

- `node --check` 通过：`scripts/ci/package-apk.mjs`、`write-latest-json.mjs`、`verify-artifact.mjs`。
- `latest.json` JSON 解析通过。
- PowerShell 语法解析通过：`scripts/dev/check-env.ps1`、`bootstrap-toolchain.ps1`。
- `check-env.ps1` 可正确报告本机缺失 JDK/SDK/Gradle 并给出路径 B 指引。

未能完成（环境限制）：

- Android 编译 / 单测 / lint：本机无 JDK、Android SDK、Gradle，需在 GitHub Actions 首次运行后确认。
- 真机响铃、活体、性能与漏响统计：需 Android 10 / 14 设备。
- APK 实际出包与下载链接：需先推送仓库并配置签名 secrets。

## 四、交付物

| 交付物 | 路径 |
|--------|------|
| 源码工程（四模块） | `app/`、`domain/`、`data/`、`platform/` |
| 云端出包 | `.github/workflows/build-apk.yml`、`ci.yml`、`pages.yml` |
| CI 脚本 | `scripts/ci/*.mjs`、`scripts/dev/*.ps1` |
| 下载落地页 | `src/index.html`、`src/styles.css`、`src/script.js`、`src/latest.json` |
| 文档 | `README.md`、`docs/INSTALL.md`、`docs/PRIVACY.md`、`docs/RELEASE.md`、`CHANGELOG.md` |
| 需求/设计/任务 | `.codeartsdoer/specs/face_alarm/{spec,design,tasks}.md` |

## 五、遗留风险

| 风险 | 缓解 |
|------|------|
| 深度模型未随仓提供 | 落地页与关于页标注演示模式；正式发布前放入模型并记录 SHA-256 |
| 首次 CI 未运行 | 推送后先手动 `workflow_dispatch` 验证 debug 出包，再打 tag |
| 3D 面具攻击 | 已在 CHANGELOG 与隐私页声明不抵御 |
| 精确闹钟权限被拒 | `PermissionGateway` 引导 + 降级 `setExactAndAllowWhileIdle` 并写事件 |
| 低端机 1.5s 比对预算 | 采集与比对分离；比对阶段 `withTimeout(1500)` |
```