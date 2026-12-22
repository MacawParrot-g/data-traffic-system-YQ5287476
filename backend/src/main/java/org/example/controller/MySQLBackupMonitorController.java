package org.example.controller;

import org.example.annotation.*;
import org.example.common.Result;
import org.example.service.MySQLBackupMonitorService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/mysql")
public class MySQLBackupMonitorController {

    @Autowired
    private MySQLBackupMonitorService mysqlBackupMonitorService;

    @GetMapping("/monitor")
    @LogExecutionTime("MySQL监控状态查询")
    @Timeout(10)
    public Result monitor() {
        return mysqlBackupMonitorService.getMonitorStatus();
    }

    // 手动备份是长耗时同步操作：幂等防重复触发、分布式锁（expire 需大于备份耗时）防并发跑两份 mysqldump、超时给足 5 分钟。
    @PostMapping("/backup")
    @LogExecutionTime("MySQL手动备份")
    @Idempotent(ttl = 60)
    @DistributedLock(key = "'mysql:backup:' + #username", expire = 360)
    @Timeout(300)
    public Result backup() {
        return mysqlBackupMonitorService.manualBackup();
    }

    @GetMapping("/backups")
    @Timeout(8)
    public Result backups() {
        return mysqlBackupMonitorService.listBackups();
    }
}
