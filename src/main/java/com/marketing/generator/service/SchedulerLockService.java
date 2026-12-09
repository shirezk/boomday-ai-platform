package com.marketing.generator.service;

import com.marketing.generator.mapper.SchedulerLockMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.util.UUID;

/**
 * 数据库调度锁：同一时刻只允许一个实例执行指定调度任务。
 */
@Slf4j
@Service
public class SchedulerLockService {

    private static final String OWNER = "sched-" + UUID.randomUUID().toString().substring(0, 8);

    private final SchedulerLockMapper schedulerLockMapper;

    public SchedulerLockService(SchedulerLockMapper schedulerLockMapper) {
        this.schedulerLockMapper = schedulerLockMapper;
    }

    public boolean tryLock(String name, int ttlSeconds) {
        try {
            if (schedulerLockMapper.tryAcquire(name, OWNER, ttlSeconds) > 0) {
                return true;
            }
            try {
                return schedulerLockMapper.insertLock(name, OWNER, ttlSeconds) > 0;
            } catch (DuplicateKeyException e) {
                return false;
            }
        } catch (Exception e) {
            log.warn("获取调度锁失败, name={}: {}", name, e.getMessage());
            return false;
        }
    }

    public void unlock(String name) {
        try {
            schedulerLockMapper.release(name, OWNER);
        } catch (Exception e) {
            log.warn("释放调度锁失败, name={}: {}", name, e.getMessage());
        }
    }
}
