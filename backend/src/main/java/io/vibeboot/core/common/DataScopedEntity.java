package io.vibeboot.core.common;

import jakarta.persistence.Column;
import jakarta.persistence.MappedSuperclass;
import lombok.Getter;
import lombok.Setter;

/**
 * 需要按部门或个人进行行级数据权限隔离的业务实体基类。
 */
@Getter
@Setter
@MappedSuperclass
public abstract class DataScopedEntity extends BaseEntity {

    /** 归属部门 ID */
    @Column(name = "dept_id")
    private Long deptId;

    /** 负责人用户 ID */
    @Column(name = "owner_id")
    private Long ownerId;
}
