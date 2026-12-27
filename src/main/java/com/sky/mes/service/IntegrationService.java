package com.sky.mes.service;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import com.sky.mes.common.BizException;
import com.sky.mes.common.R;
import com.sky.mes.mapper.MesMapper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * 入站集成：recipe-events（配方发布/停用 -> 半成品工艺基础同步）、
 * requisition-events（门店订货批准 -> 半成品需求汇总，取消冲减）。
 * <p>
 * 八系统统一契约口径：信封顶层 eventId/contractVersion/eventType/
 * aggregateId/aggregateVersion/occurredAt/payload，消费兼容旧位置
 * （payload 内 contractVersion/eventId 等）。幂等先登记 eventId
 * （mes_event_log 唯一键，状态 PROCESSING）再处理，成功标
 * PROCESSED、失败标 FAILED 可重试且进异常队列，不重复执行业务；
 * 缺 eventId 按业务键确定性派生，禁止随机 UUID。
 * Kafka 消费者与 /simulate 手工模拟走同一入口，口径一致。
 */
@Service
public class IntegrationService {
    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    /** 异常自动重试上限：达上限转 DEAD 停自动重试，保留人工 retry 入口。 */
    static final int MAX_EXCEPTION_RETRIES = 10;
    private final MesMapper mapper;
    private final MasterService master;
    public IntegrationService(MesMapper mapper, MasterService master) {
        this.mapper = mapper; this.master = master;
    }

    /**
     * 统一入口（payload 口径，模拟与旧调用方用）；eventId 可在
     * payload 内，缺失按业务键确定性派生。重复已处理返回 duplicate。
     */
    public Map<String, Object> handle(String topic, String eventType, Map<String, Object> payload) {
        if (payload == null) payload = Collections.emptyMap();
        String eventId = firstText(payload, "eventId");
        if (eventId == null) {
            eventId = deriveEventId(topic, eventType,
                    firstText(payload, "requisitionNumber", "dishCode", "productCode"),
                    firstText(payload, "storeCode", "version"));
        }
        return handleRegistered(topic, eventType, payload, eventId);
    }

