-- VibeBoot 核心底座与低代码 BI 平台初始化脚本（H2 MODE=MySQL / MySQL 8 双库兼容）
-- 包含：部门、角色、用户、菜单权限、数据字典、操作审计日志、文件管理、系统参数、登录安全日志及低代码 BI 核心表结构与演示种子数据

-- ============================================================================
-- 第一部分：核心系统与 RBAC 底座表结构
-- ============================================================================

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

CREATE TABLE sys_file (
    id BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '文件元数据主键ID',
    original_name VARCHAR(255) NOT NULL COMMENT '清洗后的原始文件名',
    stored_name VARCHAR(128) NOT NULL UNIQUE COMMENT '服务端UUID存储文件名',
    relative_path VARCHAR(500) NOT NULL COMMENT '相对存储路径（如 2026/12/uuid.png）',
    ext VARCHAR(32) NOT NULL COMMENT '小写文件扩展名（不含点）',
    content_type VARCHAR(128) NOT NULL COMMENT 'MIME 类型',
    size_bytes BIGINT NOT NULL COMMENT '文件大小（字节）',
    sha256 VARCHAR(64) NOT NULL COMMENT '文件内容 SHA-256 摘要',
    biz_type VARCHAR(64) DEFAULT 'general' COMMENT '业务归属分类（如 general/order/avatar）',
    biz_id VARCHAR(64) COMMENT '关联业务记录ID',
    storage_type VARCHAR(32) NOT NULL DEFAULT 'LOCAL' COMMENT '存储引擎类型（LOCAL/OSS/S3）',
    uploader_id BIGINT COMMENT '上传人用户ID',
    uploader_name VARCHAR(64) COMMENT '上传人显示名称',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
    created_by BIGINT COMMENT '创建人用户ID',
    updated_by BIGINT COMMENT '更新人用户ID',
    deleted BOOLEAN NOT NULL DEFAULT FALSE COMMENT '逻辑删除标记（true已删除）'
) COMMENT = '系统统一安全文件元数据表';

CREATE INDEX idx_sys_file_biz ON sys_file (biz_type, biz_id);
CREATE INDEX idx_sys_file_created ON sys_file (created_at);

CREATE TABLE sys_config (
    id BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '参数配置主键ID',
    config_key VARCHAR(100) NOT NULL UNIQUE COMMENT '参数唯一键名（如 site.title）',
    config_name VARCHAR(100) NOT NULL COMMENT '参数中文显示名称',
    config_value VARCHAR(2000) NOT NULL COMMENT '参数配置值',
    value_type VARCHAR(20) NOT NULL DEFAULT 'STRING' COMMENT '值类型（STRING字符串 / NUMBER数字 / BOOLEAN布尔 / JSON对象）',
    config_group VARCHAR(32) NOT NULL DEFAULT 'BUSINESS' COMMENT '参数分组（SITE站点配置 / SECURITY安全策略 / BUSINESS业务参数）',
    built_in BOOLEAN NOT NULL DEFAULT FALSE COMMENT '是否系统内置参数（true不可删除且键名/类型不可变更）',
    is_public BOOLEAN NOT NULL DEFAULT FALSE COMMENT '是否允许未登录匿名读取（仅限站点展示类非敏感参数）',
    remark VARCHAR(255) COMMENT '参数用途与取值说明',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
    created_by BIGINT COMMENT '创建人用户ID',
    updated_by BIGINT COMMENT '更新人用户ID',
    deleted BOOLEAN NOT NULL DEFAULT FALSE COMMENT '逻辑删除标记（true已删除）'
) COMMENT = '系统动态参数配置表';

CREATE INDEX idx_sys_config_group ON sys_config (config_group);
CREATE INDEX idx_sys_config_public ON sys_config (is_public);

CREATE TABLE sys_login_log (
    id BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '登录日志主键ID',
    user_id BIGINT COMMENT '关联用户ID（账号不存在时为空）',
    username VARCHAR(64) NOT NULL COMMENT '尝试登录或退出的用户名',
    event_type VARCHAR(24) NOT NULL DEFAULT 'LOGIN' COMMENT '事件类型（LOGIN登录 / LOGOUT主动退出 / KICKOUT强制下线）',
    status VARCHAR(24) NOT NULL COMMENT '认证结果状态（SUCCESS成功 / FAILURE失败 / LOCKED锁定拦截）',
    ip_address VARCHAR(64) COMMENT '客户端IP地址',
    browser VARCHAR(64) COMMENT '浏览器类型',
    os VARCHAR(64) COMMENT '操作系统类型',
    user_agent VARCHAR(500) COMMENT '原始User-Agent请求头',
    message VARCHAR(255) COMMENT '认证结果或失败原因描述',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '事件发生时间'
) COMMENT = '系统登录与会话安全日志表';

