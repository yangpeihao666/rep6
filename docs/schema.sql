-- =====================================================================
-- 中央厨房 MES 建库脚本（Oracle 19c+/21c，兼容 XE/Free）
-- 定位：生产执行（计划/工单/CCP/质检/批次谱系）；配方主数据归订货、库存账本归 ERP
-- 中央仓 WH-CENTRAL、钱归财务、统一登录归门户 Keycloak realm sky-group。
-- 用法：以应用用户连接后整脚本执行。id 统一取 seq_mes_id（种子占用 1..999）。
-- 演示用户：种子 5 个演示账号口令均为 Mes@123456（PBKDF2 哈希），仅本地演示，
-- 上线前必须改密或删除，并用 MES_ADMIN_USERNAME/PASSWORD 初始化正式管理员。
-- =====================================================================
CREATE SEQUENCE seq_mes_id START WITH 1000 INCREMENT BY 1 NOCACHE;

CREATE TABLE mes_user (
    id NUMBER(19) NOT NULL,
    username VARCHAR2(128),
    password_hash VARCHAR2(255),
    display_name VARCHAR2(128),
    roles VARCHAR2(128),
    status NUMBER(18,4),
    CONSTRAINT pk_mes_user PRIMARY KEY (id),
    CONSTRAINT uk_mes_user UNIQUE (username)
);
COMMENT ON TABLE mes_user IS 'MES用户 roles逗号分隔多角色';
CREATE TABLE mes_line (
    id NUMBER(19) NOT NULL,
    code VARCHAR2(128),
    name VARCHAR2(128),
    workshop VARCHAR2(128),
    daily_capacity NUMBER(18,4),
    max_batch_qty NUMBER(18,4),
    status NUMBER(18,4),
    CONSTRAINT pk_mes_line PRIMARY KEY (id),
    CONSTRAINT uk_mes_line UNIQUE (code)
);
COMMENT ON TABLE mes_line IS '产线 日产能/单批上限';
CREATE TABLE mes_workstation (
    id NUMBER(19) NOT NULL,
    code VARCHAR2(128),
    name VARCHAR2(128),
    line_code VARCHAR2(128),
    equipment_code VARCHAR2(128),
    status NUMBER(18,4),
    CONSTRAINT pk_mes_workstation PRIMARY KEY (id),
    CONSTRAINT uk_mes_workstation UNIQUE (code)
);
COMMENT ON TABLE mes_workstation IS '工位';
CREATE TABLE mes_equipment (
    id NUMBER(19) NOT NULL,
    code VARCHAR2(128),
    name VARCHAR2(128),
    line_code VARCHAR2(128),
    workstation_code VARCHAR2(128),
    status VARCHAR2(128),
    next_maintenance_date DATE,
    maintenance_cycle_days NUMBER(18,4),
    downtime_minutes NUMBER(18,4),
    CONSTRAINT pk_mes_equipment PRIMARY KEY (id),
    CONSTRAINT uk_mes_equipment UNIQUE (code)
);
COMMENT ON TABLE mes_equipment IS '设备 保养到期/停机分钟';
CREATE TABLE mes_shift (
    id NUMBER(19) NOT NULL,
    code VARCHAR2(128),
    name VARCHAR2(128),
    start_time VARCHAR2(128),
    end_time VARCHAR2(128),
    team_name VARCHAR2(128),
    leader_name VARCHAR2(128),
    status NUMBER(18,4),
    CONSTRAINT pk_mes_shift PRIMARY KEY (id),
    CONSTRAINT uk_mes_shift UNIQUE (code)
);
COMMENT ON TABLE mes_shift IS '班次';
CREATE TABLE mes_process (
    id NUMBER(19) NOT NULL,
    code VARCHAR2(128),
    name VARCHAR2(128),
    product_code VARCHAR2(128),
    product_name VARCHAR2(128),
    line_code VARCHAR2(128),
    unit VARCHAR2(128),
    shelf_life_days NUMBER(18,4),
    standard_cost_per_unit NUMBER(18,4),
    status VARCHAR2(128),
    version_no NUMBER(18,4),
    CONSTRAINT pk_mes_process PRIMARY KEY (id)
);
COMMENT ON TABLE mes_process IS '工艺(执行参数,配方主数据归订货)';
CREATE TABLE mes_process_step (
    id NUMBER(19) NOT NULL,
    process_id NUMBER(19),
    seq_no NUMBER(18,4),
    name VARCHAR2(128),
    standard_minutes NUMBER(18,4),
    ccp_type VARCHAR2(128),
    ccp_min NUMBER(18,4),
    ccp_max NUMBER(18,4),
    sop_text VARCHAR2(1000),
    sop_image_url VARCHAR2(128),
    equipment_code VARCHAR2(128),
    workstation_code VARCHAR2(128),
    CONSTRAINT pk_mes_process_step PRIMARY KEY (id)
);
COMMENT ON TABLE mes_process_step IS '工序 CCP/SOP';
CREATE TABLE mes_semi_product (
    id NUMBER(19) NOT NULL,
    product_code VARCHAR2(128),
    product_name VARCHAR2(128),
    item_code VARCHAR2(128),
    unit VARCHAR2(128),
    status VARCHAR2(128),
    recipe_version VARCHAR2(128),
    CONSTRAINT pk_mes_semi_product PRIMARY KEY (id),
    CONSTRAINT uk_mes_semi_product UNIQUE (product_code)
);
COMMENT ON TABLE mes_semi_product IS '半成品基础(recipe-events同步)';
CREATE TABLE mes_demand (
    id NUMBER(19) NOT NULL,
    product_code VARCHAR2(128),
    product_name VARCHAR2(128),
    qty NUMBER(18,4),
    unit VARCHAR2(128),
    store_code VARCHAR2(128),
    store_name VARCHAR2(128),
    demand_date DATE,
    requisition_number VARCHAR2(128),
    source_event_id VARCHAR2(128),
    status VARCHAR2(128),
    CONSTRAINT pk_mes_demand PRIMARY KEY (id)
);
COMMENT ON TABLE mes_demand IS '半成品需求汇总';
CREATE TABLE mes_plan (
    id NUMBER(19) NOT NULL,
    plan_no VARCHAR2(128),
    product_code VARCHAR2(128),
    product_name VARCHAR2(128),
    planned_qty NUMBER(18,4),
    unit VARCHAR2(128),
    production_date DATE,
    batch_no VARCHAR2(128),
    expiry_date DATE,
    line_code VARCHAR2(128),
    status VARCHAR2(128),
    load_rate NUMBER(18,4),
    overloaded NUMBER(18,4),
    demand_sources_json VARCHAR2(4000),
    safety_stock_qty NUMBER(18,4),
    forecast_qty NUMBER(18,4),
    version NUMBER(18,4),
    CONSTRAINT pk_mes_plan PRIMARY KEY (id),
    CONSTRAINT uk_mes_plan UNIQUE (plan_no)
);
COMMENT ON TABLE mes_plan IS '生产计划';
CREATE TABLE mes_work_order (
    id NUMBER(19) NOT NULL,
    work_order_no VARCHAR2(128),
    plan_id NUMBER(19),
    product_code VARCHAR2(128),
    product_name VARCHAR2(128),
    planned_qty NUMBER(18,4),
    unit VARCHAR2(128),
    production_date DATE,
    batch_no VARCHAR2(128),
    expiry_date DATE,
    line_code VARCHAR2(128),
    shift_code VARCHAR2(128),
    team_name VARCHAR2(128),
    status VARCHAR2(128),
    previous_status VARCHAR2(128),
    good_qty NUMBER(18,4),
    defect_qty NUMBER(18,4),
    loss_qty NUMBER(18,4),
    standard_cost NUMBER(18,4),
    actual_cost NUMBER(18,4),
    material_cost NUMBER(18,4),
    labor_cost NUMBER(18,4),
    overhead_cost NUMBER(18,4),
    labor_hours NUMBER(18,4),
    labor_rate NUMBER(18,4),
    version NUMBER(18,4),
    started_at TIMESTAMP,
    completed_at TIMESTAMP,
    CONSTRAINT pk_mes_work_order PRIMARY KEY (id),
    CONSTRAINT uk_mes_work_order UNIQUE (work_order_no)
);
COMMENT ON TABLE mes_work_order IS '工单 状态机+CAS version';
CREATE TABLE mes_feeding (
    id NUMBER(19) NOT NULL,
    work_order_id NUMBER(19),
    item_code VARCHAR2(128),
    item_name VARCHAR2(128),
    material_batch_no VARCHAR2(128),
    supplier_code VARCHAR2(128),
    supplier_name VARCHAR2(128),
    standard_qty NUMBER(18,4),
    actual_qty NUMBER(18,4),
    unit VARCHAR2(128),
    unit_cost NUMBER(18,4),
    variance_qty NUMBER(18,4),
    variance_rate NUMBER(18,4),
    created_at TIMESTAMP,
    CONSTRAINT pk_mes_feeding PRIMARY KEY (id)
);
COMMENT ON TABLE mes_feeding IS '投料 原料批次/供应商谱系源';
CREATE TABLE mes_operation (
    id NUMBER(19) NOT NULL,
    work_order_id NUMBER(19),
    seq_no NUMBER(18,4),
    name VARCHAR2(128),
    standard_minutes NUMBER(18,4),
    actual_minutes NUMBER(18,4),
    ccp_type VARCHAR2(128),
    ccp_min NUMBER(18,4),
    ccp_max NUMBER(18,4),
    ccp_value NUMBER(18,4),
    sop_text VARCHAR2(1000),
    sop_image_url VARCHAR2(128),
    equipment_code VARCHAR2(128),
    workstation_code VARCHAR2(128),
    operator_name VARCHAR2(128),
    status VARCHAR2(128),
    started_at TIMESTAMP,
    completed_at TIMESTAMP,
    CONSTRAINT pk_mes_operation PRIMARY KEY (id)
);
COMMENT ON TABLE mes_operation IS '工单工序快照';
CREATE TABLE mes_quality (
    id NUMBER(19) NOT NULL,
    work_order_id NUMBER(19),
    batch_no VARCHAR2(128),
    status VARCHAR2(128),
    result VARCHAR2(128),
    disposition VARCHAR2(128),
    items_json VARCHAR2(4000),
    remark VARCHAR2(1000),
    inspector_name VARCHAR2(128),
    judged_at TIMESTAMP,
    created_at TIMESTAMP,
    CONSTRAINT pk_mes_quality PRIMARY KEY (id)
);
COMMENT ON TABLE mes_quality IS '质检判定';
CREATE TABLE mes_sample (
    id NUMBER(19) NOT NULL,
    batch_no VARCHAR2(128),
    product_code VARCHAR2(128),
    sample_qty NUMBER(18,4),
    unit VARCHAR2(128),
    sample_date DATE,
    expiry_date DATE,
    storage_location VARCHAR2(128),
    status VARCHAR2(128),
    remark VARCHAR2(1000),
    CONSTRAINT pk_mes_sample PRIMARY KEY (id)
);
COMMENT ON TABLE mes_sample IS '留样';
CREATE TABLE mes_batch (
    id NUMBER(19) NOT NULL,
    batch_no VARCHAR2(128),
    product_code VARCHAR2(128),
    product_name VARCHAR2(128),
    qty NUMBER(18,4),
    unit VARCHAR2(128),
    production_date DATE,
    expiry_date DATE,
    work_order_id NUMBER(19),
    line_code VARCHAR2(128),
    status VARCHAR2(128),
    CONSTRAINT pk_mes_batch PRIMARY KEY (id),
    CONSTRAINT uk_mes_batch UNIQUE (batch_no)
);
COMMENT ON TABLE mes_batch IS '半成品批次';
CREATE TABLE mes_batch_ingredient (
    id NUMBER(19) NOT NULL,
    batch_no VARCHAR2(128),
    item_code VARCHAR2(128),
    item_name VARCHAR2(128),
    material_batch_no VARCHAR2(128),
    supplier_code VARCHAR2(128),
    supplier_name VARCHAR2(128),
    qty NUMBER(18,4),
    unit VARCHAR2(128),
    CONSTRAINT pk_mes_batch_ingredient PRIMARY KEY (id)
);
COMMENT ON TABLE mes_batch_ingredient IS '批次谱系 半成品->原料';
CREATE TABLE mes_delivery (
    id NUMBER(19) NOT NULL,
    batch_no VARCHAR2(128),
    store_code VARCHAR2(128),
    store_name VARCHAR2(128),
    qty NUMBER(18,4),
    unit VARCHAR2(128),
    delivery_date DATE,
    status VARCHAR2(128),
    CONSTRAINT pk_mes_delivery PRIMARY KEY (id)
);
COMMENT ON TABLE mes_delivery IS '批次配送门店';
CREATE TABLE mes_ccp_alarm (
    id NUMBER(19) NOT NULL,
    work_order_id NUMBER(19),
    operation_id NUMBER(19),
    step_name VARCHAR2(128),
    ccp_type VARCHAR2(128),
    ccp_value NUMBER(18,4),
    ccp_min NUMBER(18,4),
    ccp_max NUMBER(18,4),
    status VARCHAR2(128),
    created_at TIMESTAMP,
    CONSTRAINT pk_mes_ccp_alarm PRIMARY KEY (id)
);
COMMENT ON TABLE mes_ccp_alarm IS 'CCP超限报警';
CREATE TABLE mes_outbox (
    id NUMBER(19) NOT NULL,
    event_id VARCHAR2(128),
    topic VARCHAR2(128),
    event_type VARCHAR2(128),
    aggregate_id VARCHAR2(128),
    payload_json VARCHAR2(4000),
    status VARCHAR2(128),
    attempts NUMBER(18,4),
    next_attempt_at TIMESTAMP,
    last_error VARCHAR2(1000),
    created_at TIMESTAMP,
    sent_at TIMESTAMP,
    CONSTRAINT pk_mes_outbox PRIMARY KEY (id),
    CONSTRAINT uk_mes_outbox UNIQUE (event_id)
);
COMMENT ON TABLE mes_outbox IS '生产事件Outbox';
CREATE TABLE mes_event_log (
    id NUMBER(19) NOT NULL,
    event_id VARCHAR2(128),
    topic VARCHAR2(128),
    event_type VARCHAR2(128),
    payload_json VARCHAR2(4000),
    status VARCHAR2(128),
    created_at TIMESTAMP,
    CONSTRAINT pk_mes_event_log PRIMARY KEY (id),
    CONSTRAINT uk_mes_event_log UNIQUE (event_id)
);
COMMENT ON TABLE mes_event_log IS '入站事件幂等日志';
CREATE TABLE mes_exception (
    id NUMBER(19) NOT NULL,
    event_id VARCHAR2(128),
    topic VARCHAR2(128),
    event_type VARCHAR2(128),
    payload_json VARCHAR2(4000),
    error_message VARCHAR2(1000),
    status VARCHAR2(128),
    retry_count NUMBER(18,4),
    next_retry_at TIMESTAMP,
    created_at TIMESTAMP,
    updated_at TIMESTAMP,
    CONSTRAINT pk_mes_exception PRIMARY KEY (id)
);
COMMENT ON TABLE mes_exception IS '集成异常队列';

