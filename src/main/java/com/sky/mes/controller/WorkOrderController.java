package com.sky.mes.controller;

import com.sky.mes.common.Permissions;
import com.sky.mes.common.RequirePermission;
import com.sky.mes.common.Result;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

import com.sky.mes.service.WorkOrderService;

/** 工单执行全流程接口（状态机见 WorkOrderService）。 */
@RestController
@RequestMapping("/api/work-orders")
public class WorkOrderController {
    private final WorkOrderService service;
    public WorkOrderController(WorkOrderService service) { this.service = service; }
    @GetMapping
    @RequirePermission(Permissions.WORKORDER_READ)
    public Result<List<Map<String, Object>>> list() { return Result.success(service.list()); }
    @GetMapping("/{id}")
    @RequirePermission(Permissions.WORKORDER_READ)
    public Result<Map<String, Object>> detail(@PathVariable long id) { return Result.success(service.detail(id)); }
    @PostMapping("/{id}/release") @RequirePermission(Permissions.WORKORDER_WRITE)
    public Result<Map<String, Object>> release(@PathVariable long id) { return Result.success(service.release(id)); }
    @PostMapping("/{id}/pause") @RequirePermission(Permissions.WORKORDER_WRITE)
    public Result<Map<String, Object>> pause(@PathVariable long id) { return Result.success(service.pause(id)); }
    @PostMapping("/{id}/resume") @RequirePermission(Permissions.WORKORDER_WRITE)
    public Result<Map<String, Object>> resume(@PathVariable long id) { return Result.success(service.resume(id)); }
    @PostMapping("/{id}/cancel") @RequirePermission(Permissions.WORKORDER_WRITE)
    public Result<Map<String, Object>> cancel(@PathVariable long id) { return Result.success(service.cancel(id)); }
    @PostMapping("/{id}/close") @RequirePermission(Permissions.WORKORDER_WRITE)
    public Result<Map<String, Object>> close(@PathVariable long id) { return Result.success(service.close(id)); }
    @PostMapping("/{id}/feeding") @RequirePermission(Permissions.WORKORDER_WRITE)
    public Result<Map<String, Object>> feeding(@PathVariable long id, @RequestBody Map<String, Object> body) {
        return Result.success(service.feeding(id, body));
    }
    @PostMapping("/{id}/start-processing") @RequirePermission(Permissions.WORKORDER_WRITE)
    public Result<Map<String, Object>> startProcessing(@PathVariable long id) {
        return Result.success(service.startProcessing(id));
    }
    @PostMapping("/{id}/operations/{stepId}/start") @RequirePermission(Permissions.WORKORDER_WRITE)
    public Result<Map<String, Object>> operationStart(@PathVariable long id, @PathVariable long stepId,
            @RequestBody(required = false) Map<String, Object> body) {
        return Result.success(service.operationStart(id, stepId, body));
    }
    @PostMapping("/{id}/operations/{stepId}/complete") @RequirePermission(Permissions.WORKORDER_WRITE)
    public Result<Map<String, Object>> operationComplete(@PathVariable long id, @PathVariable long stepId,
            @RequestBody(required = false) Map<String, Object> body) {
        return Result.success(service.operationComplete(id, stepId, body));
    }
    @PostMapping("/{id}/submit-quality") @RequirePermission(Permissions.WORKORDER_WRITE)
    public Result<Map<String, Object>> submitQuality(@PathVariable long id) {
        return Result.success(service.submitQuality(id));
    }
    @PostMapping("/{id}/complete") @RequirePermission(Permissions.WORKORDER_WRITE)
    public Result<Map<String, Object>> complete(@PathVariable long id, @RequestBody Map<String, Object> body) {
        return Result.success(service.complete(id, body));
    }
}
