package com.marketing.generator.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.common.BusinessException;
import com.marketing.generator.dto.InvoiceInfoDTO;
import com.marketing.generator.dto.UsageDailyVO;
import com.marketing.generator.dto.UsageSummaryVO;
import com.marketing.generator.entity.InvoiceInfo;
import com.marketing.generator.entity.Plan;
import com.marketing.generator.entity.Subscription;
import com.marketing.generator.entity.Workspace;
import com.marketing.generator.mapper.InvoiceInfoMapper;
import com.marketing.generator.mapper.PlanMapper;
import com.marketing.generator.mapper.SubscriptionMapper;
import com.marketing.generator.mapper.UsageDailyMapper;
import com.marketing.generator.mapper.WorkspaceMapper;
import com.marketing.generator.service.BillingService;
import com.marketing.generator.service.NotificationService;
import com.marketing.generator.service.WorkspaceService;
import io.micrometer.core.instrument.MeterRegistry;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 用量账单：按日聚合积分消耗与发布次数，提供账单查询/导出、套餐、发票与预算告警。
 */
@Slf4j
@Service
public class BillingServiceImpl implements BillingService {

    private static final LocalDate MIN_DATE = LocalDate.of(2020, 1, 1);

    private final UsageDailyMapper usageDailyMapper;
    private final PlanMapper planMapper;
    private final SubscriptionMapper subscriptionMapper;
    private final InvoiceInfoMapper invoiceInfoMapper;
    private final WorkspaceMapper workspaceMapper;
    private final WorkspaceService workspaceService;
    private final MeterRegistry meterRegistry;
    private final NotificationService notificationService;

    @Value("${app.billing.point-price:0.01}")
    private BigDecimal pointPrice = new BigDecimal("0.01");

    public BillingServiceImpl(UsageDailyMapper usageDailyMapper,
                              PlanMapper planMapper,
                              SubscriptionMapper subscriptionMapper,
                              InvoiceInfoMapper invoiceInfoMapper,
                              WorkspaceMapper workspaceMapper,
                              WorkspaceService workspaceService,
                              MeterRegistry meterRegistry,
                              NotificationService notificationService) {
        this.usageDailyMapper = usageDailyMapper;
        this.planMapper = planMapper;
        this.subscriptionMapper = subscriptionMapper;
        this.invoiceInfoMapper = invoiceInfoMapper;
        this.workspaceMapper = workspaceMapper;
        this.workspaceService = workspaceService;
        this.meterRegistry = meterRegistry;
        this.notificationService = notificationService;
    }

    @Override
    public List<UsageDailyVO> usage(Long userId, LocalDate from, LocalDate to) {
        LocalDate[] range = normalizeRange(from, to);
        return usageDailyMapper.selectByUser(userId, range[0], range[1]);
    }

    @Override
    public Page<UsageDailyVO> adminUsage(Long workspaceId, LocalDate from, LocalDate to,
                                         long current, long size) {
        long safeCurrent = Math.max(1, current);
        long safeSize = size <= 0 ? 10 : Math.min(200, size);
        LocalDate[] range = normalizeRange(from, to);
        long total = usageDailyMapper.countForAdmin(workspaceId, range[0], range[1]);
        Page<UsageDailyVO> page = new Page<>(safeCurrent, safeSize, total);
        page.setRecords(usageDailyMapper.selectForAdminPage(workspaceId, range[0], range[1],
                (safeCurrent - 1) * safeSize, safeSize));
        return page;
    }

