package com.tianji.promotion.utils;

import com.tianji.promotion.enums.LockType;
import lombok.RequiredArgsConstructor;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.redisson.api.RLock;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.locks.AbstractQueuedSynchronizer;
import java.util.function.Function;

@Component
//@RequiredArgsConstructor
public class MyLockFactory {
    private final Map<LockType, Function<String, RLock>> lockHandlers;


    public MyLockFactory(RedissonClient redissonClient) {
        this.lockHandlers = new EnumMap<>(LockType.class);
        lockHandlers.put(LockType.FAIR_LOCK, redissonClient::getFairLock);
        lockHandlers.put(LockType.RE_ENTRANT_LOCK, redissonClient::getFairLock);
        lockHandlers.put(LockType.READ_LOCK, name -> redissonClient.getReadWriteLock(name).readLock());
        lockHandlers.put(LockType.WRITE_LOCK, name -> redissonClient.getReadWriteLock(name).writeLock());
    }

    public RLock getLock(LockType lockType, String name) {

        return lockHandlers.get(lockType).apply(name);
    }
}
