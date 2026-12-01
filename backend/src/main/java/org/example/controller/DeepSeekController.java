package org.example.controller;

import org.example.annotation.*;
import org.example.common.Result;
import org.example.service.DeepSeekService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/deepseek")
public class DeepSeekController {

    @Autowired
    private DeepSeekService deepSeekService;

    @PostMapping("/chat")
    @LogExecutionTime("DeepSeek-对话")
    @SensitiveLog(maskParams = {"body"}, logTag = "DeepSeek-对话")
    @Timeout(120)
    @SuppressWarnings("unchecked")
    public Result chat(@RequestBody Map<String, Object> body) {
        // Deleted:List<Map<String, String>> messages = (List<Map<String, String>>) body.get("messages");
        List<Map<String, Object>> messages = (List<Map<String, Object>>) body.get("messages");
        String model = (String) body.get("model");
        Double temperature = body.get("temperature") != null
                ? ((Number) body.get("temperature")).doubleValue() : null;
        Integer maxTokens = body.get("maxTokens") != null
                ? ((Number) body.get("maxTokens")).intValue() : null;
        return deepSeekService.chat(messages, model, temperature, maxTokens);
    }

    @GetMapping("/status")
    @LogExecutionTime("DeepSeek-配置状态")
    @Timeout(5)
    public Result status() {
        return deepSeekService.status();
    }

    @GetMapping("/sessions")
    @LogExecutionTime("DeepSeek-会话列表")
    @Timeout(8)
    public Result listSessions() {
        return deepSeekService.listSessions();
    }

    @PostMapping("/session")
    @LogExecutionTime("DeepSeek-新建会话")
    @Timeout(5)
    public Result createSession() {
        return deepSeekService.createSession();
    }

    @GetMapping("/session")
    @LogExecutionTime("DeepSeek-获取会话")
    @Timeout(5)
    public Result getSession(@RequestParam String sessionId) {
        return deepSeekService.getSession(sessionId);
    }

    @GetMapping("/url-fetch")
    @LogExecutionTime("DeepSeek-URL抓取")
    @Retryable(maxAttempts = 2, delay = 500)
    @Timeout(30)
    public Result fetchUrl(@RequestParam String url) {
        return deepSeekService.fetchUrl(url);
    }

    @PostMapping("/session/save")
    @LogExecutionTime("DeepSeek-保存会话")
    @Timeout(8)
    @SuppressWarnings("unchecked")
    public Result saveSession(@RequestBody Map<String, Object> body) {
        String sessionId = (String) body.get("sessionId");
        List<Map<String, Object>> messages = (List<Map<String, Object>>) body.get("messages");
        Integer totalTokens = body.get("totalTokens") != null
                ? ((Number) body.get("totalTokens")).intValue() : null;
        return deepSeekService.saveSession(sessionId, messages, totalTokens);
    }

    @DeleteMapping("/session")
    @LogExecutionTime("DeepSeek-删除会话")
    @Idempotent(key = "#sessionId", ttl = 5)
    @Timeout(5)
    public Result deleteSession(@RequestParam String sessionId) {
        return deepSeekService.deleteSession(sessionId);
    }
    @PostMapping("/message/ttl")
    @LogExecutionTime("DeepSeek-设置回复过期")
    @Timeout(5)
    public Result setMessageTtl(@RequestBody Map<String, Object> body) {
        String sessionId = (String) body.get("sessionId");
        Integer messageIndex = body.get("messageIndex") != null
                ? ((Number) body.get("messageIndex")).intValue() : null;
        Long ttlSeconds = body.get("ttlSeconds") != null
                ? ((Number) body.get("ttlSeconds")).longValue() : null;
        return deepSeekService.setMessageTtl(sessionId, messageIndex, ttlSeconds);
    }

    @GetMapping("/balance")
    @LogExecutionTime("DeepSeek-余额查询")
    @MethodCache(ttl = 30)
    @Retryable(maxAttempts = 2, delay = 500)
    @Timeout(15)
    public Result balance(@RequestParam(defaultValue = "false") boolean refresh) {
        return deepSeekService.balance(refresh);
    }
}
