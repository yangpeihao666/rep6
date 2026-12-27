package com.sky.mes.service;

import com.sky.mes.common.BizException;
import com.sky.mes.common.R;
import com.sky.mes.mapper.MesMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/**
 * 生产主数据 CRUD：产线/工位/设备/班次/工艺（含工序 steps）。
 * 注意边界：配方主数据归订货系统，MES 工艺只存执行参数（工序/CCP/SOP），
 * 半成品基础信息由 recipe-events 同步（见 IntegrationService）。
 */
@Service
public class MasterService {
    private final MesMapper mapper;
    public MasterService(MesMapper mapper) { this.mapper = mapper; }

    public List<Map<String, Object>> list(String resource) {
        switch (resource) {
            case "lines": return mapper.listLine();
            case "workstations": return mapper.listWorkstation();
            case "equipment": return mapper.listEquipment();
            case "shifts": return mapper.listShift();
            case "processes": {
                List<Map<String, Object>> out = new ArrayList<>();
                for (Map<String, Object> p : mapper.listProcess()) out.add(withSteps(p));
                return out;
            }
            default: throw new BizException("未知主数据资源：" + resource);
        }
    }
    @Transactional
    public Map<String, Object> create(String resource, Map<String, Object> body) {
        Map<String, Object> m = new LinkedHashMap<>(body);
        m.put("id", mapper.nextId());
        switch (resource) {
            case "lines": R.requireText(m, "code", "产线编码"); defaults(m); mapper.insertLine(m); return mapper.lineById(R.lng(m, "id"));
            case "workstations": R.requireText(m, "code", "工位编码"); defaults(m); mapper.insertWorkstation(m); return mapper.workstationById(R.lng(m, "id"));
            case "equipment": R.requireText(m, "code", "设备编码"); if (R.str(m,"status")==null) m.put("status","RUNNING"); mapper.insertEquipment(m); return mapper.equipmentById(R.lng(m, "id"));
            case "shifts": R.requireText(m, "code", "班次编码"); defaults(m); mapper.insertShift(m); return mapper.shiftById(R.lng(m, "id"));
            case "processes": {
                R.requireText(m, "productCode", "半成品编码");
                if (R.str(m, "code") == null) m.put("code", R.str(m, "productCode"));
                if (R.str(m, "status") == null) m.put("status", "ENABLED");
                if (m.get("versionNo") == null) m.put("versionNo", 1);
                mapper.insertProcess(m);
                saveSteps(R.lng(m, "id"), stepsOf(body));
                return withSteps(mapper.processById(R.lng(m, "id")));
            }
            default: throw new BizException("未知主数据资源：" + resource);
        }
    }
    @Transactional
    public Map<String, Object> update(String resource, Map<String, Object> body) {
        Long id = R.lng(body, "id");
        if (id == null) throw new BizException("更新必须带 id");
        switch (resource) {
            case "lines": { Map<String,Object> m = mergeOrThrow(mapper.lineById(id), body, "产线"); mapper.updateLine(m); return mapper.lineById(id); }
            case "workstations": { Map<String,Object> m = mergeOrThrow(mapper.workstationById(id), body, "工位"); mapper.updateWorkstation(m); return mapper.workstationById(id); }
            case "equipment": { Map<String,Object> m = mergeOrThrow(mapper.equipmentById(id), body, "设备"); mapper.updateEquipment(m); return mapper.equipmentById(id); }
            case "shifts": { Map<String,Object> m = mergeOrThrow(mapper.shiftById(id), body, "班次"); mapper.updateShift(m); return mapper.shiftById(id); }
            case "processes": {
                Map<String,Object> m = mergeOrThrow(mapper.processById(id), body, "工艺");
                mapper.updateProcess(m);
                if (body.containsKey("steps")) { mapper.deleteStepsByProcess(id); saveSteps(id, stepsOf(body)); }
                return withSteps(mapper.processById(id));
            }
            default: throw new BizException("未知主数据资源：" + resource);
        }
    }
    private void defaults(Map<String, Object> m) { if (m.get("status") == null) m.put("status", 1); }
    private Map<String, Object> mergeOrThrow(Map<String, Object> existing, Map<String, Object> body, String label) {
        if (existing == null) throw new BizException(label + "不存在");
        Map<String, Object> m = R.merge(existing, body);
        m.remove("steps");
        return m;
    }
    @SuppressWarnings("unchecked")
    static List<Map<String, Object>> stepsOf(Map<String, Object> body) {
        Object s = body == null ? null : body.get("steps");
        if (s instanceof List) return (List<Map<String, Object>>) s;
        return Collections.emptyList();
    }
    private void saveSteps(long processId, List<Map<String, Object>> steps) {
        int seq = 1;
        for (Map<String, Object> s : steps) {
            Map<String, Object> m = new LinkedHashMap<>(s);
            m.put("id", mapper.nextId());
            m.put("processId", processId);
            if (m.get("seq") == null) m.put("seq", seq);
            seq++;
            mapper.insertProcessStep(m);
        }
    }
    Map<String, Object> withSteps(Map<String, Object> process) {
        if (process == null) return null;
        Map<String, Object> out = new LinkedHashMap<>(process);
        out.put("steps", mapper.stepsByProcess(R.lng(process, "id")));
        return out;
    }
    /** 按半成品取当前启用工艺（含工序），计划拆批/工单生成用。 */
    public Map<String, Object> processForProduct(String productCode) {
        List<Map<String, Object>> list = mapper.processesByProduct(productCode);
        return list.isEmpty() ? null : withSteps(list.get(0));
    }
}
