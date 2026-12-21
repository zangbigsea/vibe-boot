package io.vibeboot.core.bi.repository;

import io.vibeboot.core.bi.entity.BiPublishVersionEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * 低代码 BI 发布版本快照持久化仓储接口。
 */
public interface BiPublishVersionRepository extends JpaRepository<BiPublishVersionEntity, Long> {

    /**
     * 按资源类型与资源 ID 倒序查询发布历史版本列表。
     *
     * @param resourceType 资源类型（REPORT / DASHBOARD）
     * @param resourceId   资源主键 ID
     * @return 发布版本快照列表
     */
    List<BiPublishVersionEntity> findByResourceTypeAndResourceIdOrderByVersionNoDesc(String resourceType, Long resourceId);
}
