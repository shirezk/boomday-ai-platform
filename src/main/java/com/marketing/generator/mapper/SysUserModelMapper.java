package com.marketing.generator.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.marketing.generator.entity.SysUserModel;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface SysUserModelMapper extends BaseMapper<SysUserModel> {

    @Select("SELECT model_id FROM sys_user_model WHERE user_id = #{userId}")
    List<Long> selectModelIdsByUserId(@Param("userId") Long userId);
}
