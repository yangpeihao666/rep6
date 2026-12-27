package com.sky.mes.mapper;

import org.apache.ibatis.annotations.*;

import java.util.List;
import java.util.Map;

/**
 * MES 注解式 Mapper（单接口聚合各表 CRUD + 专用查询）。
 * 行以 Map<String,Object> 返回，列别名即 API camelCase 字段名，服务层经 R 工具取数；
 * 日期列 TO_CHAR 成 yyyy-MM-dd 字符串与前端契约直对。id 统一取 seq_mes_id。
 * 为什么不用 XML：表多字段多，注解与表规格同处一地更易核对；复杂报表在服务层聚合。
 */
public interface MesMapper {

    @Select("SELECT seq_mes_id.NEXTVAL FROM DUAL")
    long nextId();


    @Select("SELECT id AS \"id\", username AS \"username\", password_hash AS \"passwordHash\", display_name AS \"displayName\", roles AS \"roles\", status AS \"status\" FROM mes_user ORDER BY id")
    List<Map<String, Object>> listUser();
    @Select("SELECT id AS \"id\", username AS \"username\", password_hash AS \"passwordHash\", display_name AS \"displayName\", roles AS \"roles\", status AS \"status\" FROM mes_user WHERE id=#{id}")
    Map<String, Object> userById(@Param("id") long id);
    @Insert("INSERT INTO mes_user (id, username, password_hash, display_name, roles, status) VALUES (#{m.id}, #{m.username}, #{m.passwordHash}, #{m.displayName}, #{m.roles}, #{m.status})")
    int insertUser(@Param("m") Map<String, Object> m);
    @Update("UPDATE mes_user SET username=#{m.username}, password_hash=#{m.passwordHash}, display_name=#{m.displayName}, roles=#{m.roles}, status=#{m.status} WHERE id=#{m.id}")
    int updateUser(@Param("m") Map<String, Object> m);

    @Select("SELECT id AS \"id\", code AS \"code\", name AS \"name\", workshop AS \"workshop\", daily_capacity AS \"dailyCapacity\", max_batch_qty AS \"maxBatchQty\", status AS \"status\" FROM mes_line ORDER BY id")
    List<Map<String, Object>> listLine();
    @Select("SELECT id AS \"id\", code AS \"code\", name AS \"name\", workshop AS \"workshop\", daily_capacity AS \"dailyCapacity\", max_batch_qty AS \"maxBatchQty\", status AS \"status\" FROM mes_line WHERE id=#{id}")
    Map<String, Object> lineById(@Param("id") long id);
    @Insert("INSERT INTO mes_line (id, code, name, workshop, daily_capacity, max_batch_qty, status) VALUES (#{m.id}, #{m.code}, #{m.name}, #{m.workshop}, #{m.dailyCapacity}, #{m.maxBatchQty}, #{m.status})")
    int insertLine(@Param("m") Map<String, Object> m);
    @Update("UPDATE mes_line SET code=#{m.code}, name=#{m.name}, workshop=#{m.workshop}, daily_capacity=#{m.dailyCapacity}, max_batch_qty=#{m.maxBatchQty}, status=#{m.status} WHERE id=#{m.id}")
    int updateLine(@Param("m") Map<String, Object> m);

    @Select("SELECT id AS \"id\", code AS \"code\", name AS \"name\", line_code AS \"lineCode\", equipment_code AS \"equipmentCode\", status AS \"status\" FROM mes_workstation ORDER BY id")
    List<Map<String, Object>> listWorkstation();
    @Select("SELECT id AS \"id\", code AS \"code\", name AS \"name\", line_code AS \"lineCode\", equipment_code AS \"equipmentCode\", status AS \"status\" FROM mes_workstation WHERE id=#{id}")
    Map<String, Object> workstationById(@Param("id") long id);
    @Insert("INSERT INTO mes_workstation (id, code, name, line_code, equipment_code, status) VALUES (#{m.id}, #{m.code}, #{m.name}, #{m.lineCode}, #{m.equipmentCode}, #{m.status})")
    int insertWorkstation(@Param("m") Map<String, Object> m);
    @Update("UPDATE mes_workstation SET code=#{m.code}, name=#{m.name}, line_code=#{m.lineCode}, equipment_code=#{m.equipmentCode}, status=#{m.status} WHERE id=#{m.id}")
    int updateWorkstation(@Param("m") Map<String, Object> m);

    @Select("SELECT id AS \"id\", code AS \"code\", name AS \"name\", line_code AS \"lineCode\", workstation_code AS \"workstationCode\", status AS \"status\", TO_CHAR(next_maintenance_date,'YYYY-MM-DD') AS \"nextMaintenanceDate\", maintenance_cycle_days AS \"maintenanceCycleDays\", downtime_minutes AS \"downtimeMinutes\" FROM mes_equipment ORDER BY id")
    List<Map<String, Object>> listEquipment();
    @Select("SELECT id AS \"id\", code AS \"code\", name AS \"name\", line_code AS \"lineCode\", workstation_code AS \"workstationCode\", status AS \"status\", TO_CHAR(next_maintenance_date,'YYYY-MM-DD') AS \"nextMaintenanceDate\", maintenance_cycle_days AS \"maintenanceCycleDays\", downtime_minutes AS \"downtimeMinutes\" FROM mes_equipment WHERE id=#{id}")
    Map<String, Object> equipmentById(@Param("id") long id);
    @Insert("INSERT INTO mes_equipment (id, code, name, line_code, workstation_code, status, next_maintenance_date, maintenance_cycle_days, downtime_minutes) VALUES (#{m.id}, #{m.code}, #{m.name}, #{m.lineCode}, #{m.workstationCode}, #{m.status}, TO_DATE(#{m.nextMaintenanceDate},'YYYY-MM-DD'), #{m.maintenanceCycleDays}, #{m.downtimeMinutes})")
    int insertEquipment(@Param("m") Map<String, Object> m);
    @Update("UPDATE mes_equipment SET code=#{m.code}, name=#{m.name}, line_code=#{m.lineCode}, workstation_code=#{m.workstationCode}, status=#{m.status}, next_maintenance_date=TO_DATE(#{m.nextMaintenanceDate},'YYYY-MM-DD'), maintenance_cycle_days=#{m.maintenanceCycleDays}, downtime_minutes=#{m.downtimeMinutes} WHERE id=#{m.id}")
    int updateEquipment(@Param("m") Map<String, Object> m);

    @Select("SELECT id AS \"id\", code AS \"code\", name AS \"name\", start_time AS \"startTime\", end_time AS \"endTime\", team_name AS \"teamName\", leader_name AS \"leaderName\", status AS \"status\" FROM mes_shift ORDER BY id")
    List<Map<String, Object>> listShift();
    @Select("SELECT id AS \"id\", code AS \"code\", name AS \"name\", start_time AS \"startTime\", end_time AS \"endTime\", team_name AS \"teamName\", leader_name AS \"leaderName\", status AS \"status\" FROM mes_shift WHERE id=#{id}")
    Map<String, Object> shiftById(@Param("id") long id);
    @Insert("INSERT INTO mes_shift (id, code, name, start_time, end_time, team_name, leader_name, status) VALUES (#{m.id}, #{m.code}, #{m.name}, #{m.startTime}, #{m.endTime}, #{m.teamName}, #{m.leaderName}, #{m.status})")
    int insertShift(@Param("m") Map<String, Object> m);
    @Update("UPDATE mes_shift SET code=#{m.code}, name=#{m.name}, start_time=#{m.startTime}, end_time=#{m.endTime}, team_name=#{m.teamName}, leader_name=#{m.leaderName}, status=#{m.status} WHERE id=#{m.id}")
    int updateShift(@Param("m") Map<String, Object> m);

