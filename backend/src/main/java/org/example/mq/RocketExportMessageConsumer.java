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
import org.example.entity.ExportMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * RocketMQ 版导出消费者（第三步批次2）。仅在 provider=rocketmq 时装配。
 *
 * 复用 ExportTaskHandler 承载真正的导出业务（与原 RabbitMQ 消费者同一套逻辑，行为一致）：
 * - 成功 → CONSUME_SUCCESS（等价 basicAck）
 * - 失败 → RECONSUME_LATER（broker 内置重试后自动落死信 %DLQ%GID_TDM_EXPORT）。
 *
 * 说明：导出走的是默认数据源（与原 RabbitMQ 消费者一致，未绑定 UserDataSourceContextHolder），
 * 因此这里同样不做上下文切换，保持迁移前后行为对齐。
 */
@Component
@ConditionalOnProperty(name = "tds.mq.provider", havingValue = "rocketmq")
public class RocketExportMessageConsumer {

    private static final Logger log = LoggerFactory.getLogger(RocketExportMessageConsumer.class);

    @Autowired
    private ExportTaskHandler exportTaskHandler;

    @Autowired
    private ObjectMapper objectMapper;

    @Value("${rocketmq.name-server}")
    private String nameServer;

    private DefaultMQPushConsumer consumer;

    @PostConstruct
    public void start() {
        try {
            consumer = new DefaultMQPushConsumer(RocketMQConfig.GID_EXPORT);
            consumer.setNamesrvAddr(nameServer);
            consumer.subscribe(RocketMQConfig.TOPIC_EXPORT, "*");
            consumer.setConsumeFromWhere(ConsumeFromWhere.CONSUME_FROM_LAST_OFFSET);
            consumer.setConsumeThreadMin(2);
            consumer.setConsumeThreadMax(4);
            consumer.registerMessageListener((MessageListenerConcurrently) (msgs, context) -> {
                for (MessageExt me : msgs) {
                    try {
                        ExportMessage message =
                                objectMapper.readValue(me.getBody(), ExportMessage.class);
                        exportTaskHandler.handle(message);
                        log.info("RocketMQ导出任务处理成功, 用户: {}, 文件: {}",
                                message.getRecorder(), message.getFileName());
                    } catch (Exception e) {
                        log.error("RocketMQ导出处理失败, msgId: {}, 原因: {}",
                                me.getMsgId(), e.getMessage());
                        return ConsumeConcurrentlyStatus.RECONSUME_LATER;
                    }
                }
                return ConsumeConcurrentlyStatus.CONSUME_SUCCESS;
            });
            consumer.start();
            log.info("✅ RocketMQ EXPORT 消费者已启动, topic={}, group={}",
                    RocketMQConfig.TOPIC_EXPORT, RocketMQConfig.GID_EXPORT);
        } catch (Exception e) {
            log.error("❌ RocketMQ EXPORT 消费者启动失败: {}", e.getMessage(), e);
        }
    }

    @PreDestroy
    public void shutdown() {
        if (consumer != null) {
            consumer.shutdown();
            log.info("RocketMQ EXPORT 消费者已关闭");
        }
    }
}
