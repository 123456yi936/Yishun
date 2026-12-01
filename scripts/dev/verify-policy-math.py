#!/usr/bin/env python3
"""复刻领域层数学逻辑，校验单元测试期望与实现一致（v1.1：阈值解耦 + 投票）。"""
from __future__ import annotations

COS_STAR = 0.42
SLOPE_BELOW = 200.0
SLOPE_ABOVE = 120.0
REFERENCE = 80.0


def score_percent(cosine: float) -> float:
    c = max(-1.0, min(1.0, cosine))
    if c <= COS_STAR:
        raw = REFERENCE - (COS_STAR - c) * SLOPE_BELOW
    else:
        raw = REFERENCE + (c - COS_STAR) * SLOPE_ABOVE
    return max(0.0, min(100.0, raw))


def is_pass(percent: float, threshold: int) -> bool:
    return percent >= threshold


def select(cosines, threshold, top_k=5, min_ratio=0.6):
    if not cosines:
        return None, False, 0.0
    k = max(1, min(top_k, len(cosines)))
    top = sorted(cosines, reverse=True)[:k]
    merged = score_percent(sum(top) / len(top))
    votes = sum(1 for c in cosines if score_percent(c) >= threshold)
    ratio = votes / len(cosines)
    return merged, (is_pass(merged, threshold) and ratio >= min_ratio), ratio


failures: list[str] = []


def check(name, actual, expected, tol=1e-6):
    if isinstance(expected, bool):
        ok = actual is expected
    elif isinstance(expected, (int, float)):
        ok = abs(actual - expected) <= tol
    else:
        ok = actual == expected
    print(f"{'OK  ' if ok else 'FAIL'} {name}: actual={actual} expected={expected}")
    if not ok:
        failures.append(name)


check("score at COS_STAR", score_percent(COS_STAR), 80.0)
check("score below star", score_percent(COS_STAR - 0.05), 70.0)
check("score above star", score_percent(COS_STAR + 0.05), 86.0)
check("score perfect", score_percent(1.0), 100.0)
check("score clamp range", 0.0 <= score_percent(-3.0) <= 100.0, True)
check("threshold pass 80/80", is_pass(80.0, 80), True)
check("threshold fail 79.9/80", is_pass(79.9, 80), False)
check("threshold pass 70/70", is_pass(70.0, 70), True)
check("threshold fail 85/90", is_pass(85.0, 90), False)

merged, passed, ratio = select([0.9, 0.88, 0.85, 0.8, 0.78], 80)
check("vote high passes", passed, True)
check("vote ratio all", ratio, 1.0)
merged2, passed2, _ = select([0.1, 0.12, 0.2, 0.15], 80)
check("vote low fails", passed2, False)
empty = select([], 80)
check("vote empty merged None", empty[0] is None, True)
check("vote empty fails", empty[1], False)

print()
if failures:
    print("FAILURES:", ", ".join(failures))
    raise SystemExit(1)
print("all policy math checks passed")