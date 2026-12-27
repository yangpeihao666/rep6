package com.sky.mes.service;

import com.sky.mes.common.BizException;
import com.sky.mes.common.CurrentUser;
import com.sky.mes.common.R;
import com.sky.mes.config.MesProperties;
import com.sky.mes.mapper.MesMapper;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.util.*;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 服务层流程测试：假 Mapper（内存表 + 动态代理）跑通
 * 需求汇总->生成计划->审批->拆批下达->投料->工序CCP拦截->送检->判定->完工->追溯/召回，
 * 及事件幂等与质检 FAIL 事件。真实 Oracle 联调不在离线单测范围。
 */
class MesServiceTest {
    private final Map<String, List<Map<String, Object>>> db = new HashMap<>();
    private final AtomicLong seq = new AtomicLong(1000);
    private MesMapper mapper;
    private MasterService master;
    private PlanService plans;
    private WorkOrderService workOrders;
    private QualityService quality;
    private IntegrationService integration;
    private TraceService trace;

    void setUp() { // 反射运行器不跑 @BeforeEach，每用例手动初始化
        CurrentUser.set(new CurrentUser(1L, "manager", "生产经理",
                Arrays.asList("PRODUCTION_MANAGER", "QUALITY", "OPERATOR")));
        mapper = fakeMapper();
        master = new MasterService(mapper);
        plans = new PlanService(mapper, master);
        OutboxService outbox = new OutboxService(mapper, new MesProperties());
        workOrders = new WorkOrderService(mapper, outbox, new MesProperties());
        quality = new QualityService(mapper, outbox, workOrders);
        integration = new IntegrationService(mapper, master);
        trace = new TraceService(mapper);
        // 种子：产线（单批100）+ 酱料工艺（含CCP炒制温度85-100）
        master.create("lines", R.of("code", "LINE-01", "name", "酱料产线",
                "dailyCapacity", 500, "maxBatchQty", 100));
        master.create("processes", R.of("code", "SEMI-SAUCE-001", "name", "秘制酱料工艺",
                "productCode", "SEMI-SAUCE-001", "productName", "中央厨房秘制酱料",
                "lineCode", "LINE-01", "unit", "kg", "shelfLifeDays", 7,
                "standardCostPerUnit", new BigDecimal("8"),
                "steps", Arrays.asList(
                        R.of("seq", 1, "name", "备料", "standardMinutes", 30),
                        R.of("seq", 2, "name", "炒制", "standardMinutes", 60,
                                "ccpType", "TEMPERATURE", "ccpMin", 85, "ccpMax", 100))));
    }
    

