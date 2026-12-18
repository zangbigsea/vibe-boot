package io.vibeboot.core.system.entity;

import io.vibeboot.core.common.BaseEntity;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.SQLRestriction;

import java.util.HashSet;
import java.util.Set;

/**
 * 系统用户实体，关联所属部门与角色集合。
 */
@Getter
@Setter
@Entity
@Table(name = "sys_user")
@SQLRestriction("deleted = false")
public class SysUser extends BaseEntity {

    /** 所属部门 ID */
    @Column(name = "dept_id", nullable = false)
    private Long deptId;

    /** 登录用户名（全局唯一） */
    @Column(nullable = false, unique = true, length = 64)
    private String username;

    /** BCrypt 加密密码哈希 */
    @Column(name = "password_hash", nullable = false, length = 200)
    private String passwordHash;

    /** 用户昵称或真实姓名 */
    @Column(nullable = false, length = 64)
    private String nickname;

    /** 电子邮箱 */
    @Column(length = 120)
    private String email;

    /** 手机号码 */
    @Column(length = 32)
    private String phone;

    /** 账号状态（ACTIVE 启用 / DISABLED 停用） */
    @Column(nullable = false, length = 20)
    private String status = "ACTIVE";

    /** 用户拥有的角色集合 */
    @ManyToMany(fetch = FetchType.LAZY)
    @JoinTable(
            name = "sys_user_role",
            joinColumns = @JoinColumn(name = "user_id"),
            inverseJoinColumns = @JoinColumn(name = "role_id")
    )
    private Set<SysRole> roles = new HashSet<>();
}
