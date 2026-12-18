package io.vibeboot.core.system.entity;

import io.vibeboot.core.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.SQLRestriction;

/**
 * 系统数据字典类型实体。
 */
@Getter
@Setter
@Entity
@Table(name = "sys_dict_type")
@SQLRestriction("deleted = false")
public class SysDictType extends BaseEntity {

    /** 字典类型唯一编码（如 biz_region） */
    @Column(nullable = false, unique = true, length = 64)
    private String code;

    /** 字典类型名称 */
    @Column(nullable = false, length = 100)
    private String name;

    /** 状态（ACTIVE 启用 / DISABLED 停用） */
    @Column(nullable = false, length = 20)
    private String status = "ACTIVE";

    /** 备注说明 */
    @Column(length = 255)
    private String remark;
}
