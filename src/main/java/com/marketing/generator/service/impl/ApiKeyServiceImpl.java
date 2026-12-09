package com.marketing.generator.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.common.AesUtil;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.ApiKeyCreateDTO;
import com.marketing.generator.dto.ApiKeyPageQuery;
import com.marketing.generator.dto.ApiKeyUpdateDTO;
import com.marketing.generator.dto.ApiKeyVO;
import com.marketing.generator.entity.SysApiCallLog;
import com.marketing.generator.entity.SysApiKey;
import com.marketing.generator.entity.SysLlmModel;
import com.marketing.generator.mapper.SysApiCallLogMapper;
import com.marketing.generator.mapper.SysApiKeyMapper;
import com.marketing.generator.mapper.SysLlmModelMapper;
import com.marketing.generator.service.ApiKeyService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

@Service
public class ApiKeyServiceImpl implements ApiKeyService {

    private static final Logger log = LoggerFactory.getLogger(ApiKeyServiceImpl.class);

    private static final long CACHE_TTL_MS = TimeUnit.SECONDS.toMillis(60);
    private static final int MAX_WEIGHT = 100;

    /**
     * 任务型 Provider：提交任务与轮询任务结果必须使用同一账号的 Key，
     * 若按请求轮询会导致任务查询鉴权失败，因此固定使用默认/第一个启用的 Key。
     * 其余 Provider（文本、语音、图片、向量等无状态调用）在多 Key 间轮询，合并多账号额度。
     */
    private static final Set<String> STICKY_PROVIDERS = Set.of("minimax_video", "zhipu_video");

    private final SysApiKeyMapper sysApiKeyMapper;
    private final SysLlmModelMapper sysLlmModelMapper;
    private final SysApiCallLogMapper sysApiCallLogMapper;
    private final AesUtil aesUtil;
    private final ConcurrentHashMap<String, CacheEntry> cache = new ConcurrentHashMap<>();
    private final ConcurrentHashMap<String, AtomicInteger> cursors = new ConcurrentHashMap<>();

    /** 当前线程最近一次选择的 Key，供 AbstractApiClient 记录调用结果。 */
    private final ThreadLocal<SelectedKey> currentKey = new ThreadLocal<>();

    public ApiKeyServiceImpl(SysApiKeyMapper sysApiKeyMapper,
                             SysLlmModelMapper sysLlmModelMapper,
                             SysApiCallLogMapper sysApiCallLogMapper,
                             AesUtil aesUtil) {
        this.sysApiKeyMapper = sysApiKeyMapper;
        this.sysLlmModelMapper = sysLlmModelMapper;
        this.sysApiCallLogMapper = sysApiCallLogMapper;
        this.aesUtil = aesUtil;
    }

