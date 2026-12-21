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
 * 低代码 BI 独立报表持久化实体，支持明细表、分组汇总表与交叉透视表，维护草稿与已发布双态配置。
 */
@Getter
@Setter
@Entity
@Table(name = "bi_report")
@SQLRestriction("deleted = false")
public class BiReportEntity extends BaseEntity {

    /** 报表唯一编码 */
    @Column(nullable = false, length = 64)
    private String code;

    /** 报表显示标题 */
    @Column(nullable = false, length = 100)
    private String title;

    /** 报表业务说明 */
    @Column(length = 500)
    private String description;

    /** 关联数据集编码 */
    @Column(name = "dataset_code", nullable = false, length = 64)
    private String datasetCode;

    /** 报表类型（DETAIL 明细表 / SUMMARY 分组汇总表 / PIVOT 交叉透视表） */
    @Column(name = "report_type", nullable = false, length = 20)
    private String reportType = "SUMMARY";

    /** 访问该报表所需的权限码 */
    @Column(nullable = false, length = 100)
    private String permission;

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
    private String menuIcon = "Document";

    /** 菜单显示排序号 */
    @Column(name = "menu_order", nullable = false)
    private Integer menuOrder = 20;

    /** 草稿态报表配置 JSON */
    @Column(name = "draft_config_json", nullable = false, columnDefinition = "TEXT")
    private String draftConfigJson = "{}";

    /** 已发布态报表配置 JSON 快照 */
    @Column(name = "published_config_json", columnDefinition = "TEXT")
    private String publishedConfigJson;

    /** 最近一次发布时间 */
    @Column(name = "published_at")
    private LocalDateTime publishedAt;

    /** 最近一次发布人用户 ID */
    @Column(name = "published_by")
    private Long publishedBy;
}
