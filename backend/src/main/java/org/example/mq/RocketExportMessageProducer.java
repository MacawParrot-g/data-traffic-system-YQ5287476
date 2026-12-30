package org.example.mq;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.rocketmq.client.producer.DefaultMQProducer;
import org.apache.rocketmq.client.producer.SendResult;
import org.apache.rocketmq.client.producer.SendStatus;
import org.apache.rocketmq.common.message.Message;
import org.example.config.RocketMQConfig;
import org.example.entity.ExportMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * RocketMQ 版导出消息生产者（第三步批次2）。仅在 provider=rocketmq 时装配，
 * 实现 ExportMessageSender，与 RabbitMQ 的 ExportMessageProducer 互斥。
 */
@Component
@ConditionalOnProperty(name = "tds.mq.provider", havingValue = "rocketmq")
public class RocketExportMessageProducer implements ExportMessageSender {

    private static final Logger log = LoggerFactory.getLogger(RocketExportMessageProducer.class);

    @Autowired
    private DefaultMQProducer tdsRocketProducer;

    @Autowired
    private ObjectMapper objectMapper;

    @Override
    public boolean sendExportMessage(ExportMessage message) {
        try {
            byte[] body = objectMapper.writeValueAsBytes(message);
            SendResult result = tdsRocketProducer.send(new Message(RocketMQConfig.TOPIC_EXPORT, body));
            if (result != null && result.getSendStatus() == SendStatus.SEND_OK) {
                log.info("导出消息已投递至RocketMQ, 用户: {}, 文件: {}, msgId: {}",
                        message.getRecorder(), message.getFileName(), result.getMsgId());
                return true;
            }
            log.error("RocketMQ导出投递状态异常, 用户: {}, status: {}",
                    message.getRecorder(), result != null ? result.getSendStatus() : "null");
            return false;
        } catch (Exception e) {
            log.error("❌ RocketMQ导出消息投递失败, 用户: {}, 原因: {}", message.getRecorder(), e.getMessage());
            return false;
        }
    }
}
