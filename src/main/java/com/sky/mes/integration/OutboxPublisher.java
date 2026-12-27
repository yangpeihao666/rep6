package com.sky.mes.integration;

import com.sky.mes.common.R;
import com.sky.mes.config.MesProperties;
import com.sky.mes.mapper.MesMapper;
import com.sky.mes.service.IntegrationService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * Outbox 发布器 + 异常自动重试调度（八系统统一 Kafka 口径）。
 * <p>
 * 发布：定时扫到期 PENDING（批量上限封顶）投递 production-events，
 * 同步等 broker 确认才标 SENT；失败 attempts+1 指数退避封顶
 * 300 秒，达上限转 DEAD 死信保留可查可重放，不无限重试堵队列。
 * Kafka 关闭（默认）只落库不发送、不改状态。
 * 异常重试：定时扫到期 OPEN 异常自动重放（退避在异常行
 * next_retry_at，达上限转 DEAD），与 Kafka 开关无关——
 * 模拟入口产生的异常同样自动重试。
 */
@Slf4j
@Component
public class OutboxPublisher {
    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    /** 发布批量上限封顶，配置写大也不一轮全量发送。 */
    static final int MAX_BATCH = 100;
    /** 单条最大发送尝试，达上限转死信。 */
    static final int MAX_ATTEMPTS = 10;
    private final MesMapper mapper;
    private final MesProperties properties;
    private final ObjectProvider<KafkaTemplate<String, String>> kafkaTemplate;
    private final IntegrationService integration;
    public OutboxPublisher(MesMapper mapper, MesProperties properties,
                           ObjectProvider<KafkaTemplate<String, String>> kafkaTemplate,
                           IntegrationService integration) {
        this.mapper = mapper; this.properties = properties;
        this.kafkaTemplate = kafkaTemplate; this.integration = integration;
    }

    @Scheduled(fixedDelay = 10000)
    public void publishPending() {
        if (!properties.getKafka().isEnabled()) return;
        KafkaTemplate<String, String> template = kafkaTemplate.getIfAvailable();
        if (template == null) return;
        int batch = Math.max(1, Math.min(MAX_BATCH,
                properties.getKafka().getPublisherBatchSize()));
        for (Map<String, Object> row : mapper.dueOutbox(
                LocalDateTime.now().format(TS), batch)) {
            Map<String, Object> upd = new LinkedHashMap<>(row);
            try {
                template.send(R.str(row, "topic"), R.str(row, "aggregateId"),
                        R.str(row, "payloadJson")).get(10, TimeUnit.SECONDS);
                upd.put("status", "SENT");
                upd.put("sentAt", LocalDateTime.now().format(TS));
                upd.put("nextAttemptAt", null);
                upd.put("lastError", null);
            } catch (Exception e) {
                int attempts = R.int0(row, "attempts") + 1;
                boolean dead = attempts >= MAX_ATTEMPTS;
                log.warn("Outbox 投递失败 eventId={} attempts={} dead={} err={}",
                        R.str(row, "eventId"), attempts, dead, e.getMessage());
                upd.put("attempts", attempts);
                upd.put("status", dead ? "DEAD" : "PENDING");
                upd.put("nextAttemptAt", dead ? null : LocalDateTime.now()
                        .plusSeconds(backoffSeconds(attempts)).format(TS));
                upd.put("lastError", truncate(e.getMessage()));
            }
            mapper.updateOutbox(upd);
        }
    }

    /** 异常队列自动重试：到期 OPEN 逐条重放，单条失败不拖垮整批。 */
    @Scheduled(fixedDelay = 30000)
    public void retryExceptions() {
        try {
            int attempted = integration.retryDueExceptions(MAX_BATCH);
            if (attempted > 0) {
                log.info("异常队列自动重试本轮尝试 {} 条", attempted);
            }
        } catch (RuntimeException e) {
            log.warn("异常队列自动重试调度失败 err={}", e.getMessage());
        }
    }

    /** 指数退避封顶 300 秒。 */
    static long backoffSeconds(int attempts) {
        return Math.min(300L, 1L << Math.min(Math.max(attempts, 0), 8));
    }

    private String truncate(String message) {
        if (message == null) return "未知错误";
        return message.length() > 500 ? message.substring(0, 500) : message;
    }
}
