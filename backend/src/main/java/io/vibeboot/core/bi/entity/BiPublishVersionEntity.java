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
 * 低代码 BI 发布版本快照实体，记录报表与看板每次发布的历史配置用于版本追溯与回滚。
 */
@Getter
@Setter
@Entity
@Table(name = "bi_publish_version")
@SQLRestriction("deleted = false")
public class BiPublishVersionEntity extends BaseEntity {

    /** 资源类型（REPORT 报表 / DASHBOARD 看板） */
    @Column(name = "resource_type", nullable = false, length = 20)
    private String resourceType;

    /** 关联报表或看板主键 ID */
    @Column(name = "resource_id", nullable = false)
    private Long resourceId;

    /** 关联报表或看板编码 */
    @Column(name = "resource_code", nullable = false, length = 64)
    private String resourceCode;

    /** 递增发布版本号 */
    @Column(name = "version_no", nullable = false)
    private Integer versionNo;

    /** 发布时的资源标题 */
    @Column(nullable = false, length = 100)
    private String title;

    /** 该版本完整配置 JSON 快照 */
    @Column(name = "config_json", nullable = false, columnDefinition = "TEXT")
    private String configJson;

    /** 版本发布说明 */
    @Column(length = 255)
    private String remark;

    /** 发布人用户 ID */
    @Column(name = "published_by")
    private Long publishedBy;

    /** 发布人显示名称 */
    @Column(name = "published_by_name", length = 64)
    private String publishedByName;

    /** 发布时间 */
    @Column(name = "published_at", nullable = false)
    private LocalDateTime publishedAt = LocalDateTime.now();
}
