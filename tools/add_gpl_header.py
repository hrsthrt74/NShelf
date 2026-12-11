#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
批量为项目中的 Kotlin 源码文件添加 GPL-3.0 版权头注释。

设计要点（喵的实现笔记）：
1. 幂等性：已经包含 GNU General Public License 字样的文件直接跳过，
   重复运行不会叠加注释，放心多跑几次。
2. 编码安全：以 UTF-8 读写；若文件带 BOM（utf-8-sig）则先剥离再补回，
   避免编译器把 BOM 当成非法字符。
3. 换行符安全：探测每个文件原始的换行风格（CRLF / LF），
   插入的注释沿用同样风格，防止整个文件的 diff 被无意义地刷屏。
4. 扫描范围：递归扫描工程根下的 .kt / .kts，自动跳过 build / .gradle /
   .idea / .git 等构建产物与工具目录。
5. 插入位置：文件最顶部（package 与 @file: 注解之前）。
   Kotlin 允许注释出现在文件任意位置，放在最前面是社区惯例。
"""

from pathlib import Path

# 工程根目录：本脚本位于 tools/ 下，其父目录即为工程根
ROOT = Path(__file__).resolve().parent.parent

# GPL-3.0 标准头注释模板（FSF 官方推荐措辞）
# 版权人取自 git user.name / user.email，年份取当前年份
HEADER_LINES = [
    "/*",
    " * NShelf - A personal shelf app for Android.",
    " * Copyright (C) 2026 hrsthrt74 <193000961@qq.com>",
    " *",
    " * This program is free software: you can redistribute it and/or modify",
    " * it under the terms of the GNU General Public License as published by",
    " * the Free Software Foundation, either version 3 of the License, or",
    " * (at your option) any later version.",
    " *",
    " * This program is distributed in the hope that it will be useful,",
    " * but WITHOUT ANY WARRANTY; without even the implied warranty of",
    " * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the",
    " * GNU General Public License for more details.",
    " *",
    " * You should have received a copy of the GNU General Public License",
    " * along with this program.  If not, see <https://www.gnu.org/licenses/>.",
    " */",
]

# 用于幂等判断的标志串
MARKER = "GNU General Public License"

# 扫描时需要跳过的目录名
SKIP_DIRS = {"build", ".gradle", ".idea", ".git"}


def build_header(newline: str) -> str:
    """按目标文件的换行符风格拼出完整注释块（末尾额外留一个空行）。"""
    return newline.join(HEADER_LINES) + newline + newline


def main() -> None:
    added = 0
    skipped = 0

    # 递归收集 .kt 与 .kts 两类 Kotlin 源码
    candidates = sorted(ROOT.rglob("*.kt")) + sorted(ROOT.rglob("*.kts"))

    for path in candidates:
        # 路径任一段命中构建/工具目录就跳过
        if any(part in SKIP_DIRS for part in path.parts):
            continue

        raw = path.read_bytes()

        # 探测并暂存 UTF-8 BOM，写回时原样补上
        has_bom = raw.startswith(b"\xef\xbb\xbf")
        if has_bom:
            raw = raw[3:]

        # 探测原始换行风格：只要出现过 CRLF 就统一用 CRLF
        newline = "\r\n" if b"\r\n" in raw else "\n"
        text = raw.decode("utf-8")

        # 幂等检查：文件开头若已有许可证声明就不再添加
        if MARKER in text[:1000]:
            skipped += 1
            continue

        out = (build_header(newline) + text).encode("utf-8")
        if has_bom:
            out = b"\xef\xbb\xbf" + out
        path.write_bytes(out)
        added += 1
        print(f"[added] {path.relative_to(ROOT).as_posix()}")

    print(f"\n完成：新增 {added} 个，跳过（已有注释）{skipped} 个。")


if __name__ == "__main__":
    main()
