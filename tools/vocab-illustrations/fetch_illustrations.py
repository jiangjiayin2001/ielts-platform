#!/usr/bin/env python
"""为词库单词生成插图（Twemoji SVG），并产出回填 SQL。

设计取舍
--------
雅思词库 5057 词里大量是抽象词（allocate / inevitable / subsidy），给它们配图
只能靠生成式模型硬编，十张里八张会误导学员。所以这一版只做「具体名词」试点：
用 Twemoji（CC-BY 4.0）里含义明确的那一张图，一图一词、可人工复核、可重复生成。

用法
----
    python tools/vocab-illustrations/fetch_illustrations.py \
        --words _local/vocab-words.tsv \
        --out apps/web/public/illustrations \
        --sql _local/apply-illustrations.sql

`--words` 是 `mvn` 导出以外的词表（每行 `word\t...`），用于过滤掉词库里没有的词；
省略则不过滤，全部下载。

产物：`<out>/<word>.svg` + 一段 `UPDATE vocab_words SET illustration_url=... WHERE word=...`。
"""

from __future__ import annotations

import argparse
import json
import sys
import time
import urllib.error
import urllib.request
from pathlib import Path

TWEMOJI_BASE = "https://cdn.jsdelivr.net/gh/jdecked/twemoji@15.1.0/assets/svg"
ROOT = Path(__file__).resolve().parents[2]
DEFAULT_MAP = Path(__file__).with_name("emoji_map.json")


def codepoint_names(emoji: str) -> list[str]:
    """Twemoji 文件名候选：单码位去掉 VS16，ZWJ 组合保留 VS16（两种都试）。"""
    bare = "-".join(f"{ord(ch):x}" for ch in emoji if ord(ch) != 0xFE0F)
    full = "-".join(f"{ord(ch):x}" for ch in emoji)
    return [bare] if bare == full else [bare, full]


def load_words(path: Path | None) -> set[str] | None:
    if path is None:
        return None
    words = set()
    for line in path.read_text(encoding="utf-8").splitlines():
        if not line.strip():
            continue
        words.add(line.split("\t")[0].strip().lower())
    return words


def download(names: list[str], dest: Path) -> bool:
    if dest.exists() and dest.stat().st_size > 0:
        return True
    for name in names:
        url = f"{TWEMOJI_BASE}/{name}.svg"
        body = b""
        for attempt in range(1, 4):  # CDN 偶发读超时，重试三次再放弃
            try:
                with urllib.request.urlopen(url, timeout=30) as resp:
                    body = resp.read()
                break
            except urllib.error.HTTPError as exc:  # 404 = 这个 emoji 没有对应文件
                print(f"  ! {name}: HTTP {exc.code}", file=sys.stderr)
                body = b""
                break
            except (urllib.error.URLError, TimeoutError, OSError) as exc:
                print(f"  ~ {name}: 第 {attempt} 次失败（{exc}）", file=sys.stderr)
                if attempt == 3:
                    body = b""
                else:
                    time.sleep(2 * attempt)
        if not body:
            continue
        if not body.lstrip().startswith(b"<svg"):
            print(f"  ! {name}: 不是 SVG", file=sys.stderr)
            continue
        dest.write_bytes(body)
        return True
    return False


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--map", type=Path, default=DEFAULT_MAP)
    parser.add_argument("--words", type=Path, default=None)
    parser.add_argument("--out", type=Path, default=ROOT / "apps/web/public/illustrations")
    parser.add_argument("--sql", type=Path, default=ROOT / "_local/apply-illustrations.sql")
    parser.add_argument(
        "--replace",
        action="store_true",
        help="SQL 写成无条件覆盖（用于把已回填的旧路径换成新路径）；默认只填空值",
    )
    args = parser.parse_args()

    mapping: dict[str, str] = json.loads(args.map.read_text(encoding="utf-8"))
    known = load_words(args.words)
    args.out.mkdir(parents=True, exist_ok=True)

    mapped = [(w, e) for w, e in sorted(mapping.items()) if known is None or w in known]
    skipped = sorted(set(mapping) - {w for w, _ in mapped})
    print(f"词库命中 {len(mapped)} / 映射表 {len(mapping)}；词库里没有的 {len(skipped)} 个：{', '.join(skipped) or '无'}")

    ok: list[tuple[str, str]] = []
    failed: list[str] = []
    for word, emoji in mapped:
        # 文件按图形（码位）命名，不按单词命名：多个词共用同一张图时磁盘上只有一个文件，
        # 免得治理自检把「含义相近的词共用图标」误报成重复文件。
        stubs = codepoint_names(emoji)
        if download(stubs, args.out / f"{stubs[0]}.svg"):
            ok.append((word, stubs[0]))
        else:
            failed.append(word)

    lines = [
        "-- 由 tools/vocab-illustrations/fetch_illustrations.py 生成；"
        + ("无条件对齐到映射表。" if args.replace else "只填空值，不覆盖人工修改。"),
        "USE ielts_platform;",
    ]
    for word, stub in ok:
        url = f"/illustrations/{stub}.svg"
        if args.replace:
            lines.append(
                "UPDATE vocab_words SET illustration_url = '%s' WHERE word = '%s';" % (url, word)
            )
        else:
            lines.append(
                "UPDATE vocab_words SET illustration_url = '%s' "
                "WHERE word = '%s' AND illustration_url IS NULL;" % (url, word)
            )
    args.sql.parent.mkdir(parents=True, exist_ok=True)
    args.sql.write_text("\n".join(lines) + "\n", encoding="utf-8")

    print(f"成功 {len(ok)} 个词 → {len(set(s for _, s in ok))} 个 SVG 文件，目录 {args.out}")
    print(f"失败 {len(failed)} 个：{', '.join(failed) or '无'}")
    print(f"SQL 已写 → {args.sql}")
    return 0 if not failed else 1


if __name__ == "__main__":
    raise SystemExit(main())
