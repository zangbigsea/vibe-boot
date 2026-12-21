package io.vibeboot.core.bi;

import io.vibeboot.core.common.BizException;
import io.vibeboot.core.common.ErrorCode;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import net.sf.jsqlparser.statement.Statement;
import net.sf.jsqlparser.statement.select.PlainSelect;
import net.sf.jsqlparser.util.TablesNamesFinder;

import java.util.Set;
import java.util.regex.Pattern;

/**
 * BI SQL 与标识符安全护栏工具：
 * 统一校验物理表名、列名、表达式及 {@code safe_sql} AST，阻断 SQL 注入与系统敏感表访问。
 */
public final class BiSqlGuard {

    /** 合法 SQL 标识符正则（仅允许字母、数字与下划线，且以字母或下划线开头） */
    public static final Pattern IDENTIFIER_PATTERN = Pattern.compile("^[a-zA-Z_][a-zA-Z0-9_]*$");

    /** 禁止数据集访问的系统表与内部配置表前缀 */
    private static final Set<String> FORBIDDEN_PREFIXES = Set.of("sys_", "bi_", "flyway_");

    /** 显式禁止访问的敏感表名集合 */
    private static final Set<String> FORBIDDEN_TABLES = Set.of(
            "sys_user", "sys_role", "sys_user_role", "sys_role_menu", "sys_audit_log",
            "sys_menu", "sys_dept", "sys_dict_type", "sys_dict_data",
            "bi_dataset", "bi_report", "bi_dashboard", "bi_publish_version",
            "flyway_schema_history"
    );

    private BiSqlGuard() {
    }

    /**
     * 判断物理表名或视图名是否属于系统禁止访问的敏感表。
     *
     * @param tableName 表名
     * @return true 表示禁止访问
     */
    public static boolean isForbiddenTable(String tableName) {
        if (tableName == null || tableName.isBlank()) {
            return true;
        }
        String lower = tableName.trim().toLowerCase();
        if (FORBIDDEN_TABLES.contains(lower)) {
            return true;
        }
        for (String prefix : FORBIDDEN_PREFIXES) {
            if (lower.startsWith(prefix)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 严格校验 SQL 标识符（仅允许字母、数字与下划线）。
     *
     * @param identifier 待校验标识符
     * @return 校验通过的标识符
     */
    public static String requireIdentifier(String identifier) {
        if (identifier == null || !IDENTIFIER_PATTERN.matcher(identifier.trim()).matches()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "非法 SQL 标识符: " + identifier);
        }
        return identifier.trim();
    }

    /**
     * 校验物理表名合法性并阻断系统敏感表直连查询。
     *
     * @param table 表名
     * @return 校验通过的安全表名
     */
    public static String requireSafeTable(String table) {
        String id = requireIdentifier(table);
        if (isForbiddenTable(id)) {
            throw new BizException(ErrorCode.FORBIDDEN, "禁止通过数据集访问系统敏感表: " + id);
        }
        return id;
    }

    /**
     * 使用 JSqlParser 解析校验 {@code safe_sql}：
     * 强制仅允许单条只读 {@link PlainSelect} 查询，且禁止访问任何系统敏感表。
     *
     * @param sql 原始 SQL 语句
     * @return 去除末尾分号后的安全 SELECT SQL
     */
    public static String validateSafeSql(String sql) {
        if (sql == null || sql.isBlank()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "safe_sql 模式下 SQL 语句不能为空");
        }
        String trimmed = sql.trim();
        if (trimmed.contains("--") || trimmed.contains("/*")) {
            throw new BizException(ErrorCode.BAD_REQUEST, "safe_sql 不允许包含 SQL 注释符");
        }
        try {
            Statement stmt = CCJSqlParserUtil.parse(trimmed);
            if (!(stmt instanceof PlainSelect)) {
                throw new BizException(ErrorCode.FORBIDDEN, "safe_sql 仅允许单条只读 SELECT 查询");
            }
            TablesNamesFinder finder = new TablesNamesFinder();
            Set<String> tables = finder.getTables(stmt);
            for (String table : tables) {
                if (isForbiddenTable(table)) {
                    throw new BizException(ErrorCode.FORBIDDEN, "safe_sql 禁止访问系统敏感表: " + table);
                }
            }
            return trimmed.replaceAll(";+$", "");
        } catch (BizException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new BizException(ErrorCode.BAD_REQUEST, "safe_sql 解析失败: " + ex.getMessage());
        }
    }
}
