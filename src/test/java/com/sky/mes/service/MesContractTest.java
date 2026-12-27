package com.sky.mes.service;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import com.sky.mes.common.BizException;
import com.sky.mes.common.R;
import com.sky.mes.config.MesProperties;
import com.sky.mes.mapper.MesMapper;
import org.junit.jupiter.api.Test;

import java.lang.reflect.Proxy;
import java.math.BigDecimal;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 八系统联动契约测试（MES 侧）：喂入订货生产端实际生成的事件
 * 原文快照（GroupEventPayloads/GroupRecipeEventPayloads +
 * EventEnvelope.createContract 生成后冻结，禁止手搓 payload），
 * 验证 requisition 认 productCode 只汇总半成品、取消冲减、
 * 配方只同步 semiFinished=true、非需求事件忽略不进异常、
 * 解析失败进异常队列、异常自动重试退避、Outbox 健康/死信重放。
 */
class MesContractTest {
    // ===== 订货生产端事件原文快照（2026-12-28 样本，生成方式见类注释） =====
    private static final String REQ_APPROVED = "{\"eventId\":\"evt-req-approved-1\",\"contractVersion\":3,\"eventType\":\"REQUISITION_APPROVED\",\"aggregateId\":\"REQ20261228000100\",\"aggregateVersion\":3,\"occurredAt\":\"2026-12-27 14:40:27\",\"payload\":{\"contractVersion\":3,\"eventId\":\"evt-req-approved-1\",\"eventType\":\"REQUISITION_APPROVED\",\"requisitionId\":100,\"requisitionNumber\":\"REQ20261228000100\",\"storeId\":1,\"storeCode\":\"SH001\",\"storeName\":\"上海静安店\",\"costCenter\":\"CC-SH001\",\"expectedDeliveryDate\":\"2026-12-29\",\"deliveryDate\":\"2026-12-29\",\"deliveryShift\":\"MORNING\",\"status\":\"APPROVED\",\"aggregateVersion\":3,\"occurredAt\":\"2026-12-28 17:00:00\",\"items\":[{\"detailId\":11,\"itemId\":6,\"itemCode\":\"SEM-SAUSE\",\"productCode\":\"SEMI-SAUCE-001\",\"productName\":\"中央厨房秘制酱料包\",\"name\":\"中央厨房秘制酱料包\",\"semiFinished\":true,\"quantity\":200,\"qty\":200,\"unit\":\"袋\",\"weightKg\":100.000,\"unitPrice\":\"8.00\",\"amount\":\"1600.00\",\"erpMaterialCode\":\"ERP-MAT-2001\"},{\"detailId\":12,\"itemId\":1,\"itemCode\":\"ING-RICE\",\"productCode\":\"ING-RICE\",\"productName\":\"东北大米\",\"name\":\"东北大米\",\"semiFinished\":false,\"quantity\":50,\"qty\":50,\"unit\":\"kg\",\"weightKg\":50.000,\"unitPrice\":\"5.20\",\"amount\":\"260.00\",\"erpMaterialCode\":\"ERP-MAT-1001\"}],\"totalQty\":250,\"totalWeightKg\":150.000,\"weightComplete\":true,\"totalAmount\":\"1860.00\",\"amount\":\"1860.00\",\"summary\":\"订货单批准，订货单号：REQ20261228000100\"}}";
    private static final String REQ_CANCELLED = "{\"eventId\":\"evt-req-cancelled-1\",\"contractVersion\":3,\"eventType\":\"REQUISITION_CANCELLED\",\"aggregateId\":\"REQ20261228000100\",\"aggregateVersion\":4,\"occurredAt\":\"2026-12-27 14:40:27\",\"payload\":{\"contractVersion\":3,\"eventId\":\"evt-req-cancelled-1\",\"eventType\":\"REQUISITION_CANCELLED\",\"requisitionId\":100,\"requisitionNumber\":\"REQ20261228000100\",\"storeId\":1,\"storeCode\":\"SH001\",\"storeName\":\"上海静安店\",\"costCenter\":\"CC-SH001\",\"expectedDeliveryDate\":\"2026-12-29\",\"deliveryDate\":\"2026-12-29\",\"deliveryShift\":\"MORNING\",\"status\":\"CANCELLED\",\"aggregateVersion\":4,\"occurredAt\":\"2026-12-28 18:00:00\",\"items\":[{\"detailId\":11,\"itemId\":6,\"itemCode\":\"SEM-SAUSE\",\"productCode\":\"SEMI-SAUCE-001\",\"productName\":\"中央厨房秘制酱料包\",\"name\":\"中央厨房秘制酱料包\",\"semiFinished\":true,\"quantity\":200,\"qty\":200,\"unit\":\"袋\",\"weightKg\":100.000,\"unitPrice\":\"8.00\",\"amount\":\"1600.00\",\"erpMaterialCode\":\"ERP-MAT-2001\"},{\"detailId\":12,\"itemId\":1,\"itemCode\":\"ING-RICE\",\"productCode\":\"ING-RICE\",\"productName\":\"东北大米\",\"name\":\"东北大米\",\"semiFinished\":false,\"quantity\":50,\"qty\":50,\"unit\":\"kg\",\"weightKg\":50.000,\"unitPrice\":\"5.20\",\"amount\":\"260.00\",\"erpMaterialCode\":\"ERP-MAT-1001\"}],\"totalQty\":250,\"totalWeightKg\":150.000,\"weightComplete\":true,\"totalAmount\":\"1860.00\",\"amount\":\"1860.00\",\"summary\":\"订货单取消，订货单号：REQ20261228000100\"}}";
    private static final String RECIPE_SEMI = "{\"eventId\":\"evt-recipe-semi-1\",\"contractVersion\":1,\"eventType\":\"RECIPE_PUBLISHED\",\"aggregateId\":\"SEMI-SAUCE-001\",\"aggregateVersion\":2,\"occurredAt\":\"2026-12-27 14:40:27\",\"payload\":{\"contractVersion\":1,\"eventId\":\"evt-recipe-semi-1\",\"eventType\":\"RECIPE_PUBLISHED\",\"occurredAt\":\"2026-12-28 09:00:00\",\"dishCode\":\"SEMI-SAUCE-001\",\"dishName\":\"中央厨房秘制酱料\",\"semiFinished\":true,\"productCode\":\"SEMI-SAUCE-001\",\"productName\":\"中央厨房秘制酱料\",\"name\":\"中央厨房秘制酱料\",\"unit\":\"袋\",\"outputQuantity\":\"10\",\"outputUnit\":\"袋\",\"version\":2,\"effectiveDate\":\"2026-12-28\",\"salePriceTaxIncluded\":\"8.00\",\"taxRate\":\"0.06\",\"standardCost\":\"8.00\",\"items\":[{\"itemCode\":\"SEA-SOY\",\"productCode\":\"SEA-SOY\",\"itemName\":\"酱油\",\"name\":\"酱油\",\"quantity\":\"0.5\",\"usageQty\":\"0.5\",\"unit\":\"kg\",\"lossRate\":\"0.02\"}],\"materials\":[{\"itemCode\":\"SEA-SOY\",\"productCode\":\"SEA-SOY\",\"itemName\":\"酱油\",\"name\":\"酱油\",\"quantity\":\"0.5\",\"usageQty\":\"0.5\",\"unit\":\"kg\",\"lossRate\":\"0.02\"}],\"sourceItems\":[{\"itemCode\":\"SEA-SOY\",\"productCode\":\"SEA-SOY\",\"itemName\":\"酱油\",\"name\":\"酱油\",\"semiFinished\":false,\"quantity\":\"5\",\"usageQty\":\"5\",\"unit\":\"kg\",\"lossRate\":\"0.02\"}],\"processSteps\":[{\"seq\":1,\"name\":\"投料-酱油\",\"itemCode\":\"SEA-SOY\",\"productCode\":\"SEA-SOY\",\"usageQty\":\"5\",\"quantity\":\"5\",\"unit\":\"kg\",\"lossRate\":\"0.02\",\"sopText\":\"按配方用量投料 酱油 5kg（损耗率 0.02）\"}],\"steps\":[{\"seq\":1,\"name\":\"投料-酱油\",\"itemCode\":\"SEA-SOY\",\"productCode\":\"SEA-SOY\",\"usageQty\":\"5\",\"quantity\":\"5\",\"unit\":\"kg\",\"lossRate\":\"0.02\",\"sopText\":\"按配方用量投料 酱油 5kg（损耗率 0.02）\"}]}}";
    private static final String RECIPE_DISH = "{\"eventId\":\"evt-recipe-dish-1\",\"contractVersion\":1,\"eventType\":\"RECIPE_PUBLISHED\",\"aggregateId\":\"DISH-CHICKEN-RICE\",\"aggregateVersion\":2,\"occurredAt\":\"2026-12-27 14:40:27\",\"payload\":{\"contractVersion\":1,\"eventId\":\"evt-recipe-dish-1\",\"eventType\":\"RECIPE_PUBLISHED\",\"occurredAt\":\"2026-12-28 09:05:00\",\"dishCode\":\"DISH-CHICKEN-RICE\",\"dishName\":\"照烧鸡肉饭\",\"semiFinished\":false,\"productCode\":\"DISH-CHICKEN-RICE\",\"productName\":\"照烧鸡肉饭\",\"name\":\"照烧鸡肉饭\",\"unit\":\"份\",\"outputQuantity\":\"1\",\"outputUnit\":\"份\",\"version\":2,\"effectiveDate\":\"2026-12-28\",\"salePriceTaxIncluded\":\"28.00\",\"taxRate\":\"0.06\",\"standardCost\":\"6.20\",\"items\":[{\"itemCode\":\"SEA-SOY\",\"productCode\":\"SEA-SOY\",\"itemName\":\"酱油\",\"name\":\"酱油\",\"quantity\":\"5\",\"usageQty\":\"5\",\"unit\":\"kg\",\"lossRate\":\"0.02\"}],\"materials\":[{\"itemCode\":\"SEA-SOY\",\"productCode\":\"SEA-SOY\",\"itemName\":\"酱油\",\"name\":\"酱油\",\"quantity\":\"5\",\"usageQty\":\"5\",\"unit\":\"kg\",\"lossRate\":\"0.02\"}],\"sourceItems\":[{\"itemCode\":\"SEA-SOY\",\"productCode\":\"SEA-SOY\",\"itemName\":\"酱油\",\"name\":\"酱油\",\"semiFinished\":false,\"quantity\":\"5\",\"usageQty\":\"5\",\"unit\":\"kg\",\"lossRate\":\"0.02\"}],\"processSteps\":[{\"seq\":1,\"name\":\"投料-酱油\",\"itemCode\":\"SEA-SOY\",\"productCode\":\"SEA-SOY\",\"usageQty\":\"5\",\"quantity\":\"5\",\"unit\":\"kg\",\"lossRate\":\"0.02\",\"sopText\":\"按配方用量投料 酱油 5kg（损耗率 0.02）\"}],\"steps\":[{\"seq\":1,\"name\":\"投料-酱油\",\"itemCode\":\"SEA-SOY\",\"productCode\":\"SEA-SOY\",\"usageQty\":\"5\",\"quantity\":\"5\",\"unit\":\"kg\",\"lossRate\":\"0.02\",\"sopText\":\"按配方用量投料 酱油 5kg（损耗率 0.02）\"}]}}";

