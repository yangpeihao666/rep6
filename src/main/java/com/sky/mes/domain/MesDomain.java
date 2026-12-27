package com.sky.mes.domain;

import com.sky.mes.common.BizException;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

/**
 * MES 核心纯逻辑（无 DB 依赖，可离线单测）：拆批/产能负荷/状态机/CCP/成本/良品率/谱系召回/事件幂等。
 * 服务层只做取数与落库，判定口径全在此，改规则先改这里并补测试。
 */
public final class MesDomain {
    private MesDomain() {}

    // ===== 计划建议量：已汇总需求 + 安全库存 + 预测（契约 generate 口径） =====
    public static BigDecimal suggestedQty(BigDecimal demandQty, BigDecimal safetyStockQty, BigDecimal forecastQty) {
        BigDecimal q = nz(demandQty).add(nz(safetyStockQty)).add(nz(forecastQty));
        if (q.signum() < 0) throw new BizException("建议生产量不能为负");
        return q;
    }
    /** 产能负荷率 = 计划量 / 产线日产能；>1 即超载（overloaded）。 */
    public static BigDecimal loadRate(BigDecimal plannedQty, BigDecimal dailyCapacity) {
        if (dailyCapacity == null || dailyCapacity.signum() <= 0) return BigDecimal.ZERO;
        return nz(plannedQty).divide(dailyCapacity, 4, RoundingMode.HALF_UP);
    }
    public static boolean overloaded(BigDecimal plannedQty, BigDecimal dailyCapacity) {
        return loadRate(plannedQty, dailyCapacity).compareTo(BigDecimal.ONE) > 0;
    }
    /**
     * 拆批：按单批上限切分计划量（末批为余数），如 250/上限100 -> [100,100,50]。
     * 上限<=0 视为不拆（一批全量）。每批生成一张工单、一个半成品批次号。
     */
    public static List<BigDecimal> splitBatches(BigDecimal plannedQty, BigDecimal maxBatchQty) {
        if (plannedQty == null || plannedQty.signum() <= 0) throw new BizException("计划量必须大于0");
        List<BigDecimal> out = new ArrayList<>();
        if (maxBatchQty == null || maxBatchQty.signum() <= 0
                || plannedQty.compareTo(maxBatchQty) <= 0) {
            out.add(plannedQty); return out;
        }
        BigDecimal remain = plannedQty;
        while (remain.compareTo(maxBatchQty) > 0) {
            out.add(maxBatchQty); remain = remain.subtract(maxBatchQty);
        }
        if (remain.signum() > 0) out.add(remain);
        return out;
    }

    // ===== 工单状态机 =====
    public static final String PENDING_RELEASE = "PENDING_RELEASE";
    public static final String RELEASED = "RELEASED";
    public static final String FEEDING = "FEEDING";
    public static final String PROCESSING = "PROCESSING";
    public static final String QUALITY_CHECK = "QUALITY_CHECK";
    public static final String COMPLETED = "COMPLETED";
    public static final String CLOSED = "CLOSED";
    public static final String PAUSED = "PAUSED";
    public static final String CANCELLED = "CANCELLED";

    private static final Map<String, Set<String>> TRANSITIONS = new HashMap<>();
    static {
        TRANSITIONS.put(PENDING_RELEASE, set(RELEASED, CANCELLED));
        TRANSITIONS.put(RELEASED, set(FEEDING, PAUSED, CANCELLED));
        TRANSITIONS.put(FEEDING, set(PROCESSING, PAUSED, CANCELLED));
        // 质检不合格返工：QUALITY_CHECK -> PROCESSING（judge FAIL+REWORK）
        TRANSITIONS.put(PROCESSING, set(QUALITY_CHECK, PAUSED, CANCELLED));
        TRANSITIONS.put(QUALITY_CHECK, set(COMPLETED, PROCESSING, PAUSED, CANCELLED));
        TRANSITIONS.put(COMPLETED, set(CLOSED));
        TRANSITIONS.put(PAUSED, set(RELEASED, FEEDING, PROCESSING, QUALITY_CHECK, CANCELLED));
        TRANSITIONS.put(CLOSED, set());
        TRANSITIONS.put(CANCELLED, set());
    }
    private static Set<String> set(String... s) { return new HashSet<>(Arrays.asList(s)); }
    public static boolean canTransition(String from, String to) {
        Set<String> s = TRANSITIONS.get(from);
        return s != null && s.contains(to);
    }
    public static void requireTransition(String from, String to) {
        if (!canTransition(from, to)) {
            throw new BizException("工单状态不允许从 " + from + " 流转到 " + to);
        }
    }
    public static boolean isTerminal(String status) {
        return CLOSED.equals(status) || CANCELLED.equals(status);
    }

