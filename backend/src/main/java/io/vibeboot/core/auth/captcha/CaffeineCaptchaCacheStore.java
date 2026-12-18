package io.vibeboot.core.auth.captcha;

import cloud.tianai.captcha.cache.CacheStore;
import cloud.tianai.captcha.common.AnyMap;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Expiry;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * 基于 Caffeine 的 Tianai 验证码缓存适配器，支持按 Key 独立 TTL 过期与原子读取删除。
 */
public class CaffeineCaptchaCacheStore implements CacheStore {

    private record CacheEntry(Object value, long ttlNanos) {
    }

    private final Cache<String, CacheEntry> cache = Caffeine.newBuilder()
            .maximumSize(20_000)
            .expireAfter(new Expiry<String, CacheEntry>() {
                @Override
                public long expireAfterCreate(String key, CacheEntry entry, long currentTime) {
                    return entry.ttlNanos();
                }

                @Override
                public long expireAfterUpdate(String key, CacheEntry entry, long currentTime, long currentDuration) {
                    return entry.ttlNanos();
                }

                @Override
                public long expireAfterRead(String key, CacheEntry entry, long currentTime, long currentDuration) {
                    return currentDuration;
                }
            })
            .build();

    /**
     * 读取缓存映射对象。
     *
     * @param key 缓存键
     * @return 缓存数据，不存在时返回 null
     */
    @Override
    @SuppressWarnings("unchecked")
    public AnyMap getCache(String key) {
        CacheEntry entry = cache.getIfPresent(key);
        if (entry == null || !(entry.value() instanceof Map<?, ?> map)) {
            return null;
        }
        return new AnyMap((Map<String, Object>) map);
    }

    /**
     * 原子读取并立即删除缓存（保证挑战单次消费不重放）。
     *
     * @param key 缓存键
     * @return 缓存数据，不存在时返回 null
     */
    @Override
    @SuppressWarnings("unchecked")
    public AnyMap getAndRemoveCache(String key) {
        CacheEntry entry = cache.asMap().remove(key);
        if (entry == null || !(entry.value() instanceof Map<?, ?> map)) {
            return null;
        }
        return new AnyMap((Map<String, Object>) map);
    }

    /**
     * 写入缓存并指定有效期。
     *
     * @param key      缓存键
     * @param data     数据映射
     * @param expire   有效期数值
     * @param timeUnit 时间单位
     * @return 是否写入成功
     */
    @Override
    public boolean setCache(String key, AnyMap data, Long expire, TimeUnit timeUnit) {
        long ttlNanos = Math.max(TimeUnit.SECONDS.toNanos(1), timeUnit.toNanos(expire));
        cache.put(key, new CacheEntry(new LinkedHashMap<>(data), ttlNanos));
        return true;
    }

    /**
     * 对数值型缓存执行自增计数。
     *
     * @param key      缓存键
     * @param delta    增量
     * @param expire   有效期数值
     * @param timeUnit 时间单位
     * @return 自增后的结果值
     */
    @Override
    public Long incr(String key, long delta, Long expire, TimeUnit timeUnit) {
        long ttlNanos = Math.max(TimeUnit.SECONDS.toNanos(1), timeUnit.toNanos(expire));
        CacheEntry computed = cache.asMap().compute(key, (k, existing) -> {
            if (existing == null || !(existing.value() instanceof AtomicLong counter)) {
                return new CacheEntry(new AtomicLong(delta), ttlNanos);
            }
            counter.addAndGet(delta);
            return existing;
        });
        return ((AtomicLong) computed.value()).get();
    }

    /**
     * 读取数值型缓存。
     *
     * @param key 缓存键
     * @return 数值，不存在时返回 null
     */
    @Override
    public Long getLong(String key) {
        CacheEntry entry = cache.getIfPresent(key);
        if (entry == null) {
            return null;
        }
        if (entry.value() instanceof AtomicLong counter) {
            return counter.get();
        }
        if (entry.value() instanceof Number num) {
            return num.longValue();
        }
        return null;
    }

    /**
     * 清理本地缓存。
     */
    @Override
    public void close() {
        cache.invalidateAll();
    }
}