    private final Map<String, List<Map<String, Object>>> db = new HashMap<>();
    private final java.util.concurrent.atomic.AtomicLong seq =
            new java.util.concurrent.atomic.AtomicLong(2000);
    private MesMapper mapper;
    private IntegrationService integration;
    private OutboxService outbox;

    void setUp() {
        db.clear();
        mapper = fakeMapper();
        MasterService master = new MasterService(mapper);
        integration = new IntegrationService(mapper, master);
        outbox = new OutboxService(mapper, new MesProperties());
    }

    @Test void requisitionApprovedOnlySemiDemandAndDuplicate() {
        setUp();
        Map<String, Object> result = integration.handleEnvelope("requisition-events", REQ_APPROVED);
        assertEquals(1, result.get("demandRows"));
        assertEquals(1, result.get("skippedRows"));
        assertEquals(1, db.get("Demand").size());
        Map<String, Object> demand = db.get("Demand").get(0);
        assertEquals("SEMI-SAUCE-001", demand.get("productCode"));
        assertEquals(0, new BigDecimal("200").compareTo(R.bd0(demand, "qty")));
        assertEquals("REQ20261228000100", demand.get("requisitionNumber"));
        assertEquals("2026-12-29", demand.get("demandDate"));
        assertEquals("SH001", demand.get("storeCode"));
        assertEquals("OPEN", demand.get("status"));
        // 先登记幂等：同原文重投 duplicate，不重复汇总
        Map<String, Object> dup = integration.handleEnvelope("requisition-events", REQ_APPROVED);
        assertEquals(Boolean.TRUE, dup.get("duplicate"));
        assertEquals(1, db.get("Demand").size());
        assertEquals("PROCESSED", db.get("EventLog").get(0).get("status"));
    }

