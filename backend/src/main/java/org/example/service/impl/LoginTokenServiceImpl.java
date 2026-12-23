package org.example.service.impl;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.example.common.Result;
import org.example.service.LoginTokenService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

/**
 * 登录令牌管理实现（登录设置）。
 *
 * <p>存储沿用 kickRedisTemplate（Redis DB5），键名约定：</p>
 * <ul>
 *   <li>{@code auth:token:<token>}：Hash，uid/name/type 为既有字段，新增 jti/createdAt/lastRenewAt/lastRenewDate/
 *       keepAliveCount/loginIp/userAgent，ttlSeconds 仅在“单独设置 TTL”时存在（缺省跟随用户默认 TTL）</li>
 *   <li>{@code auth:uid:<uid>}：List，该用户全部令牌（新→旧），最多 {@link #MAX_TOKENS_PER_USER} 个</li>
 *   <li>{@code auth:user:ttl:<uid>}：String，用户默认登录令牌 TTL（秒），缺省 {@link #DEFAULT_TTL_SECONDS}</li>
 *   <li>{@code auth:keepalive:<jti>:<yyyyMMdd>}：String，当日保活闸门（SETNX 原子占位，48h 自动过期）</li>
 * </ul>
 */
@Service
public class LoginTokenServiceImpl implements LoginTokenService {

    private static final Logger log = LoggerFactory.getLogger(LoginTokenServiceImpl.class);

    private static final String TOKEN_KEY_PREFIX = "auth:token:";
    private static final String UID_KEY_PREFIX = "auth:uid:";
    private static final String DEFAULT_TTL_KEY_PREFIX = "auth:user:ttl:";
    private static final String KEEPALIVE_GATE_PREFIX = "auth:keepalive:";
    private static final String COOKIE_NAME = "AUTH_TOKEN";

    /** 默认登录令牌 TTL：7 天 */
    public static final long DEFAULT_TTL_SECONDS = 7L * 24 * 60 * 60;
    /** 允许的最小 TTL：1 小时 */
    public static final long MIN_TTL_SECONDS = 60L * 60;
    /** 允许的最大 TTL：90 天 */
    public static final long MAX_TTL_SECONDS = 90L * 24 * 60 * 60;

    /** 同一用户最多保留的登录令牌数量 */
    private static final int MAX_TOKENS_PER_USER = 5;
    /** 用户令牌索引键比令牌本身多保留 1 天，避免令牌尚在而索引先过期 */
    private static final long UID_INDEX_BUFFER_SECONDS = 24L * 60 * 60;
    /** 保活闸门键存活时间（跨自然日自动清理） */
    private static final long KEEPALIVE_GATE_TTL_HOURS = 48L;
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    private static final DateTimeFormatter TIME_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter DATE_FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd");

    private final RedisTemplate<String, Object> kickRedisTemplate;

    public LoginTokenServiceImpl(@Qualifier("kickRedisTemplate") RedisTemplate<String, Object> kickRedisTemplate) {
        this.kickRedisTemplate = kickRedisTemplate;
    }

    // ==================== 令牌签发 ====================

