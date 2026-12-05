# M0 第一批缺陷修复报告

- 修复日期：2026-12-05
- 修复范围：仅处理核验报告确认的三个问题
- 项目目录：`E:\桌面\ielts-platform`
- 约束：未执行 Git 写操作；未输出 Secret 内容；未覆盖数据库或 Docker Volume；未执行数据库恢复演练；未进入 M1

---

## 1. 问题一：MySQL 备份脚本缺陷

### 1.1 原始根因

`scripts/db/backup-mysql.ps1` 使用 `[System.Diagnostics.Process]` 并把整条 docker 命令拼成单个 `ProcessStartInfo.Arguments` 字符串：

```text
compose exec -T mysql sh -c "export MYSQL_PWD=$(cat /run/secrets/mysql_root_password); exec mysqldump ... ielts_platform"
```

在 Windows 下，这个包含嵌套双引号的字符串经 Windows 命令行解析后，破坏了 `sh -c` 脚本的边界，导致容器内 `mysqldump` 收到错误参数并退出：

```text
mysqldump failed with exit code 1: no configuration file provided: not found
```

等价的直接命令可以成功，说明数据库、Secret 读取和 mysqldump 本身没有故障；问题在 PowerShell → Windows 命令行 → Docker 的参数传递层。

### 1.2 修改文件

- `scripts/db/backup-mysql.ps1`
- `docs/07-DEV-ENVIRONMENT.md`

### 1.3 修改内容与原因

- 用 PowerShell 原生参数数组调用替代 `ProcessStartInfo.Arguments` 单字符串：

```powershell
$dockerArgs = @('compose', 'exec', '-T', 'mysql', 'sh', '-c', $scriptBody)
$lines = & docker @dockerArgs 2> $stderrPath
```

- `sh -c` 脚本仍只在容器内读取 `/run/secrets/mysql_root_password`，Password 不进入 PowerShell 变量、命令行输出或日志。
- 保留原有备份设计：
  - 默认数据库 `ielts_platform`
  - 输出目录 `backups/mysql`
  - 时间戳唯一文件名
  - `FileMode.CreateNew` 独占创建，不覆盖已有备份
  - SHA256 校验文件，格式为 `HASH  FILENAME`
- stdout 以 UTF-8 无 BOM 写入，避免 BOM 进入 SQL 文件。
- 失败时清理当次备份和临时 stderr 文件，不删除历史备份。
- 在 `docs/07-DEV-ENVIRONMENT.md` 增加“MySQL 备份脚本”使用说明。

### 1.4 修复前结果