    @Test void requisitionCancelledReducesDemand() {
        setUp();
        integration.handleEnvelope("requisition-events", REQ_APPROVED);
        Map<String, Object> result = integration.handleEnvelope("requisition-events", REQ_CANCELLED);
        assertEquals(1, result.get("reducedRows"));
        Map<String, Object> demand = db.get("Demand").get(0);
        assertEquals("CANCELLED", demand.get("status"));
        assertEquals(0, BigDecimal.ZERO.compareTo(R.bd0(demand, "qty")));
        // 非需求事件（收货）忽略不进异常队列：由取消原文派生类型样本
        String received = REQ_CANCELLED.replace("evt-req-cancelled-1", "evt-req-received-1")
                .replace("REQUISITION_CANCELLED", "REQUISITION_RECEIVED");
        Map<String, Object> ignored = integration.handleEnvelope("requisition-events", received);
        assertEquals(Boolean.TRUE, ignored.get("ignored"));
        assertTrue(db.getOrDefault("ExceptionRow", Collections.emptyList()).isEmpty());
    }

    @Test void recipeOnlySemiFinishedSynced() {
        setUp();
        Map<String, Object> result = integration.handleEnvelope("recipe-events", RECIPE_SEMI);
        assertEquals(Boolean.TRUE, result.get("synced"));
        assertEquals(1, db.get("SemiProduct").size());
        Map<String, Object> semi = db.get("SemiProduct").get(0);
        assertEquals("SEMI-SAUCE-001", semi.get("productCode"));
        assertEquals("中央厨房秘制酱料", semi.get("productName"));
        assertEquals("袋", semi.get("unit"));
        assertEquals(1, db.get("Process").size());
        assertEquals("中央厨房秘制酱料", db.get("Process").get(0).get("productName"));
        assertEquals(1, db.get("ProcessStep").size());
        assertTrue(String.valueOf(db.get("ProcessStep").get(0).get("sopText")).contains("5"));

        // 成品菜配方忽略：不建半成品/工艺，不进异常队列
        Map<String, Object> dish = integration.handleEnvelope("recipe-events", RECIPE_DISH);
        assertEquals(Boolean.TRUE, dish.get("ignored"));
        assertEquals(1, db.get("SemiProduct").size());
        assertTrue(db.getOrDefault("ExceptionRow", Collections.emptyList()).isEmpty());
    }

