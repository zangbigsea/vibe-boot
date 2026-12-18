package io.vibeboot.modules.sample;

import io.vibeboot.core.system.spi.ModuleSpec;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 示例销售订单模块的菜单与权限声明配置，应用启动时自动注册菜单与按钮权限。
 */
@Component
public class SampleOrderModuleSpec implements ModuleSpec {

    /**
     * 返回模块唯一编码。
     *
     * @return 模块编码
     */
    @Override
    public String code() {
        return "sample_order";
    }

    /**
     * 返回侧边栏菜单标题。
     *
     * @return 菜单标题
     */
    @Override
    public String title() {
        return "示例订单管理";
    }

    /**
     * 返回前端路由地址。
     *
     * @return 路由路径
     */
    @Override
    public String routePath() {
        return "/modules/sample";
    }

    /**
     * 返回前端视图组件路径。
     *
     * @return 组件相对路径
     */
    @Override
    public String component() {
        return "modules/sample/SampleOrderView";
    }

    /**
     * 返回菜单图标名。
     *
     * @return Element Plus 图标名
     */
    @Override
    public String icon() {
        return "Document";
    }

    /**
     * 返回菜单排序号。
     *
     * @return 排序号
     */
    @Override
    public int orderNo() {
        return 20;
    }

    /**
     * 声明本模块全部细粒度操作权限。
     *
     * @return 权限定义列表
     */
    @Override
    public List<PermissionDef> permissions() {
        return List.of(
                new PermissionDef("sample:order:list", "查询订单"),
                new PermissionDef("sample:order:create", "新增订单"),
                new PermissionDef("sample:order:update", "编辑订单"),
                new PermissionDef("sample:order:delete", "删除订单")
        );
    }
}
