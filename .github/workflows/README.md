# GitHub Actions 出包说明

本仓库采用「路径 B：云端构建」，本机不需要 JDK / Android SDK。

## 工作流

| 文件 | 触发 | 作用 |
|------|------|------|
| `ci.yml` | PR、push main | 单测 + Lint + assembleDebug + 硬约束检查 |
| `build-apk.yml` | push `v*` tag、push main、手动 | 单测 + 出包 + 上传制品 + Release 资产 + 下载地址 |
| `pages.yml` | build-apk 成功后自动 / 手动 | 生成 `latest.json` 并部署 `src/` 到 GitHub Pages |

## 必需的 Secrets（Release 签名）

| Secret | 说明 |
|--------|------|
| `ANDROID_KEYSTORE_BASE64` | keystore 文件 base64（PowerShell：`[Convert]::ToBase64String([IO.File]::ReadAllBytes('release.jks'))`） |
| `ANDROID_KEYSTORE_PASSWORD` | keystore 口令 |
| `ANDROID_KEY_ALIAS` | key 别名 |
| `ANDROID_KEY_PASSWORD` | key 口令 |

未配置时：`build-apk.yml` 不失败，job summary 标记 `unsigned-fallback`，仅上传 debug APK。
**不会伪造已签名 release 产物。**

## 仓库设置

1. Settings → Actions → General：允许 Actions 运行。
2. Settings → Pages → Source 选择 **GitHub Actions**。
3. 若 Pages 需要，确认 `pages.yml` 的 workflow 权限为 `pages: write`、`id-token: write`（文件已声明）。

## 发布流程

```bash
git tag v1.0.0
git push origin v1.0.0
```

构建产物：

- `face-alarm-v1.0.0.apk`（版本化）
- `face-alarm.apk`（固定名，供 latest 链接）
- `face-alarm.apk.sha256`
- `apk-meta.json`（给落地页用）

## 固定下载地址

```
https://github.com/<owner>/<repo>/releases/latest/download/face-alarm.apk
```

## 失败排查

| 现象 | 处理 |
|------|------|
| `APK_NOT_FOUND` | 检查 `assembleDebug/assembleRelease` 步骤是否成功 |
| `APK_TOO_SMALL` | 构建被中断，重跑 workflow |
| `NO_ARTIFACT` | `build-apk.yml` 未成功，先修复构建再部署 pages |
| 模型缺失 | 当前实现会回退到演示模式特征，APK 仍可构建；正式版请放入 `app/src/main/assets/models/mobilefacenet_int8.tflite` |