    @Test void parseFailureAndMissingEventIdGoToExceptionQueue() {
        setUp();
        assertThrows(BizException.class,
                () -> integration.handleEnvelope("requisition-events", "not-json{{{"));
        assertEquals(1, db.get("ExceptionRow").size());
        assertTrue(String.valueOf(db.get("ExceptionRow").get(0).get("eventId"))
                .startsWith("derived-"));
        // 同毒丸重投只登记一次（确定性派生）
        assertThrows(BizException.class,
                () -> integration.handleEnvelope("requisition-events", "not-json{{{"));
        assertEquals(1, db.get("ExceptionRow").size());
        assertThrows(BizException.class, () -> integration.handleEnvelope(
                "recipe-events", "{\"eventType\":\"RECIPE_PUBLISHED\",\"payload\":{}}"));
        assertEquals(2, db.get("ExceptionRow").size());
    }

    @Test void failedEventRetryableAndAutoRetryBackoff() {
        setUp();
        // 缺 productCode 的半成品配方：先登记 FAILED + 异常队列
        assertThrows(BizException.class, () -> integration.handle("recipe-events",
                "RECIPE_PUBLISHED", R.of("eventId", "evt-bad-recipe", "semiFinished", true)));
        assertEquals("FAILED", db.get("EventLog").get(0).get("status"));
        assertEquals(1, db.get("ExceptionRow").size());
        assertNotNull(db.get("ExceptionRow").get(0).get("nextRetryAt"));
        // 自动重试调度尝试到期异常，仍失败则 retryCount 递增退避
        int attempted = integration.retryDueExceptions(10);
        assertEquals(1, attempted);
        assertTrue(R.int0(db.get("ExceptionRow").get(0), "retryCount") >= 1);
        assertEquals("OPEN", db.get("ExceptionRow").get(0).get("status"));
    }

