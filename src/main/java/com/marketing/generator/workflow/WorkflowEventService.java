package com.marketing.generator.workflow;

import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.marketing.generator.entity.WorkflowRunEvent;
import com.marketing.generator.mapper.WorkflowRunEventMapper;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * 工作流事件服务：事件落库、SSE 推送、断线回放与心跳。
 */
@Slf4j
@Service
public class WorkflowEventService {

    private static final long SSE_TIMEOUT_MS = 30 * 60 * 1000L;

    private final WorkflowRunEventMapper eventMapper;
    private final Map<Long, CopyOnWriteArrayList<SseEmitter>> emitters = new ConcurrentHashMap<>();
    private final Map<Long, Object> locks = new ConcurrentHashMap<>();
    private final ScheduledExecutorService heartbeatExecutor = Executors.newSingleThreadScheduledExecutor(r -> {
        Thread thread = new Thread(r, "workflow-sse-heartbeat");
        thread.setDaemon(true);
        return thread;
    });

    public WorkflowEventService(WorkflowRunEventMapper eventMapper) {
        this.eventMapper = eventMapper;
        heartbeatExecutor.scheduleAtFixedRate(this::heartbeat, 15, 15, TimeUnit.SECONDS);
    }

    public SseEmitter subscribe(Long runId, Long lastEventId) {
        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT_MS);
        emitters.computeIfAbsent(runId, key -> new CopyOnWriteArrayList<>()).add(emitter);
        emitter.onCompletion(() -> remove(runId, emitter));
        emitter.onTimeout(() -> {
            emitter.complete();
            remove(runId, emitter);
        });
        emitter.onError(ex -> remove(runId, emitter));

        long last = lastEventId == null ? 0 : lastEventId;
        List<WorkflowRunEvent> events = eventMapper.selectList(new LambdaQueryWrapper<WorkflowRunEvent>()
                .eq(WorkflowRunEvent::getRunId, runId)
                .gt(WorkflowRunEvent::getSeq, last)
                .orderByAsc(WorkflowRunEvent::getSeq));
        for (WorkflowRunEvent event : events) {
            send(emitter, event.getSeq(), event.getEventType(), event.getPayloadJson());
        }
        return emitter;
    }

    public void publish(Long runId, String eventType, Object payload) {
        Object lock = locks.computeIfAbsent(runId, key -> new Object());
        int seq;
        synchronized (lock) {
            WorkflowRunEvent last = eventMapper.selectOne(new LambdaQueryWrapper<WorkflowRunEvent>()
                    .eq(WorkflowRunEvent::getRunId, runId)
                    .orderByDesc(WorkflowRunEvent::getSeq)
                    .last("LIMIT 1"));
            seq = last == null || last.getSeq() == null ? 1 : last.getSeq() + 1;
            WorkflowRunEvent event = new WorkflowRunEvent();
            event.setRunId(runId);
            event.setSeq(seq);
            event.setEventType(eventType);
            event.setPayloadJson(JSONUtil.toJsonStr(payload));
            event.setCreatedAt(LocalDateTime.now());
            eventMapper.insert(event);
        }
        CopyOnWriteArrayList<SseEmitter> list = emitters.get(runId);
        if (list == null || list.isEmpty()) {
            return;
        }
        for (SseEmitter emitter : list) {
            if (!send(emitter, seq, eventType, JSONUtil.toJsonStr(payload))) {
                list.remove(emitter);
            }
        }
    }

    public void complete(Long runId) {
        CopyOnWriteArrayList<SseEmitter> list = emitters.remove(runId);
        if (list == null) {
            return;
        }
        for (SseEmitter emitter : list) {
            try {
                emitter.complete();
            } catch (Exception ignored) {
            }
        }
    }

    private boolean send(SseEmitter emitter, int seq, String eventType, String json) {
        try {
            emitter.send(SseEmitter.event()
                    .id(String.valueOf(seq))
                    .name(eventType)
                    .data(json, MediaType.APPLICATION_JSON));
            return true;
        } catch (IOException | IllegalStateException e) {
            return false;
        }
    }

    private void remove(Long runId, SseEmitter emitter) {
        CopyOnWriteArrayList<SseEmitter> list = emitters.get(runId);
        if (list != null) {
            list.remove(emitter);
            if (list.isEmpty()) {
                emitters.remove(runId);
            }
        }
    }

    private void heartbeat() {
        emitters.forEach((runId, list) -> {
            for (SseEmitter emitter : list) {
                try {
                    emitter.send(SseEmitter.event().comment("ping"));
                } catch (Exception e) {
                    list.remove(emitter);
                }
            }
        });
    }

    @PreDestroy
    public void shutdown() {
        heartbeatExecutor.shutdownNow();
    }
}