-- 索引：状态扫描/谱系反查/工单子表
CREATE INDEX idx_mes_plan_status ON mes_plan(status);
CREATE INDEX idx_mes_wo_status ON mes_work_order(status);
CREATE INDEX idx_mes_wo_plan ON mes_work_order(plan_id);
CREATE INDEX idx_mes_feeding_wo ON mes_feeding(work_order_id);
CREATE INDEX idx_mes_operation_wo ON mes_operation(work_order_id);
CREATE INDEX idx_mes_quality_status ON mes_quality(status);
CREATE INDEX idx_mes_demand_status ON mes_demand(status);
CREATE INDEX idx_mes_ingredient_mat ON mes_batch_ingredient(material_batch_no);
CREATE INDEX idx_mes_delivery_batch ON mes_delivery(batch_no);
CREATE INDEX idx_mes_outbox_status ON mes_outbox(status);
CREATE INDEX idx_mes_alarm_status ON mes_ccp_alarm(status);

-- ===== 种子：演示用户（口令 Mes@123456，上线必改） =====
INSERT INTO mes_user VALUES (1,'admin','120000:c2t5LW1lcy1kZW1vLXNhbA==:Vw1htKLxJZjLkOHDEr6Rx+TAVHFb3bf312uX0jjEoEg=','系统管理员','ADMIN',1);
INSERT INTO mes_user VALUES (2,'manager','120000:c2t5LW1lcy1kZW1vLXNhbA==:Vw1htKLxJZjLkOHDEr6Rx+TAVHFb3bf312uX0jjEoEg=','生产经理','PRODUCTION_MANAGER',1);
INSERT INTO mes_user VALUES (3,'operator','120000:c2t5LW1lcy1kZW1vLXNhbA==:Vw1htKLxJZjLkOHDEr6Rx+TAVHFb3bf312uX0jjEoEg=','操作工张三','OPERATOR',1);
INSERT INTO mes_user VALUES (4,'quality','120000:c2t5LW1lcy1kZW1vLXNhbA==:Vw1htKLxJZjLkOHDEr6Rx+TAVHFb3bf312uX0jjEoEg=','质检李四','QUALITY',1);
INSERT INTO mes_user VALUES (5,'readonly','120000:c2t5LW1lcy1kZW1vLXNhbA==:Vw1htKLxJZjLkOHDEr6Rx+TAVHFb3bf312uX0jjEoEg=','高管只读','READONLY',1);