    /**
     * 信封原文入口（Kafka 消费用）：顶层字段优先、payload 内旧位置
     * 兼容；解析失败或缺 eventId/eventType 进异常队列后抛错，
     * 消费端据此 ack 不堵分区。返回处理摘要。
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> handleEnvelope(String topic, String rawMessage) {
        JSONObject envelope;
        try {
            envelope = JSON.parseObject(rawMessage);
        } catch (RuntimeException e) {
            recordRawException(topic, rawMessage, "信封解析失败：" + e.getMessage());
            throw new BizException("事件信封解析失败，已进异常队列");
        }
        if (envelope == null) {
            recordRawException(topic, rawMessage, "信封为空");
            throw new BizException("事件信封为空，已进异常队列");
        }
        JSONObject payloadJson = envelope.getJSONObject("payload");
        Map<String, Object> payload = payloadJson == null
                ? new LinkedHashMap<>()
                : JSON.parseObject(payloadJson.toJSONString(), Map.class);
        String eventId = firstText(envelope.getString("eventId"),
                firstText(payload, "eventId"));
        String eventType = firstText(envelope.getString("eventType"),
                firstText(payload, "eventType"));
        if (eventId == null || eventType == null) {
            recordRawException(topic, rawMessage, "信封缺少 eventId/eventType");
            throw new BizException("事件信封缺少 eventId/eventType，已进异常队列");
        }
        // 顶层契约字段回填 payload 副本，业务处理与异常留痕读一份即可
        payload.put("eventId", eventId);
        payload.put("eventType", eventType);
        if (envelope.get("contractVersion") != null) {
            payload.put("contractVersion", envelope.get("contractVersion"));
        }
        if (envelope.get("aggregateId") != null) {
            payload.put("aggregateId", envelope.get("aggregateId"));
        }
        if (envelope.get("aggregateVersion") != null) {
            payload.put("aggregateVersion", envelope.get("aggregateVersion"));
        }
        return handleRegistered(topic, eventType, payload, eventId);
    }

    /**
     * 先登记后处理：登记行 PROCESSING 占唯一键，重复投递查到
     * PROCESSED/IGNORED 直接 duplicate；FAILED 允许重试处理
     * （异常队列自动/人工重试走这里）；处理失败标 FAILED 并
     * 进/更新异常队列（退避封顶），向上抛给调用方决定 ack。
     * 注意 dispatch 与登记不在同一事务注解内时，失败靠 FAILED
     * 状态标记可重试，已落库的业务行以 eventId 关联防重复汇总
     * （需求行 sourceEventId、半成品 upsert 均为幂等口径）。
     */
    Map<String, Object> handleRegistered(String topic, String eventType,
                                         Map<String, Object> payload, String eventId) {
        Map<String, Object> existing = mapper.eventLogByEventId(eventId);
        Map<String, Object> logRow;
        if (existing != null) {
            String status = R.str(existing, "status");
            if (!"FAILED".equals(status)) {
                return R.of("eventId", eventId, "duplicate", true, "status", "IGNORED");
            }
            logRow = new LinkedHashMap<>(existing);
            logRow.put("status", "PROCESSING");
            logRow.put("topic", topic);
            logRow.put("eventType", eventType);
            logRow.put("payloadJson", JSON.toJSONString(payload));
            mapper.updateEventLog(logRow);
        } else {
            logRow = R.of("id", mapper.nextId(), "eventId", eventId, "topic", topic,
                    "eventType", eventType, "payloadJson", JSON.toJSONString(payload),
                    "status", "PROCESSING", "createdAt", LocalDateTime.now().format(TS));
            try {
                mapper.insertEventLog(logRow);
            } catch (DuplicateKeyException duplicate) {
                // 并发重投另一线程已登记：按重复处理，不重复执行业务
                return R.of("eventId", eventId, "duplicate", true, "status", "IGNORED");
            }
        }
        try {
            Map<String, Object> result = dispatch(topic, eventType, payload, eventId);
            logRow.put("status", Boolean.TRUE.equals(result.get("ignored"))
                    ? "IGNORED" : "PROCESSED");
            mapper.updateEventLog(logRow);
            result.put("eventId", eventId);
            result.put("duplicate", false);
            result.put("status", logRow.get("status"));
            return result;
        } catch (RuntimeException e) {
            logRow.put("status", "FAILED");
            mapper.updateEventLog(logRow);
            upsertException(eventId, topic, eventType, JSON.toJSONString(payload),
                    e.getMessage());
            throw e;
        }
    }

    @Transactional
    Map<String, Object> dispatch(String topic, String eventType, Map<String, Object> payload, String eventId) {
        if ("recipe-events".equals(topic)) {
            if ("RECIPE_PUBLISHED".equals(eventType)) return recipePublished(payload);
            if ("RECIPE_DISABLED".equals(eventType)) return recipeDisabled(payload);
        }
        if ("requisition-events".equals(topic)) {
            if ("REQUISITION_APPROVED".equals(eventType)) {
                return requisitionApproved(payload, eventId);
            }
            if ("REQUISITION_CANCELLED".equals(eventType)) {
                return requisitionCancelled(payload);
            }
            // 非需求事件（收货/退货等）忽略不进异常队列：MES 需求只认批准与取消
            return R.of("ignored", true, "reason", "非需求事件忽略：" + eventType);
        }
        throw new BizException("不支持的事件：" + topic + "/" + eventType);
    }

