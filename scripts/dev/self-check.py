#!/usr/bin/env python3
"""静态自检：括号平衡、硬约束与工程完整性。不替代 Gradle 编译。"""
from __future__ import annotations

import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
FAIL = []


def check_braces() -> None:
    for path in ROOT.rglob("*.kt"):
        if "build" in path.parts:
            continue
        text = path.read_text(encoding="utf-8")
        stripped = re.sub(r'"""(?:.|\n)*?"""', '""', text)
        stripped = re.sub(r'"(?:\\.|[^"\\])*"', '""', stripped)
        stripped = re.sub(r"//.*", "", stripped)
        stripped = re.sub(r"/\*[\s\S]*?\*/", "", stripped)
        for open_ch, close_ch in (("{", "}"), ("(", ")"), ("[", "]")):
            if stripped.count(open_ch) != stripped.count(close_ch):
                FAIL.append(
                    f"{path.relative_to(ROOT)}: {open_ch}{close_ch} 不平衡 "
                    f"({stripped.count(open_ch)} vs {stripped.count(close_ch)})"
                )


def check_manifest() -> None:
    manifests = list(ROOT.rglob("AndroidManifest.xml"))
    for manifest in manifests:
        text = manifest.read_text(encoding="utf-8")
        text = re.sub(r"<!--[\s\S]*?-->", "", text)
        if "android.permission.INTERNET" in text or "ACCESS_NETWORK_STATE" in text:
            FAIL.append(f"{manifest.relative_to(ROOT)}: 声明了网络权限")
    if len(manifests) < 3:
        FAIL.append("AndroidManifest.xml 数量不足 3 个")


def check_constants() -> None:
    policy = ROOT / "domain/src/main/kotlin/com/facealarm/domain/policy/VerificationPolicy.kt"
    text = policy.read_text(encoding="utf-8")
    if "STOP_SIMILARITY_THRESHOLD_PERCENT: Int = 80" not in text:
        FAIL.append("VerificationPolicy 缺少 80% 阈值 const")
    if "FORCE_CLOSE_AFTER_MS: Long = 300_000L" not in text:
        FAIL.append("VerificationPolicy 缺少 300000ms 门槛 const")
    if re.search(r"\bvar\s+STOP_SIMILARITY", text):
        FAIL.append("阈值存在可变定义")


def check_no_update_record_repo() -> None:
    impl = ROOT / "data/src/main/kotlin/com/facealarm/data/repository/VerificationRecordRepositoryImpl.kt"
    text = impl.read_text(encoding="utf-8")
    if re.search(r"fun\s+update", text):
        FAIL.append("验证记录仓储出现 update 路径")


def check_required_files() -> None:
    required = [
        "settings.gradle.kts",
        "build.gradle.kts",
        "gradle/libs.versions.toml",
        "app/build.gradle.kts",
        "domain/build.gradle.kts",
        "data/build.gradle.kts",
        "platform/build.gradle.kts",
        ".github/workflows/build-apk.yml",
        ".github/workflows/ci.yml",
        ".github/workflows/pages.yml",
        "src/index.html",
        "src/latest.json",
        "docs/INSTALL.md",
        "app/src/main/assets/models/MODEL_CARD.md",
    ]
    for rel in required:
        if not (ROOT / rel).exists():
            FAIL.append(f"缺少文件 {rel}")


def main() -> int:
    check_braces()
    check_manifest()
    check_constants()
    check_no_update_record_repo()
    check_required_files()
    kt = len(list(ROOT.rglob("*.kt")))
    if FAIL:
        print("静态自检失败：")
        for item in FAIL:
            print(" -", item)
        return 1
    print(f"静态自检通过：{kt} 个 Kotlin 文件括号平衡，硬约束与必需文件齐全")
    return 0


if __name__ == "__main__":
    sys.exit(main())