CREATE INDEX idx_sys_login_log_username ON sys_login_log (username);
CREATE INDEX idx_sys_login_log_status ON sys_login_log (status);
CREATE INDEX idx_sys_login_log_created_at ON sys_login_log (created_at);

-- ============================================================================
-- 第二部分：低代码 BI 平台表结构（数据集、报表、看板与发布版本快照）
-- ============================================================================

CREATE TABLE bi_dataset (
    id BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '数据集主键ID',
    code VARCHAR(64) NOT NULL COMMENT '数据集唯一编码（全小写字母/数字/下划线）',
    name VARCHAR(100) NOT NULL COMMENT '数据集名称',
    description VARCHAR(500) COMMENT '数据集业务说明',
    source_type VARCHAR(20) NOT NULL DEFAULT 'table' COMMENT '来源类型（table数据表视图 / safe_sql安全只读SQL）',
    source_table VARCHAR(100) COMMENT '物理表名或视图名（source_type=table时使用）',
    source_sql TEXT COMMENT '只读SQL语句（source_type=safe_sql时使用）',
    permission VARCHAR(100) NOT NULL DEFAULT 'bi:dataset:query' COMMENT '查询该数据集所需权限码',
    primary_date_field VARCHAR(64) COMMENT '主日期字段编码（用于自动推算同环比区间）',
    data_scope_enabled BOOLEAN NOT NULL DEFAULT TRUE COMMENT '是否启用行级数据权限隔离',
    dept_column VARCHAR(64) DEFAULT 'dept_id' COMMENT '部门ID物理列名',
    user_column VARCHAR(64) DEFAULT 'owner_id' COMMENT '负责人用户ID物理列名',
    config_json TEXT NOT NULL COMMENT '数据集结构化建模JSON（维度、指标、衍生公式、筛选器与SQL参数）',
    status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE' COMMENT '状态（ACTIVE启用 / DISABLED停用）',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
    created_by BIGINT COMMENT '创建人用户ID',
    updated_by BIGINT COMMENT '更新人用户ID',
    deleted BOOLEAN NOT NULL DEFAULT FALSE COMMENT '逻辑删除标记（true已删除）'
) COMMENT = '低代码BI数据集定义表';

CREATE INDEX idx_bi_dataset_code ON bi_dataset (code);
CREATE INDEX idx_bi_dataset_status ON bi_dataset (status);

CREATE TABLE bi_report (
    id BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '报表主键ID',
    code VARCHAR(64) NOT NULL COMMENT '报表唯一编码',
    title VARCHAR(100) NOT NULL COMMENT '报表显示标题',
    description VARCHAR(500) COMMENT '报表业务说明',
    dataset_code VARCHAR(64) NOT NULL COMMENT '关联数据集编码',
    report_type VARCHAR(20) NOT NULL DEFAULT 'SUMMARY' COMMENT '报表类型（DETAIL明细表 / SUMMARY分组汇总表 / PIVOT交叉透视表）',
    permission VARCHAR(100) NOT NULL COMMENT '访问该报表所需权限码',
    status VARCHAR(20) NOT NULL DEFAULT 'DRAFT' COMMENT '发布状态（DRAFT草稿 / PUBLISHED已发布 / OFFLINE已下线）',
    current_version INT NOT NULL DEFAULT 0 COMMENT '当前已发布版本号（0表示未发布）',
    mount_menu BOOLEAN NOT NULL DEFAULT TRUE COMMENT '发布后是否挂载到数据分析目录菜单',
    menu_icon VARCHAR(64) DEFAULT 'Document' COMMENT '菜单图标名称',
    menu_order INT NOT NULL DEFAULT 20 COMMENT '菜单显示排序号',
    draft_config_json TEXT NOT NULL COMMENT '草稿态报表配置JSON',
    published_config_json TEXT COMMENT '已发布态报表配置JSON快照',
    published_at TIMESTAMP COMMENT '最近一次发布时间',
    published_by BIGINT COMMENT '最近一次发布人用户ID',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
    created_by BIGINT COMMENT '创建人用户ID',
    updated_by BIGINT COMMENT '更新人用户ID',
    deleted BOOLEAN NOT NULL DEFAULT FALSE COMMENT '逻辑删除标记（true已删除）'
) COMMENT = '低代码BI报表定义表';