| 命令 | 退出码 | 结果 |
|---|---:|---|
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts\db\backup-mysql.ps1` | 1 | `mysqldump failed ... no configuration file provided: not found`；无备份残留 |

### 1.5 修复后结果

| 命令 | 退出码 | 结果 |
|---|---:|---|
| `powershell.exe -NoProfile -ExecutionPolicy Bypass -File scripts\db\backup-mysql.ps1` | 0 | 生成 `ielts_platform-20261205-130603.sql`，2570 bytes，SHA256 写出 |
| 同上（第二次） | 0 | 生成唯一新文件 `ielts_platform-20261205-130610.sql`，2570 bytes；两个备份均保留 |
| SHA256 复核 | 0 | 两个 `.sha256` 文件对应哈希均 `MATCH=True` |

本次未执行恢复演练。

---

## 2. 问题二：pnpm ci:check 版本调用问题

### 2.1 原始根因

项目根 `package.json` 声明 `"packageManager": "pnpm@11.25.0"`，但：

- `scripts/ci-check.mjs` 在 Windows 下直接调用 `pnpm.cmd`
- 根 `check:web` / `web:dev` 脚本直接调用 `pnpm --filter ...`
- `apps/web/package.json` 的 `check` 脚本内部又调用 `pnpm typecheck && pnpm lint && ...`

因此即使通过 `corepack pnpm ci:check` 进入，内部仍会解析到 PATH 中的 pnpm 11.22.0，触发版本不匹配：

```text
This project is configured to use 11.25.0 of pnpm. Your current pnpm is v11.22.0
```

### 2.2 修改文件

- `package.json`
- `apps/web/package.json`
- `scripts/ci-check.mjs`

### 2.3 修改内容与原因

- 根脚本：
  - `web:dev`、`check:web` 改为 `corepack pnpm --filter @ielts/web ...`
- `scripts/ci-check.mjs`：
  - Windows 下命令从 `pnpm.cmd` 改为 `corepack.cmd`
  - Web、Python、OpenAPI 检查参数改为 `['pnpm', '<script>']`
- `apps/web/package.json`：
  - `check` 脚本改为直接调用本地工具链命令：

```text
vue-tsc --noEmit && eslint . && prettier --check . && vitest run && vite build
```

这样不再产生嵌套 `pnpm` 调用，也不要求用户修改全局 PATH。检查项目未删除、未跳过。

### 2.4 修复前结果

| 命令 | 退出码 | 结果 |
|---|---:|---|
| `corepack pnpm ci:check` | 1 | Web 阶段失败：内部 pnpm 11.22.0 与项目 11.25.0 不匹配 |
| `corepack pnpm check:web` | 1 | 同上 |

### 2.5 修复后结果

| 命令 | 退出码 | 结果 |
|---|---:|---|
| `corepack pnpm check:web` | 0 | Web typecheck、lint、format、2/2 测试、生产构建全部通过 |
| `corepack pnpm ci:check` | 1 | Web 阶段 PASS；pnpm 版本不匹配错误已消失；Java 阶段被另一个 JVM fork 原生内存问题阻断（见第 5 节） |

结论：pnpm 版本调用问题本身已修复；统一入口的最终成功仍受独立 Java 环境问题阻断。

---

## 3. 问题三：Java Maven 默认测试 Mockito self-attach

### 3.1 原始根因

- Mockito 版本：`5.24.0`（由 Spring Boot 4.2.0 BOM 管理，未改动）
- Byte Buddy 版本：`1.18.17`
- Surefire 版本：`3.6.1`（由 Spring Boot parent 管理，未改动）
- Mockito 5 默认使用 Inline MockMaker，需要 Byte Buddy agent 动态加载
- 当前 JDK 21 沙箱环境禁止或限制 self-attach

默认命令失败：

```text
Could not initialize plugin: interface org.mockito.plugins.MockMaker
Could not self-attach to current VM using external process
Tests run: 18, Failures: 0, Errors: 12
```

### 3.2 方案比较

| 方案 | 影响 | 结论 |
|---|---|---|
| A. Surefire `argLine` 加 `-Djdk.attach.allowAttachSelf=true -XX:+EnableDynamicAgentLoading` | 仅改父 POM 的 Surefire 配置；不改依赖、不改测试、不改断言 | 采用 |
| B. 引入 `maven-dependency-plugin:properties` 并注入 `-javaagent:.../mockito-core.jar` | 更彻底避免 self-attach，但增加插件配置并与本地仓库路径/版本绑定 | 未采用，改动更大 |
| C. 增加 `mockito-extensions/org.mockito.plugins.MockMaker` 切到 subclass | 改变 Mockito 行为，可能影响 final/static mock；属于改变测试方式 | 未采用 |

### 3.3 修改文件

- `services/java/pom.xml`

### 3.4 修改内容

在父 POM 的 `<build><plugins>` 中增加 Surefire 配置：

```xml
<plugin>
  <groupId>org.apache.maven.plugins</groupId>
  <artifactId>maven-surefire-plugin</artifactId>
  <configuration>
    <argLine>-Djdk.attach.allowAttachSelf=true -XX:+EnableDynamicAgentLoading</argLine>
  </configuration>