    @Override
    public Page<ApiKeyVO> page(ApiKeyPageQuery query) {
        long current = query.getCurrent() == null ? 1L : query.getCurrent();
        long size = query.getSize() == null ? 10L : query.getSize();
        Page<SysApiKey> apiKeyPage = new Page<>(current, size);
        LambdaQueryWrapper<SysApiKey> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(query.getProvider())) {
            wrapper.eq(SysApiKey::getProvider, query.getProvider());
        }
        wrapper.orderByDesc(SysApiKey::getId);
        sysApiKeyMapper.selectPage(apiKeyPage, wrapper);
        Page<ApiKeyVO> result = new Page<>(apiKeyPage.getCurrent(), apiKeyPage.getSize(), apiKeyPage.getTotal());
        result.setRecords(apiKeyPage.getRecords().stream()
                .map(entity -> ApiKeyVO.from(entity, aesUtil))
                .collect(Collectors.toList()));
        return result;
    }

    @Override
    public Long create(ApiKeyCreateDTO dto) {
        SysApiKey apiKey = new SysApiKey();
        apiKey.setProvider(dto.getProvider());
        apiKey.setApiKey(aesUtil.encrypt(dto.getApiKey()));
        apiKey.setPurpose(dto.getPurpose());
        apiKey.setEnabled(dto.getEnabled() == null ? 1 : dto.getEnabled());
        apiKey.setWeight(normalizeWeight(dto.getWeight()));
        apiKey.setMonthlyQuota(normalizeQuota(dto.getMonthlyQuota()));
        apiKey.setIsDefault(Integer.valueOf(1).equals(dto.getIsDefault()) ? 1 : 0);
        apiKey.setRemark(dto.getRemark());
        sysApiKeyMapper.insert(apiKey);
        if (apiKey.getIsDefault() == 1) {
            clearDefault(dto.getProvider(), apiKey.getId());
        }
        evict(dto.getProvider());
        return apiKey.getId();
    }

    @Override
    public void update(Long id, ApiKeyUpdateDTO dto) {
        SysApiKey apiKey = requireApiKey(id);
        if (StringUtils.hasText(dto.getApiKey())) {
            apiKey.setApiKey(aesUtil.encrypt(dto.getApiKey()));
        }
        if (dto.getPurpose() != null) {
            apiKey.setPurpose(dto.getPurpose());
        }
        if (dto.getEnabled() != null) {
            apiKey.setEnabled(dto.getEnabled());
        }
        if (dto.getWeight() != null) {
            apiKey.setWeight(normalizeWeight(dto.getWeight()));
        }
        if (dto.getMonthlyQuota() != null) {
            apiKey.setMonthlyQuota(normalizeQuota(dto.getMonthlyQuota()));
        }
        if (dto.getIsDefault() != null) {
            apiKey.setIsDefault(Integer.valueOf(1).equals(dto.getIsDefault()) ? 1 : 0);
        }
        if (dto.getRemark() != null) {
            apiKey.setRemark(dto.getRemark());
        }
        sysApiKeyMapper.updateById(apiKey);
        if (Integer.valueOf(1).equals(apiKey.getIsDefault())) {
            clearDefault(apiKey.getProvider(), apiKey.getId());
        }
        evict(apiKey.getProvider());
    }

    @Override
    public void updateStatus(Long id, Integer enabled) {
        SysApiKey apiKey = requireApiKey(id);
        apiKey.setEnabled(enabled);
        sysApiKeyMapper.updateById(apiKey);
        evict(apiKey.getProvider());
    }

    @Override
    public void delete(Long id) {
        SysApiKey apiKey = requireApiKey(id);
        // 删除引用保护：最后一个启用 Key 被删除后，依赖该服务商的启用模型将无法调用
        if (Integer.valueOf(1).equals(apiKey.getEnabled())) {
            Long otherEnabled = sysApiKeyMapper.selectCount(new LambdaQueryWrapper<SysApiKey>()
                    .eq(SysApiKey::getProvider, apiKey.getProvider())
                    .eq(SysApiKey::getEnabled, 1)
                    .ne(SysApiKey::getId, id));
            if (otherEnabled == null || otherEnabled == 0) {
                Long modelCount = sysLlmModelMapper.selectCount(new LambdaQueryWrapper<SysLlmModel>()
                        .eq(SysLlmModel::getProvider, apiKey.getProvider())
                        .eq(SysLlmModel::getEnabled, 1));
                if (modelCount != null && modelCount > 0) {
                    throw new BusinessException(409, "该服务商仍有 " + modelCount
                            + " 个启用模型依赖此 Key，请先禁用模型或新增其他可用 Key");
                }
            }
        }
        sysApiKeyMapper.deleteById(id);
        evict(apiKey.getProvider());
    }

    @Override
    public String getEnabledKey(String provider) {
        List<ResolvedKey> keys = listEnabledKeys(provider);
        ResolvedKey selected;
        if (STICKY_PROVIDERS.contains(provider)) {
            selected = keys.get(0);
        } else {
            List<ResolvedKey> expanded = expandByWeight(keys);
            AtomicInteger cursor = cursors.computeIfAbsent(provider, key -> new AtomicInteger());
            selected = expanded.get(Math.floorMod(cursor.getAndIncrement(), expanded.size()));
        }
        currentKey.set(new SelectedKey(selected.id(), provider));
        return selected.key();
    }

    @Override
    public List<String> getEnabledKeys(String provider) {
        return listEnabledKeys(provider).stream().map(ResolvedKey::key).collect(Collectors.toList());
    }

    @Override
    public void recordCall(boolean success, long elapsedMs) {
        SelectedKey selected = currentKey.get();
        currentKey.remove();
        if (selected == null || selected.id() == null) {
            return;
        }
        try {
            SysApiCallLog callLog = new SysApiCallLog();
            callLog.setApiKeyId(selected.id());
            callLog.setProvider(selected.provider());
            callLog.setSuccess(success ? 1 : 0);
            callLog.setResponseMs((int) Math.min(Integer.MAX_VALUE, Math.max(0, elapsedMs)));
            callLog.setCreateTime(LocalDateTime.now());
            sysApiCallLogMapper.insert(callLog);
        } catch (Exception e) {
            // 统计写入失败不影响业务调用
            log.debug("记录 API Key 调用日志失败: {}", e.getMessage());
        }
    }

    /**
     * 清洗后台粘贴的 Key：去除首尾空白、误带的 Bearer 前缀与引号，
     * 避免 "Bearer Bearer xxx" 之类的内容导致 401。
     */
    private String sanitizeKey(String key) {
        if (key == null) {
            return null;
        }
        String value = key.trim();
        if (value.regionMatches(true, 0, "Bearer ", 0, 7)) {
            value = value.substring(7).trim();
        }
        if (value.length() >= 2) {
            boolean quoted = (value.startsWith("\"") && value.endsWith("\""))
                    || (value.startsWith("'") && value.endsWith("'"));
            if (quoted) {
                value = value.substring(1, value.length() - 1).trim();
            }
        }
        return value;
    }

    /**
     * 读取某 Provider 下所有启用的 Key（解密后），缓存 60 秒；Key 增删改或启停时主动失效。
     * 配置了月度额度的 Key 达到额度后自动排除，全部超限时按未配置额度处理，避免业务中断。
     */
    private List<ResolvedKey> listEnabledKeys(String provider) {
        CacheEntry entry = cache.get(provider);
        if (entry != null && System.currentTimeMillis() < entry.expireAt) {
            return entry.values;
        }
        if (entry != null) {
            cache.remove(provider, entry);
        }
        List<SysApiKey> rows = sysApiKeyMapper.selectEnabledByProvider(provider);
        if (rows == null || rows.isEmpty()) {
            throw new BusinessException(500, "未配置可用的API Key: " + provider);
        }
        List<ResolvedKey> values = rows.stream()
                .map(row -> new ResolvedKey(row.getId(), sanitizeKey(aesUtil.decrypt(row.getApiKey())),
                        normalizeWeight(row.getWeight()), normalizeQuota(row.getMonthlyQuota())))
                .filter(item -> StringUtils.hasText(item.key()))
                .collect(Collectors.toList());
        if (values.isEmpty()) {
            throw new BusinessException(500, "未配置可用的API Key: " + provider);
        }
        List<ResolvedKey> available = filterByQuota(provider, values);
        List<ResolvedKey> snapshot = List.copyOf(available);
        cache.put(provider, new CacheEntry(snapshot, System.currentTimeMillis() + CACHE_TTL_MS));
        return snapshot;
    }

    /**
     * 过滤已达到月度额度的 Key；若全部超限则退回全部可用 Key，保证调用不中断。
     */
    private List<ResolvedKey> filterByQuota(String provider, List<ResolvedKey> keys) {
        boolean hasQuota = keys.stream().anyMatch(item -> item.monthlyQuota() != null);
        if (!hasQuota) {
            return keys;
        }
        LocalDateTime monthStart = LocalDateTime.of(LocalDate.now().withDayOfMonth(1), LocalTime.MIN);
        List<SysApiCallLog> logs = sysApiCallLogMapper.selectList(new LambdaQueryWrapper<SysApiCallLog>()
                .eq(SysApiCallLog::getProvider, provider)
                .ge(SysApiCallLog::getCreateTime, monthStart)
                .select(SysApiCallLog::getApiKeyId));
        Map<Long, Long> usage = new HashMap<>();
        for (SysApiCallLog item : logs) {
            if (item.getApiKeyId() != null) {
                usage.merge(item.getApiKeyId(), 1L, Long::sum);
            }
        }
        List<ResolvedKey> filtered = keys.stream()
                .filter(item -> item.monthlyQuota() == null
                        || usage.getOrDefault(item.id(), 0L) < item.monthlyQuota())
                .collect(Collectors.toList());
        if (filtered.isEmpty()) {
            log.warn("Provider {} 下所有 API Key 均已达到月度额度，暂按未超限处理", provider);
            return keys;
        }
        return filtered;
    }

    /**
     * 按权重展开 Key 列表，实现简单加权轮询。
     */
    private List<ResolvedKey> expandByWeight(List<ResolvedKey> keys) {
        List<ResolvedKey> expanded = new ArrayList<>();
        for (ResolvedKey item : keys) {
            for (int i = 0; i < item.weight(); i++) {
                expanded.add(item);
            }
        }
        return expanded;
    }

    private void clearDefault(String provider, Long keepId) {
        sysApiKeyMapper.update(null, new LambdaUpdateWrapper<SysApiKey>()
                .eq(SysApiKey::getProvider, provider)
                .eq(SysApiKey::getIsDefault, 1)
                .ne(SysApiKey::getId, keepId)
                .set(SysApiKey::getIsDefault, 0));
    }

    private int normalizeWeight(Integer weight) {
        if (weight == null || weight < 1) {
            return 1;
        }
        return Math.min(weight, MAX_WEIGHT);
    }

    private Integer normalizeQuota(Integer quota) {
        return quota == null || quota <= 0 ? null : quota;
    }

    private SysApiKey requireApiKey(Long id) {
        SysApiKey apiKey = sysApiKeyMapper.selectById(id);
        if (apiKey == null) {
            throw new BusinessException(404, "API Key 不存在");
        }
        return apiKey;
    }

    private void evict(String provider) {
        if (provider != null) {
            cache.remove(provider);
        }
    }

    private static final class CacheEntry {
        private final List<ResolvedKey> values;
        private final long expireAt;

        CacheEntry(List<ResolvedKey> values, long expireAt) {
            this.values = values;
            this.expireAt = expireAt;
        }
    }

    /** 解密后的 Key 及其调度属性。 */
    private record ResolvedKey(Long id, String key, int weight, Integer monthlyQuota) {
    }

    /** 当前线程选择的 Key。 */
    private record SelectedKey(Long id, String provider) {
    }
}