    @Override
    public String createLoginToken(String uid, String name, String type, HttpServletRequest request, HttpServletResponse response) {
        long ttlSeconds = resolveDefaultTtlSeconds(uid);
        long now = System.currentTimeMillis();
        String token = UUID.randomUUID().toString().replace("-", "");
        String jti = generateJti();

        Map<String, String> tokenData = new HashMap<>();
        tokenData.put("uid", uid);
        tokenData.put("name", name);
        tokenData.put("type", type);
        tokenData.put("jti", jti);
        tokenData.put("createdAt", String.valueOf(now));
        tokenData.put("lastRenewAt", String.valueOf(now));
        tokenData.put("lastRenewDate", todayStr());
        tokenData.put("keepAliveCount", "0");
        tokenData.put("loginIp", resolveClientIp(request));
        tokenData.put("userAgent", abbreviate(request == null ? null : request.getHeader("User-Agent"), 160));

        String tokenKey = TOKEN_KEY_PREFIX + token;
        kickRedisTemplate.opsForHash().putAll(tokenKey, tokenData);
        kickRedisTemplate.expire(tokenKey, ttlSeconds, TimeUnit.SECONDS);

        // 同一用户最多保留 MAX_TOKENS_PER_USER 个令牌：超出后淘汰最旧的令牌并物理删除其会话键，
        // 避免旧实现只截断列表、列表外的旧令牌仍然有效的悬挂会话。
        String uidKey = UID_KEY_PREFIX + uid;
        kickRedisTemplate.opsForList().leftPush(uidKey, token);
        evictOverflowTokens(uidKey);
        ensureUidIndexTtl(uid, ttlSeconds);
        writeAuthCookie(response, token, ttlSeconds);
        log.info("签发登录令牌: uid={}, jti={}, ttl={}s", uid, jti, ttlSeconds);
        return token;
    }

    private void evictOverflowTokens(String uidKey) {
        Long size = kickRedisTemplate.opsForList().size(uidKey);
        while (size != null && size > MAX_TOKENS_PER_USER) {
            Object oldest = kickRedisTemplate.opsForList().rightPop(uidKey);
            if (oldest == null) {
                break;
            }
            kickRedisTemplate.delete(TOKEN_KEY_PREFIX + oldest);
            size = kickRedisTemplate.opsForList().size(uidKey);
        }
    }

    // ==================== 令牌设置查询 ====================

    @Override
    public Result getTokenSettings(HttpServletRequest request) {
        String token = readToken(request);
        Map<Object, Object> current = readTokenData(token);
        if (current == null) {
            return Result.fail("未登录或登录已过期，请重新登录");
        }
        String uid = str(current.get("uid"));
        String currentJti = ensureJti(token, current);
        long defaultTtl = resolveDefaultTtlSeconds(uid);
        String uidKey = UID_KEY_PREFIX + uid;

        List<Map<String, Object>> tokens = new ArrayList<>();
        for (Object item : readUidTokens(uid)) {
            String t = String.valueOf(item);
            Map<Object, Object> data = readTokenData(t);
            if (data == null) {
                // 令牌已过期或已被踢下线：顺手清理失效索引
                kickRedisTemplate.opsForList().remove(uidKey, 0, item);
                continue;
            }
            String jti = ensureJti(t, data);
            tokens.add(buildTokenView(t, data, jti, currentJti, defaultTtl));
        }
        // 当前设备排最前，其余按签发时间倒序
        tokens.sort((a, b) -> {
            boolean ca = Boolean.TRUE.equals(a.get("current"));
            boolean cb = Boolean.TRUE.equals(b.get("current"));
            if (ca != cb) {
                return ca ? -1 : 1;
            }
            return Long.compare((Long) b.get("createdAt"), (Long) a.get("createdAt"));
        });

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("defaultTtlSeconds", defaultTtl);
        data.put("minTtlSeconds", MIN_TTL_SECONDS);
        data.put("maxTtlSeconds", MAX_TTL_SECONDS);
        data.put("maxTokens", MAX_TOKENS_PER_USER);
        data.put("today", todayStr());
        data.put("serverTime", System.currentTimeMillis());
        data.put("currentJti", currentJti);
        data.put("tokenCount", tokens.size());
        data.put("tokens", tokens);
        return Result.success("查询成功", data);
    }

