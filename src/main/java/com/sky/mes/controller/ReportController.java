package com.sky.mes.controller;

import com.sky.mes.common.Permissions;
import com.sky.mes.common.RequirePermission;
import com.sky.mes.common.Result;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

import com.sky.mes.service.ReportService;

/** 报表：成本对照 / OEE / 班组。 */
@RestController
@RequestMapping("/api/reports")
public class ReportController {
    private final ReportService service;
    public ReportController(ReportService service) { this.service = service; }
    @GetMapping("/cost") @RequirePermission(Permissions.REPORT_READ)
    public Result<List<Map<String, Object>>> cost() { return Result.success(service.costReport()); }
    @GetMapping("/oee") @RequirePermission(Permissions.REPORT_READ)
    public Result<List<Map<String, Object>>> oee() { return Result.success(service.oeeReport()); }
    @GetMapping("/team") @RequirePermission(Permissions.REPORT_READ)
    public Result<List<Map<String, Object>>> team() { return Result.success(service.teamReport()); }
}
