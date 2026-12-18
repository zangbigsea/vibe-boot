-- 核心底座初始化脚本：部门、角色、用户、菜单权限、数据字典与操作审计日志表

CREATE TABLE sys_dept (
    id BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '部门主键ID',
    parent_id BIGINT NOT NULL DEFAULT 0 COMMENT '上级部门ID（0表示顶级部门）',
    name VARCHAR(100) NOT NULL COMMENT '部门名称',
    ancestors VARCHAR(255) NOT NULL DEFAULT '0' COMMENT '祖级部门ID路径（逗号分隔，如 0,1）',
    order_no INT NOT NULL DEFAULT 0 COMMENT '显示排序号',
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' COMMENT '状态（ACTIVE启用 / DISABLED停用）',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
    created_by BIGINT COMMENT '创建人用户ID',
    updated_by BIGINT COMMENT '更新人用户ID',
    deleted BOOLEAN NOT NULL DEFAULT FALSE COMMENT '逻辑删除标记（true已删除）'
) COMMENT = '系统部门表';

CREATE TABLE sys_role (
    id BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '角色主键ID',
    code VARCHAR(64) NOT NULL UNIQUE COMMENT '角色唯一编码（如 SUPER_ADMIN）',
    name VARCHAR(64) NOT NULL COMMENT '角色名称',
    data_scope VARCHAR(32) NOT NULL DEFAULT 'SELF' COMMENT '数据权限范围（ALL/DEPT_AND_CHILD/DEPT/SELF）',
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' COMMENT '状态（ACTIVE启用 / DISABLED停用）',
    remark VARCHAR(255) COMMENT '角色描述备注',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
    created_by BIGINT COMMENT '创建人用户ID',
    updated_by BIGINT COMMENT '更新人用户ID',
    deleted BOOLEAN NOT NULL DEFAULT FALSE COMMENT '逻辑删除标记'
) COMMENT = '系统角色表';

CREATE TABLE sys_user (
    id BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '用户主键ID',
    dept_id BIGINT NOT NULL COMMENT '所属部门ID',
    username VARCHAR(64) NOT NULL UNIQUE COMMENT '登录用户名（唯一）',
    password_hash VARCHAR(200) NOT NULL COMMENT 'BCrypt 加密后的密码哈希',
    nickname VARCHAR(64) NOT NULL COMMENT '用户昵称/姓名',
    email VARCHAR(120) COMMENT '电子邮箱',
    phone VARCHAR(32) COMMENT '手机号码',
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' COMMENT '账号状态（ACTIVE启用 / DISABLED停用）',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
    created_by BIGINT COMMENT '创建人用户ID',
    updated_by BIGINT COMMENT '更新人用户ID',
    deleted BOOLEAN NOT NULL DEFAULT FALSE COMMENT '逻辑删除标记'
) COMMENT = '系统用户表';

CREATE TABLE sys_menu (
    id BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '菜单/权限主键ID',
    parent_id BIGINT NOT NULL DEFAULT 0 COMMENT '父级菜单ID（0表示顶级）',
    code VARCHAR(100) NOT NULL UNIQUE COMMENT '菜单或按钮唯一标识编码',
    title VARCHAR(100) NOT NULL COMMENT '菜单/按钮显示名称',
    type VARCHAR(20) NOT NULL COMMENT '节点类型（DIR目录 / MENU菜单 / BUTTON按钮）',
    route_path VARCHAR(200) COMMENT '前端路由地址',
    component VARCHAR(200) COMMENT '前端视图组件路径（不含.vue后缀）',
    icon VARCHAR(64) COMMENT 'Element Plus 图标名称',
    perm_code VARCHAR(100) COMMENT '权限标识码（如 system:user:list）',
    order_no INT NOT NULL DEFAULT 0 COMMENT '显示排序号',
    visible BOOLEAN NOT NULL DEFAULT TRUE COMMENT '是否在侧边栏显示',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
    created_by BIGINT COMMENT '创建人用户ID',
    updated_by BIGINT COMMENT '更新人用户ID',
    deleted BOOLEAN NOT NULL DEFAULT FALSE COMMENT '逻辑删除标记'
) COMMENT = '系统菜单与权限表';