    @Select("SELECT id AS \"id\", code AS \"code\", name AS \"name\", product_code AS \"productCode\", product_name AS \"productName\", line_code AS \"lineCode\", unit AS \"unit\", shelf_life_days AS \"shelfLifeDays\", standard_cost_per_unit AS \"standardCostPerUnit\", status AS \"status\", version_no AS \"versionNo\" FROM mes_process ORDER BY id")
    List<Map<String, Object>> listProcess();
    @Select("SELECT id AS \"id\", code AS \"code\", name AS \"name\", product_code AS \"productCode\", product_name AS \"productName\", line_code AS \"lineCode\", unit AS \"unit\", shelf_life_days AS \"shelfLifeDays\", standard_cost_per_unit AS \"standardCostPerUnit\", status AS \"status\", version_no AS \"versionNo\" FROM mes_process WHERE id=#{id}")
    Map<String, Object> processById(@Param("id") long id);
    @Insert("INSERT INTO mes_process (id, code, name, product_code, product_name, line_code, unit, shelf_life_days, standard_cost_per_unit, status, version_no) VALUES (#{m.id}, #{m.code}, #{m.name}, #{m.productCode}, #{m.productName}, #{m.lineCode}, #{m.unit}, #{m.shelfLifeDays}, #{m.standardCostPerUnit}, #{m.status}, #{m.versionNo})")
    int insertProcess(@Param("m") Map<String, Object> m);
    @Update("UPDATE mes_process SET code=#{m.code}, name=#{m.name}, product_code=#{m.productCode}, product_name=#{m.productName}, line_code=#{m.lineCode}, unit=#{m.unit}, shelf_life_days=#{m.shelfLifeDays}, standard_cost_per_unit=#{m.standardCostPerUnit}, status=#{m.status}, version_no=#{m.versionNo} WHERE id=#{m.id}")
    int updateProcess(@Param("m") Map<String, Object> m);

    @Select("SELECT id AS \"id\", process_id AS \"processId\", seq_no AS \"seq\", name AS \"name\", standard_minutes AS \"standardMinutes\", ccp_type AS \"ccpType\", ccp_min AS \"ccpMin\", ccp_max AS \"ccpMax\", sop_text AS \"sopText\", sop_image_url AS \"sopImageUrl\", equipment_code AS \"equipmentCode\", workstation_code AS \"workstationCode\" FROM mes_process_step ORDER BY id")
    List<Map<String, Object>> listProcessStep();
    @Select("SELECT id AS \"id\", process_id AS \"processId\", seq_no AS \"seq\", name AS \"name\", standard_minutes AS \"standardMinutes\", ccp_type AS \"ccpType\", ccp_min AS \"ccpMin\", ccp_max AS \"ccpMax\", sop_text AS \"sopText\", sop_image_url AS \"sopImageUrl\", equipment_code AS \"equipmentCode\", workstation_code AS \"workstationCode\" FROM mes_process_step WHERE id=#{id}")
    Map<String, Object> processStepById(@Param("id") long id);
    @Insert("INSERT INTO mes_process_step (id, process_id, seq_no, name, standard_minutes, ccp_type, ccp_min, ccp_max, sop_text, sop_image_url, equipment_code, workstation_code) VALUES (#{m.id}, #{m.processId}, #{m.seq}, #{m.name}, #{m.standardMinutes}, #{m.ccpType}, #{m.ccpMin}, #{m.ccpMax}, #{m.sopText}, #{m.sopImageUrl}, #{m.equipmentCode}, #{m.workstationCode})")
    int insertProcessStep(@Param("m") Map<String, Object> m);
    @Update("UPDATE mes_process_step SET process_id=#{m.processId}, seq_no=#{m.seq}, name=#{m.name}, standard_minutes=#{m.standardMinutes}, ccp_type=#{m.ccpType}, ccp_min=#{m.ccpMin}, ccp_max=#{m.ccpMax}, sop_text=#{m.sopText}, sop_image_url=#{m.sopImageUrl}, equipment_code=#{m.equipmentCode}, workstation_code=#{m.workstationCode} WHERE id=#{m.id}")
    int updateProcessStep(@Param("m") Map<String, Object> m);

    @Select("SELECT id AS \"id\", product_code AS \"productCode\", product_name AS \"productName\", item_code AS \"itemCode\", unit AS \"unit\", status AS \"status\", recipe_version AS \"recipeVersion\" FROM mes_semi_product ORDER BY id")
    List<Map<String, Object>> listSemiProduct();
    @Select("SELECT id AS \"id\", product_code AS \"productCode\", product_name AS \"productName\", item_code AS \"itemCode\", unit AS \"unit\", status AS \"status\", recipe_version AS \"recipeVersion\" FROM mes_semi_product WHERE id=#{id}")
    Map<String, Object> semiProductById(@Param("id") long id);
    @Insert("INSERT INTO mes_semi_product (id, product_code, product_name, item_code, unit, status, recipe_version) VALUES (#{m.id}, #{m.productCode}, #{m.productName}, #{m.itemCode}, #{m.unit}, #{m.status}, #{m.recipeVersion})")
    int insertSemiProduct(@Param("m") Map<String, Object> m);
    @Update("UPDATE mes_semi_product SET product_code=#{m.productCode}, product_name=#{m.productName}, item_code=#{m.itemCode}, unit=#{m.unit}, status=#{m.status}, recipe_version=#{m.recipeVersion} WHERE id=#{m.id}")
    int updateSemiProduct(@Param("m") Map<String, Object> m);

    @Select("SELECT id AS \"id\", product_code AS \"productCode\", product_name AS \"productName\", qty AS \"qty\", unit AS \"unit\", store_code AS \"storeCode\", store_name AS \"storeName\", TO_CHAR(demand_date,'YYYY-MM-DD') AS \"demandDate\", requisition_number AS \"requisitionNumber\", source_event_id AS \"sourceEventId\", status AS \"status\" FROM mes_demand ORDER BY id")
    List<Map<String, Object>> listDemand();
    @Select("SELECT id AS \"id\", product_code AS \"productCode\", product_name AS \"productName\", qty AS \"qty\", unit AS \"unit\", store_code AS \"storeCode\", store_name AS \"storeName\", TO_CHAR(demand_date,'YYYY-MM-DD') AS \"demandDate\", requisition_number AS \"requisitionNumber\", source_event_id AS \"sourceEventId\", status AS \"status\" FROM mes_demand WHERE id=#{id}")
    Map<String, Object> demandById(@Param("id") long id);
    @Insert("INSERT INTO mes_demand (id, product_code, product_name, qty, unit, store_code, store_name, demand_date, requisition_number, source_event_id, status) VALUES (#{m.id}, #{m.productCode}, #{m.productName}, #{m.qty}, #{m.unit}, #{m.storeCode}, #{m.storeName}, TO_DATE(#{m.demandDate},'YYYY-MM-DD'), #{m.requisitionNumber}, #{m.sourceEventId}, #{m.status})")
    int insertDemand(@Param("m") Map<String, Object> m);
    @Update("UPDATE mes_demand SET product_code=#{m.productCode}, product_name=#{m.productName}, qty=#{m.qty}, unit=#{m.unit}, store_code=#{m.storeCode}, store_name=#{m.storeName}, demand_date=TO_DATE(#{m.demandDate},'YYYY-MM-DD'), requisition_number=#{m.requisitionNumber}, source_event_id=#{m.sourceEventId}, status=#{m.status} WHERE id=#{m.id}")
    int updateDemand(@Param("m") Map<String, Object> m);

