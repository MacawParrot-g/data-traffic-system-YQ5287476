package org.example.service.impl;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.example.service.TestHistoryService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

/**
 * 测试历史服务实现。
 *
 * 存储结构：Redis 0 号库，每个用户一个有序集合 key = "test:history:{username}"，
 * member 为条目 JSON，score 为写入时间戳（毫秒）。这样既能按时间顺序做「焚毁最早的」
 * （ZREMRANGEBYRANK 保留最新 200 条），又能在每条 JSON 内自带 expireAt 实现「每条独立 TTL」，
 * 读取时惰性剔除已过期条目，同时给整个 key 兜底设置 TTL 以便长期空闲时自动回收内存。
 *
 * Redis 不可用时降级为进程内 ConcurrentHashMap 缓存（同样 200 条上限 + TTL 过滤），
 * 保证功能不因 Redis 抖动而中断（与 DevHistoryServiceImpl 一致的容错理念）。
 */
@Service
public class TestHistoryServiceImpl implements TestHistoryService {

    private static final Logger log = LoggerFactory.getLogger(TestHistoryServiceImpl.class);

    private static final String KEY_PREFIX = "test:history:";
    /** 每人历史条数上限 */
    private static final int MAX_ENTRIES = 200;
    /** 默认 TTL：9 小时 */
    private static final long DEFAULT_TTL_SECONDS = 9 * 60 * 60L;
    /** 最小 TTL：10 分钟 */
    private static final long MIN_TTL_SECONDS = 10 * 60L;
    /** 最大 TTL：30 天 */
    private static final long MAX_TTL_SECONDS = 30 * 24 * 60 * 60L;

    @Autowired
    @Qualifier("testHistoryRedisTemplate")
    private RedisTemplate<String, Object> redisTemplate;

    private final ObjectMapper objectMapper = new ObjectMapper();

    /** Redis 不可用时的本地降级缓存：username -> 条目列表（按 createTime 升序） */
    private final ConcurrentHashMap<String, List<Map<String, Object>>> localStore = new ConcurrentHashMap<>();
    private volatile boolean redisDown = false;

    // ============================ 写入 ============================

    @Override
    public void addRecord(String username, Map<String, Object> record, long ttlSeconds) {
        if (username == null || username.trim().isEmpty()) {
            username = "anonymous";
        }
        long ttl = clampTtl(ttlSeconds);
        long now = System.currentTimeMillis();

        // 补齐元数据（id 供删除、createTime 排序、expireAt 独立 TTL、applyTime 供去重间隔）
        record.put("id", UUID.randomUUID().toString().replace("-", ""));
        record.put("createTime", now);
        record.put("expireAt", now + ttl * 1000L);
        record.put("ttlSeconds", ttl);

        if (isRedisAvailable()) {
            try {
                String key = KEY_PREFIX + username;
                String json = objectMapper.writeValueAsString(record);
                redisTemplate.opsForZSet().add(key, json, now);
                pruneAndTouchTtl(key, now);
                redisDown = false;
                return;
            } catch (Exception e) {
                log.warn("写入测试历史到 Redis 失败，降级本地缓存: {}", e.getMessage());
                redisDown = true;
            }
        } else {
            redisDown = true;
        }
        // 本地降级
        addLocal(username, record, now);
    }

    // ============================ 查询 ============================

