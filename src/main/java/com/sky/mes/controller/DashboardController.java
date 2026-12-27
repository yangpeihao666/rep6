package com.sky.mes.controller;

import com.sky.mes.common.Permissions;
import com.sky.mes.common.RequirePermission;
import com.sky.mes.common.Result;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

import com.sky.mes.service.ReportService;

/** 生产看板 + 门户待办聚合。 */
@RestController
public class DashboardController {
    private final ReportService service;
    public DashboardController(ReportService service) { this.service = service; }
    @GetMapping("/api/dashboard")
    @RequirePermission(Permissions.DASHBOARD_READ)
    public Result<Map<String, Object>> dashboard() { return Result.success(service.dashboard()); }
    @GetMapping("/api/portal/todos")
    @RequirePermission(Permissions.DASHBOARD_READ)
    public Result<Map<String, Object>> portalTodos() { return Result.success(service.portalTodos()); }
}