    private Map<String, Object> buildTokenView(String token, Map<Object, Object> data, String jti,
                                               String currentJti, long defaultTtl) {
        long now = System.currentTimeMillis();
        long ttlSeconds = effectiveTtlSeconds(data, defaultTtl);
        long remainingSeconds = remainingSeconds(token);
        long createdAt = parseLong(data.get("createdAt"), now);
        long lastRenewAt = parseLong(data.get("lastRenewAt"), createdAt);
        long keepAliveCount = parseLong(data.get("keepAliveCount"), 0);
        String lastRenewDate = str(data.get("lastRenewDate"));

        Map<String, Object> view = new LinkedHashMap<>();
        view.put("jti", jti);
        view.put("current", jti.equals(currentJti));
        view.put("createdAt", createdAt);
        view.put("createdTime", formatTime(createdAt));
        view.put("lastRenewAt", lastRenewAt);
        view.put("lastRenewTime", formatTime(lastRenewAt));
        view.put("lastRenewDate", lastRenewDate == null ? "" : lastRenewDate);
        view.put("renewedToday", todayStr().equals(lastRenewDate));
        view.put("keepAliveCount", keepAliveCount);
        view.put("ttlSeconds", ttlSeconds);
        view.put("customTtl", str(data.get("ttlSeconds")) != null);
        view.put("remainingSeconds", remainingSeconds);
        view.put("expiresAt", now + remainingSeconds * 1000L);
        view.put("expiresTime", formatTime(now + remainingSeconds * 1000L));
        view.put("loginIp", strOr(data.get("loginIp"), "未知"));
        view.put("userAgent", strOr(data.get("userAgent"), "未知设备"));
        return view;
    }

    // ==================== TTL 设置 ====================

    @Override
    public Result updateDefaultTtl(Long ttlSeconds, HttpServletRequest request, HttpServletResponse response) {
        String token = readToken(request);
        Map<Object, Object> current = readTokenData(token);
        if (current == null) {
            return Result.fail("未登录或登录已过期，请重新登录");
        }
        String invalid = validateTtl(ttlSeconds);
        if (invalid != null) {
            return Result.fail(invalid);
        }
        String uid = str(current.get("uid"));
        kickRedisTemplate.opsForValue().set(DEFAULT_TTL_KEY_PREFIX + uid, String.valueOf(ttlSeconds));

        // 未单独设置 TTL 的令牌跟随新的默认值：只延长、不缩短，
        // 避免把默认 TTL 调小时立刻缩短在线会话；新登录与后续保活会按新值生效。
        for (Object item : readUidTokens(uid)) {
            String t = String.valueOf(item);
            Map<Object, Object> data = readTokenData(t);
            if (data == null) {
                continue;
            }
            String customTtl = str(data.get("ttlSeconds"));
            if (customTtl != null) {
                continue; // 已单独设置 TTL，保持独立
            }
            long remaining = remainingSeconds(t);
            if (remaining < ttlSeconds) {
                kickRedisTemplate.expire(TOKEN_KEY_PREFIX + t, ttlSeconds, TimeUnit.SECONDS);
                ensureUidIndexTtl(uid, ttlSeconds);
                remaining = ttlSeconds;
            }
            if (t.equals(token)) {
                writeAuthCookie(response, token, remaining);
            }
        }
        log.info("修改默认登录令牌 TTL: uid={}, ttl={}s", uid, ttlSeconds);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("defaultTtlSeconds", ttlSeconds);
        return Result.success("默认登录令牌 TTL 已更新", data);
    }

