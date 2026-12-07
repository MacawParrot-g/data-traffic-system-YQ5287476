// 文件路径: src/main/java/org/example/controller/TableManageController.java
package org.example.controller;

import org.example.annotation.*;
import org.example.common.Result;
import org.example.service.TableManageService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/dev/table")
public class TableManageController {

    @Autowired
    private TableManageService tableManageService;

    @GetMapping("/list")
    @LogExecutionTime("查询所有表")
    @Timeout(10)
    public Result listTables() {
        return tableManageService.listTables();
    }

    @GetMapping("/describe")
    @LogExecutionTime("查询表结构")
    @Timeout(10)
    public Result describeTable(@RequestParam String tableName) {
        return tableManageService.describeTable(tableName);
    }

    @PostMapping("/create")
    @LogExecutionTime("建表")
    @Idempotent(key = "#body['tableName']", ttl = 10)
    @Timeout(20)
    public Result createTable(@RequestBody Map<String, String> body) {
        return tableManageService.createTable(body.get("tableName"), body.get("columnDefinitions"));
    }

    @DeleteMapping("/drop")
    @LogExecutionTime("删表")
    @Idempotent(key = "#body['tableName']", ttl = 10)
    @Timeout(20)
    public Result dropTable(@RequestBody Map<String, String> body) {
        return tableManageService.dropTable(body.get("tableName"), body.get("password"));
    }

    @PostMapping("/column/add")
    @LogExecutionTime("新增字段")
    @Idempotent(key = "#body['tableName']", ttl = 10)
    @Timeout(20)
    public Result addColumn(@RequestBody Map<String, String> body) {
        return tableManageService.addColumn(body.get("tableName"), body.get("columnDefinition"));
    }

    @PutMapping("/column/modify")
    @LogExecutionTime("修改字段")
    @Idempotent(key = "#body['tableName']", ttl = 10)
    @Timeout(20)
    public Result modifyColumn(@RequestBody Map<String, String> body) {
        return tableManageService.modifyColumn(body.get("tableName"), body.get("columnDefinition"));
    }

    @DeleteMapping("/column/drop")
    @LogExecutionTime("删除字段")
    @Idempotent(key = "#body['tableName']", ttl = 10)
    @Timeout(20)
    public Result dropColumn(@RequestBody Map<String, String> body) {
        return tableManageService.dropColumn(body.get("tableName"), body.get("columnName"));
    }

    @PostMapping("/execute-sql")
    @LogExecutionTime("执行SQL")
    @SensitiveLog(maskParams = {"body"}, logTag = "执行SQL")
    @Timeout(60)
    public Result executeSQL(@RequestBody Map<String, String> body) {
        return tableManageService.executeSQL(
                body.get("sql"),
                body.get("tableName"),
                body.get("sourceUrl"),
                body.get("sourceUsername"),
                body.get("sourcePassword")
        );
    }

    @PostMapping("/batch-import")
    @LogExecutionTime("批量导入")
    @Idempotent(ttl = 15)
    @Timeout(60)
    public Result batchImport(@RequestBody Map<String, Object> body) {
        return tableManageService.batchImport(body);
    }
}
