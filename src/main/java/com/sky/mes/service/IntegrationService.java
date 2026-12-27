package com.sky.mes.service;

import com.alibaba.fastjson.JSON;
import com.sky.mes.common.BizException;
import com.sky.mes.common.R;
import com.sky.mes.mapper.MesMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * 入站集成：recipe-events（配方发布/停用 -> 半成品工艺基础同步）、
 * requisition-events（门店请购审批 -> 半成品需求汇总）。
 * eventId 幂等（mes_event_log 唯一），处理失败进异常队列可重试。
 * Kafka 消费者与 /simulate 手工模拟走同一 handle 入口，口径一致。
 */
@Service
public class IntegrationService {
    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private final MesMapper mapper;
    private final MasterService master;
    public IntegrationService(MesMapper mapper, MasterService master) {
        this.mapper = mapper; this.master = master;
    }

    /** 统一入口；返回处理摘要。重复 eventId 返回 duplicate=true 不重复落库。 */
    public Map<String, Object> handle(String topic, String eventType, Map<String, Object> payload) {
        if (payload == null) payload = Collections.emptyMap();
        String eventId = R.str(payload, "eventId");
        if (eventId == null) eventId = UUID.randomUUID().toString();
        if (mapper.eventLogByEventId(eventId) != null) {
            return R.of("eventId", eventId, "duplicate", true, "status", "IGNORED");
        }
        try {
            Map<String, Object> result = dispatch(topic, eventType, payload, eventId);
            mapper.insertEventLog(R.of("id", mapper.nextId(), "eventId", eventId, "topic", topic,
                    "eventType", eventType, "payloadJson", JSON.toJSONString(payload),
                    "status", "PROCESSED", "createdAt", LocalDateTime.now().format(TS)));
            result.put("eventId", eventId); result.put("duplicate", false); result.put("status", "PROCESSED");
            return result;
        } catch (RuntimeException e) {
            // 异常队列：保留原始 payload 供修复后 retry，不吞错（向上抛给调用方/消费者决定 ack）
            mapper.insertExceptionRow(R.of("id", mapper.nextId(), "eventId", eventId, "topic", topic,
                    "eventType", eventType, "payloadJson", JSON.toJSONString(payload),
                    "errorMessage", e.getMessage(), "status", "OPEN", "retryCount", 0,
                    "createdAt", LocalDateTime.now().format(TS), "updatedAt", LocalDateTime.now().format(TS)));
            throw e;
        }
    }
    @Transactional
    Map<String, Object> dispatch(String topic, String eventType, Map<String, Object> payload, String eventId) {
        if ("recipe-events".equals(topic)) {
            if ("RECIPE_PUBLISHED".equals(eventType)) return recipePublished(payload);
            if ("RECIPE_DISABLED".equals(eventType)) return recipeDisabled(payload);
        }
        if ("requisition-events".equals(topic) && "REQUISITION_APPROVED".equals(eventType)) {
            return requisitionApproved(payload, eventId);
        }
        throw new BizException("不支持的事件：" + topic + "/" + eventType);
    }
    /** 配方发布：同步半成品基础 + 工艺骨架（已有工艺只更新名称/状态，不覆盖现场工序/CCP）。 */
    private Map<String, Object> recipePublished(Map<String, Object> payload) {
        String productCode = firstText(payload, "productCode", "semiProductCode", "dishCode");
        if (productCode == null) throw new BizException("RECIPE_PUBLISHED 缺少 productCode");
        String productName = firstText(payload, "productName", "name");
        String itemCode = firstText(payload, "itemCode");
        String unit = R.str(payload, "unit");
        Map<String, Object> semi = mapper.semiByCode(productCode);
        if (semi == null) {
            mapper.insertSemiProduct(R.of("id", mapper.nextId(), "productCode", productCode,
                    "productName", productName, "itemCode", itemCode, "unit", unit,
                    "status", "ENABLED", "recipeVersion", R.str(payload, "version")));
        } else {
            Map<String, Object> upd = new LinkedHashMap<>(semi);
            if (productName != null) upd.put("productName", productName);
            if (itemCode != null) upd.put("itemCode", itemCode);
            if (unit != null) upd.put("unit", unit);
            upd.put("status", "ENABLED");
            upd.put("recipeVersion", R.str(payload, "version"));
            mapper.updateSemiProduct(upd);
        }
        Map<String, Object> process = master.processForProduct(productCode);
        if (process == null) {
            Map<String, Object> body = R.of("code", productCode, "name",
                    (productName == null ? productCode : productName) + "工艺",
                    "productCode", productCode, "productName", productName,
                    "unit", unit, "status", "ENABLED",
                    "steps", payload.get("steps") == null ? Collections.emptyList() : payload.get("steps"));
            master.create("processes", body);
        }
        return R.of("productCode", productCode, "synced", true);
    }
    private Map<String, Object> recipeDisabled(Map<String, Object> payload) {
        String productCode = firstText(payload, "productCode", "semiProductCode", "dishCode");
        if (productCode == null) throw new BizException("RECIPE_DISABLED 缺少 productCode");
        Map<String, Object> semi = mapper.semiByCode(productCode);
        if (semi != null) {
            Map<String, Object> upd = new LinkedHashMap<>(semi); upd.put("status", "DISABLED");
            mapper.updateSemiProduct(upd);
        }
        for (Map<String, Object> p : mapper.processesByProduct(productCode)) {
            Map<String, Object> upd = new LinkedHashMap<>(p); upd.put("status", "DISABLED");
            mapper.updateProcess(upd);
        }
        return R.of("productCode", productCode, "disabled", true);
    }
    /** 请购审批：items[] 逐行汇总为半成品需求（无 items 时按 payload 单行）。 */
    @SuppressWarnings("unchecked")
    private Map<String, Object> requisitionApproved(Map<String, Object> payload, String eventId) {
        List<Map<String, Object>> items = new ArrayList<>();
        Object raw = payload.get("items");
        if (raw instanceof List) items.addAll((List<Map<String, Object>>) raw);
        else items.add(payload);
        int created = 0;
        for (Map<String, Object> item : items) {
            String productCode = firstText(item, "productCode", "semiProductCode");
            if (productCode == null) continue; // 非半成品行（原料直采）不进 MES 需求
            mapper.insertDemand(R.of("id", mapper.nextId(), "productCode", productCode,
                    "productName", firstText(item, "productName", "name"),
                    "qty", R.bd(item, "qty") == null ? R.bd0(item, "quantity") : R.bd0(item, "qty"),
                    "unit", R.str(item, "unit"),
                    "storeCode", firstText(payload, "storeCode") != null
                            ? R.str(payload, "storeCode") : R.str(item, "storeCode"),
                    "storeName", firstText(payload, "storeName") != null
                            ? R.str(payload, "storeName") : R.str(item, "storeName"),
                    "demandDate", R.str(item, "demandDate") != null
                            ? R.str(item, "demandDate") : R.str(payload, "demandDate"),
                    "sourceEventId", eventId, "status", "OPEN"));
            created++;
        }
        if (created == 0) throw new BizException("REQUISITION_APPROVED 无半成品需求行");
        return R.of("demandRows", created);
    }
    public List<Map<String, Object>> exceptions() { return mapper.listExceptionRow(); }
    /** 异常重试：用原始 payload 重新走 handle（先删事件日志占用？失败未写日志，可直接重试）。 */
    public Map<String, Object> retry(long id) {
        Map<String, Object> ex = mapper.exceptionRowById(id);
        if (ex == null) throw new BizException("异常记录不存在");
        if ("RESOLVED".equals(R.str(ex, "status"))) throw new BizException("异常已解决");
        Map<String, Object> payload = JSON.parseObject(R.str(ex, "payloadJson"), Map.class);
        // 重试须换新 eventId 语义：原 eventId 若已成功处理过则 handle 返回 duplicate，同样视为解决
        Map<String, Object> result = handle(R.str(ex, "topic"), R.str(ex, "eventType"), payload);
        Map<String, Object> upd = new LinkedHashMap<>(ex);
        upd.put("status", "RESOLVED");
        upd.put("retryCount", R.int0(ex, "retryCount") + 1);
        upd.put("updatedAt", LocalDateTime.now().format(TS));
        mapper.updateExceptionRow(upd);
        return result;
    }
    private String firstText(Map<String, Object> m, String... keys) {
        for (String k : keys) {
            String v = R.str(m, k);
            if (v != null && !v.trim().isEmpty()) return v.trim();
        }
        return null;
    }
}
