package com.sky.mes.controller;

import com.sky.mes.common.Permissions;
import com.sky.mes.common.RequirePermission;
import com.sky.mes.common.Result;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

import com.sky.mes.common.R;
import com.sky.mes.service.IntegrationService;
import com.sky.mes.service.OutboxService;

import java.util.Collections;

/** 集成模拟与异常队列（Kafka 关闭时用 simulate 走同一处理链联调）。 */
@RestController
@RequestMapping("/api/integration")
public class IntegrationController {
    private final IntegrationService service;
    private final OutboxService outbox;
    public IntegrationController(IntegrationService service, OutboxService outbox) {
        this.service = service; this.outbox = outbox;
    }
    @PostMapping("/simulate")
    @RequirePermission(Permissions.INTEGRATION_WRITE)
    @SuppressWarnings("unchecked")
    public Result<Map<String, Object>> simulate(@RequestBody Map<String, Object> body) {
        Object payload = body.get("payload");
        Map<String, Object> payloadMap = payload instanceof Map
                ? new java.util.LinkedHashMap<>((Map<String, Object>) payload)
                : new java.util.LinkedHashMap<>();
        // 信封顶层字段优先回填，模拟与 Kafka 原文消费同口径
        for (String key : new String[]{"eventId", "eventType", "contractVersion",
                "aggregateId", "aggregateVersion"}) {
            if (body.get(key) != null) payloadMap.put(key, body.get(key));
        }
        if (payloadMap.isEmpty() && body.get("eventType") == null) {
            payloadMap.putAll(body);
        }
        return Result.success(service.handle(R.str(body, "topic"),
                R.str(body, "eventType") != null ? R.str(body, "eventType")
                        : R.str(payloadMap, "eventType"), payloadMap));
    }
    @GetMapping("/exceptions")
    @RequirePermission(Permissions.INTEGRATION_READ)
    public Result<List<Map<String, Object>>> exceptions() { return Result.success(service.exceptions()); }
    @PostMapping("/exceptions/{id}/retry")
    @RequirePermission(Permissions.INTEGRATION_WRITE)
    public Result<Map<String, Object>> retry(@PathVariable long id) { return Result.success(service.retry(id)); }
    /** Outbox 积压/死信与异常队列健康计数。 */
    @GetMapping("/health")
    @RequirePermission(Permissions.INTEGRATION_READ)
    public Result<Map<String, Object>> health() { return Result.success(outbox.health()); }
    /** Outbox 死信重放：改回待发送由发布器补发。 */
    @PostMapping("/outbox/{eventId}/replay")
    @RequirePermission(Permissions.INTEGRATION_WRITE)
    public Result<Map<String, Object>> replayOutbox(@PathVariable String eventId) {
        return Result.success(R.of("eventId", eventId, "replayed", outbox.replayDead(eventId)));
    }
}
