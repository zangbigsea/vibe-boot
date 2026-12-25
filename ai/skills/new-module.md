# Skill: 新增业务垂直切片模块 (New Module)

> 适用场景：用户要求新增一个业务功能（如“客户管理”、“资产台账”、“采购申请”等）。
> 开始编码前，请先确认遵守 [UI 统一规范](../../docs/standards/UI-STANDARD.md) 与 [Java 编码规范](../../docs/standards/JAVA-STANDARD.md)。

## 执行步骤

### 第 1 步：确定模块标识与字段
- 模块短名称 `<biz>`：全小写字母（如 `asset`、`customer`）。
- 资源名 `<resource>`：如 `asset`、`order`。
- 权限前缀：`<biz>:<resource>:`（例如 `asset:item:list` / `create` / `update` / `delete`）。
- 判断是否需要数据权限（部门/个人可见性隔离）：若需要，实体继承 `DataScopedEntity`；否则继承 `BaseEntity`。

### 第 2 步：新增 Flyway 迁移脚本
1. 查看 `backend/src/main/resources/db/migration/` 中最大版本号 `V<k>`。
2. 新建 `V<k+1>__<biz>_init.sql`。
3. 表名建议 `biz_<biz>`，必须包含基类审计列（`created_at`, `updated_at`, `created_by`, `updated_by`, `deleted`）及（若继承 `DataScopedEntity`）`dept_id`, `owner_id`。
4. 编写兼容 H2 `MODE=MySQL` 与 MySQL 8 的 SQL（`BIGINT AUTO_INCREMENT PRIMARY KEY`、`BOOLEAN NOT NULL DEFAULT FALSE`），且**每个字段必须写 `COMMENT '...'`、表末尾必须写 `COMMENT = '...'`**。

### 第 3 步：创建后端 4 文件垂直切片
在 `backend/src/main/java/io/vibeboot/modules/<biz>/` 下创建（严禁修改 `core/`），并遵循**中文 Javadoc 类注释与方法注释**规范：
1. `<Biz>Entity.java`：使用 `@Getter @Setter`（禁止 `@Data`）、`@SQLRestriction("deleted = false")`、Jakarta Validation 校验注解。
2. `<Biz>Repository.java`：继承 `JpaRepository<..., Long>, JpaSpecificationExecutor<...>`。
3. `<Biz>Controller.java`：
   - 所有接口标注 `@SaCheckPermission(...)`。
   - 返回值统一为 `R<T>`。
   - 查询列表结合 `dataScopeSpecs.forCurrentUser()`，详情/更新/删除前调用 `dataScopeSpecs.assertAccessible(entity)`。
   - 新增/修改/删除方法标注 `@AuditLog("...")`。
4. `<Biz>ModuleSpec.java`：实现 `ModuleSpec`，注册菜单标题、路由 `/modules/<biz>`、组件 `modules/<biz>/<Biz>View`、图标和权限集合。

### 第 4 步：创建前端页面
在 `web/src/modules/<biz>/` 下创建，并为 API 类型、接口函数和组件交互方法编写**中文注释**：
1. `api.ts`：定义 TypeScript 类型并封装调用 `http`。
2. `<Biz>View.vue`：使用 Element Plus 搭建筛选栏、表格、分页与新增/编辑弹窗，操作按钮使用 `v-perm` 指令控制。

### 第 5 步：可复用底座能力速查（禁止重复造轮子）
- **统一安全文件服务**：`io.vibeboot.core.file`（`/api/files/upload`、`/api/files/{id}/download`，支持 `bizType` / `bizId` 绑定、扩展名白名单、魔数校验、防路径穿越与 SHA-256 摘要）；前端直接复用 `web/src/core/components/VbFileUpload.vue` 与 `web/src/core/api/file.ts`。
- **通用业务 Excel 导入/导出**：直接注入 `io.vibeboot.core.excel.BusinessExcelService`，配合 `ExcelColumn` 与 `ExcelImportResult` 实现模板导出、带行号错误明细的批量导入及防公式注入流式导出（完整范例见 `SampleOrderController`）。
- **动态系统参数**：后端注入 `io.vibeboot.core.system.service.SysConfigService`（`getString` / `getInt` / `getBoolean`，带 Caffeine 缓存与类型校验）；前端站点展示信息读取 `useSiteStore`（`web/src/core/stores/site.ts`）。
- **4 项基线集成测试**：参照 `backend/src/test/java/io/vibeboot/modules/sample/SampleOrderControllerTest.java`，为新模块补充 401（未登录）、CRUD（正常流）、403（越权）与 400（参数校验失败）测试。

### 第 6 步：规范自查与验证闭环
- **后端自查**：确认 Controller 返回专用 `*VO` 而非直接暴露 Entity、`size` 默认 `10` 且限制 `<= 100`、`@GetMapping` 等已填 `name` 属性、金额用 `BigDecimal`、日期用 `LocalDate`/`LocalDateTime`、类与方法均含中文 Javadoc。
- **前端自查**：确认查询/表单/详情标签无冒号、默认每页 `10` 条且挡位 `[10, 20, 50, 100]`、定长/操作列居中、数值右对齐、文本左对齐、行内操作按钮不超过 2 个、无外部 CDN 引用。
- 在仓库根目录执行 `powershell -ExecutionPolicy Bypass -File .\scripts\verify.ps1`。
- 若 ArchUnit 或 Hibernate `ddl-auto: validate` 报错，根据错误提示修复后重跑，直到全部通过。
