# VibeBoot AI 协作规范 (AGENTS.md)

本文件是所有 AI 编码助手（Antigravity / Cursor / Claude Code / Codex 等）在本仓库工作的**最高执行准则**。

---

## 1. 铁律与目录边界

1. **禁止修改冻结底座**：
   - `backend/src/main/java/io/vibeboot/core/**`（包含 `common`、`auth`、`system`）
   - `web/src/core/**`
   - `backend/src/main/resources/db/migration/V1__core_init.sql`
   - 正常新增业务模块时，**绝不要修改上述底座文件**。底座已提供登录、RBAC、数据权限、字典、审计日志、自动菜单注册和动态路由解析。
2. **业务唯一可写区域**：
   - 后端：`backend/src/main/java/io/vibeboot/modules/<biz>/`
   - 数据库迁移：`backend/src/main/resources/db/migration/V<N>__<desc>.sql`（只新增递增版本文件，禁止修改已存在的历史迁移脚本）
   - 前端：`web/src/modules/<biz>/`
3. **禁止跨模块直接耦合**：
   - `modules/foo` 禁止直接 import `modules/bar` 内的类（ArchUnit 会直接报错）。
4. **每个动作必须可验证**：
   - 完成改动后，必须运行 `.\scripts\verify.ps1`（若 Windows 策略受限则用 `powershell -ExecutionPolicy Bypass -File .\scripts\verify.ps1`）直到全部通过。

---

## 2. 后端新增业务切片规范（4 文件垂直切片）

所有新业务严格参照黄金范例 `backend/src/main/java/io/vibeboot/modules/sample/`，在 `io.vibeboot.modules.<biz>` 包下只创建 4 个核心文件（不要额外拆出无意义的 `Service` + `ServiceImpl` 双层）：

1. **`<Biz>Entity.java`**：
   - 若需要按部门/个人隔离数据，继承 `DataScopedEntity`；否则继承 `BaseEntity`。
   - 实体类使用 Lombok `@Getter @Setter`（**禁止在 JPA Entity 上使用 `@Data`**，防止 `equals/hashCode/toString` 引发懒加载或栈溢出）。
   - 类上必须加 `@SQLRestriction("deleted = false")` 以启用逻辑删除过滤。
   - 使用 `@Schema(description = "...")` 与 Jakarta Validation 注解（`@NotBlank`, `@NotNull`, `@DecimalMin` 等）。
2. **`<Biz>Repository.java`**：
   - 接口继承 `JpaRepository<XxxEntity, Long>, JpaSpecificationExecutor<XxxEntity>`。
3. **`<Biz>Controller.java`**：
   - 使用 `@RestController`、`@RequestMapping("/api/<biz>/<resources>")`、`@RequiredArgsConstructor`。
   - **所有 HTTP 接口方法必须显式标注 `@SaCheckPermission("...")`、`@SaCheckRole("...")` 或 `@Anonymous`**（ArchUnit 强制校验）。
   - **所有接口必须返回 `R<T>`（或文件下载返回 `ResponseEntity<?>`）**（ArchUnit 强制校验）。
   - 查询列表时通过 `dataScopeSpecs.forCurrentUser()` 叠加行级数据权限；查单条/改/删前调用 `dataScopeSpecs.assertAccessible(entity)`。
   - 写操作（新增/修改/删除）加上 `@AuditLog("动作描述")`。
4. **`<Biz>ModuleSpec.java`**：
   - 实现 `ModuleSpec` 接口并标注 `@Component`，声明模块编码、菜单标题、前端路由路径（如 `/modules/<biz>`）、前端组件路径（如 `modules/<biz>/<Biz>View`）、图标、排序号及权限码列表。
   - 应用启动时 `ModuleSpecSyncRunner` 会自动幂等写入 `sys_menu` 并授权给 `SUPER_ADMIN`。

### 数据库与 Flyway 规则
- 应用启用了 `spring.jpa.hibernate.ddl-auto=validate`，**实体字段与 Flyway SQL 必须严格一一对应**。
- SQL 必须同时兼容 **H2 (`MODE=MySQL`)** 与 **MySQL 8**：
  - 主键使用 `BIGINT AUTO_INCREMENT PRIMARY KEY`
  - 布尔字段使用 `BOOLEAN NOT NULL DEFAULT FALSE`
  - 时间字段使用 `TIMESTAMP`
  - 所有继承 `BaseEntity` 的表必须包含：`created_at`, `updated_at`, `created_by`, `updated_by`, `deleted`
  - 继承 `DataScopedEntity` 的表还必须包含：`dept_id`, `owner_id`

---

## 3. 前端新增页面规范（Vue 3 + TypeScript + Element Plus）

参照 `web/src/modules/sample/`：
1. 页面组件放在 `web/src/modules/<biz>/<Biz>View.vue`，名称需与后端 `ModuleSpec.component()` 完全一致（例如 `modules/sample/SampleOrderView`）。
2. 核心路由通过 `import.meta.glob('../{core/views,modules}/**/*.vue')` 自动按组件路径加载，**无需修改 `web/src/core/router/index.ts`**。
3. 按钮权限控制统一使用全局指令 `v-perm="'<biz>:<resource>:create'"`（默认置灰禁用；需隐藏时用 `v-perm.hide`）。
4. 使用 `web/src/core/api/http.ts` 导出的 `http` 实例发请求；如需同步后端最新 OpenAPI 类型，在后端运行状态下执行 `.\scripts\sync-api.ps1`。

