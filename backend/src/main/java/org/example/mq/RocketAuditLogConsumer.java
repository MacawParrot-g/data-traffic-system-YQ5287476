package org.example.mq;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.apache.rocketmq.client.consumer.DefaultMQPushConsumer;
import org.apache.rocketmq.client.consumer.listener.ConsumeConcurrentlyStatus;
import org.apache.rocketmq.client.consumer.listener.MessageListenerConcurrently;
import org.apache.rocketmq.common.consumer.ConsumeFromWhere;
import org.apache.rocketmq.common.message.MessageExt;
import org.example.config.RocketMQConfig;
import org.example.entity.AuditLog;
import org.example.mapper.AuditLogMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * RocketMQ 版审计日志消费者（第三步批次2）。仅在 provider=rocketmq 时装配。
 *
 * 原 RabbitMQ 消费者 basicNack(requeue=false) 直接落死信不重试；这里改为 RECONSUME_LATER，
 * 让 broker 先按内置策略重试（应对 DB 抖动等瞬时故障），最终失败才自动落死信
 * %DLQ%GID_TDM_AUDIT。审计日志写全局 audit_log 表，无需绑定租户数据源上下文（与原逻辑一致）。
 */
@Component
@ConditionalOnProperty(name = "tds.mq.provider", havingValue = "rocketmq")
public class RocketAuditLogConsumer {

    private static final Logger log = LoggerFactory.getLogger(RocketAuditLogConsumer.class);

    @Autowired
    private AuditLogMapper auditLogMapper;

    @Autowired
    private ObjectMapper objectMapper;

    @Value("${rocketmq.name-server}")
    private String nameServer;

    private DefaultMQPushConsumer consumer;

    @PostConstruct
    public void start() {
        try {
            consumer = new DefaultMQPushConsumer(RocketMQConfig.GID_AUDIT);
            consumer.setNamesrvAddr(nameServer);
            consumer.subscribe(RocketMQConfig.TOPIC_AUDIT, "*");
            consumer.setConsumeFromWhere(ConsumeFromWhere.CONSUME_FROM_LAST_OFFSET);
            consumer.setConsumeThreadMin(2);
            consumer.setConsumeThreadMax(4);
            consumer.registerMessageListener((MessageListenerConcurrently) (msgs, context) -> {
                for (MessageExt me : msgs) {
                    try {
                        AuditLog auditLog = objectMapper.readValue(me.getBody(), AuditLog.class);
                        auditLogMapper.insertAuditLog(auditLog);
                    } catch (Exception e) {
                        log.error("RocketMQ审计日志入库失败, msgId: {}, 原因: {}",
                                me.getMsgId(), e.getMessage());
                        return ConsumeConcurrentlyStatus.RECONSUME_LATER;
                    }
                }
                return ConsumeConcurrentlyStatus.CONSUME_SUCCESS;
            });
            consumer.start();
            log.info("✅ RocketMQ AUDIT 消费者已启动, topic={}, group={}",
                    RocketMQConfig.TOPIC_AUDIT, RocketMQConfig.GID_AUDIT);
        } catch (Exception e) {
            log.error("❌ RocketMQ AUDIT 消费者启动失败: {}", e.getMessage(), e);
        }
    }

    @PreDestroy
    public void shutdown() {
        if (consumer != null) {
            consumer.shutdown();
            log.info("RocketMQ AUDIT 消费者已关闭");
        }
    }
}