    @Override
    public Result updateTokenTtl(String jti, Long ttlSeconds, HttpServletRequest request, HttpServletResponse response) {
        String token = readToken(request);
        Map<Object, Object> current = readTokenData(token);
        if (current == null) {
            return Result.fail("未登录或登录已过期，请重新登录");
        }
        if (jti == null || jti.isBlank()) {
            return Result.fail("令牌标识不能为空");
        }
        String invalid = validateTtl(ttlSeconds);
        if (invalid != null) {
            return Result.fail(invalid);
        }
        String uid = str(current.get("uid"));

        // 只能修改当前用户名下的令牌：遍历自己的令牌索引按 jti 匹配，避免越权修改他人令牌
        String targetToken = null;
        for (Object item : readUidTokens(uid)) {
            String t = String.valueOf(item);
            Map<Object, Object> data = readTokenData(t);
            if (data == null) {
                continue;
            }
            if (jti.equals(ensureJti(t, data))) {
                targetToken = t;
                break;
            }
        }
        if (targetToken == null) {
            return Result.fail("登录令牌不存在或已失效");
        }

        String tokenKey = TOKEN_KEY_PREFIX + targetToken;
        kickRedisTemplate.opsForHash().put(tokenKey, "ttlSeconds", String.valueOf(ttlSeconds));
        kickRedisTemplate.expire(tokenKey, ttlSeconds, TimeUnit.SECONDS);
        ensureUidIndexTtl(uid, ttlSeconds);
        if (targetToken.equals(token)) {
            writeAuthCookie(response, token, ttlSeconds);
        }
        log.info("修改单个登录令牌 TTL: uid={}, jti={}, ttl={}s", uid, jti, ttlSeconds);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("jti", jti);
        data.put("ttlSeconds", ttlSeconds);
        return Result.success("该登录令牌的 TTL 已更新", data);
    }

    // ==================== 每日保活 ====================

