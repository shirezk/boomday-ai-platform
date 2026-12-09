package com.marketing.generator.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.marketing.generator.entity.SysApiKey;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface SysApiKeyMapper extends BaseMapper<SysApiKey> {

    @Select("SELECT * FROM sys_api_key WHERE provider = #{provider} AND enabled = 1 "
            + "ORDER BY is_default DESC, weight DESC, id ASC")
    List<SysApiKey> selectEnabledByProvider(@Param("provider") String provider);
}
