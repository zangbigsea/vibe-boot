package io.vibeboot.core.system.repository;

import io.vibeboot.core.system.entity.SysDictType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

/**
 * 系统数据字典类型持久化仓储接口。
 */
public interface SysDictTypeRepository extends JpaRepository<SysDictType, Long> {

    /**
     * 按字典类型编码查询。
     *
     * @param code 字典类型编码
     * @return 字典类型 Optional
     */
    Optional<SysDictType> findByCode(String code);

    /**
     * 按主键升序查询全部字典类型。
     *
     * @return 字典类型列表
     */
    List<SysDictType> findAllByOrderByIdAsc();
}