    @Test void fullProductionFlowWithCcpBlockAndTrace() { setUp(); try {
        // 门店请购需求汇总（SH001 订酱料 200kg）
        integration.handle("requisition-events", "REQUISITION_APPROVED", R.of(
                "eventId", "evt-req-1", "storeCode", "SH001", "storeName", "一号门店",
                "items", Collections.singletonList(R.of("productCode", "SEMI-SAUCE-001",
                        "productName", "中央厨房秘制酱料", "qty", 200, "unit", "kg"))));
        // 幂等：同 eventId 重发不重复汇总
        Map<String, Object> dup = integration.handle("requisition-events", "REQUISITION_APPROVED", R.of(
                "eventId", "evt-req-1", "storeCode", "SH001",
                "items", Collections.singletonList(R.of("productCode", "SEMI-SAUCE-001", "qty", 200))));
        assertEquals(Boolean.TRUE, dup.get("duplicate"));
        assertEquals(1, db.get("Demand").size());

        // 生成建议：200需求+50安全+0预测=250，负荷 250/500=0.5 未超载
        List<Map<String, Object>> generated = plans.generate(R.of(
                "productionDate", "2026-12-28", "safetyStockQty", 50, "forecastQty", 0));
        assertEquals(1, generated.size());
        Map<String, Object> plan = generated.get(0);
        assertEquals(0, new BigDecimal("250").compareTo(R.bd0(plan, "plannedQty")));
        assertEquals(Boolean.FALSE, plan.get("overloaded"));
        long planId = R.lng(plan, "id");

        // 未审批不能下达；审批后拆批 250/100 -> 3 张工单
        assertThrows(BizException.class, () -> plans.release(planId));
        plans.approve(planId);
        Map<String, Object> released = plans.release(planId);
        List<?> wos = (List<?>) released.get("workOrders");
        assertEquals(3, wos.size());
        @SuppressWarnings("unchecked") Map<String, Object> wo = (Map<String, Object>) wos.get(0);
        long woId = R.lng(wo, "id");
        assertEquals("PENDING_RELEASE", R.str(wo, "status"));

        // 工单下达 -> 投料（酱油超耗10%）-> 开工
        workOrders.release(woId);
        Map<String, Object> detail = workOrders.feeding(woId, R.of(
                "itemCode", "SEA-SOY", "itemName", "酱油", "materialBatchNo", "SOY-20261201",
                "supplierCode", "SUP-01", "supplierName", "调味供应商",
                "standardQty", 50, "actualQty", 55, "unit", "kg", "unitCost", 6));
        assertEquals("FEEDING", R.str(detail, "status"));
        @SuppressWarnings("unchecked") List<Map<String, Object>> feedings =
                (List<Map<String, Object>>) detail.get("feedings");
        assertEquals(0, new BigDecimal("0.1000").compareTo(R.bd0(feedings.get(0), "varianceRate")));
        workOrders.startProcessing(woId);

        // 工序：备料完成；炒制 CCP 80度超限被拦截并记报警，90度通过
        @SuppressWarnings("unchecked") List<Map<String, Object>> ops =
                (List<Map<String, Object>>) workOrders.detail(woId).get("operations");
        long step1 = R.lng(ops.get(0), "id"), step2 = R.lng(ops.get(1), "id");
        workOrders.operationStart(woId, step1, R.of("operatorName", "张三"));
        workOrders.operationComplete(woId, step1, R.of("operatorName", "张三"));
        workOrders.operationStart(woId, step2, R.of("operatorName", "张三"));
        BizException ccp = assertThrows(BizException.class,
                () -> workOrders.operationComplete(woId, step2, R.of("ccpValue", 80)));
        assertTrue(ccp.getMessage().contains("CCP超限"));
        assertEquals(1, db.getOrDefault("CcpAlarm", Collections.emptyList()).size());
        workOrders.operationComplete(woId, step2, R.of("operatorName", "张三", "ccpValue", 90));

        // 送检 -> PASS -> 完工（良品95/不良3/损耗2，良品率0.95）
        workOrders.submitQuality(woId);
        Map<String, Object> q = quality.list().get(0);
        quality.judge(R.lng(q, "id"), R.of("result", "PASS",
                "items", Collections.singletonList(R.of("name", "盐分", "standard", "3%", "actual", "3.1%", "passed", true))));
        Map<String, Object> done = workOrders.complete(woId, R.of(
                "goodQty", 95, "defectQty", 3, "lossQty", 2, "laborHours", 10));
        assertEquals("COMPLETED", R.str(done, "status"));
        // 实际成本 = 55*6 + 10*35 + 0.5*95 = 330+350+47.5=727.5
        assertEquals(0, new BigDecimal("727.50").compareTo(R.bd0(done, "actualCost")));
        // 事件：WORK_ORDER_COMPLETED + MATERIAL_CONSUMED 落 Outbox
        assertEquals(2, db.get("Outbox").size());
        // 完工事件原文 WMS 可消费：顶层契约字段 + 物料/批次/数量/保质期/仓库/items
        com.alibaba.fastjson.JSONObject completed = com.alibaba.fastjson.JSON.parseObject(
                String.valueOf(db.get("Outbox").get(0).get("payloadJson")));
        assertEquals("WORK_ORDER_COMPLETED", completed.getString("eventType"));
        assertEquals(1, completed.getIntValue("contractVersion"));
        assertTrue(completed.containsKey("aggregateId"));
        assertTrue(completed.containsKey("aggregateVersion"));
        com.alibaba.fastjson.JSONObject completedBody = completed.getJSONObject("payload");
        assertEquals("SEMI-SAUCE-001", completedBody.getString("skuCode"));
        assertEquals("SEMI-SAUCE-001", completedBody.getString("materialCode"));
        assertEquals(R.str(done, "batchNo"), completedBody.getString("batchNo"));
        assertEquals(0, new BigDecimal("95").compareTo(completedBody.getBigDecimal("qty")));
        assertNotNull(completedBody.getString("expiryDate"));
        assertTrue(completedBody.getIntValue("shelfLifeDays") > 0);
        assertEquals("WH-CENTRAL", completedBody.getString("warehouseCode"));
        assertEquals(1, completedBody.getJSONArray("items").size());
        assertEquals("SEMI-SAUCE-001",
                completedBody.getJSONArray("items").getJSONObject(0).getString("skuCode"));

        // 追溯：批次 -> 原料谱系；召回：原料批次 -> 受影响半成品
        String batchNo = R.str(done, "batchNo");
        Map<String, Object> traced = trace.traceBatch(batchNo);
        assertEquals(1, ((List<?>) traced.get("ingredients")).size());
        Map<String, Object> recall = trace.recall("SOY-20261201");
        assertEquals(1, ((List<?>) recall.get("affectedBatches")).size());

        // 关闭后不可再流转
        workOrders.close(woId);
        assertThrows(BizException.class, () -> workOrders.cancel(woId));
        } finally { CurrentUser.clear(); }
    }

