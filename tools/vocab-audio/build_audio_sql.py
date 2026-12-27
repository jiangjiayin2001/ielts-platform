"""为已抓到的音频生成入库 SQL：把 vocab_words.audio_<accent>_url 指向 /audio/<accent>/<slug>.mp3。

替代早期的 build_sql.py（那份把音频目录写死在 tools/vocab-audio/audio/uk，而实际文件在
data/vocab-audio/<accent>/），并同时支持英音 / 美音两个口音。

用法：
    python tools/vocab-audio/build_audio_sql.py --accent us
"""

import argparse
import json
import re
from pathlib import Path

HERE = Path(__file__).resolve().parent
DATA = HERE.parent.parent / "data" / "vocab-audio"
COLUMNS = {"uk": "audio_uk_url", "us": "audio_us_url"}


def slug(word: str) -> str:
    return re.sub(r"[^a-z0-9]+", "_", word.strip().lower()).strip("_")


def esc(value: str) -> str:
    return value.replace("\\", "\\\\").replace("'", "''")


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--accent", choices=sorted(COLUMNS), required=True)
    parser.add_argument("--words", default=str(HERE / "work" / "words.txt"))
    parser.add_argument("--audio", default="")
    args = parser.parse_args()

    audio_dir = Path(args.audio) if args.audio else DATA / args.accent
    words = [w.strip() for w in Path(args.words).read_text(encoding="utf-8").splitlines() if w.strip()]
    by_slug: dict[str, list[str]] = {}
    for word in words:
        by_slug.setdefault(slug(word), []).append(word)
    collisions = {s: ws for s, ws in by_slug.items() if len(set(ws)) > 1}

    uniq: dict[str, str] = {}
    missing: list[str] = []
    for word in words:
        s = slug(word)
        if s in collisions:
            continue  # 撞名（ice-cream / ice cream），宁可留给在线发音兜底
        if (audio_dir / f"{s}.mp3").exists():
            uniq[word] = f"/audio/{args.accent}/{s}.mp3"
        else:
            missing.append(word)

    column = COLUMNS[args.accent]
    lines = [
        "SET NAMES utf8mb4;",
        "CREATE TEMPORARY TABLE tmp_vocab_audio (word VARCHAR(191) PRIMARY KEY, url VARCHAR(255) NOT NULL);",
    ]
    items = sorted(uniq.items())
    for i in range(0, len(items), 500):
        chunk = items[i : i + 500]
        values = ",".join(f"('{esc(w)}','{esc(u)}')" for w, u in chunk)
        lines.append(f"INSERT INTO tmp_vocab_audio (word, url) VALUES {values};")
    lines.append(
        f"UPDATE vocab_words w JOIN tmp_vocab_audio t ON t.word = w.word SET w.{column} = t.url WHERE w.{column} IS NULL;"
    )
    lines.append("SELECT ROW_COUNT() AS updated;")
    (HERE / "work" / f"apply_audio_{args.accent}.sql").write_text("\n".join(lines) + "\n", encoding="utf-8")

    report = {
        "accent": args.accent,
        "audio_dir": str(audio_dir),
        "words": len(words),
        "unique_words_with_audio": len(uniq),
        "collision_count": len(collisions),
        "collisions": {k: v for k, v in list(collisions.items())[:20]},
        "missing_count": len(missing),
        "missing_sample": missing[:20],
    }
    (HERE / "work" / f"report-audio-{args.accent}.json").write_text(
        json.dumps(report, ensure_ascii=False, indent=1), encoding="utf-8"
    )
    print(json.dumps({k: v for k, v in report.items() if k != "collisions"}, ensure_ascii=False))


if __name__ == "__main__":
    main()