    @Override
    public Map<String, Object> getHistory(String username, String bundleId, String keyword,
                                          String dateFrom, String dateTo, int page, int size) {
        List<Map<String, Object>> all = loadAll(username); // 已按 createTime 升序、已剔除过期
        long[] range = parseDateRange(dateFrom, dateTo);

        List<Map<String, Object>> filtered = new ArrayList<>();
        String kw = keyword == null ? "" : keyword.trim().toLowerCase();
        String bid = bundleId == null ? "" : bundleId.trim().toLowerCase();
        for (Map<String, Object> m : all) {
            if (range != null && !inRange(longOf(m.get("createTime")), range)) continue;
            String itemBundle = str(m.get("bundleId")).toLowerCase();
            if (!bid.isEmpty() && !itemBundle.contains(bid)) continue;
            if (!kw.isEmpty() && !matchesKeyword(m, kw)) continue;
            filtered.add(m);
        }
        // 最新在前
        filtered.sort((a, b) -> Long.compare(longOf(b.get("createTime")), longOf(a.get("createTime"))));

        int total = filtered.size();
        if (page < 1) page = 1;
        if (size < 1) size = 20;
        int from = Math.min((page - 1) * size, total);
        int to = Math.min(from + size, total);
        List<Map<String, Object>> pageList = new ArrayList<>(filtered.subList(from, to));

        Map<String, Object> result = new LinkedHashMap<>();
        result.put("list", pageList);
        result.put("total", total);
        result.put("page", page);
        result.put("size", size);
        result.put("redisAvailable", !redisDown);
        return result;
    }

    @Override
    public Map<String, Object> duplicateCheck(String username, String bundleId) {
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("duplicate", false);
        result.put("count", 0);
        if (bundleId == null || bundleId.trim().isEmpty()) {
            return result;
        }
        String bid = bundleId.trim().toLowerCase();
        List<Map<String, Object>> all = loadAll(username);
        List<Map<String, Object>> matched = new ArrayList<>();
        for (Map<String, Object> m : all) {
            if (bid.equalsIgnoreCase(str(m.get("bundleId")))) {
                matched.add(m);
            }
        }
        result.put("count", matched.size());
        if (!matched.isEmpty()) {
            // 取最近一次（createTime 最大）
            matched.sort((a, b) -> Long.compare(longOf(b.get("createTime")), longOf(a.get("createTime"))));
            Map<String, Object> last = matched.get(0);
            result.put("duplicate", true);
            result.put("entry", last);
            result.put("lastApplyTime", last.get("applyTime"));
            result.put("lastCreateTime", last.get("createTime"));
            result.put("lastRecordData", last.get("record_data"));
        }
        return result;
    }

    @Override
    public Map<String, Object> report(String username, String dateFrom, String dateTo) {
        List<Map<String, Object>> all = loadAll(username);
        long[] range = parseDateRange(dateFrom, dateTo);

        Map<String, int[]> counter = new LinkedHashMap<>(); // bundleId -> [count]
        Map<String, Long> lastTime = new HashMap<>();
        Map<String, String> lastApply = new HashMap<>();
        for (Map<String, Object> m : all) {
            long ct = longOf(m.get("createTime"));
            if (range != null && !inRange(ct, range)) continue;
            String bid = str(m.get("bundleId"));
            if (bid.isEmpty()) bid = "(未知 Bundle)";
            counter.computeIfAbsent(bid, k -> new int[]{0})[0]++;
            lastTime.merge(bid, ct, Math::max);
            String ap = str(m.get("applyTime"));
            if (!ap.isEmpty()) lastApply.put(bid, ap);
        }
        List<Map<String, Object>> list = new ArrayList<>();
        for (Map.Entry<String, int[]> e : counter.entrySet()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("bundleId", e.getKey());
            row.put("count", e.getValue()[0]);
            row.put("lastTime", lastTime.get(e.getKey()));
            row.put("lastApplyTime", lastApply.get(e.getKey()));
            list.add(row);
        }
        // 次数多的在前，次数相同按最近时间倒序
        list.sort((a, b) -> {
            int ca = (int) a.get("count");
            int cb = (int) b.get("count");
            if (ca != cb) return Integer.compare(cb, ca);
            return Long.compare(longOf(b.get("lastTime")), longOf(a.get("lastTime")));
        });
        Map<String, Object> result = new LinkedHashMap<>();
        result.put("list", list);
        result.put("total", list.size());
        return result;
    }

