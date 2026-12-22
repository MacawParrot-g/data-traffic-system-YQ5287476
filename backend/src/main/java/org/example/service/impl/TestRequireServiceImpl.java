package org.example.service.impl;

import org.example.common.Result;
import org.example.entity.TestRequire;
import org.example.mapper.TestRequireMapper;
import org.example.service.TestRequireService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import javax.sql.DataSource;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
public class TestRequireServiceImpl implements TestRequireService {

    private static final Logger log = LoggerFactory.getLogger(TestRequireServiceImpl.class);
    private static final int MAX_CONTENT_LEN = 500;

    @Autowired
    private TestRequireMapper testRequireMapper;

    @Autowired
    @Qualifier("defaultDataSource")
    private DataSource dataSource;

    private JdbcTemplate jdbcTemplate() {
        return new JdbcTemplate(dataSource);
    }

    @Override
    @Transactional(readOnly = true)
    public Result listOptions() {
        List<String> content = testRequireMapper.selectAllContent();
        return Result.success("查询成功", content);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Result addRequire(String content, String recorder) {
        if (content == null || content.trim().isEmpty()) return Result.fail("内容不能为空");
        String trimmed = content.trim();
        if (trimmed.length() > MAX_CONTENT_LEN) return Result.fail("内容长度不能超过 " + MAX_CONTENT_LEN + " 个字符");
        if (testRequireMapper.countByContent(trimmed) > 0) return Result.fail("该内容已存在");
        TestRequire record = new TestRequire();
        record.setContent(trimmed);
        record.setRecorder(recorder != null && !recorder.isBlank() ? recorder : "unknown");
        testRequireMapper.insertRequire(record);
        log.info("✅ 新增测试要求成功: content={}, recorder={}", trimmed, record.getRecorder());
        return Result.success("新增成功", record);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Result updateRequire(String oldContent, String content) {
        if (oldContent == null || oldContent.isEmpty()) return Result.fail("原内容不能为空");
        if (content == null || content.trim().isEmpty()) return Result.fail("内容不能为空");
        String trimmed = content.trim();
        if (trimmed.length() > MAX_CONTENT_LEN) return Result.fail("内容长度不能超过 " + MAX_CONTENT_LEN + " 个字符");
        TestRequire existing = testRequireMapper.selectById(oldContent);
        if (existing == null) return Result.fail("该测试要求记录不存在");
        if (!trimmed.equals(oldContent) && testRequireMapper.countByContent(trimmed) > 0) {
            return Result.fail("该内容已存在");
        }
        // recorder 不允许修改，保持原值
        testRequireMapper.updateRequire(oldContent, trimmed);
        existing.setContent(trimmed);
        log.info("✅ 更新测试要求成功: content={}", trimmed);
        return Result.success("更新成功", existing);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Result deleteRequire(String content) {
        if (content == null || content.isEmpty()) return Result.fail("内容不能为空");
        TestRequire existing = testRequireMapper.selectById(content);
        if (existing == null) return Result.fail("该测试要求记录不存在");
        testRequireMapper.deleteByContent(content);
        log.info("🗑️ 删除测试要求成功: content={}, recorder={}", content, existing.getRecorder());
        return Result.success("删除成功", null);
    }

    @Override
    @Transactional(readOnly = true)
    public Result searchRequires(String keyword, String recorder, int page, int size) {
        int offset = (page - 1) * size;
        List<TestRequire> list = testRequireMapper.searchRequires(keyword, recorder, size, offset);
        long total = testRequireMapper.countSearch(keyword, recorder);
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("list", list);
        result.put("total", total);
        result.put("page", page);
        result.put("size", size);
        return Result.success("查询成功，共 " + total + " 条", result);
    }

    @Override
    public void ensureTable() {
        try {
            jdbcTemplate().execute(
                    "CREATE TABLE IF NOT EXISTS test_require (" +
                            "content VARCHAR(500) NOT NULL, " +
                            "recorder VARCHAR(100) DEFAULT NULL, " +
                            "PRIMARY KEY (content)" +
                            ") ENGINE=InnoDB DEFAULT CHARSET=utf8mb4");
            log.info("🛠️ test_require 表已就绪");
        } catch (Exception e) {
            log.error("❌ test_require 建表失败: {}", e.getMessage());
        }
    }
}
