package org.example.controller;

import org.example.annotation.*;
import org.example.common.Result;
import org.example.service.AppIdService;
import org.example.service.DatabaseService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/admin/record")
public class AdminRecordController {

    @Autowired
    private DatabaseService databaseService;

    @Autowired
    private AppIdService appIdService;

    @PostMapping("/search")
    @LogExecutionTime("管理员高级搜索")
    @Timeout(15)
    public Result search(@RequestBody Map<String, Object> params) {
        try {
            String dateFrom = (String) params.get("dateFrom");
            String dateTo = (String) params.get("dateTo");
            String bundleId = (String) params.get("bundleId");
            String keyword = (String) params.get("keyword");
            String exceptionType = (String) params.get("exceptionType");
            String ascribe = (String) params.get("ascribe");
            boolean frozenOnly = Boolean.TRUE.equals(params.get("frozenOnly"));
            String recorder = (String) params.get("recorder");
            Integer isOutput = params.get("isOutput") != null ? ((Number) params.get("isOutput")).intValue() : null;
            int page = params.get("page") != null ? ((Number) params.get("page")).intValue() : 1;
            int size = params.get("size") != null ? ((Number) params.get("size")).intValue() : 20;
            String dateSort = (String) params.get("dateSort");
            return databaseService.adminSearch(dateFrom, dateTo, bundleId, keyword, exceptionType, ascribe, frozenOnly, recorder, isOutput, page, size, dateSort);
        } catch (Exception e) {
            return Result.fail("查询失败：" + e.getMessage());
        }
    }

    @PostMapping("/summary-by-recorder")
    @LogExecutionTime("管理员按记录人统计")
    @Timeout(20)
    public Result summaryByRecorder(@RequestBody Map<String, Object> params) {
        try {
            String dateFrom = (String) params.get("dateFrom");
            String dateTo = (String) params.get("dateTo");
            String bundleId = (String) params.get("bundleId");
            String keyword = (String) params.get("keyword");
            String exceptionType = (String) params.get("exceptionType");
            String ascribe = (String) params.get("ascribe");
            boolean frozenOnly = Boolean.TRUE.equals(params.get("frozenOnly"));
            String recorder = (String) params.get("recorder");
            Integer isOutput = params.get("isOutput") != null ? ((Number) params.get("isOutput")).intValue() : null;
            return databaseService.adminSummaryByRecorder(dateFrom, dateTo, bundleId, keyword, exceptionType, ascribe, frozenOnly, recorder, isOutput);
        } catch (Exception e) {
            return Result.fail("查询按记录人统计失败：" + e.getMessage());
        }
    }

    @GetMapping("/stats")
    @LogExecutionTime("管理员统计数据")
    @MethodCache(ttl = 10)
    @Timeout(10)
    public Result stats() {
        try {
            return databaseService.adminStats();
        } catch (Exception e) {
            return Result.fail("查询统计失败：" + e.getMessage());
        }
    }

    @DeleteMapping("/batch-delete")
    @LogExecutionTime("管理员批量删除")
    @Idempotent(ttl = 15)
    @Timeout(20)
    public Result batchDelete(@RequestBody Map<String, List<String>> body) {
        try {
            List<String> hashes = body.get("hashes");
            return databaseService.adminBatchDelete(hashes);
        } catch (Exception e) {
            return Result.fail("批量删除失败：" + e.getMessage());
        }
    }

    @PostMapping("/summary")
    @LogExecutionTime("管理员质量统计")
    @Timeout(20)
    public Result summary(@RequestBody Map<String, Object> params) {
        try {
            String dateFrom = (String) params.get("dateFrom");
            String dateTo = (String) params.get("dateTo");
            String bundleId = (String) params.get("bundleId");
            String keyword = (String) params.get("keyword");
            String exceptionType = (String) params.get("exceptionType");
            String ascribe = (String) params.get("ascribe");
            boolean frozenOnly = Boolean.TRUE.equals(params.get("frozenOnly"));
            String recorder = (String) params.get("recorder");
            Integer isOutput = params.get("isOutput") != null ? ((Number) params.get("isOutput")).intValue() : null;
            return databaseService.adminSummary(dateFrom, dateTo, bundleId, keyword, exceptionType, ascribe, frozenOnly, recorder, isOutput);
        } catch (Exception e) {
            return Result.fail("查询统计失败：" + e.getMessage());
        }
    }

    @PostMapping("/batch-import")
    @LogExecutionTime("管理员批量导入")
    @Idempotent(ttl = 15)
    @Timeout(60)
    public Result batchImport(@RequestBody Map<String, String> body) {
        try {
            String rawText = body.get("rawText");
            return databaseService.batchImportRecords(rawText);
        } catch (Exception e) {
            return Result.fail("批量导入失败：" + e.getMessage());
        }
    }

    @GetMapping("/appid/lookup")
    @LogExecutionTime("AppId本地查询")
    @Timeout(8)
    public Result appIdLookup(@RequestParam String bundleId) {
        try {
            java.util.Map<String, Object> data = appIdService.lookupByBundleId(bundleId);
            return Result.success("查询成功", data);
        } catch (Exception e) {
            return Result.fail("查询失败：" + e.getMessage());
        }
    }

    @PostMapping("/appid/save")
    @LogExecutionTime("AppId保存")
    @Idempotent(key = "#body['bundleId']", ttl = 10)
    @Timeout(8)
    public Result appIdSave(@RequestBody java.util.Map<String, Object> body) {
        try {
            String bundleId = (String) body.get("bundleId");
            Long appId = null;
            Object appIdRaw = body.get("appId");
            if (appIdRaw instanceof Number) {
                appId = ((Number) appIdRaw).longValue();
            } else if (appIdRaw instanceof String) {
                appId = Long.parseLong((String) appIdRaw);
            }
            boolean saved = appIdService.saveIfNotExist(bundleId, appId);
            if (saved) {
                return Result.success("✅ 已写入数据库");
            } else {
                return Result.success("⏭️ 该bundleId+appId已存在，无需重复写入");
            }
        } catch (Exception e) {
            return Result.fail("保存失败：" + e.getMessage());
        }
    }
}
