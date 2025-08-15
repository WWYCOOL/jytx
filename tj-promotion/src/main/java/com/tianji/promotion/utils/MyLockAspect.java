package com.tianji.promotion.utils;

import com.tianji.common.exceptions.BizIllegalException;
import lombok.RequiredArgsConstructor;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.redisson.api.RLock;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Component;

@Aspect
@Component
@RequiredArgsConstructor
public class MyLockAspect implements Ordered {

    private final MyLockFactory myLockFactory;

    @Around("@annotation(myLock)")
    public Object tryLock(ProceedingJoinPoint point, MyLock myLock) throws Throwable {
        //工厂模式获取锁对象
        RLock lock = myLockFactory.getLock(myLock.lockType(), myLock.name());
        //根据策略模式获取锁
        boolean isLock = myLock.myLockStrategy().tryLock(lock, myLock);
//        boolean isLock = lock.tryLock(myLock.leaseTime(), myLock.waitTime(), myLock.unit());
        if (!isLock) {
            throw new BizIllegalException("请求太频繁");
        }
        try {
            return point.proceed();
        } finally {
            lock.unlock();
        }
    }

    @Override
    public int getOrder() {
        return 0;
    }
}
