package org.example.mq;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.rocketmq.client.producer.DefaultMQProducer;
import org.apache.rocketmq.client.producer.SendResult;
import org.apache.rocketmq.client.producer.SendStatus;
import org.apache.rocketmq.common.message.Message;
import org.example.common.UserContext;
import org.example.config.RocketMQConfig;
import org.example.entity.RecordInsertMessage;
import org.example.entity.TestStatic;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * RocketMQ 版 record INSERT 生产者。
 * 仅在 tds.mq.provider=rocketmq 时被装配；与 RabbitMQ 的 RecordMessageProducer 互斥共存，
 * 由 provider 开关决定同一时刻只有其一参与 INSERT 投递。
 *
 * 语义对齐原 Rabbit 版：成功返回 true（DatabaseServiceImpl 据此不再直连），
 * 任何异常/非 SEND_OK 返回 false（触发运行时降级为 MySQL 直连）。
 */
@Component
@ConditionalOnProperty(name = "tds.mq.provider", havingValue = "rocketmq")
public class RocketRecordMessageProducer {

    private static final Logger log = LoggerFactory.getLogger(RocketRecordMessageProducer.class);

    @Autowired
    private DefaultMQProducer tdsRocketProducer;

    @Autowired
    private ObjectMapper objectMapper;

    public boolean sendInsertMessage(TestStatic record) {
        try {
            String username = UserContext.getUsername();
            RecordInsertMessage message = new RecordInsertMessage(record, System.currentTimeMillis(), username);
            byte[] body = objectMapper.writeValueAsBytes(message);
            Message msg = new Message(RocketMQConfig.TOPIC_RECORD_INSERT, body);
            SendResult result = tdsRocketProducer.send(msg);
            if (result != null && result.getSendStatus() == SendStatus.SEND_OK) {
                log.info("入库消息已投递至RocketMQ, URL: {}, user: {}, msgId: {}",
                        record.getUrl(), username, result.getMsgId());
                return true;
            }
            log.error("RocketMQ投递状态异常, URL: {}, status: {}",
                    record.getUrl(), result != null ? result.getSendStatus() : "null");
            return false;
        } catch (Exception e) {
            log.error("RocketMQ消息投递失败, URL: {}, 原因: {}", record.getUrl(), e.getMessage());
            return false;
        }
    }
}
