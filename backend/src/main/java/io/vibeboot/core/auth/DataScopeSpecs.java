package io.vibeboot.core.auth;

import io.vibeboot.core.common.BizException;
import io.vibeboot.core.common.DataScopedEntity;
import io.vibeboot.core.common.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Component;

import java.util.Set;

/**
 * 面向 {@link DataScopedEntity} 业务实体的行级数据权限查询条件构造器与单条越权校验工具。
 */
@Component
@RequiredArgsConstructor
public class DataScopeSpecs {

    private final CurrentUserService currentUserService;

    /**
     * 生成匹配当前登录用户数据权限范围的 JPA {@link Specification} 查询条件。
     *
     * @param <T> 继承 {@link DataScopedEntity} 的实体类型
     * @return 数据权限过滤条件
     */
    public <T extends DataScopedEntity> Specification<T> forCurrentUser() {
        CurrentUser user = currentUserService.getCurrentUser();
        return switch (user.dataScope()) {
            case ALL -> (root, query, cb) -> cb.conjunction();
            case DEPT_AND_CHILD, DEPT -> (root, query, cb) -> {
                Set<Long> deptIds = user.accessibleDeptIds();
                if (deptIds.isEmpty()) {
                    return cb.equal(root.get("ownerId"), user.userId());
                }
                return cb.or(
                        root.get("deptId").in(deptIds),
                        cb.equal(root.get("ownerId"), user.userId())
                );
            };
            case SELF -> (root, query, cb) -> cb.equal(root.get("ownerId"), user.userId());
        };
    }

    /**
     * 校验当前登录用户是否有权查看、修改或删除指定单条实体记录，越权时抛出 403 业务异常。
     *
     * @param entity 目标实体
     * @param <T>    继承 {@link DataScopedEntity} 的实体类型
     */
    public <T extends DataScopedEntity> void assertAccessible(T entity) {
        CurrentUser user = currentUserService.getCurrentUser();
        boolean allowed = switch (user.dataScope()) {
            case ALL -> true;
            case DEPT_AND_CHILD, DEPT ->
                    (entity.getDeptId() != null && user.accessibleDeptIds().contains(entity.getDeptId()))
                            || user.userId().equals(entity.getOwnerId());
            case SELF -> user.userId().equals(entity.getOwnerId());
        };
        if (!allowed) {
            throw new BizException(ErrorCode.FORBIDDEN, "无权访问或修改非本人/非授权部门的数据");
        }
    }
}
