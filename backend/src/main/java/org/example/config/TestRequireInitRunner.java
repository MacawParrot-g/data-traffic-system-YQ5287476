package org.example.config;

import org.example.service.TestRequireService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * 启动时确保 test_require 表存在（非破坏性 CREATE TABLE IF NOT EXISTS）。
 */
@Component
@Order(3)
public class TestRequireInitRunner implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(TestRequireInitRunner.class);

    @Autowired
    private TestRequireService testRequireService;

    @Override
    public void run(String... args) {
        try {
            testRequireService.ensureTable();
        } catch (Exception e) {
            log.error("test_require 初始化失败: {}", e.getMessage());
        }
    }
}
