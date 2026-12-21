# VibeBoot 低代码报表与 BI 配置规范

> 本规范用于约束低代码 BI 平台中**数据集、独立报表与可视化看板**在权限隔离、指标口径、图表选型与查询性能上保持一致。

---

## 1. 命名与权限规范

1. **数据集（`bi_dataset`）**：
   - 编码 `code` 采用全小写字母、数字与下划线（如 `sales_summary`），一旦创建不可变更编码。
   - `permission` 严格采用三段式：`bi:<biz>:view` 或 `bi:<biz>:query`。
   - 所有维度与指标的中文 `label` 必须清晰准确，日期型字段建议指定 `primaryDateField` 以启用自动同环比推算。
2. **报表与看板（`bi_report` / `bi_dashboard`）**：
   - 维护草稿（`DRAFT`）与已发布（`PUBLISHED`）双态，每次发布自动生成递增版本快照（`bi_publish_version`）。

---

## 2. 数据权限与 SQL 安全红线

1. **行级数据权限默认开启**：
   - 所有业务数据集默认配置 `dataScopeEnabled = true` 并正确映射 `deptColumn`（默认 `dept_id`）与 `userColumn`（默认 `owner_id`）。
   - 如某全局汇总分析确实需要全员可见（关闭 `dataScope`），需配合收紧的专属角色权限码。
2. **数据源安全边界**：
   - 仅允许查询当前系统主库业务表/视图，**严禁访问 `sys_*`、`bi_*`、`flyway_*` 等系统与配置表**。
   - 优先使用 `table` 模式（零 SQL 注入风险，引擎自动识别 `deleted` 列并附加 `deleted = false`）。
   - 多表关联时使用 `safe_sql` 模式：仅允许单条只读 `SELECT`（由 JSqlParser AST 强制校验），严禁使用 SQL 注释符与 `SELECT *`，动态条件必须通过命名参数 `:paramName` 预编译绑定。

---

## 3. 指标口径、衍生公式与展示格式统一

1. **格式映射标准**：
   - 金额类指标：`currency_cny`（统一 `¥` 千分位 2 位小数）。
   - 数量/笔数类指标：`integer`（整数千分位）。
   - 百分比/转化率类指标：`percent`。
   - 常规小数：`number`。
2. **口径单一事实来源**：
   - 所有聚合公式（`SUM` / `COUNT` / `COUNT_DISTINCT` / `AVG` / `MIN` / `MAX` + 结构化条件聚合）与四则衍生公式（`DerivedMetricEvaluator` 自动防除零）统一沉淀在后端数据集定义与 `SafeQueryEngine` 中，**禁止前端拿到明细行后再自行做二次汇总计算**。

---

## 4. 看板布局与性能保护

1. **推荐结构**：单张看板建议控制在 **1 行 KPI 卡片（3~4 张）+ 2~4 张核心图表 + 1 张可导出明细报表**。
2. **查询上限与护栏**：
   - 数据集在线试跑上限 20 行；看板表格组件受后端 2000 行上限保护，超大明细请配合顶部 `globalFilters` 使用。
   - 每次修改 BI 引擎或演示初始化配置后，必须运行 `BiSchemaGuardrailTest`（包含在 `scripts/verify.ps1` 中），确保 H2 真实试跑全部通过。
