package io.vibeboot.core.system.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.dev33.satoken.annotation.SaMode;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import io.vibeboot.core.common.BizException;
import io.vibeboot.core.common.ErrorCode;
import io.vibeboot.core.common.R;
import io.vibeboot.core.system.audit.AuditLog;
import io.vibeboot.core.system.entity.SysMenu;
import io.vibeboot.core.system.repository.SysMenuRepository;
import io.vibeboot.core.system.repository.SysRoleRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.*;

/**
 * 系统菜单与按钮权限控制器，提供菜单树形检索、平铺查询及完整的增删改维护能力。
 */
@RestController
@RequestMapping(value = "/api/system/menus", name = "系统菜单权限模块")
@RequiredArgsConstructor
@Tag(name = "菜单权限", description = "菜单、目录与按钮权限树查询及维护")
public class SysMenuController {

    /** 顶级菜单父节点 ID */
    private static final long ROOT_PARENT_ID = 0L;

    /** 节点类型：目录 */
    private static final String TYPE_DIR = "DIR";

    /** 节点类型：菜单页面 */
    private static final String TYPE_MENU = "MENU";

    /** 节点类型：按钮权限 */
    private static final String TYPE_BUTTON = "BUTTON";

    /** 超级管理员角色编码 */
    private static final String SUPER_ADMIN_CODE = "SUPER_ADMIN";

    /** 菜单唯一编码最大长度 */
    private static final int CODE_MAX_LENGTH = 100;

    /** 核心受保护内置菜单编码（不可删除，防止锁定入口） */
    private static final Set<String> PROTECTED_MENU_CODES = Set.of("home", "system_menus");

    private final SysMenuRepository menuRepository;
    private final SysRoleRepository roleRepository;

