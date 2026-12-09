package com.marketing.generator.service.impl;

import cn.hutool.json.JSONUtil;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.ContentMetricDashboardVO;
import com.marketing.generator.dto.ContentMetricImportResultVO;
import com.marketing.generator.dto.ContentMetricRow;
import com.marketing.generator.dto.PublishHourSuggestionVO;
import com.marketing.generator.entity.ContentMetricDaily;
import com.marketing.generator.entity.ContentMetricHourly;
import com.marketing.generator.entity.PublishFlow;
import com.marketing.generator.entity.PublishRecord;
import com.marketing.generator.mapper.ContentMetricDailyMapper;
import com.marketing.generator.mapper.ContentMetricHourlyMapper;
import com.marketing.generator.mapper.PublishFlowMapper;
import com.marketing.generator.mapper.PublishRecordMapper;
import com.marketing.generator.service.ContentMetricService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * 内容效果数据实现：CSV 导入 + 聚合看板。
 */
@Slf4j
@Service
public class ContentMetricServiceImpl implements ContentMetricService {

    private static final int MAX_ERRORS = 50;
    private static final int MAX_PUBLISH_RECORDS = 50;
    private static final DateTimeFormatter[] DATE_FORMATS = {
            DateTimeFormatter.ISO_LOCAL_DATE,
            DateTimeFormatter.ofPattern("yyyy/M/d"),
            DateTimeFormatter.ofPattern("yyyyMMdd")
    };

    private static final List<String> POST_ID_KEYS = List.of("post_id", "postid", "帖子id");
    private static final List<String> POST_URL_KEYS = List.of("post_url", "posturl", "url", "链接");
    private static final List<String> DATE_KEYS = List.of("metric_date", "date", "日期");

    private final ContentMetricDailyMapper contentMetricDailyMapper;
    private final ContentMetricHourlyMapper contentMetricHourlyMapper;
    private final PublishRecordMapper publishRecordMapper;
    private final PublishFlowMapper publishFlowMapper;

    public ContentMetricServiceImpl(ContentMetricDailyMapper contentMetricDailyMapper,
                                    ContentMetricHourlyMapper contentMetricHourlyMapper,
                                    PublishRecordMapper publishRecordMapper,
                                    PublishFlowMapper publishFlowMapper) {
        this.contentMetricDailyMapper = contentMetricDailyMapper;
        this.contentMetricHourlyMapper = contentMetricHourlyMapper;
        this.publishRecordMapper = publishRecordMapper;
        this.publishFlowMapper = publishFlowMapper;
    }

