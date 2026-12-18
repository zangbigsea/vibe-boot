-- 补齐系统管理模块：部门管理与菜单管理菜单及按钮权限配置

-- 调整字典管理与审计日志排序号，使系统管理二级菜单保持清晰顺序
UPDATE sys_menu SET order_no = 5 WHERE code = 'system_dicts';
UPDATE sys_menu SET order_no = 6 WHERE code = 'system_audit';

-- 新增「部门管理」与「菜单管理」二级菜单（使用派生表避免 MySQL 1093 异常）
INSERT INTO sys_menu (parent_id, code, title, type, route_path, component, icon, perm_code, order_no, visible)
SELECT p.id, 'system_depts', '部门管理', 'MENU', '/system/depts', 'core/views/system/DeptManageView', 'OfficeBuilding', 'system:dept:list', 3, TRUE
FROM (SELECT id FROM sys_menu WHERE code = 'system') p;

INSERT INTO sys_menu (parent_id, code, title, type, route_path, component, icon, perm_code, order_no, visible)
SELECT p.id, 'system_menus', '菜单管理', 'MENU', '/system/menus', 'core/views/system/MenuManageView', 'Menu', 'system:menu:list', 4, TRUE
FROM (SELECT id FROM sys_menu WHERE code = 'system') p;

-- 新增「部门管理」按钮权限
INSERT INTO sys_menu (parent_id, code, title, type, route_path, component, icon, perm_code, order_no, visible)
SELECT p.id, 'system_dept_create', '新增部门', 'BUTTON', NULL, NULL, NULL, 'system:dept:create', 1, FALSE
FROM (SELECT id FROM sys_menu WHERE code = 'system_depts') p;

INSERT INTO sys_menu (parent_id, code, title, type, route_path, component, icon, perm_code, order_no, visible)
SELECT p.id, 'system_dept_update', '编辑部门', 'BUTTON', NULL, NULL, NULL, 'system:dept:update', 2, FALSE
FROM (SELECT id FROM sys_menu WHERE code = 'system_depts') p;

INSERT INTO sys_menu (parent_id, code, title, type, route_path, component, icon, perm_code, order_no, visible)
SELECT p.id, 'system_dept_delete', '删除部门', 'BUTTON', NULL, NULL, NULL, 'system:dept:delete', 3, FALSE
FROM (SELECT id FROM sys_menu WHERE code = 'system_depts') p;

-- 新增「菜单管理」按钮权限
INSERT INTO sys_menu (parent_id, code, title, type, route_path, component, icon, perm_code, order_no, visible)
SELECT p.id, 'system_menu_create', '新增菜单', 'BUTTON', NULL, NULL, NULL, 'system:menu:create', 1, FALSE
FROM (SELECT id FROM sys_menu WHERE code = 'system_menus') p;

INSERT INTO sys_menu (parent_id, code, title, type, route_path, component, icon, perm_code, order_no, visible)
SELECT p.id, 'system_menu_update', '编辑菜单', 'BUTTON', NULL, NULL, NULL, 'system:menu:update', 2, FALSE
FROM (SELECT id FROM sys_menu WHERE code = 'system_menus') p;

INSERT INTO sys_menu (parent_id, code, title, type, route_path, component, icon, perm_code, order_no, visible)
SELECT p.id, 'system_menu_delete', '删除菜单', 'BUTTON', NULL, NULL, NULL, 'system:menu:delete', 3, FALSE
FROM (SELECT id FROM sys_menu WHERE code = 'system_menus') p;
