package com.sky.mes.controller;

import com.sky.mes.common.Permissions;
import com.sky.mes.common.RequirePermission;
import com.sky.mes.common.Result;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

import com.sky.mes.service.TraceService;

/** 批次追溯与正向召回。 */
@RestController
@RequestMapping("/api/trace")
public class TraceController {
    private final TraceService service;
    public TraceController(TraceService service) { this.service = service; }
    @GetMapping("/batch/{batchNo}")
    @RequirePermission(Permissions.TRACE_READ)
    public Result<Map<String, Object>> batch(@PathVariable String batchNo) {
        return Result.success(service.traceBatch(batchNo));
    }
    @GetMapping("/recall")
    @RequirePermission(Permissions.TRACE_READ)
    public Result<Map<String, Object>> recall(@RequestParam String batchNo) {
        return Result.success(service.recall(batchNo));
    }
}
