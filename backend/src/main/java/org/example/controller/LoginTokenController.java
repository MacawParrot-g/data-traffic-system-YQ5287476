package org.example.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.example.annotation.LogExecutionTime;
import org.example.annotation.SkipRateLimit;
import org.example.annotation.Timeout;
import org.example.common.Result;
import org.example.service.LoginTokenService;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 登录令牌设置接口（设置页 → 登录设置）。
 */
@RestController
@RequestMapping("/api/auth/token")
public class LoginTokenController {

    private final LoginTokenService loginTokenService;

    public LoginTokenController(LoginTokenService loginTokenService) {
        this.loginTokenService = loginTokenService;
    }

    /** 查询当前用户的登录令牌设置：默认 TTL + 全部有效令牌（含 TTL、剩余有效期、保活记录） */
    @GetMapping("/settings")
    @LogExecutionTime(value = "查询登录令牌设置", skipAudit = true)
    @SkipRateLimit
    @Timeout(8)
    public Result settings(HttpServletRequest request) {
        return loginTokenService.getTokenSettings(request);
    }

    /** 修改当前用户的默认登录令牌 TTL（请求体：{ "ttlSeconds": 604800 }） */
    @PutMapping("/default-ttl")
    @LogExecutionTime("修改默认登录令牌TTL")
    @Timeout(8)
    public Result updateDefaultTtl(@RequestBody(required = false) Map<String, Object> body,
                                   HttpServletRequest request,
                                   HttpServletResponse response) {
        return loginTokenService.updateDefaultTtl(parseTtl(body), request, response);
    }

    /** 为当前用户名下某个登录令牌单独设置 TTL（请求体：{ "ttlSeconds": 1209600 }） */
    @PutMapping("/{jti}/ttl")
    @LogExecutionTime("修改指定登录令牌TTL")
    @Timeout(8)
    public Result updateTokenTtl(@PathVariable String jti,
                                 @RequestBody(required = false) Map<String, Object> body,
                                 HttpServletRequest request,
                                 HttpServletResponse response) {
        return loginTokenService.updateTokenTtl(jti, parseTtl(body), request, response);
    }

    /** 每日保活（滑动过期）：同一令牌同一自然日最多续期一次，重复调用幂等返回 */
    @PostMapping("/keepalive")
    @SkipRateLimit
    @Timeout(8)
    public Result keepAlive(HttpServletRequest request, HttpServletResponse response) {
        return loginTokenService.keepAlive(request, response);
    }

    /** 清空当前用户名下的全部登录令牌（含当前会话），清除后需要重新登录 */
    @DeleteMapping("/all")
    @LogExecutionTime("清空全部登录令牌")
    @Timeout(8)
    public Result clearAll(HttpServletRequest request, HttpServletResponse response) {
        return loginTokenService.clearAllTokens(request, response);
    }

    private Long parseTtl(Map<String, Object> body) {
        if (body == null) {
            return null;
        }
        Object value = body.get("ttlSeconds");
        if (value == null) {
            return null;
        }
        if (value instanceof Number n) {
            return n.longValue();
        }
        try {
            return Long.parseLong(String.valueOf(value).trim());
        } catch (Exception e) {
            return null;
        }
    }
}
