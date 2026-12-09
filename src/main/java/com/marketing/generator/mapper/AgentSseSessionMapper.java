package com.marketing.generator.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.marketing.generator.entity.AgentSseSession;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.time.LocalDateTime;

@Mapper
public interface AgentSseSessionMapper extends BaseMapper<AgentSseSession> {

    @Select("SELECT * FROM agent_sse_session WHERE session_key = #{sessionKey} LIMIT 1")
    AgentSseSession findBySessionKey(@Param("sessionKey") String sessionKey);

    @Update("UPDATE agent_sse_session SET last_active_at = NOW() WHERE session_key = #{sessionKey}")
    int touchLastActive(@Param("sessionKey") String sessionKey);

    @Update("UPDATE agent_sse_session SET status = #{status}, last_active_at = NOW() "
            + "WHERE session_key = #{sessionKey}")
    int updateStatus(@Param("sessionKey") String sessionKey, @Param("status") String status);

    @Update("UPDATE agent_sse_session SET status = 'expired' "
            + "WHERE status = 'active' AND last_active_at < #{cutoff}")
    int expireStale(@Param("cutoff") LocalDateTime cutoff);
}
