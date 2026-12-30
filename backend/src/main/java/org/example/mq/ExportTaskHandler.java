package org.example.mq;

import org.example.entity.ExportMessage;
import org.example.entity.TestStatic;
import org.example.mapper.GeneranMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import java.io.BufferedWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * 导出任务的核心业务逻辑（查询数据 → 写文件 → 标记已导出 → 记录任务态到 Redis）。
 * 从原 RabbitMQ 的 ExportMessageConsumer 抽取而来，供 RabbitMQ 与 RocketMQ 两套消费者复用，
 * 避免重复实现。MQ 无关（不涉及 ack），失败直接抛异常，由调用方决定 ack/requeue。
 */
@Component
public class ExportTaskHandler {

    private static final Logger log = LoggerFactory.getLogger(ExportTaskHandler.class);

    @Autowired
    private GeneranMapper generanMapper;

    @Autowired
    private RedisTemplate<String, Object> redisTemplate;

    @Value("${export.file-dir}")
    private String exportDir;

    public void handle(ExportMessage message) throws Exception {
        String recorder = message.getRecorder();
        String fileName = message.getFileName();
        String mode = message.getMode() != null ? message.getMode() : "user";

        List<TestStatic> records;
        if ("all".equals(mode)) {
            records = generanMapper.selectUnexportedByRecorder(recorder);
        } else if ("date".equals(mode)) {
            records = generanMapper.selectUnexportedByDateAndRecorder(recorder, message.getDate());
        } else if ("hash".equals(mode)) {
            records = generanMapper.selectByHashes(message.getHashes());
        } else {
            records = generanMapper.selectUnexportedByRecorder(recorder);
        }

        if (records.isEmpty()) {
            log.warn("用户 {} 无导出数据（模式: {}），跳过文件生成", recorder, mode);
            return;
        }

        Path dirPath = Paths.get(exportDir);
        if (!Files.exists(dirPath)) {
            Files.createDirectories(dirPath);
        }

        Path filePath = dirPath.resolve(fileName);
        try (BufferedWriter writer = Files.newBufferedWriter(filePath, StandardCharsets.UTF_8)) {
            writer.write("====================================================");
            writer.newLine();
            writer.write("  数据导出报告");
            writer.newLine();
            writer.write("  导出用户: " + recorder);
            writer.newLine();
            writer.write("  记录总数: " + records.size());
            writer.newLine();
            writer.write("====================================================");
            writer.newLine();
            writer.newLine();
            for (TestStatic r : records) {
                String url = r.getUrl() != null ? r.getUrl() : "";
                String bundleId = r.getBundleId() != null ? r.getBundleId() : "";
                String ascribe = r.getAscribe() != null ? r.getAscribe() : "";
                String eventNumber = r.getEventNumber() != null ? String.valueOf(r.getEventNumber()) : "";
                String exceptionType = r.getExceptionType() != null ? r.getExceptionType() : "";
                String recordData = r.getRecordData() != null ? r.getRecordData() : "";
                String recorderName = r.getRecorder() != null ? r.getRecorder() : "";
                String remark = r.getRemark() != null ? r.getRemark() : "";

                StringBuilder line = new StringBuilder();
                line.append(url).append("\t")
                        .append(bundleId).append("\t")
                        .append(ascribe).append("\t")
                        .append(eventNumber).append("\t")
                        .append(exceptionType).append("\t")
                        .append(recordData).append("\t")
                        .append(recorderName).append("\t")
                        .append(remark);

                writer.write(line.toString());
                writer.newLine();
            }
        }

        if ("hash".equals(mode)) {
            generanMapper.markAsExportedByHashes(message.getHashes());
        } else if ("date".equals(mode)) {
            List<TestStatic> toMark = generanMapper.selectUnexportedByDateAndRecorder(recorder, message.getDate());
            List<String> hashesToMark = toMark.stream().map(TestStatic::getHash).collect(Collectors.toList());
            if (!hashesToMark.isEmpty()) {
                generanMapper.markAsExportedByHashes(hashesToMark);
            }
        } else {
            // all / user 默认按记录人标记
            generanMapper.markAsExportedByRecorder(recorder);
        }

        String redisKey = "export:task:" + recorder;
        redisTemplate.opsForValue().set(redisKey, fileName, 2, TimeUnit.HOURS);

        log.info("✅ 导出文件生成成功: {}, 用户: {}, 模式: {}, 共{}条", fileName, recorder, mode, records.size());
    }
}
