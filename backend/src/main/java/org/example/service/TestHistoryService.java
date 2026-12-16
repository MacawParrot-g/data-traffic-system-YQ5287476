package org.example.service;

import java.util.Map;

/**
 * 测试历史服务：按用户记录每天测试过的应用。
 * 数据存放 Redis 0 号库，每人至多 200 条（超出自动焚毁最早的），
 * 每条独立 TTL（默认 9 小时，可自定义 10 分钟 ~ 30 天）。
 */
public interface TestHistoryService {

    /**
     * 写入一条测试历史记录。
     *
     * @param username   记录人（用户隔离维度）
     * @param record     条目内容（字段与落库 MySQL 的数据条目一致）
     * @param ttlSeconds 该条目的存活秒数，会被裁剪到 [600, 2592000]；<=0 时用默认 9 小时
     */
    void addRecord(String username, Map<String, Object> record, long ttlSeconds);

    /**
     * 查询当前用户的历史（已剔除过期条目），支持按 bundleId/关键字/记录日期区间过滤，最新在前。
     *
     * @return 含 list / total 的 Map
     */
    Map<String, Object> getHistory(String username, String bundleId, String keyword,
                                   String dateFrom, String dateTo, int page, int size);

    /**
     * 去重比对：给定 bundleId，返回该用户历史里最近一次同 bundleId 的记录（若存在）。
     *
     * @return 含 duplicate / count / lastApplyTime / lastCreateTime / entry 的 Map
     */
    Map<String, Object> duplicateCheck(String username, String bundleId);

    /**
     * 报告：统计划定时间区间内每个 bundleId 出现的次数。
     *
     * @return 含 list（[{bundleId, count, lastTime, lastApplyTime}]）/ total 的 Map
     */
    Map<String, Object> report(String username, String dateFrom, String dateTo);

    /** 清空当前用户全部测试历史 */
    void clearHistory(String username);

    /** 按条目 id 删除单条测试历史 */
    void deleteRecord(String username, String id);

    /** Redis 是否可用（不可用时降级到本地内存缓存） */
    boolean isRedisAvailable();
}
