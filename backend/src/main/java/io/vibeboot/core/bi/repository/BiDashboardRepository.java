package io.vibeboot.core.bi.repository;

import io.vibeboot.core.bi.entity.BiDashboardEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;
import java.util.Optional;

/**
 * 低代码 BI 看板持久化仓储接口。
 */
public interface BiDashboardRepository extends JpaRepository<BiDashboardEntity, Long>, JpaSpecificationExecutor<BiDashboardEntity> {

    /**
     * 按唯一编码查询看板。
     *
     * @param code 看板编码
     * @return 看板 Optional
     */
    Optional<BiDashboardEntity> findByCode(String code);

    /**
     * 判断指定看板编码是否已存在。
     *
     * @param code 看板编码
     * @return 是否存在
     */
    boolean existsByCode(String code);

    /**
     * 按菜单排序与主键升序查询全部看板。
     *
     * @return 看板列表
     */
    List<BiDashboardEntity> findAllByOrderByMenuOrderAscIdAsc();

    /**
     * 按发布状态查询看板列表（按菜单排序与主键升序）。
     *
     * @param status 发布状态
     * @return 看板列表
     */
    List<BiDashboardEntity> findAllByStatusOrderByMenuOrderAscIdAsc(String status);
}
