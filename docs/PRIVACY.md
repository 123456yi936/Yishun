# 隐私说明

## 数据范围

| 数据 | 存储位置 | 留存 |
|------|---------|------|
| 人脸模板特征（192 维） | 应用私有目录 `files/templates/*.bin`，AES-256-GCM 加密 | 直到用户重置或覆盖 |
| 模板加密密钥 | Android Keystore（不可导出） | 随应用卸载清除 |
| 闹钟配置 | 应用私有 SQLite | 直到删除 |
| 验证记录 | 应用私有 SQLite | 90 天，可逐条删除 |

## 不收集、不上传

- `AndroidManifest.xml` **不声明** `android.permission.INTERNET` 与 `ACCESS_NETWORK_STATE`。
- 无任何网络请求代码；人脸特征与图像不离开设备。
- 验证画面在内存中处理：`CameraController` 将 `ImageProxy` 转 Bitmap 后立即 `close()`，
  仅保留最近 24 帧于内存，比对结束即清空，任何路径不写磁盘。

## 活体与翻拍

- ML Kit 眼开合概率 + 头部偏转挑战；
- 多帧视差（照片静止时视差≈0，判定失败）；
- 高光占比与摩尔纹高频能量否决屏幕翻拍。

## 记录不可篡改

- `VerificationRecordRepository` 只暴露 `append` / `delete` / `purgeOlderThan`，无 update 路径。
- 数据库 `CHECK (conclusion <> 'FORCED_CLOSE' OR ring_elapsed_ms >= 300000)` 在存储层兜底。
- 强制关闭记录含累计响铃时长与实际停铃时刻。

## 备份

- `android:allowBackup="false"`，`fullBackupContent="false"`，人脸模板不会进入云备份或设备迁移。