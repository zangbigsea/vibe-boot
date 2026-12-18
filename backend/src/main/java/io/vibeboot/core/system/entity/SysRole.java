package io.vibeboot.core.system.entity;

import io.vibeboot.core.common.BaseEntity;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.SQLRestriction;

import java.util.HashSet;
import java.util.Set;

/**
 * 系统角色实体，定义菜单功能权限及行级数据权限范围。
 */
@Getter
@Setter
@Entity
@Table(name = "sys_role")
@SQLRestriction("deleted = false")
public class SysRole extends BaseEntity {

    /** 角色唯一编码（如 SUPER_ADMIN） */
    @Column(nullable = false, unique = true, length = 64)
    private String code;

    /** 角色显示名称 */
    @Column(nullable = false, length = 64)
    private String name;

    /** 数据权限范围（ALL / DEPT_AND_CHILD / DEPT / SELF） */
    @Column(name = "data_scope", nullable = false, length = 32)
    private String dataScope = "SELF";

    /** 角色状态（ACTIVE 启用 / DISABLED 停用） */
    @Column(nullable = false, length = 20)
    private String status = "ACTIVE";

    /** 角色备注说明 */
    @Column(length = 255)
    private String remark;

    /** 该角色关联的菜单与按钮权限集合 */
    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
            name = "sys_role_menu",
            joinColumns = @JoinColumn(name = "role_id"),
            inverseJoinColumns = @JoinColumn(name = "menu_id")
    )
    private Set<SysMenu> menus = new HashSet<>();
}
