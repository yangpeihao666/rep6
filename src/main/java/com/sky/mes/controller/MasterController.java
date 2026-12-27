package com.sky.mes.controller;

import com.sky.mes.common.Permissions;
import com.sky.mes.common.RequirePermission;
import com.sky.mes.common.Result;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

import com.sky.mes.service.MasterService;

/** 主数据 CRUD：lines|workstations|equipment|shifts|processes（process 含 steps[]）。 */
@RestController
@RequestMapping("/api/master")
public class MasterController {
    private final MasterService service;
    public MasterController(MasterService service) { this.service = service; }
    @GetMapping("/{resource}")
    @RequirePermission(Permissions.MASTER_READ)
    public Result<List<Map<String, Object>>> list(@PathVariable String resource) {
        return Result.success(service.list(resource));
    }
    @PostMapping("/{resource}")
    @RequirePermission(Permissions.MASTER_WRITE)
    public Result<Map<String, Object>> create(@PathVariable String resource,
                                              @RequestBody Map<String, Object> body) {
        return Result.success(service.create(resource, body));
    }
    @PutMapping("/{resource}")
    @RequirePermission(Permissions.MASTER_WRITE)
    public Result<Map<String, Object>> update(@PathVariable String resource,
                                              @RequestBody Map<String, Object> body) {
        return Result.success(service.update(resource, body));
    }
}