    @Select("SELECT id AS \"id\", plan_no AS \"planNo\", product_code AS \"productCode\", product_name AS \"productName\", planned_qty AS \"plannedQty\", unit AS \"unit\", TO_CHAR(production_date,'YYYY-MM-DD') AS \"productionDate\", batch_no AS \"batchNo\", TO_CHAR(expiry_date,'YYYY-MM-DD') AS \"expiryDate\", line_code AS \"lineCode\", status AS \"status\", load_rate AS \"loadRate\", overloaded AS \"overloaded\", demand_sources_json AS \"demandSourcesJson\", safety_stock_qty AS \"safetyStockQty\", forecast_qty AS \"forecastQty\", version AS \"version\" FROM mes_plan ORDER BY id")
    List<Map<String, Object>> listPlan();
    @Select("SELECT id AS \"id\", plan_no AS \"planNo\", product_code AS \"productCode\", product_name AS \"productName\", planned_qty AS \"plannedQty\", unit AS \"unit\", TO_CHAR(production_date,'YYYY-MM-DD') AS \"productionDate\", batch_no AS \"batchNo\", TO_CHAR(expiry_date,'YYYY-MM-DD') AS \"expiryDate\", line_code AS \"lineCode\", status AS \"status\", load_rate AS \"loadRate\", overloaded AS \"overloaded\", demand_sources_json AS \"demandSourcesJson\", safety_stock_qty AS \"safetyStockQty\", forecast_qty AS \"forecastQty\", version AS \"version\" FROM mes_plan WHERE id=#{id}")
    Map<String, Object> planById(@Param("id") long id);
    @Insert("INSERT INTO mes_plan (id, plan_no, product_code, product_name, planned_qty, unit, production_date, batch_no, expiry_date, line_code, status, load_rate, overloaded, demand_sources_json, safety_stock_qty, forecast_qty, version) VALUES (#{m.id}, #{m.planNo}, #{m.productCode}, #{m.productName}, #{m.plannedQty}, #{m.unit}, TO_DATE(#{m.productionDate},'YYYY-MM-DD'), #{m.batchNo}, TO_DATE(#{m.expiryDate},'YYYY-MM-DD'), #{m.lineCode}, #{m.status}, #{m.loadRate}, #{m.overloaded}, #{m.demandSourcesJson}, #{m.safetyStockQty}, #{m.forecastQty}, #{m.version})")
    int insertPlan(@Param("m") Map<String, Object> m);
    @Update("UPDATE mes_plan SET plan_no=#{m.planNo}, product_code=#{m.productCode}, product_name=#{m.productName}, planned_qty=#{m.plannedQty}, unit=#{m.unit}, production_date=TO_DATE(#{m.productionDate},'YYYY-MM-DD'), batch_no=#{m.batchNo}, expiry_date=TO_DATE(#{m.expiryDate},'YYYY-MM-DD'), line_code=#{m.lineCode}, status=#{m.status}, load_rate=#{m.loadRate}, overloaded=#{m.overloaded}, demand_sources_json=#{m.demandSourcesJson}, safety_stock_qty=#{m.safetyStockQty}, forecast_qty=#{m.forecastQty}, version=#{m.version} WHERE id=#{m.id}")
    int updatePlan(@Param("m") Map<String, Object> m);

    @Select("SELECT id AS \"id\", work_order_no AS \"workOrderNo\", plan_id AS \"planId\", product_code AS \"productCode\", product_name AS \"productName\", planned_qty AS \"plannedQty\", unit AS \"unit\", TO_CHAR(production_date,'YYYY-MM-DD') AS \"productionDate\", batch_no AS \"batchNo\", TO_CHAR(expiry_date,'YYYY-MM-DD') AS \"expiryDate\", line_code AS \"lineCode\", shift_code AS \"shiftCode\", team_name AS \"teamName\", status AS \"status\", previous_status AS \"previousStatus\", good_qty AS \"goodQty\", defect_qty AS \"defectQty\", loss_qty AS \"lossQty\", standard_cost AS \"standardCost\", actual_cost AS \"actualCost\", material_cost AS \"materialCost\", labor_cost AS \"laborCost\", overhead_cost AS \"overheadCost\", labor_hours AS \"laborHours\", labor_rate AS \"laborRate\", version AS \"version\", TO_CHAR(started_at,'YYYY-MM-DD HH24:MI:SS') AS \"startedAt\", TO_CHAR(completed_at,'YYYY-MM-DD HH24:MI:SS') AS \"completedAt\" FROM mes_work_order ORDER BY id")
    List<Map<String, Object>> listWorkOrder();
    @Select("SELECT id AS \"id\", work_order_no AS \"workOrderNo\", plan_id AS \"planId\", product_code AS \"productCode\", product_name AS \"productName\", planned_qty AS \"plannedQty\", unit AS \"unit\", TO_CHAR(production_date,'YYYY-MM-DD') AS \"productionDate\", batch_no AS \"batchNo\", TO_CHAR(expiry_date,'YYYY-MM-DD') AS \"expiryDate\", line_code AS \"lineCode\", shift_code AS \"shiftCode\", team_name AS \"teamName\", status AS \"status\", previous_status AS \"previousStatus\", good_qty AS \"goodQty\", defect_qty AS \"defectQty\", loss_qty AS \"lossQty\", standard_cost AS \"standardCost\", actual_cost AS \"actualCost\", material_cost AS \"materialCost\", labor_cost AS \"laborCost\", overhead_cost AS \"overheadCost\", labor_hours AS \"laborHours\", labor_rate AS \"laborRate\", version AS \"version\", TO_CHAR(started_at,'YYYY-MM-DD HH24:MI:SS') AS \"startedAt\", TO_CHAR(completed_at,'YYYY-MM-DD HH24:MI:SS') AS \"completedAt\" FROM mes_work_order WHERE id=#{id}")
    Map<String, Object> workOrderById(@Param("id") long id);
    @Insert("INSERT INTO mes_work_order (id, work_order_no, plan_id, product_code, product_name, planned_qty, unit, production_date, batch_no, expiry_date, line_code, shift_code, team_name, status, previous_status, good_qty, defect_qty, loss_qty, standard_cost, actual_cost, material_cost, labor_cost, overhead_cost, labor_hours, labor_rate, version, started_at, completed_at) VALUES (#{m.id}, #{m.workOrderNo}, #{m.planId}, #{m.productCode}, #{m.productName}, #{m.plannedQty}, #{m.unit}, TO_DATE(#{m.productionDate},'YYYY-MM-DD'), #{m.batchNo}, TO_DATE(#{m.expiryDate},'YYYY-MM-DD'), #{m.lineCode}, #{m.shiftCode}, #{m.teamName}, #{m.status}, #{m.previousStatus}, #{m.goodQty}, #{m.defectQty}, #{m.lossQty}, #{m.standardCost}, #{m.actualCost}, #{m.materialCost}, #{m.laborCost}, #{m.overheadCost}, #{m.laborHours}, #{m.laborRate}, #{m.version}, TO_TIMESTAMP(#{m.startedAt},'YYYY-MM-DD HH24:MI:SS'), TO_TIMESTAMP(#{m.completedAt},'YYYY-MM-DD HH24:MI:SS'))")
    int insertWorkOrder(@Param("m") Map<String, Object> m);
    @Update("UPDATE mes_work_order SET work_order_no=#{m.workOrderNo}, plan_id=#{m.planId}, product_code=#{m.productCode}, product_name=#{m.productName}, planned_qty=#{m.plannedQty}, unit=#{m.unit}, production_date=TO_DATE(#{m.productionDate},'YYYY-MM-DD'), batch_no=#{m.batchNo}, expiry_date=TO_DATE(#{m.expiryDate},'YYYY-MM-DD'), line_code=#{m.lineCode}, shift_code=#{m.shiftCode}, team_name=#{m.teamName}, status=#{m.status}, previous_status=#{m.previousStatus}, good_qty=#{m.goodQty}, defect_qty=#{m.defectQty}, loss_qty=#{m.lossQty}, standard_cost=#{m.standardCost}, actual_cost=#{m.actualCost}, material_cost=#{m.materialCost}, labor_cost=#{m.laborCost}, overhead_cost=#{m.overheadCost}, labor_hours=#{m.laborHours}, labor_rate=#{m.laborRate}, version=#{m.version}, started_at=TO_TIMESTAMP(#{m.startedAt},'YYYY-MM-DD HH24:MI:SS'), completed_at=TO_TIMESTAMP(#{m.completedAt},'YYYY-MM-DD HH24:MI:SS') WHERE id=#{m.id}")
    int updateWorkOrder(@Param("m") Map<String, Object> m);

