# FILE NAMING — 文件与目录命名规范

> 状态：生效中（新增文件必须符合；历史例外见 §6）
> 适用于本仓库全部文件。新增文件不符合本规范视为评审不通过；历史遗留的例外在 §6 登记。
> 关联：`DOCUMENTATION_STANDARDS.md`（写什么）、`AGENTS.md`（谁可以改）

## 1. 通用规则

1. **一个东西只有一个名字**：同一概念在不同层用一致词汇（词书 = `book`，不用 `wordbook`/`wordlist`/`vocabbook` 混写）。
2. **禁止模糊后缀**：`final`、`final2`、`new`、`old`、`最新`、`修改版`、`副本`、`copy`、`(1)`、`tmp`、`temp`、`test2`、`v2`（版本号属迁移与 ADR 专用，见 §4）。
3. **禁止中文文件名**：代码、脚本、配置一律 ASCII；文档正文可以中文，文件名必须 ASCII。
4. **禁止空格与特殊字符**：只用 `a-z`、`0-9`、`-`、`_`、`.`。
5. **大小写**：目录全小写；源文件按所在语言惯例（Java 类 PascalCase，Vue/TS 按现有约定，见 §3）。
6. **日期只在两种场景出现**：审计/交付类文档名，以及不可变的数据快照文件名；格式 `YYYY-MM-DD`。
7. **临时文件不得留在仓库**：需要中间产物时放在仓库外的 `E:\桌面\雅思平台项目\_tmp-*`，任务结束即删；不得以 `_tmp` 前缀入库。

## 2. 目录命名

| 目录 | 用途 | 备注 |
|---|---|---|
| `apps/web` | 前端 | 不再新增 `apps/*`，除非独立部署 |
| `services/java/{business-api,api-gateway}` | Java 服务 | 新增服务须有 ADR |
| `services/ai-service` | Python AI 服务 | |
| `contracts/openapi` | 接口契约 | 契约只有这一份 |
| `infra/{helm,kind,mysql,redis}` | 部署与基础设施 | k8s 原生清单不落地，只用 helm |
| `scripts/{dev,db,e2e,kind,security,integration,github}` | 脚本，按用途分目录 | 见 §5 |
| `docs/{adr,architecture,standards,modules,project-management,project-governance,backlog,milestones,archive}` | 文档 | 见 `DOCUMENTATION_STANDARDS.md` |
| `tools/*` | 一次性数据加工工具 | 每个工具自带 README |
| `data/`、`backups/` | 运行时数据（已 gitignore） | 不入库 |

## 3. 代码文件命名

| 类型 | 规则 | 示例 |
|---|---|---|
| Java 类 | PascalCase，后缀表达角色 | `VocabularyStudyService`、`VocabularyBookRow`、`AdminBookRequest` |
| Java 包 | 全小写，按领域 | `business.vocabulary.service` |
| Mapper XML | 与 Mapper 接口同名，分领域子目录 | `mappers/vocabulary/VocabularyMapper.xml` |
| DTO | `<领域><用途>Dto` / `<领域><用途>Request` | `VocabularyQueueDataDto`、`VocabularySettingsRequest` |
| 领域常量/错误码 | `<领域>ErrorCodes`、`<领域>Mastery` | `VocabularyErrorCodes`、`VocabularyMastery` |
| Vue 视图 | PascalCase + `View.vue` | `VocabularyBooksView.vue` |
| Vue 组件 | PascalCase + 功能名 | `WordDetailDrawer.vue` |
| TS 模块 | camelCase；`api/` 放请求，`constants/` 放常量 | `api/vocabulary.ts`、`constants/routes.ts` |
| 前端测试 | `<被测文件>.spec.ts`，放 `src/tests/` | `VocabularyBooksView.spec.ts` |
| Python 模块 | snake_case | `ai_service/api/routes.py` |

## 4. 数据库迁移

- 格式：`V<连续整数>__<snake_case_描述>.sql`，例 `V36__vocabulary_book_selection.sql`。
- 版本号一旦合并只增不改；**不复用、不补空号**（`V18`/`V19` 是历史空号，不得补占位文件）。
- 版本分段见 `AGENTS.md` §5（已按实际占用重写）。
- 描述用「动作_对象」，不用 `fix`、`update2`、`misc`。

## 5. 脚本与测试数据

- PowerShell：`kebab-case.ps1`，动词开头表达用途，例 `load-images.ps1`、`clean-e2e-data.ps1`、`check-project.ps1`。
- Node 脚本：`kebab-case.mjs`。
- E2E 验收脚本：`scripts/e2e/<模块>-<场景>.ps1`，例 `vocabulary-books.ps1`。
- 迁移/初始化 SQL 脚本（非 Flyway）：`NN-动词-对象.sh|sql`，例 `01-create-database-and-accounts.sh`。
- 测试固定数据：`<用途>-sample.json`，例 `paper-package-sample.json`。

## 6. 文档命名

| 类别 | 规则 | 示例 |
|---|---|---|
| 编号主文档 | `NN-UPPER-KEBAB.md`，**编号冻结不复用**（02/10/12/13 已合并，永久空号） | `04-DATABASE-DESIGN.md` |
| ADR | `NNNN-kebab-title.md`，四位序号递增 | `0006-persistence-mybatis.md` |
| 规范/治理/管理 | `UPPER_SNAKE.md` | `SOURCE_OF_TRUTH.md`、`TASK_REGISTRY.md` |
| 模块设计 | 小写 kebab，放 `docs/modules/` | `vocabulary.md` |
| 审计与交付 | `<UPPER_SNAKE>-YYYY-MM-DD.md`，放 `docs/project-governance/` 或其 `deliveries/` | `AUDIT-2026-12-26.md` |
| 历史存档 | 保持原名迁入 `docs/archive/`，或 `<原主题>-ARCHIVED.md` | `M0-历史存档.md` |

## 7. 前端测试标识（data-testid）

- 格式：`<页面或组件>-<元素>`，全小写 kebab。
- 词书页固定前缀 `vocabulary-books-`（交付脚本与 E2E 依赖，改名必须同步 `scripts/e2e/vocabulary-books.ps1` 与本机 `_local/vocab-ui-polish/scripts/books.mjs`（不入库））。
- 详情面板内元素用 `<父>-<子>`，例 `vocabulary-book-detail-panel`。

## 8. 历史例外登记（冻结，不再扩散）

| 现状 | 为什么不改 |
|---|---|
| `docs/01…11` 编号跳号 | 旧链接与记忆成本高于收益，编号已冻结 |
| `docs/paper-package-format.md` 无编号 | 属专题附录，已在 `docs/README.md` 登记 |
| `services/ai-service`、`api-gateway` 命名不统一（一个用 dash） | 已进 compose、Dockerfile、helm，改名收益小于风险 |
| `collab/00-状态快照.md` 等中文文件名 | 协作区为历史约定，只读为主，不再新增中文名文件 |
