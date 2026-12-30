// 文件路径: src/main/java/org/example/service/impl/MQMonitorServiceImpl.java
package org.example.service.impl;

import org.apache.rocketmq.client.producer.DefaultMQProducer;
import org.apache.rocketmq.common.message.Message;
import org.apache.rocketmq.tools.admin.DefaultMQAdminExt;
import org.example.common.Result;
import org.example.config.RabbitMQConfig;
import org.example.config.RocketMQConfig;
import org.example.service.MQMonitorService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import java.nio.charset.StandardCharsets;
import java.util.*;

@Service
public class MQMonitorServiceImpl implements MQMonitorService {

    private static final Logger log = LoggerFactory.getLogger(MQMonitorServiceImpl.class);
    private static final String DLQ_RECORDS_KEY_PREFIX = "mq:dlq:records:";

    @Autowired
    private RabbitTemplate rabbitTemplate;

    @Autowired
    private RedisTemplate<String, Object> redisTemplate;

    @Autowired(required = false)
    private DefaultMQAdminExt tdsRocketAdmin;

    @Autowired(required = false)
    private DefaultMQProducer tdsRocketProducer;

    @Value("${tds.mq.provider:rabbitmq}")
    private String mqProvider;

    @Override
    public Result getQueueOverview() {
        try {
            boolean rocket = "rocketmq".equals(mqProvider);
            List<Map<String, Object>> queues = new ArrayList<>();
            if (rocket) {
                // INSERT/UPDATE/DELETE 走 RocketMQ：积压查消费组 diff
                queues.add(buildRocketQueueInfo("Insert 队列", RocketMQConfig.TOPIC_RECORD_INSERT, RocketMQConfig.GID_RECORD_INSERT, false));
                queues.add(buildRocketQueueInfo("Update 队列", RocketMQConfig.TOPIC_RECORD_UPDATE, RocketMQConfig.GID_RECORD_UPDATE, false));
                queues.add(buildRocketQueueInfo("Delete 队列", RocketMQConfig.TOPIC_RECORD_DELETE, RocketMQConfig.GID_RECORD_DELETE, false));
            } else {
                queues.add(buildQueueInfo("Insert 队列", RabbitMQConfig.RECORD_QUEUE, RabbitMQConfig.RECORD_EXCHANGE));
                queues.add(buildQueueInfo("Update 队列", RabbitMQConfig.UPDATE_QUEUE, RabbitMQConfig.UPDATE_EXCHANGE));
                queues.add(buildQueueInfo("Delete 队列", RabbitMQConfig.DELETE_QUEUE, RabbitMQConfig.DELETE_EXCHANGE));
            }
            // Export / Audit（批次2 已迁 RocketMQ，按 provider 分支）
            if (rocket) {
                queues.add(buildRocketQueueInfo("Export 队列", RocketMQConfig.TOPIC_EXPORT, RocketMQConfig.GID_EXPORT, false));
                queues.add(buildRocketQueueInfo("Audit 队列", RocketMQConfig.TOPIC_AUDIT, RocketMQConfig.GID_AUDIT, false));
            } else {
                queues.add(buildQueueInfo("Export 队列", RabbitMQConfig.EXPORT_QUEUE, RabbitMQConfig.EXPORT_EXCHANGE));
                queues.add(buildQueueInfo("Audit 队列", RabbitMQConfig.AUDIT_QUEUE, RabbitMQConfig.AUDIT_EXCHANGE));
            }
            if (rocket) {
                // 死信查 %DLQ%GID Topic 体量（broker 内置，替代手工 DLX/DLQ）
                queues.add(buildRocketQueueInfo("Insert DLQ", RocketMQConfig.dlqTopicOf(RocketMQConfig.GID_RECORD_INSERT), null, true));
                queues.add(buildRocketQueueInfo("Update DLQ", RocketMQConfig.dlqTopicOf(RocketMQConfig.GID_RECORD_UPDATE), null, true));
                queues.add(buildRocketQueueInfo("Delete DLQ", RocketMQConfig.dlqTopicOf(RocketMQConfig.GID_RECORD_DELETE), null, true));
                queues.add(buildRocketQueueInfo("Export DLQ", RocketMQConfig.dlqTopicOf(RocketMQConfig.GID_EXPORT), null, true));
                queues.add(buildRocketQueueInfo("Audit DLQ", RocketMQConfig.dlqTopicOf(RocketMQConfig.GID_AUDIT), null, true));
            } else {
                queues.add(buildQueueInfo("Insert DLQ", RabbitMQConfig.DLQ_QUEUE, RabbitMQConfig.DLX_EXCHANGE));
                queues.add(buildQueueInfo("Update DLQ", RabbitMQConfig.UPDATE_DLQ_QUEUE, RabbitMQConfig.UPDATE_DLX_EXCHANGE));
                queues.add(buildQueueInfo("Delete DLQ", RabbitMQConfig.DELETE_DLQ_QUEUE, RabbitMQConfig.DELETE_DLX_EXCHANGE));
            }

            Map<String, Object> result = new LinkedHashMap<>();
            result.put("queues", queues);
            result.put("timestamp", System.currentTimeMillis());
            return Result.success("队列信息获取成功", result);
        } catch (Exception e) {
            log.error("获取队列信息失败", e);
            return Result.fail("获取队列信息失败: " + e.getMessage());
        }
    }

