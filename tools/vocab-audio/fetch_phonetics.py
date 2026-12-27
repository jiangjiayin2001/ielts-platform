"""抓词库单词的英/美音标（IPA），从 youdao jsonapi 的 ukphone / usphone 取。

产物：
- work/phonetics.json：{word: {"uk": "/.../", "us": "/.../"}}
- work/apply_phonetics.sql：只更新 phonetic_uk / phonetic_us，可重复执行

用法：
    python tools/vocab-audio/fetch_phonetics.py
    python tools/vocab-audio/fetch_phonetics.py --limit 20
"""

import argparse
import concurrent.futures
import json
import time
import urllib.parse
import urllib.request
from pathlib import Path

HERE = Path(__file__).resolve().parent
URL = "https://dict.youdao.com/jsonapi?q={}"
HEADERS = {"User-Agent": "Mozilla/5.0 (Windows NT 10.0; Win64; x64)"}


def first_variant(phone: str) -> str:
    """'əˈbɪləti; əˈbɪlɪti' -> '/əˈbɪləti/'；空值返回 ''。"""
    phone = (phone or "").strip()
    if not phone:
        return ""
    phone = phone.split(";")[0].split("；")[0].strip()
    if not phone:
        return ""
    if not phone.startswith("/"):
        phone = f"/{phone}"
    if not phone.endswith("/"):
        phone = f"{phone}/"
    return phone


def extract(payload: dict) -> tuple[str, str]:
    for block in ("ec", "simple"):
        words = (payload.get(block) or {}).get("word") or []
        if words:
            uk = first_variant(words[0].get("ukphone") or "")
            us = first_variant(words[0].get("usphone") or "")
            if uk or us:
                return uk, us
    return "", ""


def fetch(word: str, timeout: float) -> tuple[str, str, str, str]:
    """返回 (word, uk, us, status)。"""
    for attempt in (1, 2, 3):
        try:
            req = urllib.request.Request(URL.format(urllib.parse.quote(word.strip())), headers=HEADERS)
            with urllib.request.urlopen(req, timeout=timeout) as resp:
                payload = json.loads(resp.read().decode("utf-8", errors="replace"))
            uk, us = extract(payload)
            if uk or us:
                return word, uk, us, "ok"
            return word, "", "", "empty"
        except Exception as exc:  # noqa: BLE001
            if attempt == 3:
                return word, "", "", f"err:{type(exc).__name__}"
            time.sleep(1.5 * attempt)
    return word, "", "", "err:unreachable"


def sql_escape(value: str) -> str:
    return value.replace("\\", "\\\\").replace("'", "''")


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--words", default=str(HERE / "work" / "words.txt"))
    parser.add_argument("--limit", type=int, default=0)
    parser.add_argument("--workers", type=int, default=8)
    parser.add_argument("--timeout", type=float, default=15.0)
    args = parser.parse_args()

    words = [w.strip() for w in Path(args.words).read_text(encoding="utf-8").splitlines() if w.strip()]
    if args.limit:
        words = words[: args.limit]

    started = time.time()
    result: dict[str, dict[str, str]] = {}
    stats: dict[str, int] = {}
    missing: list[str] = []
    done = 0
    with concurrent.futures.ThreadPoolExecutor(max_workers=args.workers) as pool:
        futures = [pool.submit(fetch, w, args.timeout) for w in words]
        for fut in concurrent.futures.as_completed(futures):
            word, uk, us, status = fut.result()
            done += 1
            key = status.split(":")[0]
            stats[key] = stats.get(key, 0) + 1
            if uk or us:
                result[word] = {"uk": uk, "us": us}
            if key != "ok":
                missing.append(f"{word}={status}")
            if done % 300 == 0:
                print(f"progress {done}/{len(words)} {round(time.time() - started, 1)}s {stats}", flush=True)

    work = HERE / "work"
    previous: dict[str, dict[str, str]] = {}
    if (work / "phonetics.json").exists():
        previous = json.loads((work / "phonetics.json").read_text(encoding="utf-8"))
    previous.update(result)  # 增量重跑时保留上一轮已拿到的音标
    result = previous
    (work / "phonetics.json").write_text(json.dumps(result, ensure_ascii=False, indent=1), encoding="utf-8")

    lines = ["-- 由 tools/vocab-audio/fetch_phonetics.py 生成；只改音标列，可重复执行。"]
    for word, phones in result.items():
        sets = []
        if phones["uk"]:
            sets.append(f"phonetic_uk = '{sql_escape(phones['uk'])}'")
        if phones["us"]:
            sets.append(f"phonetic_us = '{sql_escape(phones['us'])}'")
        lines.append(f"UPDATE vocab_words SET {', '.join(sets)} WHERE word = '{sql_escape(word)}';")
    (work / "apply_phonetics.sql").write_text("\n".join(lines) + "\n", encoding="utf-8")

    report = {
        "total": len(words),
        "elapsed_seconds": round(time.time() - started, 1),
        "stats": stats,
        "with_uk": sum(1 for v in result.values() if v["uk"]),
        "with_us": sum(1 for v in result.values() if v["us"]),
        "missing": missing,
    }
    (work / "report-phonetics.json").write_text(json.dumps(report, ensure_ascii=False, indent=1), encoding="utf-8")
    print(json.dumps({k: v for k, v in report.items() if k != "missing"}, ensure_ascii=False))
    print(f"missing={len(missing)} sample={missing[:20]}")


if __name__ == "__main__":
    main()