    @Override
    public void clearHistory(String username) {
        if (isRedisAvailable()) {
            try {
                redisTemplate.delete(KEY_PREFIX + username);
                redisDown = false;
            } catch (Exception e) {
                log.warn("清空测试历史失败: {}", e.getMessage());
                redisDown = true;
            }
        }
        localStore.remove(username == null ? "anonymous" : username);
    }

    @Override
    public void deleteRecord(String username, String id) {
        if (id == null || id.trim().isEmpty()) return;
        String user = username == null ? "anonymous" : username;
        if (isRedisAvailable()) {
            try {
                String key = KEY_PREFIX + user;
                Set<ZSetOperations.TypedTuple<Object>> tuples = redisTemplate.opsForZSet().rangeWithScores(key, 0, -1);
                if (tuples != null) {
                    for (ZSetOperations.TypedTuple<Object> t : tuples) {
                        Object v = t.getValue();
                        String json = v == null ? null : v.toString();
                        if (json == null) continue;
                        Map<String, Object> m = objectMapper.readValue(json, new TypeReference<>() {});
                        if (id.equals(str(m.get("id")))) {
                            redisTemplate.opsForZSet().remove(key, v);
                            return;
                        }
                    }
                }
                return;
            } catch (Exception e) {
                log.warn("删除测试历史失败: {}", e.getMessage());
                redisDown = true;
            }
        }
        // 本地降级
        List<Map<String, Object>> local = localStore.get(user);
        if (local != null) {
            local.removeIf(m -> id.equals(str(m.get("id"))));
        }
    }

    @Override
    public boolean isRedisAvailable() {
        try {
            if (redisTemplate.getConnectionFactory() == null) return false;
            var connection = redisTemplate.getConnectionFactory().getConnection();
            try {
                return connection.ping() != null;
            } finally {
                connection.close();
            }
        } catch (Exception e) {
            return false;
        }
    }

    // ============================ 内部工具 ============================

    private long clampTtl(long ttl) {
        if (ttl <= 0) return DEFAULT_TTL_SECONDS;
        return Math.max(MIN_TTL_SECONDS, Math.min(MAX_TTL_SECONDS, ttl));
    }

    /** 剔除过期条目、限制条数上限、并给 key 兜底设置 TTL */
    private void pruneAndTouchTtl(String key, long now) throws Exception {
        Set<ZSetOperations.TypedTuple<Object>> tuples = redisTemplate.opsForZSet().rangeWithScores(key, 0, -1);
        if (tuples == null || tuples.isEmpty()) return;

        List<Object[]> entries = new ArrayList<>(); // [score(Long), member(Object)]
        int expiredRemoved = 0;
        long maxExpireAt = now;
        for (ZSetOperations.TypedTuple<Object> t : tuples) {
            Object member = t.getValue();
            double score = t.getScore() == null ? 0 : t.getScore();
            long expireAt = now;
            try {
                String json = member == null ? null : member.toString();
                if (json != null) {
                    Map<String, Object> m = objectMapper.readValue(json, new TypeReference<>() {});
                    expireAt = longOf(m.get("expireAt"));
                }
            } catch (Exception ignore) {
            }
            if (expireAt <= now) {
                // 已过期，删除
                redisTemplate.opsForZSet().remove(key, member);
                expiredRemoved++;
                continue;
            }
            entries.add(new Object[]{(long) score, member});
            if (expireAt > maxExpireAt) maxExpireAt = expireAt;
        }

        // 超出上限则删除最早的（score 最小）
        if (entries.size() > MAX_ENTRIES) {
            entries.sort(Comparator.comparingLong(a -> (Long) a[0]));
            int removeCount = entries.size() - MAX_ENTRIES;
            for (int i = 0; i < removeCount; i++) {
                redisTemplate.opsForZSet().remove(key, entries.get(i)[1]);
            }
            entries = entries.subList(removeCount, entries.size());
        }

        // 兜底整键 TTL：取剩余条目中最晚的过期时间，空闲到全部过期后自动回收
        redisTemplate.expire(key, Math.max(1, (maxExpireAt - now) / 1000), TimeUnit.SECONDS);
    }

