package com.marketing.generator.mapper;

import com.marketing.generator.dto.UsageDailyVO;
import com.marketing.generator.dto.UsageSummaryVO;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@Mapper
public interface UsageDailyMapper {

    /**
     * 按积分消耗聚合某日用量（幂等 upsert）。
     */
    @Insert("INSERT INTO usage_daily (workspace_id, user_id, usage_date, feature, calls, points, cost) "
            + "SELECT w.id, l.user_id, DATE(l.create_time), COALESCE(NULLIF(l.module, ''), 'other'), "
            + "COUNT(*), SUM(-l.change_amount), SUM(-l.change_amount) * #{pointPrice} "
            + "FROM sys_points_log l "
            + "LEFT JOIN workspace w ON w.owner_user_id = l.user_id "
            + "WHERE l.type = 'consume' AND DATE(l.create_time) = #{date} "
            + "GROUP BY w.id, l.user_id, DATE(l.create_time), COALESCE(NULLIF(l.module, ''), 'other') "
            + "ON DUPLICATE KEY UPDATE calls = VALUES(calls), points = VALUES(points), "
            + "cost = VALUES(cost), workspace_id = VALUES(workspace_id)")
    int aggregatePoints(@Param("date") LocalDate date, @Param("pointPrice") BigDecimal pointPrice);

    /**
     * 按发布流聚合某日发布次数。
     */
    @Insert("INSERT INTO usage_daily (workspace_id, user_id, usage_date, feature, calls, points, cost) "
            + "SELECT w.id, f.user_id, DATE(f.created_at), 'publish', COUNT(*), 0, 0 "
            + "FROM publish_flow f "
            + "LEFT JOIN workspace w ON w.owner_user_id = f.user_id "
            + "WHERE DATE(f.created_at) = #{date} "
            + "GROUP BY w.id, f.user_id, DATE(f.created_at) "
            + "ON DUPLICATE KEY UPDATE calls = VALUES(calls), workspace_id = VALUES(workspace_id)")
    int aggregatePublish(@Param("date") LocalDate date);

    @Select("SELECT usage_date, feature, calls, points, cost FROM usage_daily "
            + "WHERE user_id = #{userId} AND usage_date BETWEEN #{from} AND #{to} "
            + "ORDER BY usage_date DESC, feature")
    List<UsageDailyVO> selectByUser(@Param("userId") Long userId,
                                    @Param("from") LocalDate from,
                                    @Param("to") LocalDate to);

    @Select("SELECT COALESCE(SUM(calls), 0) AS calls, COALESCE(SUM(points), 0) AS points, "
            + "COALESCE(SUM(cost), 0) AS cost FROM usage_daily "
            + "WHERE user_id = #{userId} AND usage_date BETWEEN #{from} AND #{to}")
    UsageSummaryVO selectSummary(@Param("userId") Long userId,
                                 @Param("from") LocalDate from,
                                 @Param("to") LocalDate to);

    @Select("SELECT COALESCE(SUM(cost), 0) FROM usage_daily "
            + "WHERE workspace_id = #{workspaceId} AND usage_date BETWEEN #{from} AND #{to}")
    BigDecimal sumCostByWorkspace(@Param("workspaceId") Long workspaceId,
                                  @Param("from") LocalDate from,
                                  @Param("to") LocalDate to);

    /**
     * B13 管理端用量明细总数：workspaceId 为空则统计全部工作空间。
     */
    @Select("SELECT COUNT(*) FROM usage_daily "
            + "WHERE (#{workspaceId} IS NULL OR workspace_id = #{workspaceId}) "
            + "AND usage_date BETWEEN #{from} AND #{to}")
    long countForAdmin(@Param("workspaceId") Long workspaceId,
                       @Param("from") LocalDate from,
                       @Param("to") LocalDate to);

    /**
     * B13 管理端用量明细分页：workspaceId 为空则查全部工作空间。
     */
    @Select("SELECT workspace_id, usage_date, feature, calls, points, cost FROM usage_daily "
            + "WHERE (#{workspaceId} IS NULL OR workspace_id = #{workspaceId}) "
            + "AND usage_date BETWEEN #{from} AND #{to} "
            + "ORDER BY usage_date DESC, feature, workspace_id "
            + "LIMIT #{size} OFFSET #{offset}")
    List<UsageDailyVO> selectForAdminPage(@Param("workspaceId") Long workspaceId,
                                          @Param("from") LocalDate from,
                                          @Param("to") LocalDate to,
                                          @Param("offset") long offset,
                                          @Param("size") long size);

    /**
     * B14 批量删除早于 cutoff 的用量记录，按日期排序避免长事务。
     */
    @Delete("DELETE FROM usage_daily WHERE usage_date < #{cutoff} ORDER BY usage_date LIMIT #{limit}")
    int deleteOlderThan(@Param("cutoff") LocalDate cutoff, @Param("limit") int limit);
}
