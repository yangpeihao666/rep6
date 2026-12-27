package com.sky.mes.integration;

import com.sky.mes.service.IntegrationService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.stereotype.Component;

/**
 * Kafka 入站消费者（开关默认关，关时不装配）：recipe-events / requisition-events。
 * <p>
 * 八系统统一口径：ack-mode manual（application.yml
 * spring.kafka.listener.ack-mode=manual + 关自动提交），
 * 信封原文交 IntegrationService.handleEnvelope（顶层字段优先、
 * payload 旧位置兼容、先登记 eventId 幂等再处理）；
 * 处理成功/忽略/重复才 ack，解析失败已进异常队列同样 ack
 * 不堵分区，业务失败已标 FAILED 进异常队列自动退避重试后 ack
 * （不靠 Kafka 重投，避免毒丸堵分区；重试走异常队列调度）。
 */
@Slf4j
@Component
@ConditionalOnProperty(prefix = "sky.mes.kafka", name = "enabled", havingValue = "true")
public class MesEventConsumer {
    private final IntegrationService integration;
    public MesEventConsumer(IntegrationService integration) { this.integration = integration; }

    @KafkaListener(topics = "${sky.mes.kafka.recipe-topic:recipe-events}", groupId = "sky-mes")
    public void onRecipe(String message, Acknowledgment ack) { handle("recipe-events", message, ack); }

    @KafkaListener(topics = "${sky.mes.kafka.requisition-topic:requisition-events}", groupId = "sky-mes")
    public void onRequisition(String message, Acknowledgment ack) { handle("requisition-events", message, ack); }

    private void handle(String topic, String message, Acknowledgment ack) {
        try {
            integration.handleEnvelope(topic, message);
        } catch (RuntimeException e) {
            // 已进异常队列（解析失败/业务失败标 FAILED），ack 防毒丸堵分区
            log.warn("MES 事件处理失败已进异常队列 topic={} err={}", topic, e.getMessage());
        } finally {
            if (ack != null) ack.acknowledge();
        }
    }
}
