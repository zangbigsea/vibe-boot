package io.vibeboot.core.system.repository;

import io.vibeboot.core.system.entity.SysConfig;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

/**
 * 系统动态参数配置数据访问仓库。
 */
public interface SysConfigRepository extends JpaRepository<SysConfig, Long>, JpaSpecificationExecutor<SysConfig> {

    /**
     * 按唯一键名查询有效参数记录。
     *
     * @param configKey 参数键名
     * @return 参数实体（可能为空）
     */
    Optional<SysConfig> findByConfigKey(String configKey);

    /**
     * 判断有效参数键名是否已存在。
     *
     * @param configKey 参数键名
     * @return 是否存在
     */
    boolean existsByConfigKey(String configKey);

    /**
     * 查询所有允许匿名公开读取的参数列表。
     *
     * @return 公开参数列表
     */
    List<SysConfig> findAllByIsPublicTrueOrderByIdAsc();

    /**
     * 重命名已软删除的同名参数键，避免唯一索引冲突导致无法复用键名。
     *
     * @param oldKey 原键名
     * @param newKey 归档键名
     */
    @Modifying
    @Query(value = "UPDATE sys_config SET config_key = :newKey WHERE config_key = :oldKey AND deleted = true", nativeQuery = true)
    void archiveDeletedKey(@Param("oldKey") String oldKey, @Param("newKey") String newKey);
}