    @Test void qualityFailReworkAndScrapEmitEvent() { setUp(); try {
        Map<String, Object> plan = plans.create(R.of("productCode", "SEMI-SAUCE-001",
                "plannedQty", 50, "productionDate", "2026-12-28", "lineCode", "LINE-01"));
        long planId = R.lng(plan, "id");
        plans.approve(planId);
        @SuppressWarnings("unchecked") Map<String, Object> wo =
                (Map<String, Object>) ((List<?>) plans.release(planId).get("workOrders")).get(0);
        long woId = R.lng(wo, "id");
        workOrders.release(woId);
        workOrders.feeding(woId, R.of("itemCode", "ING-OIL", "standardQty", 10, "actualQty", 10, "unitCost", 9));
        workOrders.startProcessing(woId);
        // 工序全部完成才能送检（CCP 炒制 90 度）
        @SuppressWarnings("unchecked") List<Map<String, Object>> ops2 =
                (List<Map<String, Object>>) workOrders.detail(woId).get("operations");
        for (Map<String, Object> op : ops2) {
            workOrders.operationStart(woId, R.lng(op, "id"), R.of("operatorName", "张三"));
            workOrders.operationComplete(woId, R.lng(op, "id"), R.of("operatorName", "张三", "ccpValue", 90));
        }
        workOrders.submitQuality(woId);
        Map<String, Object> q = quality.list().get(0);
        // FAIL 不给处置被拒；REWORK 回加工中并发 QUALITY_FAILED
        assertThrows(BizException.class, () -> quality.judge(R.lng(q, "id"), R.of("result", "FAIL")));
        quality.judge(R.lng(q, "id"), R.of("result", "FAIL", "disposition", "REWORK", "remark", "盐分超标"));
        assertEquals("PROCESSING", R.str(workOrders.detail(woId), "status"));
        assertEquals(1, db.get("Outbox").size());
        assertEquals("QUALITY_FAILED", R.str(db.get("Outbox").get(0), "eventType"));
        } finally { CurrentUser.clear(); }
    }

    @Test void recipeSyncAndExceptionQueue() { setUp(); try {
        integration.handle("recipe-events", "RECIPE_PUBLISHED", R.of(
                "eventId", "evt-recipe-1", "productCode", "SEMI-SOUP-001",
                "productName", "高汤半成品", "itemCode", "SEM-SOUP", "unit", "kg", "version", "v1"));
        assertEquals(1, db.get("SemiProduct").size());
        // 坏事件进异常队列
        assertThrows(BizException.class, () -> integration.handle("recipe-events",
                "RECIPE_PUBLISHED", R.of("eventId", "evt-bad-1")));
        assertEquals(1, integration.exceptions().size());
        } finally { CurrentUser.clear(); }
    }