    /**
     * 配方发布：只同步 semiFinished=true 的半成品（成品菜忽略不建
     * 半成品/工艺，返回 ignored）；旧事件无 semiFinished 标记时
     * 按历史口径同步（productCode 在场即半成品样本）。
     * 名称认 productName/dishName/name，单位认 unit/outputUnit，
     * 工序认 steps/processSteps，用量在工序 sopText 与 materials
     * 里落工艺骨架；已有工艺只更新名称/状态/版本，不覆盖现场
     * 工序/CCP（现场维护优先，配方改版不冲执行参数）。
     */
    private Map<String, Object> recipePublished(Map<String, Object> payload) {
        if (Boolean.FALSE.equals(boolOrNull(payload, "semiFinished"))) {
            return R.of("ignored", true, "synced", false,
                    "reason", "成品菜配方不进 MES 半成品同步",
                    "productCode", firstText(payload, "productCode", "dishCode"));
        }
        String productCode = firstText(payload, "productCode", "semiProductCode", "dishCode");
        if (productCode == null) throw new BizException("RECIPE_PUBLISHED 缺少 productCode");
        String productName = firstText(payload, "productName", "dishName", "name");
        String itemCode = firstText(payload, "itemCode");
        String unit = firstText(payload, "unit", "outputUnit");
        String version = firstText(payload, "version", "recipeVersion");
        Map<String, Object> semi = mapper.semiByCode(productCode);
        if (semi == null) {
            mapper.insertSemiProduct(R.of("id", mapper.nextId(), "productCode", productCode,
                    "productName", productName, "itemCode", itemCode, "unit", unit,
                    "status", "ENABLED", "recipeVersion", version));
        } else {
            Map<String, Object> upd = new LinkedHashMap<>(semi);
            if (productName != null) upd.put("productName", productName);
            if (itemCode != null) upd.put("itemCode", itemCode);
            if (unit != null) upd.put("unit", unit);
            upd.put("status", "ENABLED");
            upd.put("recipeVersion", version);
            mapper.updateSemiProduct(upd);
        }
        List<Map<String, Object>> steps = stepsOf(payload);
        Map<String, Object> process = master.processForProduct(productCode);
        if (process == null) {
            Map<String, Object> body = R.of("code", productCode, "name",
                    (productName == null ? productCode : productName) + "工艺",
                    "productCode", productCode, "productName", productName,
                    "unit", unit, "status", "ENABLED",
                    "standardCostPerUnit", decimalOrNull(payload, "standardCost"),
                    "steps", steps);
            master.create("processes", body);
        } else {
            // 已有工艺：名称/单位/版本跟随配方，工序与 CCP 保留现场维护值
            Map<String, Object> upd = new LinkedHashMap<>(process);
            upd.remove("steps");
            if (productName != null) upd.put("productName", productName);
            if (unit != null) upd.put("unit", unit);
            upd.put("status", "ENABLED");
            if (version != null) {
                try {
                    upd.put("versionNo", Integer.valueOf(version.replaceAll("[^0-9]", "")));
                } catch (RuntimeException ignored) {
                    // 版本非数字不覆盖工艺版本
                }
            }
            mapper.updateProcess(upd);
        }
        return R.of("productCode", productCode, "productName", productName,
                "synced", true, "stepCount", steps.size());
    }

