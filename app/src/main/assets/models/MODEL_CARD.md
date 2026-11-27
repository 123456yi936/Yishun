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

CI 在构建前自动从公开仓库下载模型（本仓库不提交二进制）：

- 来源 URL：`https://raw.githubusercontent.com/MCarlomagno/FaceRecognitionAuth/master/assets/mobilefacenet.tflite`
- 文件规格：约 5.2 MB，float32，输入 `1×112×112×3`，输出 192 维
- 许可证：以上游仓库 LICENSE 为准，商用分发前请自行确认
- SHA-256：由 `build-apk.yml` 的 `Fetch face model` 步骤输出到构建日志与 `steps.model.outputs.sha256`
- 预处理：`(pixel / 127.5) - 1.0`，RGB 通道

如需替换模型，放入同规格（112×112 输入、≥64 维输出）的 tflite 即可；
`TfliteEmbedder` 会动态读取输入尺寸与输出维度，不依赖固定 192。

## 缺失时的行为

`ModelSelfCheck.hasBundledModel` 返回 false，运行时回退到 `GeometricEmbedder`（几何纹理特征，演示模式）：

- 仍然执行 质量门控 → 活体 → 相似度 → **80% 阈值** 的完整链路，不跳过验证；
- 界面在「关于」页标注「演示模式，准确度有限」；
- 正式发布前务必补入模型并复测通过率 / 误识率。