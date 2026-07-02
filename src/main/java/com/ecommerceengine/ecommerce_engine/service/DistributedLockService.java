package com.ecommerceengine.ecommerce_engine.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Service;

import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

@Service
@RequiredArgsConstructor
@Slf4j
public class DistributedLockService {

    private final RedissonClient redissonClient;


    public <T> T executeWithLock(String lockKey,
                                 long waitTime,
                                 long leaseTime,
                                 TimeUnit timeUnit,
                                 Supplier<T> action) {
        RLock lock = redissonClient.getLock(lockKey);

        boolean acquired = false;
        try {
            acquired = lock.tryLock(waitTime, leaseTime, timeUnit);
            if (acquired) {
                log.debug("[DISTRIBUTED-LOCK] ✅ تم الحصول على القفل: {}", lockKey);
                return action.get();
            } else {
                log.warn("[DISTRIBUTED-LOCK] ⏳ تعذّر الحصول على القفل ضمن المهلة: {}", lockKey);
                return null;
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.error("[DISTRIBUTED-LOCK] ❌ تم مقاطعة الانتظار على القفل: {}", lockKey);
            throw new RuntimeException("تم مقاطعة القفل الموزع", e);
        } finally {
            if (acquired && lock.isHeldByCurrentThread()) {
                try {
                    lock.unlock();
                    log.debug("[DISTRIBUTED-LOCK] 🔓 تم تحرير القفل: {}", lockKey);
                } catch (Exception e) {
                    log.warn("[DISTRIBUTED-LOCK] فشل تحرير القفل (ربما انتهت صلاحيته): {}", e.getMessage());
                }
            }
        }
    }


    public <T> T executeWithLockOrDefault(String lockKey,
                                          long waitTime,
                                          long leaseTime,
                                          TimeUnit timeUnit,
                                          Supplier<T> action,
                                          T defaultValue) {
        T result = executeWithLock(lockKey, waitTime, leaseTime, timeUnit, action);
        return result != null ? result : defaultValue;
    }


    public boolean isLocked(String lockKey) {
        RLock lock = redissonClient.getLock(lockKey);
        return lock.isLocked();
    }


    public void forceUnlock(String lockKey) {
        RLock lock = redissonClient.getLock(lockKey);
        if (lock.isLocked()) {
            lock.forceUnlock();
            log.warn("[DISTRIBUTED-LOCK] 🔨 تم تحرير القفل قسراً: {}", lockKey);
        }
    }
}
