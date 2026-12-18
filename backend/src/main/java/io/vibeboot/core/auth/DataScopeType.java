package io.vibeboot.core.auth;

import lombok.Getter;

/**
 * 行级数据权限范围枚举，按权限覆盖面从大到小排列。
 */
@Getter
public enum DataScopeType {
    /** 全部数据权限 */
    ALL(4),
    /** 本部门及所有下级部门数据权限 */
    DEPT_AND_CHILD(3),
    /** 仅本部门数据权限 */
    DEPT(2),
    /** 仅本人数据权限 */
    SELF(1);

    private final int rank;

    /**
     * 构造数据范围枚举。
     *
     * @param rank 权限覆盖等级（越大范围越广）
     */
    DataScopeType(int rank) {
        this.rank = rank;
    }

    /**
     * 根据编码字符串解析数据权限类型，未匹配时默认回退为 {@link #SELF}。
     *
     * @param code 权限范围编码
     * @return 数据权限类型
     */
    public static DataScopeType fromCode(String code) {
        if (code == null) {
            return SELF;
        }
        for (DataScopeType t : values()) {
            if (t.name().equalsIgnoreCase(code)) {
                return t;
            }
        }
        return SELF;
    }

    /**
     * 取两个数据范围中覆盖面更广的一个（用于多角色权限合并）。
     *
     * @param a 范围 A
     * @param b 范围 B
     * @return 更广的数据范围
     */
    public static DataScopeType broadest(DataScopeType a, DataScopeType b) {
        return a.rank >= b.rank ? a : b;
    }
}
