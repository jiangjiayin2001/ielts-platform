> 状态：有效
> 依据：`_local/db-backups/*.sql` 导入临时库实测行数（2026-12-27）
> 最后核对：2026-12-27

# 数据库备份台账（`_local/db-backups/`）

> 备份文件本身**不入库**（含真实用户数据），物理位置：`_local/db-backups/`，被 `.gitignore` 的 `_local/` 覆盖。
> 本文件只登记「有哪些备份、各自是什么时点、能不能互相替代」，是备份的判断依据。

最后核对：**2026-12-27**（把两份 dump 分别导入临时库 `bak_v32` / `bak_v33`，逐表比行数后写成下表；临时库已 `DROP`）。

| 项 | `ielts_platform_pre_v32_20261225.sql` | `ielts_platform_pre_v33_20261226.sql` |
|---|---|---|
| 导出时间 | 2026-12-25 23:48 | 2026-12-26 00:28 |
| 大小 | 10.05 MB | 4.27 MB |
| SHA-256（前 8 / 后 6） | `af1b8d73…a01340` | `7f020431…552ad` |
| 建表数 | 24 | 24 |
| Flyway 已应用到 | **V31** | **V32** |
| `vocab_words` | **14,936** | **5,054** |
| `vocab_books` | 7 | 5 |
| `vocab_book_words` | 33,630 | 10,140 |
| `vocab_reviews` | 38 | **39** |
| `vocab_favorites` | 10 | **11** |
| `users` / `questions` / `question_sets` | 16 / 94 / 14 | 16 / 94 / 14 |

## 结论：不是重复文件

- 体积差 2 倍的原因是 **V32「只保留雅思词书」删除了非 IELTS 词书及其词**：`vocab_words` 14,936 → 5,054、`vocab_book_words` 33,630 → 10,140。
- `pre_v32` 是**删数据之前**的唯一回滚点，价值最高；`pre_v33` 晚 40 分钟，`vocab_reviews`/`vocab_favorites` 各多 1 行，是更新的业务现场。
- 两份互为补充，**都不删**；判断依据是行数而不是文件名。

## 两份都不能直接还原成「当前结构」

两份都只有 24 表，缺 V33 起的 `vocab_answer_logs`；当前库是 **25 表 / V37**。
还原必须：导入快照 → 跑 `db-migrate`（Flyway 补齐后续迁移）→ 用 `PROJECT_STATUS.md` 的 25 表核对。

## 新增备份的约定

命名 `ielts_platform_pre_vNN_YYYYMMDD.sql`（`NN` = 导出时 Flyway 已应用的大版本），执行破坏性迁移前必做（见 `docs/adr/0008-retire-legacy-vocab-srs.md`）。
导出后按上表格式补一行到本文件，并写清比上一份多了/少了什么数据。