CREATE TABLE sys_user_role (
    user_id BIGINT NOT NULL COMMENT '用户ID',
    role_id BIGINT NOT NULL COMMENT '角色ID',
    PRIMARY KEY (user_id, role_id)
) COMMENT = '用户与角色关联表';

CREATE TABLE sys_role_menu (
    role_id BIGINT NOT NULL COMMENT '角色ID',
    menu_id BIGINT NOT NULL COMMENT '菜单或权限ID',
    PRIMARY KEY (role_id, menu_id)
) COMMENT = '角色与菜单权限关联表';

CREATE TABLE sys_dict_type (
    id BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '字典类型主键ID',
    code VARCHAR(64) NOT NULL UNIQUE COMMENT '字典类型唯一编码',
    name VARCHAR(100) NOT NULL COMMENT '字典类型名称',
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' COMMENT '状态（ACTIVE启用 / DISABLED停用）',
    remark VARCHAR(255) COMMENT '备注说明',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
    created_by BIGINT COMMENT '创建人用户ID',
    updated_by BIGINT COMMENT '更新人用户ID',
    deleted BOOLEAN NOT NULL DEFAULT FALSE COMMENT '逻辑删除标记'
) COMMENT = '系统数据字典类型表';

CREATE TABLE sys_dict_data (
    id BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '字典数据项主键ID',
    dict_code VARCHAR(64) NOT NULL COMMENT '所属字典类型编码',
    label VARCHAR(100) NOT NULL COMMENT '字典显示标签',
    item_value VARCHAR(100) NOT NULL COMMENT '字典实际存储值',
    tag_type VARCHAR(32) COMMENT '前端 Tag 样式（primary/success/warning/danger/info）',
    order_no INT NOT NULL DEFAULT 0 COMMENT '显示排序号',
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' COMMENT '状态（ACTIVE启用 / DISABLED停用）',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
    created_by BIGINT COMMENT '创建人用户ID',
    updated_by BIGINT COMMENT '更新人用户ID',
    deleted BOOLEAN NOT NULL DEFAULT FALSE COMMENT '逻辑删除标记'
) COMMENT = '系统数据字典明细表';

CREATE TABLE sys_audit_log (
    id BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '审计日志主键ID',
    user_id BIGINT COMMENT '操作人用户ID',
    username VARCHAR(64) COMMENT '操作人用户名',
    action VARCHAR(128) NOT NULL COMMENT '业务操作描述',
    http_method VARCHAR(16) COMMENT 'HTTP 请求方法',
    request_path VARCHAR(255) COMMENT '请求 URI 路径',
    status INT NOT NULL DEFAULT 200 COMMENT '执行结果状态码（200成功 / 500异常）',
    duration_ms BIGINT NOT NULL DEFAULT 0 COMMENT '请求执行耗时（毫秒）',
    error_msg VARCHAR(500) COMMENT '异常错误信息（截断至500字符）',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '操作发生时间'
) COMMENT = '系统操作审计日志表';

-- 初始化演示部门数据（ID 依次为 1, 2, 3）
INSERT INTO sys_dept (parent_id, name, ancestors, order_no, status) VALUES
    (0, '总部', '0', 1, 'ACTIVE'),
    (1, '销售部', '0,1', 2, 'ACTIVE'),
    (2, '华东分部', '0,1,2', 3, 'ACTIVE');

-- 初始化系统内置角色（ID 依次为 1, 2, 3）
INSERT INTO sys_role (code, name, data_scope, status, remark) VALUES
    ('SUPER_ADMIN', '超级管理员', 'ALL', 'ACTIVE', '系统内置最高权限角色'),
    ('DEPT_MANAGER', '部门经理', 'DEPT_AND_CHILD', 'ACTIVE', '可查看本部门及下级部门数据'),
    ('SALES_USER', '业务员', 'SELF', 'ACTIVE', '仅查看本人负责的数据');

