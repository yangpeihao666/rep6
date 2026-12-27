package com.sky.mes.service;

import com.alibaba.fastjson.JSON;
import com.sky.mes.common.BizException;
import com.sky.mes.common.CurrentUser;
import com.sky.mes.common.R;
import com.sky.mes.domain.MesDomain;
import com.sky.mes.mapper.MesMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * 质检判定与留样。FAIL 必须给处置：REWORK 工单回 PROCESSING 返工，
 * SCRAP 工单取消；两种都发 QUALITY_FAILED 事件（ERP/财务知悉损耗）。
 */
@Service
public class QualityService {
    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private final MesMapper mapper;
    private final OutboxService outbox;
    private final WorkOrderService workOrders;
    public QualityService(MesMapper mapper, OutboxService outbox, WorkOrderService workOrders) {
        this.mapper = mapper; this.outbox = outbox; this.workOrders = workOrders;
    }
    public List<Map<String, Object>> list() {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> q : mapper.listQuality()) out.add(view(q));
        return out;
    }
    @Transactional
    public Map<String, Object> judge(long id, Map<String, Object> body) {
        Map<String, Object> q = mapper.qualityById(id);
        if (q == null) throw new BizException("质检单不存在");
        if (!"PENDING".equals(R.str(q, "status"))) throw new BizException("质检单已判定，不能重复判定");
        String result = R.requireText(body, "result", "判定结果");
        if (!"PASS".equals(result) && !"FAIL".equals(result)) throw new BizException("result 须为 PASS/FAIL");
        String disposition = R.str(body, "disposition");
        if ("FAIL".equals(result) && !"REWORK".equals(disposition) && !"SCRAP".equals(disposition)) {
            throw new BizException("FAIL 必须指定处置 disposition：REWORK/SCRAP");
        }
        Map<String, Object> upd = new LinkedHashMap<>(q);
        upd.put("status", result); upd.put("result", result);
        upd.put("disposition", "FAIL".equals(result) ? disposition : null);
        upd.put("itemsJson", body.get("items") == null ? null : JSON.toJSONString(body.get("items")));
        upd.put("remark", R.str(body, "remark"));
        upd.put("inspectorName", CurrentUser.get().getDisplayName());
        upd.put("judgedAt", LocalDateTime.now().format(TS));
        mapper.updateQuality(upd);
        if ("FAIL".equals(result)) {
            long woId = R.lng(q, "workOrderId");
            Map<String, Object> wo = workOrders.must(woId);
            String to = "REWORK".equals(disposition) ? MesDomain.PROCESSING : MesDomain.CANCELLED;
            MesDomain.requireTransition(R.str(wo, "status"), to);
            workOrders.cas(wo, to, null);
            // 质检在完工前判定：ERP 尚无该批次时按契约只登记/冻结待入库批次，
            // quantity 取计划量供 ERP 整批处置与财务损耗估算
            outbox.publish("QUALITY_FAILED", String.valueOf(woId), R.of(
                    "workOrderId", woId, "workOrderNo", R.str(wo, "workOrderNo"),
                    "batchNo", R.str(q, "batchNo"),
                    "productCode", R.str(wo, "productCode"), "productName", R.str(wo, "productName"),
                    "quantity", R.bd0(wo, "plannedQty").toPlainString(), "unit", R.str(wo, "unit"),
                    "warehouseCode", "WH-CENTRAL",
                    "disposition", disposition, "remark", R.str(body, "remark"),
                    "inspector", CurrentUser.get().getUsername()));
        }
        return view(mapper.qualityById(id));
    }
    public List<Map<String, Object>> samples() { return mapper.listSample(); }
    @Transactional
    public Map<String, Object> createSample(Map<String, Object> body) {
        R.requireText(body, "batchNo", "批次号");
        Map<String, Object> m = new LinkedHashMap<>(body);
        m.put("id", mapper.nextId());
        if (R.str(m, "status") == null) m.put("status", "STORED");
        mapper.insertSample(m);
        return mapper.sampleById(R.lng(m, "id"));
    }
    static Map<String, Object> view(Map<String, Object> q) {
        Map<String, Object> out = new LinkedHashMap<>(q);
        String json = R.str(q, "itemsJson");
        out.put("items", json == null ? Collections.emptyList() : JSON.parseArray(json));
        out.remove("itemsJson");
        return out;
    }
}