    @Override
    public UsageSummaryVO summary(Long userId, LocalDate from, LocalDate to) {
        LocalDate[] range = normalizeRange(from, to);
        UsageSummaryVO summary = usageDailyMapper.selectSummary(userId, range[0], range[1]);
        if (summary == null) {
            summary = new UsageSummaryVO();
            summary.setCalls(0L);
            summary.setPoints(0L);
            summary.setCost(BigDecimal.ZERO);
        }
        Workspace workspace = workspaceService.ensureDefault(userId);
        if (workspace != null) {
            summary.setPlanCode(currentPlan(workspace));
            summary.setMonthlyBudget(workspace.getMonthlyBudget());
            LocalDate monthStart = LocalDate.now().withDayOfMonth(1);
            BigDecimal monthCost = usageDailyMapper.sumCostByWorkspace(
                    workspace.getId(), monthStart, LocalDate.now());
            summary.setMonthCost(monthCost == null ? BigDecimal.ZERO : monthCost);
            if (workspace.getMonthlyBudget() != null
                    && workspace.getMonthlyBudget().compareTo(BigDecimal.ZERO) > 0) {
                summary.setBudgetUsageRatio(summary.getMonthCost()
                        .divide(workspace.getMonthlyBudget(), 4, RoundingMode.HALF_UP));
            }
        }
        return summary;
    }

    @Override
    public String exportCsv(Long userId, LocalDate from, LocalDate to) {
        List<UsageDailyVO> rows = usage(userId, from, to);
        StringBuilder sb = new StringBuilder("\uFEFF日期,功能,调用次数,消耗积分,成本(元)\n");
        for (UsageDailyVO row : rows) {
            sb.append(row.getUsageDate() == null ? "" : row.getUsageDate()).append(',')
                    .append(csv(row.getFeature())).append(',')
                    .append(row.getCalls() == null ? 0 : row.getCalls()).append(',')
                    .append(row.getPoints() == null ? 0 : row.getPoints()).append(',')
                    .append(row.getCost() == null ? "0" : row.getCost().toPlainString())
                    .append('\n');
        }
        return sb.toString();
    }

    @Override
    public List<Plan> plans() {
        return planMapper.selectList(new LambdaQueryWrapper<Plan>()
                .eq(Plan::getStatus, 1)
                .orderByAsc(Plan::getMonthlyPrice));
    }

    @Override
    public InvoiceInfo invoice(Long userId) {
        Workspace workspace = workspaceService.ensureDefault(userId);
        if (workspace == null) {
            return null;
        }
        return invoiceInfoMapper.selectOne(new LambdaQueryWrapper<InvoiceInfo>()
                .eq(InvoiceInfo::getWorkspaceId, workspace.getId())
                .last("LIMIT 1"));
    }

    @Override
    public void saveInvoice(Long userId, InvoiceInfoDTO dto) {
        Workspace workspace = workspaceService.ensureDefault(userId);
        if (workspace == null) {
            throw new BusinessException(400, "工作空间不存在");
        }
        InvoiceInfo existing = invoiceInfoMapper.selectOne(new LambdaQueryWrapper<InvoiceInfo>()
                .eq(InvoiceInfo::getWorkspaceId, workspace.getId())
                .last("LIMIT 1"));
        InvoiceInfo entity = existing == null ? new InvoiceInfo() : existing;
        entity.setWorkspaceId(workspace.getId());
        entity.setTitle(dto.getTitle());
        entity.setTaxNo(dto.getTaxNo());
        entity.setAddress(dto.getAddress());
        entity.setPhone(dto.getPhone());
        entity.setBankName(dto.getBankName());
        entity.setBankAccount(dto.getBankAccount());
        entity.setEmail(dto.getEmail());
        if (existing == null) {
            invoiceInfoMapper.insert(entity);
        } else {
            invoiceInfoMapper.updateById(entity);
        }
    }

    @Override
    public int aggregate(LocalDate date) {
        LocalDate target = date == null ? LocalDate.now().minusDays(1) : date;
        int rows = usageDailyMapper.aggregatePoints(target, pointPrice);
        rows += usageDailyMapper.aggregatePublish(target);
        log.info("用量聚合完成, date={}, rows={}", target, rows);
        return rows;
    }

