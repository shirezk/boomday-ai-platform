package com.marketing.generator.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.marketing.generator.dto.InvoiceInfoDTO;
import com.marketing.generator.dto.UsageDailyVO;
import com.marketing.generator.dto.UsageSummaryVO;
import com.marketing.generator.entity.InvoiceInfo;
import com.marketing.generator.entity.Plan;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public interface BillingService {

    List<UsageDailyVO> usage(Long userId, LocalDate from, LocalDate to);

    /** B13 管理端用量明细分页：workspaceId 为空查全部工作空间 */
    Page<UsageDailyVO> adminUsage(Long workspaceId, LocalDate from, LocalDate to, long current, long size);

    UsageSummaryVO summary(Long userId, LocalDate from, LocalDate to);

    /** 导出 CSV（UTF-8 BOM，Excel 可直接打开） */
    String exportCsv(Long userId, LocalDate from, LocalDate to);

    List<Plan> plans();

    InvoiceInfo invoice(Long userId);

    void saveInvoice(Long userId, InvoiceInfoDTO dto);

    /** 聚合某日用量，返回处理行数 */
    int aggregate(LocalDate date);

    /** 检查所有设置了预算的工作空间，超预算时告警 */
    void checkBudgets();

    /** 管理员调整工作空间月度预算 */
    void updateBudget(Long workspaceId, BigDecimal budget);

    /** 用户设置自己默认工作空间的月度预算 */
    void updateUserBudget(Long userId, BigDecimal budget);
}
