# 交付说明 · T71 学员自建词书（2026-12-26）

> 状态：已上线并验证（V37 / `ielts-business-api:m0-48` / `ielts-web:m0-71`）
> 依据：`V37__vocabulary_custom_book_unique_name.sql`、`VocabularyCustomBookService`、`contracts/openapi/platform.yaml`、`scripts/e2e/vocabulary-books.ps1`
> 需求来源：`TASK_REGISTRY.md` T71；A+B 档授权（2026-12-26，用户明确「选 2」）

## 1. 做了什么

学员在「词书选择页」可以自己建词书：**建 / 改名 / 删 / 加词 / 移词 / 看书内词表**，全部从平台词库挑词，私有、与预设书共存。

| 层 | 落地物 |
|---|---|
| 数据库 | `V37`：`vocab_books` 加唯一键 `uk_vocab_books_owner_name (owner_user_id, name)`。**不改**已有列，不加 `built_in` 相关 CHECK（管理端建书 `owner_user_id` 为 NULL，加了会误伤） |
| 后端 | `VocabularyCustomBookService`（6 个方法，全部 `hasRole('STUDENT')` + `@Transactional`）、`VocabularyController` 6 个端点、mapper 15 条新语句、4 个错误码、`VocabularyCatalogItemDto.editable` |
| 契约 | `platform.yaml`：5 条 path（words 两条 + 书三条，words 的 get/post 同 path 不同 method）、5 个 schema、`ErrorCode` 枚举补 4 码 |
| 前端 | `VocabularyBooksView.vue`：头部「新建我的词书」、卡片改名/加词/删除（`v-if="book.editable"`）、详情抽屉词表区、新建/改名弹窗、加词 picker（搜索词库 + 勾选批量提交）；`api/vocabulary.ts` 6 个调用；错误码中文映射 2 处 |
| 测试 | 后端 `VocabularyCustomBookServiceTest` 11 例、`VocabularyAuthorizationTest` +1 例、`VocabularyMapperXmlBindingTest` 3 例；前端 `VocabularyBooksView.spec.ts` +5 例；端到端 +24 项断言 |

## 2. 关键设计选择（都有理由，别随手改）

1. **写操作统一返回最新目录**：建/改/删/加词/移词都返回 `VocabularyCatalogItemDto.Data`（整页数据）。前端不用本地合并，避免「加词后词数不同步」这类偏差。
2. **不存在与不是你的，都回 404 `VOCABULARY_CUSTOM_BOOK_NOT_FOUND`**：避免用 id 探测别人的书。判定条件 `!built_in && owner_user_id = me`。
3. **唯一键兜底并发**：应用层先查 `countOwnedBookName` 给 409，DB 唯一键兜住并发；MySQL 允许多行 `NULL`，所以预设书之间不受影响。
4. **上限**：最多 20 本、书名 ≤40 字符、简介 ≤200、难度 ≤24、单次加词 ≤200。常量集中在 `VocabularyCustomBookService.MAX_*`。
5. **删书只清「选择关系」**：删 `vocab_settings` 行 + `vocab_book_words`（FK CASCADE），`vocab_reviews` / `vocab_answer_logs` 一律不动（历史成绩不毁）。
6. **加词幂等**：`INSERT IGNORE` + `seq = MAX(seq)+1`；无效 wordId 静默剔除，全部无效才 400。

## 3. 端到端暴露的真 bug（已修 + 已加守卫）

首次在镜像上跑 e2e，`GET /vocabulary/custom-books/{id}/words` 直接 500：

```
ReflectionException: Error instantiating VocabularyCustomBookWordRow
with invalid types (UUID,String,String,String) ... argument type mismatch
```

原因：`selectCustomBookWords` 用 `resultType` 自动映射，`CHAR(36)` 列被取成 `String`，去匹配构造器里的 `UUID` 参数就炸。修法：改成显式 constructor `resultMap`，`word_id` 绑 `UuidTypeHandler`（全仓其它 resultMap 的既有做法）。

**为什么要加 `VocabularyMapperXmlBindingTest`**：这类错误单测跑不到（`InMemory` 仓储绕过了 MyBatis），只有打真库才炸。所以新增 3 例守卫：

- 14 条自建书语句都已注册、命令类型正确；
- `selectCustomBookWords` 的 resultMap 类型是行对象、`word_id` 的 `javaType=UUID` 且 `typeHandler` 是 `UuidTypeHandler`（**改回 `resultType` 会立刻红**）；
- mapper XML 无 `${}`。

## 4. 验证（全部实跑，2026-12-26）

| 项 | 命令 | 结果 |
|---|---|---|
| 迁移 | `docker compose up -d` 后查 `flyway_schema_history` | `version=37 success=1`；`SHOW INDEX` 可见 `uk_vocab_books_owner_name` 两列 |
| 后端 | `services\java\mvnw.cmd -o -B test` | **612 例 / 0 失败**（business-api 593 + api-gateway 19） |
| 前端 | `pnpm --filter @ielts/web check` | **46 文件 / 333 例** + vue-tsc + ESLint + Prettier + build，exit 0 |
| 契约 | `pnpm -w run check:openapi` | exit 0（3 条历史 ambiguous path 警告） |
| 业务验收 | `scripts/e2e/vocabulary-books.ps1` | **67/67 PASS** |
| 冒烟 | `scripts/e2e/smoke.ps1` | **30/30 PASS** |
| Python | `pnpm check:python` | exit 0 |
| 容器 | `docker compose ps` | 6 容器 healthy（web `m0-71`、business `m0-48`） |

## 5. 仍有限制 / 待拍板

- 自建书**私有**，不能共享/导出给他人；上限 20 本。若产品要开放共享，需新增「别人可读」查询分支并改 `requireOwnedBook` 的读路径。
- 自建书不计入他人统计，也不进预设书排行。
- 词表一次最多 200 条（无翻页），书内词多时要靠关键词过滤。

## 6. 改动文件清单

后端：`resources/db/migration/V37__vocabulary_custom_book_unique_name.sql`、`resources/mappers/vocabulary/VocabularyMapper.xml`、`vocabulary/{api/VocabularyController,service/VocabularyCustomBookService,service/VocabularyCatalogService,repository/VocabularyRepository,repository/MyBatisVocabularyRepository,mapper/VocabularyMapper,domain/VocabularyErrorCodes,domain/VocabularyException,domain/VocabularyCustomBookWordRow,dto/VocabularyCustomBookRequest,dto/VocabularyCustomBookWordsRequest,dto/VocabularyCustomBookWordsDto,dto/VocabularyCatalogItemDto}.java`。

后端测试：`vocabulary/service/VocabularyCustomBookServiceTest.java`、`vocabulary/api/VocabularyAuthorizationTest.java`、`vocabulary/mapper/VocabularyMapperXmlBindingTest.java`。

前端：`src/api/{types,vocabulary}.ts`、`src/constants/errorCodes.ts`、`src/views/VocabularyBooksView.vue`、`src/tests/VocabularyBooksView.spec.ts`。

契约与脚本：`contracts/openapi/platform.yaml`、`scripts/e2e/vocabulary-books.ps1`。

基础设施：`compose.yaml`、`infra/helm/ielts-platform/values.yaml`、`scripts/kind/load-images.ps1`、`docs/07-DEV-ENVIRONMENT.md`（镜像 tag 同步到 `m0-48` / `m0-71`）。