    private Map<String, Object> buildQueueInfo(String label, String queueName, String exchange) {
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("label", label);
        info.put("queueName", queueName);
        info.put("exchange", exchange);
        try {
            Integer count = rabbitTemplate.execute(channel -> {
                return channel.queueDeclarePassive(queueName).getMessageCount();
            });
            info.put("messageCount", count != null ? count : 0);
            info.put("status", "healthy");
        } catch (Exception e) {
            info.put("messageCount", -1);
            info.put("status", "error");
            info.put("error", e.getMessage());
        }

        String type = resolveDlqType(queueName);
        if (type != null) {
            Long dlqSize = redisTemplate.opsForList().size(DLQ_RECORDS_KEY_PREFIX + type);
            info.put("dlqRecordCount", dlqSize != null ? dlqSize : 0);
        }
        return info;
    }

    /**
     * RocketMQ 版队列信息：实时队列积压查消费组 diff（brokerOffset-consumerOffset），
     * 死信查 %DLQ%GID Topic 体量（maxOffset-minOffset）。
     * 用 var + 推断 lambda 规避 OffsetWrapper/TopicOffset 的显式包路径依赖；
     * 任何查询异常都降级为 status=unknown，绝不让整页监控崩掉。
     */
    private Map<String, Object> buildRocketQueueInfo(String label, String topic, String consumerGroup, boolean isDlq) {
        Map<String, Object> info = new LinkedHashMap<>();
        info.put("label", label);
        info.put("queueName", topic);
        info.put("exchange", "rocketmq");
        if (tdsRocketAdmin == null) {
            info.put("messageCount", -1);
            info.put("status", "unknown");
            info.put("error", "RocketMQ admin 未就绪");
            return info;
        }
        try {
            long count;
            if (isDlq) {
                var stats = tdsRocketAdmin.examineTopicStats(topic);
                count = (stats == null || stats.getOffsetTable() == null) ? 0L
                        : stats.getOffsetTable().values().stream()
                                .mapToLong(q -> q.getMaxOffset() - q.getMinOffset())
                                .sum();
            } else {
                var cs = tdsRocketAdmin.examineConsumeStats(consumerGroup);
                count = (cs == null || cs.getOffsetTable() == null) ? 0L
                        : cs.getOffsetTable().values().stream()
                                .mapToLong(w -> w.getBrokerOffset() - w.getConsumerOffset())
                                .sum();
            }
            info.put("messageCount", count);
            info.put("status", "healthy");
        } catch (Exception e) {
            info.put("messageCount", -1);
            info.put("status", "unknown");
            info.put("error", e.getMessage());
        }
        return info;
    }

    private String resolveDlqType(String queueName) {
        if (RabbitMQConfig.DLQ_QUEUE.equals(queueName)) return "insert";
        if (RabbitMQConfig.UPDATE_DLQ_QUEUE.equals(queueName)) return "update";
        if (RabbitMQConfig.DELETE_DLQ_QUEUE.equals(queueName)) return "delete";
        return null;
    }

