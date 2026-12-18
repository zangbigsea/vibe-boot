# VibeBoot 声明式报表与 BI 配置规范

> 本规范用于约束使用 `*.dataset.yml` 与 `*.dashboard.json` 扩展统计看板与可导出报表时，在权限隔离、指标口径、图表选型与查询性能上保持一致。

---

## 1. 命名与权限规范

1. **数据集（`*.dataset.yml`）**：
   - 文件名与 `code` 保持一致，格式 `<biz>_<topic>`（如 `sales_summary.dataset.yml`）。
   - `permission` 严格采用三段式：`bi:<biz>:view`（如 `bi:sales:view`）。
   - 必须为数据集关键节点编写中文注释，维度与指标 `label` 必须使用清晰中文业务名称。
2. **看板（`*.dashboard.json`）**：
   - 文件名与 `code` 保持一致（如 `sales_overview.dashboard.json`）。
   - 必须配置顶部 `$schema` 引用以获得编辑器与校验护栏支持。

---

## 2. 数据权限与 SQL 安全红线

1. **行级数据权限默认开启**：
   - 所有业务数据集默认配置 `dataScope.enabled: true` 并正确映射 `deptColumn`（默认 `dept_id`）与 `userColumn`（默认 `owner_id`）。
   - 如某全局汇总看板确实需要全员可见（关闭 `dataScope`），必须在 YAML 顶部通过中文注释说明业务依据，并配以收紧的专属角色权限码。
2. **数据源安全边界**：
   - 优先使用 `source.type: table`（零 SQL 注入风险，引擎自动附加 `deleted = false` 与白名单列校验）。
   - 仅当多表关联无法避免时使用 `source.type: safe_sql`：
     - 仅允许单条只读 `SELECT` 语句（由 JSqlParser AST 强制校验）。
     - **严禁使用 `SELECT *`**，必须显式列出所需字段，且必须在 SQL 中自行过滤 `deleted = false`。
     - 严禁关联或读取 `sys_user`、`sys_role`、`sys_audit_log` 等敏感系统表。

---

## 3. 指标口径与展示格式统一

1. **格式映射标准**：
   - 金额类指标：`format: currency_cny`（统一 `¥` 千分位 2 位小数）。
   - 数量/笔数类指标：`format: integer`（整数千分位）。
   - 百分比/转化率类指标：`format: percent`。
   - 常规小数：`format: number`。
2. **口径单一事实来源**：所有指标聚合公式（`SUM` / `COUNT` / `AVG` / `MIN` / `MAX`）统一沉淀在后端 Dataset 定义中，**禁止前端拿到明细行后再自行做二次汇总计算**，确保页面展示与 Excel 导出数据 100% 一致。

---

## 4. 看板布局节制与性能保护

1. **推荐黄金结构**：单张看板建议控制在 **1 行 KPI 卡片（3~4 张）+ 2~4 张核心图表 + 1 张可导出明细报表**，避免在单一看板内堆砌过多组件引发并发慢查询。
2. **图表选型原则**：
   - 趋势变化（按日/月/年）：使用 `line`（折线图）。
   - 分类对比（大区/部门/品类）：使用 `bar`（柱状图），分类过多时控制展示粒度。
   - 占比分布（状态/结构，建议 ≤ 6 项）：使用 `pie`（饼图）。
   - 精确数值核对与下载：使用 `table` 并设置 `exportable: true`。
3. **查询与校验兜底**：
   - `table` 组件受后端 2000 行上限保护，超大明细请配合顶部 `globalFilters`（尤其是日期区间筛选）使用。
   - 新增或修改任何 BI 配置后，必须运行 `BiSchemaGuardrailTest`（包含在 `scripts/verify.ps1` 中），确保 Schema 校验通过且在 H2 上真实试跑无报错。
