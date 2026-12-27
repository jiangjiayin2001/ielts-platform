# 词库单词发音音频与音标（离线化）

词库单词的**英音 / 美音**音频与**英/美双音标**，全部抓成本地静态文件 + 数据库列，学员端不再依赖第三方在线发音接口。

## 产物放在哪

| 产物 | 位置 | 是否入库 |
|---|---|---|
| 英音 mp3 | `data/vocab-audio/uk/<slug>.mp3` | 否（`.gitignore` 第 74 行 `data/vocab-audio/`） |
| 美音 mp3 | `data/vocab-audio/us/<slug>.mp3` | 否，同上 |
| 词库表 | `vocab_words.audio_uk_url` / `audio_us_url` = `/audio/<accent>/<slug>.mp3`；`phonetic_uk` / `phonetic_us` = `/.../` IPA | — |
| 抓取报告 | `tools/vocab-audio/work/report-*.json`（词表、失败词、耗时） | 否（`work/` 是跑出来的中间件） |

挂载：`compose.yaml` 里 `web` 服务把 `./data/vocab-audio` 只读挂到 `/usr/share/nginx/html/audio`，nginx 的 `location /audio/` 直接提供。前端 `utils/pronunciation.ts` 的兜底顺序是「词库音频（英→美） → 在线词典 → 浏览器英文语音」。

`slug` = 小写后非字母数字换成下划线。`ice cream` 与 `ice-cream` 会撞名，这类词不入库、走在线兜底。

## 怎么跑（三个脚本，都可重复执行）

```powershell
# 0. 导出**当前**词库词表（不要用历史全量词表，库里 5057 词）
$mp = (Get-Content secrets\mysql_root_password -Raw).Trim()
$words = docker exec -e "MYSQL_PWD=$mp" ielts-platform-mysql-1 mysql --default-character-set=utf8mb4 -uroot -N -B ielts_platform -e "SELECT word FROM vocab_words ORDER BY word;"
[IO.File]::WriteAllLines("$PWD\tools\vocab-audio\work\words.txt", $words, (New-Object Text.UTF8Encoding($false)))

# 1. 抓音频（约 4 分钟，14 并发，写 data/vocab-audio/us|uk/）
python tools\vocab-audio\fetch_audio_accent.py --accent us --workers 14
python tools\vocab-audio\fetch_audio_accent.py --accent uk --workers 14   # 已有 uk 的话全是 skip

# 2. 抓音标（约 3 分钟，写 work/phonetics.json + work/apply_phonetics.sql）
python tools\vocab-audio\fetch_phonetics.py --workers 10

# 3. 生成入库 SQL（只更新 URL/音标列，`WHERE ... IS NULL` 幂等）
python tools\vocab-audio\build_audio_sql.py --accent us
python tools\vocab-audio\build_audio_sql.py --accent uk

# 4. 导库（PowerShell 里 `<` 重定向必须走 cmd，否则不是原始字节）
$mp = (Get-Content secrets\mysql_root_password -Raw).Trim()
cmd /c "docker exec -i -e `"MYSQL_PWD=$mp`" ielts-platform-mysql-1 mysql --default-character-set=utf8mb4 -uroot ielts_platform < tools\vocab-audio\work\apply_phonetics.sql"
cmd /c "docker exec -i -e `"MYSQL_PWD=$mp`" ielts-platform-mysql-1 mysql --default-character-set=utf8mb4 -uroot ielts_platform < tools\vocab-audio\work\apply_audio_us.sql"
```

三个脚本的分工：`fetch_audio_accent.py` 抓 mp3（有道 `dictvoice?audio=X&type=1|2`），`fetch_phonetics.py` 抓 IPA（有道 `jsonapi?q=X` 的 `ukphone`/`usphone`，多音只取第一组，统一包成 `/.../`），`build_audio_sql.py` 把「文件存在」翻译成 URL 并生成 `UPDATE`。

早期的 `fetch_audio.py` / `build_sql.py` 保留为历史版本：它们把音频目录写死在 `tools/vocab-audio/audio/uk`、只支持英音，已被上面三个脚本取代。

## 当前覆盖（2026-12-27，T94 实测 5057 词）

| 字段 | 有值条数 |
|---|---|
| `audio_uk_url` | 5054 |
| `audio_us_url` | 5054 |
| `phonetic_uk` | 5006 |
| `phonetic_us` | 5025 |

缺口原因：复数/连字符/词组（`libraries`、`open-book`、`account for`、`co-operative`）词典没有独立词条；另有 3 个 e2e 残留词（`e2etoken*`）天然抓不到。缺的值留 `NULL`，前端显示「暂无音标」或退回单音标。

## 已知情况

- 音源是公开词典接口，**只适合自用/内部演示**；正式商用时换成自有版权音源（自录或商用 TTS 授权），文件名规则不变，覆盖同名 mp3 即可。
- `data/vocab-audio` 共约 442 MB（uk 379 MB + us 63 MB），不进 Git；换机器必须重跑上面的抓取脚本，否则音频全 404。
- `phonetic` 旧单音标列仍是导入期数据，前端只在 `phonetic_uk` 缺失时回退显示它。
