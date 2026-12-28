# T100 交付说明：可信代理与登录限流绕过（SEC-01）

- 日期：2026-12-28
- 分支：`fix/T100-trusted-proxy`（基于 `develop` 的 `3c86fb8`）
- PR：https://github.com/jiangjiayin2001/ielts-platform/pull/51 （目标分支 `develop`）
- 提交（均已推送）：`10e89c0` 首版实现 → `8cba0f8` T100-R1/R2 → 本轮 Helm 收尾提交（以 PR 最新 HEAD 为准）
- 关联审计项：`docs/project-governance/audits/CODE_REVIEW_2026-12-28.md` SEC-01
- 状态：**PR 未合并**，等待人工终审；真实 Kind 集群尚未 `helm install` 验证

## 1. 问题

`ClientAddress.resolve()` 无条件取 `X-Forwarded-For` 的**第一个**值，nginx 用 `$proxy_add_x_forwarded_for` 保留客户端自带值再追加真实 IP。结果是：

- 客户端随便写 `X-Forwarded-For: 1.2.3.4`，服务端就认为来源是 `1.2.3.4`；
- 每换一个伪 IP 就获得一个全新的 IP 限流桶，跨账号扫号没有 IP 维度成本；
- `audit_logs.ip_address` / `ops_events` 的客户端 IP 同样可伪造，溯源失效。

## 2. 修复原理

1. **只信 socket 对端**：请求先看 `request.getRemoteAddr()`；对端不在可信 CIDR 内时，所有转发头一律忽略。
2. **可信链从右向左走**：对端可信才读 `X-Forwarded-For`，从最右跳点开始，跳过可信代理，返回第一个**不可信**跳点。客户端塞在最左边的伪值永远不是答案。
3. **`X-Real-IP` 仅作兜底**：只有对端可信且转发链为空才使用。
4. **不做 DNS（彻底移除名称服务）**：转发头与 CIDR 只用自写的字面量解析器——IPv4 严格四段十进制（0–255、无前导零、无正负号），IPv6 按「八组十六进制 + 至多一个 `::` 压缩 + 可选点分 IPv4 尾段」规则解析；解析过程不调用 `InetAddress.getByName()`，只用 `getByAddress(byte[])` 做格式化。`dead.beef`、`example.com`、`1.2.3`、`256.1.1.1`、`::gggg` 等一律判为非法并丢弃；链长超过 16 跳只保留最右 16 个。
5. **边缘覆盖写入**：nginx 改为 `proxy_set_header X-Forwarded-For $remote_addr;`，客户端自带的该头在入口即被丢弃。
6. **单一解析结果**：`ClientAddress` 仍保留原静态入口，但内部委托 Spring 管理的 `TrustedProxyResolver`，登录限流、审计日志、运维请求审计三处必然一致。
7. **配置缺失不再静默降级**：`cidrs` 在 `application.yml` 中默认留空。`app.environment` 为 `development/dev/local/test` 时退化为「只信任回环」并打 WARN；其他环境（`production`、`staging`、任意自定义值）直接抛 `IllegalStateException` 拒绝启动，提示去设置 `APP_TRUSTED_PROXIES` / `businessApi.trustedProxies`。compose 与 Helm 始终显式注入，因此只有真正漏配才会触发。
8. **可信网段收敛到 gateway 网络**：compose 固定 `backend-network` 为 `172.19.0.0/16` 并只信任该段（`APP_TRUSTED_PROXIES=172.19.0.0/16`）；Helm 侧不留默认值：`values.yaml` 的 `businessApi.trustedProxies` 默认空，模板按 `config.appEnv` 决策（development 用 Kind 的 `10.244.0.0/16`，staging/production 缺配置直接渲染失败）。不再使用 `172.16.0.0/12`、`10.0.0.0/8` 这类大网段。

## 2.1 三段 X-Forwarded-For 的实际传递关系（实测）