    /** 读取某用户全部未过期条目，按 createTime 升序 */
    private List<Map<String, Object>> loadAll(String username) {
        String user = username == null ? "anonymous" : username;
        long now = System.currentTimeMillis();
        if (isRedisAvailable()) {
            try {
                String key = KEY_PREFIX + user;
                Set<ZSetOperations.TypedTuple<Object>> tuples = redisTemplate.opsForZSet().rangeWithScores(key, 0, -1);
                List<Map<String, Object>> result = new ArrayList<>();
                if (tuples != null) {
                    for (ZSetOperations.TypedTuple<Object> t : tuples) {
                        Object v = t.getValue();
                        String json = v == null ? null : v.toString();
                        if (json == null) continue;
                        try {
                            Map<String, Object> m = objectMapper.readValue(json, new TypeReference<>() {});
                            if (longOf(m.get("expireAt")) > now) result.add(m);
                        } catch (Exception e) {
                            log.warn("解析测试历史条目失败: {}", e.getMessage());
                        }
                    }
                }
                result.sort(Comparator.comparingLong(a -> longOf(a.get("createTime"))));
                redisDown = false;
                return result;
            } catch (Exception e) {
                log.warn("读取测试历史失败: {}", e.getMessage());
                redisDown = true;
            }
        } else {
            redisDown = true;
        }
        // 本地降级
        List<Map<String, Object>> local = localStore.get(user);
        if (local == null) return new ArrayList<>();
        List<Map<String, Object>> copy = new ArrayList<>();
        for (Map<String, Object> m : local) {
            if (longOf(m.get("expireAt")) > now) copy.add(m);
        }
        copy.sort(Comparator.comparingLong(a -> longOf(a.get("createTime"))));
        return copy;
    }

    private void addLocal(String username, Map<String, Object> record, long now) {
        List<Map<String, Object>> list = localStore.computeIfAbsent(username, k -> new ArrayList<>());
        synchronized (list) {
            list.add(record);
            list.sort(Comparator.comparingLong(a -> longOf(a.get("createTime"))));
            if (list.size() > MAX_ENTRIES) {
                list.subList(0, list.size() - MAX_ENTRIES).clear();
            }
        }
    }

    private boolean matchesKeyword(Map<String, Object> m, String kwLower) {
        String[] keys = {"bundleId", "remark", "ascribe", "exception_type", "record_data", "URL", "recorder"};
        for (String k : keys) {
            if (str(m.get(k)).toLowerCase().contains(kwLower)) return true;
        }
        return false;
    }

    private long[] parseDateRange(String dateFrom, String dateTo) {
        if ((dateFrom == null || dateFrom.isEmpty()) && (dateTo == null || dateTo.isEmpty())) {
            return null;
        }
        ZoneId zone = ZoneId.systemDefault();
        long start = 0L;
        long end = Long.MAX_VALUE;
        if (dateFrom != null && !dateFrom.isEmpty()) {
            try {
                start = LocalDate.parse(dateFrom.trim()).atStartOfDay(zone).toInstant().toEpochMilli();
            } catch (Exception ignore) {
            }
        }
        if (dateTo != null && !dateTo.isEmpty()) {
            try {
                end = LocalDate.parse(dateTo.trim()).plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1;
            } catch (Exception ignore) {
            }
        }
        return new long[]{start, end};
    }

    private boolean inRange(long ts, long[] range) {
        return ts >= range[0] && ts <= range[1];
    }

    private long longOf(Object o) {
        if (o == null) return 0L;
        if (o instanceof Number) return ((Number) o).longValue();
        try {
            return Long.parseLong(o.toString());
        } catch (Exception e) {
            return 0L;
        }
    }

    private String str(Object o) {
        return o == null ? "" : o.toString();
    }
}
