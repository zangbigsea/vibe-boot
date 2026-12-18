package io.vibeboot.core.system.entity;

import io.vibeboot.core.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.SQLRestriction;

/**
 * 系统数据字典明细项实体。
 */
@Getter
@Setter
@Entity
@Table(name = "sys_dict_data")
@SQLRestriction("deleted = false")
public class SysDictData extends BaseEntity {

    /** 所属字典类型编码 */
    @Column(name = "dict_code", nullable = false, length = 64)
    private String dictCode;

    /** 前端展示标签 */
    @Column(nullable = false, length = 100)
    private String label;

    /** 业务存储值 */
    @Column(name = "item_value", nullable = false, length = 100)
    private String itemValue;

    /** Element Plus Tag 颜色类型（primary/success/warning/danger/info） */
    @Column(name = "tag_type", length = 32)
    private String tagType;

    /** 排序号 */
    @Column(name = "order_no", nullable = false)
    private Integer orderNo = 0;

    /** 状态（ACTIVE 启用 / DISABLED 停用） */
    @Column(nullable = false, length = 20)
    private String status = "ACTIVE";
}
