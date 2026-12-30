package org.example.util;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 认证令牌 Cookie 的统一构建器。
 *
 * <p>把散落在 {@code LoginTokenServiceImpl}（签发/清除）与 {@code SysUserService.logout}（清除）
 * 三处的 Cookie 写法收敛到这里，保证属性一致（此前 logout 漏设 SameSite），
 * 并通过配置开关控制 {@code Secure} 与 {@code SameSite}，避免上 HTTPS 前硬编码 Secure 导致
 * Cookie 在 HTTP 下不被浏览器接受。</p>
 *
 * <ul>
 *   <li>{@code HttpOnly} 恒为 true —— 阻断脚本读取令牌（XSS 窃取的核心防线）。</li>
 *   <li>{@code Secure} 由 {@code security.cookie.secure} 控制（默认 false，上 TLS 后置 true）。</li>
 *   <li>{@code SameSite} 由 {@code security.cookie.same-site} 控制（默认 Lax）。</li>
 * </ul>
 */
@Component
public class CookieUtil {

    public static final String AUTH_TOKEN = "AUTH_TOKEN";

    @Value("${security.cookie.secure:false}")
    private boolean secure;

    @Value("${security.cookie.same-site:Lax}")
    private String sameSite;

    /** 写入认证令牌 Cookie，maxAgeSeconds 为存活秒数。 */
    public void writeAuthToken(HttpServletResponse response, String token, long maxAgeSeconds) {
        int maxAge = (int) Math.min(Integer.MAX_VALUE, Math.max(0L, maxAgeSeconds));
        response.addCookie(build(AUTH_TOKEN, token == null ? "" : token, maxAge));
    }

    /** 清除认证令牌 Cookie（值为空、maxAge=0）。 */
    public void clearAuthToken(HttpServletResponse response) {
        response.addCookie(build(AUTH_TOKEN, "", 0));
    }

    private Cookie build(String name, String value, int maxAge) {
        Cookie cookie = new Cookie(name, value);
        cookie.setHttpOnly(true);
        cookie.setPath("/");
        cookie.setMaxAge(maxAge);
        cookie.setSecure(secure);
        try {
            cookie.setAttribute("SameSite", sameSite);
        } catch (Exception ignored) {
            // 低版本 Servlet 容器不支持 SameSite 属性时降级，不影响其它安全属性
        }
        return cookie;
    }
}
