#!/usr/bin/env python3
"""把 TitleDB 的三套语言数据合并成 App 内置的游戏名表。

产物：app/src/main/assets/game-names.json.gz

数据结构（数组，紧凑 JSON，每项只保留有值的语言）：
    [{"id": "010015100B514000",
      "zh": "超級瑪利歐兄弟 驚奇",   # 港区官方繁中
      "ja": "スーパーマリオブラザーズ ワンダー",
      "en": "Super Mario Bros.™ Wonder"}, ...]

为什么是这三套、以及为什么不在这个脚本里做繁转简：
- 任天堂的中文名分「港台繁体」和「国行简体」两套，国行 eShop 只有 109 个游戏，
  没有覆盖全量的简体数据源；繁简转换会把官方译名弄错（瑪利歐 → 玛利欧），
  所以这里原样保留港区繁体，由 App 端按用户设置展示，不擅自改写。

数据来源：https://github.com/blawar/titledb （每天从 eShop 同步）
刷新方式：删掉 build/game-db/ 下的缓存后重跑本脚本。
"""

from __future__ import annotations

import gzip
import json
import os
import sys
import time
import urllib.request

# 项目根目录：本脚本位于 <root>/tools/
ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
CACHE_DIR = os.path.join(ROOT, "build", "game-db")
OUT_DIR = os.path.join(ROOT, "app", "src", "main", "assets")
# 后缀刻意不用 .gz：AGP 会把 .gz 资源自动解压成明文再打包，
# App 端再拿 GZIPInputStream 去读就会直接崩。换个普通后缀，压缩格式原样进 APK。
OUT_FILE = os.path.join(OUT_DIR, "game-names.dat")

# 每个区域一份，语言跟着区域走（en / zh / ja）
SOURCES = {
    "en": "https://raw.githubusercontent.com/blawar/titledb/master/US.en.json",
    "zh": "https://raw.githubusercontent.com/blawar/titledb/master/HK.zh.json",
    "ja": "https://raw.githubusercontent.com/blawar/titledb/master/JP.ja.json",
}


def fetch(lang: str, url: str) -> dict:
    """下载并缓存，返回解析后的 JSON（键是 nsuId）。"""
    os.makedirs(CACHE_DIR, exist_ok=True)
    path = os.path.join(CACHE_DIR, f"{lang}.json")
    if not (os.path.exists(path) and os.path.getsize(path) > 1024):
        started = time.time()
        req = urllib.request.Request(url, headers={"User-Agent": "nshelf-build"})
        with urllib.request.urlopen(req, timeout=600) as resp, open(path, "wb") as fh:
            while True:
                chunk = resp.read(1 << 20)
                if not chunk:
                    break
                fh.write(chunk)
        print(f"  下载 {lang}: {os.path.getsize(path) / 1024 / 1024:.1f} MB"
              f" ({time.time() - started:.1f}s)")
    return json.load(open(path, encoding="utf-8"))


def index_by_title_id(db: dict) -> dict[str, str]:
    """把「nsuId -> 条目」翻成「title id -> 名字」。

    同一个 title id 可能出现多条（本体 / Switch 2 Edition / 捆绑包），
    这里取名字最短的那条 —— 通常就是基础版本，最干净。
    """
    out: dict[str, str] = {}
    for entry in db.values():
        title_id = (entry.get("id") or "").strip().upper()
        name = (entry.get("name") or "").strip()
        if not title_id or not name:
            continue
        current = out.get(title_id)
        if current is None or len(name) < len(current):
            out[title_id] = name
    return out


def main() -> int:
    names: dict[str, dict[str, str]] = {}
    for lang, url in SOURCES.items():
        print(f"[{lang}] {url}")
        db = fetch(lang, url)
        indexed = index_by_title_id(db)
        print(f"  条目 {len(db)}，title id {len(indexed)}")
        for title_id, name in indexed.items():
            names.setdefault(title_id, {})[lang] = name

    # 只保留游戏本体：title id 末三位 000 表示 Application 类型。
    # 更新（800）和 DLC（1000）不会出现在截图文件名里，留着只是白占体积。
    rows = []
    for title_id in sorted(names):
        if not title_id.endswith("000"):
            continue
        langs = names[title_id]
        row = {"id": title_id}
        for lang in ("zh", "ja", "en"):
            if langs.get(lang):
                row[lang] = langs[lang]
        rows.append(row)

    os.makedirs(OUT_DIR, exist_ok=True)
    raw = json.dumps(rows, ensure_ascii=False, separators=(",", ":")).encode("utf-8")
    packed = gzip.compress(raw, 9)
    with open(OUT_FILE, "wb") as fh:
        fh.write(packed)

    print()
    print(f"条目 {len(rows)}")
    print(f"  繁中 {sum(1 for r in rows if 'zh' in r)}")
    print(f"  日文 {sum(1 for r in rows if 'ja' in r)}")
    print(f"  英文 {sum(1 for r in rows if 'en' in r)}")
    print(f"JSON {len(raw) / 1024 / 1024:.2f} MB -> gzip {len(packed) / 1024:.0f} KB")
    print(f"写出 {OUT_FILE}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
