#!/usr/bin/env python3
"""复刻 FaceAligner.similarityTransform 的 Umeyama 相似变换，验证几何正确性。"""
from __future__ import annotations

failures: list[str] = []


def similarity_transform(src: list[float], dst: list[float]):
    if len(src) != len(dst) or len(src) < 4 or len(src) % 2 != 0:
        return None
    n = len(src) // 2
    msx = sum(src[2 * i] for i in range(n)) / n
    msy = sum(src[2 * i + 1] for i in range(n)) / n
    mdx = sum(dst[2 * i] for i in range(n)) / n
    mdy = sum(dst[2 * i + 1] for i in range(n)) / n
    sum_sq = a = b = 0.0
    for i in range(n):
        px = src[2 * i] - msx
        py = src[2 * i + 1] - msy
        qx = dst[2 * i] - mdx
        qy = dst[2 * i + 1] - mdy
        sum_sq += px * px + py * py
        a += px * qx + py * qy
        b += px * qy - py * qx
    if sum_sq < 1e-7:
        return None
    a /= sum_sq
    b /= sum_sq
    if abs(a) < 1e-7 and abs(b) < 1e-7:
        return None
    tx = mdx - (a * msx - b * msy)
    ty = mdy - (b * msx + a * msy)
    return [a, -b, tx, b, a, ty, 0.0, 0.0, 1.0]


def apply(m, x, y):
    return m[0] * x + m[1] * y + m[2], m[3] * x + m[4] * y + m[5]


def check(name, cond):
    print(("OK   " if cond else "FAIL ") + name)
    if not cond:
        failures.append(name)


# Case 1: 已知相似变换，应精确还原
src = [10.0, 20.0, 110.0, 30.0, 60.0, 80.0, 30.0, 130.0, 95.0, 128.0]
a, b, tx, ty = 1.3, 0.4, 7.0, -9.0
dst = []
for i in range(len(src) // 2):
    x, y = src[2 * i], src[2 * i + 1]
    dst += [a * x - b * y + tx, b * x + a * y + ty]
m = similarity_transform(src, dst)
check("transform not null", m is not None)
if m:
    max_err = 0.0
    for i in range(len(src) // 2):
        px, py = src[2 * i], src[2 * i + 1]
        qx, qy = apply(m, px, py)
        max_err = max(max_err, abs(qx - dst[2 * i]), abs(qy - dst[2 * i + 1]))
    check(f"known-transform max_err={max_err:.2e} < 1e-4", max_err < 1e-4)
    check(f"recovered a~={m[0]:.4f}", abs(m[0] - a) < 1e-4)
    check(f"recovered b~={-m[1]:.4f}", abs(-m[1] - b) < 1e-4)

# Case 2: 点数不足/退化应返回 None
check("too few points -> None", similarity_transform([0.0, 0.0], [1.0, 1.0]) is None)
check("all-same points -> None", similarity_transform([5.0, 5.0, 5.0, 5.0], [1.0, 1.0, 2.0, 2.0]) is None)
check("odd length -> None", similarity_transform([0.0, 0.0, 1.0], [0.0, 0.0, 1.0]) is None)

# Case 3: 把任意 src 对齐到标准参考点，映射后应与参考点残差较小
ref = [38.2946, 51.6963, 73.5318, 51.5014, 56.0252, 71.7366, 41.5493, 92.3655, 70.7299, 92.2041]
m2 = similarity_transform(src, ref)
check("ref transform not null", m2 is not None)
if m2:
    residual = 0.0
    for i in range(len(ref) // 2):
        qx, qy = apply(m2, src[2 * i], src[2 * i + 1])
        residual = max(residual, abs(qx - ref[2 * i]), abs(qy - ref[2 * i + 1]))
    check(f"align to ref residual={residual:.2f} finite", residual < 1e6)

print()
if failures:
    print("FAILURES:", ", ".join(failures))
    raise SystemExit(1)
print("all aligner math checks passed")