CREATE INDEX idx_bi_report_code ON bi_report (code);
CREATE INDEX idx_bi_report_status ON bi_report (status);

CREATE TABLE bi_dashboard (
    id BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '看板主键ID',
    code VARCHAR(64) NOT NULL COMMENT '看板唯一编码',
    title VARCHAR(100) NOT NULL COMMENT '看板显示标题',
    description VARCHAR(500) COMMENT '看板业务说明',
    permission VARCHAR(100) NOT NULL COMMENT '访问该看板所需权限码',
    theme VARCHAR(20) NOT NULL DEFAULT 'LIGHT' COMMENT '看板主题模式（LIGHT浅色标准 / DARK深色大屏）',
    status VARCHAR(20) NOT NULL DEFAULT 'DRAFT' COMMENT '发布状态（DRAFT草稿 / PUBLISHED已发布 / OFFLINE已下线）',
    current_version INT NOT NULL DEFAULT 0 COMMENT '当前已发布版本号（0表示未发布）',
    mount_menu BOOLEAN NOT NULL DEFAULT TRUE COMMENT '发布后是否挂载到数据分析目录菜单',
    menu_icon VARCHAR(64) DEFAULT 'DataAnalysis' COMMENT '菜单图标名称',
    menu_order INT NOT NULL DEFAULT 10 COMMENT '菜单显示排序号',
    draft_config_json TEXT NOT NULL COMMENT '草稿态看板配置JSON',
    published_config_json TEXT COMMENT '已发布态看板配置JSON快照',
    published_at TIMESTAMP COMMENT '最近一次发布时间',
    published_by BIGINT COMMENT '最近一次发布人用户ID',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
    created_by BIGINT COMMENT '创建人用户ID',
    updated_by BIGINT COMMENT '更新人用户ID',
    deleted BOOLEAN NOT NULL DEFAULT FALSE COMMENT '逻辑删除标记（true已删除）'
) COMMENT = '低代码BI看板定义表';

CREATE INDEX idx_bi_dashboard_code ON bi_dashboard (code);
CREATE INDEX idx_bi_dashboard_status ON bi_dashboard (status);

CREATE TABLE bi_publish_version (
    id BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '发布版本快照主键ID',
    resource_type VARCHAR(20) NOT NULL COMMENT '资源类型（REPORT报表 / DASHBOARD看板）',
    resource_id BIGINT NOT NULL COMMENT '关联报表或看板主键ID',
    resource_code VARCHAR(64) NOT NULL COMMENT '关联报表或看板编码',
    version_no INT NOT NULL COMMENT '递增发布版本号（v1, v2...）',
    title VARCHAR(100) NOT NULL COMMENT '发布时的资源标题',
    config_json TEXT NOT NULL COMMENT '该版本完整配置JSON快照',
    remark VARCHAR(255) COMMENT '版本发布说明',
    published_by BIGINT COMMENT '发布人用户ID',
    published_by_name VARCHAR(64) COMMENT '发布人显示名称',
    published_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '发布时间',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
    created_by BIGINT COMMENT '创建人用户ID',
    updated_by BIGINT COMMENT '更新人用户ID',
    deleted BOOLEAN NOT NULL DEFAULT FALSE COMMENT '逻辑删除标记（true已删除）'
) COMMENT = '低代码BI报表与看板发布版本快照表';

CREATE INDEX idx_bi_ver_res ON bi_publish_version (resource_type, resource_id, version_no);

-- ============================================================================
-- 第三部分：初始化演示种子数据
-- ============================================================================