---

## 4. 代码与数据库注释规范（强制要求）

1. **Java 代码**：
   - 所有类、接口、枚举、`record` 必须编写中文 Javadoc 类注释（说明职责与关键约束）。
   - 所有 `public` / `protected` 及核心内部方法必须编写中文 Javadoc 方法注释（说明用途及必要 `@param` / `@return`）。
   - Swagger `@Tag` / `@Operation` / `@Schema` 优先使用中文描述。
2. **前端代码（Vue 3 / TypeScript）**：
   - TS 文件顶部或 Vue 组件 `<script setup>` 顶部需使用注释说明模块或页面职责。
   - 导出的接口/类型字段、API 方法、Pinia Store 方法、工具函数及组件核心交互方法必须编写中文 JSDoc 注释。
3. **数据库表与字段（Flyway SQL）**：
   - 所有 `CREATE TABLE` 必须包含**表注释**（`COMMENT = '...'`）以及**每个字段的列注释**（`COMMENT '...'`），保证同时兼容 H2 `MODE=MySQL` 与 MySQL 8。
4. **配置文件（YAML）**：
   - `*.yml` / `*.yaml` 配置文件（包括后续 Phase 2 声明式数据集 YAML）需为关键配置项编写清晰的中文注释。

---

## 5. 声明式报表与 BI 扩展规范（Phase 2）

新增统计看板或导出报表时，**无需编写 Java Controller 和 Vue 页面**，只需：
1. 在 `backend/src/main/resources/bi/datasets/` 新增 `*.dataset.yml`（声明表/安全 SQL、维度、指标、筛选器及 `dataScope` 行级数据权限列）。
2. 在 `backend/src/main/resources/bi/dashboards/` 新增 `*.dashboard.json`（声明顶部筛选条与 12 栅格 `kpi`/`bar`/`line`/`pie`/`table` 组件）。
3. 启动时 `BiRegistry` 会自动进行 JSON Schema 校验，`BiMenuSyncRunner` 自动挂载到“数据分析”菜单，`SafeQueryEngine` 自动注入行级数据权限并防止 SQL 注入。

---

## 6. AI 硬性一致性红线（编写任何前后端代码前必读）

为避免不同模块出现“分页大小不统一、对齐混乱、直接返回 Entity、水平越权、SQL 不兼容”等漂移问题，**编写任何新代码前请先阅读总览索引 [docs/standards/INDEX.md](docs/standards/INDEX.md)**，并严格遵守五大专项规范：
- **Java 编码与安全规范**：[docs/standards/JAVA-STANDARD.md](docs/standards/JAVA-STANDARD.md)
- **前端与 UI 开发规范**：[docs/standards/UI-STANDARD.md](docs/standards/UI-STANDARD.md)
- **API 契约与文件安全规范**：[docs/standards/API-STANDARD.md](docs/standards/API-STANDARD.md)
- **数据库建模与 Flyway 规范**：[docs/standards/DB-STANDARD.md](docs/standards/DB-STANDARD.md)
- **声明式报表与 BI 规范**：[docs/standards/BI-STANDARD.md](docs/standards/BI-STANDARD.md)

**高频强制约束速查**：
1. **统一分页与排序**：所有列表默认 `page = 1, size = 10`，前端分页挡位 `[10, 20, 50, 100]`，服务端单页上限 `size <= 100`；默认排序 `order_no ASC` → 业务时间 `DESC` → `created_at DESC` → `id DESC` 兜底。
2. **UI、三态与防连点**：查询区标题 `查询条件`、列表区标题 `数据列表`；所有标签左对齐且**禁止冒号**，表单必填 `*` 号置于标签右侧（`require-asterisk-position="right"`）；定长字段（日期 `110px`/时间 `170px`/状态）与操作列居中，数值右对齐，文本左对齐；按钮带 `:loading` 防连点、危险操作二次确认、空值显示 `-`、弹窗支持 `ESC` 关闭；**禁止引用外部 CDN 与使用 `v-html`**。
3. **API、Entity 隔离与数据库跨库兼容**：REST 路径 `/api/<module>/<resources>`，纯日期统一 `yyyy-MM-dd`、时间统一 `yyyy-MM-dd HH:mm:ss`（严禁输出带 `T` 或纳秒的 ISO 字符串）；Controller **禁止直接暴露 JPA Entity**；金额用 `BigDecimal` + `DECIMAL(18,2)`；禁用 `java.sql.Date/Time/Timestamp` 及单数据库私有 SQL 函数。
4. **控制层、事务与安全编码**：`@RequestMapping`/`@GetMapping` 等必须填写 `name`；只读标 `@Transactional(readOnly = true)`、慢 IO 不入事务；禁拼 SQL；禁信前端传入 `userId`/`deptId`；新模块必配 4 项基线测试（401/CRUD/403/400）；类、字段与方法强制中文 Javadoc。

---

## 7. 详细 SOP 参考

- 工程规范总览索引：`docs/standards/INDEX.md`
- 新增业务模块：`ai/skills/new-module.md`
- 新增声明式 BI 看板/报表：`ai/skills/new-bi-dashboard.md`
- 数据库表结构变更：`ai/skills/db-migration.md`
- 报表与 BI 协议：`schemas/dataset.schema.json`、`schemas/dashboard.schema.json`
