package org.example.controller;

import org.example.annotation.*;
import org.example.common.Result;
import org.example.service.TestHistoryService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * 测试历史接口。所有返回统一使用自定义 Result。
 * 用户隔离维度取自 X-User-Name 请求头（与 DevHistoryController 一致）。
 */
@RestController
@RequestMapping("/api/test-history")
public class TestHistoryController {

    @Autowired
    private TestHistoryService testHistoryService;

    /**
     * 保存一条测试历史（仅在应用完成测试/入库成功后由前端调用）。
     * body: { ...记录字段..., ttlSeconds?: long }
     */
    @PostMapping("/save")
    @LogExecutionTime("保存测试历史")
    @Idempotent(ttl = 5)
    @Timeout(8)
    public Result save(@RequestBody Map<String, Object> record,
                       @RequestHeader(value = "X-User-Name", required = false) String username) {
        try {
            long ttl = 0L;
            Object ttlObj = record.get("ttlSeconds");
            if (ttlObj instanceof Number) {
                ttl = ((Number) ttlObj).longValue();
            } else if (ttlObj != null) {
                try { ttl = Long.parseLong(ttlObj.toString()); } catch (NumberFormatException ignore) {}
            }
            record.remove("ttlSeconds");
            testHistoryService.addRecord(username, record, ttl);
            boolean redisOk = testHistoryService.isRedisAvailable();
            return Result.success(redisOk ? "保存成功" : "⚠️ Redis不可用，已降级本地缓存", null);
        } catch (Exception e) {
            return Result.fail("保存失败：" + e.getMessage());
        }
    }

    /** 查询测试历史（支持 bundleId/keyword/dateFrom/dateTo 过滤与分页） */
    @GetMapping("/list")
    @LogExecutionTime("查询测试历史")
    @Timeout(8)
    public Result list(@RequestHeader(value = "X-User-Name", required = false) String username,
                       @RequestParam(required = false) String bundleId,
                       @RequestParam(required = false) String keyword,
                       @RequestParam(required = false) String dateFrom,
                       @RequestParam(required = false) String dateTo,
                       @RequestParam(defaultValue = "1") int page,
                       @RequestParam(defaultValue = "20") int size) {
        try {
            Map<String, Object> data = testHistoryService.getHistory(username, bundleId, keyword, dateFrom, dateTo, page, size);
            boolean redisOk = testHistoryService.isRedisAvailable();
            return Result.success(redisOk ? "查询成功" : "⚠️ Redis不可用，当前使用本地缓存", data);
        } catch (Exception e) {
            return Result.fail("查询失败：" + e.getMessage());
        }
    }

    /** 去重比对：返回该 bundleId 是否已在历史中出现，以及最近一次的时间 */
    @GetMapping("/duplicate-check")
    @LogExecutionTime("测试历史去重比对")
    @Timeout(8)
    public Result duplicateCheck(@RequestHeader(value = "X-User-Name", required = false) String username,
                                 @RequestParam String bundleId) {
        try {
            Map<String, Object> data = testHistoryService.duplicateCheck(username, bundleId);
            boolean duplicate = Boolean.TRUE.equals(data.get("duplicate"));
            return Result.success(duplicate ? "检测到重复应用" : "无重复", data);
        } catch (Exception e) {
            return Result.fail("去重比对失败：" + e.getMessage());
        }
    }

    /** 查看报告：统计时间区间内各应用出现次数 */
    @GetMapping("/report")
    @LogExecutionTime("测试历史报告")
    @Timeout(10)
    public Result report(@RequestHeader(value = "X-User-Name", required = false) String username,
                         @RequestParam(required = false) String dateFrom,
                         @RequestParam(required = false) String dateTo) {
        try {
            Map<String, Object> data = testHistoryService.report(username, dateFrom, dateTo);
            return Result.success("统计成功", data);
        } catch (Exception e) {
            return Result.fail("统计失败：" + e.getMessage());
        }
    }

    /** 清空当前用户测试历史 */
    @DeleteMapping("/clear")
    @LogExecutionTime("清空测试历史")
    @Idempotent(ttl = 5)
    @Timeout(8)
    public Result clear(@RequestHeader(value = "X-User-Name", required = false) String username) {
        try {
            testHistoryService.clearHistory(username);
            return Result.success("清空成功");
        } catch (Exception e) {
            return Result.fail("清空失败：" + e.getMessage());
        }
    }

    /** 删除单条测试历史 */
    @DeleteMapping("/delete")
    @LogExecutionTime("删除单条测试历史")
    @Idempotent(key = "#id", ttl = 5)
    @Timeout(8)
    public Result delete(@RequestHeader(value = "X-User-Name", required = false) String username,
                         @RequestParam String id) {
        try {
            testHistoryService.deleteRecord(username, id);
            return Result.success("删除成功");
        } catch (Exception e) {
            return Result.fail("删除失败：" + e.getMessage());
        }
    }
}