-- 初始化组织架构演示部门（ID 1~8，前 3 个顺序固定以兼容核心测试用例）
INSERT INTO sys_dept (parent_id, name, ancestors, order_no, status) VALUES
    (0, '总部', '0', 1, 'ACTIVE'),
    (1, '销售部', '0,1', 2, 'ACTIVE'),
    (2, '华东分部', '0,1,2', 1, 'ACTIVE'),
    (2, '华南分部', '0,1,2', 2, 'ACTIVE'),
    (2, '华北分部', '0,1,2', 3, 'ACTIVE'),
    (2, '西部分部', '0,1,2', 4, 'ACTIVE'),
    (1, '产品技术部', '0,1', 3, 'ACTIVE'),
    (1, '运营分析部', '0,1', 4, 'ACTIVE');

-- 初始化系统角色（ID 1~5，前 3 个为内置基础角色）
INSERT INTO sys_role (code, name, data_scope, status, remark) VALUES
    ('SUPER_ADMIN', '超级管理员', 'ALL', 'ACTIVE', '系统内置最高权限角色'),
    ('DEPT_MANAGER', '部门经理', 'DEPT_AND_CHILD', 'ACTIVE', '可查看本部门及下级部门数据'),
    ('SALES_USER', '业务员', 'SELF', 'ACTIVE', '仅查看本人负责的数据'),
    ('BI_ANALYST', '数据分析师', 'ALL', 'ACTIVE', '面向经营分析，可查看全部门数据分析内容'),
    ('DEPT_VIEWER', '部门专员', 'DEPT', 'ACTIVE', '仅查看本部门业务数据');

-- 初始化系统核心菜单与按钮权限（ID 1~33，包含部门、菜单、文件、系统参数、在线会话与登录日志）
INSERT INTO sys_menu (parent_id, code, title, type, route_path, component, icon, perm_code, order_no, visible) VALUES
    (0, 'home', '工作台', 'MENU', '/', 'core/views/HomeView', 'HomeFilled', NULL, 1, TRUE),
    (0, 'system', '系统管理', 'DIR', '/system', NULL, 'Setting', NULL, 90, TRUE);

INSERT INTO sys_menu (parent_id, code, title, type, route_path, component, icon, perm_code, order_no, visible) VALUES
    (2, 'system_users', '用户管理', 'MENU', '/system/users', 'core/views/system/UserManageView', 'User', 'system:user:list', 1, TRUE),
    (2, 'system_roles', '角色管理', 'MENU', '/system/roles', 'core/views/system/RoleManageView', 'Avatar', 'system:role:list', 2, TRUE),
    (2, 'system_depts', '部门管理', 'MENU', '/system/depts', 'core/views/system/DeptManageView', 'OfficeBuilding', 'system:dept:list', 3, TRUE),
    (2, 'system_menus', '菜单管理', 'MENU', '/system/menus', 'core/views/system/MenuManageView', 'Menu', 'system:menu:list', 4, TRUE),
    (2, 'system_dicts', '字典管理', 'MENU', '/system/dicts', 'core/views/system/DictManageView', 'Collection', 'system:dict:list', 5, TRUE),
    (2, 'system_audit', '审计日志', 'MENU', '/system/audit-logs', 'core/views/system/AuditLogView', 'Tickets', 'system:audit:list', 10, TRUE),
    (2, 'system_files', '文件管理', 'MENU', '/system/files', 'core/views/system/FileManageView', 'FolderOpened', 'system:file:list', 6, TRUE),
    (2, 'system_configs', '系统参数', 'MENU', '/system/configs', 'core/views/system/ConfigManageView', 'Tools', 'system:config:list', 7, TRUE),
    (2, 'system_sessions', '在线会话', 'MENU', '/system/sessions', 'core/views/system/OnlineSessionView', 'Monitor', 'system:session:list', 8, TRUE),
    (2, 'system_login_logs', '登录日志', 'MENU', '/system/login-logs', 'core/views/system/LoginLogView', 'Key', 'system:loginlog:list', 9, TRUE);

