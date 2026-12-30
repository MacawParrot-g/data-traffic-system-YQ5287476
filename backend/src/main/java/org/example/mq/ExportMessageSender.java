package org.example.mq;

import org.example.entity.ExportMessage;

/**
 * 导出消息发送抽象。RabbitMQ 与 RocketMQ 各一个实现，由 tds.mq.provider 二选一装配，
 * 调用方（ExportServiceImpl）只依赖本接口，切换 MQ 无需改业务代码。
 */
public interface ExportMessageSender {
    boolean sendExportMessage(ExportMessage message);
}
