package io.vibeboot.core.system.spi;

import java.util.List;

/**
 * 业务模块菜单与权限声明 SPI 接口。
 * <p>
 * {@code io.vibeboot.modules.*} 下的每个业务切片实现此接口并注册为 Spring Bean 后，
 * 系统启动时会自动将对应菜单与按钮权限幂等写入数据库，无需手动编写菜单 SQL。
 * </p>
 */
public interface ModuleSpec {

    /**
     * 模块唯一编码（全小写字母与下划线）。
     *
     * @return 模块编码
     */
    String code();

    /**
     * 侧边栏菜单显示标题。
     *
     * @return 菜单标题
     */
    String title();

    /**
     * 前端路由路径（例如 {@code /modules/sample}）。
     *
     * @return 路由路径
     */
    String routePath();

    /**
     * 前端页面组件路径（不含 {@code .vue} 后缀，例如 {@code modules/sample/SampleOrderView}）。
     *
     * @return 组件路径
     */
    String component();

    /**
     * Element Plus 图标名称。
     *
     * @return 图标名
     */
    String icon();

    /**
     * 侧边栏排序号（默认 50，置于工作台与系统管理之间）。
     *
     * @return 排序号
     */
    default int orderNo() {
        return 50;
    }

    /**
     * 访问该菜单页面所需的主列表权限码，默认取 {@link #permissions()} 第一项。
     *
     * @return 列表权限码
     */
    default String listPermission() {
        return permissions().isEmpty() ? null : permissions().get(0).code();
    }

    /**
     * 该业务模块声明的全部细粒度按钮/接口权限定义。
     *
     * @return 权限定义列表
     */
    List<PermissionDef> permissions();

    /**
     * 首次注册该模块时，除 {@code SUPER_ADMIN} 外默认授予权限的角色编码列表。
     *
     * @return 默认授权角色编码列表
     */
    default List<String> defaultRoleCodes() {
        return List.of("DEPT_MANAGER", "SALES_USER");
    }

    /**
     * 权限定义项。
     *
     * @param code 权限标识码（如 {@code sample:order:create}）
     * @param name 权限中文名称
     */
    record PermissionDef(String code, String name) {
    }
}
