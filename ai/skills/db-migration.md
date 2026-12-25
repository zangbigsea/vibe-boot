# Skill: 安全修改数据库表结构 (DB Migration)

> 适用场景：为已有业务模块增加/修改字段，或新增业务表。

## 铁律

1. **禁止修改已执行过的历史 Flyway 文件**（如 `V1__core_init.sql`、`V2__sample_init.sql`、`V3__sys_config_init.sql`、`V4__login_log_and_session_menus.sql`），修改历史文件会导致 Flyway Checksum 校验失败无法启动。
2. 每次结构变更必须新建递增版本脚本：`backend/src/main/resources/db/migration/V<N+1>__<meaningful_name>.sql`。
3. 本项目启用了 `spring.jpa.hibernate.ddl-auto=validate`，**SQL 列名、类型与 Entity 字段必须严格匹配**。
4. **表与字段注释强制要求**：新建或新增列时必须使用中文 `COMMENT '...'` 写明字段含义，建表语句末尾写明 `COMMENT = '...'`。
5. **同表查询插入菜单规范**：向 `sys_menu` 插入子菜单或按钮时，统一使用派生表写法避免 MySQL 1093（不能在 `INSERT/UPDATE` 目标表中直接子查询）：
   ```sql
   INSERT INTO sys_menu (parent_id, code, title, type, route_path, component, icon, perm_code, order_no, visible)
   SELECT p.id, 'system_demo', '示例菜单', 'MENU', '/system/demo', 'core/views/system/DemoView', 'Document', 'system:demo:list', 11, TRUE
   FROM (SELECT id FROM sys_menu WHERE code = 'system') p;
   ```

示例：
```sql
CREATE TABLE biz_demo (
    id BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '主键ID',
    name VARCHAR(100) NOT NULL COMMENT '名称',
    deleted BOOLEAN NOT NULL DEFAULT FALSE COMMENT '逻辑删除标记'
) COMMENT = '示例业务表';
```

## H2 与 MySQL 兼容类型对照

| Java 类型 | Flyway DDL 类型 | 说明 |
| :--- | :--- | :--- |
| `Long` | `BIGINT` | 主键使用 `BIGINT AUTO_INCREMENT PRIMARY KEY` |
| `Integer` | `INT` | 状态、排序等 |
| `String` | `VARCHAR(n)` | 显式指定长度，与 `@Column(length = n)` 对齐 |
| `BigDecimal` | `DECIMAL(18, 2)` | 金额等精确数值 |
| `Boolean` | `BOOLEAN NOT NULL DEFAULT FALSE` | H2 与 MySQL 8 均兼容 |
| `LocalDate` | `DATE` | 日期 |
| `LocalDateTime` | `TIMESTAMP` | 时间戳 |

## 验证

改完 SQL 与 Entity 后，运行 `.\scripts\verify.ps1`（其中的测试会启动 Flyway + Hibernate Schema Validation 进行全量核对）。
