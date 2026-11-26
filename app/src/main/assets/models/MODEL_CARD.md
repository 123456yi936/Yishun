# MobileFaceNet 模型卡

## 用途

`mobilefacenet_int8.tflite` 用于把人脸对齐图像编码为 192 维 L2 归一化特征，供停铃判定使用。

## 输入输出契约

| 项 | 值 |
|----|----|
| 输入 | `1 × 112 × 112 × 3`，RGB，`(pixel / 127.5) - 1.0`；int8 量化时套用张量 `scale/zero_point` |
| 输出 | `1 × 192` float（或可反量化的 int8），要求 L2 已归一化 |
| 线程 | 2 |

维度不符时 `SimilarityScorer.cosine` 抛 `ModelContractViolation`，上层返回 `ModelUnavailable`，不会放行。

## 放置位置

```
app/src/main/assets/models/mobilefacenet_int8.tflite
```

## 获取与合规

本仓库不附带模型二进制。请使用具备明确许可证（允许商用分发）的 MobileFaceNet 量化版本，
并将以下信息补全：

- 来源 URL：
- 许可证：
- SHA-256：
- 量化方式（训练后量化 / 全整数量化）：
- 标定集与 `COS_STAR` 标定结论：

## 缺失时的行为

`ModelSelfCheck.hasBundledModel` 返回 false，运行时回退到 `GeometricEmbedder`（几何纹理特征，演示模式）：

- 仍然执行 质量门控 → 活体 → 相似度 → **80% 阈值** 的完整链路，不跳过验证；
- 界面在「关于」页标注「演示模式，准确度有限」；
- 正式发布前务必补入模型并复测通过率 / 误识率。