    // ===== 内存假 Mapper：按方法名路由到 db 表 =====
    private MesMapper fakeMapper() {
        return (MesMapper) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{MesMapper.class}, (proxy, method, args) -> {
                    String name = method.getName();
                    switch (name) {
                        case "nextId": return seq.incrementAndGet();
                        case "countAdmin": return 0;
                        case "userByUsername": return findOne("User", "username", args[0]);
                        case "stepsByProcess": return findAll("ProcessStep", "processId", args[0]);
                        case "deleteStepsByProcess":
                            table("ProcessStep").removeIf(r -> eq(r.get("processId"), args[0])); return 1;
                        case "processesByProduct": {
                            List<Map<String, Object>> out = new ArrayList<>();
                            for (Map<String, Object> r : table("Process")) {
                                if (eq(r.get("productCode"), args[0]) && "ENABLED".equals(r.get("status"))) out.add(copy(r));
                            }
                            return out;
                        }
                        case "semiByCode": return findOne("SemiProduct", "productCode", args[0]);
                        case "openDemands": return findAll("Demand", "status", "OPEN");
                        case "lineByCode": return findOne("Line", "code", args[0]);
                        case "casWorkOrderStatus": {
                            Map<String, Object> wo = findOne("WorkOrder", "id", args[0]);
                            if (wo == null || !eq(wo.get("version"), args[1])) return 0;
                            wo.put("status", args[2]); wo.put("previousStatus", args[3]);
                            wo.put("version", ((Number) wo.get("version")).longValue() + 1);
                            replace("WorkOrder", wo); return 1;
                        }
                        case "feedingsByWorkOrder": return findAll("Feeding", "workOrderId", args[0]);
                        case "operationsByWorkOrder": return findAll("Operation", "workOrderId", args[0]);
                        case "qualityByWorkOrder": {
                            List<Map<String, Object>> out = findAll("Quality", "workOrderId", args[0]);
                            Collections.reverse(out); return out;
                        }
                        case "batchByNo": return findOne("Batch", "batchNo", args[0]);
                        case "ingredientsByBatch": return findAll("BatchIngredient", "batchNo", args[0]);
                        case "deliveriesByBatch": return findAll("Delivery", "batchNo", args[0]);
                        case "eventLogByEventId": return findOne("EventLog", "eventId", args[0]);
                        case "pendingOutbox": return findAll("Outbox", "status", "PENDING");
                        case "demandsByRequisition":
                            return findAll("Demand", "requisitionNumber", args[0]);
                        case "exceptionByEventId": {
                            List<Map<String, Object>> rows =
                                    findAll("ExceptionRow", "eventId", args[0]);
                            return rows.isEmpty() ? null : rows.get(rows.size() - 1);
                        }
                        case "dueExceptions": {
                            List<Map<String, Object>> out = new ArrayList<>();
                            for (Map<String, Object> r : table("ExceptionRow")) {
                                if ("OPEN".equals(r.get("status"))) out.add(copy(r));
                            }
                            return out;
                        }
                        case "dueOutbox": return findAll("Outbox", "status", "PENDING");
                        case "countOutboxByStatus":
                            return findAll("Outbox", "status", args[0]).size();
                        case "countExceptionByStatus":
                            return findAll("ExceptionRow", "status", args[0]).size();
                        case "replayOutbox": {
                            Map<String, Object> row = findOne("Outbox", "eventId", args[0]);
                            if (row == null || !"DEAD".equals(row.get("status"))) return 0;
                            row.put("status", "PENDING"); row.put("attempts", 0);
                            replace("Outbox", row); return 1;
                        }
                        case "countPendingPlans": case "countActiveWorkOrders": case "countQualityPending":
                        case "countCcpAlarms": case "countEquipmentDue": return 0;
                        case "todayOutput": case "totalGood": case "totalDefectLoss": return BigDecimal.ZERO;
                        default: break;
                    }
                    if (name.startsWith("list")) {
                        List<Map<String, Object>> out = new ArrayList<>();
                        for (Map<String, Object> r : table(name.substring(4))) out.add(copy(r));
                        return out;
                    }
                    if (name.startsWith("insert")) {
                        @SuppressWarnings("unchecked") Map<String, Object> m = (Map<String, Object>) args[0];
                        table(name.substring(6)).add(copy(m)); return 1;
                    }
                    if (name.startsWith("update")) {
                        @SuppressWarnings("unchecked") Map<String, Object> m = (Map<String, Object>) args[0];
                        replace(name.substring(6), m); return 1;
                    }
                    if (name.endsWith("ById")) {
                        String entity = Character.toUpperCase(name.charAt(0)) + name.substring(1, name.length() - 4);
                        return findOne(entity, "id", args[0]);
                    }
                    throw new UnsupportedOperationException("fake mapper: " + name);
                });
    }
    private List<Map<String, Object>> table(String entity) {
        return db.computeIfAbsent(entity, k -> new ArrayList<>());
    }
    private Map<String, Object> copy(Map<String, Object> m) { return new LinkedHashMap<>(m); }
    private boolean eq(Object a, Object b) {
        if (a == null || b == null) return a == b;
        if (a instanceof Number && b instanceof Number) {
            return new BigDecimal(a.toString()).compareTo(new BigDecimal(b.toString())) == 0;
        }
        return String.valueOf(a).equals(String.valueOf(b));
    }
    private Map<String, Object> findOne(String entity, String key, Object value) {
        for (Map<String, Object> r : table(entity)) if (eq(r.get(key), value)) return copy(r);
        return null;
    }
    private List<Map<String, Object>> findAll(String entity, String key, Object value) {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> r : table(entity)) if (eq(r.get(key), value)) out.add(copy(r));
        return out;
    }
    private void replace(String entity, Map<String, Object> m) {
        List<Map<String, Object>> rows = table(entity);
        for (int i = 0; i < rows.size(); i++) {
            if (eq(rows.get(i).get("id"), m.get("id"))) { rows.set(i, copy(m)); return; }
        }
        rows.add(copy(m));
    }
}
