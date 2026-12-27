package com.sky.mes.service;

import com.alibaba.fastjson.JSON;
import com.sky.mes.common.R;
import com.sky.mes.config.MesProperties;
import com.sky.mes.mapper.MesMapper;
import org.springframework.stereotype.Service;

import java.util.Map;
import java.util.UUID;

/**
 * 生产事件 Outbox：业务事务内只落库（production-events），发布器异步发送。
 * Kafka 关闭时只落库不发送（演示/联调可查表），开启后由 OutboxPublisher 投递。
 * eventId 全局唯一，消费方按 eventId 幂等（ERP 入库/财务成本）。
 */
@Service
public class OutboxService {
    private final MesMapper mapper;
    private final MesProperties properties;
    public OutboxService(MesMapper mapper, MesProperties properties) {
        this.mapper = mapper; this.properties = properties;
    }
    public String publish(String eventType, String aggregateId, Map<String, Object> payload) {
        String eventId = UUID.randomUUID().toString();
        // 信封与四系统口径一致：contractVersion/occurredAt 必备，消费方按 eventId 幂等
        Map<String, Object> envelope = R.of("eventId", eventId, "eventType", eventType,
                "contractVersion", 1, "occurredAt", java.time.LocalDateTime.now().toString(),
                "source", "sky-mes", "aggregateId", aggregateId, "payload", payload);
        mapper.insertOutbox(R.of("id", mapper.nextId(), "eventId", eventId,
                "topic", properties.getKafka().getProductionTopic(), "eventType", eventType,
                "aggregateId", aggregateId, "payloadJson", JSON.toJSONString(envelope),
                "status", "PENDING", "attempts", 0));
        return eventId;
    }
}
