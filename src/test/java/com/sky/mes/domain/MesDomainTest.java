package com.sky.mes.domain;

import com.sky.mes.common.BizException;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;

/** 领域纯逻辑：拆批/产能/状态机/投料差异/良品率/成本/CCP/谱系/幂等/OEE。 */
class MesDomainTest {
    private BigDecimal bd(String s) { return new BigDecimal(s); }

    @Test void splitBatchesByMaxBatchQty() {
        assertEquals(Arrays.asList(bd("100"), bd("100"), bd("50")),
                MesDomain.splitBatches(bd("250"), bd("100")));
        assertEquals(Collections.singletonList(bd("80")), MesDomain.splitBatches(bd("80"), bd("100")));
        assertEquals(Collections.singletonList(bd("80")), MesDomain.splitBatches(bd("80"), null));
        assertThrows(BizException.class, () -> MesDomain.splitBatches(BigDecimal.ZERO, bd("100")));
    }
    @Test void suggestedQtyAndLoadRate() {
        assertEquals(bd("350"), MesDomain.suggestedQty(bd("200"), bd("50"), bd("100")));
        assertEquals(0, bd("0.5000").compareTo(MesDomain.loadRate(bd("250"), bd("500"))));
        assertTrue(MesDomain.overloaded(bd("600"), bd("500")));
        assertFalse(MesDomain.overloaded(bd("500"), bd("500")));
    }
    @Test void stateMachineAllowsMainFlowAndBranches() {
        assertTrue(MesDomain.canTransition("PENDING_RELEASE", "RELEASED"));
        assertTrue(MesDomain.canTransition("RELEASED", "FEEDING"));
        assertTrue(MesDomain.canTransition("FEEDING", "PROCESSING"));
        assertTrue(MesDomain.canTransition("PROCESSING", "QUALITY_CHECK"));
        assertTrue(MesDomain.canTransition("QUALITY_CHECK", "COMPLETED"));
        assertTrue(MesDomain.canTransition("QUALITY_CHECK", "PROCESSING")); // 返工
        assertTrue(MesDomain.canTransition("COMPLETED", "CLOSED"));
        assertTrue(MesDomain.canTransition("PROCESSING", "PAUSED"));
        assertTrue(MesDomain.canTransition("PAUSED", "PROCESSING"));
        assertFalse(MesDomain.canTransition("PENDING_RELEASE", "COMPLETED"));
        assertFalse(MesDomain.canTransition("CLOSED", "RELEASED"));
        assertFalse(MesDomain.canTransition("COMPLETED", "CANCELLED"));
        assertThrows(BizException.class, () -> MesDomain.requireTransition("RELEASED", "COMPLETED"));
    }
    @Test void ccpRangeCheck() {
        assertTrue(MesDomain.ccpInRange("TEMPERATURE", bd("85"), bd("100"), bd("90")));
        assertTrue(MesDomain.ccpInRange("TEMPERATURE", bd("85"), bd("100"), bd("85"))); // 边界含
        assertFalse(MesDomain.ccpInRange("TEMPERATURE", bd("85"), bd("100"), bd("80")));
        assertFalse(MesDomain.ccpInRange("TEMPERATURE", bd("85"), bd("100"), null));
        assertTrue(MesDomain.ccpInRange(null, null, null, null)); // 非CCP不校验
    }
    @Test void varianceAndYield() {
        assertEquals(0, bd("0.1000").compareTo(MesDomain.varianceRate(bd("100"), bd("110"))));
        assertEquals(0, bd("-0.0500").compareTo(MesDomain.varianceRate(bd("100"), bd("95"))));
        assertEquals(0, bd("0.9500").compareTo(MesDomain.yieldRate(bd("95"), bd("3"), bd("2"))));
        assertEquals(BigDecimal.ZERO, MesDomain.yieldRate(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO));
    }
    @Test void actualCostComposition() {
        List<BigDecimal[]> feedings = Arrays.asList(
                new BigDecimal[]{bd("100"), bd("2")}, new BigDecimal[]{bd("50"), bd("4")});
        BigDecimal[] c = MesDomain.actualCost(feedings, bd("10"), bd("35"), bd("0.5"), bd("200"));
        assertEquals(bd("400.00"), c[0]);  // 材料 200+200
        assertEquals(bd("350.00"), c[1]);  // 人工 10h*35
        assertEquals(bd("100.00"), c[2]);  // 制造费用 0.5*200
        assertEquals(bd("850.00"), c[3]);
        assertEquals(0, bd("0.0625").compareTo(MesDomain.costVarianceRate(bd("800"), bd("850"))));
    }
    @Test void recallByMaterialBatchAndSemiBatch() {
        Map<String, Set<String>> ingredients = new HashMap<>();
        ingredients.put("B1", new HashSet<>(Arrays.asList("SOY-001", "OIL-001")));
        ingredients.put("B2", new HashSet<>(Collections.singletonList("SOY-002")));
        Set<String> known = new HashSet<>(Arrays.asList("B1", "B2"));
        assertEquals(Collections.singleton("B1"),
                MesDomain.recallAffectedBatches("SOY-001", ingredients, known));
        assertEquals(Collections.singleton("B2"),
                MesDomain.recallAffectedBatches("B2", ingredients, known));
        assertTrue(MesDomain.recallAffectedBatches("UNKNOWN", ingredients, known).isEmpty());
    }
    @Test void eventIdempotencyAndOee() {
        Set<String> processed = new HashSet<>(Collections.singletonList("evt-1"));
        assertTrue(MesDomain.isDuplicate("evt-1", processed));
        assertFalse(MesDomain.isDuplicate("evt-2", processed));
        assertFalse(MesDomain.isDuplicate(null, processed));
        assertEquals(0, bd("0.6840").compareTo(MesDomain.oee(bd("0.9"), bd("0.8"), bd("0.95"))));
    }
}