</plugin>
```

没有升级 Spring Boot、Mockito、JUnit 或 Surefire；没有删除或弱化任何测试。

### 3.5 修复前后结果

| 命令 | 退出码 | 结果 |
|---|---:|---|
| 修复前 `services/java/mvnw.cmd -B -f services/java/pom.xml test` | 1 | 12 errors，Mockito MockMaker self-attach 失败 |
| 修复后 `services/java/mvnw.cmd -B -f services/java/pom.xml test` | 0 | Gateway 9/9，Business API 18/18，总计 27/27 通过 |
| 修复后 `services/java/mvnw.cmd -B -f services/java/pom.xml verify` | 0 | BUILD SUCCESS，27/27 通过 |

---

## 4. 综合回归与测试通过数量

| 检查 | 命令 | 退出码 | 通过数量 |
|---|---|---:|---|
| 备份生成与校验 | `powershell.exe -File scripts\db\backup-mysql.ps1`（两次） | 0 / 0 | 2 个唯一备份，SHA256 均匹配 |
| Web 检查入口 | `corepack pnpm check:web` | 0 | 2/2 测试，构建通过 |
| Java 默认测试 | `services/java/mvnw.cmd -B -f services/java/pom.xml test` | 0 | 27/27 测试 |
| Java verify | `services/java/mvnw.cmd -B -f services/java/pom.xml verify` | 0 | 27/27 测试 |
| Python | `uv run --frozen pytest`（核验阶段） | 0 | 13/13 测试 |
| OpenAPI | `corepack pnpm check:openapi`（核验阶段） | 0 | 契约有效 |
| 统一入口 | `corepack pnpm ci:check` | 1 | Web PASS；Java 被 JVM fork 原生内存问题阻断 |

---

## 5. 尚未解决的问题

### 5.1 统一入口仍受 Java fork 原生内存问题阻断

`corepack pnpm ci:check` 在 Windows Node → cmd.exe 子进程环境下启动 Maven 时，Surefire forked JVM 出现：

```text
The forked VM terminated without properly saying goodbye
Native memory allocation (mmap) failed to map ... bytes for Failed to commit metaspace / G1 virtual space
```

诊断证据：

- `services/java/*/target/surefire-reports/*-jvmRun1.dumpstream`
- `services/java/*/hs_err_pid*.log`

已尝试但未保留的临时方案：

- `-Xmx1g`
- `-Xmx512m -XX:+UseSerialGC`
- `-XX:MaxMetaspaceSize=256m -XX:CompressedClassSpaceSize=128m`
- `forkCount=0`（会导致 Spring 测试上下文加载失败，已回退）

最终保留的是最小且已验证有效的 Mockito self-attach 参数。该问题属于当前宿主环境下 Node/cmd 启动 Surefire fork 的原生内存限制，不是 pnpm 版本问题，也不是 Mockito 断言失败。

### 5.2 其他未解决问题

- 数据库恢复演练未执行，保持 BLOCKED。
- GitHub Actions 远端 CI 未验证（仓库仍无 commit/remote）。
- Docker 镜像构建、依赖/镜像安全扫描、构建产物与版本规范仍未纳入 CI。
- 宿主 Node 版本仍为 22.23.4，与项目锁定 24.19.0 不一致；本次未安装或升级 Node。
- 备份脚本生成的备份文件保留在 `backups/mysql/`，该目录被 `.gitignore` 忽略。

---

## 6. 影响评估

| 项目 | 结论 |
|---|---|
| 是否影响原有架构 | 否。服务边界、数据所有权、网络边界、技术栈均未改变 |
| 是否影响数据库数据 | 否。备份只读取数据库；未执行恢复、未创建/删除数据库、未删除 Volume |
| 是否影响 Secret 安全 | 否。Secret 仅在容器内读取；脚本不输出密码；失败信息不含密码 |
| 是否跳过测试或降低标准 | 否。所有原有测试项目保留，未删除 Mockito 测试 |
| 是否执行 Git 写操作 | 否。未 add / commit / push / reset / clean |

---

## 7. 修改文件清单

```text
scripts/db/backup-mysql.ps1
docs/07-DEV-ENVIRONMENT.md
package.json
apps/web/package.json
scripts/ci-check.mjs
services/java/pom.xml
docs/milestones/M0-first-batch-fix-report.md
```

测试产物与备份产物：

```text
backups/mysql/ielts_platform-20261205-130603.sql
backups/mysql/ielts_platform-20261205-130603.sql.sha256
backups/mysql/ielts_platform-20261205-130610.sql
backups/mysql/ielts_platform-20261205-130610.sql.sha256
apps/web/dist/                     # Web check 生产构建产物
services/java/*/target/            # Maven 常规构建/测试产物
```

本次诊断产生的临时文件已清理：

```text
tmp/backup-diagnostic.sql
tmp/backup-diagnostic.stderr
services/java/tmp/effective-pom.xml
services/java/*/hs_err_pid*.log
services/java/*/replay_pid*.log
```

**结论：三个指定问题均已按最小范围处理；备份与 Java 默认测试问题已完全验证通过；pnpm 版本调用问题已修复，但统一入口综合回归仍被独立的 Java fork 原生内存问题阻断。该阻断已如实记录，未伪造成功。**
