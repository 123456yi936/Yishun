#!/usr/bin/env python3
"""复刻领域层数学逻辑，校验新增单元测试的期望值是否与实现一致。"""
from __future__ import annotations

COS_STAR = 0.42
SLOPE_BELOW = 35.0
SLOPE_ABOVE = 120.0
STOP = 80.0


def score_percent(cosine: float) -> float:
    c = max(-1.0, min(1.0, cosine))
    if c <= COS_STAR:
        raw = STOP - (COS_STAR - c) * SLOPE_BELOW
    else:
        raw = STOP + (c - COS_STAR) * SLOPE_ABOVE
    return max(0.0, min(100.0, raw))


def is_pass(cosine: float) -> bool:
    return score_percent(cosine) >= STOP and cosine >= COS_STAR


class Tracker:
    def __init__(self):
        self.acc = 0
        self.seg = None

    def start(self, now):
        if self.seg is None:
            self.seg = now

    def resume(self, now):
        if self.seg is None:
            self.seg = now

    def pause(self, now):
        if self.seg is None:
            return self.acc
        self.acc += max(0, now - self.seg)
        self.seg = None
        return self.acc

    def elapsed(self, now):
        return self.acc + (0 if self.seg is None else max(0, now - self.seg))

    def restore(self, persisted, now):
        self.acc = max(self.acc, max(0, persisted))
        self.seg = now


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
check("score below star", score_percent(COS_STAR - 0.05), 78.25)
check("score above star", score_percent(COS_STAR + 0.05), 86.0)
check("score perfect", score_percent(1.0), 100.0)
check("score clamp low in range", 0.0 <= score_percent(-3.0) <= 100.0, True)
check("score clamp low under 80", score_percent(-3.0) < 80.0, True)
check("pass just below", is_pass(COS_STAR - 0.001), False)
check("pass at star", is_pass(COS_STAR), True)
check("pass above star", is_pass(COS_STAR + 0.3), True)

t = Tracker()
t.start(0)
check("elapsed 10s", t.elapsed(10_000), 10_000)
check("pause returns 10s", t.pause(10_000), 10_000)
check("paused stays 10s", t.elapsed(20_000), 10_000)
t.resume(20_000)
check("resume at 25s", t.elapsed(25_000), 15_000)

t2 = Tracker()
t2.start(0)
t2.pause(60_000)
t2.resume(120_000)
t2.pause(180_000)
t2.resume(240_000)
check("multi interruption 180s", t2.elapsed(300_000), 180_000)
check("multi interruption unlocked", t2.elapsed(300_000) >= 300_000, False)

t2b = Tracker()
t2b.start(0)
t2b.pause(120_000)
t2b.resume(180_000)
t2b.pause(300_000)
t2b.resume(360_000)
check("interruptions reach 300s", t2b.elapsed(420_000), 300_000)
check("interruptions unlocked", t2b.elapsed(420_000) >= 300_000, True)

t3 = Tracker()
t3.start(0)
t3.pause(5_000)
t3.restore(100_000, 200_000)
check("restore no rollback", t3.elapsed(200_000), 100_000)
check("restore continues", t3.elapsed(210_000), 110_000)

t4 = Tracker()
t4.start(0)
t4.pause(42_000)
check("snapshot elapsed frozen", t4.elapsed(99_000), 42_000)

print()
if failures:
    print("FAILURES:", ", ".join(failures))
    raise SystemExit(1)
print("all policy math checks passed")