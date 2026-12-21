# VibeBoot 数据库建模、索引与 Flyway 演进规范

> 本规范用于保障业务模块建表风格一致、跨数据库兼容（H2 开发零配置 / MySQL 8 与 PostgreSQL 生产），并确保团队协作及 AI 改表时零破坏演进。

---

## 1. 表命名与标准字段规范

1. **表名前缀规范**：
   - 底座核心表：`sys_*`（如 `sys_user`、`sys_role`，冻结禁止业务模块改动）。
   - 业务扩展表：`biz_<module>_<entity>`（如 `biz_sample_order`、`biz_crm_follow`，全小写下划线）。
2. **主键与必备审计列**：
   - 所有业务表统一使用代理自增主键 `id BIGINT AUTO_INCREMENT PRIMARY KEY`。
   - 继承 `BaseEntity` 的表必须包含：
     - `created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP`
     - `updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP`
     - `created_by BIGINT`
     - `updated_by BIGINT`
     - `deleted BOOLEAN NOT NULL DEFAULT FALSE`
   - 继承 `DataScopedEntity`（需按部门/个人数据权限隔离）的表还必须包含：
     - `dept_id BIGINT`
     - `owner_id BIGINT`
3. **强制中文注释**：每张表末尾必须写 `COMMENT = '...'`，每个字段必须写 `COMMENT '...'`。

---

## 2. 跨数据库兼容类型与 SQL 约束

> VibeBoot 本地开发默认运行在 H2（`MODE=MySQL`），生产切换至 MySQL 8 / PostgreSQL，因此 Flyway DDL 与原生查询必须保持跨库兼容：

1. **标准字段类型对照**：
   - 主键与外键引用：`BIGINT`
   - 金额与精确数值：`DECIMAL(18, 2)`（**严禁使用 `FLOAT` / `DOUBLE` 存储金额**）
   - 字典值 / 状态编码：`VARCHAR(32)`
   - 常规名称 / 编号：`VARCHAR(64)` 或 `VARCHAR(100)`
   - 备注 / 长文本：`VARCHAR(255)` / `VARCHAR(500)` / `TEXT`
   - 布尔标记：`BOOLEAN NOT NULL DEFAULT FALSE`
   - 日期 / 时间：`DATE` / `TIMESTAMP`
2. **禁止使用私有 SQL 函数**：
   - 严禁在 Flyway SQL 或 BI 表达式中使用单一数据库私有函数（如 MySQL 独有的 `DATE_FORMAT`、Oracle 独有的 `NVL`）。
   - 跨库字符截取等表达式优先采用标准 SQL（如 `SUBSTRING(CAST(order_date AS CHAR(32)), 1, 7)`）。

---

## 3. 索引设计与逻辑删除唯一键

1. **必建索引字段**：
   - 逻辑删除表的常用检索字段与数据权限过滤列建议建立索引：`dept_id`、`owner_id`、`status`、高频业务日期列（如 `order_date`）。
   - 联合索引遵循**最左前缀原则**，把区分度高、高频等值匹配的列放前面。
2. **查询性能红线**：
   - 严禁在 `WHERE` 条件的索引列上套用函数或表达式运算（导致索引失效，如 `WHERE YEAR(order_date) = 2026` 应改为区间 `order_date >= '2026-01-01' AND order_date <= '2026-12-31'`）。
3. **软删除与唯一键冲突处理**：
   - 若业务编码允许在逻辑删除后被重新创建，不可仅对 `(biz_code)` 建裸 `UNIQUE`（否则删除后无法再新建同名编码）；可结合逻辑删除标记或删除时间戳构建组合唯一键，或在业务创建前显式检查有效记录并在软删除时对原编码追加归档后缀。

---

## 4. Flyway 零破坏演进规范

1. **历史版本不可变**：已提交或执行过的 `V<N>__*.sql` **绝对禁止修改**，每次变更必须新增递增版本号 `V<N+1>__<desc>.sql`。
2. **向后兼容变更（Expand & Contract）**：
   - 为已有表新增 `NOT NULL` 字段时，**必须提供 `DEFAULT` 值**，或先加可空列、回填历史数据后再加非空约束。
   - 禁止在未同步清理 JPA Entity 属性前直接 `DROP COLUMN` / `DROP TABLE`（本项目启用 `ddl-auto: validate`，启动即报错）。
3. **禁止在迁移脚本中夹带生产脏数据**：核心演示种子数据与结构脚本边界清晰，确保重复初始化幂等可预测。
