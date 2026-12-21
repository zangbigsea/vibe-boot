-- 黄金业务切片范例初始化脚本：示例销售订单表与 6 个月多维演示数据（共 30 笔）
-- 说明：
--   全量合计（admin ALL）：30 笔，总额 2,560,000.00 元
--   demo（owner_id=3 SELF）：6 笔（002/006/013/018/022/029），总额 400,000.00 元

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

CREATE INDEX idx_sample_order_date ON biz_sample_order (order_date);
CREATE INDEX idx_sample_order_region_status ON biz_sample_order (region, status);
CREATE INDEX idx_sample_order_dept_owner ON biz_sample_order (dept_id, owner_id);

-- 2026-07（合计 364,000.00 元）
INSERT INTO biz_sample_order (order_no, customer_name, region, amount, status, order_date, remark, dept_id, owner_id) VALUES
    ('ORD-2026-001', '星河科技有限公司', 'NORTH', 128000.00, 'COMPLETED', '2026-07-08', '年度框架采购首单', 1, 1),
    ('ORD-2026-002', '浦江数科集团', 'EAST', 68000.00, 'COMPLETED', '2026-07-14', '标准版 SaaS 订阅', 3, 3),
    ('ORD-2026-003', '岭南智能装备', 'SOUTH', 75000.00, 'COMPLETED', '2026-07-19', '车间数据采集节点采购', 4, 4),
    ('ORD-2026-004', '川西智慧农业', 'WEST', 52000.00, 'COMPLETED', '2026-07-24', '冷链溯源云平台上线', 6, 6),
    ('ORD-2026-005', '海河医疗器械', 'NORTH', 41000.00, 'CANCELLED', '2026-07-29', '客户预算调整取消订单', 5, 5),

-- 2026-08（合计 410,000.00 元）
    ('ORD-2026-006', '苏州精密机电', 'EAST', 82000.00, 'COMPLETED', '2026-08-05', 'MES 接口与报表定制', 3, 3),
    ('ORD-2026-007', '珠江生物医药', 'SOUTH', 94000.00, 'COMPLETED', '2026-08-11', '合规审计模块增购', 4, 4),
    ('ORD-2026-008', '渤海能源集团', 'NORTH', 112000.00, 'COMPLETED', '2026-08-17', '总部数据看板一期', 5, 5),
    ('ORD-2026-009', '蓉城冷链物流', 'WEST', 63000.00, 'CONFIRMED', '2026-08-22', '多仓调度权限模块', 6, 6),
    ('ORD-2026-010', '宁波港务数科', 'EAST', 59000.00, 'COMPLETED', '2026-08-28', '港口作业监控集成', 2, 2),

-- 2026-09（合计 400,000.00 元）
    ('ORD-2026-011', '华亭金融信息', 'EAST', 105000.00, 'COMPLETED', '2026-09-04', '企业级私有化部署许可', 1, 1),
    ('ORD-2026-012', '南山智能制造', 'SOUTH', 88000.00, 'COMPLETED', '2026-09-10', '产线数字化改造二期', 2, 2),
    ('ORD-2026-013', '无锡物联网中心', 'EAST', 64000.00, 'COMPLETED', '2026-09-16', '设备运行日报定制', 3, 3),
    ('ORD-2026-014', '燕山新材料科技', 'NORTH', 96000.00, 'CONFIRMED', '2026-09-21', '研发工时与成本分析', 5, 5),
    ('ORD-2026-015', '秦岭文旅集团', 'WEST', 47000.00, 'CANCELLED', '2026-09-27', '招标延期取消本次订单', 6, 6),

-- 2026-10（合计 440,000.00 元）
    ('ORD-2026-016', '京津冀数字政务', 'NORTH', 135000.00, 'COMPLETED', '2026-10-09', '国产化数据库迁移服务', 1, 1),
    ('ORD-2026-017', '鹏城新能源科技', 'SOUTH', 86500.00, 'CONFIRMED', '2026-10-15', '电池质检指标分析平台', 2, 2),
    ('ORD-2026-018', '南京智造云联', 'EAST', 72000.00, 'COMPLETED', '2026-10-20', '供应商绩效透视报表', 3, 3),
    ('ORD-2026-019', '长安航空零部件', 'WEST', 78500.00, 'COMPLETED', '2026-10-25', '质量追溯低代码看板', 6, 6),
    ('ORD-2026-020', '羊城连锁餐饮', 'SOUTH', 68000.00, 'PENDING', '2026-10-30', '待法务确认年框条款', 4, 4),

-- 2026-11（合计 460,000.00 元）
    ('ORD-2026-021', '杭州新零售有限公司', 'EAST', 118000.00, 'COMPLETED', '2026-11-03', '华东区域重点客户续约', 3, 2),
    ('ORD-2026-022', '合肥显示技术', 'EAST', 54000.00, 'COMPLETED', '2026-11-09', '良率监控月度报表', 3, 3),
    ('ORD-2026-023', '齐鲁化工股份', 'NORTH', 109000.00, 'COMPLETED', '2026-11-15', '安全生产台账与大屏', 5, 5),
    ('ORD-2026-024', '鹭岛跨境电商', 'SOUTH', 92000.00, 'CONFIRMED', '2026-11-21', '多币种经营汇总模块', 4, 4),
    ('ORD-2026-025', '成都云端物流', 'WEST', 87000.00, 'PENDING', '2026-11-27', '西南仓储系统三期报价', 2, 2),

-- 2026-12（合计 486,000.00 元）
    ('ORD-2026-026', '申城工业互联', 'EAST', 146000.00, 'COMPLETED', '2026-12-02', '集团多组织数据隔离版', 1, 1),
    ('ORD-2026-027', '莞邑电子科技', 'SOUTH', 102000.00, 'CONFIRMED', '2026-12-06', '年度经营复盘大屏项目', 2, 2),
    ('ORD-2026-028', '钱塘医药流通', 'EAST', 93200.00, 'PENDING', '2026-12-10', '华东渠道销售预测试点', 3, 2),
    ('ORD-2026-029', '姑苏半导体材料', 'EAST', 60000.00, 'PENDING', '2026-12-15', '待客户财务确认回款节点', 3, 3),
    ('ORD-2026-030', '山城轨道交通', 'WEST', 84800.00, 'CONFIRMED', '2026-12-19', '运维工单 KPI 分析套件', 2, 2);