    // ===== CCP 关键控制点 =====
    /** ccpType 为空表示非 CCP 工序不校验；有类型则值必填且须在 [min,max]（边界含）。 */
    public static boolean ccpInRange(String ccpType, BigDecimal min, BigDecimal max, BigDecimal value) {
        if (ccpType == null || ccpType.trim().isEmpty()) return true;
        if (value == null) return false;
        if (min != null && value.compareTo(min) < 0) return false;
        if (max != null && value.compareTo(max) > 0) return false;
        return true;
    }

    // ===== 投料差异 / 良品率 / 成本 =====
    /** 投料差异率 = (实际-标准)/标准；标准为0时实际>0记 1（全额超耗），皆0记0。 */
    public static BigDecimal varianceRate(BigDecimal standardQty, BigDecimal actualQty) {
        BigDecimal std = nz(standardQty), act = nz(actualQty);
        if (std.signum() == 0) return act.signum() == 0 ? BigDecimal.ZERO : BigDecimal.ONE;
        return act.subtract(std).divide(std, 4, RoundingMode.HALF_UP);
    }
    /** 良品率 = 良品/(良品+不良+损耗)；分母0记0。 */
    public static BigDecimal yieldRate(BigDecimal good, BigDecimal defect, BigDecimal loss) {
        BigDecimal total = nz(good).add(nz(defect)).add(nz(loss));
        if (total.signum() <= 0) return BigDecimal.ZERO;
        return nz(good).divide(total, 4, RoundingMode.HALF_UP);
    }
    /**
     * 工单实际成本 = Σ投料实际×unitCost + 人工工时×费率 + 制造费用分摊（overheadPerUnit×良品量）。
     * 返回 [materialCost, laborCost, overheadCost, actualCost]，均保留2位。
     */
    public static BigDecimal[] actualCost(List<BigDecimal[]> feedingsActualAndUnitCost,
                                          BigDecimal laborHours, BigDecimal laborRatePerHour,
                                          BigDecimal overheadPerUnit, BigDecimal goodQty) {
        BigDecimal material = BigDecimal.ZERO;
        if (feedingsActualAndUnitCost != null) {
            for (BigDecimal[] f : feedingsActualAndUnitCost) {
                material = material.add(nz(f[0]).multiply(nz(f[1])));
            }
        }
        BigDecimal labor = nz(laborHours).multiply(nz(laborRatePerHour));
        BigDecimal overhead = nz(overheadPerUnit).multiply(nz(goodQty));
        return new BigDecimal[]{money(material), money(labor), money(overhead),
                money(material.add(labor).add(overhead))};
    }
    /** 成本差异率 = (实际-标准)/标准。 */
    public static BigDecimal costVarianceRate(BigDecimal standardCost, BigDecimal actualCost) {
        if (standardCost == null || standardCost.signum() == 0) return BigDecimal.ZERO;
        return nz(actualCost).subtract(standardCost).divide(standardCost, 4, RoundingMode.HALF_UP);
    }
    /** OEE = 时间开动率 × 性能开动率 × 良品率（各因子钳制 0..1）。 */
    public static BigDecimal oee(BigDecimal availability, BigDecimal performance, BigDecimal quality) {
        return clamp01(availability).multiply(clamp01(performance)).multiply(clamp01(quality))
                .setScale(4, RoundingMode.HALF_UP);
    }
    private static BigDecimal clamp01(BigDecimal v) {
        if (v == null || v.signum() < 0) return BigDecimal.ZERO;
        return v.compareTo(BigDecimal.ONE) > 0 ? BigDecimal.ONE : v;
    }

    // ===== 批次谱系 / 正向召回 =====
    /**
     * 正向召回：给定问题原料批次（或半成品批次本身），找受影响半成品批次。
     * ingredients: 半成品批次 -> 原料批次集合。命中原料批次的半成品 + 入参本身（若是半成品）即范围。
     */
    public static Set<String> recallAffectedBatches(String batchNo,
            Map<String, Set<String>> ingredientsByBatch, Set<String> knownSemiBatches) {
        Set<String> out = new LinkedHashSet<>();
        if (batchNo == null) return out;
        if (knownSemiBatches != null && knownSemiBatches.contains(batchNo)) out.add(batchNo);
        if (ingredientsByBatch != null) {
            for (Map.Entry<String, Set<String>> e : ingredientsByBatch.entrySet()) {
                if (e.getValue() != null && e.getValue().contains(batchNo)) out.add(e.getKey());
            }
        }
        return out;
    }

    // ===== 事件幂等 =====
    /** eventId 已处理过则跳过（入站去重）；eventId 为空不去重（由调用方生成）。 */
    public static boolean isDuplicate(String eventId, Set<String> processedEventIds) {
        return eventId != null && !eventId.trim().isEmpty()
                && processedEventIds != null && processedEventIds.contains(eventId);
    }

    public static BigDecimal nz(BigDecimal v) { return v == null ? BigDecimal.ZERO : v; }
    public static BigDecimal money(BigDecimal v) {
        return nz(v).setScale(2, RoundingMode.HALF_UP);
    }
}
