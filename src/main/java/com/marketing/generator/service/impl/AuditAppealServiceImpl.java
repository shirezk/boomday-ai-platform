package com.marketing.generator.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.AuditAppealPageQuery;
import com.marketing.generator.dto.AuditAppealSubmitRequest;
import com.marketing.generator.dto.AuditAppealVO;
import com.marketing.generator.entity.AuditAppeal;
import com.marketing.generator.entity.AuditRecord;
import com.marketing.generator.mapper.AuditAppealMapper;
import com.marketing.generator.mapper.AuditRecordMapper;
import com.marketing.generator.service.AuditAppealService;
import com.marketing.generator.service.NotificationService;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class AuditAppealServiceImpl implements AuditAppealService {

    private static final String STATUS_PENDING = "pending";
    private static final String STATUS_APPROVED = "approved";
    private static final String STATUS_REJECTED = "rejected";
    /** 申诉处理时限：提交后 48 小时 */
    private static final long APPEAL_SLA_HOURS = 48L;

    private final AuditAppealMapper appealMapper;
    private final AuditRecordMapper auditRecordMapper;
    private final NotificationService notificationService;

    public AuditAppealServiceImpl(AuditAppealMapper appealMapper,
                                  AuditRecordMapper auditRecordMapper,
                                  NotificationService notificationService) {
        this.appealMapper = appealMapper;
        this.auditRecordMapper = auditRecordMapper;
        this.notificationService = notificationService;
    }

    @Override
    public AuditAppeal submit(Long userId, AuditAppealSubmitRequest request) {
        AuditRecord record = auditRecordMapper.selectById(request.getAuditRecordId());
        if (record == null) {
            throw new BusinessException(404, "审核记录不存在");
        }
        if (!userId.equals(record.getUserId())) {
            throw new BusinessException(403, "无权申诉他人的审核记录");
        }
        String status = record.getStatus();
        if (!"auto_violation".equals(status) && !"review_violated".equals(status)) {
            throw new BusinessException(400, "仅被判定违规的审核记录可申诉");
        }
        AuditAppeal appeal = new AuditAppeal();
        appeal.setUserId(userId);
        appeal.setAuditRecordId(request.getAuditRecordId());
        appeal.setPublishFlowId(request.getPublishFlowId());
        appeal.setReason(request.getReason());
        appeal.setStatus(STATUS_PENDING);
        appealMapper.insert(appeal);
        return appeal;
    }

    @Override
    public Page<AuditAppeal> pageMy(AuditAppealPageQuery query, Long userId) {
        Page<AuditAppeal> page = new Page<>(query.getCurrent(), query.getSize());
        LambdaQueryWrapper<AuditAppeal> wrapper = new LambdaQueryWrapper<AuditAppeal>()
                .eq(AuditAppeal::getUserId, userId)
                .eq(StringUtils.hasText(query.getStatus()), AuditAppeal::getStatus, query.getStatus())
                .orderByDesc(AuditAppeal::getId);
        return appealMapper.selectPage(page, wrapper);
    }

    @Override
    public Page<AuditAppealVO> adminPage(AuditAppealPageQuery query) {
        Page<AuditAppeal> page = new Page<>(query.getCurrent(), query.getSize());
        LambdaQueryWrapper<AuditAppeal> wrapper = new LambdaQueryWrapper<AuditAppeal>()
                .eq(StringUtils.hasText(query.getStatus()), AuditAppeal::getStatus, query.getStatus())
                .orderByDesc(AuditAppeal::getCreatedAt);
        appealMapper.selectPage(page, wrapper);

        // 批量带出原审核记录，避免逐条查询
        List<Long> recordIds = page.getRecords().stream()
                .map(AuditAppeal::getAuditRecordId)
                .filter(java.util.Objects::nonNull)
                .distinct()
                .collect(Collectors.toList());
        Map<Long, AuditRecord> loadedMap = Collections.emptyMap();
        if (!recordIds.isEmpty()) {
            loadedMap = auditRecordMapper.selectBatchIds(recordIds).stream()
                    .collect(Collectors.toMap(AuditRecord::getId, Function.identity(), (a, b) -> a));
        }
        final Map<Long, AuditRecord> recordMap = loadedMap;

        LocalDateTime now = LocalDateTime.now();
        Page<AuditAppealVO> result = new Page<>(page.getCurrent(), page.getSize(), page.getTotal());
        List<AuditAppealVO> records = page.getRecords().stream().map(appeal -> {
            AuditAppealVO vo = new AuditAppealVO();
            vo.setId(appeal.getId());
            vo.setUserId(appeal.getUserId());
            vo.setAuditRecordId(appeal.getAuditRecordId());
            vo.setPublishFlowId(appeal.getPublishFlowId());
            vo.setReason(appeal.getReason());
            vo.setStatus(appeal.getStatus());
            vo.setHandlerId(appeal.getHandlerId());
            vo.setHandleNote(appeal.getHandleNote());
            vo.setCreatedAt(appeal.getCreatedAt());
            vo.setHandledAt(appeal.getHandledAt());
            LocalDateTime deadline = appeal.getCreatedAt() != null
                    ? appeal.getCreatedAt().plusHours(APPEAL_SLA_HOURS) : null;
            vo.setDeadline(deadline);
            vo.setOverdue(STATUS_PENDING.equals(appeal.getStatus())
                    && deadline != null && now.isAfter(deadline));
            AuditRecord record = appeal.getAuditRecordId() != null
                    ? recordMap.get(appeal.getAuditRecordId()) : null;
            if (record != null) {
                vo.setAuditType(record.getAuditType());
                vo.setInputContent(record.getInputContent());
                vo.setInputImageUrl(record.getInputImageUrl());
                vo.setRiskLevel(record.getRiskLevel());
                vo.setOverallScore(record.getOverallScore());
                vo.setAuditStatus(record.getStatus());
                vo.setAuditTime(record.getCreateTime());
            }
            return vo;
        }).collect(Collectors.toList());
        result.setRecords(records);
        return result;
    }

    @Override
    public void handle(Long id, boolean approve, String note, Long adminId) {
        AuditAppeal appeal = appealMapper.selectById(id);
        if (appeal == null) {
            throw new BusinessException(404, "申诉单不存在");
        }
        if (!STATUS_PENDING.equals(appeal.getStatus())) {
            throw new BusinessException(400, "该申诉已处理");
        }
        if (!approve && !StringUtils.hasText(note)) {
            throw new BusinessException(400, "驳回申诉必须填写处理原因");
        }
        appeal.setStatus(approve ? STATUS_APPROVED : STATUS_REJECTED);
        appeal.setHandlerId(adminId);
        appeal.setHandleNote(note);
        appeal.setHandledAt(LocalDateTime.now());
        appealMapper.updateById(appeal);

        if (approve && appeal.getAuditRecordId() != null) {
            AuditRecord record = new AuditRecord();
            record.setId(appeal.getAuditRecordId());
            record.setStatus("false_alarm");
            record.setReviewerId(adminId);
            record.setReviewTime(LocalDateTime.now());
            record.setReviewRemark(note);
            auditRecordMapper.updateById(record);
        }

        String title = approve ? "申诉已通过" : "申诉已驳回";
        String content = approve
                ? "您的审核申诉已通过，该记录已标记为误杀。"
                : "您的审核申诉未通过。";
        if (StringUtils.hasText(note)) {
            content = content + " 处理备注：" + note;
        }
        notificationService.notifyWithBiz(appeal.getUserId(), "audit", title, content,
                "audit_appeal", appeal.getId());
    }
}
