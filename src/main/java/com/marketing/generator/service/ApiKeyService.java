package com.marketing.generator.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.dto.ApiKeyCreateDTO;
import com.marketing.generator.dto.ApiKeyPageQuery;
import com.marketing.generator.dto.ApiKeyUpdateDTO;
import com.marketing.generator.dto.ApiKeyVO;

import java.util.List;

public interface ApiKeyService {

    Page<ApiKeyVO> page(ApiKeyPageQuery query);

    Long create(ApiKeyCreateDTO dto);

    void update(Long id, ApiKeyUpdateDTO dto);

    void updateStatus(Long id, Integer enabled);

    void delete(Long id);

    /**
     * 获取 Provider 可用的 API Key。
     * 同一 Provider 配置多个启用 Key 时按权重轮询返回，用于合并多账号额度；
     * 任务型 Provider（视频生成等）固定返回默认/第一个启用的 Key。
     */
    String getEnabledKey(String provider);

    /**
     * 获取 Provider 下全部启用 Key，供无状态调用（如图片生成）逐个尝试，
     * 避免多账号中某个 Key 失效时整体不可用。
     */
    List<String> getEnabledKeys(String provider);

    /**
     * 记录当前线程最近一次选择的 Key 的调用结果，用于后台调用统计。
     * 未通过 getEnabledKey 选择 Key 的调用会被忽略。
     */
    void recordCall(boolean success, long elapsedMs);
}
