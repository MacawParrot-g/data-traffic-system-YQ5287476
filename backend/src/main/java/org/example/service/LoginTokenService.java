package org.example.service;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.example.common.Result;

/**
 * 登录令牌管理服务（登录设置）。
 * 负责令牌签发、令牌列表查询、默认/单个令牌 TTL 设置、每日保活与清空全部令牌。
 */
public interface LoginTokenService {

    /**
     * 登录成功后签发新的登录令牌（写入 Redis、维护用户令牌索引、下发 HttpOnly Cookie）。
     *
     * @return 新生成的令牌原文（仅用于服务端写入 Cookie，不返回给前端）
     */
    String createLoginToken(String uid, String name, String type, HttpServletRequest request, HttpServletResponse response);

    /**
     * 查询当前用户的登录令牌设置：默认 TTL、全部有效令牌（含 TTL、剩余有效期、保活记录）。
     */
    Result getTokenSettings(HttpServletRequest request);

    /**
     * 修改当前用户的默认登录令牌 TTL（秒）。未单独设置 TTL 的令牌跟随新默认值（只延长、不缩短）。
     */
    Result updateDefaultTtl(Long ttlSeconds, HttpServletRequest request, HttpServletResponse response);

    /**
     * 为当前用户名下某个登录令牌单独设置 TTL（秒）。
     */
    Result updateTokenTtl(String jti, Long ttlSeconds, HttpServletRequest request, HttpServletResponse response);

    /**
     * 每日保活（滑动过期）：同一令牌同一自然日最多真正续期一次，其余调用幂等返回。
     */
    Result keepAlive(HttpServletRequest request, HttpServletResponse response);

    /**
     * 清空当前用户名下的全部登录令牌（含当前会话），并清除浏览器 Cookie。
     */
    Result clearAllTokens(HttpServletRequest request, HttpServletResponse response);
}
