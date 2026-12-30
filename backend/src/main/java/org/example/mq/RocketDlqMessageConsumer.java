package org.example.mq;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.apache.rocketmq.client.consumer.DefaultMQPushConsumer;
import org.apache.rocketmq.client.consumer.listener.ConsumeConcurrentlyStatus;
import org.apache.rocketmq.client.consumer.listener.MessageListenerConcurrently;
import org.apache.rocketmq.common.consumer.ConsumeFromWhere;
import org.apache.rocketmq.common.message.MessageExt;
import org.example.config.RocketMQConfig;
import org.example.service.NotificationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

/**
 * RocketMQ 版死信消费者（第三步批次2）。仅在 provider=rocketmq 时装配，
 * 与 RabbitMQ 的 DlqMessageConsumer 互斥。
 *
 * RocketMQ 中，消费组重试耗尽后消息会被 broker 自动投递到死信 Topic "%DLQ%{消费组名}"。
 * 本类用五个独立消费组（GID_TDM_DLQ_*）分别订阅五类业务死信 Topic，把死信明细落到 Redis
 * （键 mq:dlq:records:{type}，最多 200 条、TTL 72h）并发 MQ_ALERT 通知，逻辑与 RabbitMQ 版对齐，
 * 供前端监控页展示与人工重试。注意：这里的消费组绝不能与被业务消费者的组同名，否则会与死信 Topic 冲突。
 */
@Component
@ConditionalOnProperty(name = "tds.mq.provider", havingValue = "rocketmq")
public class RocketDlqMessageConsumer {

    private static final Logger log = LoggerFactory.getLogger(RocketDlqMessageConsumer.class);
    private static final String DLQ_RECORDS_KEY_PREFIX = "mq:dlq:records:";
    private static final int DLQ_RECORDS_MAX_SIZE = 200;
    private static final long DLQ_RECORD_TTL_HOURS = 72;

    @Autowired
    private RedisTemplate<String, Object> redisTemplate;

    @Autowired
    private NotificationService notificationService;

    @Value("${rocketmq.name-server}")
    private String nameServer;

    private final List<DefaultMQPushConsumer> consumers = new ArrayList<>();

    @PostConstruct
    public void start() {
        // type -> 源业务消费组（据此推出 %DLQ% 死信 Topic），与 RabbitMQ 版三/五类队列一一对应
        registerDlq("insert", RocketMQConfig.GID_RECORD_INSERT, RocketMQConfig.GID_DLQ_INSERT);
        registerDlq("update", RocketMQConfig.GID_RECORD_UPDATE, RocketMQConfig.GID_DLQ_UPDATE);
        registerDlq("delete", RocketMQConfig.GID_RECORD_DELETE, RocketMQConfig.GID_DLQ_DELETE);
        registerDlq("export", RocketMQConfig.GID_EXPORT, RocketMQConfig.GID_DLQ_EXPORT);
        registerDlq("audit", RocketMQConfig.GID_AUDIT, RocketMQConfig.GID_DLQ_AUDIT);
    }

    private void registerDlq(String type, String sourceGroup, String dlqGroup) {
        String dlqTopic = RocketMQConfig.dlqTopicOf(sourceGroup);
        try {
            DefaultMQPushConsumer consumer = new DefaultMQPushConsumer(dlqGroup);
            consumer.setNamesrvAddr(nameServer);
            consumer.subscribe(dlqTopic, "*");
            // 死信可能早已存在，从头消费确保不漏
            consumer.setConsumeFromWhere(ConsumeFromWhere.CONSUME_FROM_FIRST_OFFSET);
            consumer.setConsumeThreadMin(1);
            consumer.setConsumeThreadMax(2);
            consumer.registerMessageListener((MessageListenerConcurrently) (msgs, context) -> {
                for (MessageExt me : msgs) {
                    processDlqMessage(type, dlqTopic, me);
                }
                return ConsumeConcurrentlyStatus.CONSUME_SUCCESS;
            });
            consumer.start();
            consumers.add(consumer);
            log.info("✅ RocketMQ 死信消费者已启动 [{}], topic={}, group={}", type, dlqTopic, dlqGroup);
        } catch (Exception e) {
            log.error("❌ RocketMQ 死信消费者启动失败 [{}]: {}", type, e.getMessage(), e);
        }
    }

    private void processDlqMessage(String type, String dlqTopic, MessageExt me) {
        String body = new String(me.getBody(), StandardCharsets.UTF_8);
        String now = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));

        log.error("🚨 RocketMQ 死信消息 [{}] Topic: {}, 时间: {}, 内容: {}", type, dlqTopic, now, body);

        Map<String, Object> record = new LinkedHashMap<>();
        record.put("type", type);
        record.put("queueName", dlqTopic);
        record.put("body", body);
        record.put("timestamp", now);
        record.put("msgId", me.getMsgId());
        // RocketMQ 用 reconsumeTimes 表达重试次数（对应 RabbitMQ x-death 头）
        record.put("failureCount", me.getReconsumeTimes());

        String redisKey = DLQ_RECORDS_KEY_PREFIX + type;
        try {
            redisTemplate.opsForList().leftPush(redisKey, record);
            redisTemplate.opsForList().trim(redisKey, 0, DLQ_RECORDS_MAX_SIZE - 1);
            redisTemplate.expire(redisKey, DLQ_RECORD_TTL_HOURS, TimeUnit.HOURS);
        } catch (Exception e) {
            log.warn("死信明细写入 Redis 失败: {}", e.getMessage());
        }

        try {
            notificationService.sendNotification(
                    "admin",
                    "MQ_ALERT",
                    "🚨 消息队列死信告警 [" + type.toUpperCase() + "]",
                    "Topic: " + dlqTopic + "\n时间: " + now + "\n内容: "
                            + body.substring(0, Math.min(body.length(), 200))
            );
        } catch (Exception e) {
            log.warn("死信告警通知发送失败: {}", e.getMessage());
        }
    }

    @PreDestroy
    public void shutdown() {
        for (DefaultMQPushConsumer c : consumers) {
            try {
                c.shutdown();
            } catch (Exception ignore) {
            }
        }
        log.info("RocketMQ 死信消费者已全部关闭");
    }
}