    private Map<String, Object> recipeDisabled(Map<String, Object> payload) {
        if (Boolean.FALSE.equals(boolOrNull(payload, "semiFinished"))) {
            return R.of("ignored", true, "disabled", false,
                    "reason", "成品菜配方停用不进 MES",
                    "productCode", firstText(payload, "productCode", "dishCode"));
        }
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

    /**
     * 订货批准：items[] 逐行认 productCode，只汇总半成品行
     * （semiFinished=false 的原料/成品行跳过；旧事件无标记时
     * 有 productCode 即按半成品行兼容）。无半成品行不是异常
     * （整单原料直采很常见），返回 demandRows=0 忽略不进异常队列。
     * 需求日期认 expectedDeliveryDate/demandDate/deliveryDate，
     * 数量认 qty/quantity，需求行带 requisitionNumber 供取消冲减定位。
     */
    @SuppressWarnings("unchecked")
    private Map<String, Object> requisitionApproved(Map<String, Object> payload, String eventId) {
        // 失败重试防重复汇总：同 eventId 已落需求行则视为已汇总直接返回
        String requisitionNumber = firstText(payload, "requisitionNumber");
        if (requisitionNumber != null) {
            long existing = mapper.demandsByRequisition(requisitionNumber).stream()
                    .filter(d -> eventId.equals(R.str(d, "sourceEventId"))).count();
            if (existing > 0) {
                return R.of("demandRows", (int) existing, "skippedRows", 0,
                        "alreadySummarized", true);
            }
        }
        List<Map<String, Object>> items = itemsOf(payload);
        String demandDate = firstText(payload, "expectedDeliveryDate", "demandDate",
                "deliveryDate");
        int created = 0;
        int skipped = 0;
        for (Map<String, Object> item : items) {
            String productCode = firstText(item, "productCode", "semiProductCode");
            if (productCode == null
                    || Boolean.FALSE.equals(boolOrNull(item, "semiFinished"))) {
                skipped++;
                continue;
            }
            mapper.insertDemand(R.of("id", mapper.nextId(), "productCode", productCode,
                    "productName", firstText(item, "productName", "name"),
                    "qty", R.bd(item, "qty") == null ? R.bd0(item, "quantity") : R.bd0(item, "qty"),
                    "unit", R.str(item, "unit"),
                    "storeCode", firstText(payload, "storeCode") != null
                            ? R.str(payload, "storeCode") : R.str(item, "storeCode"),
                    "storeName", firstText(payload, "storeName") != null
                            ? R.str(payload, "storeName") : R.str(item, "storeName"),
                    "demandDate", firstText(item, "demandDate", "expectedDeliveryDate") != null
                            ? firstText(item, "demandDate", "expectedDeliveryDate") : demandDate,
                    "requisitionNumber", firstText(payload, "requisitionNumber"),
                    "sourceEventId", eventId, "status", "OPEN"));
            created++;
        }
        Map<String, Object> result = R.of("demandRows", created, "skippedRows", skipped);
        if (created == 0) {
            result.put("ignored", true);
            result.put("reason", "无半成品需求行，忽略不进异常队列");
        }
        return result;
    }

    /**
     * 订货取消：按 requisitionNumber 定位 OPEN 需求逐行冲减
     * （同 productCode 扣减数量，扣完置 CANCELLED）；已 PLANNED
     * 进计划的需求不冲减（计划已生成，人工调整计划），只计数提示。
     * 定位不到需求（批准时无半成品行/已冲减）忽略不进异常队列。
     */
    private Map<String, Object> requisitionCancelled(Map<String, Object> payload) {
        String requisitionNumber = firstText(payload, "requisitionNumber");
        if (requisitionNumber == null) {
            return R.of("ignored", true, "reason", "取消事件缺 requisitionNumber，无法定位需求");
        }
        Map<String, BigDecimal> cancelQty = new LinkedHashMap<>();
        for (Map<String, Object> item : itemsOf(payload)) {
            String productCode = firstText(item, "productCode", "semiProductCode");
            if (productCode == null
                    || Boolean.FALSE.equals(boolOrNull(item, "semiFinished"))) {
                continue;
            }
            BigDecimal qty = R.bd(item, "qty") == null
                    ? R.bd0(item, "quantity") : R.bd0(item, "qty");
            cancelQty.merge(productCode, qty, BigDecimal::add);
        }
        int reduced = 0;
        int planned = 0;
        for (Map<String, Object> demand : mapper.demandsByRequisition(requisitionNumber)) {
            if ("PLANNED".equals(R.str(demand, "status"))) {
                planned++;
                continue;
            }
            if (!"OPEN".equals(R.str(demand, "status"))) {
                continue;
            }
            BigDecimal cancel = cancelQty.getOrDefault(
                    R.str(demand, "productCode"), BigDecimal.ZERO);
            if (cancel.signum() <= 0) {
                continue;
            }
            BigDecimal remain = R.bd0(demand, "qty").subtract(cancel);
            Map<String, Object> upd = new LinkedHashMap<>(demand);
            if (remain.signum() <= 0) {
                upd.put("qty", BigDecimal.ZERO);
                upd.put("status", "CANCELLED");
            } else {
                upd.put("qty", remain);
            }
            mapper.updateDemand(upd);
            reduced++;
        }
        Map<String, Object> result = R.of("requisitionNumber", requisitionNumber,
                "reducedRows", reduced, "plannedRows", planned);
        if (reduced == 0 && planned == 0) {
            result.put("ignored", true);
            result.put("reason", "无可冲减的 OPEN 需求，忽略不进异常队列");
        }
        return result;
    }

    public List<Map<String, Object>> exceptions() { return mapper.listExceptionRow(); }

    /**
     * 异常重试（人工入口）：用原始 payload 重新走登记处理；
     * 成功标 RESOLVED，失败由 handleRegistered 更新异常退避并抛错。
     * payloadJson 可能是信封原文（解析失败类）或 payload，两者都认。
     */
    @SuppressWarnings("unchecked")
    public Map<String, Object> retry(long id) {
        Map<String, Object> ex = mapper.exceptionRowById(id);
        if (ex == null) throw new BizException("异常记录不存在");
        if ("RESOLVED".equals(R.str(ex, "status"))) throw new BizException("异常已解决");
        String payloadJson = R.str(ex, "payloadJson");
        Map<String, Object> result;
        JSONObject parsed = null;
        try {
            parsed = JSON.parseObject(payloadJson);
        } catch (RuntimeException ignored) {
            // 原文非 JSON（毒丸），下面按信封入口再走会再次进异常并抛错
        }
        if (parsed != null && parsed.getJSONObject("payload") != null) {
            result = handleEnvelope(R.str(ex, "topic"), payloadJson);
        } else if (parsed != null) {
            Map<String, Object> payload = JSON.parseObject(payloadJson, Map.class);
            result = handle(R.str(ex, "topic"), R.str(ex, "eventType"), payload);
        } else {
            result = handleEnvelope(R.str(ex, "topic"), payloadJson);
        }
        Map<String, Object> upd = new LinkedHashMap<>(ex);
        upd.put("status", "RESOLVED");
        upd.put("retryCount", R.int0(ex, "retryCount") + 1);
        upd.put("nextRetryAt", null);
        upd.put("updatedAt", LocalDateTime.now().format(TS));
        mapper.updateExceptionRow(upd);
        return result;
    }

    /**
     * 异常队列自动重试调度（退避封顶）：扫到期 OPEN 异常逐条重试，
     * 单条失败不拖垮整批（失败已在 handleRegistered 里更新退避）；
     * 达重试上限转 DEAD 停自动重试，人工 retry 仍可重放。
     * 返回本轮尝试条数。批量上限防一轮全量重放打爆下游。
     */
    public int retryDueExceptions(int batchLimit) {
        int limit = Math.max(1, Math.min(100, batchLimit));
        List<Map<String, Object>> due = mapper.dueExceptions(
                LocalDateTime.now().format(TS), limit);
        int attempted = 0;
        for (Map<String, Object> ex : due) {
            attempted++;
            try {
                retry(R.lng(ex, "id"));
            } catch (RuntimeException e) {
                Map<String, Object> current = mapper.exceptionRowById(R.lng(ex, "id"));
                if (current != null && R.int0(current, "retryCount") >= MAX_EXCEPTION_RETRIES) {
                    Map<String, Object> upd = new LinkedHashMap<>(current);
                    upd.put("status", "DEAD");
                    upd.put("nextRetryAt", null);
                    upd.put("updatedAt", LocalDateTime.now().format(TS));
                    mapper.updateExceptionRow(upd);
                }
            }
        }
        return attempted;
    }

    /** 解析失败原文进异常队列：确定性派生 id，同毒丸重投只登记一次。 */
    public String recordRawException(String topic, String rawMessage, String error) {
        String derivedId = deriveEventId(topic, rawMessage);
        upsertException(derivedId, topic, "PARSE_FAILED", rawMessage, error);
        return derivedId;
    }

    /** 异常登记/更新：同 eventId 已有 OPEN 行则更新错误与退避，不堆重复行。 */
    private void upsertException(String eventId, String topic, String eventType,
                                 String payloadJson, String error) {
        LocalDateTime now = LocalDateTime.now();
        Map<String, Object> existing = mapper.exceptionByEventId(eventId);
        if (existing != null && !"RESOLVED".equals(R.str(existing, "status"))) {
            int retryCount = R.int0(existing, "retryCount") + 1;
            Map<String, Object> upd = new LinkedHashMap<>(existing);
            upd.put("errorMessage", truncate(error));
            upd.put("retryCount", retryCount);
            upd.put("status", retryCount >= MAX_EXCEPTION_RETRIES ? "DEAD" : "OPEN");
            upd.put("nextRetryAt", retryCount >= MAX_EXCEPTION_RETRIES
                    ? null : now.plusSeconds(backoffSeconds(retryCount)).format(TS));
            upd.put("updatedAt", now.format(TS));
            mapper.updateExceptionRow(upd);
            return;
        }
        mapper.insertExceptionRow(R.of("id", mapper.nextId(), "eventId", eventId,
                "topic", topic, "eventType", eventType, "payloadJson", payloadJson,
                "errorMessage", truncate(error), "status", "OPEN", "retryCount", 0,
                "nextRetryAt", now.plusSeconds(backoffSeconds(0)).format(TS),
                "createdAt", now.format(TS), "updatedAt", now.format(TS)));
    }

    /** 指数退避封顶 300 秒：2^retry 秒，封顶后恒 300。 */
    static long backoffSeconds(int retryCount) {
        return Math.min(300L, 1L << Math.min(Math.max(retryCount, 0), 8));
    }

    private String truncate(String message) {
        if (message == null) return "未知错误";
        return message.length() > 500 ? message.substring(0, 500) : message;
    }

    /** 缺 eventId 确定性派生：业务键拼串 SHA-256 前缀，同事件重投同 id。 */
    static String deriveEventId(String... businessKeys) {
        StringBuilder joined = new StringBuilder();
        for (String key : businessKeys) {
            if (joined.length() > 0) joined.append('|');
            joined.append(key == null ? "" : key.trim());
        }
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(joined.toString().getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new StringBuilder("derived-");
            for (int i = 0; i < 16 && i < digest.length; i++) {
                hex.append(String.format("%02x", digest[i]));
            }
            return hex.toString();
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 不可用", e);
        }
    }

    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> itemsOf(Map<String, Object> payload) {
        Object raw = payload.get("items");
        if (raw instanceof List) {
            List<Map<String, Object>> items = new ArrayList<>();
            for (Object row : (List<Object>) raw) {
                if (row instanceof Map) items.add((Map<String, Object>) row);
            }
            return items;
        }
        return Collections.singletonList(payload);
    }

    /** 工序行：认 steps/processSteps；无工序但有 materials 时按用量行生成投料工序骨架。 */
    @SuppressWarnings("unchecked")
    private List<Map<String, Object>> stepsOf(Map<String, Object> payload) {
        Object raw = payload.get("steps") != null
                ? payload.get("steps") : payload.get("processSteps");
        if (raw instanceof List && !((List<Object>) raw).isEmpty()) {
            List<Map<String, Object>> steps = new ArrayList<>();
            for (Object row : (List<Object>) raw) {
                if (row instanceof Map) steps.add(new LinkedHashMap<>((Map<String, Object>) row));
            }
            return steps;
        }
        Object materials = payload.get("materials") != null
                ? payload.get("materials") : payload.get("items");
        List<Map<String, Object>> steps = new ArrayList<>();
        if (materials instanceof List) {
            int seq = 1;
            for (Object row : (List<Object>) materials) {
                if (!(row instanceof Map)) continue;
                Map<String, Object> material = (Map<String, Object>) row;
                String name = firstText(material, "itemName", "name", "productName");
                String usage = firstText(material, "usageQty", "quantity", "qty");
                steps.add(R.of("seq", seq++, "name", "投料-" + (name == null ? "" : name),
                        "sopText", "按配方用量投料 " + name + " " + usage
                                + firstText(material, "unit")));
            }
        }
        return steps;
    }

    private Boolean boolOrNull(Map<String, Object> map, String key) {
        Object value = map == null ? null : map.get(key);
        if (value == null) return null;
        if (value instanceof Boolean) return (Boolean) value;
        if (value instanceof Number) return ((Number) value).intValue() != 0;
        String text = String.valueOf(value).trim();
        if ("true".equalsIgnoreCase(text) || "1".equals(text)) return Boolean.TRUE;
        if ("false".equalsIgnoreCase(text) || "0".equals(text)) return Boolean.FALSE;
        return null;
    }

    private BigDecimal decimalOrNull(Map<String, Object> map, String key) {
        try {
            return R.bd(map, key);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private String firstText(Map<String, Object> m, String... keys) {
        for (String k : keys) {
            String v = R.str(m, k);
            if (v != null && !v.trim().isEmpty()) return v.trim();
        }
        return null;
    }

    private String firstText(String first, String second) {
        if (first != null && !first.trim().isEmpty()) return first.trim();
        return second != null && !second.trim().isEmpty() ? second.trim() : null;
    }
}