    @Select("SELECT id AS \"id\", work_order_id AS \"workOrderId\", item_code AS \"itemCode\", item_name AS \"itemName\", material_batch_no AS \"materialBatchNo\", supplier_code AS \"supplierCode\", supplier_name AS \"supplierName\", standard_qty AS \"standardQty\", actual_qty AS \"actualQty\", unit AS \"unit\", unit_cost AS \"unitCost\", variance_qty AS \"varianceQty\", variance_rate AS \"varianceRate\", TO_CHAR(created_at,'YYYY-MM-DD HH24:MI:SS') AS \"createdAt\" FROM mes_feeding ORDER BY id")
    List<Map<String, Object>> listFeeding();
    @Select("SELECT id AS \"id\", work_order_id AS \"workOrderId\", item_code AS \"itemCode\", item_name AS \"itemName\", material_batch_no AS \"materialBatchNo\", supplier_code AS \"supplierCode\", supplier_name AS \"supplierName\", standard_qty AS \"standardQty\", actual_qty AS \"actualQty\", unit AS \"unit\", unit_cost AS \"unitCost\", variance_qty AS \"varianceQty\", variance_rate AS \"varianceRate\", TO_CHAR(created_at,'YYYY-MM-DD HH24:MI:SS') AS \"createdAt\" FROM mes_feeding WHERE id=#{id}")
    Map<String, Object> feedingById(@Param("id") long id);
    @Insert("INSERT INTO mes_feeding (id, work_order_id, item_code, item_name, material_batch_no, supplier_code, supplier_name, standard_qty, actual_qty, unit, unit_cost, variance_qty, variance_rate, created_at) VALUES (#{m.id}, #{m.workOrderId}, #{m.itemCode}, #{m.itemName}, #{m.materialBatchNo}, #{m.supplierCode}, #{m.supplierName}, #{m.standardQty}, #{m.actualQty}, #{m.unit}, #{m.unitCost}, #{m.varianceQty}, #{m.varianceRate}, TO_TIMESTAMP(#{m.createdAt},'YYYY-MM-DD HH24:MI:SS'))")
    int insertFeeding(@Param("m") Map<String, Object> m);
    @Update("UPDATE mes_feeding SET work_order_id=#{m.workOrderId}, item_code=#{m.itemCode}, item_name=#{m.itemName}, material_batch_no=#{m.materialBatchNo}, supplier_code=#{m.supplierCode}, supplier_name=#{m.supplierName}, standard_qty=#{m.standardQty}, actual_qty=#{m.actualQty}, unit=#{m.unit}, unit_cost=#{m.unitCost}, variance_qty=#{m.varianceQty}, variance_rate=#{m.varianceRate}, created_at=TO_TIMESTAMP(#{m.createdAt},'YYYY-MM-DD HH24:MI:SS') WHERE id=#{m.id}")
    int updateFeeding(@Param("m") Map<String, Object> m);

    @Select("SELECT id AS \"id\", work_order_id AS \"workOrderId\", seq_no AS \"seq\", name AS \"name\", standard_minutes AS \"standardMinutes\", actual_minutes AS \"actualMinutes\", ccp_type AS \"ccpType\", ccp_min AS \"ccpMin\", ccp_max AS \"ccpMax\", ccp_value AS \"ccpValue\", sop_text AS \"sopText\", sop_image_url AS \"sopImageUrl\", equipment_code AS \"equipmentCode\", workstation_code AS \"workstationCode\", operator_name AS \"operatorName\", status AS \"status\", TO_CHAR(started_at,'YYYY-MM-DD HH24:MI:SS') AS \"startedAt\", TO_CHAR(completed_at,'YYYY-MM-DD HH24:MI:SS') AS \"completedAt\" FROM mes_operation ORDER BY id")
    List<Map<String, Object>> listOperation();
    @Select("SELECT id AS \"id\", work_order_id AS \"workOrderId\", seq_no AS \"seq\", name AS \"name\", standard_minutes AS \"standardMinutes\", actual_minutes AS \"actualMinutes\", ccp_type AS \"ccpType\", ccp_min AS \"ccpMin\", ccp_max AS \"ccpMax\", ccp_value AS \"ccpValue\", sop_text AS \"sopText\", sop_image_url AS \"sopImageUrl\", equipment_code AS \"equipmentCode\", workstation_code AS \"workstationCode\", operator_name AS \"operatorName\", status AS \"status\", TO_CHAR(started_at,'YYYY-MM-DD HH24:MI:SS') AS \"startedAt\", TO_CHAR(completed_at,'YYYY-MM-DD HH24:MI:SS') AS \"completedAt\" FROM mes_operation WHERE id=#{id}")
    Map<String, Object> operationById(@Param("id") long id);
    @Insert("INSERT INTO mes_operation (id, work_order_id, seq_no, name, standard_minutes, actual_minutes, ccp_type, ccp_min, ccp_max, ccp_value, sop_text, sop_image_url, equipment_code, workstation_code, operator_name, status, started_at, completed_at) VALUES (#{m.id}, #{m.workOrderId}, #{m.seq}, #{m.name}, #{m.standardMinutes}, #{m.actualMinutes}, #{m.ccpType}, #{m.ccpMin}, #{m.ccpMax}, #{m.ccpValue}, #{m.sopText}, #{m.sopImageUrl}, #{m.equipmentCode}, #{m.workstationCode}, #{m.operatorName}, #{m.status}, TO_TIMESTAMP(#{m.startedAt},'YYYY-MM-DD HH24:MI:SS'), TO_TIMESTAMP(#{m.completedAt},'YYYY-MM-DD HH24:MI:SS'))")
    int insertOperation(@Param("m") Map<String, Object> m);
    @Update("UPDATE mes_operation SET work_order_id=#{m.workOrderId}, seq_no=#{m.seq}, name=#{m.name}, standard_minutes=#{m.standardMinutes}, actual_minutes=#{m.actualMinutes}, ccp_type=#{m.ccpType}, ccp_min=#{m.ccpMin}, ccp_max=#{m.ccpMax}, ccp_value=#{m.ccpValue}, sop_text=#{m.sopText}, sop_image_url=#{m.sopImageUrl}, equipment_code=#{m.equipmentCode}, workstation_code=#{m.workstationCode}, operator_name=#{m.operatorName}, status=#{m.status}, started_at=TO_TIMESTAMP(#{m.startedAt},'YYYY-MM-DD HH24:MI:SS'), completed_at=TO_TIMESTAMP(#{m.completedAt},'YYYY-MM-DD HH24:MI:SS') WHERE id=#{m.id}")
    int updateOperation(@Param("m") Map<String, Object> m);

    @Select("SELECT id AS \"id\", work_order_id AS \"workOrderId\", batch_no AS \"batchNo\", status AS \"status\", result AS \"result\", disposition AS \"disposition\", items_json AS \"itemsJson\", remark AS \"remark\", inspector_name AS \"inspectorName\", TO_CHAR(judged_at,'YYYY-MM-DD HH24:MI:SS') AS \"judgedAt\", TO_CHAR(created_at,'YYYY-MM-DD HH24:MI:SS') AS \"createdAt\" FROM mes_quality ORDER BY id")
    List<Map<String, Object>> listQuality();
    @Select("SELECT id AS \"id\", work_order_id AS \"workOrderId\", batch_no AS \"batchNo\", status AS \"status\", result AS \"result\", disposition AS \"disposition\", items_json AS \"itemsJson\", remark AS \"remark\", inspector_name AS \"inspectorName\", TO_CHAR(judged_at,'YYYY-MM-DD HH24:MI:SS') AS \"judgedAt\", TO_CHAR(created_at,'YYYY-MM-DD HH24:MI:SS') AS \"createdAt\" FROM mes_quality WHERE id=#{id}")
    Map<String, Object> qualityById(@Param("id") long id);
    @Insert("INSERT INTO mes_quality (id, work_order_id, batch_no, status, result, disposition, items_json, remark, inspector_name, judged_at, created_at) VALUES (#{m.id}, #{m.workOrderId}, #{m.batchNo}, #{m.status}, #{m.result}, #{m.disposition}, #{m.itemsJson}, #{m.remark}, #{m.inspectorName}, TO_TIMESTAMP(#{m.judgedAt},'YYYY-MM-DD HH24:MI:SS'), TO_TIMESTAMP(#{m.createdAt},'YYYY-MM-DD HH24:MI:SS'))")
    int insertQuality(@Param("m") Map<String, Object> m);
    @Update("UPDATE mes_quality SET work_order_id=#{m.workOrderId}, batch_no=#{m.batchNo}, status=#{m.status}, result=#{m.result}, disposition=#{m.disposition}, items_json=#{m.itemsJson}, remark=#{m.remark}, inspector_name=#{m.inspectorName}, judged_at=TO_TIMESTAMP(#{m.judgedAt},'YYYY-MM-DD HH24:MI:SS'), created_at=TO_TIMESTAMP(#{m.createdAt},'YYYY-MM-DD HH24:MI:SS') WHERE id=#{m.id}")
    int updateQuality(@Param("m") Map<String, Object> m);

