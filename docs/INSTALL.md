# 下载与安装

## 系统要求

- Android 10（API 29）及以上
- 前置摄像头
- 建议允许「忽略电池优化」以保证准点响铃

## 下载入口

| 入口 | 地址 |
|------|------|
| 固定最新版 | `https://github.com/<owner>/<repo>/releases/latest/download/face-alarm.apk` |
| 落地页 | `https://<owner>.github.io/<repo>/` |
| 版本化资产 | `https://github.com/<owner>/<repo>/releases/download/v1.0.0/face-alarm-v1.0.0.apk` |

> 发布前地址中的 `<owner>/<repo>` 需替换为实际仓库。落地页的 `latest.json` 由 CI 生成。

## 三步安装

1. **允许未知来源**：设置 → 应用 → 特殊权限 → 安装未知应用 → 选择浏览器/文件管理器 → 允许。
2. **安装并授权**：打开 APK 安装；首次启动按引导授予相机、通知、精确闹钟、全屏通知。
3. **录入人脸**：主界面「录入本人人脸」→ 正对镜头 → 采集完成 → 创建闹钟。

升级安装可直接覆盖，保留闹钟与人脸模板。

## 校验 SHA-256

Windows PowerShell：

```powershell
Get-FileHash .\face-alarm.apk -Algorithm SHA256
```

macOS / Linux：

```bash
shasum -a 256 face-alarm.apk
```

与 Release 页或落地页展示的 `SHA-256` 比对一致后再安装。

## 低于 Android 10

安装会被系统拒绝（`minSdk 29`），请升级系统或使用其他设备。