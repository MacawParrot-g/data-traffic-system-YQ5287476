package org.example.mq;

import com.rabbitmq.client.Channel;
import org.example.config.RabbitMQConfig;
import org.example.entity.ExportMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.support.AmqpHeaders;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;

import java.io.IOException;

@Component
@ConditionalOnProperty(name = "tds.mq.provider", havingValue = "rabbitmq", matchIfMissing = true)
public class ExportMessageConsumer {

    private static final Logger log = LoggerFactory.getLogger(ExportMessageConsumer.class);

    @Autowired
    private ExportTaskHandler exportTaskHandler;

    @RabbitListener(queues = RabbitMQConfig.EXPORT_QUEUE)
    public void handleExportMessage(
            @Payload ExportMessage message,
            Channel channel,
            @Header(AmqpHeaders.DELIVERY_TAG) long deliveryTag) throws IOException {
        try {
            exportTaskHandler.handle(message);
            channel.basicAck(deliveryTag, false);
        } catch (Exception e) {
            log.error("❌ 导出文件生成失败, 用户: {}, 原因: {}", message.getRecorder(), e.getMessage());
            channel.basicNack(deliveryTag, false, false);
        }
    }
}