-- 初始化系统核心菜单与按钮权限
INSERT INTO sys_menu (parent_id, code, title, type, route_path, component, icon, perm_code, order_no, visible) VALUES
    (0, 'home', '工作台', 'MENU', '/', 'core/views/HomeView', 'HomeFilled', NULL, 1, TRUE),
    (0, 'system', '系统管理', 'DIR', '/system', NULL, 'Setting', NULL, 90, TRUE);

INSERT INTO sys_menu (parent_id, code, title, type, route_path, component, icon, perm_code, order_no, visible) VALUES
    (2, 'system_users', '用户管理', 'MENU', '/system/users', 'core/views/system/UserManageView', 'User', 'system:user:list', 1, TRUE),
    (2, 'system_roles', '角色管理', 'MENU', '/system/roles', 'core/views/system/RoleManageView', 'Avatar', 'system:role:list', 2, TRUE),
    (2, 'system_dicts', '字典管理', 'MENU', '/system/dicts', 'core/views/system/DictManageView', 'Collection', 'system:dict:list', 3, TRUE),
    (2, 'system_audit', '审计日志', 'MENU', '/system/audit-logs', 'core/views/system/AuditLogView', 'Tickets', 'system:audit:list', 4, TRUE);

INSERT INTO sys_menu (parent_id, code, title, type, route_path, component, icon, perm_code, order_no, visible) VALUES
    (3, 'system_user_create', '新增用户', 'BUTTON', NULL, NULL, NULL, 'system:user:create', 1, FALSE),
    (3, 'system_user_update', '编辑用户', 'BUTTON', NULL, NULL, NULL, 'system:user:update', 2, FALSE),
    (3, 'system_user_delete', '删除用户', 'BUTTON', NULL, NULL, NULL, 'system:user:delete', 3, FALSE),
    (4, 'system_role_create', '新增角色', 'BUTTON', NULL, NULL, NULL, 'system:role:create', 1, FALSE),
    (4, 'system_role_update', '编辑角色', 'BUTTON', NULL, NULL, NULL, 'system:role:update', 2, FALSE),
    (4, 'system_role_delete', '删除角色', 'BUTTON', NULL, NULL, NULL, 'system:role:delete', 3, FALSE),
    (5, 'system_dict_create', '新增字典', 'BUTTON', NULL, NULL, NULL, 'system:dict:create', 1, FALSE),
    (5, 'system_dict_update', '编辑字典', 'BUTTON', NULL, NULL, NULL, 'system:dict:update', 2, FALSE),
    (5, 'system_dict_delete', '删除字典', 'BUTTON', NULL, NULL, NULL, 'system:dict:delete', 3, FALSE);

-- 初始化常用数据字典
INSERT INTO sys_dict_type (code, name, status, remark) VALUES
    ('sys_common_status', '通用状态', 'ACTIVE', '系统通用启用/停用状态'),
    ('biz_region', '销售大区', 'ACTIVE', '业务区域划分'),
    ('biz_order_status', '订单状态', 'ACTIVE', '示例订单生命周期状态');

INSERT INTO sys_dict_data (dict_code, label, item_value, tag_type, order_no, status) VALUES
    ('sys_common_status', '启用', 'ACTIVE', 'success', 1, 'ACTIVE'),
    ('sys_common_status', '停用', 'DISABLED', 'info', 2, 'ACTIVE'),
    ('biz_region', '华东', 'EAST', 'primary', 1, 'ACTIVE'),
    ('biz_region', '华南', 'SOUTH', 'success', 2, 'ACTIVE'),
    ('biz_region', '华北', 'NORTH', 'warning', 3, 'ACTIVE'),
    ('biz_region', '西部', 'WEST', 'info', 4, 'ACTIVE'),
    ('biz_order_status', '待处理', 'PENDING', 'warning', 1, 'ACTIVE'),
    ('biz_order_status', '已确认', 'CONFIRMED', 'primary', 2, 'ACTIVE'),
    ('biz_order_status', '已完成', 'COMPLETED', 'success', 3, 'ACTIVE'),
    ('biz_order_status', '已取消', 'CANCELLED', 'info', 4, 'ACTIVE');