    @Override
    public Result getDlqRecords(String type) {
        try {
            String redisKey = DLQ_RECORDS_KEY_PREFIX + type;
            List<Object> records = redisTemplate.opsForList().range(redisKey, 0, -1);
            return Result.success("DLQ记录获取成功", records != null ? records : List.of());
        } catch (Exception e) {
            return Result.fail("DLQ记录获取失败: " + e.getMessage());
        }
    }

    @Override
    public Result retryDlqMessage(String type, int index) {
        try {
            String redisKey = DLQ_RECORDS_KEY_PREFIX + type;
            Object record = redisTemplate.opsForList().index(redisKey, index);
            if (record == null) {
                return Result.fail("未找到对应的死信记录");
            }

            Map<String, Object> recordMap = (Map<String, Object>) record;
            String body = (String) recordMap.get("body");
            if (body == null) {
                return Result.fail("死信记录缺少消息体，无法重试");
            }

            if ("rocketmq".equals(mqProvider)) {
                // RocketMQ：按业务类型映射回源 Topic，重发原始 body 交由业务消费者重新处理
                if (tdsRocketProducer == null) {
                    return Result.fail("RocketMQ 生产者未就绪，无法重试");
                }
                String sourceTopic = resolveRocketSourceTopic(type);
                if (sourceTopic == null) {
                    return Result.fail("未知的死信类型，无法定位源 Topic: " + type);
                }
                tdsRocketProducer.send(new Message(sourceTopic, body.getBytes(StandardCharsets.UTF_8)));
            } else {
                // RabbitMQ：沿用 exchange + routingKey 重发
                String exchange = (String) recordMap.get("exchange");
                String routingKey = (String) recordMap.get("routingKey");
                if (exchange == null || routingKey == null) {
                    return Result.fail("死信记录缺少exchange或routingKey信息，无法重试");
                }
                rabbitTemplate.convertAndSend(exchange, routingKey, body);
            }

            redisTemplate.opsForList().set(redisKey, index, null);
            List<Object> current = redisTemplate.opsForList().range(redisKey, 0, -1);
            List<Object> filtered = new ArrayList<>();
            for (Object obj : current) {
                if (obj != null) filtered.add(obj);
            }
            redisTemplate.delete(redisKey);
            if (!filtered.isEmpty()) {
                redisTemplate.opsForList().rightPushAll(redisKey, filtered);
            }

            return Result.success("死信消息重试成功");
        } catch (Exception e) {
            return Result.fail("死信消息重试失败: " + e.getMessage());
        }
    }

    /** 业务死信类型 → RocketMQ 源 Topic（重试即把消息重新投回源 Topic 让业务消费者再处理） */
    private String resolveRocketSourceTopic(String type) {
        switch (type) {
            case "insert": return RocketMQConfig.TOPIC_RECORD_INSERT;
            case "update": return RocketMQConfig.TOPIC_RECORD_UPDATE;
            case "delete": return RocketMQConfig.TOPIC_RECORD_DELETE;
            case "export": return RocketMQConfig.TOPIC_EXPORT;
            case "audit":  return RocketMQConfig.TOPIC_AUDIT;
            default:       return null;
        }
    }

    @Override
    public Result clearDlqRecords(String type) {
        try {
            String redisKey = DLQ_RECORDS_KEY_PREFIX + type;
            redisTemplate.delete(redisKey);
            return Result.success("DLQ记录已清除");
        } catch (Exception e) {
            return Result.fail("DLQ记录清除失败: " + e.getMessage());
        }
    }

    @Override
    public Result getDlqSummary() {
        try {
            Map<String, Object> summary = new LinkedHashMap<>();
            long insertCount = countDlqRecords("insert");
            long updateCount = countDlqRecords("update");
            long deleteCount = countDlqRecords("delete");
            summary.put("insertDlqCount", insertCount);
            summary.put("updateDlqCount", updateCount);
            summary.put("deleteDlqCount", deleteCount);
            summary.put("totalDlqCount", insertCount + updateCount + deleteCount);
            return Result.success("DLQ摘要获取成功", summary);
        } catch (Exception e) {
            return Result.fail("DLQ摘要获取失败: " + e.getMessage());
        }
    }

    private long countDlqRecords(String type) {
        Long size = redisTemplate.opsForList().size(DLQ_RECORDS_KEY_PREFIX + type);
        return size != null ? size : 0;
    }
}
