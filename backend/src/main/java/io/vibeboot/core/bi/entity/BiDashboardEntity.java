package io.vibeboot.core.bi.entity;

import io.vibeboot.core.common.BaseEntity;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.SQLRestriction;

import java.time.LocalDateTime;

/**
 * 低代码 BI 看板持久化实体，支持多组件 12 栅格编排、浅色/深色主题及草稿/已发布双态管理。
 */
@Getter
@Setter
@Entity
@Table(name = "bi_dashboard")
@SQLRestriction("deleted = false")
public class BiDashboardEntity extends BaseEntity {

    /** 看板唯一编码 */
    @Column(nullable = false, length = 64)
    private String code;

    /** 看板显示标题 */
    @Column(nullable = false, length = 100)
    private String title;

    /** 看板业务说明 */
    @Column(length = 500)
    private String description;

    /** 访问该看板所需的权限码 */
    @Column(nullable = false, length = 100)
    private String permission;

    /** 看板主题模式（LIGHT 浅色标准 / DARK 深色大屏） */
    @Column(nullable = false, length = 20)
    private String theme = "LIGHT";

    /** 发布状态（DRAFT 草稿 / PUBLISHED 已发布 / OFFLINE 已下线） */
    @Column(nullable = false, length = 20)
    private String status = "DRAFT";

    /** 当前已发布版本号（0 表示未发布） */
    @Column(name = "current_version", nullable = false)
    private Integer currentVersion = 0;

    /** 发布后是否自动挂载到数据分析菜单目录 */
    @Column(name = "mount_menu", nullable = false)
    private Boolean mountMenu = true;

    /** Element Plus 菜单图标名称 */
    @Column(name = "menu_icon", length = 64)
    private String menuIcon = "DataAnalysis";

    /** 菜单显示排序号 */
    @Column(name = "menu_order", nullable = false)
    private Integer menuOrder = 10;

    /** 草稿态看板配置 JSON */
    @Column(name = "draft_config_json", nullable = false, columnDefinition = "TEXT")
    private String draftConfigJson = "{}";

    /** 已发布态看板配置 JSON 快照 */
    @Column(name = "published_config_json", columnDefinition = "TEXT")
    private String publishedConfigJson;

    /** 最近一次发布时间 */
    @Column(name = "published_at")
    private LocalDateTime publishedAt;

    /** 最近一次发布人用户 ID */
    @Column(name = "published_by")
    private Long publishedBy;
}
