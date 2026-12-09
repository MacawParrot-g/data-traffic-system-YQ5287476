package org.example.controller;

import org.example.annotation.*;
import org.example.common.Result;
import org.example.common.UserContext;
import org.example.service.TestRequireService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

@RestController
@RequestMapping("/api/test-require")
public class TestRequireController {

    @Autowired
    private TestRequireService testRequireService;

    @GetMapping("/options")
    @LogExecutionTime("查询测试要求选项")
    @Timeout(5)
    public Result options() {
        return testRequireService.listOptions();
    }

    @PostMapping("/manage/add")
    @LogExecutionTime("测试要求管理-新增")
    @Idempotent(ttl = 10)
    @Timeout(8)
    public Result add(@RequestBody Map<String, String> body) {
        String recorder = UserContext.getUsername();
        return testRequireService.addRequire(body.get("content"), recorder);
    }

    @PutMapping("/manage/update")
    @LogExecutionTime("测试要求管理-更新")
    @Idempotent(key = "#body['oldContent']", ttl = 5)
    @Timeout(8)
    public Result update(@RequestBody Map<String, String> body) {
        return testRequireService.updateRequire(body.get("oldContent"), body.get("content"));
    }

    @DeleteMapping("/manage/delete")
    @LogExecutionTime("测试要求管理-删除")
    @Idempotent(key = "#content", ttl = 10)
    @Timeout(8)
    public Result delete(@RequestParam String content) {
        return testRequireService.deleteRequire(content);
    }

    @PostMapping("/manage/search")
    @LogExecutionTime("测试要求管理-搜索")
    @Timeout(15)
    public Result search(@RequestBody Map<String, Object> body) {
        String keyword = (String) body.get("keyword");
        String recorder = (String) body.get("recorder");
        int page = body.get("page") != null ? ((Number) body.get("page")).intValue() : 1;
        int size = body.get("size") != null ? ((Number) body.get("size")).intValue() : 15;
        return testRequireService.searchRequires(keyword, recorder, page, size);
    }
}