INSERT INTO sys_menu (parent_id, code, title, type, route_path, component, icon, perm_code, order_no, visible) VALUES
    (3, 'system_user_create', '新增用户', 'BUTTON', NULL, NULL, NULL, 'system:user:create', 1, FALSE),
    (3, 'system_user_update', '编辑用户', 'BUTTON', NULL, NULL, NULL, 'system:user:update', 2, FALSE),
    (3, 'system_user_delete', '删除用户', 'BUTTON', NULL, NULL, NULL, 'system:user:delete', 3, FALSE),
    (4, 'system_role_create', '新增角色', 'BUTTON', NULL, NULL, NULL, 'system:role:create', 1, FALSE),
    (4, 'system_role_update', '编辑角色', 'BUTTON', NULL, NULL, NULL, 'system:role:update', 2, FALSE),
    (4, 'system_role_delete', '删除角色', 'BUTTON', NULL, NULL, NULL, 'system:role:delete', 3, FALSE),
    (5, 'system_dept_create', '新增部门', 'BUTTON', NULL, NULL, NULL, 'system:dept:create', 1, FALSE),
    (5, 'system_dept_update', '编辑部门', 'BUTTON', NULL, NULL, NULL, 'system:dept:update', 2, FALSE),
    (5, 'system_dept_delete', '删除部门', 'BUTTON', NULL, NULL, NULL, 'system:dept:delete', 3, FALSE),
    (6, 'system_menu_create', '新增菜单', 'BUTTON', NULL, NULL, NULL, 'system:menu:create', 1, FALSE),
    (6, 'system_menu_update', '编辑菜单', 'BUTTON', NULL, NULL, NULL, 'system:menu:update', 2, FALSE),
    (6, 'system_menu_delete', '删除菜单', 'BUTTON', NULL, NULL, NULL, 'system:menu:delete', 3, FALSE),
    (7, 'system_dict_create', '新增字典', 'BUTTON', NULL, NULL, NULL, 'system:dict:create', 1, FALSE),
    (7, 'system_dict_update', '编辑字典', 'BUTTON', NULL, NULL, NULL, 'system:dict:update', 2, FALSE),
    (7, 'system_dict_delete', '删除字典', 'BUTTON', NULL, NULL, NULL, 'system:dict:delete', 3, FALSE),
    (9, 'system_file_upload', '上传文件', 'BUTTON', NULL, NULL, NULL, 'system:file:upload', 1, FALSE),
    (9, 'system_file_delete', '删除文件', 'BUTTON', NULL, NULL, NULL, 'system:file:delete', 2, FALSE),
    (10, 'system_config_create', '新增参数', 'BUTTON', NULL, NULL, NULL, 'system:config:create', 1, FALSE),
    (10, 'system_config_update', '编辑参数', 'BUTTON', NULL, NULL, NULL, 'system:config:update', 2, FALSE),
    (10, 'system_config_delete', '删除参数', 'BUTTON', NULL, NULL, NULL, 'system:config:delete', 3, FALSE),
    (11, 'system_session_kickout', '强制下线', 'BUTTON', NULL, NULL, NULL, 'system:session:kickout', 1, FALSE);

-- 初始化数据字典类型（6 组）
INSERT INTO sys_dict_type (code, name, status, remark) VALUES
    ('sys_common_status', '通用状态', 'ACTIVE', '系统通用启用/停用状态'),
    ('biz_region', '销售大区', 'ACTIVE', '业务区域划分'),
    ('biz_order_status', '订单状态', 'ACTIVE', '示例订单生命周期状态'),
    ('biz_customer_level', '客户等级', 'ACTIVE', '客户价值分层等级'),
    ('biz_pay_channel', '结算方式', 'ACTIVE', '订单常用结算与收款方式'),
    ('sys_notice_type', '通知类型', 'ACTIVE', '站内公告与消息分类');

-- 初始化数据字典明细（21 项）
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
    ('biz_order_status', '已取消', 'CANCELLED', 'info', 4, 'ACTIVE'),
    ('biz_customer_level', '战略客户', 'STRATEGIC', 'danger', 1, 'ACTIVE'),
    ('biz_customer_level', '核心客户', 'KEY', 'primary', 2, 'ACTIVE'),
    ('biz_customer_level', '成长客户', 'GROWTH', 'success', 3, 'ACTIVE'),
    ('biz_customer_level', '普通客户', 'NORMAL', 'info', 4, 'ACTIVE'),
    ('biz_pay_channel', '对公转账', 'BANK_TRANSFER', 'primary', 1, 'ACTIVE'),
    ('biz_pay_channel', '在线支付', 'ONLINE_PAY', 'success', 2, 'ACTIVE'),
    ('biz_pay_channel', '信用账期', 'CREDIT_TERM', 'warning', 3, 'ACTIVE'),
    ('sys_notice_type', '系统公告', 'ANNOUNCEMENT', 'primary', 1, 'ACTIVE'),
    ('sys_notice_type', '版本更新', 'RELEASE', 'success', 2, 'ACTIVE'),
    ('sys_notice_type', '安全提醒', 'SECURITY', 'danger', 3, 'ACTIVE'),
    ('sys_notice_type', '运维通知', 'OPS', 'warning', 4, 'ACTIVE');

