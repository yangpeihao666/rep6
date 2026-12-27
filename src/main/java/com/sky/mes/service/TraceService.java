package com.sky.mes.service;

import com.sky.mes.common.BizException;
import com.sky.mes.common.R;
import com.sky.mes.domain.MesDomain;
import com.sky.mes.mapper.MesMapper;
import org.springframework.stereotype.Service;

import java.util.*;

/**
 * 批次追溯：逆向（半成品批次 -> 原料批次/供应商 + 配送门店）与正向召回
 * （问题原料批次 -> 受影响半成品批次 + 已配送门店范围）。谱系在完工时落库。
 */
@Service
public class TraceService {
    private final MesMapper mapper;
    public TraceService(MesMapper mapper) { this.mapper = mapper; }

    public Map<String, Object> traceBatch(String batchNo) {
        Map<String, Object> batch = mapper.batchByNo(batchNo);
        if (batch == null) throw new BizException("批次不存在：" + batchNo);
        return R.of("batch", batch,
                "ingredients", mapper.ingredientsByBatch(batchNo),
                "deliveries", mapper.deliveriesByBatch(batchNo));
    }
    public Map<String, Object> recall(String batchNo) {
        if (batchNo == null || batchNo.trim().isEmpty()) throw new BizException("batchNo 不能为空");
        // 全量谱系建索引后走领域召回逻辑（量大时改 SQL 反查，口径不变）
        Map<String, Set<String>> byBatch = new LinkedHashMap<>();
        Set<String> known = new LinkedHashSet<>();
        for (Map<String, Object> b : mapper.listBatch()) known.add(R.str(b, "batchNo"));
        for (Map<String, Object> ing : mapper.listBatchIngredient()) {
            byBatch.computeIfAbsent(R.str(ing, "batchNo"), k -> new LinkedHashSet<>())
                    .add(R.str(ing, "materialBatchNo"));
        }
        Set<String> affected = MesDomain.recallAffectedBatches(batchNo, byBatch, known);
        List<Map<String, Object>> batches = new ArrayList<>();
        List<Map<String, Object>> deliveries = new ArrayList<>();
        Map<String, Map<String, Object>> stores = new LinkedHashMap<>();
        for (String bn : affected) {
            Map<String, Object> b = mapper.batchByNo(bn);
            if (b != null) batches.add(b);
            for (Map<String, Object> d : mapper.deliveriesByBatch(bn)) {
                deliveries.add(d);
                stores.put(R.str(d, "storeCode"), R.of("storeCode", R.str(d, "storeCode"),
                        "storeName", R.str(d, "storeName")));
            }
        }
        return R.of("batchNo", batchNo, "affectedBatches", batches,
                "stores", new ArrayList<>(stores.values()), "deliveries", deliveries);
    }
}
