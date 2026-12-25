# 词库单词发音音频（离线化）

词库 14,936 个单词的英音音频，从词典公开发音接口抓下来存成本地静态 mp3，背单词 / 复习 / 生词本 / 词库朗读都优先播本地文件，不再依赖第三方在线接口。

## 产物放在哪

- 音频文件：`data/vocab-audio/uk/<slug>.mp3`（仓库外数据目录，已加入 `.gitignore`，不进 Git）。
- 挂载：`compose.yaml` 里 `web` 服务把 `./data/vocab-audio` 只读挂到 `/usr/share/nginx/html/audio`，由 nginx 的 `location /audio/` 直接提供，地址是 `/audio/uk/<slug>.mp3`。
- 词库表 `vocab_words.audio_uk_url` 存的就是这个相对地址；前端 `utils/pronunciation.ts` 按「词库音频 → 在线词典 → 浏览器英文语音」的顺序兜底。

## 怎么跑

```powershell
# 1. 导出词库单词表（每行一个词）
docker compose -f compose.yaml --project-directory . exec -T -e MYSQL_PWD=<root 密码> mysql mysql --default-character-set=utf8mb4 -uroot -N -B ielts_platform -e "SELECT word FROM vocab_words ORDER BY word;" > words.txt

# 2. 抓音频（约 2 分钟，14,900 多个文件，约 380MB）
python fetch_audio.py

# 3. 把音频目录放到 data/vocab-audio/uk/ 下，再生成入库 SQL
python build_sql.py
```

把生成的 `apply_audio_urls.sql` 喂给 mysql 执行即可（只更新 `audio_uk_url IS NULL` 的行，可重复执行）。

## 已知情况

- `slug` = 小写后非字母数字换成下划线；`ice cream` 与 `ice-cream` 撞名，这两个词不入库，走在线发音兜底。
- 6 个词词典接口返回 500（`gynaecocracy`、`maculated`、`oafishness`、`reservior`、`speleology`、`thousand-fold`），没有音频，走在线发音 → 浏览器朗读兜底。
- 正式商用时建议换成自有版权音源（自录或商用 TTS 授权），文件名规则不变，只要覆盖同名 mp3 即可。