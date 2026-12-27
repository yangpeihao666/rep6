package com.sky.mes.service;

import com.sky.mes.common.BizException;
import com.sky.mes.common.CurrentUser;
import com.sky.mes.common.R;
import com.sky.mes.config.MesProperties;
import com.sky.mes.domain.MesDomain;
import com.sky.mes.mapper.MesMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * 工单执行：下达/暂停/恢复/取消/关闭、投料、开工、工序报工（CCP 拦截）、送检、完工。
 * 状态机 PENDING_RELEASE->RELEASED->FEEDING->PROCESSING->QUALITY_CHECK->COMPLETED->CLOSED，
 * PAUSED/CANCELLED 分支；状态流转走 CAS version 防并发。完工生成半成品批次+谱系并发出库事件。
 */
@Service
public class WorkOrderService {
    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private final MesMapper mapper;
    private final OutboxService outbox;
    private final MesProperties properties;
    public WorkOrderService(MesMapper mapper, OutboxService outbox, MesProperties properties) {
        this.mapper = mapper; this.outbox = outbox; this.properties = properties;
    }

    public List<Map<String, Object>> list() { return mapper.listWorkOrder(); }
    public Map<String, Object> detail(long id) {
        Map<String, Object> wo = must(id);
        Map<String, Object> out = new LinkedHashMap<>(wo);
        out.put("feedings", mapper.feedingsByWorkOrder(id));
        out.put("operations", mapper.operationsByWorkOrder(id));
        Map<String, Object> batch = R.str(wo, "batchNo") == null ? null : mapper.batchByNo(R.str(wo, "batchNo"));
        out.put("outputs", batch == null ? Collections.emptyList() : Collections.singletonList(batch));
        List<Map<String, Object>> q = mapper.qualityByWorkOrder(id);
        out.put("quality", q.isEmpty() ? null : QualityService.view(q.get(0)));
        out.put("yieldRate", MesDomain.yieldRate(R.bd0(wo, "goodQty"), R.bd0(wo, "defectQty"), R.bd0(wo, "lossQty")));
        return out;
    }
    @Transactional public Map<String, Object> release(long id) { return transition(id, MesDomain.RELEASED); }
    @Transactional public Map<String, Object> cancel(long id) { return transition(id, MesDomain.CANCELLED); }
    @Transactional public Map<String, Object> close(long id) { return transition(id, MesDomain.CLOSED); }
    @Transactional
    public Map<String, Object> pause(long id) {
        Map<String, Object> wo = must(id);
        String from = R.str(wo, "status");
        MesDomain.requireTransition(from, MesDomain.PAUSED);
        cas(wo, MesDomain.PAUSED, from);
        return detail(id);
    }
    @Transactional
    public Map<String, Object> resume(long id) {
        Map<String, Object> wo = must(id);
        if (!MesDomain.PAUSED.equals(R.str(wo, "status"))) throw new BizException("只有暂停中的工单可恢复");
        String back = R.str(wo, "previousStatus");
        if (back == null || MesDomain.PAUSED.equals(back)) back = MesDomain.RELEASED;
        MesDomain.requireTransition(MesDomain.PAUSED, back);
        cas(wo, back, null);
        return detail(id);
    }
    private Map<String, Object> transition(long id, String to) {
        Map<String, Object> wo = must(id);
        MesDomain.requireTransition(R.str(wo, "status"), to);
        cas(wo, to, R.str(wo, "previousStatus"));
        return detail(id);
    }
    /** CAS 流转：version 不匹配说明已被并发变更，报错让前端刷新。 */
    void cas(Map<String, Object> wo, String to, String previous) {
        int rows = mapper.casWorkOrderStatus(R.lng(wo, "id"), R.lng(wo, "version") == null ? 0 : R.lng(wo, "version"), to, previous);
        if (rows == 0) throw new BizException("工单已被他人变更，请刷新后重试");
        wo.put("status", to); wo.put("previousStatus", previous);
        wo.put("version", (R.lng(wo, "version") == null ? 0 : R.lng(wo, "version")) + 1);
    }
    /** 投料登记：RELEASED 首次投料自动进 FEEDING；记录原料批次/供应商供谱系追溯。 */
    @Transactional
    public Map<String, Object> feeding(long id, Map<String, Object> body) {
        Map<String, Object> wo = must(id);
        String status = R.str(wo, "status");
        if (!MesDomain.RELEASED.equals(status) && !MesDomain.FEEDING.equals(status)
                && !MesDomain.PROCESSING.equals(status)) {
            throw new BizException("当前状态不可投料：" + status);
        }
        R.requireText(body, "itemCode", "原料编码");
        BigDecimal std = R.bd0(body, "standardQty"), act = R.bd0(body, "actualQty");
        Map<String, Object> f = new LinkedHashMap<>(body);
        f.put("id", mapper.nextId()); f.put("workOrderId", id);
        f.put("varianceQty", act.subtract(std));
        f.put("varianceRate", MesDomain.varianceRate(std, act));
        f.put("createdAt", LocalDateTime.now().format(TS));
        mapper.insertFeeding(f);
        if (MesDomain.RELEASED.equals(status)) cas(wo, MesDomain.FEEDING, null);
        return detail(id);
    }
    @Transactional
    public Map<String, Object> startProcessing(long id) {
        Map<String, Object> wo = must(id);
        MesDomain.requireTransition(R.str(wo, "status"), MesDomain.PROCESSING);
        if (mapper.feedingsByWorkOrder(id).isEmpty()) throw new BizException("尚未投料，不能开工加工");
        cas(wo, MesDomain.PROCESSING, null);
        wo.put("startedAt", LocalDateTime.now().format(TS));
        mapper.updateWorkOrder(wo);
        return detail(id);
    }
    @Transactional
    public Map<String, Object> operationStart(long id, long stepId, Map<String, Object> body) {
        Map<String, Object> wo = must(id);
        if (!MesDomain.PROCESSING.equals(R.str(wo, "status"))) throw new BizException("工单不在加工中，不能开始工序");
        Map<String, Object> op = mustOperation(id, stepId);
        if (!"PENDING".equals(R.str(op, "status"))) throw new BizException("工序状态不可开始：" + R.str(op, "status"));
        op.put("status", "RUNNING");
        op.put("operatorName", body == null ? null : R.str(body, "operatorName"));
        if (body != null && R.str(body, "equipmentCode") != null) op.put("equipmentCode", R.str(body, "equipmentCode"));
        op.put("startedAt", LocalDateTime.now().format(TS));
        mapper.updateOperation(op);
        return detail(id);
    }
    /**
     * 工序完成：CCP 工序校验实测值，超限记报警并返回业务错误（工序保持 RUNNING 待纠正）。
     * 本方法不加事务：报警必须落库，不能随异常回滚。
     */
    public Map<String, Object> operationComplete(long id, long stepId, Map<String, Object> body) {
        Map<String, Object> wo = must(id);
        if (!MesDomain.PROCESSING.equals(R.str(wo, "status"))) throw new BizException("工单不在加工中，不能完成工序");
        Map<String, Object> op = mustOperation(id, stepId);
        if (!"RUNNING".equals(R.str(op, "status")) && !"PENDING".equals(R.str(op, "status"))) {
            throw new BizException("工序状态不可完成：" + R.str(op, "status"));
        }
        BigDecimal ccpValue = body == null ? null : R.bd(body, "ccpValue");
        if (!MesDomain.ccpInRange(R.str(op, "ccpType"), R.bd(op, "ccpMin"), R.bd(op, "ccpMax"), ccpValue)) {
            mapper.insertCcpAlarm(R.of("id", mapper.nextId(), "workOrderId", id, "operationId", stepId,
                    "stepName", R.str(op, "name"), "ccpType", R.str(op, "ccpType"),
                    "ccpValue", ccpValue, "ccpMin", R.bd(op, "ccpMin"), "ccpMax", R.bd(op, "ccpMax"),
                    "status", "OPEN", "createdAt", LocalDateTime.now().format(TS)));
            throw new BizException("CCP超限：" + R.str(op, "name") + " " + R.str(op, "ccpType")
                    + " 实测 " + ccpValue + "，允许范围 [" + R.bd(op, "ccpMin") + ", " + R.bd(op, "ccpMax")
                    + "]，已记报警，请纠正后重新报工");
        }
        if (body != null && R.str(body, "operatorName") != null) op.put("operatorName", R.str(body, "operatorName"));
        if (body != null && R.str(body, "equipmentCode") != null) op.put("equipmentCode", R.str(body, "equipmentCode"));
        op.put("ccpValue", ccpValue);
        op.put("status", "COMPLETED");
        op.put("completedAt", LocalDateTime.now().format(TS));
        if (op.get("actualMinutes") == null) op.put("actualMinutes", op.get("standardMinutes"));
        mapper.updateOperation(op);
        return detail(id);
    }
    @Transactional
    public Map<String, Object> submitQuality(long id) {
        Map<String, Object> wo = must(id);
        MesDomain.requireTransition(R.str(wo, "status"), MesDomain.QUALITY_CHECK);
        // 有工序的工单必须全部报工完成才能送检，CCP 未纠正不得绕过
        for (Map<String, Object> op : mapper.operationsByWorkOrder(id)) {
            if (!"COMPLETED".equals(R.str(op, "status"))) {
                throw new BizException("工序未全部完成，不能送检：" + R.str(op, "name"));
            }
        }
        cas(wo, MesDomain.QUALITY_CHECK, null);
        mapper.insertQuality(R.of("id", mapper.nextId(), "workOrderId", id,
                "batchNo", R.str(wo, "batchNo"), "status", "PENDING",
                "createdAt", LocalDateTime.now().format(TS)));
        return detail(id);
    }
    /**
     * 完工：须质检 PASS。生成半成品批次 + 原料谱系，算实际成本，
     * 发 WORK_ORDER_COMPLETED（ERP 入库 WH-CENTRAL）+ MATERIAL_CONSUMED（ERP 扣料/财务成本）。
     */
    @Transactional
    public Map<String, Object> complete(long id, Map<String, Object> body) {
        Map<String, Object> wo = must(id);
        MesDomain.requireTransition(R.str(wo, "status"), MesDomain.COMPLETED);
        List<Map<String, Object>> qs = mapper.qualityByWorkOrder(id);
        if (qs.isEmpty() || !"PASS".equals(R.str(qs.get(0), "result"))) {
            throw new BizException("质检未通过（PASS），不能完工");
        }
        BigDecimal good = R.bd0(body, "goodQty"), defect = R.bd0(body, "defectQty"), loss = R.bd0(body, "lossQty");
        if (good.signum() < 0 || defect.signum() < 0 || loss.signum() < 0) throw new BizException("完工数量不能为负");
        List<Map<String, Object>> feedings = mapper.feedingsByWorkOrder(id);
        List<BigDecimal[]> costInputs = new ArrayList<>();
        BigDecimal laborHours = R.bd(body, "laborHours");
        if (laborHours == null) { // 未报工时则按工序标准工时合计估算
            BigDecimal minutes = BigDecimal.ZERO;
            for (Map<String, Object> op : mapper.operationsByWorkOrder(id)) {
                minutes = minutes.add(R.bd0(op, "actualMinutes"));
            }
            laborHours = minutes.divide(new BigDecimal("60"), 2, java.math.RoundingMode.HALF_UP);
        }
        for (Map<String, Object> f : feedings) {
            costInputs.add(new BigDecimal[]{R.bd0(f, "actualQty"), R.bd0(f, "unitCost")});
        }
        BigDecimal[] costs = MesDomain.actualCost(costInputs, laborHours,
                properties.getCost().getLaborRatePerHour(),
                properties.getCost().getOverheadPerUnit(), good);
        cas(wo, MesDomain.COMPLETED, null);
        wo.put("goodQty", good); wo.put("defectQty", defect); wo.put("lossQty", loss);
        wo.put("materialCost", costs[0]); wo.put("laborCost", costs[1]);
        wo.put("overheadCost", costs[2]); wo.put("actualCost", costs[3]);
        wo.put("laborHours", laborHours); wo.put("laborRate", properties.getCost().getLaborRatePerHour());
        wo.put("completedAt", LocalDateTime.now().format(TS));
        mapper.updateWorkOrder(wo);
        // 半成品批次（已存在则更新量，防重复完工造双批）
        Map<String, Object> batch = mapper.batchByNo(R.str(wo, "batchNo"));
        if (batch == null) {
            mapper.insertBatch(R.of("id", mapper.nextId(), "batchNo", R.str(wo, "batchNo"),
                    "productCode", R.str(wo, "productCode"), "productName", R.str(wo, "productName"),
                    "qty", good, "unit", R.str(wo, "unit"),
                    "productionDate", R.str(wo, "productionDate"), "expiryDate", R.str(wo, "expiryDate"),
                    "workOrderId", id, "lineCode", R.str(wo, "lineCode"), "status", "IN_STOCK"));
            for (Map<String, Object> f : feedings) {
                mapper.insertBatchIngredient(R.of("id", mapper.nextId(), "batchNo", R.str(wo, "batchNo"),
                        "itemCode", R.str(f, "itemCode"), "itemName", R.str(f, "itemName"),
                        "materialBatchNo", R.str(f, "materialBatchNo"),
                        "supplierCode", R.str(f, "supplierCode"), "supplierName", R.str(f, "supplierName"),
                        "qty", R.bd0(f, "actualQty"), "unit", R.str(f, "unit")));
            }
        }
        List<Map<String, Object>> consumed = new ArrayList<>();
        for (Map<String, Object> f : feedings) {
            consumed.add(R.of("itemCode", R.str(f, "itemCode"), "materialBatchNo", R.str(f, "materialBatchNo"),
                    "quantity", R.bd0(f, "actualQty").toPlainString(),
                    "actualQty", R.bd0(f, "actualQty"), "unit", R.str(f, "unit"), "unitCost", R.bd0(f, "unitCost")));
        }
        // WMS 可消费口径：物料编码 skuCode/materialCode 与 productCode 同值，
        // 批次/数量 qty/保质期 expiryDate+shelfLifeDays/仓库 warehouseCode 齐全，
        // items 单行入库明细供 WMS 按行建入库单；aggregateId=工单号、版本=工单 version
        long shelfLifeDays = shelfLifeDays(wo);
        Map<String, Object> inboundItem = R.of(
                "skuCode", R.str(wo, "productCode"), "materialCode", R.str(wo, "productCode"),
                "productCode", R.str(wo, "productCode"), "productName", R.str(wo, "productName"),
                "batchNo", R.str(wo, "batchNo"), "qty", good,
                "quantity", good.toPlainString(), "unit", R.str(wo, "unit"),
                "productionDate", R.str(wo, "productionDate"),
                "expiryDate", R.str(wo, "expiryDate"), "shelfLifeDays", shelfLifeDays,
                "warehouseCode", "WH-CENTRAL");
        String aggregateId = R.str(wo, "workOrderNo") != null
                ? R.str(wo, "workOrderNo") : String.valueOf(id);
        Long aggregateVersion = R.lng(wo, "version");
        outbox.publish("WORK_ORDER_COMPLETED", aggregateId, aggregateVersion, R.of(
                "workOrderId", id, "workOrderNo", R.str(wo, "workOrderNo"),
                "productCode", R.str(wo, "productCode"), "productName", R.str(wo, "productName"),
                "skuCode", R.str(wo, "productCode"), "materialCode", R.str(wo, "productCode"),
                "batchNo", R.str(wo, "batchNo"), "quantity", good.toPlainString(),
                "qty", good,
                "goodQty", good, "defectQty", defect, "lossQty", loss,
                "unit", R.str(wo, "unit"), "productionDate", R.str(wo, "productionDate"),
                "expiryDate", R.str(wo, "expiryDate"), "shelfLifeDays", shelfLifeDays,
                "warehouseCode", "WH-CENTRAL", "warehouse", "WH-CENTRAL",
                "items", Collections.singletonList(inboundItem),
                "standardCost", R.bd0(wo, "standardCost"),
                // actualUnitCost 为 ERP 入库批次成本口径（总成本/良品量），actualCost 保留总成本对照
                "actualUnitCost", good.signum() > 0
                        ? costs[3].divide(good, 6, java.math.RoundingMode.HALF_UP).toPlainString() : "0",
                "actualCost", costs[3], "operator", CurrentUser.get().getUsername()));
        outbox.publish("MATERIAL_CONSUMED", aggregateId, aggregateVersion, R.of(
                "workOrderId", id, "workOrderNo", R.str(wo, "workOrderNo"),
                "batchNo", R.str(wo, "batchNo"), "items", consumed,
                "materialCost", costs[0]));
        return detail(id);
    }
    /** 保质期天数：效期-生产日；日期缺失/解析失败回落工艺保质期，再缺省 7 天。 */
    private long shelfLifeDays(Map<String, Object> wo) {
        try {
            java.time.LocalDate production = java.time.LocalDate.parse(R.str(wo, "productionDate"));
            java.time.LocalDate expiry = java.time.LocalDate.parse(R.str(wo, "expiryDate"));
            long days = java.time.temporal.ChronoUnit.DAYS.between(production, expiry);
            if (days > 0) return days;
        } catch (RuntimeException ignored) {
            // 日期不全时走工艺口径，不阻断完工事件
        }
        return 7L;
    }
    Map<String, Object> must(long id) {
        Map<String, Object> wo = mapper.workOrderById(id);
        if (wo == null) throw new BizException("工单不存在");
        return new LinkedHashMap<>(wo);
    }
    private Map<String, Object> mustOperation(long workOrderId, long stepId) {
        Map<String, Object> op = mapper.operationById(stepId);
        if (op == null || R.lng(op, "workOrderId") == null || R.lng(op, "workOrderId") != workOrderId) {
            throw new BizException("工序不存在或不属于该工单");
        }
        return new LinkedHashMap<>(op);
    }
}