-- ===== 种子：中央厨房产线/工位/设备（含保养到期）/班次 =====
INSERT INTO mes_line VALUES (11,'LINE-01','酱料产线','中央厨房一车间',500,100,1);
INSERT INTO mes_line VALUES (12,'LINE-02','汤品产线','中央厨房一车间',800,200,1);
INSERT INTO mes_workstation VALUES (21,'WS-01','备料工位','LINE-01','EQ-SCALE-01',1);
INSERT INTO mes_workstation VALUES (22,'WS-02','炒制工位','LINE-01','EQ-WOK-01',1);
INSERT INTO mes_workstation VALUES (23,'WS-03','灌装工位','LINE-01','EQ-FILL-01',1);
INSERT INTO mes_equipment VALUES (31,'EQ-SCALE-01','电子秤','LINE-01','WS-01','RUNNING',TRUNC(SYSDATE)+30,90,0);
INSERT INTO mes_equipment VALUES (32,'EQ-WOK-01','自动炒锅','LINE-01','WS-02','RUNNING',TRUNC(SYSDATE)+3,30,45);
INSERT INTO mes_equipment VALUES (33,'EQ-FILL-01','灌装机','LINE-01','WS-03','RUNNING',TRUNC(SYSDATE)-1,30,20);
INSERT INTO mes_equipment VALUES (34,'EQ-KETTLE-01','夹层锅','LINE-02',NULL,'RUNNING',TRUNC(SYSDATE)+60,60,0);
INSERT INTO mes_shift VALUES (41,'SHIFT-A','早班','06:00','14:00','酱料一班','王班长',1);
INSERT INTO mes_shift VALUES (42,'SHIFT-B','中班','14:00','22:00','酱料二班','赵班长',1);

