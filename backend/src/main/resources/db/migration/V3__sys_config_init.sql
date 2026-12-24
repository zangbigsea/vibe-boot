-- 系统参数配置表（sys_config）及系统管理菜单初始化脚本（H2 MODE=MySQL / MySQL 8 双库兼容）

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

-- 初始化内置核心参数（全部接入运行态生效）
INSERT INTO sys_config (config_key, config_name, config_value, value_type, config_group, built_in, is_public, remark) VALUES
    ('site.title', '系统名称', 'VibeBoot', 'STRING', 'SITE', TRUE, TRUE, '登录页、侧边栏品牌与浏览器标签页展示的系统名称'),
    ('site.subtitle', '系统副标题', 'AI-Native Java 应用脚手架', 'STRING', 'SITE', TRUE, TRUE, '登录页与浏览器标签页副标题说明'),
    ('security.captcha.enabled', '登录行为验证码开关', 'true', 'BOOLEAN', 'SECURITY', TRUE, FALSE, '控制登录时是否强制开启 Tianai 行为图像验证码（实时生效）'),
    ('security.login.max_failures', '登录失败锁定阈值', '5', 'NUMBER', 'SECURITY', TRUE, FALSE, '同一账号连续输错密码达到该次数后触发临时锁定（填 0 关闭锁定）'),
    ('security.login.lock_minutes', '账号临时锁定时长(分钟)', '15', 'NUMBER', 'SECURITY', TRUE, FALSE, '触发登录失败锁定后的自动解锁等待时长（1~1440 分钟）'),
    ('security.password.min_length', '密码最小长度', '6', 'NUMBER', 'SECURITY', TRUE, FALSE, '新增用户、修改密码及重置密码强制校验的最小长度（4~64 位）');

-- 调整审计日志排序号并新增「系统参数」菜单与按钮权限（使用派生表避免 MySQL 1093）
UPDATE sys_menu SET order_no = 8 WHERE code = 'system_audit';

INSERT INTO sys_menu (parent_id, code, title, type, route_path, component, icon, perm_code, order_no, visible)
SELECT p.id, 'system_configs', '系统参数', 'MENU', '/system/configs', 'core/views/system/ConfigManageView', 'Tools', 'system:config:list', 7, TRUE
FROM (SELECT id FROM sys_menu WHERE code = 'system') p;

INSERT INTO sys_menu (parent_id, code, title, type, route_path, component, icon, perm_code, order_no, visible)
SELECT p.id, 'system_config_create', '新增参数', 'BUTTON', NULL, NULL, NULL, 'system:config:create', 1, FALSE
FROM (SELECT id FROM sys_menu WHERE code = 'system_configs') p;

INSERT INTO sys_menu (parent_id, code, title, type, route_path, component, icon, perm_code, order_no, visible)
SELECT p.id, 'system_config_update', '编辑参数', 'BUTTON', NULL, NULL, NULL, 'system:config:update', 2, FALSE
FROM (SELECT id FROM sys_menu WHERE code = 'system_configs') p;

INSERT INTO sys_menu (parent_id, code, title, type, route_path, component, icon, perm_code, order_no, visible)
SELECT p.id, 'system_config_delete', '删除参数', 'BUTTON', NULL, NULL, NULL, 'system:config:delete', 3, FALSE
FROM (SELECT id FROM sys_menu WHERE code = 'system_configs') p;