    @Override
    public void checkBudgets() {
        List<Workspace> workspaces = workspaceMapper.selectList(new LambdaQueryWrapper<Workspace>()
                .isNotNull(Workspace::getMonthlyBudget)
                .eq(Workspace::getStatus, 1));
        LocalDate monthStart = LocalDate.now().withDayOfMonth(1);
        for (Workspace workspace : workspaces) {
            BigDecimal cost = usageDailyMapper.sumCostByWorkspace(
                    workspace.getId(), monthStart, LocalDate.now());
            if (cost == null || workspace.getMonthlyBudget() == null
                    || workspace.getMonthlyBudget().compareTo(BigDecimal.ZERO) <= 0) {
                continue;
            }
            // 达到预算 80% 即提醒，超过 100% 复用同一条月度提醒
            BigDecimal ratio = cost.divide(workspace.getMonthlyBudget(), 4, RoundingMode.HALF_UP);
            if (ratio.compareTo(new BigDecimal("0.8")) < 0) {
                continue;
            }
            LocalDateTime alertedAt = workspace.getBudgetAlertedAt();
            if (alertedAt != null && !alertedAt.toLocalDate().isBefore(monthStart)) {
                continue; // 本月已告警
            }
            workspaceMapper.update(null, new LambdaUpdateWrapper<Workspace>()
                    .eq(Workspace::getId, workspace.getId())
                    .set(Workspace::getBudgetAlertedAt, LocalDateTime.now()));
            int percent = ratio.multiply(BigDecimal.valueOf(100)).setScale(0, RoundingMode.HALF_UP).intValue();
            if (ratio.compareTo(BigDecimal.ONE) >= 0) {
                meterRegistry.counter("marketgen.billing.budget.exceeded").increment();
            } else {
                meterRegistry.counter("marketgen.billing.budget.warning").increment();
            }
            // 写入预算站内通知，前端消息中心可跳转用量账单页
            if (workspace.getOwnerUserId() != null) {
                notificationService.notifyWithBiz(workspace.getOwnerUserId(), "budget",
                        ratio.compareTo(BigDecimal.ONE) >= 0 ? "本月预算已超支" : "本月预算使用提醒",
                        "本月已使用 ¥" + cost.setScale(2, RoundingMode.HALF_UP)
                                + "，占月度预算 " + percent + "%，请及时关注用量。",
                        "billing", workspace.getId(), false);
            }
            log.warn("工作空间预算使用达到阈值, workspaceId={}, cost={}, budget={}, percent={}%",
                    workspace.getId(), cost, workspace.getMonthlyBudget(), percent);
        }
    }

    @Override
    public void updateBudget(Long workspaceId, BigDecimal budget) {
        Workspace workspace = workspaceMapper.selectById(workspaceId);
        if (workspace == null) {
            throw new BusinessException(404, "工作空间不存在");
        }
        workspaceMapper.update(null, new LambdaUpdateWrapper<Workspace>()
                .eq(Workspace::getId, workspaceId)
                .set(Workspace::getMonthlyBudget, budget)
                .set(Workspace::getBudgetAlertedAt, null));
    }

    @Override
    public void updateUserBudget(Long userId, BigDecimal budget) {
        if (userId == null) {
            throw new BusinessException(401, "未登录");
        }
        Workspace workspace = workspaceService.ensureDefault(userId);
        if (workspace == null) {
            throw new BusinessException(400, "工作空间不存在");
        }
        updateBudget(workspace.getId(), budget);
    }

    private String currentPlan(Workspace workspace) {
        Subscription subscription = subscriptionMapper.selectOne(new LambdaQueryWrapper<Subscription>()
                .eq(Subscription::getWorkspaceId, workspace.getId())
                .eq(Subscription::getStatus, "active")
                .last("LIMIT 1"));
        if (subscription != null && subscription.getPlanCode() != null) {
            return subscription.getPlanCode();
        }
        return workspace.getPlan() == null ? "free" : workspace.getPlan();
    }

    private LocalDate[] normalizeRange(LocalDate from, LocalDate to) {
        LocalDate end = to == null ? LocalDate.now() : to;
        LocalDate start = from == null ? end.minusDays(29) : from;
        if (start.isBefore(MIN_DATE)) {
            start = MIN_DATE;
        }
        if (start.isAfter(end)) {
            LocalDate tmp = start;
            start = end;
            end = tmp;
        }
        if (start.plusDays(366).isBefore(end)) {
            start = end.minusDays(366);
        }
        return new LocalDate[]{start, end};
    }

    private String csv(String value) {
        if (value == null) {
            return "";
        }
        if (value.contains(",") || value.contains("\"") || value.contains("\n")) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }
}
