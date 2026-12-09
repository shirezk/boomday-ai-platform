package com.marketing.generator.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.marketing.generator.entity.CaseLibrary;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface CaseLibraryMapper extends BaseMapper<CaseLibrary> {

    @Select("SELECT * FROM case_library WHERE platform = #{platform} AND enabled = 1 ORDER BY id DESC")
    List<CaseLibrary> selectByPlatform(@Param("platform") String platform);
}
