package io.vibeboot.core.system.entity;

import io.vibeboot.core.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.SQLRestriction;

/**
 * 系统组织部门实体，支持树形层级及基于 {@code ancestors} 的子部门范围检索。
 */
@Getter
@Setter
@Entity
@Table(name = "sys_dept")
@SQLRestriction("deleted = false")
public class SysDept extends BaseEntity {

    /** 上级部门 ID（0 表示顶级部门） */
    @Column(name = "parent_id", nullable = false)
    private Long parentId = 0L;

    /** 部门名称 */
    @Column(nullable = false, length = 100)
    private String name;

    /** 祖级部门 ID 路径（逗号分隔，如 0,1） */
    @Column(nullable = false, length = 255)
    private String ancestors = "0";

    /** 显示排序号 */
    @Column(name = "order_no", nullable = false)
    private Integer orderNo = 0;

    /** 部门状态（ACTIVE 启用 / DISABLED 停用） */
    @Column(nullable = false, length = 20)
    private String status = "ACTIVE";
}