| 段 | 行为 | 证据 |
|---|---|---|
| client → nginx | nginx 覆盖写入 `X-Forwarded-For: <客户端地址>`，客户端自带值被丢弃 | 容器内 `default.conf` 已是 `X-Forwarded-For $remote_addr`；`nginx -t` 通过 |
| nginx → gateway | gateway **原样透传**，不追加自身地址 | 把可信段设成只含 gateway 网络（`172.19.0.0/16`）后，审计记录仍是真实客户端 `172.18.0.1`；若 gateway 追加了 nginx 地址（`172.18.0.3`），按右向左规则会得到 `172.18.0.3` |
| gateway → business-api | business-api 的 `getRemoteAddr()` 是 **api-gateway 容器**（`backend-network` 上的 `172.19.0.2`），只有它命中白名单才解析 XFF | `docker inspect` 网络地址 + 上述审计结果 |

结论：只需要信任「gateway 所在网络」，**不需要**信任 nginx 的 edge 网络，也不需要任何大网段。

## 3. 改动文件

| 文件 | 改动 |
|---|---|
| `services/java/business-api/.../identity/security/TrustedProxyProperties.java` | 新增，`app.security.trusted-proxies.cidrs` 类型化绑定 |
| `services/java/business-api/.../identity/security/TrustedProxyResolver.java` | 新增，CIDR 匹配 + 右向左解析 + 启动时安装到 `ClientAddress` |
| `services/java/business-api/.../identity/api/ClientAddress.java` | 改为委托解析器，默认「不信任任何代理」 |
| `services/java/business-api/src/main/resources/application.yml` | 新增 `app.security.trusted-proxies.cidrs`，默认留空（本地回环兜底 / 其他环境启动失败） |
| `compose.yaml` | business-api 增加 `APP_TRUSTED_PROXIES`（默认 `172.19.0.0/16`）；`backend-network` 固定 `ipam` 子网 `172.19.0.0/16`，保证白名单与真实网段一致 |
| `infra/helm/ielts-platform/templates/business-api.yaml` | `APP_TRUSTED_PROXIES` 改由 helper 渲染 |
| `apps/web/nginx.conf` | `X-Forwarded-For $proxy_add_x_forwarded_for` → `$remote_addr`（覆盖） |
| `services/java/business-api/src/test/.../security/TrustedProxyResolverTest.java` | 新增 21 例（解析算法 + 严格字面量 + 启动策略） |
| `services/java/business-api/src/test/.../identity/api/AuthApiMockMvcTest.java` | 新增 3 例 + `performPostFrom` 辅助方法 |
| `docs/06-SECURITY.md` | §1 补「客户端 IP 只认 socket 对端」规则 |

未改：数据库、Flyway、JWT/refresh token、账号维度限流规则、其他模块业务代码。

## 4. 测试

- `TrustedProxyResolverTest` 21 例：不可信对端忽略伪造 XFF / `X-Real-IP`；可信对端取单跳；多级链取右侧真实跳点；全部可信时退化；非法跳点被丢弃；无头回落对端；IPv6 回环；超长链截断；`denyAll`；非法 CIDR 启动失败；**新增**：`dead.beef`/`cafe.beef`/`example.com`/`localhost` 判非法、格式错误 IPv4（三段、五段、256、前导零、负数、带端口、`0x` 前缀）、非法 IPv6（非十六进制、九组、双 `::`、五字符组、`::` 压缩零组、IPv4 尾段非法）、合法字面量保持规范形式、主机名跳点被丢弃、主机名链回落对端、CIDR 也必须是字面量、`production`/`staging` 缺配置启动失败、`development` 缺配置回落回环。
- `AuthApiMockMvcTest` 新增 3 例：不可信对端伪造 XFF → 审计 IP 仍是 socket 对端；可信链 `1.2.3.4, 203.0.113.55` → 审计 IP 为 `203.0.113.55`；轮换伪造 IP 连续失败 → 第 10 次起 429。
- 全量 Java：`mvnw -o -B test` → **BUILD SUCCESS**，business-api **551**（原 527 + 15 + 新增 9）、gateway **19**，合计 **570 例 0 失败**。
- `check:web` exit 0（nginx.conf 不参与前端构建，但同属 `apps/web`，一并跑）；`check:openapi` exit 0；`docker compose config -q` exit 0；`check-project` ERROR 0 / WARN 1（工作区未提交改动，提交后归零）。
- 启动策略：`cidrs` 为空时，本地环境打 WARN 并退化为只信任回环；非本地环境直接启动失败（有单测覆盖，`NonDevelopmentCorsDisabledTest` 以 `production` + 显式 CIDR 正常启动作为反证）。
- Helm 渲染矩阵（`infra/helm/tests/trusted-proxies-check.sh`，容器 `alpine/helm:3.16.3`，**5/5 通过**）：`helm lint` 通过；development 未配置 → 渲染 `"10.244.0.0/16"`；production + 显式 `172.20.0.0/16` → 渲染该值；production 未配置 → 渲染失败且报 `businessApi.trustedProxies must be set explicitly`；staging 未配置 → 同样失败。未在真实 Kind 集群上 `helm install` 验证。

