package io.vibeboot.core.system.entity;

import io.vibeboot.core.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.SQLRestriction;

/**
 * 系统菜单与按钮权限实体，业务切片的菜单由 {@code ModuleSpecSyncRunner} 启动自动注册。
 */
@Getter
@Setter
@Entity
@Table(name = "sys_menu")
@SQLRestriction("deleted = false")
public class SysMenu extends BaseEntity {

    /** 父级菜单 ID（0 表示顶级节点） */
    @Column(name = "parent_id", nullable = false)
    private Long parentId = 0L;

    /** 节点唯一编码（用于幂等注册与更新） */
    @Column(nullable = false, unique = true, length = 100)
    private String code;

    /** 菜单或按钮显示名称 */
    @Column(nullable = false, length = 100)
    private String title;

    /** 节点类型（DIR 目录 / MENU 菜单 / BUTTON 按钮权限） */
    @Column(nullable = false, length = 20)
    private String type;

    /** 前端路由路径 */
    @Column(name = "route_path", length = 200)
    private String routePath;

    /** 前端视图组件相对路径（不含 .vue 后缀） */
    @Column(length = 200)
    private String component;

    /** Element Plus 图标名称 */
    @Column(length = 64)
    private String icon;

    /** 权限标识码（如 sample:order:list） */
    @Column(name = "perm_code", length = 100)
    private String permCode;

    /** 排序号 */
    @Column(name = "order_no", nullable = false)
    private Integer orderNo = 0;

    /** 是否在侧边栏菜单中可见 */
    @Column(nullable = false)
    private Boolean visible = true;
}
