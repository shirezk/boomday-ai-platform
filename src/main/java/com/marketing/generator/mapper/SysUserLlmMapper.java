package com.marketing.generator.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.marketing.generator.entity.SysUserLlm;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface SysUserLlmMapper extends BaseMapper<SysUserLlm> {

    @Select("SELECT llm_model_id FROM sys_user_llm WHERE user_id = #{userId}")
    List<Long> selectModelIdsByUserId(@Param("userId") Long userId);
}
