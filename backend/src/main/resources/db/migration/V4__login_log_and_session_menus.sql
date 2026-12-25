-- 登录安全日志表（sys_login_log）及在线会话/登录日志菜单初始化脚本（H2 MODE=MySQL / MySQL 8 双库兼容）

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

-- 调整审计日志排序号并新增「在线会话」「登录日志」菜单与按钮权限（使用派生表避免 MySQL 1093）
UPDATE sys_menu SET order_no = 10 WHERE code = 'system_audit';

INSERT INTO sys_menu (parent_id, code, title, type, route_path, component, icon, perm_code, order_no, visible)
SELECT p.id, 'system_sessions', '在线会话', 'MENU', '/system/sessions', 'core/views/system/OnlineSessionView', 'Monitor', 'system:session:list', 8, TRUE
FROM (SELECT id FROM sys_menu WHERE code = 'system') p;

INSERT INTO sys_menu (parent_id, code, title, type, route_path, component, icon, perm_code, order_no, visible)
SELECT p.id, 'system_login_logs', '登录日志', 'MENU', '/system/login-logs', 'core/views/system/LoginLogView', 'Key', 'system:loginlog:list', 9, TRUE
FROM (SELECT id FROM sys_menu WHERE code = 'system') p;

INSERT INTO sys_menu (parent_id, code, title, type, route_path, component, icon, perm_code, order_no, visible)
SELECT p.id, 'system_session_kickout', '强制下线', 'BUTTON', NULL, NULL, NULL, 'system:session:kickout', 1, FALSE
FROM (SELECT id FROM sys_menu WHERE code = 'system_sessions') p;