    @Override
    public Result keepAlive(HttpServletRequest request, HttpServletResponse response) {
        String token = readToken(request);
        Map<Object, Object> current = readTokenData(token);
        if (current == null) {
            return Result.fail("未登录或登录已过期，请重新登录");
        }
        String uid = str(current.get("uid"));
        String jti = ensureJti(token, current);
        long defaultTtl = resolveDefaultTtlSeconds(uid);
        long effectiveTtl = effectiveTtlSeconds(current, defaultTtl);
        String today = todayStr();

        // 滑动过期 + 每日一次：前端有本地日期标记做节流，这里再用 Redis SETNX 做权威闸门，
        // 保证同一令牌同一自然日只真正续期一次（多标签页/并发调用幂等返回，不重复写 Redis）。
        String gateKey = KEEPALIVE_GATE_PREFIX + jti + ":" + today;
        Boolean firstToday = kickRedisTemplate.opsForValue()
                .setIfAbsent(gateKey, "1", KEEPALIVE_GATE_TTL_HOURS, TimeUnit.HOURS);
        boolean renewed = Boolean.TRUE.equals(firstToday);

        long remaining = remainingSeconds(token);
        long now = System.currentTimeMillis();
        long keepAliveCount = parseLong(current.get("keepAliveCount"), 0);
        long lastRenewAt = parseLong(current.get("lastRenewAt"), 0);

        if (renewed) {
            long targetRemaining = Math.max(effectiveTtl, remaining); // 只延长、不缩短
            if (targetRemaining > remaining) {
                kickRedisTemplate.expire(TOKEN_KEY_PREFIX + token, targetRemaining, TimeUnit.SECONDS);
                ensureUidIndexTtl(uid, targetRemaining);
                remaining = targetRemaining;
            }
            keepAliveCount++;
            lastRenewAt = now;
            Map<String, String> updates = new HashMap<>();
            updates.put("lastRenewAt", String.valueOf(now));
            updates.put("lastRenewDate", today);
            updates.put("keepAliveCount", String.valueOf(keepAliveCount));
            kickRedisTemplate.opsForHash().putAll(TOKEN_KEY_PREFIX + token, updates);
            writeAuthCookie(response, token, remaining); // 同步刷新 HttpOnly Cookie 的 Max-Age
            log.info("登录令牌每日保活成功: uid={}, jti={}, ttl={}s, remaining={}s, count={}",
                    uid, jti, effectiveTtl, remaining, keepAliveCount);
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("renewed", renewed);
        data.put("today", today);
        data.put("renewDate", today);
        data.put("ttlSeconds", effectiveTtl);
        data.put("remainingSeconds", remaining);
        data.put("expiresAt", now + remaining * 1000L);
        data.put("lastRenewAt", lastRenewAt);
        data.put("lastRenewTime", formatTime(lastRenewAt));
        data.put("keepAliveCount", keepAliveCount);
        return Result.success(renewed ? "今日保活成功，登录有效期已延长" : "今日已完成保活，无需重复续期", data);
    }

    // ==================== 清空全部令牌 ====================

    @Override
    public Result clearAllTokens(HttpServletRequest request, HttpServletResponse response) {
        String token = readToken(request);
        Map<Object, Object> current = readTokenData(token);
        if (current == null) {
            return Result.fail("未登录或登录已过期，请重新登录");
        }
        String uid = str(current.get("uid"));
        int cleared = 0;
        for (Object item : readUidTokens(uid)) {
            if (Boolean.TRUE.equals(kickRedisTemplate.delete(TOKEN_KEY_PREFIX + item))) {
                cleared++;
            }
        }
        kickRedisTemplate.delete(UID_KEY_PREFIX + uid);
        clearAuthCookie(response);
        log.warn("用户清空全部登录令牌: uid={}, cleared={}", uid, cleared);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("clearedCount", cleared);
        return Result.success("已清空全部登录令牌，请重新登录", data);
    }

    // ==================== 内部工具方法 ====================

    private Map<Object, Object> readTokenData(String token) {
        if (token == null || token.isBlank()) {
            return null;
        }
        Map<Object, Object> data = kickRedisTemplate.opsForHash().entries(TOKEN_KEY_PREFIX + token);
        if (data == null || !data.containsKey("uid")) {
            return null;
        }
        return data;
    }

    private String readToken(HttpServletRequest request) {
        if (request == null || request.getCookies() == null) {
            return null;
        }
        for (Cookie c : request.getCookies()) {
            if (COOKIE_NAME.equals(c.getName())) {
                String val = c.getValue();
                if (val != null && !val.isBlank()) {
                    return val;
                }
            }
        }
        return null;
    }

    private List<Object> readUidTokens(String uid) {
        List<Object> list = kickRedisTemplate.opsForList().range(UID_KEY_PREFIX + uid, 0, -1);
        return list == null ? new ArrayList<>() : list;
    }

    private long resolveDefaultTtlSeconds(String uid) {
        if (uid == null || uid.isBlank()) {
            return DEFAULT_TTL_SECONDS;
        }
        try {
            Object raw = kickRedisTemplate.opsForValue().get(DEFAULT_TTL_KEY_PREFIX + uid);
            if (raw != null) {
                long v = Long.parseLong(String.valueOf(raw).trim());
                if (v >= MIN_TTL_SECONDS && v <= MAX_TTL_SECONDS) {
                    return v;
                }
            }
        } catch (Exception e) {
            log.warn("读取用户默认登录令牌 TTL 失败，回退默认值: uid={}, err={}", uid, e.getMessage());
        }
        return DEFAULT_TTL_SECONDS;
    }

    private long effectiveTtlSeconds(Map<Object, Object> data, long defaultTtlSeconds) {
        String custom = str(data.get("ttlSeconds"));
        if (custom != null) {
            try {
                long v = Long.parseLong(custom.trim());
                if (v >= MIN_TTL_SECONDS && v <= MAX_TTL_SECONDS) {
                    return v;
                }
            } catch (Exception ignored) {
            }
        }
        return defaultTtlSeconds;
    }

    private String validateTtl(Long ttlSeconds) {
        if (ttlSeconds == null) {
            return "TTL 不能为空";
        }
        if (ttlSeconds < MIN_TTL_SECONDS) {
            return "TTL 不能小于 1 小时";
        }
        if (ttlSeconds > MAX_TTL_SECONDS) {
            return "TTL 不能超过 90 天";
        }
        return null;
    }

    private long remainingSeconds(String token) {
        Long ttl = kickRedisTemplate.getExpire(TOKEN_KEY_PREFIX + token, TimeUnit.SECONDS);
        if (ttl == null || ttl < 0) {
            return 0L;
        }
        return ttl;
    }

    private void ensureUidIndexTtl(String uid, long tokenTtlSeconds) {
        String uidKey = UID_KEY_PREFIX + uid;
        long target = tokenTtlSeconds + UID_INDEX_BUFFER_SECONDS;
        Long current = kickRedisTemplate.getExpire(uidKey, TimeUnit.SECONDS);
        // current == -1 表示键未设置过期时间（视为无限长，不缩短）；-2 表示键不存在
        if (current == null || current == -2 || (current >= 0 && current < target)) {
            kickRedisTemplate.expire(uidKey, target, TimeUnit.SECONDS);
        }
    }

    /** 兼容升级前签发、尚无 jti 字段的旧令牌：首次访问时懒生成并回写 */
    private String ensureJti(String token, Map<Object, Object> data) {
        String jti = str(data.get("jti"));
        if (jti == null || jti.isBlank()) {
            jti = generateJti();
            kickRedisTemplate.opsForHash().put(TOKEN_KEY_PREFIX + token, "jti", jti);
            data.put("jti", jti);
        }
        return jti;
    }

    private String generateJti() {
        return UUID.randomUUID().toString().replace("-", "").substring(0, 12);
    }

    private void writeAuthCookie(HttpServletResponse response, String token, long maxAgeSeconds) {
        Cookie cookie = new Cookie(COOKIE_NAME, token);
        cookie.setHttpOnly(true);
        cookie.setPath("/");
        cookie.setMaxAge((int) Math.min(Integer.MAX_VALUE, Math.max(0L, maxAgeSeconds)));
        try {
            cookie.setAttribute("SameSite", "Lax");
        } catch (Exception ignored) {
        }
        response.addCookie(cookie);
    }

    private void clearAuthCookie(HttpServletResponse response) {
        Cookie cookie = new Cookie(COOKIE_NAME, "");
        cookie.setHttpOnly(true);
        cookie.setPath("/");
        cookie.setMaxAge(0);
        try {
            cookie.setAttribute("SameSite", "Lax");
        } catch (Exception ignored) {
        }
        response.addCookie(cookie);
    }

    private String resolveClientIp(HttpServletRequest request) {
        if (request == null) {
            return "未知";
        }
        String ip = request.getHeader("X-Forwarded-For");
        if (ip != null && !ip.isBlank() && !"unknown".equalsIgnoreCase(ip)) {
            return ip.split(",")[0].trim();
        }
        ip = request.getHeader("X-Real-IP");
        if (ip != null && !ip.isBlank() && !"unknown".equalsIgnoreCase(ip)) {
            return ip.trim();
        }
        String remote = request.getRemoteAddr();
        return (remote == null || remote.isBlank()) ? "未知" : remote;
    }

    private String abbreviate(String value, int maxLen) {
        if (value == null || value.isBlank()) {
            return "未知设备";
        }
        String v = value.trim();
        return v.length() <= maxLen ? v : v.substring(0, maxLen) + "…";
    }

    private String todayStr() {
        return LocalDate.now(ZONE).format(DATE_FMT);
    }

    private String formatTime(long epochMillis) {
        if (epochMillis <= 0) {
            return "";
        }
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(epochMillis), ZONE).format(TIME_FMT);
    }

    private String str(Object value) {
        return value == null ? null : String.valueOf(value);
    }

    private String strOr(Object value, String fallback) {
        String s = str(value);
        return (s == null || s.isBlank()) ? fallback : s;
    }

    private long parseLong(Object value, long fallback) {
        if (value == null) {
            return fallback;
        }
        try {
            return Long.parseLong(String.valueOf(value).trim());
        } catch (Exception e) {
            return fallback;
        }
    }
}
