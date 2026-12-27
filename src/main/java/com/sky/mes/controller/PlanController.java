package com.sky.mes.controller;

import com.sky.mes.common.Permissions;
import com.sky.mes.common.RequirePermission;
import com.sky.mes.common.Result;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

import com.sky.mes.service.PlanService;

/** 生产计划：列表/详情/手工/生成建议/审批/下达拆批。 */
@RestController
@RequestMapping("/api/plans")
public class PlanController {
    private final PlanService service;
    public PlanController(PlanService service) { this.service = service; }
    @GetMapping
    @RequirePermission(Permissions.PLAN_READ)
    public Result<List<Map<String, Object>>> list() { return Result.success(service.list()); }
    @GetMapping("/{id}")
    @RequirePermission(Permissions.PLAN_READ)
    public Result<Map<String, Object>> detail(@PathVariable long id) { return Result.success(service.detail(id)); }
    @PostMapping
    @RequirePermission(Permissions.PLAN_WRITE)
    public Result<Map<String, Object>> create(@RequestBody Map<String, Object> body) {
        return Result.success(service.create(body));
    }
    @PostMapping("/generate")
    @RequirePermission(Permissions.PLAN_WRITE)
    public Result<List<Map<String, Object>>> generate(@RequestBody(required = false) Map<String, Object> body) {
        return Result.success(service.generate(body == null ? java.util.Collections.emptyMap() : body));
    }
    @PostMapping("/{id}/approve")
    @RequirePermission(Permissions.PLAN_APPROVE)
    public Result<Map<String, Object>> approve(@PathVariable long id) { return Result.success(service.approve(id)); }
    @PostMapping("/{id}/release")
    @RequirePermission(Permissions.PLAN_WRITE)
    public Result<Map<String, Object>> release(@PathVariable long id) { return Result.success(service.release(id)); }
}
