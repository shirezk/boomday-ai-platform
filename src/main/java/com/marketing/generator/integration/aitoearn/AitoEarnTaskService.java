package com.marketing.generator.integration.aitoearn;

import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * AiToEarn 任务市场服务
 * <p>
 * 提供任务列表查询、接取任务、任务详情查询能力。
 */
@Service
public class AitoEarnTaskService {

    private static final String PATH_TASKS_LIST = "/tasks/list";
    private static final String PATH_TASKS_ACCEPT = "/tasks/accept/";
    private static final String PATH_TASKS_DETAIL = "/tasks/detail/";

    private final AitoEarnClient client;

    public AitoEarnTaskService(AitoEarnClient client) {
        this.client = client;
    }

    /**
     * 查询任务列表
     *
     * @param filter 过滤条件（platform/status/page/size 等）
     * @param userId 用户 ID
     * @return AiToEarn 返回的 data 字段（任务列表 JSON）
     */
    public String listTasks(Map<String, Object> filter, Long userId) {
        Map<String, String> params = new LinkedHashMap<>();
        if (filter != null) {
            filter.forEach((k, v) -> params.put(k, v == null ? "" : String.valueOf(v)));
        }
        if (userId != null && !params.containsKey("userId")) {
            params.put("userId", String.valueOf(userId));
        }
        String resp = client.get(PATH_TASKS_LIST, params, userId);
        return client.parseData(resp);
    }

    /**
     * 接取任务
     *
     * @param taskId 任务 ID
     * @param userId 用户 ID
     * @return 接取结果（含 acceptId 等）
     */
    public String acceptTask(Long taskId, Long userId) {
        if (taskId == null) {
            throw new com.marketing.generator.common.BusinessException(400, "taskId 不能为空");
        }
        Map<String, Object> body = new LinkedHashMap<>();
        if (userId != null) {
            body.put("userId", userId);
        }
        String resp = client.post(PATH_TASKS_ACCEPT + taskId, body, userId);
        return client.parseData(resp);
    }

    /**
     * 查询任务详情
     *
     * @param taskId 任务 ID
     * @param userId 用户 ID
     * @return 任务详情 JSON
     */
    public String getTaskDetail(Long taskId, Long userId) {
        if (taskId == null) {
            throw new com.marketing.generator.common.BusinessException(400, "taskId 不能为空");
        }
        String resp = client.get(PATH_TASKS_DETAIL + taskId, null, userId);
        return client.parseData(resp);
    }
}
