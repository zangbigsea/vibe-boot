package io.vibeboot.core.system.entity;

import io.vibeboot.core.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.SQLRestriction;

/**
 * 系统动态参数配置实体，映射物理表 {@code sys_config}。
 */
@Getter
@Setter
@Entity
@Table(name = "sys_config")
@SQLRestriction("deleted = false")
public class SysConfig extends BaseEntity {

    /** 参数唯一键名（如 {@code site.title}） */
    @Column(name = "config_key", nullable = false, unique = true, length = 100)
    private String configKey;

    /** 参数中文显示名称 */
    @Column(name = "config_name", nullable = false, length = 100)
    private String configName;

    /** 参数值字符串 */
    @Column(name = "config_value", nullable = false, length = 2000)
    private String configValue;

    /** 参数值类型（STRING / NUMBER / BOOLEAN / JSON） */
    @Column(name = "value_type", nullable = false, length = 20)
    private String valueType = "STRING";

    /** 参数分组（SITE / SECURITY / BUSINESS） */
    @Column(name = "config_group", nullable = false, length = 32)
    private String configGroup = "BUSINESS";

    /** 是否内置核心参数（内置参数禁止删除且不可更改键名与值类型） */
    @Column(name = "built_in", nullable = false)
    private Boolean builtIn = false;

    /** 是否允许未登录公开读取（仅限站点非敏感配置） */
    @Column(name = "is_public", nullable = false)
    private Boolean isPublic = false;

    /** 参数用途与取值范围说明 */
    @Column(name = "remark", length = 255)
    private String remark;
}
