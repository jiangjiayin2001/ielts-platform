# 开源词书导入（ECDICT）

给「岸上雅思 · Ashore」导入真实可用的词书数据，来源是开源词典 [ECDICT](https://github.com/skywind3000/ECDICT)（MIT License）。

## 数据来源

- 原始 CSV：`https://unpkg.com/ecdict@0.0.4/assets/ecdict.csv`（约 63 MB，77 万词条，含音标、释义、词频、考试标签）
- 不是整包塞进仓库或 Flyway：词书数据体积大、更新频繁，走独立导入脚本，部署时按需执行。

## 生成词书

```bash
# 1) 下载 ecdict.csv（unpkg 支持 Range，慢的话可多线程分段下载后合并）
curl -L -o ecdict.csv https://unpkg.com/ecdict@0.0.4/assets/ecdict.csv

# 2) 抽取雅思/托福/四六级/考研/GRE 五类词条，生成 words.tsv 与 book_words.tsv
node tools/wordbook-import/extract.mjs ./ecdict.csv ./out
```

脚本规则：

- 只保留 `tag` 列里带 `ielts / toefl / cet4 / cet6 / ky / gre` 的词条，词形只收英文单词与二元短语；
- 音标统一加 `/ /`，`ә` 归一为 `ə`；
- 词性从 `pos` 或中文释义前缀提取（`vt. / n. / adj. …`）；
- 难度（CEFR）按 BNC/COCA 词频分档：≤2000 A1、≤4000 A2、≤8000 B1、≤15000 B2、≤25000 C1，其余 C2；
- 一本词书一个 slug，顺序号 `seq` 从 1 递增，用于「按顺序学」。

## 导入数据库

```bash
docker cp out/words.tsv ielts-platform-mysql-1:/var/lib/mysql-files/words.tsv
docker cp out/book_words.tsv ielts-platform-mysql-1:/var/lib/mysql-files/book_words.tsv
docker cp tools/wordbook-import/import.sql ielts-platform-mysql-1:/var/lib/mysql-files/import.sql

docker compose exec -T -e MYSQL_PWD=$(cat secrets/mysql_root_password) mysql \
  mysql --default-character-set=utf8mb4 -uroot ielts_platform \
  --execute="source /var/lib/mysql-files/import.sql"
```

`import.sql` 会：写入 6 本词书（`vocab_books`）→ 用 `LOAD DATA INFILE` 批量写入 `vocab_words`（`IGNORE` 跳过重名词条）→ 通过临时表把词条挂到对应词书（`vocab_book_words`）。可重复执行。

## 当前导入结果

| 词书 | slug | 词数 |
| --- | --- | --- |
| 雅思核心词库 · 学术版 | ielts-ecdict | 5040 |
| 托福核心词库 | toefl-ecdict | 6973 |
| 四级核心词库 | cet4-ecdict | 3846 |
| 六级核心词库 | cet6-ecdict | 5406 |
| 考研核心词库 | ky-ecdict | 4801 |
| GRE 核心词库 | gre-ecdict | 7504 |

全库去重后 14,936 词（含内置 60 词精讲词书）。ECDICT 不含例句，导入词条只有音标/词性/中英释义；带例句的 60 词精讲词书作为默认词书，例句按需补全由后续任务处理。
