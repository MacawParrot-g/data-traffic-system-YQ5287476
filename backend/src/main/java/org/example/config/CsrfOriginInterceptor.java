package org.example.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.servlet.HandlerInterceptor;

import java.net.URI;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/**
 * CSRF 纵深防御：对状态变更请求做 Origin / Referer 同站校验。
 *
 * <p>策略（配合 {@code SameSite=Lax} Cookie 使用）：</p>
 * <ul>
 *   <li>只拦截「不安全方法」（POST/PUT/DELETE/PATCH），只读 GET/HEAD/OPTIONS 不校验。</li>
 *   <li>取请求头的 {@code Origin}；缺失时回退解析 {@code Referer} 的源。</li>
 *   <li>若两者都不存在 —— 视为非浏览器/同源直连调用（curl、健康检查、服务端脚本），<b>放行</b>，
 *       避免误伤自动化。真正的 CSRF 一定来自浏览器，浏览器对跨源 POST 必带 Origin，故不会漏判攻击。</li>
 *   <li>若存在但主机名不等于本站 {@code serverName}、且不在配置的额外允许主机列表内 —— 判定跨站，<b>403</b>。</li>
 * </ul>
 *
 * <p>之所以按「主机名」而非「完整 Origin(scheme+host+port)」比对：nginx 以 {@code Host $host} 转发，
 * 后端 {@code getServerName()} 只有主机名不含端口，而浏览器 Origin 含端口，按主机名比对可跨
 * 19203/30080/8082 各环境通用；Cookie 本是同源同站，忽略端口不削弱 CSRF 防护。</p>
 */
public class CsrfOriginInterceptor implements HandlerInterceptor {

    private static final Logger log = LoggerFactory.getLogger(CsrfOriginInterceptor.class);

    private static final Set<String> UNSAFE_METHODS = Set.of("POST", "PUT", "DELETE", "PATCH");

    private final boolean enabled;
    private final List<String> allowedHosts;

    public CsrfOriginInterceptor(boolean enabled, List<String> allowedHosts) {
        this.enabled = enabled;
        this.allowedHosts = allowedHosts == null ? List.of() : allowedHosts;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        if (!enabled) {
            return true;
        }

        String method = request.getMethod();
        if (method == null || !UNSAFE_METHODS.contains(method.toUpperCase(Locale.ROOT))) {
            return true;
        }
        // CORS 预检放行（交由 Origin 校验在真实请求上生效）
        if ("OPTIONS".equalsIgnoreCase(method)) {
            return true;
        }

        String originHost = extractHost(request.getHeader("Origin"));
        if (originHost == null) {
            originHost = extractHost(request.getHeader("Referer"));
        }

        // 无 Origin/Referer：非浏览器调用，放行（不误伤自动化/健康检查）
        if (originHost == null) {
            return true;
        }

        String serverHost = normalizeHost(request.getServerName());
        if (originHost.equalsIgnoreCase(serverHost)) {
            return true;
        }
        for (String allow : allowedHosts) {
            if (originHost.equalsIgnoreCase(normalizeHost(allow))) {
                return true;
            }
        }

        log.warn("【CSRF】拦截跨站状态变更请求: method={}, uri={}, originHost={}, serverHost={}",
                method, request.getRequestURI(), originHost, serverHost);
        response.setStatus(HttpServletResponse.SC_FORBIDDEN);
        response.setContentType("application/json;charset=UTF-8");
        response.getWriter().write("{\"success\":false,\"message\":\"非法请求来源(CSRF校验未通过)\"}");
        return false;
    }

    /** 从 Origin 或完整 URL(Referer) 中解析出小写主机名。 */
    private String extractHost(String headerValue) {
        if (headerValue == null || headerValue.isBlank() || "null".equalsIgnoreCase(headerValue.trim())) {
            return null;
        }
        try {
            URI uri = new URI(headerValue.trim());
            String host = uri.getHost();
            return host == null ? null : host.toLowerCase(Locale.ROOT);
        } catch (Exception e) {
            return null;
        }
    }

    private String normalizeHost(String host) {
        return host == null ? "" : host.trim().toLowerCase(Locale.ROOT);
    }
}
