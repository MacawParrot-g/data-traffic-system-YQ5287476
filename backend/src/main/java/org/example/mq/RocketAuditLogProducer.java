package org.example.mq;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.rocketmq.client.producer.DefaultMQProducer;
import org.apache.rocketmq.client.producer.SendResult;
import org.apache.rocketmq.client.producer.SendStatus;
import org.apache.rocketmq.common.message.Message;
import org.example.config.RocketMQConfig;
import org.example.entity.AuditLog;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

/**
 * RocketMQ 版审计日志生产者（第三步批次2）。仅在 provider=rocketmq 时装配，
 * 实现 AuditLogSender，与 RabbitMQ 的 AuditLogMessageProducer 互斥。
 * 返回 false 时调用方（AuditLogServiceImpl）降级为 MySQL 直连入库。
 */
@Component
@ConditionalOnProperty(name = "tds.mq.provider", havingValue = "rocketmq")
public class RocketAuditLogProducer implements AuditLogSender {

    private static final Logger log = LoggerFactory.getLogger(RocketAuditLogProducer.class);

    @Autowired
    private DefaultMQProducer tdsRocketProducer;

    @Autowired
    private ObjectMapper objectMapper;

    @Override
    public boolean sendAuditLog(AuditLog auditLog) {
        try {
            byte[] body = objectMapper.writeValueAsBytes(auditLog);
            SendResult result = tdsRocketProducer.send(new Message(RocketMQConfig.TOPIC_AUDIT, body));
            if (result != null && result.getSendStatus() == SendStatus.SEND_OK) {
                log.debug("审计日志已投递至RocketMQ, 操作人: {}, 动作: {}",
                        auditLog.getOperator(), auditLog.getAction());
                return true;
            }
            log.warn("RocketMQ审计投递状态异常, status: {}",
                    result != null ? result.getSendStatus() : "null");
            return false;
        } catch (Exception e) {
            log.warn("⚠️ RocketMQ审计日志投递失败: {}", e.getMessage());
            return false;
        }
    }
}
