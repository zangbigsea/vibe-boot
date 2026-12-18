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

    /**
     * 判断指定上级部门下是否存在有效子部门。
     *
     * @param parentId 上级部门 ID
     * @return 是否存在子部门
     */
    boolean existsByParentId(Long parentId);

    /**
     * 判断同级部门下是否已存在相同名称。
     *
     * @param parentId 上级部门 ID
     * @param name     部门名称
     * @return 是否存在同级重名部门
     */
    boolean existsByParentIdAndName(Long parentId, String name);

    /**
     * 判断同级部门下是否存在除指定主键外的相同名称。
     *
     * @param parentId 上级部门 ID
     * @param name     部门名称
     * @param id       排除的部门 ID
     * @return 是否存在同级重名部门
     */
    boolean existsByParentIdAndNameAndIdNot(Long parentId, String name, Long id);
}
