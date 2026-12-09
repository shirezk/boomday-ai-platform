package com.marketing.generator.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.marketing.generator.entity.LlmCallLog;
import org.apache.ibatis.annotations.Delete;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;

@Mapper
public interface LlmCallLogMapper extends BaseMapper<LlmCallLog> {

    /**
     * 指数平滑更新模型平均响应时间。
     */
    @Update("UPDATE sys_llm_model SET avg_response_ms = "
            + "IFNULL(ROUND(COALESCE(avg_response_ms, #{elapsed}) * 0.7 + #{elapsed} * 0.3), #{elapsed}) "
            + "WHERE id = #{id}")
    int updateAvgResponse(@Param("id") Long id, @Param("elapsed") long elapsed);

    /**
     * B14 批量删除早于 cutoff 的调用日志，按 id 排序避免长事务。
     */
    @Delete("DELETE FROM llm_call_log WHERE created_at < #{cutoff} ORDER BY id LIMIT #{limit}")
    int deleteOlderThan(@Param("cutoff") LocalDateTime cutoff, @Param("limit") int limit);
}