    @Test void outboxHealthAndDeadReplay() {
        setUp();
        String eventId = outbox.publish("WORK_ORDER_COMPLETED", "WO-20261228-001", 5L,
                R.of("workOrderNo", "WO-20261228-001", "productCode", "SEMI-SAUCE-001"));
        JSONObject envelope = JSON.parseObject(
                String.valueOf(db.get("Outbox").get(0).get("payloadJson")));
        assertEquals(eventId, envelope.getString("eventId"));
        assertEquals(1, envelope.getIntValue("contractVersion"));
        assertEquals("WO-20261228-001", envelope.getString("aggregateId"));
        assertEquals(5, envelope.getIntValue("aggregateVersion"));
        assertTrue(envelope.containsKey("occurredAt"));
        Map<String, Object> health = outbox.health();
        assertEquals(1, health.get("outboxPending"));
        // 死信重放
        db.get("Outbox").get(0).put("status", "DEAD");
        assertEquals(1, outbox.health().get("outboxDead"));
        assertTrue(outbox.replayDead(eventId));
        assertEquals("PENDING", db.get("Outbox").get(0).get("status"));
        assertFalse(outbox.replayDead(eventId));
    }

    // ===== 内存假 Mapper（与 MesServiceTest 同口径，按方法名路由） =====
    private MesMapper fakeMapper() {
        return (MesMapper) Proxy.newProxyInstance(getClass().getClassLoader(),
                new Class<?>[]{MesMapper.class}, (proxy, method, args) -> {
                    String name = method.getName();
                    switch (name) {
                        case "nextId": return seq.incrementAndGet();
                        case "stepsByProcess": return findAll("ProcessStep", "processId", args[0]);
                        case "deleteStepsByProcess":
                            table("ProcessStep").removeIf(r -> eq(r.get("processId"), args[0]));
                            return 1;
                        case "processesByProduct": {
                            List<Map<String, Object>> out = new ArrayList<>();
                            for (Map<String, Object> r : table("Process")) {
                                if (eq(r.get("productCode"), args[0])
                                        && "ENABLED".equals(r.get("status"))) out.add(copy(r));
                            }
                            return out;
                        }
                        case "semiByCode": return findOne("SemiProduct", "productCode", args[0]);
                        case "openDemands": return findAll("Demand", "status", "OPEN");
                        case "demandsByRequisition":
                            return findAll("Demand", "requisitionNumber", args[0]);
                        case "eventLogByEventId": return findOne("EventLog", "eventId", args[0]);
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
                        case "pendingOutbox": return findAll("Outbox", "status", "PENDING");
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
                        default: break;
                    }
                    if (name.startsWith("list")) {
                        List<Map<String, Object>> out = new ArrayList<>();
                        for (Map<String, Object> r : table(name.substring(4))) out.add(copy(r));
                        return out;
                    }
                    if (name.startsWith("insert")) {
                        @SuppressWarnings("unchecked")
                        Map<String, Object> m = (Map<String, Object>) args[0];
                        table(name.substring(6)).add(copy(m)); return 1;
                    }
                    if (name.startsWith("update")) {
                        @SuppressWarnings("unchecked")
                        Map<String, Object> m = (Map<String, Object>) args[0];
                        replace(name.substring(6), m); return 1;
                    }
                    if (name.endsWith("ById")) {
                        String entity = Character.toUpperCase(name.charAt(0))
                                + name.substring(1, name.length() - 4);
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
