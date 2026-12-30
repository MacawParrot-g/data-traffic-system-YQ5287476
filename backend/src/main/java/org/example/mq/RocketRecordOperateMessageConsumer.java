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
import org.example.config.UserDataSourceContextHolder;
import org.example.entity.RecordDeleteMessage;
import org.example.entity.RecordUpdateMessage;
import org.example.mapper.GeneranMapper;
import org.example.service.HashCacheService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * RocketMQ 版 record UPDATE / DELETE 消费者（第三步批次1）。仅在 provider=rocketmq 时装配。
 * 一个 Bean 内管理两个 DefaultMQPushConsumer（分别订阅 UPDATE / DELETE Topic）。
 *
 * 语义映射同 INSERT：业务成功 CONSUME_SUCCESS；异常 RECONSUME_LATER（broker 内置重试后
 * 自动落 %DLQ%GID_TDM_RECORD_UPDATE / %DLQ%GID_TDM_RECORD_DELETE，替代手工 DLX/DLQ）。
 */
@Component
@ConditionalOnProperty(name = "tds.mq.provider", havingValue = "rocketmq")
public class RocketRecordOperateMessageConsumer {

    private static final Logger log = LoggerFactory.getLogger(RocketRecordOperateMessageConsumer.class);

    @Autowired
    private GeneranMapper generanMapper;

    @Autowired
    private HashCacheService hashCacheService;

    @Autowired
    private ObjectMapper objectMapper;

    @Value("${rocketmq.name-server}")
    private String nameServer;

    private DefaultMQPushConsumer updateConsumer;
    private DefaultMQPushConsumer deleteConsumer;

    @PostConstruct
    public void start() {
        startUpdateConsumer();
        startDeleteConsumer();
    }

    private void startUpdateConsumer() {
        try {
            updateConsumer = new DefaultMQPushConsumer(RocketMQConfig.GID_RECORD_UPDATE);
            updateConsumer.setNamesrvAddr(nameServer);
            updateConsumer.subscribe(RocketMQConfig.TOPIC_RECORD_UPDATE, "*");
            updateConsumer.setConsumeFromWhere(ConsumeFromWhere.CONSUME_FROM_LAST_OFFSET);
            updateConsumer.setConsumeThreadMin(2);
            updateConsumer.setConsumeThreadMax(4);
            updateConsumer.registerMessageListener((MessageListenerConcurrently) (msgs, context) -> {
                for (MessageExt me : msgs) {
                    try {
                        RecordUpdateMessage message =
                                objectMapper.readValue(me.getBody(), RecordUpdateMessage.class);
                        if (message.getUsername() != null && !message.getUsername().isEmpty()) {
                            UserDataSourceContextHolder.set(message.getUsername());
                        }
                        generanMapper.updateRecord(message.getRecord());
                        log.info("RocketMQ异步更新成功, URL: {}, user: {}",
                                message.getRecord().getUrl(), message.getUsername());
                    } catch (Exception e) {
                        log.error("RocketMQ消费更新失败, msgId: {}, 原因: {}", me.getMsgId(), e.getMessage());
                        return ConsumeConcurrentlyStatus.RECONSUME_LATER;
                    } finally {
                        UserDataSourceContextHolder.clear();
                    }
                }
                return ConsumeConcurrentlyStatus.CONSUME_SUCCESS;
            });
            updateConsumer.start();
            log.info("✅ RocketMQ UPDATE 消费者已启动, topic={}, group={}",
                    RocketMQConfig.TOPIC_RECORD_UPDATE, RocketMQConfig.GID_RECORD_UPDATE);
        } catch (Exception e) {
            log.error("❌ RocketMQ UPDATE 消费者启动失败: {}", e.getMessage(), e);
        }
    }

    private void startDeleteConsumer() {
        try {
            deleteConsumer = new DefaultMQPushConsumer(RocketMQConfig.GID_RECORD_DELETE);
            deleteConsumer.setNamesrvAddr(nameServer);
            deleteConsumer.subscribe(RocketMQConfig.TOPIC_RECORD_DELETE, "*");
            deleteConsumer.setConsumeFromWhere(ConsumeFromWhere.CONSUME_FROM_LAST_OFFSET);
            deleteConsumer.setConsumeThreadMin(2);
            deleteConsumer.setConsumeThreadMax(4);
            deleteConsumer.registerMessageListener((MessageListenerConcurrently) (msgs, context) -> {
                for (MessageExt me : msgs) {
                    try {
                        RecordDeleteMessage message =
                                objectMapper.readValue(me.getBody(), RecordDeleteMessage.class);
                        if (message.getUsername() != null && !message.getUsername().isEmpty()) {
                            UserDataSourceContextHolder.set(message.getUsername());
                        }
                        generanMapper.deleteByHash(message.getHash());
                        hashCacheService.remove(message.getHash());
                        log.info("RocketMQ异步删除成功, hash: {}, user: {}",
                                message.getHash(), message.getUsername());
                    } catch (Exception e) {
                        log.error("RocketMQ消费删除失败, msgId: {}, 原因: {}", me.getMsgId(), e.getMessage());
                        return ConsumeConcurrentlyStatus.RECONSUME_LATER;
                    } finally {
                        UserDataSourceContextHolder.clear();
                    }
                }
                return ConsumeConcurrentlyStatus.CONSUME_SUCCESS;
            });
            deleteConsumer.start();
            log.info("✅ RocketMQ DELETE 消费者已启动, topic={}, group={}",
                    RocketMQConfig.TOPIC_RECORD_DELETE, RocketMQConfig.GID_RECORD_DELETE);
        } catch (Exception e) {
            log.error("❌ RocketMQ DELETE 消费者启动失败: {}", e.getMessage(), e);
        }
    }

    @PreDestroy
    public void shutdown() {
        if (updateConsumer != null) {
            updateConsumer.shutdown();
        }
        if (deleteConsumer != null) {
            deleteConsumer.shutdown();
        }
        log.info("RocketMQ UPDATE/DELETE 消费者已关闭");
    }
}
