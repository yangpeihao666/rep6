package com.sky.mes.service;

import com.sky.mes.common.CurrentUser;
import com.sky.mes.common.R;
import com.sky.mes.domain.MesDomain;
import com.sky.mes.mapper.MesMapper;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.*;

/** 报表与看板/门户待办：成本对照、OEE、班组产量、dashboard、portal todos（按角色过滤）。 */
@Service
public class ReportService {
    private final MesMapper mapper;
    public ReportService(MesMapper mapper) { this.mapper = mapper; }

    public Map<String, Object> dashboard() {
        BigDecimal good = mapper.totalGood(), bad = mapper.totalDefectLoss();
        return R.of("pendingPlans", mapper.countPendingPlans(),
                "activeWorkOrders", mapper.countActiveWorkOrders(),
                "qualityPending", mapper.countQualityPending(),
                "ccpAlarms", mapper.countCcpAlarms(),
                "equipmentDue", mapper.countEquipmentDue(),
                "todayOutput", mapper.todayOutput(),
                "yieldRate", MesDomain.yieldRate(good, bad, BigDecimal.ZERO));
    }
    /** 门户待办：system=mes，按当前用户角色过滤（质检只看质检、操作工看 CCP/保养等）。 */
    public Map<String, Object> portalTodos() {
        CurrentUser u = CurrentUser.get();
        List<Map<String, Object>> items = new ArrayList<>();
        if (u.isAdmin() || u.hasRole("PRODUCTION_MANAGER") || u.hasRole("READONLY")) {
            add(items, "待下达计划", mapper.countPendingPlans(), "/plans");
        }
        if (u.isAdmin() || u.hasRole("QUALITY") || u.hasRole("PRODUCTION_MANAGER") || u.hasRole("READONLY")) {
            add(items, "质检待判", mapper.countQualityPending(), "/quality");
        }
        if (u.isAdmin() || u.hasRole("OPERATOR") || u.hasRole("PRODUCTION_MANAGER")
                || u.hasRole("QUALITY") || u.hasRole("READONLY")) {
            add(items, "CCP超限报警", mapper.countCcpAlarms(), "/work-orders");
        }
        if (u.isAdmin() || u.hasRole("OPERATOR") || u.hasRole("PRODUCTION_MANAGER") || u.hasRole("READONLY")) {
            add(items, "设备保养到期", mapper.countEquipmentDue(), "/master/equipment");
        }
        // 集成健康待办：异常队列与 Outbox 死信需人工关注（自动重试/重放入口在集成页）
        if (u.isAdmin() || u.hasRole("PRODUCTION_MANAGER") || u.hasRole("READONLY")) {
            add(items, "集成异常待处理",
                    mapper.countExceptionByStatus("OPEN")
                            + mapper.countExceptionByStatus("DEAD"), "/integration");
            add(items, "事件死信待重放", mapper.countOutboxByStatus("DEAD"), "/integration");
            add(items, "事件积压待发送", mapper.countOutboxByStatus("PENDING"), "/integration");
        }
        int total = 0;
        for (Map<String, Object> i : items) total += R.int0(i, "count");
        return R.of("system", "mes", "total", total, "items", items);
    }
    private void add(List<Map<String, Object>> items, String title, int count, String link) {
        items.add(R.of("title", title, "count", count, "link", link));
    }
    /** 工单成本报表：标准 vs 实际 + 差异率（完工工单为主，未完工实际为已发生投料估算口径同字段）。 */
    public List<Map<String, Object>> costReport() {
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> wo : mapper.listWorkOrder()) {
            BigDecimal std = R.bd0(wo, "standardCost"), act = R.bd0(wo, "actualCost");
            out.add(R.of("workOrderId", R.lng(wo, "id"), "workOrderNo", R.str(wo, "workOrderNo"),
                    "productCode", R.str(wo, "productCode"), "batchNo", R.str(wo, "batchNo"),
                    "status", R.str(wo, "status"), "plannedQty", R.bd0(wo, "plannedQty"),
                    "goodQty", R.bd0(wo, "goodQty"), "standardCost", std, "actualCost", act,
                    "materialCost", R.bd0(wo, "materialCost"), "laborCost", R.bd0(wo, "laborCost"),
                    "overheadCost", R.bd0(wo, "overheadCost"),
                    "variance", MesDomain.money(act.subtract(std)),
                    "varianceRate", MesDomain.costVarianceRate(std, act),
                    "yieldRate", MesDomain.yieldRate(R.bd0(wo, "goodQty"), R.bd0(wo, "defectQty"), R.bd0(wo, "lossQty"))));
        }
        return out;
    }
    /**
     * OEE 按产线：时间开动率=(计划工时-停机)/计划工时（设备 downtimeMinutes 合计/480 分钟班次），
     * 性能开动率=实际产量/计划量（封顶1），良品率同工单口径；OEE 三者乘积。
     */
    public List<Map<String, Object>> oeeReport() {
        Map<String, BigDecimal[]> byLine = new LinkedHashMap<>(); // planned,good,defect+loss
        for (Map<String, Object> wo : mapper.listWorkOrder()) {
            String line = R.str(wo, "lineCode") == null ? "-" : R.str(wo, "lineCode");
            BigDecimal[] a = byLine.computeIfAbsent(line, k -> new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO});
            a[0] = a[0].add(R.bd0(wo, "plannedQty"));
            a[1] = a[1].add(R.bd0(wo, "goodQty"));
            a[2] = a[2].add(R.bd0(wo, "defectQty")).add(R.bd0(wo, "lossQty"));
        }
        Map<String, BigDecimal> downtime = new HashMap<>();
        for (Map<String, Object> eq : mapper.listEquipment()) {
            String line = R.str(eq, "lineCode") == null ? "-" : R.str(eq, "lineCode");
            downtime.merge(line, R.bd0(eq, "downtimeMinutes"), BigDecimal::add);
        }
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map.Entry<String, BigDecimal[]> e : byLine.entrySet()) {
            BigDecimal planned = e.getValue()[0], good = e.getValue()[1];
            BigDecimal availability = BigDecimal.ONE.subtract(
                    downtime.getOrDefault(e.getKey(), BigDecimal.ZERO)
                            .divide(new BigDecimal("480"), 4, RoundingMode.HALF_UP));
            BigDecimal performance = planned.signum() <= 0 ? BigDecimal.ZERO
                    : good.divide(planned, 4, RoundingMode.HALF_UP);
            BigDecimal quality = MesDomain.yieldRate(good, e.getValue()[2], BigDecimal.ZERO);
            out.add(R.of("lineCode", e.getKey(), "date", LocalDate.now().toString(),
                    "availability", availability, "performance", performance, "qualityRate", quality,
                    "oee", MesDomain.oee(availability, performance, quality),
                    "plannedQty", planned, "goodQty", good));
        }
        return out;
    }
    /** 班组报表：按工序操作工聚合完成工序数/工时，及工单 teamName 产量。 */
    public List<Map<String, Object>> teamReport() {
        Map<String, Map<String, Object>> byOperator = new LinkedHashMap<>();
        for (Map<String, Object> op : mapper.listOperation()) {
            if (!"COMPLETED".equals(R.str(op, "status"))) continue;
            String name = R.str(op, "operatorName") == null ? "未登记" : R.str(op, "operatorName");
            Map<String, Object> row = byOperator.computeIfAbsent(name, k -> R.of(
                    "operatorName", name, "completedSteps", 0, "workMinutes", BigDecimal.ZERO));
            row.put("completedSteps", R.int0(row, "completedSteps") + 1);
            row.put("workMinutes", R.bd0(row, "workMinutes").add(R.bd0(op, "actualMinutes")));
        }
        Map<String, BigDecimal> teamOutput = new LinkedHashMap<>();
        for (Map<String, Object> wo : mapper.listWorkOrder()) {
            String team = R.str(wo, "teamName");
            if (team != null) teamOutput.merge(team, R.bd0(wo, "goodQty"), BigDecimal::add);
        }
        List<Map<String, Object>> out = new ArrayList<>(byOperator.values());
        for (Map<String, Object> row : out) {
            row.put("workHours", R.bd0(row, "workMinutes").divide(new BigDecimal("60"), 2, RoundingMode.HALF_UP));
        }
        if (out.isEmpty() && !teamOutput.isEmpty()) {
            for (Map.Entry<String, BigDecimal> e : teamOutput.entrySet()) {
                out.add(R.of("teamName", e.getKey(), "goodQty", e.getValue()));
            }
        }
        return out;
    }
}
