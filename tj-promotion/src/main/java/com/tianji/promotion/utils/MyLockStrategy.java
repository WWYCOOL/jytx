package com.tianji.promotion.utils;

import org.redisson.api.RLock;

//基于枚举的策略模式
public enum MyLockStrategy {
    //快速结束
    skip_fast() {
        @Override
        public boolean tryLock(RLock Lock, MyLock prop) throws InterruptedException {
            return Lock.tryLock(0, prop.leaseTime(), prop.unit());
        }
    },
    //快速失败
    fail_fast() {
        @Override
        public boolean tryLock(RLock Lock, MyLock prop) throws InterruptedException {
            boolean isLock = Lock.tryLock(0, prop.leaseTime(), prop.unit());
            if (!isLock) {
                throw new InterruptedException("操作频繁");
            }
            return true;

        }
    },
    //无限重试
    keep_trying() {
        @Override
        public boolean tryLock(RLock Lock, MyLock prop) {
            Lock.lock(prop.leaseTime(), prop.unit());
            return true;
        }
    },
    //重试超时后结束
    skip_after_retry_timeout() {
        @Override
        public boolean tryLock(RLock Lock, MyLock prop) throws InterruptedException {
            return Lock.tryLock(prop.waitTime(), prop.leaseTime(), prop.unit());
        }
    },
    //重试超时后失败
    fail_after_retry_timeout() {
        @Override
        public boolean tryLock(RLock Lock, MyLock prop) throws InterruptedException {
            boolean isLock = Lock.tryLock(prop.waitTime(), prop.leaseTime(), prop.unit());
            if (!isLock) {
                throw new InterruptedException("操作频繁");
            }
            return true;
        }
    },
    ;

    abstract boolean tryLock(RLock Lock, MyLock prop) throws InterruptedException;
}