## 5. 实机证据（compose，临时镜像 `m0-62`）

1. `POST /api/v1/auth/login` 带 `X-Forwarded-For: 1.2.3.4`、`X-Real-IP: 1.2.3.4` → 401；`audit_logs` 最新 `LOGIN` 记录 `ip_address=172.18.0.1`（host→nginx 的真实对端），伪造值未被采用。
2. 12 次登录，每次换 `198.51.100.N` 伪 IP → `1..8=401`，`9..12=429`（第 9 次起触发，因前一条探测已计入一次失败）。修复前每次轮换都会是新桶，永远不会 429。
3. 可信段收敛验证：仅设置 `APP_TRUSTED_PROXIES=172.19.0.0/16`（不含 nginx 的 `172.18.0.0/16`）时，伪造 `X-Forwarded-For: 9.9.9.9` 的登录审计仍记 `172.18.0.1`，说明 gateway 未追加自身地址、白名单只需覆盖 gateway 网络。
4. `nginx -t` 通过；与 nginx 相关的验证使用容器内热更新配置，验证后 web 容器配置已还原为 HEAD 版本。

## 6. 剩余风险

- **生产集群 Pod 网段需要确认**：`10.244.0.0/16` 只是 development 的 Kind 回退值，staging/production 必须显式 `--set businessApi.trustedProxies=<实际 Pod CIDR>`，否则 `helm template` 直接失败。配错（对端不在白名单）不会放宽安全边界，只会让所有用户共用一个 IP 桶（限流粒度退化）。
- **启动策略改变了本地启动方式**：以 `APP_ENV=staging` 之类非本地环境启动、又没有给 `APP_TRUSTED_PROXIES` 时，business-api 现在会拒绝启动（这是刻意行为，不再静默降级）；本地开发仍可零配置启动，自动只信任回环。
- **严格字面量解析的兼容面**：IPv4 拒绝前导零（`01.2.3.4`）、IPv6 拒绝 `::` 压缩零组与带 zone 之外的非常规写法；若有上游代理以非常规写法注入地址，会被判非法并丢弃，表现为退化为对端地址而非报错。
- **可信网段内的主机仍可伪造**：CIDR 白名单模型的固有边界。生产靠 NetworkPolicy（只有 api-gateway 能访问 business-api）收敛，compose 靠容器边界；compose 里 edge 网络只有 web 与 api-gateway 两个容器。
- **gateway 未做二次清洗**：实测 gateway 原样透传 `X-Forwarded-For`，因此清洗责任完全落在 nginx。若将来把 gateway 直接暴露，或前面再加一层 LB，必须在那一层覆盖写该头并同步扩展 `trustedProxies`。
- **`docs/06-SECURITY.md §2` 仍写「两类角色」**（与 OPS 冲突）属 DOC-05，不在 T100 范围。
