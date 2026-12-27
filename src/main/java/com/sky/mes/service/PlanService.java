package com.sky.mes.service;

import com.alibaba.fastjson.JSON;
import com.sky.mes.common.BizException;
import com.sky.mes.common.R;
import com.sky.mes.domain.MesDomain;
import com.sky.mes.mapper.MesMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * 生产计划：手工建计划 / 按需求汇总生成建议 / 审批 / 下达拆批生成工单。
 * 需求来源：requisition-events 汇总的半成品需求（mes_demand OPEN）+ 安全库存 + 预测。
 * 拆批按产线 maxBatchQty，批次号 = 计划批次号-序号，效期 = 生产日 + 工艺保质期。
 */
@Service
public class PlanService {
    private final MesMapper mapper;
    private final MasterService master;
    public PlanService(MesMapper mapper, MasterService master) { this.mapper = mapper; this.master = master; }

    public List<Map<String, Object>> list() {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> p : mapper.listPlan()) out.add(view(p));
        return out;
    }
    public Map<String, Object> detail(long id) {
        Map<String, Object> p = mapper.planById(id);
        if (p == null) throw new BizException("计划不存在");
        return view(p);
    }
    @Transactional
    public Map<String, Object> create(Map<String, Object> body) {
        String productCode = R.requireText(body, "productCode", "半成品编码");
        BigDecimal qty = R.bd(body, "plannedQty");
        if (qty == null || qty.signum() <= 0) throw new BizException("计划量必须大于0");
        String date = R.str(body, "productionDate");
        if (date == null) date = LocalDate.now().toString();
        Map<String, Object> plan = buildPlan(productCode, R.str(body, "productName"), qty,
                R.str(body, "unit"), date, R.str(body, "lineCode"),
                Collections.singletonList(R.of("source", "MANUAL", "qty", qty)),
                R.bd0(body, "safetyStockQty"), R.bd0(body, "forecastQty"));
        mapper.insertPlan(plan);
        return view(mapper.planById(R.lng(plan, "id")));
    }
    /** 生成建议计划：按产品汇总 OPEN 需求，量 = 需求 + 安全 + 预测；需求标记 PLANNED 防重复生成。 */
    @Transactional
    public List<Map<String, Object>> generate(Map<String, Object> body) {
        String date = R.str(body, "productionDate");
        if (date == null) date = LocalDate.now().plusDays(1).toString();
        BigDecimal safety = R.bd0(body, "safetyStockQty");
        BigDecimal forecast = R.bd0(body, "forecastQty");
        Map<String, List<Map<String, Object>>> byProduct = new LinkedHashMap<>();
        for (Map<String, Object> d : mapper.openDemands()) {
            byProduct.computeIfAbsent(R.str(d, "productCode"), k -> new ArrayList<>()).add(d);
        }
        List<Map<String, Object>> out = new ArrayList<>();
        if (byProduct.isEmpty()) {
            // 无汇总需求时仅凭安全+预测生成酱料建议（演示闭环）；皆为0则明确报错不造数
            if (safety.add(forecast).signum() <= 0) {
                throw new BizException("暂无已汇总需求，且安全库存与预测均为0，无可生成计划");
            }
            byProduct.put("SEMI-SAUCE-001", Collections.emptyList());
        }
        for (Map.Entry<String, List<Map<String, Object>>> e : byProduct.entrySet()) {
            BigDecimal demandQty = BigDecimal.ZERO;
            List<Map<String, Object>> sources = new ArrayList<>();
            String productName = null, unit = null;
            for (Map<String, Object> d : e.getValue()) {
                demandQty = demandQty.add(R.bd0(d, "qty"));
                productName = R.str(d, "productName"); unit = R.str(d, "unit");
                sources.add(R.of("source", "REQUISITION", "storeCode", R.str(d, "storeCode"),
                        "storeName", R.str(d, "storeName"), "qty", R.bd0(d, "qty"),
                        "demandDate", R.str(d, "demandDate")));
                Map<String, Object> upd = new LinkedHashMap<>(d); upd.put("status", "PLANNED");
                mapper.updateDemand(upd);
            }
            if (safety.signum() > 0) sources.add(R.of("source", "SAFETY_STOCK", "qty", safety));
            if (forecast.signum() > 0) sources.add(R.of("source", "FORECAST", "qty", forecast));
            BigDecimal qty = MesDomain.suggestedQty(demandQty, safety, forecast);
            Map<String, Object> plan = buildPlan(e.getKey(), productName, qty, unit, date, null,
                    sources, safety, forecast);
            mapper.insertPlan(plan);
            out.add(view(mapper.planById(R.lng(plan, "id"))));
        }
        return out;
    }
    private Map<String, Object> buildPlan(String productCode, String productName, BigDecimal qty,
            String unit, String date, String lineCode, List<Map<String, Object>> sources,
            BigDecimal safety, BigDecimal forecast) {
        Map<String, Object> process = master.processForProduct(productCode);
        if (lineCode == null && process != null) lineCode = R.str(process, "lineCode");
        if (productName == null && process != null) productName = R.str(process, "productName");
        if (unit == null && process != null) unit = R.str(process, "unit");
        Map<String, Object> line = lineCode == null ? null : mapper.lineByCode(lineCode);
        BigDecimal capacity = line == null ? null : R.bd(line, "dailyCapacity");
        int shelf = process == null ? 7 : Math.max(1, R.int0(process, "shelfLifeDays"));
        String batchNo = "B" + date.replace("-", "") + "-" + productCode;
        return R.of("id", mapper.nextId(),
                "planNo", "PLN-" + date.replace("-", "") + "-" + System.currentTimeMillis() % 100000,
                "productCode", productCode, "productName", productName, "plannedQty", qty,
                "unit", unit == null ? "kg" : unit, "productionDate", date, "batchNo", batchNo,
                "expiryDate", LocalDate.parse(date).plusDays(shelf).toString(),
                "lineCode", lineCode, "status", "DRAFT",
                "loadRate", MesDomain.loadRate(qty, capacity),
                "overloaded", MesDomain.overloaded(qty, capacity) ? 1 : 0,
                "demandSourcesJson", JSON.toJSONString(sources),
                "safetyStockQty", safety, "forecastQty", forecast, "version", 0);
    }
    @Transactional
    public Map<String, Object> approve(long id) {
        Map<String, Object> p = mustPlan(id);
        if (!"DRAFT".equals(R.str(p, "status"))) throw new BizException("只有草稿计划可审批，当前：" + R.str(p, "status"));
        p.put("status", "APPROVED"); mapper.updatePlan(p);
        return view(mapper.planById(id));
    }
    /** 下达：拆批生成工单（每批一张，工序按工艺快照），计划转 RELEASED。 */
    @Transactional
    public Map<String, Object> release(long id) {
        Map<String, Object> p = mustPlan(id);
        if (!"APPROVED".equals(R.str(p, "status"))) throw new BizException("只有已审批计划可下达，当前：" + R.str(p, "status"));
        Map<String, Object> line = R.str(p, "lineCode") == null ? null : mapper.lineByCode(R.str(p, "lineCode"));
        BigDecimal maxBatch = line == null ? null : R.bd(line, "maxBatchQty");
        List<BigDecimal> batches = MesDomain.splitBatches(R.bd0(p, "plannedQty"), maxBatch);
        Map<String, Object> process = master.processForProduct(R.str(p, "productCode"));
        List<Map<String, Object>> steps = process == null ? Collections.emptyList()
                : MasterService.stepsOf(process);
        List<Map<String, Object>> workOrders = new ArrayList<>();
        int idx = 1;
        for (BigDecimal batchQty : batches) {
            String batchNo = R.str(p, "batchNo") + "-" + String.format("%02d", idx);
            long woId = mapper.nextId();
            BigDecimal stdCost = process == null ? BigDecimal.ZERO
                    : MesDomain.money(R.bd0(process, "standardCostPerUnit").multiply(batchQty));
            mapper.insertWorkOrder(R.of("id", woId,
                    "workOrderNo", "WO-" + R.str(p, "productionDate").replace("-", "") + "-" + woId % 100000,
                    "planId", id, "productCode", R.str(p, "productCode"),
                    "productName", R.str(p, "productName"), "plannedQty", batchQty,
                    "unit", R.str(p, "unit"), "productionDate", R.str(p, "productionDate"),
                    "batchNo", batchNo, "expiryDate", R.str(p, "expiryDate"),
                    "lineCode", R.str(p, "lineCode"), "status", MesDomain.PENDING_RELEASE,
                    "goodQty", 0, "defectQty", 0, "lossQty", 0, "standardCost", stdCost,
                    "actualCost", 0, "version", 0));
            for (Map<String, Object> s : steps) {
                mapper.insertOperation(R.of("id", mapper.nextId(), "workOrderId", woId,
                        "seq", s.get("seq"), "name", s.get("name"),
                        "standardMinutes", s.get("standardMinutes"), "ccpType", s.get("ccpType"),
                        "ccpMin", s.get("ccpMin"), "ccpMax", s.get("ccpMax"),
                        "sopText", s.get("sopText"), "sopImageUrl", s.get("sopImageUrl"),
                        "equipmentCode", s.get("equipmentCode"),
                        "workstationCode", s.get("workstationCode"), "status", "PENDING"));
            }
            workOrders.add(mapper.workOrderById(woId));
            idx++;
        }
        p.put("status", "RELEASED"); mapper.updatePlan(p);
        Map<String, Object> out = view(mapper.planById(id));
        out.put("workOrders", workOrders);
        return out;
    }
    Map<String, Object> mustPlan(long id) {
        Map<String, Object> p = mapper.planById(id);
        if (p == null) throw new BizException("计划不存在");
        return new LinkedHashMap<>(p);
    }
    static Map<String, Object> view(Map<String, Object> p) {
        Map<String, Object> out = new LinkedHashMap<>(p);
        out.put("overloaded", R.bool(p, "overloaded"));
        String json = R.str(p, "demandSourcesJson");
        out.put("demandSources", json == null ? Collections.emptyList() : JSON.parseArray(json));
        out.remove("demandSourcesJson");
        return out;
    }
    static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");
}
