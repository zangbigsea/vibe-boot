package io.vibeboot.core.system.repository;

import io.vibeboot.core.system.entity.SysDept;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

/**
 * 系统部门持久化仓储接口。
 */
public interface SysDeptRepository extends JpaRepository<SysDept, Long> {

    /**
     * 按排序号与主键升序查询全部有效部门。
     *
     * @return 部门列表
     */
    List<SysDept> findAllByOrderByOrderNoAscIdAsc();

    /**
     * 查询指定祖级路径前缀下的子孙部门列表。
     *
     * @param prefix 祖级路径前缀
     * @return 匹配的部门列表
     */
    List<SysDept> findByAncestorsStartingWith(String prefix);
}
