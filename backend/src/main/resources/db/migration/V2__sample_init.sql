-- 黄金业务切片范例初始化脚本：示例销售订单表

CREATE TABLE biz_sample_order (
    id BIGINT AUTO_INCREMENT PRIMARY KEY COMMENT '订单主键ID',
    order_no VARCHAR(64) NOT NULL UNIQUE COMMENT '订单编号（唯一）',
    customer_name VARCHAR(100) NOT NULL COMMENT '客户名称',
    region VARCHAR(32) NOT NULL COMMENT '销售大区编码（关联字典 biz_region）',
    amount DECIMAL(18, 2) NOT NULL COMMENT '订单金额（元）',
    status VARCHAR(32) NOT NULL DEFAULT 'PENDING' COMMENT '订单状态（关联字典 biz_order_status）',
    order_date DATE NOT NULL COMMENT '下单日期',
    remark VARCHAR(255) COMMENT '订单备注',
    dept_id BIGINT COMMENT '归属部门ID（用于部门级数据权限隔离）',
    owner_id BIGINT COMMENT '负责人用户ID（用于个人级数据权限隔离）',
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '更新时间',
    created_by BIGINT COMMENT '创建人用户ID',
    updated_by BIGINT COMMENT '更新人用户ID',
    deleted BOOLEAN NOT NULL DEFAULT FALSE COMMENT '逻辑删除标记'
) COMMENT = '示例销售订单表（黄金业务切片范例）';

-- 初始化跨越不同部门与负责人的演示订单，用于验证 ALL / DEPT_AND_CHILD / SELF 数据权限
INSERT INTO biz_sample_order (order_no, customer_name, region, amount, status, order_date, remark, dept_id, owner_id) VALUES
    ('ORD-2026-001', '星河科技有限公司', 'NORTH', 128000.00, 'COMPLETED', '2026-10-12', '年度框架采购首单', 1, 1),
    ('ORD-2026-002', '南山智能制造', 'SOUTH', 86500.00, 'CONFIRMED', '2026-10-28', '产线数字化改造二期', 2, 2),
    ('ORD-2026-003', '浦江数科集团', 'EAST', 54000.00, 'COMPLETED', '2026-11-05', '标准版 SaaS 订阅', 3, 3),
    ('ORD-2026-004', '苏州精密机电', 'EAST', 42300.00, 'PENDING', '2026-11-18', '待客户财务确认回款节点', 3, 3),
    ('ORD-2026-005', '成都云端物流', 'WEST', 69000.00, 'CONFIRMED', '2026-12-01', '西南仓储系统增购', 2, 2),
    ('ORD-2026-006', '杭州新零售有限公司', 'EAST', 93200.00, 'PENDING', '2026-12-10', '华东区域重点跟进客户', 3, 2);
