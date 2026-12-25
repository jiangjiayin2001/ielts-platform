"""把词库单词的英音从词典接口抓到本地：先小批量测速，再全量。"""
import concurrent.futures
import json
import re
import sys
import time
import urllib.parse
import urllib.request
from pathlib import Path

HERE = Path(__file__).resolve().parent
OUT = HERE / "audio" / "uk"
OUT.mkdir(parents=True, exist_ok=True)
URL = "https://dict.youdao.com/dictvoice?audio={}&type=1"


def slug(word: str) -> str:
    return re.sub(r"[^a-z0-9]+", "_", word.strip().lower()).strip("_")


def fetch(word: str, timeout: float = 12.0) -> tuple[str, str]:
    target = OUT / f"{slug(word)}.mp3"
    if target.exists() and target.stat().st_size > 500:
        return word, "skip"
    req = urllib.request.Request(
        URL.format(urllib.parse.quote(word.strip())),
        headers={"User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64)"},
    )
    try:
        with urllib.request.urlopen(req, timeout=timeout) as resp:
            ctype = resp.headers.get("Content-Type", "")
            data = resp.read()
        if "audio" not in ctype or len(data) < 300:
            return word, f"bad:{ctype}:{len(data)}"
        target.write_bytes(data)
        return word, "ok"
    except Exception as exc:  # noqa: BLE001
        return word, f"err:{type(exc).__name__}"


def main() -> None:
    limit = int(sys.argv[1]) if len(sys.argv) > 1 else 0
    workers = int(sys.argv[2]) if len(sys.argv) > 2 else 12
    words = [w.strip() for w in (HERE / "words.txt").read_text(encoding="utf-8").splitlines() if w.strip()]
    if limit:
        words = words[:limit]
    started = time.time()
    stats: dict[str, int] = {}
    failures: list[str] = []
    done = 0
    with concurrent.futures.ThreadPoolExecutor(max_workers=workers) as pool:
        for word, status in pool.map(fetch, words):
            done += 1
            key = status.split(":")[0]
            stats[key] = stats.get(key, 0) + 1
            if key in ("err", "bad"):
                failures.append(f"{word}={status}")
            if done % 1000 == 0:
                print(f"progress {done}/{len(words)} {round(time.time() - started, 1)}s {stats}", flush=True)
    elapsed = round(time.time() - started, 1)
    report = {"total": len(words), "elapsed_seconds": elapsed, "stats": stats, "failures_sample": failures[:40]}
    (HERE / "report.json").write_text(json.dumps(report, ensure_ascii=False, indent=1), encoding="utf-8")
    print(json.dumps(report, ensure_ascii=False))


if __name__ == "__main__":
    main()