-- ===== 种子：半成品与酱料工艺（SEMI-SAUCE-001，品目 SEM-SAUSE，含 CCP 工序） =====
INSERT INTO mes_semi_product VALUES (51,'SEMI-SAUCE-001','中央厨房秘制酱料','SEM-SAUSE','kg','ENABLED','v1');
INSERT INTO mes_process VALUES (61,'SEMI-SAUCE-001','秘制酱料工艺','SEMI-SAUCE-001','中央厨房秘制酱料','LINE-01','kg',7,8,'ENABLED',1);
INSERT INTO mes_process_step VALUES (71,61,1,'备料',30,NULL,NULL,NULL,'按配方称量酱油/油/盐/蔬菜，核对原料批次',NULL,'EQ-SCALE-01','WS-01');
INSERT INTO mes_process_step VALUES (72,61,2,'炒制',60,'TEMPERATURE',85,100,'炒锅中心温度保持85-100℃，持续搅拌防糊锅',NULL,'EQ-WOK-01','WS-02');
INSERT INTO mes_process_step VALUES (73,61,3,'调味',20,NULL,NULL,NULL,'加盐调味，取样尝咸淡并记录',NULL,NULL,'WS-02');
INSERT INTO mes_process_step VALUES (74,61,4,'灌装',30,NULL,NULL,NULL,'趁热灌装封口，贴批次标签',NULL,'EQ-FILL-01','WS-03');
INSERT INTO mes_process_step VALUES (75,61,5,'冷却',40,'TEMPERATURE',0,10,'冷却至中心温度10℃以下再入冷库',NULL,NULL,'WS-03');

