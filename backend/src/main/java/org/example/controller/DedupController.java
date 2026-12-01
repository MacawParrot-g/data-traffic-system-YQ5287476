package org.example.controller;
import org.example.annotation.*;
import org.example.common.Result;
import org.example.service.DedupSessionService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/dedup")
public class DedupController {

    @Autowired
    private DedupSessionService dedupSessionService;

    @PostMapping("/enable")
    @LogExecutionTime("开启自动去重")
    @Idempotent(key = "#username", ttl = 5)
    @Timeout(5)
    public Result enable(@RequestParam String username) {
        return dedupSessionService.enableDedup(username);
    }

    @PostMapping("/disable")
    @LogExecutionTime("关闭自动去重")
    @Idempotent(ttl = 5)
    @Timeout(5)
    public Result disable() {
        return dedupSessionService.disableDedup();
    }

    @GetMapping("/status")
    @LogExecutionTime("查询去重状态")
    @MethodCache(ttl = 5)
    @Timeout(5)
    public Result status() {
        return dedupSessionService.getStatus();
    }
}
