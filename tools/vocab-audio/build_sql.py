"""为已抓到的音频生成入库 SQL：把 vocab_words.audio_uk_url 指向 /audio/uk/<slug>.mp3。"""
import json
import re
from pathlib import Path

HERE = Path(__file__).resolve().parent
AUDIO = HERE / "audio" / "uk"


def slug(word: str) -> str:
    return re.sub(r"[^a-z0-9]+", "_", word.strip().lower()).strip("_")


def main() -> None:
    words = [w.strip() for w in (HERE / "words.txt").read_text(encoding="utf-8").splitlines() if w.strip()]
    by_slug: dict[str, list[str]] = {}
    for w in words:
        by_slug.setdefault(slug(w), []).append(w)
    collisions = {s: ws for s, ws in by_slug.items() if len(set(ws)) > 1}
    pairs: list[tuple[str, str]] = []
    missing: list[str] = []
    for w in words:
        s = slug(w)
        if s in collisions:
            continue  # 不同单词撞到同一个文件名，宁可不入库，让前端回落在线发音
        if (AUDIO / f"{s}.mp3").exists():
            pairs.append((w, f"/audio/uk/{s}.mp3"))
        else:
            missing.append(w)
    # 去重（同一 word 可能出现在多本书）
    uniq: dict[str, str] = {}
    for w, url in pairs:
        uniq[w] = url

    def esc(v: str) -> str:
        return v.replace("\\", "\\\\").replace("'", "''")

    lines = ["SET NAMES utf8mb4;", "CREATE TEMPORARY TABLE tmp_vocab_audio (word VARCHAR(191) PRIMARY KEY, url VARCHAR(255) NOT NULL);"]
    items = sorted(uniq.items())
    batch = 500
    for i in range(0, len(items), batch):
        chunk = items[i : i + batch]
        values = ",".join(f"('{esc(w)}','{esc(u)}')" for w, u in chunk)
        lines.append(f"INSERT INTO tmp_vocab_audio (word, url) VALUES {values};")
    lines.append("UPDATE vocab_words w JOIN tmp_vocab_audio t ON t.word = w.word SET w.audio_uk_url = t.url WHERE w.audio_uk_url IS NULL;")
    lines.append("SELECT ROW_COUNT() AS updated;")
    (HERE / "apply_audio_urls.sql").write_text("\n".join(lines) + "\n", encoding="utf-8")
    report = {
        "words": len(words),
        "unique_words_with_audio": len(uniq),
        "collisions": {k: v for k, v in list(collisions.items())[:20]},
        "collision_count": len(collisions),
        "missing_count": len(missing),
        "missing_sample": missing[:20],
    }
    (HERE / "apply_report.json").write_text(json.dumps(report, ensure_ascii=False, indent=1), encoding="utf-8")
    print(json.dumps(report, ensure_ascii=False))


if __name__ == "__main__":
    main()