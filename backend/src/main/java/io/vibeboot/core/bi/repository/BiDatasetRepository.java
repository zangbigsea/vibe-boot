package io.vibeboot.core.bi.repository;

import io.vibeboot.core.bi.entity.BiDatasetEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.List;
import java.util.Optional;

/**
 * 低代码 BI 数据集持久化仓储接口。
 */
public interface BiDatasetRepository extends JpaRepository<BiDatasetEntity, Long>, JpaSpecificationExecutor<BiDatasetEntity> {

    /**
     * 按唯一编码查询数据集。
     *
     * @param code 数据集编码
     * @return 数据集 Optional
     */
    Optional<BiDatasetEntity> findByCode(String code);

    /**
     * 判断指定编码是否已存在。
     *
     * @param code 数据集编码
     * @return 是否存在
     */
    boolean existsByCode(String code);

    /**
     * 判断除指定主键外是否存在相同编码。
     *
     * @param code 数据集编码
     * @param id   排除的主键 ID
     * @return 是否存在
     */
    boolean existsByCodeAndIdNot(String code, Long id);

    /**
     * 查询指定状态的数据集列表（按更新时间与主键倒序）。
     *
     * @param status 状态（ACTIVE / DISABLED）
     * @return 数据集列表
     */
    List<BiDatasetEntity> findAllByStatusOrderByUpdatedAtDescIdDesc(String status);
}
