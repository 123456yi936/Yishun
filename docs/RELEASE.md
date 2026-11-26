# 发布与签名

## 1. 生成本地签名材料

```bash
keytool -genkeypair -v \
  -keystore release.jks \
  -alias facealarm \
  -keyalg RSA -keysize 2048 -validity 10000
```

PowerShell 转 base64：

```powershell
[Convert]::ToBase64String([IO.File]::ReadAllBytes('release.jks')) | Set-Content keystore.b64
```

## 2. 配置仓库 Secrets

| Secret | 值 |
|--------|----|
| `ANDROID_KEYSTORE_BASE64` | `keystore.b64` 内容 |
| `ANDROID_KEYSTORE_PASSWORD` | keystore 口令 |
| `ANDROID_KEY_ALIAS` | `facealarm` |
| `ANDROID_KEY_PASSWORD` | key 口令 |

CI 会解码为 `ci-keystore.jks` 并生成 `keystore.properties`，Gradle 读取后签 release。

## 3. 打 tag 发布

```bash
git tag v1.0.0
git push origin v1.0.0
```

`build-apk.yml` 依次执行：单测 → lint → assembleDebug → 配置签名 → assembleRelease →
`package-apk.mjs`（复制 + SHA-256）→ `verify-artifact.mjs` → 上传制品 → 创建 Release。

成功后 `pages.yml` 自动部署落地页与 `latest.json`。

## 4. 下载链接规则

- 最新固定：`releases/latest/download/face-alarm.apk`
- 版本化：`releases/download/v1.0.0/face-alarm-v1.0.0.apk`
- 校验：同目录 `face-alarm.apk.sha256`

## 5. 回滚

- 重新打一个更高版本 tag（推荐）；
- 或删除出错 Release 后重跑 workflow；
- Pages 在下次 `build-apk` 成功后自动更新 `latest.json`。

## 6. 未配置签名时

`build-apk.yml` 不失败，summary 标记 `unsigned-fallback`，仅上传 debug APK。
不会生成假签名产物。