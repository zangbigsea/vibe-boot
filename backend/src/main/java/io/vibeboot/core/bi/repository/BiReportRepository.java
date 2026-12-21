package io.vibeboot.core.bi.repository;

import io.vibeboot.core.bi.entity.BiReportEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;
import java.util.Optional;

/**
 * 低代码 BI 报表持久化仓储接口。
 */
public interface BiReportRepository extends JpaRepository<BiReportEntity, Long>, JpaSpecificationExecutor<BiReportEntity> {

    /**
     * 按唯一编码查询报表。
     *
     * @param code 报表编码
     * @return 报表 Optional
     */
    Optional<BiReportEntity> findByCode(String code);

    /**
     * 判断指定报表编码是否已存在。
     *
     * @param code 报表编码
     * @return 是否存在
     */
    boolean existsByCode(String code);

    /**
     * 按菜单排序与主键升序查询全部报表。
     *
     * @return 报表列表
     */
    List<BiReportEntity> findAllByOrderByMenuOrderAscIdAsc();

    /**
     * 按发布状态查询报表列表（按菜单排序与主键升序）。
     *
     * @param status 发布状态
     * @return 报表列表
     */
    List<BiReportEntity> findAllByStatusOrderByMenuOrderAscIdAsc(String status);
}
