package io.vibeboot.core.system.repository;

import io.vibeboot.core.system.entity.SysDictData;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * 系统数据字典明细项持久化仓储接口。
 */
public interface SysDictDataRepository extends JpaRepository<SysDictData, Long> {

    /**
     * 根据字典类型编码按排序号升序查询明细列表。
     *
     * @param dictCode 字典类型编码
     * @return 字典明细列表
     */
    List<SysDictData> findByDictCodeOrderByOrderNoAscIdAsc(String dictCode);
}
