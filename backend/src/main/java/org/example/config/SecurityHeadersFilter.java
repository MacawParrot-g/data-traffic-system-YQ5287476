package org.example.config;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.IOException;

/**
 * 统一注入 Web 安全响应头的过滤器。
 *
 * <p>放在后端而非仅依赖 nginx，是为了保证「绕过 nginx 直连 8082」的调用（compose 端口映射、
 * k8s 内网、本地调试）同样获得 CSP / 防 MIME 嗅探 / 防点击劫持等头。</p>
 *
 * <p>CSP 默认以 {@code Content-Security-Policy-Report-Only} 下发（配置项 {@code security.headers.csp-report-only}），
 * 便于先观察是否误伤 Vue/Vite 产物的内联脚本，验证无碍后置 false 转强制。</p>
 */
@Component
public class SecurityHeadersFilter implements Filter {

    @Value("${security.headers.csp:default-src 'self'; base-uri 'none'; object-src 'none'; frame-ancestors 'self'; form-action 'self'; img-src 'self' data: blob:; style-src 'self' 'unsafe-inline'; script-src 'self'}")
    private String csp;

    @Value("${security.headers.csp-report-only:true}")
    private boolean cspReportOnly;

    @Value("${security.headers.referrer-policy:no-referrer}")
    private String referrerPolicy;

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        HttpServletResponse httpResponse = (HttpServletResponse) response;

        // 不覆盖 nginx 或上游已显式设置的头
        if (!httpResponse.containsHeader("Content-Security-Policy")
                && !httpResponse.containsHeader("Content-Security-Policy-Report-Only")) {
            String headerName = cspReportOnly
                    ? "Content-Security-Policy-Report-Only"
                    : "Content-Security-Policy";
            httpResponse.setHeader(headerName, csp);
        }
        if (!httpResponse.containsHeader("X-Content-Type-Options")) {
            httpResponse.setHeader("X-Content-Type-Options", "nosniff");
        }
        if (!httpResponse.containsHeader("X-Frame-Options")) {
            // SAMEORIGIN：允许应用自身的同源 iframe(如 url-proxy 实时预览)，仍阻止外部站点嵌套点击劫持
            httpResponse.setHeader("X-Frame-Options", "SAMEORIGIN");
        }
        if (!httpResponse.containsHeader("Referrer-Policy")) {
            httpResponse.setHeader("Referrer-Policy", referrerPolicy);
        }
        if (!httpResponse.containsHeader("Permissions-Policy")) {
            httpResponse.setHeader("Permissions-Policy",
                    "geolocation=(), microphone=(), camera=(), payment=(), usb=()");
        }

        chain.doFilter(request, response);
    }
}
