package org.example.config;

import org.apache.rocketmq.client.producer.DefaultMQProducer;
import org.apache.rocketmq.tools.admin.DefaultMQAdminExt;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * RocketMQ 迁移配置（第一步只覆盖 record INSERT 链路）。
 *
 * 设计要点：
 * 1) 全程用原生 rocketmq-client / rocketmq-tools，不引 rocketmq-spring-boot-starter，
 *    规避其 autoconfig 与 Spring Boot 3.2 的兼容不确定性，也让 @ConditionalOnProperty
 *    能干净地做到"provider 二选一、同一时刻只装配一套 MQ 的生产/消费 Bean"。
 * 2) 本类所有 Bean 仅在 tds.mq.provider=rocketmq 时创建；默认 rabbitmq 时整个类不生效，
 *    对迁移前的行为零影响。
 * 3) Topic / 消费组常量集中在此，第三步扩展 update/delete/export/audit 时按同一命名补齐。
 */
@Configuration
@ConditionalOnProperty(name = "tds.mq.provider", havingValue = "rocketmq")
public class RocketMQConfig {

    private static final Logger log = LoggerFactory.getLogger(RocketMQConfig.class);

    // ===== Topic / 消费组 / 生产者组命名（与 RabbitMQ 侧的 5 类消息一一对应） =====
    public static final String TOPIC_RECORD_INSERT = "TDM_RECORD_INSERT";
    public static final String GID_RECORD_INSERT   = "GID_TDM_RECORD_INSERT";
    public static final String PID_TDM_BACKEND     = "PID_TDM_BACKEND";

    // 第三步批次1：update / delete
    public static final String TOPIC_RECORD_UPDATE = "TDM_RECORD_UPDATE";
    public static final String GID_RECORD_UPDATE   = "GID_TDM_RECORD_UPDATE";
    public static final String TOPIC_RECORD_DELETE = "TDM_RECORD_DELETE";
    public static final String GID_RECORD_DELETE   = "GID_TDM_RECORD_DELETE";

    // 第三步批次2：export / audit
    public static final String TOPIC_EXPORT = "TDM_EXPORT";
    public static final String GID_EXPORT   = "GID_TDM_EXPORT";
    public static final String TOPIC_AUDIT  = "TDM_AUDIT";
    public static final String GID_AUDIT    = "GID_TDM_AUDIT";

    // 死信监听消费组（RocketMQ 自动为每个消费组生成 %DLQ%GID_xxx 死信 Topic）
    public static final String GID_DLQ_INSERT = "GID_TDM_DLQ_INSERT";
    public static final String GID_DLQ_UPDATE = "GID_TDM_DLQ_UPDATE";
    public static final String GID_DLQ_DELETE = "GID_TDM_DLQ_DELETE";
    public static final String GID_DLQ_EXPORT = "GID_TDM_DLQ_EXPORT";
    public static final String GID_DLQ_AUDIT  = "GID_TDM_DLQ_AUDIT";

    /** RocketMQ 死信 Topic 命名规则：%DLQ% + 消费组名（broker 内置，替代 RabbitMQ 手工 DLX/DLQ） */
    public static String dlqTopicOf(String consumerGroup) {
        return "%DLQ%" + consumerGroup;
    }

    @Value("${rocketmq.name-server}")
    private String nameServer;

    /**
     * 生产者。start() 是异步建连，即使此刻 namesrv 短暂不可达也不会在启动期抛致命异常，
     * 具体可用性由 DatabaseServiceImpl 侧的 rocketAvailable + 发送结果运行时判定并降级到 MySQL 直连。
     */
    @Bean(destroyMethod = "shutdown")
    public DefaultMQProducer tdsRocketProducer() throws Exception {
        DefaultMQProducer producer = new DefaultMQProducer(PID_TDM_BACKEND);
        producer.setNamesrvAddr(nameServer);
        producer.setSendMsgTimeout(3000);
        producer.setRetryTimesWhenSendFailed(1);
        producer.setRetryTimesWhenSendAsyncFailed(1);
        producer.start();
        log.info("✅ RocketMQ 生产者已启动, group={}, nameServer={}", PID_TDM_BACKEND, nameServer);
        return producer;
    }

    /**
     * 管理端，供 MQMonitor 查询消费积压（diff）与死信 Topic 体量。
     * 仅 provider=rocketmq 时创建；启动失败不阻断（catch 后置空由监控层容错）。
     */
    @Bean(destroyMethod = "shutdown")
    public DefaultMQAdminExt tdsRocketAdmin() {
        DefaultMQAdminExt admin = new DefaultMQAdminExt(PID_TDM_BACKEND + "_ADMIN");
        admin.setNamesrvAddr(nameServer);
        try {
            admin.start();
            log.info("✅ RocketMQ 管理端已启动, nameServer={}", nameServer);
        } catch (Exception e) {
            log.warn("⚠️ RocketMQ 管理端启动失败（监控查询将降级为 unknown）: {}", e.getMessage());
        }
        return admin;
    }
}
