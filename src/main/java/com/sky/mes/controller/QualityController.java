package com.sky.mes.controller;

import com.sky.mes.common.Permissions;
import com.sky.mes.common.RequirePermission;
import com.sky.mes.common.Result;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

import com.sky.mes.service.QualityService;

/** 质检列表/判定 + 留样。 */
@RestController
@RequestMapping("/api/quality")
public class QualityController {
    private final QualityService service;
    public QualityController(QualityService service) { this.service = service; }
    @GetMapping
    @RequirePermission(Permissions.QUALITY_READ)
    public Result<List<Map<String, Object>>> list() { return Result.success(service.list()); }
    @PostMapping("/{id}/judge")
    @RequirePermission(Permissions.QUALITY_WRITE)
    public Result<Map<String, Object>> judge(@PathVariable long id, @RequestBody Map<String, Object> body) {
        return Result.success(service.judge(id, body));
    }
    @GetMapping("/samples")
    @RequirePermission(Permissions.QUALITY_READ)
    public Result<List<Map<String, Object>>> samples() { return Result.success(service.samples()); }
    @PostMapping("/samples")
    @RequirePermission(Permissions.QUALITY_WRITE)
    public Result<Map<String, Object>> createSample(@RequestBody Map<String, Object> body) {
        return Result.success(service.createSample(body));
    }
}
