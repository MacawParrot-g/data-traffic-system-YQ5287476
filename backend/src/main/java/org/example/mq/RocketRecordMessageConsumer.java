package org.example.mq;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.apache.rocketmq.client.consumer.DefaultMQPushConsumer;
import org.apache.rocketmq.client.consumer.listener.ConsumeConcurrentlyStatus;
import org.apache.rocketmq.client.consumer.listener.MessageListenerConcurrently;
import org.apache.rocketmq.common.consumer.ConsumeFromWhere;
import org.apache.rocketmq.common.message.MessageExt;
import org.example.config.UserDataSourceContextHolder;
import org.example.config.RocketMQConfig;
import org.example.entity.RecordInsertMessage;
import org.example.mapper.GeneranMapper;
import org.example.service.HashCacheService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * RocketMQ 版 record INSERT 消费者。仅在 tds.mq.provider=rocketmq 时装配。
 *
 * 与原 RabbitMQ 消费者的语义映射：
 * - 业务成功 → CONSUME_SUCCESS（等价 basicAck）
 * - 业务异常 → RECONSUME_LATER（broker 按内置策略重试，默认 16 次；仍失败则自动投到死信
 *   Topic %DLQ%GID_TDM_RECORD_INSERT，替代原来手工搭建的 DLX/DLQ）。
 *   注意：这里比 Rabbit 版更优——原来 basicNack(requeue=false) 是直接进死信不重试，
 *   RocketMQ 会先重试应对瞬时故障（如 DB 抖动），最后才落死信。
 *
 * 多租户数据源：消费线程与 HTTP 线程不同，需从消息体里的 username 重新绑定 UserDataSourceContextHolder。
 */
@Component
@ConditionalOnProperty(name = "tds.mq.provider", havingValue = "rocketmq")
public class RocketRecordMessageConsumer {

    private static final Logger log = LoggerFactory.getLogger(RocketRecordMessageConsumer.class);

    @Autowired
    private GeneranMapper generanMapper;

    @Autowired
    private HashCacheService hashCacheService;

    @Autowired
    private ObjectMapper objectMapper;

    @Value("${rocketmq.name-server}")
    private String nameServer;

    private DefaultMQPushConsumer consumer;

    @PostConstruct
    public void start() {
        try {
            consumer = new DefaultMQPushConsumer(RocketMQConfig.GID_RECORD_INSERT);
            consumer.setNamesrvAddr(nameServer);
            consumer.subscribe(RocketMQConfig.TOPIC_RECORD_INSERT, "*");
            consumer.setConsumeFromWhere(ConsumeFromWhere.CONSUME_FROM_LAST_OFFSET);
            consumer.setConsumeThreadMin(3);
            consumer.setConsumeThreadMax(8);
            consumer.registerMessageListener((MessageListenerConcurrently) (msgs, context) -> {
                for (MessageExt me : msgs) {
                    try {
                        RecordInsertMessage message =
                                objectMapper.readValue(me.getBody(), RecordInsertMessage.class);
                        if (message.getUsername() != null && !message.getUsername().isEmpty()) {
                            UserDataSourceContextHolder.set(message.getUsername());
                        }
                        generanMapper.insertRecord(message.getRecord());
                        if (message.getRecord().getHash() != null) {
                            hashCacheService.save(message.getRecord().getHash());
                        }
                        log.info("RocketMQ异步入库成功, hash: {}, user: {}",
                                message.getRecord().getHash(), message.getUsername());
                    } catch (Exception e) {
                        log.error("RocketMQ消费入库失败, msgId: {}, 原因: {}",
                                me.getMsgId(), e.getMessage());
                        return ConsumeConcurrentlyStatus.RECONSUME_LATER;
                    } finally {
                        UserDataSourceContextHolder.clear();
                    }
                }
                return ConsumeConcurrentlyStatus.CONSUME_SUCCESS;
            });
            consumer.start();
            log.info("✅ RocketMQ INSERT 消费者已启动, topic={}, group={}",
                    RocketMQConfig.TOPIC_RECORD_INSERT, RocketMQConfig.GID_RECORD_INSERT);
        } catch (Exception e) {
            log.error("❌ RocketMQ INSERT 消费者启动失败: {}", e.getMessage(), e);
        }
    }

    @PreDestroy
    public void shutdown() {
        if (consumer != null) {
            consumer.shutdown();
            log.info("RocketMQ INSERT 消费者已关闭");
        }
    }
}
