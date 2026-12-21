-- 阶段一：低代码 BI 平台核心表结构（数据集、报表、看板与发布版本快照）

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
