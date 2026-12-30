package org.example.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.example.util.SysUserService;
import org.springframework.data.redis.core.RedisTemplate;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 全站认证 + 特权接口授权闸门。
 *
 * <p>职责分两层：</p>
 * <ol>
 *   <li><b>认证(AuthN)</b>：任何 {@code /api/**} 请求必须携带有效的 {@code AUTH_TOKEN} Cookie，
 *       且该 token 在 Redis {@code auth:token:<token>} 中存在 {@code uid} 字段，否则 401。</li>
 *   <li><b>授权(AuthZ)</b>：命中 {@link #ELEVATED_PREFIXES} 中任一前缀的高危接口
 *       （终端执行、任意 SQL/DDL、脚本执行、管理端、监控等），要求令牌中的 {@code type}
 *       属于 ADMIN/DEVELOPER，否则 403。角色一律以服务端令牌为准，绝不信任
 *       客户端可控的 {@code X-User-Name} 请求头。</li>
 * </ol>
 *
 * <p>登录相关白名单（login/status 等）由 {@link WebConfig} 通过 {@code excludePathPatterns}
 * 排除，不进入本拦截器。</p>
 */
public class AuthInterceptor implements org.springframework.web.servlet.HandlerInterceptor {

    /** 只有 ADMIN / DEVELOPER 才能调用的特权接口路径前缀。 */
    private static final List<String> ELEVATED_PREFIXES = List.of(
            "/api/system",   // 终端命令执行 / 系统监控
            "/api/dev",      // 建表/删表/任意 SQL/DDL、开发历史
            "/api/pyscript", // Python 脚本上传与执行
            "/api/admin",    // 管理端记录/审计/定时任务/用户管理
            "/api/mysql",    // MySQL 备份监控
            "/api/mq"        // MQ 监控
    );

    /** 允许访问上述特权接口的角色。 */
    private static final Set<String> ELEVATED_ROLES = Set.of("ADMIN", "DEVELOPER");

    private final RedisTemplate<String, Object> kickRedisTemplate;

    public AuthInterceptor(RedisTemplate<String, Object> kickRedisTemplate) {
        this.kickRedisTemplate = kickRedisTemplate;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        // CORS 预检直接放行
        if ("OPTIONS".equalsIgnoreCase(request.getMethod())) {
            return true;
        }

        String token = SysUserService.getTokenFromCookie(request);
        Map<Object, Object> data = null;
        if (token != null) {
            data = kickRedisTemplate.opsForHash().entries("auth:token:" + token);
        }

        // —— 第一层：认证 ——
        if (data == null || !data.containsKey("uid")) {
            writeJson(response, HttpServletResponse.SC_UNAUTHORIZED,
                    "{\"success\":false,\"message\":\"未登录，请重新登录\"}");
            return false;
        }

        // —— 第二层：特权接口的角色门禁 ——
        if (requiresElevatedRole(request.getRequestURI())) {
            Object typeObj = data.get("type");
            String type = typeObj == null ? null : typeObj.toString();
            if (type == null || !ELEVATED_ROLES.contains(type)) {
                writeJson(response, HttpServletResponse.SC_FORBIDDEN,
                        "{\"success\":false,\"message\":\"权限不足，该操作仅限开发者或管理员\"}");
                return false;
            }
        }

        return true;
    }

    /** URI 是否命中需要 ADMIN/DEVELOPER 角色的特权前缀（精确到路径段边界）。 */
    private boolean requiresElevatedRole(String uri) {
        if (uri == null) {
            return false;
        }
        for (String prefix : ELEVATED_PREFIXES) {
            if (uri.equals(prefix) || uri.startsWith(prefix + "/")) {
                return true;
            }
        }
        return false;
    }

    private void writeJson(HttpServletResponse response, int status, String body) throws Exception {
        response.setStatus(status);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write(body);
    }
}
