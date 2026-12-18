# Skill: 新增声明式报表与 BI 看板 (New BI Dashboard)

> 适用场景：用户要求新增统计看板、经营分析图表或可导出 Excel 的明细/汇总报表（无需手写 Controller 或图表页面）。

## 执行步骤

### 第 1 步：创建数据集定义 (`*.dataset.yml`)
在 `backend/src/main/resources/bi/datasets/` 下新建 `<name>.dataset.yml`，参考 [sales_summary.dataset.yml](../../backend/src/main/resources/bi/datasets/sales_summary.dataset.yml) 与 [dataset.schema.json](../../schemas/dataset.schema.json)：
1. 指定唯一 `code`、中文 `name`、权限码 `permission`（三段式，如 `bi:asset:view`）。
2. 若需行级数据权限隔离，开启 `dataScope.enabled: true` 并配置 `deptColumn` 与 `userColumn`。
3. `source` 优先使用 `type: table`；如需多表关联，可使用 `type: safe_sql`（仅允许单条只读 `SELECT` 且禁止读取 `sys_user` 等敏感表）。
4. 声明 `dimensions`（分析维度，自定义表达式需兼容 H2 与 MySQL 8）、`metrics`（聚合指标 `SUM/COUNT/AVG/MIN/MAX`）与 `filters`（筛选器）。
5. 为配置文件编写清晰的中文注释。

### 第 2 步：创建看板/报表定义 (`*.dashboard.json`)
在 `backend/src/main/resources/bi/dashboards/` 下新建 `<name>.dashboard.json`，参考 [sales_overview.dashboard.json](../../backend/src/main/resources/bi/dashboards/sales_overview.dashboard.json) 与 [dashboard.schema.json](../../schemas/dashboard.schema.json)：
1. 配置 `code`、中文 `title`、权限码 `permission` 及 `menu` 排序与图标。
2. 配置顶部 `globalFilters`（如 `date_range`、`select` + `dictType`、`text`）。
3. 编排 `widgets`（12 栅格 `colSpan`）：支持 `kpi`、`bar`、`line`、`pie`、`table`（设置 `exportable: true` 即自动获得流式 `.xlsx` 导出按钮）。

### 第 3 步：验证闭环
- 在仓库根目录运行 `powershell -ExecutionPolicy Bypass -File .\scripts\verify.ps1`。
- `BiSchemaGuardrailTest` 会自动校验所有数据集 YAML 与看板 JSON 的 Schema 合法性、字段引用完整性，并在 H2 数据库上逐一试跑全部组件 SQL。
- 应用启动时 `BiMenuSyncRunner` 会自动将看板注册到“数据分析”菜单下，无需修改任何前端路由或 Java 代码。
