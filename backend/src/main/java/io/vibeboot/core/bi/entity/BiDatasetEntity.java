package io.vibeboot.core.bi.entity;

import io.vibeboot.core.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.SQLRestriction;

/**
 * 低代码 BI 数据集持久化实体，统一定义业务数据来源、维度、基础与衍生指标、筛选器及行级数据权限规则。
 */
@Getter
@Setter
@Entity
@Table(name = "bi_dataset")
@SQLRestriction("deleted = false")
public class BiDatasetEntity extends BaseEntity {

    /** 数据集唯一编码 */
    @Column(nullable = false, length = 64)
    private String code;

    /** 数据集显示名称 */
    @Column(nullable = false, length = 100)
    private String name;

    /** 数据集业务说明 */
    @Column(length = 500)
    private String description;

    /** 数据源类型（table 数据表或视图 / safe_sql 安全只读 SQL） */
    @Column(name = "source_type", nullable = false, length = 20)
    private String sourceType = "table";

    /** 物理表名或视图名 */
    @Column(name = "source_table", length = 100)
    private String sourceTable;

    /** 安全只读 SQL 语句 */
    @Column(name = "source_sql", columnDefinition = "TEXT")
    private String sourceSql;

    /** 访问与查询该数据集所需的权限码 */
    @Column(nullable = false, length = 100)
    private String permission = "bi:dataset:query";

    /** 主日期字段编码（用于自动推算同环比时间区间） */
    @Column(name = "primary_date_field", length = 64)
    private String primaryDateField;

    /** 是否自动注入当前用户的行级数据权限 */
    @Column(name = "data_scope_enabled", nullable = false)
    private Boolean dataScopeEnabled = true;

    /** 部门 ID 物理列名 */
    @Column(name = "dept_column", length = 64)
    private String deptColumn = "dept_id";

    /** 负责人用户 ID 物理列名 */
    @Column(name = "user_column", length = 64)
    private String userColumn = "owner_id";

    /** 结构化建模配置 JSON（包含维度、指标、衍生公式、筛选器与 SQL 参数） */
    @Column(name = "config_json", nullable = false, columnDefinition = "TEXT")
    private String configJson = "{}";

    /** 状态（ACTIVE 启用 / DISABLED 停用） */
    @Column(nullable = false, length = 20)
    private String status = "ACTIVE";
}