-- 初始化操作审计日志演示数据（15 条，便于开箱演示列表检索与分页）
INSERT INTO sys_audit_log (user_id, username, action, http_method, request_path, status, duration_ms, error_msg, created_at) VALUES
    (1, 'admin', '用户登录', 'POST', '/api/auth/login', 200, 128, NULL, '2026-12-15 09:10:00'),
    (1, 'admin', '新增部门', 'POST', '/api/system/depts', 200, 42, NULL, '2026-12-15 09:32:18'),
    (1, 'admin', '新增角色', 'POST', '/api/system/roles', 200, 38, NULL, '2026-12-15 10:05:44'),
    (1, 'admin', '新增字典类型', 'POST', '/api/system/dicts/types', 200, 29, NULL, '2026-12-16 11:20:10'),
    (1, 'admin', '新增字典项', 'POST', '/api/system/dicts/biz_customer_level/items', 200, 24, NULL, '2026-12-16 11:24:36'),
    (2, 'manager', '用户登录', 'POST', '/api/auth/login', 200, 115, NULL, '2026-12-17 08:55:12'),
    (2, 'manager', '新增示例订单', 'POST', '/api/sample/orders', 200, 56, NULL, '2026-12-17 10:12:08'),
    (3, 'demo', '用户登录', 'POST', '/api/auth/login', 200, 108, NULL, '2026-12-17 13:40:25'),
    (3, 'demo', '更新示例订单', 'PUT', '/api/sample/orders/29', 200, 47, NULL, '2026-12-17 14:08:52'),
    (4, 'alice', '用户登录', 'POST', '/api/auth/login', 200, 119, NULL, '2026-12-18 09:03:17'),
    (4, 'alice', '新增示例订单', 'POST', '/api/sample/orders', 200, 51, NULL, '2026-12-18 11:15:40'),
    (5, 'bob', '用户登录', 'POST', '/api/auth/login', 200, 122, NULL, '2026-12-19 09:20:03'),
    (1, 'admin', '发布 BI 报表', 'POST', '/api/bi/reports/1/publish', 200, 94, NULL, '2026-12-19 15:42:11'),
    (1, 'admin', '发布 BI 看板', 'POST', '/api/bi/dashboards/manage/1/publish', 200, 136, NULL, '2026-12-20 10:18:30'),
    (1, 'admin', '更新菜单权限', 'PUT', '/api/system/menus/6', 200, 39, NULL, '2026-12-20 17:45:00');

-- 初始化内置系统动态参数（全部接入运行态生效）
INSERT INTO sys_config (config_key, config_name, config_value, value_type, config_group, built_in, is_public, remark) VALUES
    ('site.title', '系统名称', 'VibeBoot', 'STRING', 'SITE', TRUE, TRUE, '登录页、侧边栏品牌与浏览器标签页展示的系统名称'),
    ('site.subtitle', '系统副标题', 'AI-Native Java 应用脚手架', 'STRING', 'SITE', TRUE, TRUE, '登录页与浏览器标签页副标题说明'),
    ('security.captcha.enabled', '登录行为验证码开关', 'true', 'BOOLEAN', 'SECURITY', TRUE, FALSE, '控制登录时是否强制开启 Tianai 行为图像验证码（实时生效）'),
    ('security.login.max_failures', '登录失败锁定阈值', '5', 'NUMBER', 'SECURITY', TRUE, FALSE, '同一账号连续输错密码达到该次数后触发临时锁定（填 0 关闭锁定）'),
    ('security.login.lock_minutes', '账号临时锁定时长(分钟)', '15', 'NUMBER', 'SECURITY', TRUE, FALSE, '触发登录失败锁定后的自动解锁等待时长（1~1440 分钟）'),
    ('security.password.min_length', '密码最小长度', '6', 'NUMBER', 'SECURITY', TRUE, FALSE, '新增用户、修改密码及重置密码强制校验的最小长度（4~64 位）');