-- ===== 种子：需求/计划/工单/批次谱系样本（含配送门店 SH001） =====
INSERT INTO mes_demand VALUES (81,'SEMI-SAUCE-001','中央厨房秘制酱料',200,'kg','SH001','一号门店',TRUNC(SYSDATE)+1,'REQ-SEED-001','seed-demand-1','OPEN');
INSERT INTO mes_plan VALUES (91,'PLN-SEED-001','SEMI-SAUCE-001','中央厨房秘制酱料',100,'kg',TRUNC(SYSDATE)-1,'BSEED-SEMI-SAUCE-001',TRUNC(SYSDATE)+6,'LINE-01','RELEASED',0.2,0,'[{"source":"REQUISITION","storeCode":"SH001","qty":100}]',0,0,0);
INSERT INTO mes_work_order (id,work_order_no,plan_id,product_code,product_name,planned_qty,unit,production_date,batch_no,expiry_date,line_code,shift_code,team_name,status,good_qty,defect_qty,loss_qty,standard_cost,actual_cost,material_cost,labor_cost,overhead_cost,labor_hours,labor_rate,version,completed_at)
VALUES (101,'WO-SEED-001',91,'SEMI-SAUCE-001','中央厨房秘制酱料',100,'kg',TRUNC(SYSDATE)-1,'BSEED-SEMI-SAUCE-001-01',TRUNC(SYSDATE)+6,'LINE-01','SHIFT-A','酱料一班','COMPLETED',95,3,2,800,727.5,330,350,47.5,10,35,5,SYSTIMESTAMP-1);
INSERT INTO mes_feeding VALUES (111,101,'SEA-SOY','酱油','SOY-20261201','SUP-01','调味供应商',50,55,'kg',6,5,0.1,SYSTIMESTAMP-1);
INSERT INTO mes_feeding VALUES (112,101,'ING-OIL','食用油','OIL-20261201','SUP-02','粮油供应商',20,20,'kg',9,0,0,SYSTIMESTAMP-1);
INSERT INTO mes_feeding VALUES (113,101,'SEA-SALT','食盐','SALT-20261201','SUP-01','调味供应商',5,5,'kg',2,0,0,SYSTIMESTAMP-1);
INSERT INTO mes_feeding VALUES (114,101,'ING-VEG','蔬菜','VEG-20261201','SUP-03','蔬菜供应商',30,28,'kg',4,-2,-0.0667,SYSTIMESTAMP-1);
INSERT INTO mes_quality (id,work_order_id,batch_no,status,result,items_json,inspector_name,judged_at,created_at)
VALUES (121,101,'BSEED-SEMI-SAUCE-001-01','PASS','PASS','[{"name":"盐分","standard":"3%","actual":"3.1%","passed":true}]','质检李四',SYSTIMESTAMP-1,SYSTIMESTAMP-1);
INSERT INTO mes_batch VALUES (131,'BSEED-SEMI-SAUCE-001-01','SEMI-SAUCE-001','中央厨房秘制酱料',95,'kg',TRUNC(SYSDATE)-1,TRUNC(SYSDATE)+6,101,'LINE-01','IN_STOCK');
INSERT INTO mes_batch_ingredient VALUES (141,'BSEED-SEMI-SAUCE-001-01','SEA-SOY','酱油','SOY-20261201','SUP-01','调味供应商',55,'kg');
INSERT INTO mes_batch_ingredient VALUES (142,'BSEED-SEMI-SAUCE-001-01','ING-OIL','食用油','OIL-20261201','SUP-02','粮油供应商',20,'kg');
INSERT INTO mes_batch_ingredient VALUES (143,'BSEED-SEMI-SAUCE-001-01','SEA-SALT','食盐','SALT-20261201','SUP-01','调味供应商',5,'kg');
INSERT INTO mes_batch_ingredient VALUES (144,'BSEED-SEMI-SAUCE-001-01','ING-VEG','蔬菜','VEG-20261201','SUP-03','蔬菜供应商',28,'kg');
INSERT INTO mes_delivery VALUES (151,'BSEED-SEMI-SAUCE-001-01','SH001','一号门店',60,'kg',TRUNC(SYSDATE),'DELIVERED');
INSERT INTO mes_sample VALUES (161,'BSEED-SEMI-SAUCE-001-01','SEMI-SAUCE-001',0.5,'kg',TRUNC(SYSDATE)-1,TRUNC(SYSDATE)+6,'留样冷柜A1','STORED','常规留样');
COMMIT;
