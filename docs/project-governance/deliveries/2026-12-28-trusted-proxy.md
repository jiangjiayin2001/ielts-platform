# T100 交付说明：可信代理与登录限流绕过（SEC-01）

- 日期：2026-12-28
- 分支：`fix/T100-trusted-proxy`（基于 `develop` 的 `3c86fb8`）
- 关联审计项：`docs/project-governance/audits/CODE_REVIEW_2026-12-28.md` SEC-01
- 状态：代码与测试完成，已暂存于 `fix/T100-trusted-proxy`，**未提交、未推送**

## 1. 问题

`ClientAddress.resolve()` 无条件取 `X-Forwarded-For` 的**第一个**值，nginx 用 `$proxy_add_x_forwarded_for` 保留客户端自带值再追加真实 IP。结果是：

- 客户端随便写 `X-Forwarded-For: 1.2.3.4`，服务端就认为来源是 `1.2.3.4`；
- 每换一个伪 IP 就获得一个全新的 IP 限流桶，跨账号扫号没有 IP 维度成本；
- `audit_logs.ip_address` / `ops_events` 的客户端 IP 同样可伪造，溯源失效。

## 2. 修复原理

1. **只信 socket 对端**：请求先看 `request.getRemoteAddr()`；对端不在可信 CIDR 内时，所有转发头一律忽略。
2. **可信链从右向左走**：对端可信才读 `X-Forwarded-For`，从最右跳点开始，跳过可信代理，返回第一个**不可信**跳点。客户端塞在最左边的伪值永远不是答案。
3. **`X-Real-IP` 仅作兜底**：只有对端可信且转发链为空才使用。
4. **不做 DNS**：只接受 IP 字面量（先做字符白名单再解析），伪头里的主机名直接被丢弃；链长超过 16 跳只保留最右 16 个。
5. **边缘覆盖写入**：nginx 改为 `proxy_set_header X-Forwarded-For $remote_addr;`，客户端自带的该头在入口即被丢弃。
6. **单一解析结果**：`ClientAddress` 仍保留原静态入口，但内部委托 Spring 管理的 `TrustedProxyResolver`，登录限流、审计日志、运维请求审计三处必然一致。
7. **可信网段收敛到 gateway 网络**：compose 固定 `backend-network` 为 `172.19.0.0/16` 并只信任该段（`APP_TRUSTED_PROXIES=172.19.0.0/16`）；Helm 默认 `10.244.0.0/16`（Kind/kindnet 默认 Pod CIDR）。不再使用 `172.16.0.0/12`、`10.0.0.0/8` 这类大网段。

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
| `services/java/business-api/src/main/resources/application.yml` | 新增 `app.security.trusted-proxies.cidrs`，默认 `127.0.0.1/32,::1/128` |
| `compose.yaml` | business-api 增加 `APP_TRUSTED_PROXIES`（默认 `172.19.0.0/16`）；`backend-network` 固定 `ipam` 子网 `172.19.0.0/16`，保证白名单与真实网段一致 |
| `infra/helm/ielts-platform/templates/business-api.yaml` | 注入 `APP_TRUSTED_PROXIES` |
| `infra/helm/ielts-platform/values.yaml` | 新增 `businessApi.trustedProxies`，默认 `10.244.0.0/16`（Kind） |
| `apps/web/nginx.conf` | `X-Forwarded-For $proxy_add_x_forwarded_for` → `$remote_addr`（覆盖） |
| `services/java/business-api/src/test/.../security/TrustedProxyResolverTest.java` | 新增 12 例 |
| `services/java/business-api/src/test/.../identity/api/AuthApiMockMvcTest.java` | 新增 3 例 + `performPostFrom` 辅助方法 |
| `docs/06-SECURITY.md` | §1 补「客户端 IP 只认 socket 对端」规则 |

未改：数据库、Flyway、JWT/refresh token、账号维度限流规则、其他模块业务代码。

