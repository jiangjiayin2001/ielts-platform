"""抓词库单词的英音/美音到本地静态目录（youdao dictvoice）。

与 fetch_audio.py 的区别：
- 用 --accent 指定 uk / us，美音就是同一个接口的 type=2；
- 词表从 --words 文件读（默认 work/words.txt，由 SQL 导出的**当前**词库，不是历史全量）；
- 输出到 data/vocab-audio/<accent>/，与 compose 里 web 的 /audio 挂载点对应。

用法（在仓库根、有 python 的机器上）：
    python tools/vocab-audio/fetch_audio_accent.py --accent us
    python tools/vocab-audio/fetch_audio_accent.py --accent us --limit 20 --workers 4
"""

import argparse
import concurrent.futures
import json
import re
import time
import urllib.parse
import urllib.request
from pathlib import Path

HERE = Path(__file__).resolve().parent
DATA = HERE.parent.parent / "data" / "vocab-audio"
URL = "https://dict.youdao.com/dictvoice?audio={}&type={}"
TYPES = {"uk": 1, "us": 2}
MIN_BYTES = 300


def slug(word: str) -> str:
    return re.sub(r"[^a-z0-9]+", "_", word.strip().lower()).strip("_")


def fetch(word: str, accent: str, out_dir: Path, timeout: float) -> tuple[str, str]:
    target = out_dir / f"{slug(word)}.mp3"
    if target.exists() and target.stat().st_size > MIN_BYTES:
        return word, "skip"
    req = urllib.request.Request(
        URL.format(urllib.parse.quote(word.strip()), TYPES[accent]),
        headers={"User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64)"},
    )
    try:
        with urllib.request.urlopen(req, timeout=timeout) as resp:
            ctype = resp.headers.get("Content-Type", "")
            data = resp.read()
        if "audio" not in ctype or len(data) < MIN_BYTES:
            return word, f"bad:{ctype}:{len(data)}"
        target.write_bytes(data)
        return word, "ok"
    except Exception as exc:  # noqa: BLE001
        return word, f"err:{type(exc).__name__}"


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--accent", choices=sorted(TYPES), required=True)
    parser.add_argument("--words", default=str(HERE / "work" / "words.txt"))
    parser.add_argument("--out", default="")
    parser.add_argument("--limit", type=int, default=0)
    parser.add_argument("--workers", type=int, default=12)
    parser.add_argument("--timeout", type=float, default=15.0)
    args = parser.parse_args()

    out_dir = Path(args.out) if args.out else DATA / args.accent
    out_dir.mkdir(parents=True, exist_ok=True)
    words = [w.strip() for w in Path(args.words).read_text(encoding="utf-8").splitlines() if w.strip()]
    if args.limit:
        words = words[: args.limit]

    started = time.time()
    stats: dict[str, int] = {}
    failures: list[str] = []
    done = 0
    with concurrent.futures.ThreadPoolExecutor(max_workers=args.workers) as pool:
        futures = [pool.submit(fetch, w, args.accent, out_dir, args.timeout) for w in words]
        for fut in concurrent.futures.as_completed(futures):
            word, status = fut.result()
            done += 1
            key = status.split(":")[0]
            stats[key] = stats.get(key, 0) + 1
            if key in ("err", "bad"):
                failures.append(f"{word}={status}")
            if done % 500 == 0:
                print(f"progress {done}/{len(words)} {round(time.time() - started, 1)}s {stats}", flush=True)

    report = {
        "accent": args.accent,
        "out_dir": str(out_dir),
        "total": len(words),
        "elapsed_seconds": round(time.time() - started, 1),
        "stats": stats,
        "failures": failures,
    }
    (HERE / "work" / f"report-{args.accent}.json").write_text(
        json.dumps(report, ensure_ascii=False, indent=1), encoding="utf-8"
    )
    print(json.dumps({k: v for k, v in report.items() if k != "failures"}, ensure_ascii=False))
    print(f"failures={len(failures)} sample={failures[:20]}")


if __name__ == "__main__":
    main()
