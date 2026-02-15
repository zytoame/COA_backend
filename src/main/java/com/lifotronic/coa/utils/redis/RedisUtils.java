package com.lifotronic.coa.utils.redis;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

@Slf4j
@Component
public class RedisUtils {
    private final RedisTemplate<String, Object> redisTemplate;
    private final Map<String, LocalCacheValue> localCache = new ConcurrentHashMap<>();

    @Autowired
    public RedisUtils(@Autowired(required = false) RedisTemplate<String, Object> redisTemplate) {
        this.redisTemplate = redisTemplate;
    }

    // 本地缓存值对象
    private static class LocalCacheValue {
        private final Object value;
        private volatile long expireAtMs;

        private LocalCacheValue(Object value, long expireAtMs) {
            this.value = value;
            this.expireAtMs = expireAtMs;
        }
    }

    // 检查Redis是否可用
    private boolean redisAvailable() {
        return this.redisTemplate != null;
    }

    // 本地缓存存储
    private void localPut(String key, Object value, long timeout, TimeUnit unit) {
        long now = System.currentTimeMillis();
        long ttlMs;
        try {
            ttlMs = unit.toMillis(timeout);
        } catch (Exception e) {
            ttlMs = 0L;
        }
        long expireAt = ttlMs <= 0 ? 0L : now + ttlMs;
        localCache.put(key, new LocalCacheValue(value, expireAt));
    }

    // 本地缓存获取
    private LocalCacheValue localGetValue(String key) {
        LocalCacheValue v = localCache.get(key);
        if (v == null) {
            return null;
        }
        if (v.expireAtMs > 0 && v.expireAtMs <= System.currentTimeMillis()) {
            localCache.remove(key);
            return null;
        }
        return v;
    }

    // 本地缓存设置过期时间
    private boolean localExpire(String key, long timeout, TimeUnit unit) {
        LocalCacheValue v = localGetValue(key);
        if (v == null) {
            return false;
        }
        long now = System.currentTimeMillis();
        long ttlMs;
        try {
            ttlMs = unit.toMillis(timeout);
        } catch (Exception e) {
            ttlMs = 0L;
        }
        v.expireAtMs = ttlMs <= 0 ? 0L : now + ttlMs;
        return true;
    }

    /**
     * 设置缓存
     */
    public void set(String key, Object value, long expireUserToken) {
        if (redisAvailable()) {
            try {
                redisTemplate.opsForValue().set(key, value, expireUserToken, TimeUnit.DAYS);
                return;
            } catch (Exception e) {
                log.warn("Redis不可用，自动降级为本地缓存。key={}, err={}", key, e.getMessage());
            }
        }
        localPut(key, value, expireUserToken, TimeUnit.DAYS);
    }

    /**
     * 设置缓存带过期时间
     */
    public void set(String key, Object value, long timeout, TimeUnit unit) {
        if (redisAvailable()) {
            try {
                redisTemplate.opsForValue().set(key, value, timeout, unit);
                return;
            } catch (Exception e) {
                log.warn("Redis不可用，自动降级为本地缓存。key={}, err={}", key, e.getMessage());
            }
        }
        localPut(key, value, timeout, unit);
    }

    /**
     * 原子写入：仅当key不存在时才写入（用于防重放、幂等控制等场景）
     *
     * @return true-写入成功（之前不存在）；false-key已存在（写入失败）
     */
    public Boolean setIfAbsent(String key, Object value, long timeout, TimeUnit unit) {
        if (redisAvailable()) {
            try {
                return redisTemplate.opsForValue().setIfAbsent(key, value, timeout, unit);
            } catch (Exception e) {
                log.warn("Redis不可用，自动降级为本地缓存。key={}, err={}", key, e.getMessage());
            }
        }

        // 本地缓存降级：用同步块实现最小原子性（同一进程内）
        synchronized (localCache) {
            if (localGetValue(key) != null) {
                return false;
            }
            localPut(key, value, timeout, unit);
            return true;
        }
    }

    /**
     * 获取缓存
     */
    public Object get(String key) {
        if (redisAvailable()) {
            try {
                return redisTemplate.opsForValue().get(key);
            } catch (Exception e) {
                log.warn("Redis不可用，自动降级为本地缓存。key={}, err={}", key, e.getMessage());
            }
        }
        LocalCacheValue v = localGetValue(key);
        return v == null ? null : v.value;
    }

    /**
     * 删除缓存
     */
    public Boolean delete(String key) {
        if (redisAvailable()) {
            try {
                return redisTemplate.delete(key);
            } catch (Exception e) {
                log.warn("Redis不可用，自动降级为本地缓存。key={}, err={}", key, e.getMessage());
            }
        }
        return localCache.remove(key) != null;
    }

    /**
     * 判断key是否存在
     */
    public Boolean hasKey(String key) {
        if (redisAvailable()) {
            try {
                return redisTemplate.hasKey(key);
            } catch (Exception e) {
                log.warn("Redis不可用，自动降级为本地缓存。key={}, err={}", key, e.getMessage());
            }
        }
        return localGetValue(key) != null;
    }

    /**
     * 设置过期时间
     */
    public Boolean expire(String key, long timeout, TimeUnit unit) {
        if (redisAvailable()) {
            try {
                return redisTemplate.expire(key, timeout, unit);
            } catch (Exception e) {
                log.warn("Redis不可用，自动降级为本地缓存。key={}, err={}", key, e.getMessage());
            }
        }
        return localExpire(key, timeout, unit);
    }

    /**
     * 获取剩余过期时间
     */
    public Long getExpire(String key, TimeUnit unit) {
        try {
            if (redisAvailable()) {
                try {
                    return redisTemplate.getExpire(key, unit);
                } catch (Exception e) {
                    log.warn("Redis不可用，自动降级为本地缓存。key={}, err={}", key, e.getMessage());
                }
            }

            LocalCacheValue v = localGetValue(key);
            if (v == null) {
                return -2L;
            }
            if (v.expireAtMs <= 0) {
                return -1L;
            }
            long ttlMs = v.expireAtMs - System.currentTimeMillis();
            if (ttlMs <= 0) {
                localCache.remove(key);
                return -2L;
            }
            return unit.convert(ttlMs, TimeUnit.MILLISECONDS);
        } catch (Exception e) {
            log.error("Redis获取过期时间失败 key: {}", key, e);
            return -1L;
        }
    }
}