## 4. 测试

- `TrustedProxyResolverTest` 12 例：不可信对端忽略伪造 XFF / `X-Real-IP`；可信对端取单跳；多级链取右侧真实跳点；全部可信时退化；非法跳点被丢弃且不解析主机名；无头回落对端；IPv6 回环；超长链截断；`denyAll`；非法 CIDR 启动失败。
- `AuthApiMockMvcTest` 新增 3 例：不可信对端伪造 XFF → 审计 IP 仍是 socket 对端；可信链 `1.2.3.4, 203.0.113.55` → 审计 IP 为 `203.0.113.55`；轮换伪造 IP 连续失败 → 第 10 次起 429。
- 全量 Java：`mvnw -o -B test` → **BUILD SUCCESS**，business-api **542**（原 527 + 15）、gateway **19**，合计 **561 例 0 失败**。
- `check:web` exit 0（nginx.conf 不参与前端构建，但同属 `apps/web`，一并跑）；`check:openapi` exit 0；`docker compose config -q` exit 0；`check-project` ERROR 0 / WARN 1（未提交改动，预期）。
- 启动兜底：`app.security.trusted-proxies.cidrs` 为空时启动打印 WARN（转发头被忽略、IP 桶退化为对端地址），避免生产误配后无人察觉。
- Helm 模板：本机未安装 `helm`，改用容器 `alpine/helm:3.16.3` 验证——`helm lint` 0 failed，`helm template` exit 0，`APP_TRUSTED_PROXIES` 默认渲染为 `"10.244.0.0/16"`，`--set businessApi.trustedProxies=10.1.0.0/16` 可正确覆盖。未在真实 Kind 集群上 `helm install` 验证。

## 5. 实机证据（compose，临时镜像 `m0-62`）

1. `POST /api/v1/auth/login` 带 `X-Forwarded-For: 1.2.3.4`、`X-Real-IP: 1.2.3.4` → 401；`audit_logs` 最新 `LOGIN` 记录 `ip_address=172.18.0.1`（host→nginx 的真实对端），伪造值未被采用。
2. 12 次登录，每次换 `198.51.100.N` 伪 IP → `1..8=401`，`9..12=429`（第 9 次起触发，因前一条探测已计入一次失败）。修复前每次轮换都会是新桶，永远不会 429。
3. 可信段收敛验证：仅设置 `APP_TRUSTED_PROXIES=172.19.0.0/16`（不含 nginx 的 `172.18.0.0/16`）时，伪造 `X-Forwarded-For: 9.9.9.9` 的登录审计仍记 `172.18.0.1`，说明 gateway 未追加自身地址、白名单只需覆盖 gateway 网络。
4. `nginx -t` 通过；与 nginx 相关的验证使用容器内热更新配置，验证后 web 容器配置已还原为 HEAD 版本。

## 6. 剩余风险

- **生产集群 Pod 网段需要确认**：Helm 默认 `10.244.0.0/16` 对应 Kind（kindnet）默认 Pod CIDR；换到 ACK 等集群必须改成实际 Pod 网段。配错（对端不在白名单）不会放宽安全边界，只会让所有用户共用一个 IP 桶（限流粒度退化）；配置为空则忽略一切转发头（安全）。
- **可信网段内的主机仍可伪造**：CIDR 白名单模型的固有边界。生产靠 NetworkPolicy（只有 api-gateway 能访问 business-api）收敛，compose 靠容器边界；compose 里 edge 网络只有 web 与 api-gateway 两个容器。
- **gateway 未做二次清洗**：实测 gateway 原样透传 `X-Forwarded-For`，因此清洗责任完全落在 nginx。若将来把 gateway 直接暴露，或前面再加一层 LB，必须在那一层覆盖写该头并同步扩展 `trustedProxies`。
- **`docs/06-SECURITY.md §2` 仍写「两类角色」**（与 OPS 冲突）属 DOC-05，不在 T100 范围。
