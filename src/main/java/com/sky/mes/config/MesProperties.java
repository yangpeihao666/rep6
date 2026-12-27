package com.sky.mes.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

/** MES 自定义配置（application.yml 的 sky.mes.*），密钥只从环境变量注入。 */
@Data
@Component
@ConfigurationProperties(prefix = "sky.mes")
public class MesProperties {
    private Jwt jwt = new Jwt();
    private Oidc oidc = new Oidc();
    private Kafka kafka = new Kafka();
    private Cost cost = new Cost();
    private AdminBootstrap adminBootstrap = new AdminBootstrap();

    @Data public static class Jwt {
        private String secret;
        private long ttlMillis = 7200000L;
    }
    @Data public static class Oidc {
        /** 默认关：关时只认本地 JWT；开启后与本地账密并行。 */
        private boolean enabled = false;
        /** Keycloak issuer，例 http://localhost:8180/auth/realms/sky-group；开启时必填。 */
        private String issuerUri;
        private String jwksUri;
        private String clientId = "mes";
        /** 期望 aud；为空不校验，配 audience mapper 后再收紧。 */
        private String audience;
    }
    @Data public static class Kafka {
        /** 默认关：关时不装配消费者，Outbox 只落库不发送。 */
        private boolean enabled = false;
        private String recipeTopic = "recipe-events";
        private String requisitionTopic = "requisition-events";
        private String productionTopic = "production-events";
        /** Outbox 发布每批条数（发布器内封顶 100）。 */
        private int publisherBatchSize = 50;
    }
    @Data public static class Cost {
        /** 人工费率 元/小时。 */
        private BigDecimal laborRatePerHour = new BigDecimal("35");
        /** 制造费用分摊 元/件（预留分摊口径，可按产线细化）。 */
        private BigDecimal overheadPerUnit = new BigDecimal("0.5");
    }
    @Data public static class AdminBootstrap {
        private String username;
        private String password;
    }
}
