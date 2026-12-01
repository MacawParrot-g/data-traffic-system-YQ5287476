package org.example.controller;

import org.example.annotation.*;
import org.example.common.Result;
import org.example.service.ExportService;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/export")
public class ExportController {

    @Autowired
    private ExportService exportService;

    @GetMapping("/unexported")
    @SkipRateLimit
    @Timeout(15)
    public Result getUnexported(@RequestParam String recorder) {
        return exportService.getUnexportedByUser(recorder);
    }

    @PostMapping("/execute-all")
    @LogExecutionTime("导出所有未导出数据")
    @Idempotent(ttl = 10)
    @Timeout(30)
    public Result executeExportAll(@RequestParam String recorder) {
        return exportService.executeExportAll(recorder);
    }

    @GetMapping("/status")
    @LogExecutionTime("查询导出状态")
    @Timeout(8)
    public Result getStatus(@RequestParam String recorder) {
        return exportService.getExportStatus(recorder);
    }

    // 注意：download 直接向 HttpServletResponse 写文件流，
    // 不加 @Timeout（中断会污染/截断响应流）也不加 @Retryable（重复写流），由 nginx 超时兜底。
    @GetMapping("/download")
    @LogExecutionTime("下载导出文件")
    public void download(@RequestParam String recorder, HttpServletResponse response) {
        exportService.downloadAndDelete(recorder, response);
    }

    @PostMapping("/execute-by-date")
    @LogExecutionTime("按日期导出数据")
    @Idempotent(key = "#recorder + ':' + #date", ttl = 10)
    @Timeout(30)
    public Result executeExportByDate(@RequestParam String recorder, @RequestParam String date) {
        return exportService.executeExportByDate(recorder, date);
    }

    @PostMapping("/execute-by-hashes")
    @LogExecutionTime("按选中行导出数据")
    @Idempotent(ttl = 10)
    @Timeout(30)
    public Result executeExportByHashes(@RequestBody Map<String, Object> body) {
        String recorder = (String) body.get("recorder");
        @SuppressWarnings("unchecked")
        List<String> hashes = (List<String>) body.get("hashes");
        return exportService.executeExportByHashes(recorder, hashes);
    }

    @GetMapping("/unexported-today")
    @LogExecutionTime("查询当日未导出数据数量")
    @MethodCache(prefix = "cnt_unexp", ttl = 10)
    @Timeout(8)
    public Result countUnexportedToday(@RequestParam String recorder, @RequestParam String date) {
        return exportService.countUnexportedToday(recorder, date);
    }


}
