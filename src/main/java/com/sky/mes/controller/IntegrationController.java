package com.sky.mes.controller;

import com.sky.mes.common.Permissions;
import com.sky.mes.common.RequirePermission;
import com.sky.mes.common.Result;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

import com.sky.mes.common.R;
import com.sky.mes.service.IntegrationService;

import java.util.Collections;

/** 集成模拟与异常队列（Kafka 关闭时用 simulate 走同一处理链联调）。 */
@RestController
@RequestMapping("/api/integration")
public class IntegrationController {
    private final IntegrationService service;
    public IntegrationController(IntegrationService service) { this.service = service; }
    @PostMapping("/simulate")
    @RequirePermission(Permissions.INTEGRATION_WRITE)
    @SuppressWarnings("unchecked")
    public Result<Map<String, Object>> simulate(@RequestBody Map<String, Object> body) {
        Object payload = body.get("payload");
        Map<String, Object> payloadMap = payload instanceof Map
                ? (Map<String, Object>) payload : Collections.emptyMap();
        return Result.success(service.handle(R.str(body, "topic"), R.str(body, "eventType"), payloadMap));
    }
    @GetMapping("/exceptions")
    @RequirePermission(Permissions.INTEGRATION_READ)
    public Result<List<Map<String, Object>>> exceptions() { return Result.success(service.exceptions()); }
    @PostMapping("/exceptions/{id}/retry")
    @RequirePermission(Permissions.INTEGRATION_WRITE)
    public Result<Map<String, Object>> retry(@PathVariable long id) { return Result.success(service.retry(id)); }
}