    @Select("SELECT id AS \"id\", batch_no AS \"batchNo\", product_code AS \"productCode\", sample_qty AS \"sampleQty\", unit AS \"unit\", TO_CHAR(sample_date,'YYYY-MM-DD') AS \"sampleDate\", TO_CHAR(expiry_date,'YYYY-MM-DD') AS \"expiryDate\", storage_location AS \"storageLocation\", status AS \"status\", remark AS \"remark\" FROM mes_sample ORDER BY id")
    List<Map<String, Object>> listSample();
    @Select("SELECT id AS \"id\", batch_no AS \"batchNo\", product_code AS \"productCode\", sample_qty AS \"sampleQty\", unit AS \"unit\", TO_CHAR(sample_date,'YYYY-MM-DD') AS \"sampleDate\", TO_CHAR(expiry_date,'YYYY-MM-DD') AS \"expiryDate\", storage_location AS \"storageLocation\", status AS \"status\", remark AS \"remark\" FROM mes_sample WHERE id=#{id}")
    Map<String, Object> sampleById(@Param("id") long id);
    @Insert("INSERT INTO mes_sample (id, batch_no, product_code, sample_qty, unit, sample_date, expiry_date, storage_location, status, remark) VALUES (#{m.id}, #{m.batchNo}, #{m.productCode}, #{m.sampleQty}, #{m.unit}, TO_DATE(#{m.sampleDate},'YYYY-MM-DD'), TO_DATE(#{m.expiryDate},'YYYY-MM-DD'), #{m.storageLocation}, #{m.status}, #{m.remark})")
    int insertSample(@Param("m") Map<String, Object> m);
    @Update("UPDATE mes_sample SET batch_no=#{m.batchNo}, product_code=#{m.productCode}, sample_qty=#{m.sampleQty}, unit=#{m.unit}, sample_date=TO_DATE(#{m.sampleDate},'YYYY-MM-DD'), expiry_date=TO_DATE(#{m.expiryDate},'YYYY-MM-DD'), storage_location=#{m.storageLocation}, status=#{m.status}, remark=#{m.remark} WHERE id=#{m.id}")
    int updateSample(@Param("m") Map<String, Object> m);

    @Select("SELECT id AS \"id\", batch_no AS \"batchNo\", product_code AS \"productCode\", product_name AS \"productName\", qty AS \"qty\", unit AS \"unit\", TO_CHAR(production_date,'YYYY-MM-DD') AS \"productionDate\", TO_CHAR(expiry_date,'YYYY-MM-DD') AS \"expiryDate\", work_order_id AS \"workOrderId\", line_code AS \"lineCode\", status AS \"status\" FROM mes_batch ORDER BY id")
    List<Map<String, Object>> listBatch();
    @Select("SELECT id AS \"id\", batch_no AS \"batchNo\", product_code AS \"productCode\", product_name AS \"productName\", qty AS \"qty\", unit AS \"unit\", TO_CHAR(production_date,'YYYY-MM-DD') AS \"productionDate\", TO_CHAR(expiry_date,'YYYY-MM-DD') AS \"expiryDate\", work_order_id AS \"workOrderId\", line_code AS \"lineCode\", status AS \"status\" FROM mes_batch WHERE id=#{id}")
    Map<String, Object> batchById(@Param("id") long id);
    @Insert("INSERT INTO mes_batch (id, batch_no, product_code, product_name, qty, unit, production_date, expiry_date, work_order_id, line_code, status) VALUES (#{m.id}, #{m.batchNo}, #{m.productCode}, #{m.productName}, #{m.qty}, #{m.unit}, TO_DATE(#{m.productionDate},'YYYY-MM-DD'), TO_DATE(#{m.expiryDate},'YYYY-MM-DD'), #{m.workOrderId}, #{m.lineCode}, #{m.status})")
    int insertBatch(@Param("m") Map<String, Object> m);
    @Update("UPDATE mes_batch SET batch_no=#{m.batchNo}, product_code=#{m.productCode}, product_name=#{m.productName}, qty=#{m.qty}, unit=#{m.unit}, production_date=TO_DATE(#{m.productionDate},'YYYY-MM-DD'), expiry_date=TO_DATE(#{m.expiryDate},'YYYY-MM-DD'), work_order_id=#{m.workOrderId}, line_code=#{m.lineCode}, status=#{m.status} WHERE id=#{m.id}")
    int updateBatch(@Param("m") Map<String, Object> m);

    @Select("SELECT id AS \"id\", batch_no AS \"batchNo\", item_code AS \"itemCode\", item_name AS \"itemName\", material_batch_no AS \"materialBatchNo\", supplier_code AS \"supplierCode\", supplier_name AS \"supplierName\", qty AS \"qty\", unit AS \"unit\" FROM mes_batch_ingredient ORDER BY id")
    List<Map<String, Object>> listBatchIngredient();
    @Select("SELECT id AS \"id\", batch_no AS \"batchNo\", item_code AS \"itemCode\", item_name AS \"itemName\", material_batch_no AS \"materialBatchNo\", supplier_code AS \"supplierCode\", supplier_name AS \"supplierName\", qty AS \"qty\", unit AS \"unit\" FROM mes_batch_ingredient WHERE id=#{id}")
    Map<String, Object> batchIngredientById(@Param("id") long id);
    @Insert("INSERT INTO mes_batch_ingredient (id, batch_no, item_code, item_name, material_batch_no, supplier_code, supplier_name, qty, unit) VALUES (#{m.id}, #{m.batchNo}, #{m.itemCode}, #{m.itemName}, #{m.materialBatchNo}, #{m.supplierCode}, #{m.supplierName}, #{m.qty}, #{m.unit})")
    int insertBatchIngredient(@Param("m") Map<String, Object> m);
    @Update("UPDATE mes_batch_ingredient SET batch_no=#{m.batchNo}, item_code=#{m.itemCode}, item_name=#{m.itemName}, material_batch_no=#{m.materialBatchNo}, supplier_code=#{m.supplierCode}, supplier_name=#{m.supplierName}, qty=#{m.qty}, unit=#{m.unit} WHERE id=#{m.id}")
    int updateBatchIngredient(@Param("m") Map<String, Object> m);

    @Select("SELECT id AS \"id\", batch_no AS \"batchNo\", store_code AS \"storeCode\", store_name AS \"storeName\", qty AS \"qty\", unit AS \"unit\", TO_CHAR(delivery_date,'YYYY-MM-DD') AS \"deliveryDate\", status AS \"status\" FROM mes_delivery ORDER BY id")
    List<Map<String, Object>> listDelivery();
    @Select("SELECT id AS \"id\", batch_no AS \"batchNo\", store_code AS \"storeCode\", store_name AS \"storeName\", qty AS \"qty\", unit AS \"unit\", TO_CHAR(delivery_date,'YYYY-MM-DD') AS \"deliveryDate\", status AS \"status\" FROM mes_delivery WHERE id=#{id}")
    Map<String, Object> deliveryById(@Param("id") long id);
    @Insert("INSERT INTO mes_delivery (id, batch_no, store_code, store_name, qty, unit, delivery_date, status) VALUES (#{m.id}, #{m.batchNo}, #{m.storeCode}, #{m.storeName}, #{m.qty}, #{m.unit}, TO_DATE(#{m.deliveryDate},'YYYY-MM-DD'), #{m.status})")
    int insertDelivery(@Param("m") Map<String, Object> m);
    @Update("UPDATE mes_delivery SET batch_no=#{m.batchNo}, store_code=#{m.storeCode}, store_name=#{m.storeName}, qty=#{m.qty}, unit=#{m.unit}, delivery_date=TO_DATE(#{m.deliveryDate},'YYYY-MM-DD'), status=#{m.status} WHERE id=#{m.id}")
    int updateDelivery(@Param("m") Map<String, Object> m);

