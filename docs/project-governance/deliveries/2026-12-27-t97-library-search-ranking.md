# T97 词库检索排序：完全匹配 → 词首匹配 → 其余

> 状态：已完成并部署
> 依据：`VocabularyMapper.xml` 的 `selectLibraryWords`、`LikePattern`、`VocabularyMapperXmlBindingTest`、容器内接口返回与 UI 截图

## 1. 问题

词库检索是 `LIKE '%keyword%'` 包含匹配，`ORDER BY w.word ASC` 纯字母序。后果是搜 `port` 时首屏是 `airport / export / important / imports / opportunities`，`port` 自己排在第三页——学员看到的像「搜出来的都不是我要的词」。T95 之后还多了一层观感问题：配图只覆盖具体名词，而这类词往往恰好被词中命中挤到后面，于是首屏全是没图的长词，看起来像「配图没生效」。

## 2. 改法

只改排序，不改匹配范围（仍然是包含匹配，释义命中保留）：

```sql
ORDER BY
  CASE
    WHEN LOWER(w.word) = LOWER(<literal>) THEN 0          -- 完全匹配
    WHEN LOWER(w.word) LIKE CONCAT(<literal>, '%') ESCAPE '!' THEN 1  -- 词首匹配
    ELSE 2                                                 -- 词中命中 / 释义命中
  END ASC,
  w.word ASC, w.id ASC
```

`<literal>` 直接从已有绑定参数 `pattern` 里取：`pattern` 由 `LikePattern.containsPattern()` 生成，形如 `%ani%`，`SUBSTRING(pattern, 2, CHAR_LENGTH(pattern) - 2)` 就是转义后的字面量（转义符仍是 `!`，与过滤器一致）。这样**没有新增方法参数**，`VocabularyRepository` / `VocabularyMapper` / 测试替身的签名都不动，也不会让 `pattern` 和前缀两处口径漂移。

无关键词时走 `<otherwise>` 分支，仍是纯字母序（分页语义、`totalElements` 都不变）。

## 3. 实测

| 关键词 | 改前首 6 词 | 改后首 6 词 |
| --- | --- | --- |
| `port`（22 条） | airport, export, important, imports, opportunities, opportunity | **port**, portable, portfolio, portion, portray, airport |
| `form`（18 条） | conform, form, formal, format, former, formidable | **form**, formal, format, former, formidable, forms |
| `man`（31 条） | dormant, german, germany, human, humanity, humans | manacle, management, manager, mandate, mandatory, maneuver |

- 接口（容器内 `m0-60`，学员 `ui.check.1225`）：`GET /api/v1/vocabulary/library?keyword=port&page=0&size=6` → `port, portable, portfolio, portion, portray, airport`；`keyword=form` → `form, formal, format, former, formidable, forms`；无关键词 → `abbreviation, ability, abnormal, abolish, aboriginal`（字母序不变）。
- UI：`node _local/ui-verify/shot-search-rank.mjs` 打印的首屏词序与接口一致，截图 `shots/t97-search-port-1440.png`、`t97-search-form-1440.png`、`t97-search-port-390.png`（390 宽度布局未破）。
- 测试：新增 `VocabularyMapperXmlBindingTest.librarySearchRanksPrefixMatchesBeforeContainsMatches`——渲染动态 SQL，断言有 `ORDER BY CASE` / `ESCAPE '!'`，并断言无关键词时回落到 `ORDER BY w.word ASC`；`Vocabulary*Test` 共 **74 例 0 失败**。

## 4. 已知限制

1. 仍然没有相关性打分（词频、CEFR、是否在用户词书里都不参与排序），只是把「同前缀」提到前面。
2. 释义命中的词（`meaning_cn` 含关键词）一律排最后，且没有高亮；如果将来要「按中文反查」，需要单独做排序权重。
3. MySQL `LIKE '%x%'` 无法走索引，当前 5057 词全表扫描耗时可忽略（实测接口 < 100 ms）；词库上万级后需要全文索引或 ngram。

## 5. 回滚

只改了一个 `<select>` 的排序子句：把 `<choose>` 块删掉、恢复 `ORDER BY w.word ASC, w.id ASC` 即可，无迁移、无数据变更。