    /**
     * 查询菜单与权限平铺列表（支持按关键字和节点类型筛选）。
     *
     * @param keyword 菜单标题、编码或权限标识关键字（可选）
     * @param type    节点类型（DIR / MENU / BUTTON，可选）
     * @return 菜单视图列表
     */
    @GetMapping(name = "查询菜单平铺列表")
    @SaCheckPermission(value = {"system:menu:list", "system:role:list"}, mode = SaMode.OR)
    @Transactional(readOnly = true)
    @Operation(summary = "查询菜单平铺列表")
    public R<List<MenuVO>> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String type
    ) {
        return R.ok(menuRepository.findAllByOrderByOrderNoAscIdAsc().stream()
                .filter(m -> matchesMenu(m, keyword, type))
                .map(this::toVO)
                .toList());
    }

    /**
     * 获取完整菜单及按钮权限树（支持按关键字与节点类型过滤并保留祖先路径）。
     *
     * @param keyword 菜单标题、编码或权限标识关键字（可选）
     * @param type    节点类型（DIR / MENU / BUTTON，可选）
     * @return 菜单权限树列表
     */
    @GetMapping(value = "/tree", name = "获取菜单权限树")
    @SaCheckPermission(value = {"system:menu:list", "system:role:list"}, mode = SaMode.OR)
    @Transactional(readOnly = true)
    @Operation(summary = "获取完整菜单与权限树")
    public R<List<MenuTreeNodeVO>> tree(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String type
    ) {
        List<SysMenu> all = menuRepository.findAllByOrderByOrderNoAscIdAsc();
        Map<Long, List<SysMenu>> byParent = new HashMap<>(16);
        for (SysMenu m : all) {
            byParent.computeIfAbsent(m.getParentId(), k -> new ArrayList<>()).add(m);
        }
        return R.ok(buildFilteredTree(ROOT_PARENT_ID, byParent, keyword, type));
    }

    /**
     * 新增目录、菜单或按钮权限，并自动授权给超级管理员角色。
     *
     * @param req 菜单保存请求
     * @return 新增后的菜单视图对象
     */
    @PostMapping(name = "新增菜单权限")
    @SaCheckPermission("system:menu:create")
    @AuditLog("新增菜单权限")
    @Transactional(rollbackFor = Exception.class)
    @Operation(summary = "新增菜单权限")
    public R<MenuVO> create(@Valid @RequestBody MenuSaveReq req) {
        long parentId = req.parentId() != null ? req.parentId() : ROOT_PARENT_ID;
        String type = normalizeType(req.type());
        String code = req.code().trim();

        if (menuRepository.existsByCode(code)) {
            throw new BizException(ErrorCode.CONFLICT, "菜单编码已存在");
        }
        validateParentNode(parentId);

        SysMenu menu = new SysMenu();
        applyMenuFields(menu, req, parentId, code, type);
        SysMenu saved = menuRepository.save(menu);

        // 同步赋予超级管理员，确保新菜单与权限在授权树及侧边栏即时可见
        roleRepository.findByCode(SUPER_ADMIN_CODE)
                .flatMap(r -> roleRepository.findWithMenusById(r.getId()))
                .ifPresent(role -> {
                    role.getMenus().add(saved);
                    roleRepository.save(role);
                });
        return R.ok(toVO(saved));
    }

    /**
     * 更新菜单或按钮权限配置（含上级节点防环校验）。
     *
     * @param id  菜单节点 ID
     * @param req 菜单保存请求
     * @return 更新后的菜单视图对象
     */
    @PutMapping(value = "/{id}", name = "更新菜单权限")
    @SaCheckPermission("system:menu:update")
    @AuditLog("更新菜单权限")
    @Transactional(rollbackFor = Exception.class)
    @Operation(summary = "更新菜单权限")
    public R<MenuVO> update(@PathVariable Long id, @Valid @RequestBody MenuSaveReq req) {
        SysMenu menu = menuRepository.findById(id)
                .orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND, "菜单节点不存在"));
        long parentId = req.parentId() != null ? req.parentId() : ROOT_PARENT_ID;
        String type = normalizeType(req.type());
        String code = req.code().trim();

        if (menuRepository.existsByCodeAndIdNot(code, id)) {
            throw new BizException(ErrorCode.CONFLICT, "菜单编码已存在");
        }
        if (Objects.equals(id, parentId)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "上级菜单不能选择自身");
        }
        if (TYPE_BUTTON.equals(type) && menuRepository.existsByParentId(id)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "当前节点存在子节点，不可变更为按钮类型");
        }
        if (parentId > ROOT_PARENT_ID) {
            validateParentWithoutCycle(id, parentId);
        }

        applyMenuFields(menu, req, parentId, code, type);
        return R.ok(toVO(menuRepository.save(menu)));
    }

    /**
     * 逻辑删除菜单或按钮权限：清理角色绑定关系并归档唯一编码，支持删除后重新创建同名编码。
     *
     * @param id 菜单节点 ID
     * @return 空成功响应
     */
    @DeleteMapping(value = "/{id}", name = "删除菜单权限")
    @SaCheckPermission("system:menu:delete")
    @AuditLog("删除菜单权限")
    @Transactional(rollbackFor = Exception.class)
    @Operation(summary = "逻辑删除菜单权限")
    public R<Void> delete(@PathVariable Long id) {
        SysMenu menu = menuRepository.findById(id)
                .orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND, "菜单节点不存在"));
        if (PROTECTED_MENU_CODES.contains(menu.getCode())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "核心内置菜单不可删除");
        }
        if (menuRepository.existsByParentId(id)) {
            throw new BizException(ErrorCode.CONFLICT, "存在子菜单或按钮权限，请先删除子节点");
        }

        // 先解除 sys_role_menu 关联，避免查询角色时加载已逻辑删除的菜单触发 EntityNotFoundException
        menuRepository.deleteRoleMenuBindings(id);

        String suffix = "__del_" + id + "_" + System.currentTimeMillis();
        int maxPrefixLen = Math.max(0, CODE_MAX_LENGTH - suffix.length());
        String baseCode = menu.getCode().length() > maxPrefixLen
                ? menu.getCode().substring(0, maxPrefixLen)
                : menu.getCode();
        menu.setCode(baseCode + suffix);
        menu.setDeleted(true);
        menuRepository.save(menu);
        return R.ok();
    }

    /**
     * 校验新增场景下的父节点存在性及类型限制。
     *
     * @param parentId 父级菜单 ID
     */
    private void validateParentNode(long parentId) {
        if (parentId <= ROOT_PARENT_ID) {
            return;
        }
        SysMenu parent = menuRepository.findById(parentId)
                .orElseThrow(() -> new BizException(ErrorCode.NOT_FOUND, "上级菜单不存在"));
        if (TYPE_BUTTON.equals(parent.getType())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "按钮类型节点下不可挂接子菜单或按钮");
        }
    }

    /**
     * 校验更新场景下的父节点合法性并沿祖先链检测是否形成环路。
     *
     * @param currentId 当前编辑节点 ID
     * @param parentId  目标父节点 ID
     */
    private void validateParentWithoutCycle(Long currentId, Long parentId) {
        List<SysMenu> allMenus = menuRepository.findAllByOrderByOrderNoAscIdAsc();
        Map<Long, SysMenu> menuMap = new HashMap<>(Math.max(16, allMenus.size() * 2));
        for (SysMenu item : allMenus) {
            menuMap.put(item.getId(), item);
        }
        SysMenu parent = menuMap.get(parentId);
        if (parent == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "上级菜单不存在");
        }
        if (TYPE_BUTTON.equals(parent.getType())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "按钮类型节点下不可挂接子菜单或按钮");
        }

        Set<Long> visited = new HashSet<>();
        Long cursor = parentId;
        while (cursor != null && cursor > ROOT_PARENT_ID && visited.add(cursor)) {
            if (Objects.equals(cursor, currentId)) {
                throw new BizException(ErrorCode.BAD_REQUEST, "上级菜单不能选择当前节点的子节点");
            }
            SysMenu ancestor = menuMap.get(cursor);
            cursor = ancestor != null ? ancestor.getParentId() : null;
        }
    }

    /**
     * 根据节点类型校验必填项并规范化菜单实体字段。
     *
     * @param menu     目标菜单实体
     * @param req      请求参数
     * @param parentId 父节点 ID
     * @param code     已去空格的唯一编码
     * @param type     规范化后的节点类型
     */
    private void applyMenuFields(SysMenu menu, MenuSaveReq req, long parentId, String code, String type) {
        String title = req.title().trim();
        String routePath = trimToNull(req.routePath());
        String component = trimToNull(req.component());
        String icon = trimToNull(req.icon());
        String permCode = trimToNull(req.permCode());

        if (TYPE_BUTTON.equals(type)) {
            if (!StringUtils.hasText(permCode)) {
                throw new BizException(ErrorCode.BAD_REQUEST, "按钮权限必须填写权限标识");
            }
            routePath = null;
            component = null;
            icon = null;
        } else if (TYPE_MENU.equals(type)) {
            if (!StringUtils.hasText(routePath)) {
                throw new BizException(ErrorCode.BAD_REQUEST, "菜单节点必须填写路由路径");
            }
        } else {
            component = null;
        }

        menu.setParentId(parentId);
        menu.setCode(code);
        menu.setTitle(title);
        menu.setType(type);
        menu.setRoutePath(routePath);
        menu.setComponent(component);
        menu.setIcon(icon);
        menu.setPermCode(permCode);
        menu.setOrderNo(req.orderNo() != null ? req.orderNo() : 0);
        menu.setVisible(TYPE_BUTTON.equals(type) ? Boolean.FALSE : (req.visible() != null ? req.visible() : Boolean.TRUE));
    }

    /**
     * 校验并规范化菜单节点类型编码。
     *
     * @param rawType 原始节点类型
     * @return 规范化后的节点类型
     */
    private String normalizeType(String rawType) {
        if (!StringUtils.hasText(rawType)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "节点类型不能为空");
        }
        String normalized = rawType.trim().toUpperCase(Locale.ROOT);
        if (!TYPE_DIR.equals(normalized) && !TYPE_MENU.equals(normalized) && !TYPE_BUTTON.equals(normalized)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "节点类型仅支持 DIR、MENU 或 BUTTON");
        }
        return normalized;
    }

    /**
     * 将空白字符串规整为 {@code null}。
     *
     * @param value 输入字符串
     * @return 去空白字符串或 {@code null}
     */
    private String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    /**
     * 判断单个菜单节点是否满足关键字及节点类型筛选条件。
     *
     * @param menu    菜单实体
     * @param keyword 关键字（匹配标题、编码或权限标识）
     * @param type    节点类型
     * @return 是否命中条件
     */
    private boolean matchesMenu(SysMenu menu, String keyword, String type) {
        if (StringUtils.hasText(keyword)) {
            String kw = keyword.trim().toLowerCase(Locale.ROOT);
            boolean hitTitle = menu.getTitle() != null && menu.getTitle().toLowerCase(Locale.ROOT).contains(kw);
            boolean hitCode = menu.getCode() != null && menu.getCode().toLowerCase(Locale.ROOT).contains(kw);
            boolean hitPerm = menu.getPermCode() != null && menu.getPermCode().toLowerCase(Locale.ROOT).contains(kw);
            if (!hitTitle && !hitCode && !hitPerm) {
                return false;
            }
        }
        if (StringUtils.hasText(type)) {
            return type.trim().equalsIgnoreCase(menu.getType());
        }
        return true;
    }

    /**
     * 递归组装菜单权限树节点，筛选时保留命中节点的完整祖先链。
     *
     * @param parentId 父级菜单 ID
     * @param byParent 按父级 ID 分组的映射表
     * @param keyword  关键字
     * @param type     节点类型
     * @return 菜单树子节点列表
     */
    private List<MenuTreeNodeVO> buildFilteredTree(
            Long parentId,
            Map<Long, List<SysMenu>> byParent,
            String keyword,
            String type
    ) {
        boolean hasFilter = StringUtils.hasText(keyword) || StringUtils.hasText(type);
        List<MenuTreeNodeVO> result = new ArrayList<>();
        for (SysMenu m : byParent.getOrDefault(parentId, List.of())) {
            List<MenuTreeNodeVO> children = buildFilteredTree(m.getId(), byParent, keyword, type);
            if (!hasFilter || matchesMenu(m, keyword, type) || !children.isEmpty()) {
                result.add(new MenuTreeNodeVO(
                        m.getId(),
                        m.getParentId(),
                        m.getCode(),
                        m.getTitle(),
                        m.getType(),
                        m.getRoutePath(),
                        m.getComponent(),
                        m.getIcon(),
                        m.getPermCode(),
                        m.getOrderNo(),
                        m.getVisible(),
                        m.getCreatedAt(),
                        children
                ));
            }
        }
        return result;
    }

    /**
     * 将菜单实体转换为平铺视图对象。
     *
     * @param m 菜单实体
     * @return 菜单视图对象
     */
    private MenuVO toVO(SysMenu m) {
        return new MenuVO(
                m.getId(),
                m.getParentId(),
                m.getCode(),
                m.getTitle(),
                m.getType(),
                m.getRoutePath(),
                m.getComponent(),
                m.getIcon(),
                m.getPermCode(),
                m.getOrderNo(),
                m.getVisible(),
                m.getCreatedAt()
        );
    }

    /** 新增或更新菜单权限请求参数 */
    public record MenuSaveReq(
            Long parentId,
            @NotBlank(message = "菜单编码不能为空")
            @Size(max = 100, message = "菜单编码长度不能超过100")
            String code,
            @NotBlank(message = "菜单名称不能为空")
            @Size(max = 100, message = "菜单名称长度不能超过100")
            String title,
            @NotBlank(message = "节点类型不能为空")
            String type,
            @Size(max = 200, message = "路由路径长度不能超过200")
            String routePath,
            @Size(max = 200, message = "组件路径长度不能超过200")
            String component,
            @Size(max = 64, message = "图标名称长度不能超过64")
            String icon,
            @Size(max = 100, message = "权限标识长度不能超过100")
            String permCode,
            @Min(value = 0, message = "排序号不能为负数")
            Integer orderNo,
            Boolean visible
    ) {
    }

    /** 菜单权限平铺视图对象 */
    public record MenuVO(
            Long id,
            Long parentId,
            String code,
            String title,
            String type,
            String routePath,
            String component,
            String icon,
            String permCode,
            Integer orderNo,
            Boolean visible,
            LocalDateTime createdAt
    ) {
    }

    /** 菜单权限树节点视图对象 */
    public record MenuTreeNodeVO(
            Long id,
            Long parentId,
            String code,
            String title,
            String type,
            String routePath,
            String component,
            String icon,
            String permCode,
            Integer orderNo,
            Boolean visible,
            LocalDateTime createdAt,
            List<MenuTreeNodeVO> children
    ) {
    }
}
