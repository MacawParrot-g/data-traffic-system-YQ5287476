package org.example.mq;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.rocketmq.client.producer.DefaultMQProducer;
import org.apache.rocketmq.client.producer.SendResult;
import org.apache.rocketmq.client.producer.SendStatus;
import org.apache.rocketmq.common.message.Message;
import org.example.common.UserContext;
import org.example.config.RocketMQConfig;
import org.example.entity.RecordDeleteMessage;
import org.example.entity.RecordUpdateMessage;
import org.example.entity.TestStatic;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * RocketMQ 版 record UPDATE / DELETE 生产者（第三步批次1）。
 * 仅在 tds.mq.provider=rocketmq 时装配，与 RabbitMQ 的 RecordOperateMessageProducer 互斥。
 * 语义对齐原 Rabbit 版：成功 true / 失败 false（由 DatabaseServiceImpl 触发运行时降级）。
 */
@Component
@ConditionalOnProperty(name = "tds.mq.provider", havingValue = "rocketmq")
public class RocketRecordOperateMessageProducer {

    private static final Logger log = LoggerFactory.getLogger(RocketRecordOperateMessageProducer.class);

    @Autowired
    private DefaultMQProducer tdsRocketProducer;

    @Autowired
    private ObjectMapper objectMapper;

    public boolean sendUpdateMessage(TestStatic record) {
        try {
            String username = UserContext.getUsername();
            RecordUpdateMessage message = new RecordUpdateMessage(record, System.currentTimeMillis(), username);
            byte[] body = objectMapper.writeValueAsBytes(message);
            SendResult result = tdsRocketProducer.send(new Message(RocketMQConfig.TOPIC_RECORD_UPDATE, body));
            if (result != null && result.getSendStatus() == SendStatus.SEND_OK) {
                log.info("更新消息已投递至RocketMQ, URL: {}, user: {}, msgId: {}",
                        record.getUrl(), username, result.getMsgId());
                return true;
            }
            log.error("RocketMQ更新投递状态异常, URL: {}, status: {}",
                    record.getUrl(), result != null ? result.getSendStatus() : "null");
            return false;
        } catch (Exception e) {
            log.error("RocketMQ更新消息投递失败, URL: {}, 原因: {}", record.getUrl(), e.getMessage());
            return false;
        }
    }

    public boolean sendDeleteMessage(String hash) {
        try {
            String username = UserContext.getUsername();
            RecordDeleteMessage message = new RecordDeleteMessage(hash, System.currentTimeMillis(), username);
            byte[] body = objectMapper.writeValueAsBytes(message);
            SendResult result = tdsRocketProducer.send(new Message(RocketMQConfig.TOPIC_RECORD_DELETE, body));
            if (result != null && result.getSendStatus() == SendStatus.SEND_OK) {
                log.info("删除消息已投递至RocketMQ, hash: {}, user: {}, msgId: {}",
                        hash, username, result.getMsgId());
                return true;
            }
            log.error("RocketMQ删除投递状态异常, hash: {}, status: {}",
                    hash, result != null ? result.getSendStatus() : "null");
            return false;
        } catch (Exception e) {
            log.error("RocketMQ删除消息投递失败, hash: {}, 原因: {}", hash, e.getMessage());
            return false;
        }
    }
}
