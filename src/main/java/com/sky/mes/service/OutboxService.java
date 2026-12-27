package com.sky.mes.service;

import com.alibaba.fastjson.JSON;
import com.sky.mes.common.R;
import com.sky.mes.config.MesProperties;
import com.sky.mes.mapper.MesMapper;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * 生产事件 Outbox：业务事务内只落库（production-events），发布器异步发送。
 * Kafka 关闭时只落库不发送（演示/联调可查表），开启后由 OutboxPublisher 投递。
 * <p>
 * 八系统统一契约信封：顶层 eventId/contractVersion/eventType/
 * aggregateId/aggregateVersion/occurredAt/payload，payload 内同带
 * eventId/eventType/contractVersion 兼容旧消费位置。
 * aggregateId 为工单号（无工单号时回落 id 字符串），
 * aggregateVersion 为工单 version（状态流转递增）。
 * 发布失败退避封顶、达上限转 DEAD 死信、死信可重放（见发布器与健康端点）。
 */
@Service
public class OutboxService {
    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private final MesMapper mapper;
    private final MesProperties properties;
    public OutboxService(MesMapper mapper, MesProperties properties) {
        this.mapper = mapper; this.properties = properties;
    }

    public String publish(String eventType, String aggregateId, Map<String, Object> payload) {
        return publish(eventType, aggregateId, null, payload);
    }

    /** 带聚合版本发布：aggregateVersion 同工单递增，消费方可判乱序/过期。 */
    public String publish(String eventType, String aggregateId, Long aggregateVersion,
                          Map<String, Object> payload) {
        String eventId = UUID.randomUUID().toString();
        Map<String, Object> body = new LinkedHashMap<>();
        if (payload != null) body.putAll(payload);
        body.put("eventId", eventId);
        body.put("eventType", eventType);
        body.put("contractVersion", 1);
        Map<String, Object> envelope = new LinkedHashMap<>();
        envelope.put("eventId", eventId);
        envelope.put("contractVersion", 1);
        envelope.put("eventType", eventType);
        envelope.put("aggregateId", aggregateId);
        envelope.put("aggregateVersion", aggregateVersion);
        envelope.put("occurredAt", LocalDateTime.now().format(TS));
        envelope.put("source", "sky-mes");
        envelope.put("payload", body);
        mapper.insertOutbox(R.of("id", mapper.nextId(), "eventId", eventId,
                "topic", properties.getKafka().getProductionTopic(), "eventType", eventType,
                "aggregateId", aggregateId, "payloadJson", JSON.toJSONString(envelope),
                "status", "PENDING", "attempts", 0,
                "createdAt", LocalDateTime.now().format(TS)));
        return eventId;
    }

    /** 死信重放：DEAD 改回 PENDING 由发布器补发，eventId 不变消费端幂等。 */
    public boolean replayDead(String eventId) {
        return eventId != null && mapper.replayOutbox(eventId,
                LocalDateTime.now().format(TS)) > 0;
    }

    /** Outbox/异常健康计数：积压、死信、异常 OPEN/DEAD，供健康端点与待办暴露。 */
    public Map<String, Object> health() {
        return R.of("outboxPending", mapper.countOutboxByStatus("PENDING"),
                "outboxDead", mapper.countOutboxByStatus("DEAD"),
                "outboxSent", mapper.countOutboxByStatus("SENT"),
                "exceptionOpen", mapper.countExceptionByStatus("OPEN"),
                "exceptionDead", mapper.countExceptionByStatus("DEAD"),
                "kafkaEnabled", properties.getKafka().isEnabled());
    }
}
