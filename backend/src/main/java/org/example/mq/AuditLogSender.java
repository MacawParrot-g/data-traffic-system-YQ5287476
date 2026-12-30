package org.example.mq;

import org.example.entity.AuditLog;

/**
 * 审计日志发送抽象（第三步批次2）。RabbitMQ 与 RocketMQ 各一个实现，
 * 由 tds.mq.provider 二选一装配，调用方（AuditLogServiceImpl）只依赖本接口，
 * 切换 MQ 无需改业务代码。语义与原 AuditLogMessageProducer.sendAuditLog 保持一致：
 * 返回 true 表示已成功投递 MQ，false 时调用方降级为 MySQL 直连入库。
 */
public interface AuditLogSender {
    boolean sendAuditLog(AuditLog auditLog);
}
