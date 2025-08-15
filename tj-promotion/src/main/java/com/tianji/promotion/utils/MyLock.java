package com.tianji.promotion.utils;


import com.tianji.promotion.enums.LockType;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.util.concurrent.TimeUnit;

@Retention(RetentionPolicy.RUNTIME)
@Target(ElementType.METHOD)
public @interface MyLock {
    //锁名称
    String name();

    //等待时间
    long waitTime() default 1;

    //超时时间
    long leaseTime() default -1;

    //时间类型
    TimeUnit unit() default TimeUnit.SECONDS;

    //锁类型
    LockType lockType() default LockType.RE_ENTRANT_LOCK;

    //锁策略
    MyLockStrategy myLockStrategy() default MyLockStrategy.fail_after_retry_timeout;
}
