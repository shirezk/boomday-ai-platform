package com.marketing.generator.service.impl;

import com.marketing.generator.entity.AgentSseSession;
import com.marketing.generator.mapper.AgentSseSessionMapper;
import com.marketing.generator.service.AgentSessionService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.LocalDateTime;

@Slf4j
@Service
public class AgentSessionServiceImpl implements AgentSessionService {

    public static final String STATUS_ACTIVE = "active";
    public static final String STATUS_CLOSED = "closed";
    public static final String STATUS_EXPIRED = "expired";

    private final AgentSseSessionMapper mapper;

    public AgentSessionServiceImpl(AgentSseSessionMapper mapper) {
        this.mapper = mapper;
    }

    private static String key(Long taskId) {
        return "task:" + taskId;
    }

    @Override
    public void openSession(Long userId, Long taskId) {
        try {
            String k = key(taskId);
            LocalDateTime now = LocalDateTime.now();
            AgentSseSession existing = mapper.findBySessionKey(k);
            if (existing != null) {
                AgentSseSession upd = new AgentSseSession();
                upd.setId(existing.getId());
                upd.setStatus(STATUS_ACTIVE);
                upd.setLastActiveAt(now);
                mapper.updateById(upd);
            } else {
                AgentSseSession s = new AgentSseSession();
                s.setUserId(userId);
                s.setSessionKey(k);
                s.setTaskId(taskId);
                s.setStatus(STATUS_ACTIVE);
                s.setLastActiveAt(now);
                s.setCreatedAt(now);
                mapper.insert(s);
            }
        } catch (Exception e) {
            log.warn("openSession 失败 taskId={}: {}", taskId, e.getMessage());
        }
    }

    @Override
    public void touch(Long taskId) {
        try {
            mapper.touchLastActive(key(taskId));
        } catch (Exception e) {
            log.warn("touch session 失败 taskId={}: {}", taskId, e.getMessage());
        }
    }

    @Override
    public void close(Long taskId) {
        try {
            mapper.updateStatus(key(taskId), STATUS_CLOSED);
        } catch (Exception e) {
            log.warn("close session 失败 taskId={}: {}", taskId, e.getMessage());
        }
    }

    @Override
    public void expire(Long taskId) {
        try {
            mapper.updateStatus(key(taskId), STATUS_EXPIRED);
        } catch (Exception e) {
            log.warn("expire session 失败 taskId={}: {}", taskId, e.getMessage());
        }
    }

    @Override
    public int expireStale(Duration idleTimeout) {
        try {
            return mapper.expireStale(LocalDateTime.now().minus(idleTimeout));
        } catch (Exception e) {
            log.warn("expireStale 失败: {}", e.getMessage());
            return 0;
        }
    }
}
