package com.tianji.promotion.utils;

import com.tianji.common.utils.BooleanUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

//redis分布式锁

@RequiredArgsConstructor
public class RedisLock {
    private final String key;
    private final StringRedisTemplate redisTemplate;

    //尝试获取锁
    public boolean tryLock(Long time, TimeUnit unit) {
        String value = Thread.currentThread().getName();
        //设置锁名称，线程名，过期时间，时间单位
        Boolean success = redisTemplate.opsForValue().setIfAbsent(key, value, time, unit);
        return BooleanUtils.isTrue(success);
    }

    //删除锁
    public void unlock() {
        redisTemplate.delete(key);
    }
}