    @Override
    public ContentMetricImportResultVO importCsv(MultipartFile file, Long userId) {
        if (userId == null) {
            throw new BusinessException(401, "未登录");
        }
        if (file == null || file.isEmpty()) {
            throw new BusinessException(400, "CSV 文件不能为空");
        }
        List<List<String>> rows;
        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8))) {
            rows = parseCsv(reader);
        } catch (Exception e) {
            throw new BusinessException(400, "CSV 解析失败: " + e.getMessage());
        }
        if (rows.isEmpty()) {
            throw new BusinessException(400, "CSV 内容为空");
        }
        Map<String, Integer> header = indexHeader(rows.get(0));
        // B12: 预加载发布记录与发布流，消除逐行 N+1 查询（每行原本至少 3 次查询）
        ImportContext ctx = preloadImportContext(userId, rows, header);

        ContentMetricImportResultVO result = new ContentMetricImportResultVO();
        for (int i = 1; i < rows.size(); i++) {
            List<String> row = rows.get(i);
            if (isEmptyRow(row)) {
                continue;
            }
            result.setTotal(result.getTotal() + 1);
            try {
                if (importRow(header, row, ctx)) {
                    result.setImported(result.getImported() + 1);
                } else {
                    result.setFailed(result.getFailed() + 1);
                }
            } catch (Exception e) {
                result.setFailed(result.getFailed() + 1);
                addError(result, "第 " + (i + 1) + " 行: " + e.getMessage());
            }
        }
        return result;
    }

    /**
     * B12: 一次性批量加载 CSV 涉及的发布记录与发布流，并按归属校验后建立查找映射。
     */
    private ImportContext preloadImportContext(Long userId, List<List<String>> rows, Map<String, Integer> header) {
        ImportContext ctx = new ImportContext(userId);
        Set<String> postIds = new LinkedHashSet<>();
        Set<String> postUrls = new LinkedHashSet<>();
        for (int i = 1; i < rows.size(); i++) {
            List<String> row = rows.get(i);
            if (isEmptyRow(row)) {
                continue;
            }
            String pid = value(header, row, POST_ID_KEYS);
            if (StringUtils.hasText(pid)) {
                postIds.add(pid);
            }
            String purl = value(header, row, POST_URL_KEYS);
            if (StringUtils.hasText(purl)) {
                postUrls.add(purl);
            }
        }
        if (postIds.isEmpty() && postUrls.isEmpty()) {
            return ctx;
        }
        List<PublishRecord> records = publishRecordMapper.selectByPostIdsOrUrls(
                new ArrayList<>(postIds), new ArrayList<>(postUrls));
        if (records == null || records.isEmpty()) {
            return ctx;
        }
        Set<Long> flowIds = new LinkedHashSet<>();
        for (PublishRecord r : records) {
            if (r.getFlowId() != null) {
                flowIds.add(r.getFlowId());
            }
        }
        if (!flowIds.isEmpty()) {
            List<PublishFlow> flows = publishFlowMapper.selectBatchIds(flowIds);
            if (flows != null) {
                for (PublishFlow f : flows) {
                    ctx.flowById.put(f.getId(), f);
                }
            }
        }
        for (PublishRecord r : records) {
            if (StringUtils.hasText(r.getPostId())) {
                ctx.byPostId.putIfAbsent(r.getPostId(), r);
            }
            if (StringUtils.hasText(r.getPostUrl())) {
                ctx.byPostUrl.putIfAbsent(r.getPostUrl(), r);
            }
        }
        return ctx;
    }

    @Override
    public ContentMetricDashboardVO dashboard(Long userId, LocalDate startDate, LocalDate endDate, String platform) {
        if (userId == null) {
            throw new BusinessException(401, "未登录");
        }
        LocalDate end = endDate == null ? LocalDate.now() : endDate;
        LocalDate start = startDate == null ? end.minusDays(29) : startDate;
        if (start.isAfter(end)) {
            throw new BusinessException(400, "开始日期不能晚于结束日期");
        }
        List<ContentMetricRow> rows = contentMetricDailyMapper.selectDashboardRows(userId, start, end);
        rows = rows == null ? new ArrayList<>() : new ArrayList<>(rows);
        if (StringUtils.hasText(platform)) {
            rows.removeIf(row -> !platform.equalsIgnoreCase(row.getPlatform()));
        }

        ContentMetricDashboardVO vo = new ContentMetricDashboardVO();
        vo.setStartDate(start);
        vo.setEndDate(end);

        Aggregator totals = new Aggregator();
        Map<String, Aggregator> byDate = new LinkedHashMap<>();
        Map<String, Aggregator> byPlatform = new LinkedHashMap<>();
        Map<String, Aggregator> byTemplate = new LinkedHashMap<>();
        Map<String, Aggregator> byBrand = new LinkedHashMap<>();
        Map<String, Aggregator> byContent = new LinkedHashMap<>();

        for (ContentMetricRow row : rows) {
            totals.add(row);
            byDate.computeIfAbsent(row.getMetricDate().toString(), k -> new Aggregator()).add(row);
            byPlatform.computeIfAbsent(row.getPlatform() == null ? "unknown" : row.getPlatform(),
                    k -> new Aggregator()).add(row);
            byTemplate.computeIfAbsent(row.getTemplateId() == null ? "unknown" : row.getTemplateId().toString(),
                    k -> new Aggregator()).add(row);
            byBrand.computeIfAbsent(row.getBrandId() == null ? "unknown" : row.getBrandId().toString(),
                    k -> new Aggregator()).add(row);
            // 内容级明细：优先按发布记录聚合，缺失时回退到 flow+平台，避免丢失数据
            String contentKey = row.getPublishRecordId() != null
                    ? "record-" + row.getPublishRecordId()
                    : "flow-" + row.getFlowId() + "-" + row.getPlatform();
            byContent.computeIfAbsent(contentKey, k -> new Aggregator()).add(row);
        }

        vo.setTotals(totals.toTotals());
        vo.setByDate(toGroups(byDate));
        vo.setByPlatform(toGroups(byPlatform));
        vo.setByTemplate(toGroups(byTemplate));
        vo.setByBrand(toGroups(byBrand));
        vo.setByContent(toContentItems(byContent));

        // 统一口径：已发布按发布记录统计，已回收按有指标回流的内容统计
        List<Long> flowIds = publishFlowMapper.selectList(new LambdaQueryWrapper<PublishFlow>()
                        .select(PublishFlow::getId)
                        .eq(PublishFlow::getUserId, userId))
                .stream().map(PublishFlow::getId).toList();
        int publishedCount = countPublishedRecords(flowIds, start, end, platform);
        int recycledCount = byContent.size();
        vo.setPublishedCount(publishedCount);
        vo.setRecycledCount(recycledCount);
        // 兼容旧字段：总量展示已发布内容数
        vo.getTotals().setPublishCount(publishedCount);
        vo.setLastSyncedAt(findLastSyncedAt(flowIds, start, end));
        return vo;
    }

    /**
     * 按发布记录口径统计已发布内容数，平台筛选时同步过滤。
     */
    private int countPublishedRecords(List<Long> flowIds, LocalDate start, LocalDate end, String platform) {
        if (flowIds == null || flowIds.isEmpty()) {
            return 0;
        }
        LambdaQueryWrapper<PublishRecord> wrapper = new LambdaQueryWrapper<PublishRecord>()
                .in(PublishRecord::getFlowId, flowIds)
                .eq(PublishRecord::getStatus, "success")
                .ge(PublishRecord::getCreatedAt, start.atStartOfDay())
                .lt(PublishRecord::getCreatedAt, end.plusDays(1).atStartOfDay());
        if (StringUtils.hasText(platform)) {
            wrapper.eq(PublishRecord::getPlatform, platform);
        }
        Long count = publishRecordMapper.selectCount(wrapper);
        return count == null ? 0 : count.intValue();
    }

    /**
     * 查询区间内最近一次指标同步时间，用于前端展示同步状态。
     */
    private LocalDateTime findLastSyncedAt(List<Long> flowIds, LocalDate start, LocalDate end) {
        if (flowIds == null || flowIds.isEmpty()) {
            return null;
        }
        List<Object> values = contentMetricDailyMapper.selectObjs(new QueryWrapper<ContentMetricDaily>()
                .select("MAX(synced_at)")
                .in("flow_id", flowIds)
                .between("metric_date", start, end));
        if (values == null || values.isEmpty() || values.get(0) == null) {
            return null;
        }
        Object value = values.get(0);
        if (value instanceof LocalDateTime localDateTime) {
            return localDateTime;
        }
        if (value instanceof java.sql.Timestamp timestamp) {
            return timestamp.toLocalDateTime();
        }
        if (value instanceof java.util.Date date) {
            return LocalDateTime.ofInstant(date.toInstant(), java.time.ZoneId.systemDefault());
        }
        return null;
    }

    /**
     * 将内容级聚合结果转为明细列表，按发布时间倒序。
     */
    private List<ContentMetricDashboardVO.ContentItem> toContentItems(Map<String, Aggregator> groups) {
        List<ContentMetricDashboardVO.ContentItem> list = new ArrayList<>();
        groups.forEach((key, aggregator) -> list.add(aggregator.toContent()));
        list.sort((a, b) -> {
            LocalDateTime left = a.getPublishedAt();
            LocalDateTime right = b.getPublishedAt();
            if (left == null && right == null) {
                return 0;
            }
            if (left == null) {
                return 1;
            }
            if (right == null) {
                return -1;
            }
            return right.compareTo(left);
        });
        return list;
    }

    // ====== 导入 ======

    private boolean importRow(Map<String, Integer> header, List<String> row, ImportContext ctx) {
        String postId = value(header, row, POST_ID_KEYS);
        String postUrl = value(header, row, POST_URL_KEYS);
        String dateText = value(header, row, DATE_KEYS);
        if (!StringUtils.hasText(dateText)) {
            throw new BusinessException(400, "缺少 metric_date");
        }
        if (!StringUtils.hasText(postId) && !StringUtils.hasText(postUrl)) {
            throw new BusinessException(400, "缺少 post_id 或 post_url");
        }
        LocalDate metricDate = parseDate(dateText);
        PublishRecord record = ctx.resolve(postId, postUrl);
        if (record == null) {
            throw new BusinessException(404, "未找到对应的发布记录");
        }

        ContentMetricDaily metric = new ContentMetricDaily();
        metric.setPublishRecordId(record.getId());
        metric.setFlowId(record.getFlowId());
        metric.setPlatform(record.getPlatform());
        PublishFlow flow = record.getFlowId() == null ? null : ctx.flowById.get(record.getFlowId());
        if (flow != null) {
            metric.setWorkspaceId(flow.getWorkspaceId());
        }
        metric.setMetricDate(metricDate);
        metric.setImpressions(parseLong(value(header, row, List.of("impressions", "曝光", "曝光量"))));
        metric.setLikes(parseLong(value(header, row, List.of("likes", "点赞", "点赞数"))));
        metric.setComments(parseLong(value(header, row, List.of("comments", "评论", "评论数"))));
        metric.setShares(parseLong(value(header, row, List.of("shares", "分享", "分享数"))));
        metric.setClicks(parseLong(value(header, row, List.of("clicks", "点击", "点击量"))));
        metric.setConversions(parseLong(value(header, row, List.of("conversions", "转化", "转化数"))));
        metric.setSpend(parseDecimal(value(header, row, List.of("spend", "花费", "消耗"))));
        metric.setRevenue(parseDecimal(value(header, row, List.of("revenue", "收入", "成交金额"))));
        metric.setRawJson(JSONUtil.toJsonStr(rowToMap(header, row)));
        metric.setSource("manual");
        // B12: 幂等 upsert，替代 selectOne + insert/update（每行少一次查询）
        contentMetricDailyMapper.upsertDaily(metric);
        // A11: 同步写入小时粒度指标，小时取发布流计划发布时间，缺失时回退记录创建时间
        contentMetricHourlyMapper.upsertHourly(toHourly(metric, flow, record));
        return true;
    }

    /**
     * A11 由日指标构建小时指标：优先使用发布流计划发布时间的小时。
     */
    private ContentMetricHourly toHourly(ContentMetricDaily metric, PublishFlow flow, PublishRecord record) {
        ContentMetricHourly hourly = new ContentMetricHourly();
        hourly.setPublishRecordId(metric.getPublishRecordId());
        hourly.setFlowId(metric.getFlowId());
        hourly.setWorkspaceId(metric.getWorkspaceId());
        hourly.setMetricDate(metric.getMetricDate());
        int hour = 0;
        if (flow != null && flow.getScheduledAt() != null) {
            hour = flow.getScheduledAt().getHour();
        } else if (record != null && record.getCreatedAt() != null) {
            hour = record.getCreatedAt().getHour();
        }
        hourly.setMetricHour(hour);
        hourly.setImpressions(metric.getImpressions() == null ? 0L : metric.getImpressions());
        hourly.setLikes(metric.getLikes() == null ? 0L : metric.getLikes());
        hourly.setComments(metric.getComments() == null ? 0L : metric.getComments());
        hourly.setShares(metric.getShares() == null ? 0L : metric.getShares());
        hourly.setClicks(metric.getClicks() == null ? 0L : metric.getClicks());
        hourly.setConversions(metric.getConversions() == null ? 0L : metric.getConversions());
        hourly.setSpend(metric.getSpend() == null ? BigDecimal.ZERO : metric.getSpend());
        hourly.setRevenue(metric.getRevenue() == null ? BigDecimal.ZERO : metric.getRevenue());
        return hourly;
    }

    @Override
    public List<PublishHourSuggestionVO> bestPublishHours(Long userId, Integer days) {
        if (userId == null) {
            throw new BusinessException(401, "未登录");
        }
        int range = days == null ? 30 : days;
        if (range < 1 || range > 180) {
            throw new BusinessException(400, "统计天数需在 1-180 之间");
        }
        LocalDate end = LocalDate.now();
        LocalDate start = end.minusDays(range - 1L);
        List<Map<String, Object>> rows = contentMetricHourlyMapper.aggregateByHour(userId, start, end);
        List<PublishHourSuggestionVO> result = new ArrayList<>();
        if (rows == null) {
            return result;
        }
        for (Map<String, Object> row : rows) {
            PublishHourSuggestionVO vo = new PublishHourSuggestionVO();
            vo.setHour(intValue(row.get("metricHour")));
            vo.setImpressions(longValue(row.get("impressions")));
            vo.setClicks(longValue(row.get("clicks")));
            vo.setConversions(longValue(row.get("conversions")));
            vo.setScore(vo.getImpressions() * 0.1 + vo.getClicks() * 2.0 + vo.getConversions() * 5.0);
            result.add(vo);
        }
        result.sort((a, b) -> Double.compare(b.getScore(), a.getScore()));
        return result;
    }

    @Override
    public List<Map<String, Object>> metricsByPublishRecords(Long userId, List<Long> ids) {
        if (userId == null) {
            throw new BusinessException(401, "未登录");
        }
        List<Long> recordIds = ids == null ? new ArrayList<>()
                : ids.stream().filter(Objects::nonNull).distinct().toList();
        if (recordIds.isEmpty()) {
            throw new BusinessException(400, "发布记录ID不能为空");
        }
        if (recordIds.size() > MAX_PUBLISH_RECORDS) {
            throw new BusinessException(400, "单次最多查询 " + MAX_PUBLISH_RECORDS + " 条发布记录");
        }
        List<ContentMetricDaily> metrics = contentMetricDailyMapper.selectList(
                new QueryWrapper<ContentMetricDaily>().in("publish_record_id", recordIds));
        if (metrics == null || metrics.isEmpty()) {
            return new ArrayList<>();
        }
        Set<Long> flowIds = new LinkedHashSet<>();
        for (ContentMetricDaily metric : metrics) {
            if (metric.getFlowId() != null) {
                flowIds.add(metric.getFlowId());
            }
        }
        Set<Long> ownedFlowIds = new HashSet<>();
        if (!flowIds.isEmpty()) {
            List<PublishFlow> flows = publishFlowMapper.selectBatchIds(flowIds);
            if (flows != null) {
                for (PublishFlow flow : flows) {
                    if (userId.equals(flow.getUserId())) {
                        ownedFlowIds.add(flow.getId());
                    }
                }
            }
        }
        Map<Long, PublishRecordAggregate> aggregates = new LinkedHashMap<>();
        for (ContentMetricDaily metric : metrics) {
            if (metric.getPublishRecordId() == null || metric.getFlowId() == null
                    || !ownedFlowIds.contains(metric.getFlowId())) {
                continue;
            }
            aggregates.computeIfAbsent(metric.getPublishRecordId(), k -> new PublishRecordAggregate())
                    .add(metric);
        }
        List<Map<String, Object>> result = new ArrayList<>();
        for (Long recordId : recordIds) {
            PublishRecordAggregate aggregate = aggregates.get(recordId);
            if (aggregate != null) {
                result.add(aggregate.toMap(recordId));
            }
        }
        return result;
    }

    private int intValue(Object value) {
        return value instanceof Number ? ((Number) value).intValue() : 0;
    }

    private long longValue(Object value) {
        return value instanceof Number ? ((Number) value).longValue() : 0L;
    }

    /**
     * B12: CSV 导入预加载上下文，承载批量查询后的查找映射与归属校验。
     */
    private static final class ImportContext {
        private final Long userId;
        private final Map<String, PublishRecord> byPostId = new HashMap<>();
        private final Map<String, PublishRecord> byPostUrl = new HashMap<>();
        private final Map<Long, PublishFlow> flowById = new HashMap<>();

        ImportContext(Long userId) {
            this.userId = userId;
        }

        PublishRecord resolve(String postId, String postUrl) {
            PublishRecord r = null;
            if (StringUtils.hasText(postId)) {
                r = byPostId.get(postId);
            }
            if (r == null && StringUtils.hasText(postUrl)) {
                r = byPostUrl.get(postUrl);
            }
            if (r == null) {
                return null;
            }
            PublishFlow flow = r.getFlowId() == null ? null : flowById.get(r.getFlowId());
            if (flow == null || !userId.equals(flow.getUserId())) {
                return null;
            }
            return r;
        }
    }

    private void addError(ContentMetricImportResultVO result, String message) {
        if (result.getErrors().size() < MAX_ERRORS) {
            result.getErrors().add(message);
        }
    }

    private Map<String, Integer> indexHeader(List<String> headerRow) {
        Map<String, Integer> header = new LinkedHashMap<>();
        for (int i = 0; i < headerRow.size(); i++) {
            String name = headerRow.get(i);
            if (name == null) {
                continue;
            }
            name = name.replace("\uFEFF", "").trim().toLowerCase(Locale.ROOT);
            if (!name.isEmpty()) {
                header.put(name, i);
            }
        }
        return header;
    }

    private String value(Map<String, Integer> header, List<String> row, List<String> keys) {
        for (String key : keys) {
            Integer index = header.get(key);
            if (index != null && index < row.size()) {
                String value = row.get(index);
                if (StringUtils.hasText(value)) {
                    return value.trim();
                }
            }
        }
        return null;
    }

    private Map<String, String> rowToMap(Map<String, Integer> header, List<String> row) {
        Map<String, String> map = new LinkedHashMap<>();
        header.forEach((key, index) -> {
            if (index < row.size()) {
                map.put(key, row.get(index));
            }
        });
        return map;
    }

    private LocalDate parseDate(String text) {
        String normalized = text.trim();
        for (DateTimeFormatter formatter : DATE_FORMATS) {
            try {
                return LocalDate.parse(normalized, formatter);
            } catch (Exception ignored) {
                // 尝试下一种格式
            }
        }
        throw new BusinessException(400, "日期格式无法识别: " + text);
    }

    private long parseLong(String text) {
        if (!StringUtils.hasText(text)) {
            return 0L;
        }
        try {
            return new BigDecimal(text.trim()).longValue();
        } catch (Exception e) {
            return 0L;
        }
    }

    private BigDecimal parseDecimal(String text) {
        if (!StringUtils.hasText(text)) {
            return null;
        }
        try {
            return new BigDecimal(text.trim());
        } catch (Exception e) {
            return null;
        }
    }

    private boolean isEmptyRow(List<String> row) {
        for (String cell : row) {
            if (StringUtils.hasText(cell)) {
                return false;
            }
        }
        return true;
    }

    /**
     * 轻量 CSV 解析：支持双引号包裹、引号转义与字段内逗号。
     */
    private List<List<String>> parseCsv(BufferedReader reader) throws Exception {
        List<List<String>> rows = new ArrayList<>();
        String line;
        StringBuilder record = new StringBuilder();
        while ((line = reader.readLine()) != null) {
            record.append(line).append('\n');
            if (countQuotes(record) % 2 != 0) {
                continue;
            }
            rows.add(splitCsvLine(record.toString()));
            record.setLength(0);
        }
        if (record.length() > 0) {
            rows.add(splitCsvLine(record.toString()));
        }
        return rows;
    }

    private int countQuotes(CharSequence text) {
        int count = 0;
        for (int i = 0; i < text.length(); i++) {
            if (text.charAt(i) == '"') {
                count++;
            }
        }
        return count;
    }

    private List<String> splitCsvLine(String lineText) {
        List<String> cells = new ArrayList<>();
        String line = lineText.replaceAll("[\\r\\n]+$", "");
        StringBuilder cell = new StringBuilder();
        boolean quoted = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (quoted) {
                if (c == '"') {
                    if (i + 1 < line.length() && line.charAt(i + 1) == '"') {
                        cell.append('"');
                        i++;
                    } else {
                        quoted = false;
                    }
                } else {
                    cell.append(c);
                }
            } else if (c == '"') {
                quoted = true;
            } else if (c == ',') {
                cells.add(cell.toString());
                cell.setLength(0);
            } else {
                cell.append(c);
            }
        }
        cells.add(cell.toString());
        return cells;
    }

    // ====== 聚合 ======

    private List<ContentMetricDashboardVO.GroupItem> toGroups(Map<String, Aggregator> groups) {
        List<ContentMetricDashboardVO.GroupItem> list = new ArrayList<>();
        groups.forEach((key, aggregator) -> {
            ContentMetricDashboardVO.GroupItem item = aggregator.toGroup(key);
            item.setLabel("unknown".equals(key) ? "未关联" : key);
            list.add(item);
        });
        return list;
    }

    /**
     * 按发布记录聚合日指标。
     */
    private static final class PublishRecordAggregate {
        private long impressions;
        private long likes;
        private long comments;
        private long shares;
        private long clicks;
        private long conversions;
        private BigDecimal spend = BigDecimal.ZERO;
        private BigDecimal revenue = BigDecimal.ZERO;

        void add(ContentMetricDaily metric) {
            impressions += nullSafe(metric.getImpressions());
            likes += nullSafe(metric.getLikes());
            comments += nullSafe(metric.getComments());
            shares += nullSafe(metric.getShares());
            clicks += nullSafe(metric.getClicks());
            conversions += nullSafe(metric.getConversions());
            if (metric.getSpend() != null) {
                spend = spend.add(metric.getSpend());
            }
            if (metric.getRevenue() != null) {
                revenue = revenue.add(metric.getRevenue());
            }
        }

        Map<String, Object> toMap(Long publishRecordId) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("publishRecordId", publishRecordId);
            row.put("impressions", impressions);
            row.put("likes", likes);
            row.put("comments", comments);
            row.put("shares", shares);
            row.put("clicks", clicks);
            row.put("conversions", conversions);
            row.put("spend", spend);
            row.put("revenue", revenue);
            row.put("roi", spend.compareTo(BigDecimal.ZERO) <= 0
                    ? null : revenue.divide(spend, 2, RoundingMode.HALF_UP));
            return row;
        }

        private long nullSafe(Long value) {
            return value == null ? 0L : value;
        }
    }

    private static final class Aggregator {
        private final Set<Long> flows = new LinkedHashSet<>();
        private long impressions;
        private long likes;
        private long comments;
        private long shares;
        private long clicks;
        private long conversions;
        private BigDecimal spend = BigDecimal.ZERO;
        private BigDecimal revenue = BigDecimal.ZERO;
        // 内容级明细元信息
        private Long publishRecordId;
        private Long flowId;
        private String title;
        private String platform;
        private LocalDateTime publishedAt;
        private String postUrl;

        void add(ContentMetricRow row) {
            if (row.getFlowId() != null) {
                flows.add(row.getFlowId());
            }
            if (publishRecordId == null) {
                publishRecordId = row.getPublishRecordId();
            }
            if (flowId == null) {
                flowId = row.getFlowId();
            }
            if (title == null && StringUtils.hasText(row.getFlowTitle())) {
                title = row.getFlowTitle();
            }
            if (platform == null && StringUtils.hasText(row.getPlatform())) {
                platform = row.getPlatform();
            }
            if (publishedAt == null) {
                publishedAt = row.getScheduledAt() != null
                        ? row.getScheduledAt()
                        : row.getMetricDate().atStartOfDay();
            }
            if (postUrl == null && StringUtils.hasText(row.getPostUrl())) {
                postUrl = row.getPostUrl();
            }
            impressions += nullSafe(row.getImpressions());
            likes += nullSafe(row.getLikes());
            comments += nullSafe(row.getComments());
            shares += nullSafe(row.getShares());
            clicks += nullSafe(row.getClicks());
            conversions += nullSafe(row.getConversions());
            if (row.getSpend() != null) {
                spend = spend.add(row.getSpend());
            }
            if (row.getRevenue() != null) {
                revenue = revenue.add(row.getRevenue());
            }
        }

        ContentMetricDashboardVO.Totals toTotals() {
            ContentMetricDashboardVO.Totals totals = new ContentMetricDashboardVO.Totals();
            totalInto(totals);
            return totals;
        }

        ContentMetricDashboardVO.ContentItem toContent() {
            ContentMetricDashboardVO.ContentItem item = new ContentMetricDashboardVO.ContentItem();
            item.setPublishRecordId(publishRecordId);
            item.setFlowId(flowId);
            item.setTitle(title);
            item.setPlatform(platform);
            item.setPublishedAt(publishedAt);
            item.setImpressions(impressions);
            item.setLikes(likes);
            item.setComments(comments);
            item.setShares(shares);
            item.setClicks(clicks);
            item.setConversions(conversions);
            item.setEngagement(likes + comments + shares);
            item.setSpend(spend);
            item.setRevenue(revenue);
            item.setRoi(roi(spend, revenue));
            item.setPostUrl(postUrl);
            return item;
        }

        ContentMetricDashboardVO.GroupItem toGroup(String key) {
            ContentMetricDashboardVO.GroupItem item = new ContentMetricDashboardVO.GroupItem();
            item.setKey(key);
            item.setPublishCount(flows.size());
            item.setImpressions(impressions);
            item.setLikes(likes);
            item.setComments(comments);
            item.setShares(shares);
            item.setClicks(clicks);
            item.setConversions(conversions);
            item.setEngagement(likes + comments + shares);
            item.setSpend(spend);
            item.setRevenue(revenue);
            item.setRoi(roi(spend, revenue));
            return item;
        }

        private void totalInto(ContentMetricDashboardVO.Totals totals) {
            totals.setPublishCount(flows.size());
            totals.setImpressions(impressions);
            totals.setLikes(likes);
            totals.setComments(comments);
            totals.setShares(shares);
            totals.setClicks(clicks);
            totals.setConversions(conversions);
            totals.setEngagement(likes + comments + shares);
            totals.setSpend(spend);
            totals.setRevenue(revenue);
            totals.setRoi(roi(spend, revenue));
        }

        private long nullSafe(Long value) {
            return value == null ? 0L : value;
        }

        private BigDecimal roi(BigDecimal spend, BigDecimal revenue) {
            if (spend == null || spend.compareTo(BigDecimal.ZERO) <= 0) {
                return null;
            }
            return revenue.divide(spend, 2, RoundingMode.HALF_UP);
        }
    }
}
