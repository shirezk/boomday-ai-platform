package com.marketing.generator;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.marketing.generator.dto.ContentMetricDashboardVO;
import com.marketing.generator.dto.ContentMetricImportResultVO;
import com.marketing.generator.dto.ContentMetricRow;
import com.marketing.generator.entity.ContentMetricDaily;
import com.marketing.generator.entity.ContentMetricHourly;
import com.marketing.generator.entity.PublishFlow;
import com.marketing.generator.entity.PublishRecord;
import com.marketing.generator.mapper.ContentMetricDailyMapper;
import com.marketing.generator.mapper.ContentMetricHourlyMapper;
import com.marketing.generator.mapper.PublishFlowMapper;
import com.marketing.generator.mapper.PublishRecordMapper;
import com.marketing.generator.service.impl.ContentMetricServiceImpl;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ContentMetricServiceImplTest {

    @Mock
    private ContentMetricDailyMapper contentMetricDailyMapper;
    @Mock
    private ContentMetricHourlyMapper contentMetricHourlyMapper;
    @Mock
    private PublishRecordMapper publishRecordMapper;
    @Mock
    private PublishFlowMapper publishFlowMapper;

    private ContentMetricServiceImpl service;

    @BeforeEach
    void setUp() {
        // 纯单测未加载 MyBatis 上下文，手动初始化实体元数据，避免 LambdaQueryWrapper 缓存缺失
        MapperBuilderAssistant assistant = new MapperBuilderAssistant(new MybatisConfiguration(), "");
        TableInfoHelper.initTableInfo(assistant, PublishFlow.class);
        TableInfoHelper.initTableInfo(assistant, PublishRecord.class);
        service = new ContentMetricServiceImpl(contentMetricDailyMapper, contentMetricHourlyMapper,
                publishRecordMapper, publishFlowMapper);
    }

    private PublishRecord record(Long id, Long flowId, String platform, String postId, String postUrl) {
        PublishRecord r = new PublishRecord();
        r.setId(id);
        r.setFlowId(flowId);
        r.setPlatform(platform);
        r.setPostId(postId);
        r.setPostUrl(postUrl);
        return r;
    }

    private PublishFlow flow(Long id, Long userId, Long workspaceId) {
        PublishFlow f = new PublishFlow();
        f.setId(id);
        f.setUserId(userId);
        f.setWorkspaceId(workspaceId);
        return f;
    }

    @Test
    void importCsv_importsMatchedRows() {
        PublishRecord record = record(7L, 3L, "douyin", "p-1", null);
        PublishFlow flow = flow(3L, 10L, 5L);
        when(publishRecordMapper.selectByPostIdsOrUrls(anyList(), anyList())).thenReturn(List.of(record));
        when(publishFlowMapper.selectBatchIds(anyCollection())).thenReturn(List.of(flow));
        when(contentMetricDailyMapper.upsertDaily(any())).thenReturn(1);

        String csv = "post_id,metric_date,impressions,likes,comments,shares,clicks,conversions,spend,revenue\n"
                + "p-1,2026-11-01,1000,100,20,10,50,5,12.50,40.00\n";
        ContentMetricImportResultVO result = service.importCsv(file(csv), 10L);

        assertEquals(1, result.getTotal());
        assertEquals(1, result.getImported());
        assertEquals(0, result.getFailed());
        ArgumentCaptor<ContentMetricDaily> captor = ArgumentCaptor.forClass(ContentMetricDaily.class);
        verify(contentMetricDailyMapper).upsertDaily(captor.capture());
        ContentMetricDaily m = captor.getValue();
        assertEquals(7L, m.getPublishRecordId());
        assertEquals(3L, m.getFlowId());
        assertEquals(5L, m.getWorkspaceId());
        assertEquals("manual", m.getSource());
        assertEquals(1000L, m.getImpressions());
        assertEquals(new BigDecimal("40.00"), m.getRevenue());
        // 不能再走逐行 selectOne / selectById
        verify(publishRecordMapper, never()).selectOne(any());
        verify(publishFlowMapper, never()).selectById(any());
    }

    @Test
    void importCsv_unknownPostIsReportedAsFailure() {
        when(publishRecordMapper.selectByPostIdsOrUrls(anyList(), anyList())).thenReturn(List.of());

        String csv = "post_id,metric_date,impressions\nmissing,2026-11-01,100\n";
        ContentMetricImportResultVO result = service.importCsv(file(csv), 10L);

        assertEquals(1, result.getFailed());
        assertEquals(0, result.getImported());
        assertTrue(result.getErrors().get(0).contains("未找到"));
        verifyNoInteractions(contentMetricDailyMapper);
    }

    @Test
    void importCsv_existingRowIsUpsertedViaSingleCall() {
        PublishRecord record = record(7L, 3L, "douyin", "p-1", null);
        PublishFlow flow = flow(3L, 10L, 5L);
        when(publishRecordMapper.selectByPostIdsOrUrls(anyList(), anyList())).thenReturn(List.of(record));
        when(publishFlowMapper.selectBatchIds(anyCollection())).thenReturn(List.of(flow));
        when(contentMetricDailyMapper.upsertDaily(any())).thenReturn(1);

        String csv = "post_id,metric_date,impressions\np-1,2026-11-01,500\n";
        service.importCsv(file(csv), 10L);

        ArgumentCaptor<ContentMetricDaily> captor = ArgumentCaptor.forClass(ContentMetricDaily.class);
        verify(contentMetricDailyMapper).upsertDaily(captor.capture());
        assertEquals(500L, captor.getValue().getImpressions());
        // 已存在行由 DB 唯一键 ON DUPLICATE KEY UPDATE 处理，不再先 selectOne
        verify(contentMetricDailyMapper, never()).selectOne(any());
    }

    @Test
    void importCsv_eliminatesNPlusOneQueries() {
        PublishRecord r1 = record(1L, 10L, "xhs", "a", null);
        PublishRecord r2 = record(2L, 11L, "xhs", "b", null);
        PublishRecord r3 = record(3L, 12L, "xhs", "c", null);
        PublishFlow f1 = flow(10L, 10L, 5L);
        PublishFlow f2 = flow(11L, 10L, 5L);
        PublishFlow f3 = flow(12L, 10L, 5L);
        when(publishRecordMapper.selectByPostIdsOrUrls(anyList(), anyList())).thenReturn(List.of(r1, r2, r3));
        when(publishFlowMapper.selectBatchIds(anyCollection())).thenReturn(List.of(f1, f2, f3));
        when(contentMetricDailyMapper.upsertDaily(any())).thenReturn(1);

        String csv = "post_id,metric_date,impressions\n"
                + "a,2026-11-01,1\n"
                + "b,2026-11-01,2\n"
                + "c,2026-11-01,3\n";
        ContentMetricImportResultVO result = service.importCsv(file(csv), 10L);

        assertEquals(3, result.getImported());
        // 核心：3 行数据只触发 1 次记录批量查询 + 1 次流批量查询，而非每行 3 次
        verify(publishRecordMapper, times(1)).selectByPostIdsOrUrls(anyList(), anyList());
        verify(publishFlowMapper, times(1)).selectBatchIds(anyCollection());
        verify(contentMetricDailyMapper, times(3)).upsertDaily(any());
        verify(publishRecordMapper, never()).selectOne(any());
        verify(publishFlowMapper, never()).selectById(any());
    }

    @Test
    void importCsv_matchesByPostUrlWhenPostIdAbsent() {
        PublishRecord record = record(7L, 3L, "douyin", null, "https://x/p/1");
        PublishFlow flow = flow(3L, 10L, 5L);
        when(publishRecordMapper.selectByPostIdsOrUrls(anyList(), anyList())).thenReturn(List.of(record));
        when(publishFlowMapper.selectBatchIds(anyCollection())).thenReturn(List.of(flow));
        when(contentMetricDailyMapper.upsertDaily(any())).thenReturn(1);

        String csv = "post_url,metric_date,impressions\nhttps://x/p/1,2026-11-01,777\n";
        ContentMetricImportResultVO result = service.importCsv(file(csv), 10L);

        assertEquals(1, result.getImported());
        assertEquals(0, result.getFailed());
    }

    @Test
    void importCsv_filtersRecordsOfOtherUsers() {
        PublishRecord record = record(7L, 3L, "douyin", "p-1", null);
        PublishFlow flow = flow(3L, 999L, 5L); // 属于别人
        when(publishRecordMapper.selectByPostIdsOrUrls(anyList(), anyList())).thenReturn(List.of(record));
        when(publishFlowMapper.selectBatchIds(anyCollection())).thenReturn(List.of(flow));

        String csv = "post_id,metric_date,impressions\np-1,2026-11-01,100\n";
        ContentMetricImportResultVO result = service.importCsv(file(csv), 10L);

        assertEquals(1, result.getFailed());
        assertEquals(0, result.getImported());
        assertTrue(result.getErrors().get(0).contains("未找到"));
        verifyNoInteractions(contentMetricDailyMapper);
    }

    @Test
    void importCsv_missingDateOrPostIsReportedPerRow() {
        when(publishRecordMapper.selectByPostIdsOrUrls(anyList(), anyList())).thenReturn(List.of());

        String csv = "post_id,metric_date,impressions\n"
                + "p-1,,100\n"           // 缺日期
                + ",2026-11-01,100\n";  // 缺 post
        ContentMetricImportResultVO result = service.importCsv(file(csv), 10L);

        assertEquals(2, result.getFailed());
        assertEquals(0, result.getImported());
    }

    @Test
    void dashboard_aggregatesTotalsAndRoi() {
        ContentMetricRow first = row("2026-11-01", "douyin", 1L, 1000, 100, 20, 10, 50, 5,
                "10", "40", 11L, 21L);
        ContentMetricRow second = row("2026-11-01", "xiaohongshu", 2L, 500, 50, 10, 5, 25, 2,
                "0", "0", 12L, 21L);
        when(contentMetricDailyMapper.selectDashboardRows(10L, LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 2)))
                .thenReturn(List.of(first, second));
        // 已发布口径：按发布流下的成功发布记录统计
        when(publishFlowMapper.selectList(any())).thenReturn(List.of(flow(11L, 10L, 5L), flow(12L, 10L, 5L)));
        when(publishRecordMapper.selectCount(any())).thenReturn(2L);
        when(contentMetricDailyMapper.selectObjs(any())).thenReturn(List.of());

        ContentMetricDashboardVO vo = service.dashboard(10L,
                LocalDate.of(2026, 11, 1), LocalDate.of(2026, 11, 2), null);

        assertEquals(2, vo.getTotals().getPublishCount());
        assertEquals(1500L, vo.getTotals().getImpressions());
        assertEquals(195L, vo.getTotals().getEngagement());
        assertNotNull(vo.getTotals().getRoi());
        assertEquals(0, new BigDecimal("4.00").compareTo(vo.getTotals().getRoi()));
        assertEquals(1, vo.getByDate().size());
        assertEquals(2, vo.getByPlatform().size());
        assertEquals(2, vo.getByTemplate().size());
        assertEquals(1, vo.getByBrand().size());
    }

    @Test
    void importCsv_writesHourlyMetricFromScheduledHour() {
        PublishRecord record = record(7L, 3L, "douyin", "p-1", null);
        PublishFlow flow = flow(3L, 10L, 5L);
        flow.setScheduledAt(java.time.LocalDateTime.of(2026, 11, 1, 20, 30));
        when(publishRecordMapper.selectByPostIdsOrUrls(anyList(), anyList())).thenReturn(List.of(record));
        when(publishFlowMapper.selectBatchIds(anyCollection())).thenReturn(List.of(flow));
        when(contentMetricDailyMapper.upsertDaily(any())).thenReturn(1);

        String csv = "post_id,metric_date,impressions,clicks,conversions\np-1,2026-11-01,1000,50,5\n";
        service.importCsv(file(csv), 10L);

        ArgumentCaptor<ContentMetricHourly> captor = ArgumentCaptor.forClass(ContentMetricHourly.class);
        verify(contentMetricHourlyMapper).upsertHourly(captor.capture());
        assertEquals(20, captor.getValue().getMetricHour());
        assertEquals(7L, captor.getValue().getPublishRecordId());
        assertEquals(5L, captor.getValue().getWorkspaceId());
        assertEquals(1000L, captor.getValue().getImpressions());
    }

    @Test
    void bestPublishHours_sortsByWeightedScore() {
        java.util.Map<String, Object> morning = new java.util.HashMap<>();
        morning.put("metricHour", 9);
        morning.put("impressions", 1000L);
        morning.put("clicks", 10L);
        morning.put("conversions", 1L);
        java.util.Map<String, Object> evening = new java.util.HashMap<>();
        evening.put("metricHour", 20);
        evening.put("impressions", 800L);
        evening.put("clicks", 80L);
        evening.put("conversions", 10L);
        when(contentMetricHourlyMapper.aggregateByHour(any(), any(), any()))
                .thenReturn(List.of(morning, evening));

        List<com.marketing.generator.dto.PublishHourSuggestionVO> result = service.bestPublishHours(10L, 30);

        assertEquals(2, result.size());
        assertEquals(20, result.get(0).getHour());
        assertEquals(9, result.get(1).getHour());
        assertTrue(result.get(0).getScore() > result.get(1).getScore());
    }

    @Test
    void bestPublishHours_daysOutOfRange_throws400() {
        com.marketing.generator.common.BusinessException ex =
                org.junit.jupiter.api.Assertions.assertThrows(
                        com.marketing.generator.common.BusinessException.class,
                        () -> service.bestPublishHours(10L, 999));
        assertEquals(400, ex.getCode());
    }

    @Test
    void bestPublishHours_emptyData_returnsEmptyList() {
        when(contentMetricHourlyMapper.aggregateByHour(any(), any(), any())).thenReturn(List.of());

        assertTrue(service.bestPublishHours(10L, null).isEmpty());
    }

    @Test
    void metricsByPublishRecords_aggregatesOwnedRecordsAndComputesRoi() {
        when(contentMetricDailyMapper.selectList(any())).thenReturn(List.of(
                daily(1L, 10L, 100L, "10", "40"),
                daily(1L, 10L, 50L, "0", "0"),
                daily(2L, 11L, 999L, "5", "5")));
        when(publishFlowMapper.selectBatchIds(anyCollection())).thenReturn(List.of(
                flow(10L, 10L, 5L), flow(11L, 99L, 5L)));

        List<Map<String, Object>> rows = service.metricsByPublishRecords(10L, List.of(1L, 2L));

        assertEquals(1, rows.size());
        Map<String, Object> row = rows.get(0);
        assertEquals(1L, row.get("publishRecordId"));
        assertEquals(150L, row.get("impressions"));
        assertEquals(0, new BigDecimal("10").compareTo((BigDecimal) row.get("spend")));
        assertNotNull(row.get("roi"));
        assertEquals(0, new BigDecimal("4.00").compareTo((BigDecimal) row.get("roi")));
    }

    @Test
    void metricsByPublishRecords_validatesIds() {
        com.marketing.generator.common.BusinessException empty =
                org.junit.jupiter.api.Assertions.assertThrows(
                        com.marketing.generator.common.BusinessException.class,
                        () -> service.metricsByPublishRecords(10L, List.of()));
        assertEquals(400, empty.getCode());

        List<Long> tooMany = new ArrayList<>();
        for (long i = 0; i < 51; i++) {
            tooMany.add(i + 1);
        }
        com.marketing.generator.common.BusinessException overflow =
                org.junit.jupiter.api.Assertions.assertThrows(
                        com.marketing.generator.common.BusinessException.class,
                        () -> service.metricsByPublishRecords(10L, tooMany));
        assertEquals(400, overflow.getCode());
    }

    private ContentMetricDaily daily(Long recordId, Long flowId, long impressions,
                                     String spend, String revenue) {
        ContentMetricDaily metric = new ContentMetricDaily();
        metric.setPublishRecordId(recordId);
        metric.setFlowId(flowId);
        metric.setImpressions(impressions);
        metric.setSpend(spend == null ? null : new BigDecimal(spend));
        metric.setRevenue(revenue == null ? null : new BigDecimal(revenue));
        return metric;
    }

    private MockMultipartFile file(String content) {
        return new MockMultipartFile("file", "metrics.csv", "text/csv",
                content.getBytes(StandardCharsets.UTF_8));
    }

    private ContentMetricRow row(String date, String platform, Long flowId,
                                 long impressions, long likes, long comments, long shares,
                                 long clicks, long conversions, String spend, String revenue,
                                 Long templateId, Long brandId) {
        ContentMetricRow row = new ContentMetricRow();
        row.setMetricDate(LocalDate.parse(date));
        row.setPlatform(platform);
        row.setFlowId(flowId);
        row.setImpressions(impressions);
        row.setLikes(likes);
        row.setComments(comments);
        row.setShares(shares);
        row.setClicks(clicks);
        row.setConversions(conversions);
        row.setSpend(new BigDecimal(spend));
        row.setRevenue(new BigDecimal(revenue));
        row.setTemplateId(templateId);
        row.setBrandId(brandId);
        return row;
    }
}