    @Select("SELECT id AS \"id\", work_order_id AS \"workOrderId\", operation_id AS \"operationId\", step_name AS \"stepName\", ccp_type AS \"ccpType\", ccp_value AS \"ccpValue\", ccp_min AS \"ccpMin\", ccp_max AS \"ccpMax\", status AS \"status\", TO_CHAR(created_at,'YYYY-MM-DD HH24:MI:SS') AS \"createdAt\" FROM mes_ccp_alarm ORDER BY id")
    List<Map<String, Object>> listCcpAlarm();
    @Select("SELECT id AS \"id\", work_order_id AS \"workOrderId\", operation_id AS \"operationId\", step_name AS \"stepName\", ccp_type AS \"ccpType\", ccp_value AS \"ccpValue\", ccp_min AS \"ccpMin\", ccp_max AS \"ccpMax\", status AS \"status\", TO_CHAR(created_at,'YYYY-MM-DD HH24:MI:SS') AS \"createdAt\" FROM mes_ccp_alarm WHERE id=#{id}")
    Map<String, Object> ccpAlarmById(@Param("id") long id);
    @Insert("INSERT INTO mes_ccp_alarm (id, work_order_id, operation_id, step_name, ccp_type, ccp_value, ccp_min, ccp_max, status, created_at) VALUES (#{m.id}, #{m.workOrderId}, #{m.operationId}, #{m.stepName}, #{m.ccpType}, #{m.ccpValue}, #{m.ccpMin}, #{m.ccpMax}, #{m.status}, TO_TIMESTAMP(#{m.createdAt},'YYYY-MM-DD HH24:MI:SS'))")
    int insertCcpAlarm(@Param("m") Map<String, Object> m);
    @Update("UPDATE mes_ccp_alarm SET work_order_id=#{m.workOrderId}, operation_id=#{m.operationId}, step_name=#{m.stepName}, ccp_type=#{m.ccpType}, ccp_value=#{m.ccpValue}, ccp_min=#{m.ccpMin}, ccp_max=#{m.ccpMax}, status=#{m.status}, created_at=TO_TIMESTAMP(#{m.createdAt},'YYYY-MM-DD HH24:MI:SS') WHERE id=#{m.id}")
    int updateCcpAlarm(@Param("m") Map<String, Object> m);

    @Select("SELECT id AS \"id\", event_id AS \"eventId\", topic AS \"topic\", event_type AS \"eventType\", aggregate_id AS \"aggregateId\", payload_json AS \"payloadJson\", status AS \"status\", attempts AS \"attempts\", TO_CHAR(next_attempt_at,'YYYY-MM-DD HH24:MI:SS') AS \"nextAttemptAt\", last_error AS \"lastError\", TO_CHAR(created_at,'YYYY-MM-DD HH24:MI:SS') AS \"createdAt\", TO_CHAR(sent_at,'YYYY-MM-DD HH24:MI:SS') AS \"sentAt\" FROM mes_outbox ORDER BY id")
    List<Map<String, Object>> listOutbox();
    @Select("SELECT id AS \"id\", event_id AS \"eventId\", topic AS \"topic\", event_type AS \"eventType\", aggregate_id AS \"aggregateId\", payload_json AS \"payloadJson\", status AS \"status\", attempts AS \"attempts\", TO_CHAR(next_attempt_at,'YYYY-MM-DD HH24:MI:SS') AS \"nextAttemptAt\", last_error AS \"lastError\", TO_CHAR(created_at,'YYYY-MM-DD HH24:MI:SS') AS \"createdAt\", TO_CHAR(sent_at,'YYYY-MM-DD HH24:MI:SS') AS \"sentAt\" FROM mes_outbox WHERE id=#{id}")
    Map<String, Object> outboxById(@Param("id") long id);
    @Insert("INSERT INTO mes_outbox (id, event_id, topic, event_type, aggregate_id, payload_json, status, attempts, next_attempt_at, last_error, created_at, sent_at) VALUES (#{m.id}, #{m.eventId}, #{m.topic}, #{m.eventType}, #{m.aggregateId}, #{m.payloadJson}, #{m.status}, #{m.attempts}, TO_TIMESTAMP(#{m.nextAttemptAt},'YYYY-MM-DD HH24:MI:SS'), #{m.lastError}, TO_TIMESTAMP(#{m.createdAt},'YYYY-MM-DD HH24:MI:SS'), TO_TIMESTAMP(#{m.sentAt},'YYYY-MM-DD HH24:MI:SS'))")
    int insertOutbox(@Param("m") Map<String, Object> m);
    @Update("UPDATE mes_outbox SET event_id=#{m.eventId}, topic=#{m.topic}, event_type=#{m.eventType}, aggregate_id=#{m.aggregateId}, payload_json=#{m.payloadJson}, status=#{m.status}, attempts=#{m.attempts}, next_attempt_at=TO_TIMESTAMP(#{m.nextAttemptAt},'YYYY-MM-DD HH24:MI:SS'), last_error=#{m.lastError}, created_at=TO_TIMESTAMP(#{m.createdAt},'YYYY-MM-DD HH24:MI:SS'), sent_at=TO_TIMESTAMP(#{m.sentAt},'YYYY-MM-DD HH24:MI:SS') WHERE id=#{m.id}")
    int updateOutbox(@Param("m") Map<String, Object> m);

    @Select("SELECT id AS \"id\", event_id AS \"eventId\", topic AS \"topic\", event_type AS \"eventType\", payload_json AS \"payloadJson\", status AS \"status\", TO_CHAR(created_at,'YYYY-MM-DD HH24:MI:SS') AS \"createdAt\" FROM mes_event_log ORDER BY id")
    List<Map<String, Object>> listEventLog();
    @Select("SELECT id AS \"id\", event_id AS \"eventId\", topic AS \"topic\", event_type AS \"eventType\", payload_json AS \"payloadJson\", status AS \"status\", TO_CHAR(created_at,'YYYY-MM-DD HH24:MI:SS') AS \"createdAt\" FROM mes_event_log WHERE id=#{id}")
    Map<String, Object> eventLogById(@Param("id") long id);
    @Insert("INSERT INTO mes_event_log (id, event_id, topic, event_type, payload_json, status, created_at) VALUES (#{m.id}, #{m.eventId}, #{m.topic}, #{m.eventType}, #{m.payloadJson}, #{m.status}, TO_TIMESTAMP(#{m.createdAt},'YYYY-MM-DD HH24:MI:SS'))")
    int insertEventLog(@Param("m") Map<String, Object> m);
    @Update("UPDATE mes_event_log SET event_id=#{m.eventId}, topic=#{m.topic}, event_type=#{m.eventType}, payload_json=#{m.payloadJson}, status=#{m.status}, created_at=TO_TIMESTAMP(#{m.createdAt},'YYYY-MM-DD HH24:MI:SS') WHERE id=#{m.id}")
    int updateEventLog(@Param("m") Map<String, Object> m);

