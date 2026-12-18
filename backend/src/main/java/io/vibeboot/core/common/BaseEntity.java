package io.vibeboot.core.common;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.springframework.data.annotation.CreatedBy;
import org.springframework.data.annotation.CreatedDate;
import org.springframework.data.annotation.LastModifiedBy;
import org.springframework.data.annotation.LastModifiedDate;
import org.springframework.data.jpa.domain.support.AuditingEntityListener;

import java.time.LocalDateTime;

/**
 * 所有持久化实体的公共基类，包含自增主键、创建/更新审计字段与逻辑删除标记。
 */
@Getter
@Setter
@MappedSuperclass
@EntityListeners(AuditingEntityListener.class)
public abstract class BaseEntity {

    /** 自增主键 ID */
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** 创建时间 */
    @CreatedDate
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    /** 最后更新时间 */
    @LastModifiedDate
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    /** 创建人用户 ID */
    @CreatedBy
    @Column(name = "created_by", updatable = false)
    private Long createdBy;

    /** 最后更新人用户 ID */
    @LastModifiedBy
    @Column(name = "updated_by")
    private Long updatedBy;

    /** 逻辑删除标记（false正常 / true已删除） */
    @Column(name = "deleted", nullable = false)
    private Boolean deleted = false;
}