    @Select("SELECT id AS \"id\", event_id AS \"eventId\", topic AS \"topic\", event_type AS \"eventType\", payload_json AS \"payloadJson\", error_message AS \"errorMessage\", status AS \"status\", retry_count AS \"retryCount\", TO_CHAR(next_retry_at,'YYYY-MM-DD HH24:MI:SS') AS \"nextRetryAt\", TO_CHAR(created_at,'YYYY-MM-DD HH24:MI:SS') AS \"createdAt\", TO_CHAR(updated_at,'YYYY-MM-DD HH24:MI:SS') AS \"updatedAt\" FROM mes_exception ORDER BY id")
    List<Map<String, Object>> listExceptionRow();
    @Select("SELECT id AS \"id\", event_id AS \"eventId\", topic AS \"topic\", event_type AS \"eventType\", payload_json AS \"payloadJson\", error_message AS \"errorMessage\", status AS \"status\", retry_count AS \"retryCount\", TO_CHAR(next_retry_at,'YYYY-MM-DD HH24:MI:SS') AS \"nextRetryAt\", TO_CHAR(created_at,'YYYY-MM-DD HH24:MI:SS') AS \"createdAt\", TO_CHAR(updated_at,'YYYY-MM-DD HH24:MI:SS') AS \"updatedAt\" FROM mes_exception WHERE id=#{id}")
    Map<String, Object> exceptionRowById(@Param("id") long id);
    @Insert("INSERT INTO mes_exception (id, event_id, topic, event_type, payload_json, error_message, status, retry_count, next_retry_at, created_at, updated_at) VALUES (#{m.id}, #{m.eventId}, #{m.topic}, #{m.eventType}, #{m.payloadJson}, #{m.errorMessage}, #{m.status}, #{m.retryCount}, TO_TIMESTAMP(#{m.nextRetryAt},'YYYY-MM-DD HH24:MI:SS'), TO_TIMESTAMP(#{m.createdAt},'YYYY-MM-DD HH24:MI:SS'), TO_TIMESTAMP(#{m.updatedAt},'YYYY-MM-DD HH24:MI:SS'))")
    int insertExceptionRow(@Param("m") Map<String, Object> m);
    @Update("UPDATE mes_exception SET event_id=#{m.eventId}, topic=#{m.topic}, event_type=#{m.eventType}, payload_json=#{m.payloadJson}, error_message=#{m.errorMessage}, status=#{m.status}, retry_count=#{m.retryCount}, next_retry_at=TO_TIMESTAMP(#{m.nextRetryAt},'YYYY-MM-DD HH24:MI:SS'), created_at=TO_TIMESTAMP(#{m.createdAt},'YYYY-MM-DD HH24:MI:SS'), updated_at=TO_TIMESTAMP(#{m.updatedAt},'YYYY-MM-DD HH24:MI:SS') WHERE id=#{m.id}")
    int updateExceptionRow(@Param("m") Map<String, Object> m);

    // ===== 专用查询 =====
    @Select("SELECT " + "id AS \"id\", username AS \"username\", password_hash AS \"passwordHash\", "
            + "display_name AS \"displayName\", roles AS \"roles\", status AS \"status\" "
            + "FROM mes_user WHERE username=#{username}")
    Map<String, Object> userByUsername(@Param("username") String username);

    @Select("SELECT COUNT(*) FROM mes_user WHERE roles LIKE '%ADMIN%'")
    int countAdmin();

    @Select("SELECT * FROM (SELECT id AS \"id\", process_id AS \"processId\", seq_no AS \"seq\", name AS \"name\", standard_minutes AS \"standardMinutes\", ccp_type AS \"ccpType\", ccp_min AS \"ccpMin\", ccp_max AS \"ccpMax\", sop_text AS \"sopText\", sop_image_url AS \"sopImageUrl\", equipment_code AS \"equipmentCode\", workstation_code AS \"workstationCode\" FROM mes_process_step WHERE process_id=#{processId} ORDER BY seq_no)")
    List<Map<String, Object>> stepsByProcess(@Param("processId") long processId);

    @Delete("DELETE FROM mes_process_step WHERE process_id=#{processId}")
    int deleteStepsByProcess(@Param("processId") long processId);

    @Select("SELECT id AS \"id\", code AS \"code\", name AS \"name\", product_code AS \"productCode\", product_name AS \"productName\", line_code AS \"lineCode\", unit AS \"unit\", shelf_life_days AS \"shelfLifeDays\", standard_cost_per_unit AS \"standardCostPerUnit\", status AS \"status\", version_no AS \"versionNo\" FROM mes_process WHERE product_code=#{productCode} AND status='ENABLED' ORDER BY version_no DESC")
    List<Map<String, Object>> processesByProduct(@Param("productCode") String productCode);

    @Select("SELECT id AS \"id\", product_code AS \"productCode\", product_name AS \"productName\", item_code AS \"itemCode\", unit AS \"unit\", status AS \"status\", recipe_version AS \"recipeVersion\" FROM mes_semi_product WHERE product_code=#{productCode}")
    Map<String, Object> semiByCode(@Param("productCode") String productCode);

    @Select("SELECT id AS \"id\", product_code AS \"productCode\", product_name AS \"productName\", qty AS \"qty\", unit AS \"unit\", store_code AS \"storeCode\", store_name AS \"storeName\", TO_CHAR(demand_date,'YYYY-MM-DD') AS \"demandDate\", requisition_number AS \"requisitionNumber\", source_event_id AS \"sourceEventId\", status AS \"status\" FROM mes_demand WHERE status='OPEN' ORDER BY id")
    List<Map<String, Object>> openDemands();

    @Select("SELECT id AS \"id\", code AS \"code\", name AS \"name\", workshop AS \"workshop\", daily_capacity AS \"dailyCapacity\", max_batch_qty AS \"maxBatchQty\", status AS \"status\" FROM mes_line WHERE code=#{code}")
    Map<String, Object> lineByCode(@Param("code") String code);

    /** 工单状态 CAS：version 匹配才流转，防并发重复操作（返回0=已被他人变更）。 */
    @Update("UPDATE mes_work_order SET status=#{status}, previous_status=#{previousStatus}, "
            + "version=version+1 WHERE id=#{id} AND version=#{version}")
    int casWorkOrderStatus(@Param("id") long id, @Param("version") long version,
                           @Param("status") String status, @Param("previousStatus") String previousStatus);

    @Select("SELECT id AS \"id\", work_order_id AS \"workOrderId\", item_code AS \"itemCode\", item_name AS \"itemName\", material_batch_no AS \"materialBatchNo\", supplier_code AS \"supplierCode\", supplier_name AS \"supplierName\", standard_qty AS \"standardQty\", actual_qty AS \"actualQty\", unit AS \"unit\", unit_cost AS \"unitCost\", variance_qty AS \"varianceQty\", variance_rate AS \"varianceRate\", TO_CHAR(created_at,'YYYY-MM-DD HH24:MI:SS') AS \"createdAt\" FROM mes_feeding WHERE work_order_id=#{workOrderId} ORDER BY id")
    List<Map<String, Object>> feedingsByWorkOrder(@Param("workOrderId") long workOrderId);

    @Select("SELECT id AS \"id\", work_order_id AS \"workOrderId\", seq_no AS \"seq\", name AS \"name\", standard_minutes AS \"standardMinutes\", actual_minutes AS \"actualMinutes\", ccp_type AS \"ccpType\", ccp_min AS \"ccpMin\", ccp_max AS \"ccpMax\", ccp_value AS \"ccpValue\", sop_text AS \"sopText\", sop_image_url AS \"sopImageUrl\", equipment_code AS \"equipmentCode\", workstation_code AS \"workstationCode\", operator_name AS \"operatorName\", status AS \"status\", TO_CHAR(started_at,'YYYY-MM-DD HH24:MI:SS') AS \"startedAt\", TO_CHAR(completed_at,'YYYY-MM-DD HH24:MI:SS') AS \"completedAt\" FROM mes_operation WHERE work_order_id=#{workOrderId} ORDER BY seq_no")
    List<Map<String, Object>> operationsByWorkOrder(@Param("workOrderId") long workOrderId);

    @Select("SELECT id AS \"id\", work_order_id AS \"workOrderId\", batch_no AS \"batchNo\", status AS \"status\", result AS \"result\", disposition AS \"disposition\", items_json AS \"itemsJson\", remark AS \"remark\", inspector_name AS \"inspectorName\", TO_CHAR(judged_at,'YYYY-MM-DD HH24:MI:SS') AS \"judgedAt\", TO_CHAR(created_at,'YYYY-MM-DD HH24:MI:SS') AS \"createdAt\" FROM mes_quality WHERE work_order_id=#{workOrderId} ORDER BY id DESC")
    List<Map<String, Object>> qualityByWorkOrder(@Param("workOrderId") long workOrderId);

    @Select("SELECT id AS \"id\", batch_no AS \"batchNo\", product_code AS \"productCode\", product_name AS \"productName\", qty AS \"qty\", unit AS \"unit\", TO_CHAR(production_date,'YYYY-MM-DD') AS \"productionDate\", TO_CHAR(expiry_date,'YYYY-MM-DD') AS \"expiryDate\", work_order_id AS \"workOrderId\", line_code AS \"lineCode\", status AS \"status\" FROM mes_batch WHERE batch_no=#{batchNo}")
    Map<String, Object> batchByNo(@Param("batchNo") String batchNo);

    @Select("SELECT id AS \"id\", batch_no AS \"batchNo\", item_code AS \"itemCode\", item_name AS \"itemName\", material_batch_no AS \"materialBatchNo\", supplier_code AS \"supplierCode\", supplier_name AS \"supplierName\", qty AS \"qty\", unit AS \"unit\" FROM mes_batch_ingredient WHERE batch_no=#{batchNo} ORDER BY id")
    List<Map<String, Object>> ingredientsByBatch(@Param("batchNo") String batchNo);

    @Select("SELECT id AS \"id\", batch_no AS \"batchNo\", store_code AS \"storeCode\", store_name AS \"storeName\", qty AS \"qty\", unit AS \"unit\", TO_CHAR(delivery_date,'YYYY-MM-DD') AS \"deliveryDate\", status AS \"status\" FROM mes_delivery WHERE batch_no=#{batchNo} ORDER BY id")
    List<Map<String, Object>> deliveriesByBatch(@Param("batchNo") String batchNo);

    @Select("SELECT id AS \"id\", event_id AS \"eventId\", topic AS \"topic\", event_type AS \"eventType\", payload_json AS \"payloadJson\", status AS \"status\", TO_CHAR(created_at,'YYYY-MM-DD HH24:MI:SS') AS \"createdAt\" FROM mes_event_log WHERE event_id=#{eventId}")
    Map<String, Object> eventLogByEventId(@Param("eventId") String eventId);

    @Select("SELECT id AS \"id\", event_id AS \"eventId\", topic AS \"topic\", event_type AS \"eventType\", aggregate_id AS \"aggregateId\", payload_json AS \"payloadJson\", status AS \"status\", attempts AS \"attempts\", TO_CHAR(next_attempt_at,'YYYY-MM-DD HH24:MI:SS') AS \"nextAttemptAt\", last_error AS \"lastError\", TO_CHAR(created_at,'YYYY-MM-DD HH24:MI:SS') AS \"createdAt\", TO_CHAR(sent_at,'YYYY-MM-DD HH24:MI:SS') AS \"sentAt\" FROM mes_outbox WHERE status='PENDING' ORDER BY id")
    List<Map<String, Object>> pendingOutbox();

    /** 按订货单号查需求行（取消冲减定位，OPEN/PLANNED 都返回由服务层区分）。 */
    @Select("SELECT id AS \"id\", product_code AS \"productCode\", product_name AS \"productName\", qty AS \"qty\", unit AS \"unit\", store_code AS \"storeCode\", store_name AS \"storeName\", TO_CHAR(demand_date,'YYYY-MM-DD') AS \"demandDate\", requisition_number AS \"requisitionNumber\", source_event_id AS \"sourceEventId\", status AS \"status\" FROM mes_demand WHERE requisition_number=#{requisitionNumber} ORDER BY id")
    List<Map<String, Object>> demandsByRequisition(@Param("requisitionNumber") String requisitionNumber);

    /** 按 eventId 查异常行（同事件异常更新退避，不堆重复行）。 */
    @Select("SELECT id AS \"id\", event_id AS \"eventId\", topic AS \"topic\", event_type AS \"eventType\", payload_json AS \"payloadJson\", error_message AS \"errorMessage\", status AS \"status\", retry_count AS \"retryCount\", TO_CHAR(next_retry_at,'YYYY-MM-DD HH24:MI:SS') AS \"nextRetryAt\", TO_CHAR(created_at,'YYYY-MM-DD HH24:MI:SS') AS \"createdAt\", TO_CHAR(updated_at,'YYYY-MM-DD HH24:MI:SS') AS \"updatedAt\" FROM mes_exception WHERE event_id=#{eventId} ORDER BY id DESC FETCH FIRST 1 ROWS ONLY")
    Map<String, Object> exceptionByEventId(@Param("eventId") String eventId);

    /** 到期自动重试异常（OPEN 且 next_retry_at 已到，批量上限由调用方封顶）。 */
    @Select("SELECT id AS \"id\", event_id AS \"eventId\", topic AS \"topic\", event_type AS \"eventType\", payload_json AS \"payloadJson\", error_message AS \"errorMessage\", status AS \"status\", retry_count AS \"retryCount\", TO_CHAR(next_retry_at,'YYYY-MM-DD HH24:MI:SS') AS \"nextRetryAt\", TO_CHAR(created_at,'YYYY-MM-DD HH24:MI:SS') AS \"createdAt\", TO_CHAR(updated_at,'YYYY-MM-DD HH24:MI:SS') AS \"updatedAt\" FROM mes_exception WHERE status='OPEN' AND (next_retry_at IS NULL OR next_retry_at <= TO_TIMESTAMP(#{now},'YYYY-MM-DD HH24:MI:SS')) ORDER BY id FETCH FIRST #{limit} ROWS ONLY")
    List<Map<String, Object>> dueExceptions(@Param("now") String now, @Param("limit") int limit);

    /** 到期可发 Outbox（PENDING 且退避已到，批量上限由调用方封顶）。 */
    @Select("SELECT id AS \"id\", event_id AS \"eventId\", topic AS \"topic\", event_type AS \"eventType\", aggregate_id AS \"aggregateId\", payload_json AS \"payloadJson\", status AS \"status\", attempts AS \"attempts\", TO_CHAR(next_attempt_at,'YYYY-MM-DD HH24:MI:SS') AS \"nextAttemptAt\", last_error AS \"lastError\", TO_CHAR(created_at,'YYYY-MM-DD HH24:MI:SS') AS \"createdAt\", TO_CHAR(sent_at,'YYYY-MM-DD HH24:MI:SS') AS \"sentAt\" FROM mes_outbox WHERE status='PENDING' AND (next_attempt_at IS NULL OR next_attempt_at <= TO_TIMESTAMP(#{now},'YYYY-MM-DD HH24:MI:SS')) ORDER BY id FETCH FIRST #{limit} ROWS ONLY")
    List<Map<String, Object>> dueOutbox(@Param("now") String now, @Param("limit") int limit);

    /** Outbox 按状态计数（积压/死信健康暴露）。 */
    @Select("SELECT COUNT(*) FROM mes_outbox WHERE status=#{status}")
    int countOutboxByStatus(@Param("status") String status);

    /** 异常按状态计数（OPEN/DEAD 健康与待办暴露）。 */
    @Select("SELECT COUNT(*) FROM mes_exception WHERE status=#{status}")
    int countExceptionByStatus(@Param("status") String status);

    /** 死信重放：DEAD 改回 PENDING 清零尝试，eventId/payload 不变。 */
    @Update("UPDATE mes_outbox SET status='PENDING', attempts=0, next_attempt_at=TO_TIMESTAMP(#{now},'YYYY-MM-DD HH24:MI:SS'), last_error=NULL WHERE event_id=#{eventId} AND status='DEAD'")
    int replayOutbox(@Param("eventId") String eventId, @Param("now") String now);

    @Select("SELECT COUNT(*) FROM mes_plan WHERE status IN ('DRAFT','APPROVED')")
    int countPendingPlans();
    @Select("SELECT COUNT(*) FROM mes_work_order WHERE status IN ('RELEASED','FEEDING','PROCESSING','QUALITY_CHECK','PAUSED')")
    int countActiveWorkOrders();
    @Select("SELECT COUNT(*) FROM mes_quality WHERE status='PENDING'")
    int countQualityPending();
    @Select("SELECT COUNT(*) FROM mes_ccp_alarm WHERE status='OPEN'")
    int countCcpAlarms();
    @Select("SELECT COUNT(*) FROM mes_equipment WHERE next_maintenance_date IS NOT NULL AND next_maintenance_date <= TRUNC(SYSDATE)+7")
    int countEquipmentDue();
    @Select("SELECT NVL(SUM(good_qty),0) FROM mes_work_order WHERE TRUNC(completed_at)=TRUNC(SYSDATE)")
    java.math.BigDecimal todayOutput();
    @Select("SELECT NVL(SUM(good_qty),0) FROM mes_work_order WHERE completed_at IS NOT NULL")
    java.math.BigDecimal totalGood();
    @Select("SELECT NVL(SUM(defect_qty+loss_qty),0) FROM mes_work_order WHERE completed_at IS NOT NULL")
    java.math.BigDecimal totalDefectLoss();
}
